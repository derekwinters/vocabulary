package com.derekwinters.vocabulary.today

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Requirement IDs refer to docs/spec/today.md. */
class LevelModelTest {

    private val today = LocalDate.of(2026, 12, 4)

    // TODAY-008: p is 50% for a word one level above s.
    @Test
    fun expectedChance() {
        assertEquals(0.5, LevelModel.expected(7, 6.0), 1e-12)
        assertEquals(1 / (1 + Math.E), LevelModel.expected(8, 6.0), 1e-12)
    }

    // TODAY-008: the examples from s = 6.0.
    @Test
    fun examples() {
        fun s(wordLevel: Int, correct: Boolean) = LevelModel.update(6, 6.0, null, wordLevel, correct, today).scoreAfter
        assertEquals(6.15, s(7, true), 1e-9)
        assertEquals(5.85, s(7, false), 1e-9)
        assertEquals(6.22, s(8, true), 0.005)
        assertEquals(5.78, s(6, false), 0.005)
    }

    // TODAY-008: o is 1 for right, 0 for wrong or "I don't know"; s is clamped to L ± 1 and 1..15.
    @Test
    fun clamping() {
        val up = LevelModel.update(6, 6.99, today.minusDays(1), 10, true, today)
        assertEquals(1, up.outcome)
        assertTrue(up.scoreAfter <= 7.0)
        val low = LevelModel.update(1, 1.0, null, 1, false, today)
        assertEquals(0, low.outcome)
        assertEquals(1.0, low.scoreAfter, 0.0)
        val high = LevelModel.update(15, 15.0, null, 15, true, today)
        assertEquals(15.0, high.scoreAfter, 1e-9)
        assertEquals(15, high.levelAfter)
        // Level 12 is no longer the top: a right answer there can raise s above 12.
        val twelve = LevelModel.update(12, 12.0, null, 13, true, today)
        assertTrue(twelve.scoreAfter > 12.0)
        val capped = LevelModel.update(6, 7.0, today.minusDays(1), 10, true, today)
        assertEquals(7.0, capped.scoreAfter, 0.0)
    }

    // TODAY-009: round-half-up of s' moves L one step when no change happened in the last 7 days.
    @Test
    fun levelMovesOneStep() {
        val u = LevelModel.update(6, 6.45, null, 8, true, today)
        assertEquals(7, u.levelAfter)
        assertFalse(u.heldByWeeklyLimit)
        assertEquals(today, u.lastChangeDate)
        val d = LevelModel.update(6, 5.55, today.minusDays(7), 6, false, today)
        assertEquals(5, d.levelAfter)
        assertTrue(d.levelChanged)
    }

    // TODAY-009: within 7 days the change is held, s keeps its clamped value.
    @Test
    fun weeklyLimitHolds() {
        val u = LevelModel.update(6, 6.45, today.minusDays(6), 8, true, today)
        assertEquals(6, u.levelAfter)
        assertTrue(u.heldByWeeklyLimit)
        assertEquals(today.minusDays(6), u.lastChangeDate)
        assertTrue(u.scoreAfter > 6.5)
        val noChangeWanted = LevelModel.update(6, 6.0, today.minusDays(1), 7, true, today)
        assertFalse(noChangeWanted.heldByWeeklyLimit)
    }

    // TODAY-009: the next possible change date (PROG-002).
    @Test
    fun nextChange() {
        assertTrue(LevelModel.canChange(null, today))
        assertTrue(LevelModel.canChange(today.minusDays(7), today))
        assertFalse(LevelModel.canChange(today.minusDays(6), today))
        assertNull(LevelModel.nextChangeDate(today.minusDays(8), today))
        assertEquals(today.plusDays(1), LevelModel.nextChangeDate(today.minusDays(6), today))
    }

    @Test
    fun roundHalfUp() {
        assertEquals(7, LevelModel.roundHalfUp(6.5))
        assertEquals(6, LevelModel.roundHalfUp(6.4999))
        assertEquals(1, LevelModel.roundHalfUp(0.5))
    }

    // TODAY-009 invariant: 30 right answers on consecutive days, each two levels up, never change
    // L twice within 7 days or by more than one step.
    @Test
    fun atMostOneStepPerWeek() {
        var level = 2
        var score = 2.0
        var last: LocalDate? = null
        val changes = mutableListOf<LocalDate>()
        for (day in 0L until 30L) {
            val date = today.plusDays(day)
            repeat(3) {
                val u = LevelModel.update(level, score, last, level + 2, true, date)
                assertTrue(kotlin.math.abs(u.levelAfter - u.levelBefore) <= 1)
                assertTrue(u.scoreAfter >= u.levelBefore - 1 && u.scoreAfter <= u.levelBefore + 1)
                if (u.levelChanged) changes += date
                level = u.levelAfter
                score = u.scoreAfter
                last = u.lastChangeDate
            }
        }
        assertTrue(changes.size >= 4)
        changes.zipWithNext().forEach { (a, b) -> assertTrue("$a then $b", !b.isBefore(a.plusDays(7))) }
    }
}
