package com.derekwinters.vocabulary.words

import com.derekwinters.vocabulary.rules.Rules

/**
 * WORD-014: the map from the old 12-level scale to the 15-level one, for the user's level and
 * level score. Pure Kotlin. Used once by the re-seed that brings in the 15-level list and by the
 * restore of a `formatVersion` 1 backup (BACKUP-012).
 */
object LevelScale {
    /** The level count of the old scale; a database holding this many levels is on it. */
    const val OLD_LEVEL_COUNT = 12

    /** New level for old levels 1 to 12: 1–3 → 1, 4 → 2, 5 → 3, 6..10 → 2k − 8, 11 → 14, 12 → 15. */
    private val NEW_LEVEL = intArrayOf(1, 1, 1, 2, 3, 4, 6, 8, 10, 12, 14, 15)

    /** The new level for old level [old] (clamped to 1..12 first). */
    fun level(old: Int): Int = NEW_LEVEL[old.coerceIn(1, OLD_LEVEL_COUNT) - 1]

    /** The old score [old] on the new scale: piecewise linear between the [level] points. */
    fun scoreOnNewScale(old: Double): Double {
        val x = old.coerceIn(1.0, OLD_LEVEL_COUNT.toDouble())
        val lower = kotlin.math.floor(x).toInt().coerceAtMost(OLD_LEVEL_COUNT - 1)
        val t = x - lower
        return level(lower) + t * (level(lower + 1) - level(lower))
    }

    /** WORD-014: the old score mapped and kept within the TODAY-008 band of the mapped [newLevel]. */
    fun score(old: Double, newLevel: Int): Double {
        val low = maxOf(Rules.MIN_LEVEL, newLevel - Rules.LEVEL_SCORE_BAND).toDouble()
        val high = minOf(Rules.MAX_LEVEL, newLevel + Rules.LEVEL_SCORE_BAND).toDouble()
        return scoreOnNewScale(old).coerceIn(low, high)
    }
}
