package com.derekwinters.vocabulary.progress

import com.derekwinters.vocabulary.data.LevelEventSource
import com.derekwinters.vocabulary.rules.Rules
import java.time.LocalDate

/** One first answer, as progress sees it (PROG-005, PROG-006). */
data class AnsweredWord(
    val wordId: String,
    val date: LocalDate,
    /** The word's level when it was answered (its snapshot, PROG-006). */
    val wordLevel: Int,
    val correct: Boolean,
    val practice: Boolean,
)

/** PROG-006: one level's row. */
data class AccuracyRow(
    val level: Int,
    val answered: Int,
    val correct: Int,
) {
    /** Whole percent, rounded half up. */
    val percent: Int get() = if (answered == 0) 0 else (correct * 200 + answered) / (answered * 2)
}

/** A level event as the chart sees it (PROG-003). */
data class LevelEventPoint(
    val date: LocalDate,
    val source: String,
    val levelBefore: Int,
    val levelAfter: Int,
)

/** One point of the level chart (PROG-003); [marked] for placement and retake points. */
data class LevelPoint(
    val date: LocalDate,
    val level: Int,
    val marked: Boolean,
)

/** PROG-002 to PROG-006. Pure functions of stored answers and the date. */
object ProgressMath {

    /**
     * PROG-004: consecutive local dates with an answered word of the day, ending today if today's
     * is answered, otherwise ending yesterday.
     *
     * PROG-004 invariant: derived from the answers and the date, never stored.
     */
    fun currentStreak(answeredDailyDates: Set<LocalDate>, today: LocalDate): Int {
        var day = if (today in answeredDailyDates) today else today.minusDays(1)
        var count = 0
        while (day in answeredDailyDates) {
            count++
            day = day.minusDays(1)
        }
        return count
    }

    /** PROG-004: the longest run of consecutive answered dates ever. */
    fun longestStreak(answeredDailyDates: Set<LocalDate>): Int {
        var best = 0
        for (date in answeredDailyDates) {
            if (date.minusDays(1) in answeredDailyDates) continue
            var run = 0
            var day = date
            while (day in answeredDailyDates) {
                run++
                day = day.plusDays(1)
            }
            best = maxOf(best, run)
        }
        return best
    }

    /** PROG-005: distinct words answered as word of the day or practice. */
    fun wordsLearned(answers: List<AnsweredWord>): Int = answers.mapTo(HashSet()) { it.wordId }.size

    /** PROG-006: a row per level with answers, by the word's level when answered. */
    fun accuracy(answers: List<AnsweredWord>): List<AccuracyRow> =
        answers.groupBy { it.wordLevel }.toSortedMap().map { (level, rows) ->
            AccuracyRow(level, rows.size, rows.count { it.correct })
        }

    /**
     * PROG-003: one point per level event that changed *L* or came from placement, a retake, a
     * skip or a restore (placement and retake points marked), oldest first, plus today at
     * [currentLevel].
     */
    fun levelPoints(events: List<LevelEventPoint>, currentLevel: Int, today: LocalDate): List<LevelPoint> {
        val setters = setOf(LevelEventSource.PLACEMENT, LevelEventSource.RETAKE, LevelEventSource.SKIPPED, LevelEventSource.RESTORE)
        val marked = setOf(LevelEventSource.PLACEMENT, LevelEventSource.RETAKE)
        val points = events
            .filter { it.levelAfter != it.levelBefore || it.source in setters }
            .map { LevelPoint(it.date, it.levelAfter, marked = it.source in marked) }
        return points + LevelPoint(today, Rules.clampLevel(currentLevel), marked = false)
    }
}
