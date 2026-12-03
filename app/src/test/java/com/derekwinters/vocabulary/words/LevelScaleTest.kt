package com.derekwinters.vocabulary.words

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Requirement IDs refer to docs/spec/words.md. */
class LevelScaleTest {

    // WORD-014: every old level maps as the table says; 6 to 10 go to the easier half (2k − 8).
    @Test
    fun levelsMapAsTheTableSays() {
        val expected = listOf(1, 1, 1, 2, 3, 4, 6, 8, 10, 12, 14, 15)
        assertEquals(expected, (1..12).map { LevelScale.level(it) })
        for (k in 6..10) assertEquals(2 * k - 8, LevelScale.level(k))
    }

    // WORD-014: a score maps piecewise linearly between the level points.
    @Test
    fun scoresMapBetweenThePoints() {
        assertEquals(7.0, LevelScale.scoreOnNewScale(7.5), 1e-9)
        assertEquals(2.5, LevelScale.scoreOnNewScale(4.5), 1e-9)
        assertEquals(1.0, LevelScale.scoreOnNewScale(2.0), 1e-9)
        assertEquals(14.5, LevelScale.scoreOnNewScale(11.5), 1e-9)
        assertEquals(15.0, LevelScale.scoreOnNewScale(12.0), 1e-9)
        for (k in 1..12) assertEquals(LevelScale.level(k).toDouble(), LevelScale.scoreOnNewScale(k.toDouble()), 1e-9)
        // Monotone: a higher old score never maps lower.
        var last = 0.0
        var s = 1.0
        while (s <= 12.0) {
            val m = LevelScale.scoreOnNewScale(s)
            assertTrue(m >= last)
            last = m
            s += 0.05
        }
    }

    // WORD-014, TODAY-008: the mapped score stays within one of the mapped level.
    @Test
    fun scoreIsClampedToTheMappedLevelsBand() {
        // Old L 8, s 7.1: 6.2 on the new scale, but L' = 8 keeps s' in 7..9.
        assertEquals(7.0, LevelScale.score(7.1, LevelScale.level(8)), 1e-9)
        // Old L 8, s 8.9: 9.8, clamped to 9.
        assertEquals(9.0, LevelScale.score(8.9, LevelScale.level(8)), 1e-9)
        // Old L 12, s 12.0: 15, within 14..15.
        assertEquals(15.0, LevelScale.score(12.0, LevelScale.level(12)), 1e-9)
        // Old L 1, s 1.0: 1, within 1..2.
        assertEquals(1.0, LevelScale.score(1.0, LevelScale.level(1)), 1e-9)
        // Old L 3, s 3.4: 1.4.
        assertEquals(1.4, LevelScale.score(3.4, LevelScale.level(3)), 1e-9)
    }
}
