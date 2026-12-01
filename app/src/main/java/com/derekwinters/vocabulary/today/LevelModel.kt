package com.derekwinters.vocabulary.today

import com.derekwinters.vocabulary.rules.Rules
import java.time.LocalDate
import kotlin.math.floor

/** The result of one answer (TODAY-008, TODAY-009, TODAY-010). */
data class LevelUpdate(
    val outcome: Int,
    val expected: Double,
    val scoreBefore: Double,
    val scoreAfter: Double,
    val levelBefore: Int,
    val levelAfter: Int,
    val heldByWeeklyLimit: Boolean,
    /** The last adaptive change date after this update (TODAY-009). */
    val lastChangeDate: LocalDate?,
) {
    val levelChanged: Boolean get() = levelAfter != levelBefore
}

/**
 * TODAY-008, TODAY-009: the level score *s* and whole level *L*. Pure.
 *
 * TODAY-009 invariant: *L* moves by at most one step per 7 days through answers, and because *s*
 * never leaves *L* ± 1 a held change can never later become a jump of two.
 */
object LevelModel {

    /** TODAY-008: p = 1 / (1 + e^(level(w) − s − 1)). StrictMath, so every device agrees. */
    fun expected(wordLevel: Int, score: Double): Double =
        1.0 / (1.0 + StrictMath.exp(wordLevel - score - Rules.LEVEL_EXPECTATION_OFFSET))

    /** Round half up: 6.5 → 7, 6.49 → 6. */
    fun roundHalfUp(x: Double): Int = floor(x + 0.5).toInt()

    /** TODAY-009: no adaptive change in the last 7 days (unset, or at least 7 days before today). */
    fun canChange(lastChangeDate: LocalDate?, today: LocalDate): Boolean =
        lastChangeDate == null || !lastChangeDate.isAfter(today.minusDays(Rules.LEVEL_CHANGE_HOLD_DAYS))

    /** PROG-002: the first date the level may change again, or null when it may change now. */
    fun nextChangeDate(lastChangeDate: LocalDate?, today: LocalDate): LocalDate? =
        if (canChange(lastChangeDate, today)) null else lastChangeDate!!.plusDays(Rules.LEVEL_CHANGE_HOLD_DAYS)

    /** TODAY-008, TODAY-009: applies one answered word of the day or practice word. */
    fun update(
        level: Int,
        score: Double,
        lastChangeDate: LocalDate?,
        wordLevel: Int,
        correct: Boolean,
        today: LocalDate,
    ): LevelUpdate {
        val p = expected(wordLevel, score)
        val o = if (correct) 1 else 0
        val low = maxOf(Rules.MIN_LEVEL, level - Rules.LEVEL_SCORE_BAND).toDouble()
        val high = minOf(Rules.MAX_LEVEL, level + Rules.LEVEL_SCORE_BAND).toDouble()
        val newScore = (score + Rules.LEVEL_LEARNING_RATE * (o - p)).coerceIn(low, high)
        val wanted = roundHalfUp(newScore)
        var newLevel = level
        var held = false
        var newLastChange = lastChangeDate
        if (wanted != level) {
            if (canChange(lastChangeDate, today)) {
                newLevel = Rules.clampLevel(if (wanted > level) level + 1 else level - 1)
                newLastChange = today
            } else {
                held = true
            }
        }
        return LevelUpdate(o, p, score, newScore, level, newLevel, held, newLastChange)
    }
}
