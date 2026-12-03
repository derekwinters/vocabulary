package com.derekwinters.vocabulary.today

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import com.derekwinters.vocabulary.rules.Rules
import org.junit.Test
import java.time.Instant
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

    // --- I already knew this (TODAY-015, TODAY-016) ---------------------------------------------

    // TODAY-015: from s = 6.0, right at level 7 gives 6.15; the knew-it top-up then gives 6.30, the
    // same as one step of 0.6 × (1 − 0.5).
    @Test
    fun knewItTopUpExample() {
        val answer = LevelModel.update(6, 6.0, null, 7, true, today)
        assertEquals(6.15, answer.scoreAfter, 1e-9)
        val top = LevelModel.knewItTopUp(answer.levelAfter, answer.scoreAfter, answer.lastChangeDate, answer.expected, 0, today)
        assertEquals(6.30, top.scoreAfter, 1e-9)
        assertEquals(6.0 + Rules.KNEW_IT_LEARNING_RATE * (1 - 0.5), top.scoreAfter, 1e-9)
        assertEquals(1, top.outcome)
        assertEquals(answer.expected, top.expected, 0.0)
        assertFalse(top.weeklyLimitLifted)
    }

    // TODAY-015 invariant: the top-up uses the stored p, never one recomputed from the current score,
    // and adds only the difference between the two steps.
    @Test
    fun knewItTopUpUsesTheStoredP() {
        val storedP = 0.2
        val top = LevelModel.knewItTopUp(6, 6.4, null, storedP, 0, today)
        val step = Rules.KNEW_IT_LEARNING_RATE - Rules.LEVEL_LEARNING_RATE
        assertEquals(6.4 + step * (1 - storedP), top.scoreAfter, 1e-12)
        assertEquals(storedP, top.expected, 0.0)
    }

    // TODAY-015: the top-up is clamped to L ± 1 and the weekly limit holds it as any update.
    @Test
    fun knewItTopUpClampsAndHolds() {
        val clamped = LevelModel.knewItTopUp(6, 6.95, today.minusDays(1), 0.0, 0, today)
        assertEquals(7.0, clamped.scoreAfter, 0.0)
        assertTrue(clamped.heldByWeeklyLimit)
        assertEquals(6, clamped.levelAfter)
        val free = LevelModel.knewItTopUp(6, 6.45, null, 0.5, 0, today)
        assertEquals(7, free.levelAfter)
        assertFalse(free.weeklyLimitLifted)
    }

    // TODAY-016: with a streak of 3 a held top-up moves L one step and is stored as lifted; with 2
    // it stays held; a top-up that wants no change uses no lift; the lift never moves L down.
    @Test
    fun streakLiftsTheWeeklyLimit() {
        val recent = today.minusDays(2)
        val lifted = LevelModel.knewItTopUp(6, 6.45, recent, 0.5, Rules.KNEW_IT_STREAK_FOR_LIFT, today)
        assertEquals(7, lifted.levelAfter)
        assertTrue(lifted.weeklyLimitLifted)
        assertFalse(lifted.heldByWeeklyLimit)
        assertEquals(today, lifted.lastChangeDate)
        val held = LevelModel.knewItTopUp(6, 6.45, recent, 0.5, Rules.KNEW_IT_STREAK_FOR_LIFT - 1, today)
        assertEquals(6, held.levelAfter)
        assertTrue(held.heldByWeeklyLimit)
        assertFalse(held.weeklyLimitLifted)
        val noChange = LevelModel.knewItTopUp(6, 6.0, recent, 0.5, 5, today)
        assertFalse(noChange.weeklyLimitLifted)
        assertEquals(6, noChange.levelAfter)
        val notHeld = LevelModel.knewItTopUp(6, 6.45, null, 0.5, 5, today)
        assertFalse(notHeld.weeklyLimitLifted)
        val falling = LevelModel.knewItTopUp(6, 5.2, recent, 0.9, 5, today)
        assertEquals(6, falling.levelAfter)
        assertTrue(falling.heldByWeeklyLimit)
        assertFalse(falling.weeklyLimitLifted)
        // Plain answers never lift.
        val plain = LevelModel.update(6, 6.45, recent, 8, true, today)
        assertFalse(plain.weeklyLimitLifted)
    }

    // TODAY-016: the streak counts known answers newest first; a plain right, a wrong answer or a
    // mark at or before the last lift ends it.
    @Test
    fun knewItStreak() {
        val t0 = Instant.parse("2026-12-04T14:00:00Z")
        fun a(id: Long, minutes: Long, knownAfter: Long?) =
            StreakAnswer(id, t0.plusSeconds(minutes * 60), knownAfter?.let { t0.plusSeconds((minutes + it) * 60) })
        val three = listOf(a(1, 0, 1), a(2, 10, 1), a(3, 20, 1))
        assertEquals(3, LevelModel.knewItStreak(three, null))
        assertEquals(3, LevelModel.knewItStreak(three.reversed(), null))
        // A plain right answer (not marked) is the newest: no streak.
        assertEquals(0, LevelModel.knewItStreak(three + a(4, 30, null), null))
        // A wrong answer in the middle ends it.
        assertEquals(1, LevelModel.knewItStreak(listOf(a(1, 0, 1), a(2, 10, 1), a(3, 15, null), a(4, 20, 1)), null))
        // A lift at minute 21 (the mark of record 3) restarts it: only later marks count.
        val liftAt = t0.plusSeconds(21 * 60)
        assertEquals(0, LevelModel.knewItStreak(three, liftAt))
        assertEquals(1, LevelModel.knewItStreak(three + a(4, 30, 1), liftAt))
        // Ties by answer time go to the newest record first.
        assertEquals(1, LevelModel.knewItStreak(listOf(StreakAnswer(1, t0, null), StreakAnswer(2, t0, t0.plusSeconds(1))), null))
        assertEquals(0, LevelModel.knewItStreak(emptyList(), null))
    }

    // TODAY-009 invariant with knew-it: 30 days of answers two levels up, each marked known, never
    // move L by more than one per update, and in any 7 days change L at most once plus the lifted
    // moves, each lift preceded by three marks no earlier lift used.
    @Test
    fun liftsStayWithinTheInvariant() {
        var level = 2
        var score = 2.0
        var last: LocalDate? = null
        val answers = mutableListOf<StreakAnswer>()
        var lastLift: Instant? = null
        var marksSinceLift = 0
        val changes = mutableListOf<Pair<LocalDate, Boolean>>()
        var id = 0L
        var clock = Instant.parse("2026-12-04T14:00:00Z")
        for (day in 0L until 30L) {
            val date = today.plusDays(day)
            repeat(2) {
                clock = clock.plusSeconds(60)
                val u = LevelModel.update(level, score, last, level + 2, true, date)
                assertFalse(u.weeklyLimitLifted)
                if (u.levelChanged) changes += date to false
                level = u.levelAfter; score = u.scoreAfter; last = u.lastChangeDate
                val recordId = ++id
                val answeredAt = clock
                clock = clock.plusSeconds(60)
                answers += StreakAnswer(recordId, answeredAt, clock)
                marksSinceLift++
                val streak = LevelModel.knewItStreak(answers, lastLift)
                val k = LevelModel.knewItTopUp(level, score, last, u.expected, streak, date)
                assertTrue(kotlin.math.abs(k.levelAfter - k.levelBefore) <= 1)
                assertTrue(k.scoreAfter >= k.levelBefore - 1 && k.scoreAfter <= k.levelBefore + 1)
                if (k.weeklyLimitLifted) {
                    assertTrue(marksSinceLift >= Rules.KNEW_IT_STREAK_FOR_LIFT)
                    marksSinceLift = 0
                    lastLift = clock
                }
                if (k.levelChanged) changes += date to k.weeklyLimitLifted
                level = k.levelAfter; score = k.scoreAfter; last = k.lastChangeDate
            }
        }
        assertTrue(changes.any { it.second })
        for ((start, _) in changes) {
            val window = changes.filter { !it.first.isBefore(start) && it.first.isBefore(start.plusDays(7)) }
            assertTrue("window from $start: $window", window.count { !it.second } <= 1)
        }
    }
}
