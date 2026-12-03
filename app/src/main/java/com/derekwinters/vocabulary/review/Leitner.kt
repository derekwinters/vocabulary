package com.derekwinters.vocabulary.review

import com.derekwinters.vocabulary.rules.Rules
import java.time.LocalDate

/** A word's box and due date (REVIEW-003). */
data class LeitnerState(
    val box: Int,
    val due: LocalDate,
)

/** REVIEW-003, REVIEW-004, REVIEW-007: the Leitner schedule, on local dates. Pure. */
object Leitner {

    /** Days until due for [box] (1 to 5: 1, 3, 7, 14, 30). */
    fun interval(box: Int): Int = Rules.LEITNER_INTERVAL_DAYS[box.coerceIn(Rules.LEITNER_FIRST_BOX, Rules.LEITNER_LAST_BOX) - 1]

    /** REVIEW-003: a newly answered word enters box 1, due the next day. */
    fun enter(answered: LocalDate): LeitnerState =
        LeitnerState(Rules.LEITNER_FIRST_BOX, answered.plusDays(interval(Rules.LEITNER_FIRST_BOX).toLong()))

    /**
     * REVIEW-004: right moves up a box (box 5 stays 5), wrong or "I don't know" back to box 1;
     * due on the answer date plus the new box's interval.
     */
    fun next(box: Int, correct: Boolean, date: LocalDate): LeitnerState {
        val newBox = if (correct) minOf(box + 1, Rules.LEITNER_LAST_BOX) else Rules.LEITNER_FIRST_BOX
        return LeitnerState(newBox, date.plusDays(interval(newBox).toLong()))
    }

    /**
     * REVIEW-008: the state a word marked known keeps when it has review answers from an earlier
     * meeting: the last box, due its interval after [date]. A word without any leaves review.
     */
    fun known(date: LocalDate): LeitnerState =
        LeitnerState(Rules.LEITNER_LAST_BOX, date.plusDays(interval(Rules.LEITNER_LAST_BOX).toLong()))

    /** REVIEW-004: due when the due date is today or earlier. */
    fun isDue(due: LocalDate, today: LocalDate): Boolean = !due.isAfter(today)
}
