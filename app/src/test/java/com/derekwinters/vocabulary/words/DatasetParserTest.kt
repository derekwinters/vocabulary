package com.derekwinters.vocabulary.words

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Requirement IDs refer to docs/spec/words.md. */
class DatasetParserTest {

    private val limits = WordFixtures.LIMITS

    private fun lenient(json: String, limits: DatasetLimits = this.limits): DatasetLoad =
        DatasetParser.load(json, strict = false, limits = limits)

    /** Low enough that dropping one word never trips WORD-005. */
    private val dropLimits = DatasetLimits(minWordsPerLevel = 1, minPlacementEligiblePerLevel = 1)

    private fun strictFailure(json: String): DatasetValidationException {
        try {
            DatasetParser.load(json, strict = true, limits = limits)
        } catch (e: DatasetValidationException) {
            return e
        }
        fail("expected a DatasetValidationException")
        throw AssertionError()
    }

    /** Asserts that the change drops word [id] in a release load, and only that word, citing [rule]. */
    private fun assertDropped(json: String, id: String, rule: String = "WORD-004") {
        val load = lenient(json, dropLimits)
        assertTrue("expected Loaded, got $load", load is DatasetLoad.Loaded)
        load as DatasetLoad.Loaded
        assertNull(load.dataset.words.firstOrNull { it.id == id })
        assertEquals(WordFixtures.words.size - 1, load.dataset.words.size)
        assertTrue(load.dropped.toString(), load.dropped.isNotEmpty() && load.dropped.all { it.wordId == id && it.rule == rule })
        val e = strictFailure(json)
        assertTrue(e.message!!, e.message!!.contains(id) && e.message!!.contains(rule))
    }

    private fun assertFileFails(json: String, rule: String) {
        val load = lenient(json)
        assertTrue("expected Failed, got $load", load is DatasetLoad.Failed)
        assertTrue((load as DatasetLoad.Failed).issues.toString(), load.issues.any { it.rule == rule })
        assertTrue(strictFailure(json).issues.any { it.rule == rule })
    }

    // WORD-001, WORD-006: the fixture loads strictly with every field.
    @Test
    fun fixtureLoadsStrictly() {
        val d = WordFixtures.dataset
        assertEquals(1, d.schemaVersion)
        assertEquals("CC BY-SA 4.0", d.license)
        assertTrue(d.attribution.isNotEmpty())
        assertEquals((1..15).toList(), d.levels.map { it.level })
        assertEquals(150, d.words.size)
        assertTrue(d.tags.any { it.id == "casual" && it.group == TagGroup.REGISTER })
        val abet = WordFixtures.word("abet")
        assertEquals(listOf("abetted", "abetting"), abet.forms)
        assertEquals(PartsOfSpeech.VERB, abet.pos)
        assertEquals(listOf("food", "family"), abet.examples[0].contexts)
        assertTrue(WordFixtures.word("able").forms.isEmpty())
    }

    // WORD-006 invariant: unknown fields are ignored at every level of the file.
    @Test
    fun unknownFieldsAreIgnoredEverywhere() {
        val json = WordFixtures.mutate { root ->
            root["futureTopLevel"] = JsonObject(mapOf("x" to JsonPrimitive(1)))
            root["levels"] = JsonArray(root.getValue("levels").jsonArray.map { JsonObject(it.jsonObject + ("colour" to JsonPrimitive("red"))) })
            root["tags"] = JsonArray(root.getValue("tags").jsonArray.map { JsonObject(it.jsonObject + ("icon" to JsonPrimitive("star"))) })
            root["words"] = JsonArray(
                root.getValue("words").jsonArray.map { w ->
                    val examples = w.jsonObject.getValue("examples").jsonArray.map { JsonObject(it.jsonObject + ("audio" to JsonPrimitive("a.ogg"))) }
                    JsonObject(w.jsonObject + mapOf("examples" to JsonArray(examples), "frequencyRank" to JsonPrimitive(12)))
                },
            )
        }
        val load = DatasetParser.load(json, strict = true, limits = limits) as DatasetLoad.Loaded
        assertEquals(150, load.dataset.words.size)
        assertTrue(load.dropped.isEmpty())
    }

    // WORD-001, WORD-007: a schemaVersion other than 1 is a load failure.
    @Test
    fun otherSchemaVersionFails() = assertFileFails(WordFixtures.mutate { it["schemaVersion"] = JsonPrimitive(2) }, "WORD-001")

    // WORD-001: datasetVersion must be non-empty.
    @Test
    fun emptyDatasetVersionFails() = assertFileFails(WordFixtures.mutate { it["datasetVersion"] = JsonPrimitive("") }, "WORD-001")

    // WORD-001: at least one attribution line.
    @Test
    fun missingAttributionFails() = assertFileFails(WordFixtures.mutate { it["attribution"] = JsonArray(emptyList()) }, "WORD-001")

    // WORD-007: a file that is not JSON fails as a whole.
    @Test
    fun malformedJsonFails() = assertFileFails("{ not json", "WORD-001")

    // WORD-002: exactly fifteen levels.
    @Test
    fun fourteenLevelsFail() = assertFileFails(
        WordFixtures.mutate { root -> root["levels"] = JsonArray(root.getValue("levels").jsonArray.drop(1)) },
        "WORD-002",
    )

    // WORD-002: the bands are fixed.
    @Test
    fun wrongBandFails() = assertFileFails(
        WordFixtures.mutate { root ->
            root["levels"] = JsonArray(
                root.getValue("levels").jsonArray.map {
                    val o = it.jsonObject
                    if (o["level"] == JsonPrimitive(6)) JsonObject(o + ("zipfMin" to JsonPrimitive(2.9))) else o
                },
            )
        },
        "WORD-002",
    )

    // WORD-002: expected bands. Level 1 is Zipf 4.2 up to the cap, levels 2 and 3 are 0.4 wide,
    // levels 4 to 15 are 0.2 wide down to wordfreq's floor of 1.0.
    @Test
    fun expectedBands() {
        fun assertBand(level: Int, min: Double, max: Double) {
            val (lo, hi) = DatasetParser.expectedBand(level)
            assertEquals("level $level min", min, lo, 1e-9)
            assertEquals("level $level max", max, hi, 1e-9)
        }
        assertBand(1, 4.2, 8.0)
        assertBand(2, 3.8, 4.2)
        assertBand(3, 3.4, 3.8)
        assertBand(4, 3.2, 3.4)
        assertBand(6, 2.8, 3.0)
        assertBand(10, 2.0, 2.2)
        assertBand(14, 1.2, 1.4)
        assertBand(15, 1.0, 1.2)
        assertEquals(DatasetParser.ZIPF_MIN, DatasetParser.expectedBand(15).first, 1e-9)
        for (level in 2..15) {
            assertEquals(DatasetParser.expectedBand(level - 1).first, DatasetParser.expectedBand(level).second, 1e-9)
        }
    }

    // WORD-002: the fixture carries the dataset's names for the two rarest levels.
    @Test
    fun rarestLevelsHaveNames() {
        val byLevel = WordFixtures.dataset.levels.associateBy { it.level }
        assertEquals("Scholarly", byLevel.getValue(14).name)
        assertEquals("Lexicographer", byLevel.getValue(15).name)
        assertEquals("C2+", byLevel.getValue(15).cefr)
    }

    // WORD-004, WORD-013: a demoted transparent derivative ("amateurish", Zipf in level 8's band,
    // placed two levels easier at level 6) loads, its zipf checked against its frequencyLevel's band.
    @Test
    fun demotedDerivativeLoads() {
        val word = WordFixtures.word("amateurish")
        assertEquals(6, word.level)
        val (min8, max8) = DatasetParser.expectedBand(8)
        assertTrue(word.zipf >= min8 && word.zipf < max8)
    }

    // WORD-004: without its frequencyLevel, the demoted word's zipf is outside its level's band.
    @Test
    fun demotedDerivativeWithoutFrequencyLevelIsDropped() =
        assertDropped(WordFixtures.mutateWord("amateurish") { it.remove("frequencyLevel") }, "amateurish")

    // WORD-004, WORD-013 invariant: frequencyLevel is 1 to 4 levels above the word's level,
    // never the same or below, never five.
    @Test
    fun frequencyLevelOutOfRangeIsDropped() {
        assertDropped(WordFixtures.mutateWord("amateurish") { it["frequencyLevel"] = JsonPrimitive(11) }, "amateurish")
        assertDropped(WordFixtures.mutateWord("amateurish") { it["frequencyLevel"] = JsonPrimitive(6) }, "amateurish")
        assertDropped(WordFixtures.mutateWord("amateurish") { it["frequencyLevel"] = JsonPrimitive("8") }, "amateurish")
    }

    // WORD-004: a frequencyLevel of null counts as omitted.
    @Test
    fun nullFrequencyLevelIsOmitted() {
        val d = WordFixtures.load(WordFixtures.mutateWord("able") { it["frequencyLevel"] = JsonNull })
        assertEquals(1, d.words.first { it.id == "able" }.level)
    }

    // WORD-003: the four register tags always exist.
    @Test
    fun missingRegisterTagFails() = assertFileFails(
        WordFixtures.mutate { root ->
            root["tags"] = JsonArray(root.getValue("tags").jsonArray.filter { it.jsonObject["id"] != JsonPrimitive("slang") })
        },
        "WORD-003",
    )

    // WORD-003: tag ids match [a-z][a-z0-9-]*.
    @Test
    fun badTagIdFails() = assertFileFails(
        WordFixtures.mutate { root ->
            root["tags"] = JsonArray(
                root.getValue("tags").jsonArray + JsonObject(mapOf("id" to JsonPrimitive("Bad Tag"), "label" to JsonPrimitive("Bad"), "group" to JsonPrimitive("topic"))),
            )
        },
        "WORD-003",
    )

    // WORD-003: tag ids are unique.
    @Test
    fun duplicateTagFails() = assertFileFails(
        WordFixtures.mutate { root ->
            val tags = root.getValue("tags").jsonArray
            root["tags"] = JsonArray(tags + tags[0])
        },
        "WORD-003",
    )

    // WORD-004: the definition never contains the headword (whole word, any case).
    @Test
    fun definitionWithHeadwordIsDropped() =
        assertDropped(WordFixtures.mutateWord("admire") { it["definition"] = JsonPrimitive("think highly of; Admire it all day") }, "admire")

    // WORD-004: a headword inside a longer word is not a whole-word match.
    @Test
    fun definitionWithHeadwordInsideAnotherWordLoads() {
        val json = WordFixtures.mutateWord("able") { it["definition"] = JsonPrimitive("capable of doing something") }
        val load = lenient(json) as DatasetLoad.Loaded
        assertTrue(load.dropped.isEmpty())
    }

    // WORD-004: an example must contain the headword, a regular inflection or a form.
    @Test
    fun exampleWithoutTheWordIsDropped() = assertDropped(
        WordFixtures.mutateWord("able") {
            it["examples"] = JsonArray(listOf(JsonObject(mapOf("text" to JsonPrimitive("Nothing to see here."), "contexts" to JsonArray(emptyList())))))
        },
        "able",
    )

    // WORD-004: irregular forms count as the word ("backbit" for backbite), only when listed.
    // The fixture holds no word with an irregular form, so one fixture entry is turned into
    // "backbite" with its listed forms.
    @Test
    fun irregularFormsCount() {
        val onlyForm = JsonArray(listOf(JsonObject(mapOf("text" to JsonPrimitive("He backbit his whole team."), "contexts" to JsonArray(emptyList())))))
        val forms = JsonArray(listOf(JsonPrimitive("backbit"), JsonPrimitive("backbitten")))
        val asBackbite: (MutableMap<String, JsonElement>) -> Unit = {
            it["word"] = JsonPrimitive("backbite")
            it["forms"] = forms
            it["examples"] = onlyForm
        }
        val withForms = WordFixtures.mutateWord("abet", asBackbite)
        assertTrue((lenient(withForms) as DatasetLoad.Loaded).dropped.isEmpty())
        assertDropped(WordFixtures.mutateWord("abet") { asBackbite(it); it.remove("forms") }, "abet")
    }

    // WORD-004: forms is optional, but must be an array of strings when present.
    @Test
    fun formsOfTheWrongTypeAreDropped() =
        assertDropped(WordFixtures.mutateWord("able") { it["forms"] = JsonPrimitive("helped") }, "able")

    // WORD-004: 1 to 5 examples.
    @Test
    fun noExamplesIsDropped() = assertDropped(WordFixtures.mutateWord("able") { it["examples"] = JsonArray(emptyList()) }, "able")

    @Test
    fun sixExamplesIsDropped() = assertDropped(
        WordFixtures.mutateWord("able") { w ->
            val one = w.getValue("examples").jsonArray[0]
            w["examples"] = JsonArray(List(6) { one })
        },
        "able",
    )

    // WORD-004: at most 5 other definitions and 8 synonyms.
    @Test
    fun tooManyOtherDefinitionsIsDropped() =
        assertDropped(WordFixtures.mutateWord("able") { it["otherDefinitions"] = JsonArray(List(6) { JsonPrimitive("x") }) }, "able")

    @Test
    fun tooManySynonymsIsDropped() =
        assertDropped(WordFixtures.mutateWord("able") { it["synonyms"] = JsonArray(List(9) { JsonPrimitive("x") }) }, "able")

    // WORD-004: every tag id a word references exists, and it has at least one.
    @Test
    fun unknownTagIsDropped() =
        assertDropped(WordFixtures.mutateWord("able") { it["tags"] = JsonArray(listOf(JsonPrimitive("gardening"))) }, "able")

    @Test
    fun noTagsIsDropped() = assertDropped(WordFixtures.mutateWord("able") { it["tags"] = JsonArray(emptyList()) }, "able")

    // WORD-006: every tag id an example references exists.
    @Test
    fun unknownExampleContextIsDropped() = assertDropped(
        WordFixtures.mutateWord("able") { w ->
            val first = w.getValue("examples").jsonArray[0].jsonObject
            w["examples"] = JsonArray(listOf(JsonObject(first + ("contexts" to JsonArray(listOf(JsonPrimitive("gardening")))))))
        },
        "able",
    )

    // WORD-004: the zipf value lies in its level's band.
    @Test
    fun zipfOutsideItsBandIsDropped() = assertDropped(WordFixtures.mutateWord("able") { it["zipf"] = JsonPrimitive(4.1) }, "able")

    @Test
    fun zipfAtTheCapIsDropped() = assertDropped(WordFixtures.mutateWord("able") { it["zipf"] = JsonPrimitive(8.0) }, "able")

    // WORD-004: pos is one of four values.
    @Test
    fun unknownPosIsDropped() = assertDropped(WordFixtures.mutateWord("able") { it["pos"] = JsonPrimitive("interjection") }, "able")

    // WORD-004: ipa is omitted or non-empty; null counts as omitted.
    @Test
    fun emptyIpaIsDropped() = assertDropped(WordFixtures.mutateWord("able") { it["ipa"] = JsonPrimitive("") }, "able")

    @Test
    fun ipaIsKept() {
        val d = WordFixtures.load(WordFixtures.mutateWord("able") { it["ipa"] = JsonPrimitive("/hɛlp/") })
        assertEquals("/hɛlp/", d.words.first { it.id == "able" }.ipa)
        val n = WordFixtures.load(WordFixtures.mutateWord("able") { it["ipa"] = JsonNull })
        assertNull(n.words.first { it.id == "able" }.ipa)
    }

    // WORD-004: placementEligible is required.
    @Test
    fun missingPlacementEligibleIsDropped() = assertDropped(WordFixtures.mutateWord("able") { it.remove("placementEligible") }, "able")

    // WORD-004: usageTip is required.
    @Test
    fun blankUsageTipIsDropped() = assertDropped(WordFixtures.mutateWord("able") { it["usageTip"] = JsonPrimitive(" ") }, "able")

    // WORD-004, WORD-006: ids are unique; the later duplicate is dropped.
    @Test
    fun duplicateIdIsDropped() {
        val json = WordFixtures.mutate { root ->
            val words = root.getValue("words").jsonArray
            val copy = JsonObject(words[2].jsonObject + ("id" to JsonPrimitive("able")))
            root["words"] = JsonArray(words + copy)
        }
        val load = lenient(json, dropLimits) as DatasetLoad.Loaded
        assertEquals(150, load.dataset.words.size)
        assertEquals("able", load.dataset.words.first { it.id == "able" }.word)
        assertEquals(listOf("able"), load.dropped.map { it.wordId }.distinct())
        assertTrue(load.dropped.any { it.message == "id is not unique" })
    }

    // WORD-004: word + pos is unique, case-insensitive.
    @Test
    fun duplicateWordAndPosIsDropped() {
        val json = WordFixtures.mutate { root ->
            val words = root.getValue("words").jsonArray
            val copy = JsonObject(words[1].jsonObject + mapOf("id" to JsonPrimitive("able-2"), "word" to JsonPrimitive("ABLE")))
            root["words"] = JsonArray(words + copy)
        }
        val load = lenient(json, dropLimits) as DatasetLoad.Loaded
        assertEquals(listOf("able-2"), load.dropped.map { it.wordId })
    }

    // WORD-007: a debug load names every failing word and rule.
    @Test
    fun strictFailureNamesEveryWord() {
        val json = WordFixtures.mutate { root ->
            root["words"] = JsonArray(
                root.getValue("words").jsonArray.map { w ->
                    val o = w.jsonObject
                    when (o["id"]) {
                        JsonPrimitive("able") -> JsonObject(o + ("pos" to JsonPrimitive("x")))
                        JsonPrimitive("admire") -> JsonObject(o + ("tags" to JsonArray(emptyList())))
                        else -> o
                    }
                },
            )
        }
        val e = strictFailure(json)
        assertEquals(setOf("able", "admire"), e.issues.mapNotNull { it.wordId }.toSet())
        assertTrue(e.message!!.contains("able: WORD-004"))
        assertTrue(e.message!!.contains("admire: WORD-004"))
    }

    // WORD-001: attribution lines are strings, or {name, license, note, url} objects shown as one line.
    @Test
    fun attributionEntries() {
        val json = WordFixtures.mutate {
            it["attribution"] = JsonArray(
                listOf(
                    JsonPrimitive("A plain line"),
                    JsonObject(mapOf("name" to JsonPrimitive("wordfreq"), "license" to JsonPrimitive("CC BY-SA 4.0"), "extra" to JsonPrimitive(1))),
                ),
            )
        }
        assertEquals(listOf("A plain line", "wordfreq · CC BY-SA 4.0"), WordFixtures.load(json).attribution)
        assertFileFails(WordFixtures.mutate { it["attribution"] = JsonArray(listOf(JsonObject(mapOf("url" to JsonPrimitive("x"))))) }, "WORD-001")
        assertFileFails(WordFixtures.mutate { it["attribution"] = JsonArray(listOf(JsonPrimitive(3))) }, "WORD-001")
        assertTrue(WordFixtures.dataset.attribution.first().startsWith("wordfreq"))
    }

    // WORD-005: every level needs enough words and placement-eligible words.
    @Test
    fun tooFewWordsAtALevelFails() {
        val tight = DatasetLimits(minWordsPerLevel = 11, minPlacementEligiblePerLevel = 1)
        val load = DatasetParser.load(WordFixtures.text, strict = false, limits = tight)
        assertTrue(load is DatasetLoad.Failed)
        assertTrue((load as DatasetLoad.Failed).issues.all { it.rule == "WORD-005" })
        try {
            DatasetParser.load(WordFixtures.text, strict = true, limits = tight)
            fail("expected a DatasetValidationException")
        } catch (e: DatasetValidationException) {
            assertEquals(15, e.issues.size)
        }
    }

    @Test
    fun tooFewPlacementEligibleWordsFails() {
        val json = WordFixtures.mutateWord("able") { it["placementEligible"] = JsonPrimitive(false) }
        val load = lenient(json)
        assertTrue(load is DatasetLoad.Failed)
        assertTrue((load as DatasetLoad.Failed).issues.single().message.contains("level 1 has 9 placement-eligible"))
    }

    // WORD-007: in a release build dropping a word can still leave WORD-005 unmet: a full failure.
    @Test
    fun droppingBelowTheMinimumFails() {
        val json = WordFixtures.mutateWord("able") { it["pos"] = JsonPrimitive("x") }
        val load = lenient(json)
        assertTrue(load is DatasetLoad.Failed)
        val issues = (load as DatasetLoad.Failed).issues
        assertTrue(issues.any { it.rule == "WORD-005" })
        assertTrue(issues.any { it.wordId == "able" })
    }

    // WORD-005: the spec's own minimums are 150 and 30.
    @Test
    fun specLimits() {
        assertEquals(150, DatasetLimits.SPEC.minWordsPerLevel)
        assertEquals(30, DatasetLimits.SPEC.minPlacementEligiblePerLevel)
        assertFalse(DatasetParser.load(WordFixtures.text, strict = false) is DatasetLoad.Loaded)
    }
}
