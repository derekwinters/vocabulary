package com.derekwinters.vocabulary.review

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Requirement IDs refer to docs/spec/review.md. */
class LeitnerTest {

    private val day = LocalDate.of(2026, 12, 4)

    // REVIEW-003: a new word enters box 1, due the next day.
    @Test
    fun enter() = assertEquals(LeitnerState(1, day.plusDays(1)), Leitner.enter(day))

    // REVIEW-003, REVIEW-004: every box, both outcomes; box 5 stays 5.
    @Test
    fun everyBox() {
        val intervals = mapOf(1 to 1L, 2 to 3L, 3 to 7L, 4 to 14L, 5 to 30L)
        for (box in 1..5) {
            val up = Leitner.next(box, true, day)
            val newBox = minOf(box + 1, 5)
            assertEquals(LeitnerState(newBox, day.plusDays(intervals.getValue(newBox))), up)
            assertEquals(LeitnerState(1, day.plusDays(1)), Leitner.next(box, false, day))
        }
        assertEquals(30, Leitner.interval(5))
    }

    // REVIEW-004, REVIEW-007: due on or before today, by local date.
    @Test
    fun due() {
        assertTrue(Leitner.isDue(day, day))
        assertTrue(Leitner.isDue(day.minusDays(3), day))
        assertFalse(Leitner.isDue(day.plusDays(1), day))
    }
}
