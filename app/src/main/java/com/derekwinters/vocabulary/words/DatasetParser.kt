package com.derekwinters.vocabulary.words

import com.derekwinters.vocabulary.rules.Rules
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlin.math.abs

/** One broken rule in the word list: the word it concerns (null for the file itself) and the rule. */
data class DatasetIssue(
    val wordId: String?,
    val rule: String,
    val message: String,
) {
    override fun toString(): String = (wordId?.let { "$it: " } ?: "") + "$rule $message"
}

/** WORD-007: a debug build's startup failure, naming every failing word id and rule. */
class DatasetValidationException(val issues: List<DatasetIssue>) : IllegalStateException(
    "The word list failed validation (${issues.size} problem(s)):\n" + issues.joinToString("\n"),
)

/** The outcome of loading the word list (WORD-006, WORD-007). */
sealed interface DatasetLoad {
    /** The list loaded; [dropped] names the words a lenient (release) load left out. */
    data class Loaded(val dataset: Dataset, val dropped: List<DatasetIssue>) : DatasetLoad

    /** WORD-007: the file as a whole is unusable; nothing is seeded. */
    data class Failed(val issues: List<DatasetIssue>) : DatasetLoad
}

/**
 * WORD-005's minimums. The app always uses [SPEC]; tests of other rules pass smaller fixtures
 * with smaller limits.
 */
data class DatasetLimits(
    val minWordsPerLevel: Int = 150,
    val minPlacementEligiblePerLevel: Int = 30,
) {
    companion object {
        val SPEC = DatasetLimits()
    }
}

/**
 * Parses and validates the bundled word list (WORD-001 to WORD-007). Pure Kotlin: no Android
 * types, so it is unit tested on the JVM with fixture files.
 *
 * WORD-006 invariant: unknown fields are ignored at every level of the file. The file is read as
 * a JSON tree and only the fields this page names are looked at.
 */
object DatasetParser {

    const val SCHEMA_VERSION = 1
    const val LEVEL_COUNT = Rules.MAX_LEVEL
    const val ZIPF_MIN = 1.0
    const val ZIPF_CAP = 8.0

    /**
     * WORD-002: level 1 runs from [LEVEL_ONE_MIN] up to the cap, levels 2 to [LAST_WIDE_BAND_LEVEL]
     * are [WIDE_BAND] wide, the levels below [NARROW_BAND].
     */
    const val LEVEL_ONE_MIN = 4.2
    const val LAST_WIDE_BAND_LEVEL = 3
    const val WIDE_BAND = 0.4
    const val NARROW_BAND = 0.2

    /** WORD-004, WORD-013: a demoted transparent derivative's `frequencyLevel` is 1 to this many levels above its `level`. */
    const val MAX_DEMOTION = 4
    const val MAX_OTHER_DEFINITIONS = 5
    const val MIN_EXAMPLES = 1
    const val MAX_EXAMPLES = 5
    const val MAX_SYNONYMS = 8

    private val TAG_ID = Regex("[a-z][a-z0-9-]*")
    private const val BAND_EPSILON = 1e-9

    /** WORD-002: level [level]'s Zipf band, [min, max). */
    fun expectedBand(level: Int): Pair<Double, Double> =
        when {
            level == 1 -> LEVEL_ONE_MIN to ZIPF_CAP
            level <= LAST_WIDE_BAND_LEVEL -> {
                val max = LEVEL_ONE_MIN - WIDE_BAND * (level - 2)
                (max - WIDE_BAND) to max
            }
            else -> {
                val max = expectedBand(LAST_WIDE_BAND_LEVEL).first - NARROW_BAND * (level - LAST_WIDE_BAND_LEVEL - 1)
                (max - NARROW_BAND) to max
            }
        }

    /**
     * Loads [text]. With [strict] (debug builds, WORD-007) any problem throws
     * [DatasetValidationException] naming every failing word and rule. Without it (release
     * builds) a failing word is dropped and the rest load, while a failure of the top-level
     * fields, `levels`, `tags` or WORD-005 gives [DatasetLoad.Failed].
     */
    fun load(text: String, strict: Boolean, limits: DatasetLimits = DatasetLimits.SPEC): DatasetLoad {
        val fileIssues = mutableListOf<DatasetIssue>()
        val root = try {
            Json.parseToJsonElement(text)
        } catch (e: IllegalArgumentException) {
            fileIssues += DatasetIssue(null, "WORD-001", "is not valid JSON: ${e.message}")
            null
        }
        val obj = root as? JsonObject
        if (root != null && obj == null) fileIssues += DatasetIssue(null, "WORD-001", "the file is not one JSON object")
        if (obj == null) return finish(fileIssues, strict)

        val schemaVersion = obj.int("schemaVersion")
        if (schemaVersion != SCHEMA_VERSION) {
            fileIssues += DatasetIssue(null, "WORD-001", "schemaVersion must be $SCHEMA_VERSION, was ${obj["schemaVersion"]}")
        }
        val datasetVersion = obj.string("datasetVersion")
        if (datasetVersion.isNullOrEmpty()) fileIssues += DatasetIssue(null, "WORD-001", "datasetVersion must be a non-empty string")
        val license = obj.string("license")
        if (license.isNullOrEmpty()) fileIssues += DatasetIssue(null, "WORD-001", "license must be a non-empty string")
        val attribution = obj.array("attribution")?.let { attributionLines(it) }
        if (attribution == null || attribution.isEmpty() || attribution.any { it.isBlank() }) {
            fileIssues += DatasetIssue(null, "WORD-001", "attribution must be one or more non-empty strings or {name, …} objects")
        }
        val levels = parseLevels(obj["levels"], fileIssues)
        val tags = parseTags(obj["tags"], fileIssues)
        val wordsArray = obj["words"] as? JsonArray
        if (wordsArray == null) fileIssues += DatasetIssue(null, "WORD-001", "words must be an array")

        if (fileIssues.isNotEmpty() || levels == null || tags == null || wordsArray == null) {
            return finish(fileIssues, strict)
        }

        // Words: each is checked on its own, then for uniqueness against the words before it.
        val levelByNumber = levels.associateBy { it.level }
        val tagIds = tags.map { it.id }.toSet()
        val wordIssues = mutableListOf<DatasetIssue>()
        val kept = mutableListOf<Word>()
        val seenIds = HashSet<String>()
        val seenTextPos = HashSet<String>()
        wordsArray.forEachIndexed { index, element ->
            val issues = mutableListOf<DatasetIssue>()
            val word = parseWord(element, index, levelByNumber, tagIds, issues)
            if (word != null) {
                if (!seenIds.add(word.id)) issues += DatasetIssue(word.id, "WORD-004", "id is not unique")
                if (!seenTextPos.add(word.word.lowercase() + "\u0000" + word.pos)) {
                    issues += DatasetIssue(word.id, "WORD-004", "word + pos \"${word.word}\" (${word.pos}) is not unique")
                }
            }
            if (issues.isEmpty() && word != null) kept += word else wordIssues += issues
        }

        val minimumIssues = checkMinimums(levels, kept, limits)
        if (strict && (wordIssues.isNotEmpty() || minimumIssues.isNotEmpty())) {
            throw DatasetValidationException(wordIssues + minimumIssues)
        }
        if (minimumIssues.isNotEmpty()) return DatasetLoad.Failed(minimumIssues + wordIssues)
        val dataset = Dataset(
            schemaVersion = SCHEMA_VERSION,
            datasetVersion = datasetVersion!!,
            license = license!!,
            attribution = attribution!!,
            levels = levels.sortedBy { it.level },
            tags = tags,
            words = kept,
        )
        return DatasetLoad.Loaded(dataset, wordIssues)
    }

    private fun finish(issues: List<DatasetIssue>, strict: Boolean): DatasetLoad {
        if (strict) throw DatasetValidationException(issues)
        return DatasetLoad.Failed(issues)
    }

    /** WORD-005: enough words, and enough placement-eligible words, at every level. */
    private fun checkMinimums(levels: List<LevelInfo>, words: List<Word>, limits: DatasetLimits): List<DatasetIssue> {
        val issues = mutableListOf<DatasetIssue>()
        val byLevel = words.groupBy { it.level }
        for (level in levels.map { it.level }.sorted()) {
            val atLevel = byLevel[level].orEmpty()
            if (atLevel.size < limits.minWordsPerLevel) {
                issues += DatasetIssue(null, "WORD-005", "level $level has ${atLevel.size} words, fewer than ${limits.minWordsPerLevel}")
            }
            val eligible = atLevel.count { it.placementEligible }
            if (eligible < limits.minPlacementEligiblePerLevel) {
                issues += DatasetIssue(
                    null,
                    "WORD-005",
                    "level $level has $eligible placement-eligible words, fewer than ${limits.minPlacementEligiblePerLevel}",
                )
            }
        }
        return issues
    }

    /** WORD-002: exactly [LEVEL_COUNT] levels, 1 to 15 once each, on the fixed Zipf bands. */
    private fun parseLevels(element: JsonElement?, issues: MutableList<DatasetIssue>): List<LevelInfo>? {
        val array = element as? JsonArray
        if (array == null) {
            issues += DatasetIssue(null, "WORD-002", "levels must be an array")
            return null
        }
        val before = issues.size
        if (array.size != LEVEL_COUNT) issues += DatasetIssue(null, "WORD-002", "levels must hold exactly $LEVEL_COUNT entries, has ${array.size}")
        val levels = mutableListOf<LevelInfo>()
        array.forEachIndexed { index, item ->
            val o = item as? JsonObject
            val level = o?.int("level")
            val name = o?.string("name")
            val cefr = o?.string("cefr")
            val zipfMin = o?.number("zipfMin")
            val zipfMax = o?.number("zipfMax")
            if (o == null || level == null || name.isNullOrEmpty() || cefr.isNullOrEmpty() || zipfMin == null || zipfMax == null) {
                issues += DatasetIssue(null, "WORD-002", "levels[$index] needs level, name, cefr, zipfMin and zipfMax")
                return@forEachIndexed
            }
            if (level !in 1..LEVEL_COUNT) {
                issues += DatasetIssue(null, "WORD-002", "levels[$index] has level $level, outside 1..$LEVEL_COUNT")
                return@forEachIndexed
            }
            val (min, max) = expectedBand(level)
            if (abs(zipfMin - min) > BAND_EPSILON || abs(zipfMax - max) > BAND_EPSILON) {
                issues += DatasetIssue(null, "WORD-002", "level $level's band must be $min to $max, is $zipfMin to $zipfMax")
            }
            levels += LevelInfo(level, name, cefr, zipfMin, zipfMax)
        }
        val numbers = levels.map { it.level }
        if (numbers.toSet().size != numbers.size) issues += DatasetIssue(null, "WORD-002", "a level number appears more than once")
        return if (issues.size == before) levels else null
    }

    /** WORD-003: tags with unique well-formed ids, a group, and the four register tags. */
    private fun parseTags(element: JsonElement?, issues: MutableList<DatasetIssue>): List<TagInfo>? {
        val array = element as? JsonArray
        if (array == null) {
            issues += DatasetIssue(null, "WORD-003", "tags must be an array")
            return null
        }
        val before = issues.size
        val tags = mutableListOf<TagInfo>()
        array.forEachIndexed { index, item ->
            val o = item as? JsonObject
            val id = o?.string("id")
            val label = o?.string("label")
            val group = o?.string("group")?.let { TagGroup.fromJson(it) }
            if (id == null || !TAG_ID.matches(id) || label.isNullOrEmpty() || group == null) {
                issues += DatasetIssue(null, "WORD-003", "tags[$index] needs an id matching [a-z][a-z0-9-]*, a label and a group of topic or register")
                return@forEachIndexed
            }
            tags += TagInfo(id, label, group)
        }
        val ids = tags.map { it.id }
        if (ids.toSet().size != ids.size) issues += DatasetIssue(null, "WORD-003", "a tag id appears more than once")
        for (register in RegisterTags.ALL) {
            if (tags.none { it.id == register && it.group == TagGroup.REGISTER }) {
                issues += DatasetIssue(null, "WORD-003", "the register tag \"$register\" is missing")
            }
        }
        return if (issues.size == before) tags else null
    }

    /** WORD-004 for one word; adds its problems to [issues] and returns the word when it has none. */
    private fun parseWord(
        element: JsonElement,
        index: Int,
        levels: Map<Int, LevelInfo>,
        tagIds: Set<String>,
        issues: MutableList<DatasetIssue>,
    ): Word? {
        val o = element as? JsonObject
        if (o == null) {
            issues += DatasetIssue("words[$index]", "WORD-004", "is not an object")
            return null
        }
        val id = o.string("id")
        val who = if (id.isNullOrEmpty()) "words[$index]" else id
        fun fail(message: String) {
            issues += DatasetIssue(who, "WORD-004", message)
        }
        if (id.isNullOrEmpty()) fail("id must be a non-empty string")
        val headword = o.string("word")
        if (headword.isNullOrBlank()) fail("word must be a non-empty string")
        val level = o.int("level")
        val levelInfo = level?.let { levels[it] }
        if (levelInfo == null) fail("level must be 1..$LEVEL_COUNT")
        // WORD-004: a demoted transparent derivative names the level its frequency gives it, and
        // its zipf is checked against that level's band instead.
        val frequencyElement = o["frequencyLevel"]
        var bandInfo = levelInfo
        if (frequencyElement != null && frequencyElement !is JsonNull) {
            val frequencyLevel = o.int("frequencyLevel")
            val frequencyInfo = frequencyLevel?.let { levels[it] }
            if (level == null || frequencyInfo == null || frequencyInfo.level - level !in 1..MAX_DEMOTION) {
                fail("frequencyLevel must be omitted or 1 to $MAX_DEMOTION levels above level")
                bandInfo = null
            } else {
                bandInfo = frequencyInfo
            }
        }
        val zipf = o.number("zipf")
        if (zipf == null || zipf < ZIPF_MIN || zipf >= ZIPF_CAP) {
            fail("zipf must be a number with $ZIPF_MIN <= zipf < $ZIPF_CAP")
        } else if (bandInfo != null && (zipf < bandInfo.zipfMin || zipf >= bandInfo.zipfMax)) {
            fail("zipf $zipf is outside level ${bandInfo.level}'s band ${bandInfo.zipfMin} to ${bandInfo.zipfMax}")
        }
        val pos = o.string("pos")
        if (pos == null || pos !in PartsOfSpeech.ALL) fail("pos must be one of ${PartsOfSpeech.ALL.joinToString()}")
        val ipaElement = o["ipa"]
        val ipa = if (ipaElement == null || ipaElement is JsonNull) null else o.string("ipa")
        if (ipaElement != null && ipaElement !is JsonNull && ipa.isNullOrEmpty()) fail("ipa must be omitted or a non-empty string")
        val definition = o.string("definition")
        if (definition.isNullOrBlank()) {
            fail("definition must be a non-empty string")
        } else if (!headword.isNullOrBlank() && WordForms.containsWholeWord(definition, headword)) {
            fail("definition contains the headword \"$headword\"")
        }
        val otherDefinitions = o.array("otherDefinitions")?.strings()
        if (otherDefinitions == null || otherDefinitions.size > MAX_OTHER_DEFINITIONS) {
            fail("otherDefinitions must be 0 to $MAX_OTHER_DEFINITIONS strings")
        }
        val formsElement = o["forms"]
        val forms = if (formsElement == null || formsElement is JsonNull) emptyList() else (formsElement as? JsonArray)?.strings()
        if (forms == null) fail("forms must be omitted or an array of strings")
        val examples = parseExamples(o["examples"], headword, forms.orEmpty(), tagIds, ::fail)
        val usageTip = o.string("usageTip")
        if (usageTip.isNullOrBlank()) fail("usageTip must be a non-empty string")
        val synonyms = o.array("synonyms")?.strings()
        if (synonyms == null || synonyms.size > MAX_SYNONYMS) fail("synonyms must be 0 to $MAX_SYNONYMS strings")
        val tags = o.array("tags")?.strings()
        if (tags == null || tags.isEmpty()) {
            fail("tags must be one or more tag ids")
        } else {
            tags.filter { it !in tagIds }.forEach { fail("tag \"$it\" does not exist") }
        }
        val placementEligible = o.bool("placementEligible")
        if (placementEligible == null) fail("placementEligible must be true or false")

        if (issues.any { it.wordId == who }) return null
        return Word(
            id = id!!,
            word = headword!!,
            level = level!!,
            zipf = zipf!!,
            pos = pos!!,
            ipa = ipa,
            definition = definition!!,
            otherDefinitions = otherDefinitions!!,
            forms = forms!!,
            examples = examples!!,
            usageTip = usageTip!!,
            synonyms = synonyms!!,
            tags = tags!!,
            placementEligible = placementEligible!!,
        )
    }

    private fun parseExamples(
        element: JsonElement?,
        headword: String?,
        forms: List<String>,
        tagIds: Set<String>,
        fail: (String) -> Unit,
    ): List<Example>? {
        val array = element as? JsonArray
        if (array == null || array.size < MIN_EXAMPLES || array.size > MAX_EXAMPLES) {
            fail("examples must hold $MIN_EXAMPLES to $MAX_EXAMPLES entries")
            return null
        }
        val examples = mutableListOf<Example>()
        var ok = true
        array.forEachIndexed { index, item ->
            val o = item as? JsonObject
            val text = o?.string("text")
            val contexts = o?.array("contexts")?.strings()
            if (text.isNullOrBlank() || contexts == null) {
                fail("examples[$index] needs text and a contexts array of tag ids")
                ok = false
                return@forEachIndexed
            }
            if (!headword.isNullOrBlank() && WordForms.findOccurrence(text, headword, forms) == null) {
                fail("examples[$index] does not contain \"$headword\", a regular inflection or one of its forms")
                ok = false
            }
            contexts.filter { it !in tagIds }.forEach {
                fail("examples[$index] context \"$it\" does not exist")
                ok = false
            }
            examples += Example(text, contexts)
        }
        return if (ok) examples else null
    }

    /**
     * WORD-001: each attribution entry is a line of text, or an object `{name, license?, note?,
     * url?}` shown as one line "name · license · note · url" (absent parts left out). Null when an
     * entry is neither.
     */
    private fun attributionLines(array: JsonArray): List<String>? = array.map { item ->
        when {
            item is JsonPrimitive && item.isString -> item.content
            item is JsonObject -> {
                val name = item.string("name")
                if (name.isNullOrBlank()) return null
                listOf(name, item.string("license"), item.string("note"), item.string("url"))
                    .filterNot { it.isNullOrBlank() }
                    .joinToString(" · ")
            }
            else -> return null
        }
    }

    private fun JsonObject.primitive(key: String): JsonPrimitive? = this[key] as? JsonPrimitive

    private fun JsonObject.string(key: String): String? = primitive(key)?.takeIf { it.isString }?.content

    private fun JsonObject.int(key: String): Int? = primitive(key)?.takeIf { !it.isString }?.intOrNull

    private fun JsonObject.number(key: String): Double? = primitive(key)?.takeIf { !it.isString }?.doubleOrNull

    private fun JsonObject.bool(key: String): Boolean? = primitive(key)?.takeIf { !it.isString }?.booleanOrNull

    private fun JsonObject.array(key: String): JsonArray? = this[key] as? JsonArray

    private fun JsonArray.strings(): List<String>? = map { item ->
        (item as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
    }
}
