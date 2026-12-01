package com.derekwinters.vocabulary.progress

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** Requirement IDs refer to docs/spec/progress.md. */
class ProgressMathTest {

    private val today = LocalDate.of(2026, 12, 4)

    private fun days(vararg back: Long): Set<LocalDate> = back.map { today.minusDays(it) }.toSet()

    // PROG-004: the streak ends today when today is answered.
    @Test
    fun streakIncludingToday() = assertEquals(3, ProgressMath.currentStreak(days(0, 1, 2, 4), today))

    // PROG-004: otherwise it ends yesterday.
    @Test
    fun streakEndingYesterday() = assertEquals(2, ProgressMath.currentStreak(days(1, 2, 4, 5, 6), today))

    // PROG-004: a gap before yesterday breaks it; nothing answered is 0.
    @Test
    fun brokenStreak() {
        assertEquals(0, ProgressMath.currentStreak(days(2, 3), today))
        assertEquals(0, ProgressMath.currentStreak(emptySet(), today))
        assertEquals(1, ProgressMath.currentStreak(days(0), today))
    }

    // PROG-004: the longest run ever.
    @Test
    fun longest() {
        assertEquals(3, ProgressMath.longestStreak(days(1, 2, 4, 5, 6)))
        assertEquals(1, ProgressMath.longestStreak(days(9)))
        assertEquals(0, ProgressMath.longestStreak(emptySet()))
    }

    private fun a(id: String, level: Int, correct: Boolean, practice: Boolean = false) =
        AnsweredWord(id, today, level, correct, practice)

    // PROG-005: distinct words, practice included.
    @Test
    fun wordsLearned() = assertEquals(2, ProgressMath.wordsLearned(listOf(a("x", 3, true), a("x", 3, false), a("y", 4, true, practice = true))))

    // PROG-006: grouped by the snapshot level, rows only for levels with answers.
    @Test
    fun accuracy() {
        val rows = ProgressMath.accuracy(listOf(a("x", 5, true), a("y", 5, false), a("z", 5, true), a("w", 3, false)))
        assertEquals(listOf(AccuracyRow(3, 1, 0), AccuracyRow(5, 3, 2)), rows)
        assertEquals(67, rows[1].percent)
        assertEquals(0, rows[0].percent)
    }

    // PROG-003: points for changes and placement-type events, plus today; placement and retake marked.
    @Test
    fun levelPoints() {
        val events = listOf(
            LevelEventPoint(today.minusDays(20), "placement", 4, 4),
            LevelEventPoint(today.minusDays(19), "daily", 4, 4),
            LevelEventPoint(today.minusDays(10), "daily", 4, 5),
            LevelEventPoint(today.minusDays(5), "retake", 5, 6),
        )
        val points = ProgressMath.levelPoints(events, 6, today)
        assertEquals(
            listOf(
                LevelPoint(today.minusDays(20), 4, true),
                LevelPoint(today.minusDays(10), 5, false),
                LevelPoint(today.minusDays(5), 6, true),
                LevelPoint(today, 6, false),
            ),
            points,
        )
        assertEquals(listOf(LevelPoint(today, 4, false)), ProgressMath.levelPoints(emptyList(), 4, today))
    }
}
