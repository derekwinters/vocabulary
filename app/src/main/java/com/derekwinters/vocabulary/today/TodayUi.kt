package com.derekwinters.vocabulary.today

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import com.derekwinters.vocabulary.data.VocabularyRepository
import com.derekwinters.vocabulary.data.WordRecordEntity
import com.derekwinters.vocabulary.data.answered
import com.derekwinters.vocabulary.data.isPractice
import com.derekwinters.vocabulary.data.knewIt
import com.derekwinters.vocabulary.data.knewItOffered
import com.derekwinters.vocabulary.data.snapshot
import com.derekwinters.vocabulary.words.LevelInfo
import com.derekwinters.vocabulary.words.TagInfo
import com.derekwinters.vocabulary.words.Word
import com.derekwinters.vocabulary.words.WordForms
import com.derekwinters.vocabulary.words.WordSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import java.time.LocalDate

/** TODAY-002: the question for a word of the day or practice word, as stored (SELECT-008). */
data class QuizUi(
    val recordId: Long,
    val practice: Boolean,
    val word: String,
    val pos: String,
    val level: Int,
    val options: List<String>,
)

/** TODAY-003: how the word was answered. */
enum class AnswerKind { CORRECT, WRONG, DONT_KNOW }

/**
 * TODAY-003: the answer shown at the top of the revealed card. [chosenDefinition] is null for
 * "I don't know"; [rightDefinition] is highlighted.
 */
data class AnswerUi(
    val kind: AnswerKind,
    val chosenDefinition: String?,
    val rightDefinition: String,
)

/** TODAY-014: "I already knew this" on the card: not offered, offered, or tapped. */
enum class KnewItUi { NONE, OFFERED, KNOWN }

/**
 * TODAY-005: a shown example. [highlight] is the headword's occurrence (WORD-004), null if the
 * text has none; [matchedContexts] are the labels of the user's contexts it matched.
 */
data class ExampleUi(
    val text: String,
    val highlight: IntRange?,
    val matchedContexts: List<String>,
)

/**
 * TODAY-004: everything the revealed card shows, in its order. Fields the word list no longer has
 * (WORD-011) are null or empty, so only the snapshot shows.
 */
data class WordCardUi(
    val recordId: Long,
    val practice: Boolean,
    val answer: AnswerUi,
    val word: String,
    val ipa: String?,
    val pos: String,
    val levelLabel: String,
    val definition: String,
    val otherDefinitions: List<String>,
    val examples: List<ExampleUi>,
    val usageTip: String?,
    val synonyms: List<String>,
    /** WHY-002: the selection trace "Why this word?" opens; null hides it. */
    val traceId: Long?,
    /** The word as stored, for the vote controls (TAG-001). */
    val snapshot: WordSnapshot,
    /** TODAY-014: whether "I already knew this" is offered, or was tapped. */
    val knewIt: KnewItUi = KnewItUi.NONE,
)

/** TODAY-001, TODAY-007, TODAY-012: what the Today and practice screens show. */
sealed interface WordUiState {
    data object Loading : WordUiState

    /** TODAY-007: no word can be chosen (WORD-007). */
    data object Unavailable : WordUiState

    data class Quiz(val date: LocalDate, val quiz: QuizUi) : WordUiState

    data class Revealed(val date: LocalDate, val card: WordCardUi) : WordUiState
}

/** Pure builders of the Today and practice UI state from stored records and the word list. */
object TodayCards {

    /** TODAY-002: the stored options, in stored order. */
    fun quiz(record: WordRecordEntity): QuizUi = QuizUi(
        recordId = record.id,
        practice = record.isPractice,
        word = record.word,
        pos = record.pos,
        level = record.wordLevel,
        options = record.options.map { it.definition },
    )

    /** WORD-012: "Level 5 · B2 · Confident", or "Level 5" when the scale lacks the level. */
    fun levelLabel(level: Int, levels: List<LevelInfo>): String =
        levels.firstOrNull { it.level == level }?.label ?: "Level $level"

    /**
     * TODAY-005: up to three examples ranked by [ExampleRanking] for [contexts], each with the
     * headword (or an inflection or listed form, WORD-004) located and its matched contexts named
     * by their [tags] labels.
     */
    fun examples(word: Word, contexts: List<String>, tags: List<TagInfo>): List<ExampleUi> {
        val labels = tags.associate { it.id to it.label }
        return ExampleRanking.rank(word.examples, contexts).map { ranked ->
            ExampleUi(
                text = ranked.example.text,
                highlight = WordForms.findOccurrence(ranked.example.text, word.word, word.forms),
                matchedContexts = ranked.matchedContexts.map { labels[it] ?: it },
            )
        }
    }

    /** TODAY-005: [example]'s text with its highlight drawn in [style]. */
    fun highlighted(example: ExampleUi, style: SpanStyle): AnnotatedString = buildAnnotatedString {
        append(example.text)
        example.highlight?.let { addStyle(style, it.first, it.last + 1) }
    }

    /** TODAY-003: the answer of an answered [record]. */
    fun answer(record: WordRecordEntity): AnswerUi {
        val chosen = record.chosenOption
        val kind = when {
            chosen == null -> AnswerKind.DONT_KNOW
            chosen == record.correctOption -> AnswerKind.CORRECT
            else -> AnswerKind.WRONG
        }
        return AnswerUi(
            kind = kind,
            chosenDefinition = chosen?.let { record.options.getOrNull(it)?.definition },
            rightDefinition = record.options.getOrNull(record.correctOption)?.definition ?: record.definition,
        )
    }

    /** TODAY-014: offered after a correct answer with its *p* stored, until tapped. */
    fun knewIt(record: WordRecordEntity): KnewItUi = when {
        record.knewIt -> KnewItUi.KNOWN
        record.knewItOffered -> KnewItUi.OFFERED
        else -> KnewItUi.NONE
    }

    /**
     * TODAY-003, TODAY-004: the revealed card of an answered [record]. [word] is the current word
     * it refers to (WORD-011), or null to show the snapshot only.
     */
    fun card(
        record: WordRecordEntity,
        word: Word?,
        levels: List<LevelInfo>,
        tags: List<TagInfo>,
        contexts: List<String>,
    ): WordCardUi = WordCardUi(
        recordId = record.id,
        practice = record.isPractice,
        answer = answer(record),
        word = record.word,
        ipa = word?.ipa?.takeIf { it.isNotBlank() },
        pos = record.pos,
        levelLabel = levelLabel(record.wordLevel, levels),
        definition = record.definition,
        otherDefinitions = word?.otherDefinitions.orEmpty(),
        examples = word?.let { examples(it, contexts, tags) }.orEmpty(),
        usageTip = word?.usageTip?.takeIf { it.isNotBlank() },
        synonyms = word?.synonyms.orEmpty(),
        traceId = record.traceId,
        snapshot = record.snapshot,
        knewIt = knewIt(record),
    )
}

/**
 * TODAY-001, TODAY-005: [records] (one word record as it changes) as quiz or revealed state. The
 * user's contexts are re-read on every change, so a change in Settings re-ranks the examples of
 * a word already revealed (SETTINGS-003).
 */
internal fun VocabularyRepository.observeWordState(records: Flow<WordRecordEntity?>): Flow<WordUiState> =
    combine(records.filterNotNull(), profile, levels, tags) { record, profile, levels, tags ->
        if (!record.answered) {
            WordUiState.Quiz(record.date, TodayCards.quiz(record))
        } else {
            val word = currentWord(record.snapshot)
            WordUiState.Revealed(record.date, TodayCards.card(record, word, levels, tags, profile?.contexts.orEmpty()))
        }
    }
