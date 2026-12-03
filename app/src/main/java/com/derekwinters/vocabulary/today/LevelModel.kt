package com.derekwinters.vocabulary.today

import com.derekwinters.vocabulary.rules.Rules
import java.time.Instant
import java.time.LocalDate
import kotlin.math.floor

/** The result of one answer or knew-it top-up (TODAY-008 to TODAY-010, TODAY-015, TODAY-016). */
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
    /** TODAY-016: the knew-it streak lifted the weekly limit for this move. */
    val weeklyLimitLifted: Boolean = false,
) {
    val levelChanged: Boolean get() = levelAfter != levelBefore
}

/** TODAY-016: one answered word of the day or practice word, as the knew-it streak reads it. */
data class StreakAnswer(
    val recordId: Long,
    val answeredAt: Instant,
    /** TODAY-014: when it was marked known; null when it was not. */
    val knewItAt: Instant?,
)

/**
 * TODAY-008, TODAY-009, TODAY-015, TODAY-016: the level score *s* and whole level *L*. Pure.
 *
 * TODAY-009 invariant: *L* moves by at most one step per update, and by at most one step per 7
 * days through answers except for a move the knew-it streak lifts; because *s* never leaves
 * *L* ± 1 a held change can never later become a jump of two.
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
        return settle(level, score, score + Rules.LEVEL_LEARNING_RATE * (o - p), lastChangeDate, today, o, p, liftAvailable = false)
    }

    /**
     * TODAY-015, TODAY-016: the top-up of a knew-it answer, from the current [level], [score] and
     * [lastChangeDate]: s' = s + (0.6 − 0.3) × (1 − p), where [expected] is the *p* stored with
     * the answer, never recomputed. [streak] is the knew-it streak counting this word
     * ([knewItStreak]); at [Rules.KNEW_IT_STREAK_FOR_LIFT] or more, a change the weekly limit would
     * hold moves instead and is marked lifted.
     *
     * TODAY-015 invariant: only the difference between the two steps is added here, never the
     * whole knew-it step, because the plain answer was already scored by [update].
     */
    fun knewItTopUp(
        level: Int,
        score: Double,
        lastChangeDate: LocalDate?,
        expected: Double,
        streak: Int,
        today: LocalDate,
    ): LevelUpdate {
        val step = Rules.KNEW_IT_LEARNING_RATE - Rules.LEVEL_LEARNING_RATE
        return settle(
            level, score, score + step * (1 - expected), lastChangeDate, today,
            outcome = 1, p = expected, liftAvailable = streak >= Rules.KNEW_IT_STREAK_FOR_LIFT,
        )
    }

    /**
     * TODAY-016: the knew-it streak: answered words newest answer first (ties by newest record),
     * counted while each is marked known after [lastLiftAt] (the last lifted move; null when
     * none). The first not marked, or marked at or before [lastLiftAt], ends it.
     */
    fun knewItStreak(answers: List<StreakAnswer>, lastLiftAt: Instant?): Int =
        answers
            .sortedWith(compareByDescending<StreakAnswer> { it.answeredAt }.thenByDescending { it.recordId })
            .takeWhile { a ->
                val known = a.knewItAt
                known != null && (lastLiftAt == null || known.isAfter(lastLiftAt))
            }
            .size

    /** TODAY-008's clamp, then TODAY-009's one step or hold, or TODAY-016's lifted step. */
    private fun settle(
        level: Int,
        score: Double,
        rawScore: Double,
        lastChangeDate: LocalDate?,
        today: LocalDate,
        outcome: Int,
        p: Double,
        liftAvailable: Boolean,
    ): LevelUpdate {
        val low = maxOf(Rules.MIN_LEVEL, level - Rules.LEVEL_SCORE_BAND).toDouble()
        val high = minOf(Rules.MAX_LEVEL, level + Rules.LEVEL_SCORE_BAND).toDouble()
        val newScore = rawScore.coerceIn(low, high)
        val wanted = roundHalfUp(newScore)
        var newLevel = level
        var held = false
        var lifted = false
        var newLastChange = lastChangeDate
        if (wanted != level) {
            val canMove = canChange(lastChangeDate, today)
            // TODAY-016: the lift only ever moves L up.
            if (canMove || (liftAvailable && wanted > level)) {
                newLevel = Rules.clampLevel(if (wanted > level) level + 1 else level - 1)
                newLastChange = today
                lifted = !canMove
            } else {
                held = true
            }
        }
        return LevelUpdate(outcome, p, score, newScore, level, newLevel, held, newLastChange, lifted)
    }
}
