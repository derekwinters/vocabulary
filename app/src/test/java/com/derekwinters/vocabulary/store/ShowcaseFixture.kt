package com.derekwinters.vocabulary.store

import com.derekwinters.vocabulary.data.HistoryItem
import com.derekwinters.vocabulary.data.VoteEntity
import com.derekwinters.vocabulary.data.VoteSource
import com.derekwinters.vocabulary.data.WordRecordEntity
import com.derekwinters.vocabulary.data.WordRecordKind
import com.derekwinters.vocabulary.ui.review.ReviewButton
import com.derekwinters.vocabulary.ui.review.ReviewModels
import com.derekwinters.vocabulary.ui.review.ReviewTabState
import com.derekwinters.vocabulary.words.LevelInfo
import com.derekwinters.vocabulary.words.WordSnapshot
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * STORE-SHOT-006: the showcase data behind every store shot, built straight into each screen's
 * state. No database, no `VocabularyApp`, no randomness: the time is a fixed clock
 * (CORE-CLOCK-001) and every value is written out here, so the same commit always draws the same
 * pixels. Each built tab's showcase state is here; a tab still a placeholder (HOME-001) has none.
 */
object ShowcaseFixture {
    /** STORE-SHOT-006: a weekday (Friday 4 December 2026) at 9:40 AM in New York. */
    val zone: ZoneId = ZoneId.of("America/New_York")
    val now: LocalDateTime = LocalDateTime.of(2026, 12, 4, 9, 40)
    val clock: Clock = Clock.fixed(now.atZone(zone).toInstant(), zone)
    val today: LocalDate = now.toLocalDate()

    /** WORD-002: the level names and CEFR labels, as the word list has them. */
    val levels: List<LevelInfo> = listOf(
        LevelInfo(5, "Confident", "B2", 3.4, 3.8),
        LevelInfo(6, "Articulate", "B2", 3.0, 3.4),
        LevelInfo(7, "Eloquent", "C1", 2.6, 3.0),
    )

    /** STORE-SHOT-002: three words due. */
    const val REVIEW_DUE = 3

    /**
     * STORE-SHOT-002: the Review tab: today's word of the day right with a thumbs up, a practice
     * word wrong with a thumbs down, and two earlier words, right and "I don't know", unvoted.
     */
    val review: ReviewTabState by lazy {
        val candid = record(1, today, "candid", "adjective", 6, "honest and direct, even about awkward things", chosen = 0, correct = 0)
        val frugal = record(2, today, "frugal", "adjective", 7, "careful not to spend more money than needed", chosen = 2, correct = 1, practice = true)
        val ponder = record(3, today.minusDays(1), "ponder", "verb", 6, "to think about something carefully", chosen = 3, correct = 3)
        val meticulous = record(4, today.minusDays(2), "meticulous", "adjective", 7, "paying close attention to every detail", chosen = null, correct = 2)
        val history = listOf(
            HistoryItem(candid, vote(candid, up = true)),
            HistoryItem(frugal, vote(frugal, up = false)),
            HistoryItem(ponder, null),
            HistoryItem(meticulous, null),
        )
        ReviewTabState(ReviewButton.Due(REVIEW_DUE), ReviewModels.groupByDate(history), levels.associateBy { it.level })
    }

    private val distractors = listOf(
        WordSnapshot("x-1", "brisk", "adjective", 6, "quick and full of energy"),
        WordSnapshot("x-2", "vague", "adjective", 6, "not clearly expressed or understood"),
        WordSnapshot("x-3", "linger", "verb", 6, "to stay somewhere longer than expected"),
    )

    private fun record(
        id: Long,
        date: LocalDate,
        word: String,
        pos: String,
        level: Int,
        definition: String,
        chosen: Int?,
        correct: Int,
        practice: Boolean = false,
    ): WordRecordEntity {
        val self = WordSnapshot(word, word, pos, level, definition)
        val options = distractors.toMutableList<WordSnapshot>().apply { add(correct, self) }
        val at: Instant = date.atTime(9, 0).atZone(zone).toInstant()
        return WordRecordEntity(
            id = id,
            date = date,
            kind = if (practice) WordRecordKind.PRACTICE else WordRecordKind.DAILY,
            purpose = if (practice) "practice-1" else "daily",
            wordId = word,
            word = word,
            pos = pos,
            wordLevel = level,
            definition = definition,
            options = options,
            correctOption = correct,
            chosenAt = at,
            traceId = id,
            answeredAt = at.plusSeconds(60),
            chosenOption = chosen,
            correct = chosen == correct,
        )
    }

    private fun vote(record: WordRecordEntity, up: Boolean): VoteEntity {
        val at = record.answeredAt!!.plusSeconds(30)
        return VoteEntity(
            wordId = record.wordId,
            word = record.word,
            pos = record.pos,
            wordLevel = record.wordLevel,
            definition = record.definition,
            up = up,
            notRelevantTags = emptyList(),
            firstCastAt = at,
            lastChangedAt = at,
            source = VoteSource.TODAY,
        )
    }
}
