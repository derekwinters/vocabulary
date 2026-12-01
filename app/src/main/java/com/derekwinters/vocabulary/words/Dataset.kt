package com.derekwinters.vocabulary.words

import kotlinx.serialization.Serializable

/** The parts of speech a word may have (WORD-004). */
object PartsOfSpeech {
    const val NOUN = "noun"
    const val VERB = "verb"
    const val ADJECTIVE = "adjective"
    const val ADVERB = "adverb"

    val ALL: Set<String> = setOf(NOUN, VERB, ADJECTIVE, ADVERB)
}

/** A tag's group (WORD-003). */
enum class TagGroup(val json: String) {
    TOPIC("topic"),
    REGISTER("register"),
    ;

    companion object {
        fun fromJson(value: String): TagGroup? = entries.firstOrNull { it.json == value }
    }
}

/** The four register tags every word list has (WORD-003). */
object RegisterTags {
    const val CASUAL = "casual"
    const val FORMAL = "formal"
    const val WRITTEN = "written"
    const val SLANG = "slang"

    val ALL: List<String> = listOf(CASUAL, FORMAL, WRITTEN, SLANG)
}

/** One level of the scale (WORD-002). */
data class LevelInfo(
    val level: Int,
    val name: String,
    val cefr: String,
    val zipfMin: Double,
    val zipfMax: Double,
) {
    /** WORD-012: "Level 6 · B2 · Advanced". */
    val label: String get() = "Level $level · $cefr · $name"

    /** The short form used in Settings subtitles, "Level 6 · B2" (SETTINGS-001). */
    val shortLabel: String get() = "Level $level · $cefr"
}

/** A tag (WORD-003). */
data class TagInfo(
    val id: String,
    val label: String,
    val group: TagGroup,
)

/** An example sentence and the context tags it suits (WORD-004). */
@Serializable
data class Example(
    val text: String,
    val contexts: List<String> = emptyList(),
)

/** One word of the list (WORD-004). */
data class Word(
    val id: String,
    val word: String,
    val level: Int,
    val zipf: Double,
    val pos: String,
    val ipa: String?,
    val definition: String,
    val otherDefinitions: List<String>,
    val forms: List<String>,
    val examples: List<Example>,
    val usageTip: String,
    val synonyms: List<String>,
    val tags: List<String>,
    val placementEligible: Boolean,
) {
    /** The snapshot stored with every user record that refers to this word (WORD-010). */
    fun snapshot(): WordSnapshot = WordSnapshot(id, word, pos, level, definition)
}

/**
 * A reference to a word as it was when a user record was written: its id plus a snapshot of its
 * text, part of speech, level and definition (WORD-010, BACKUP-001). User records never point at
 * the dataset tables with a foreign key, so a word changed or removed by a new word list still
 * shows as it was.
 */
@Serializable
data class WordSnapshot(
    val id: String,
    val word: String,
    val pos: String,
    val level: Int,
    val definition: String,
)

/** The whole bundled word list (WORD-001). */
data class Dataset(
    val schemaVersion: Int,
    val datasetVersion: String,
    val license: String,
    val attribution: List<String>,
    val levels: List<LevelInfo>,
    val tags: List<TagInfo>,
    val words: List<Word>,
)
