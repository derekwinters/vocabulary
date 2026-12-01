package com.derekwinters.vocabulary.store

import com.derekwinters.vocabulary.data.HistoryItem
import com.derekwinters.vocabulary.data.LevelEventSource
import com.derekwinters.vocabulary.data.ProgressStats
import com.derekwinters.vocabulary.data.VoteEntity
import com.derekwinters.vocabulary.data.VoteSource
import com.derekwinters.vocabulary.data.WordRecordEntity
import com.derekwinters.vocabulary.data.WordRecordKind
import com.derekwinters.vocabulary.progress.AccuracyRow
import com.derekwinters.vocabulary.progress.LevelEventPoint
import com.derekwinters.vocabulary.progress.ProgressMath
import com.derekwinters.vocabulary.rules.Rules
import com.derekwinters.vocabulary.today.TodayCards
import com.derekwinters.vocabulary.today.WordUiState
import com.derekwinters.vocabulary.ui.progress.ProgressTabState
import com.derekwinters.vocabulary.ui.review.ReviewButton
import com.derekwinters.vocabulary.ui.review.ReviewModels
import com.derekwinters.vocabulary.ui.review.ReviewTabState
import com.derekwinters.vocabulary.ui.settings.SettingsUiState
import com.derekwinters.vocabulary.words.Example
import com.derekwinters.vocabulary.words.LevelInfo
import com.derekwinters.vocabulary.words.TagGroup
import com.derekwinters.vocabulary.words.TagInfo
import com.derekwinters.vocabulary.words.Word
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
     * STORE-SHOT-002: the Review tab: today's word of the day (the Today shot's) right with a thumbs up, a practice
     * word wrong with a thumbs down, and two earlier words, right and "I don't know", unvoted.
     */
    val review: ReviewTabState by lazy {
        val frugal = record(2, today, "frugal", "adjective", 7, "careful not to spend more money than needed", chosen = 2, correct = 1, practice = true)
        val ponder = record(3, today.minusDays(1), "ponder", "verb", 6, "to think about something carefully", chosen = 3, correct = 3)
        val meticulous = record(4, today.minusDays(2), "meticulous", "adjective", 7, "paying close attention to every detail", chosen = null, correct = 2)
        val history = listOf(
            HistoryItem(todayRecord, vote(todayRecord, up = true)),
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

    /** The user's daily contexts (PLACE-002). */
    val contexts: List<String> = listOf("family", "entertainment")

    private val tags = listOf(
        TagInfo("entertainment", "Entertainment", TagGroup.TOPIC),
        TagInfo("family", "Family", TagGroup.TOPIC),
        TagInfo("communication", "Communication", TagGroup.TOPIC),
        TagInfo("social", "Social", TagGroup.TOPIC),
        TagInfo("shopping", "Shopping", TagGroup.TOPIC),
        TagInfo("emotions", "Emotions", TagGroup.TOPIC),
        TagInfo("casual", "Casual", TagGroup.REGISTER),
    )

    /** The word of the day: "amusing", as in the bundled word list (CC BY-SA 4.0, docs/licenses.md). */
    private val amusing = Word(
        id = "amusing",
        word = "amusing",
        level = 5,
        zipf = 3.76,
        pos = "adjective",
        ipa = "əˈmjuːzɪŋ",
        definition = "providing enjoyment; pleasantly entertaining",
        otherDefinitions = listOf("arousing or provoking laughter"),
        forms = emptyList(),
        examples = listOf(
            Example("I found the movie amusing, but not as funny as everyone said.", listOf("entertainment")),
            Example("His texts are always amusing, even when he's complaining.", listOf("communication", "social")),
            Example("It was amusing to watch my dad try to use the self-checkout.", listOf("family", "shopping")),
        ),
        usageTip = "Milder than 'hilarious'; means something made you smile rather than laugh hard.",
        synonyms = listOf("diverting"),
        tags = listOf("entertainment", "emotions", "casual"),
        placementEligible = true,
    )

    private fun option(id: String, pos: String, definition: String) = WordSnapshot(id, id, pos, 5, definition)

    /** Today's word of the day, answered correctly a few minutes ago (TODAY-003). */
    private val todayRecord = WordRecordEntity(
        id = 12,
        date = today,
        kind = WordRecordKind.DAILY,
        purpose = Rules.PURPOSE_DAILY,
        wordId = amusing.id,
        word = amusing.word,
        pos = amusing.pos,
        wordLevel = amusing.level,
        definition = amusing.definition,
        options = listOf(
            option("akin", "adjective", "similar in quality or character"),
            amusing.snapshot(),
            option("abnormal", "adjective", "not normal; not typical or usual or regular or conforming to a norm"),
            option("credible", "adjective", "capable of being believed"),
        ),
        correctOption = 1,
        chosenAt = now.minusMinutes(5).atZone(zone).toInstant(),
        traceId = 12,
        answeredAt = now.minusMinutes(4).atZone(zone).toInstant(),
        chosenOption = 1,
        correct = true,
    )

    /** STORE-SHOT-001: the Today tab, its word revealed (TODAY-004). */
    val todayState: WordUiState = WordUiState.Revealed(
        today,
        TodayCards.card(todayRecord, amusing, levels, tags, contexts),
    )

    /** STORE-SHOT-004: the Settings tab, its subtitles formatted as en-US shows them (SETTINGS-008). */
    val settings = SettingsUiState(
        reminderEnabled = true,
        reminderTime = "9:00 AM",
        notificationsBlocked = false,
        contexts = "Entertainment, Family",
        level = "Level 6 · B2",
        tagReset = "Every tag at equal weight until you vote",
        versionName = "0.1.0",
    )

    /**
     * STORE-SHOT-003: level 6 (score 6.3) after a placement at level 5 two months ago and one
     * step up since, a 12-day streak (longest 21), 48 words learned, accuracy for levels 5 to 7.
     * The chart points come from level events through ProgressMath, as in the app (PROG-003).
     */
    val progress: ProgressTabState by lazy {
        val events = listOf(
            LevelEventPoint(today.minusDays(60), LevelEventSource.PLACEMENT, levelBefore = 4, levelAfter = 5),
            LevelEventPoint(today.minusDays(40), LevelEventSource.DAILY, levelBefore = 5, levelAfter = 5),
            LevelEventPoint(today.minusDays(23), LevelEventSource.DAILY, levelBefore = 5, levelAfter = 6),
        )
        ProgressTabState(
            stats = ProgressStats(
                level = 6,
                levelScore = 6.3,
                nextChangeDate = null,
                currentStreak = 12,
                longestStreak = 21,
                wordsLearned = 48,
                mastered = 9,
                dueForReview = REVIEW_DUE,
                accuracy = listOf(AccuracyRow(5, 14, 13), AccuracyRow(6, 25, 19), AccuracyRow(7, 9, 5)),
                levelPoints = ProgressMath.levelPoints(events, currentLevel = 6, today = today),
            ),
            levels = levels.associateBy { it.level },
        )
    }
}
