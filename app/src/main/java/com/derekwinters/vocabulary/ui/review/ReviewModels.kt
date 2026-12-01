package com.derekwinters.vocabulary.ui.review

import com.derekwinters.vocabulary.data.HistoryItem
import com.derekwinters.vocabulary.data.ReviewSummary
import com.derekwinters.vocabulary.data.WordRecordEntity
import com.derekwinters.vocabulary.data.answeredDontKnow
import com.derekwinters.vocabulary.words.LevelInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import java.time.Clock
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** REVIEW-001: one date's group of the history, its words newest first. */
data class HistoryDay(
    val date: LocalDate,
    val items: List<HistoryItem>,
)

/** REVIEW-001: what the button at the top of the Review tab says. */
sealed interface ReviewButton {
    /** "Review *n* due words", enabled. */
    data class Due(val count: Int) : ReviewButton

    /** "Nothing due — next review *date*", disabled; [next] is null when no word in review matches the list. */
    data class NothingDue(val next: LocalDate?) : ReviewButton

    /** "Nothing to review yet", disabled: no word was answered. */
    data object NothingYet : ReviewButton
}

/** REVIEW-001: the Review tab's state. [levels] by level number, for WORD-012 labels. */
data class ReviewTabState(
    val button: ReviewButton,
    val days: List<HistoryDay>,
    val levels: Map<Int, LevelInfo>,
)

/** REVIEW-001: the three answers a history row can show. */
enum class HistoryResult { RIGHT, WRONG, DONT_KNOW }

object ReviewModels {

    /** REVIEW-005: the badge is capped at this, shown as "99+". */
    const val BADGE_CAP = 99

    /**
     * REVIEW-001: groups [items] (already newest first) by date, keeping their order. Dates are
     * newest first because the items are.
     */
    fun groupByDate(items: List<HistoryItem>): List<HistoryDay> {
        val days = LinkedHashMap<LocalDate, MutableList<HistoryItem>>()
        for (item in items) days.getOrPut(item.record.date) { mutableListOf() } += item
        return days.map { (date, rows) -> HistoryDay(date, rows) }
    }

    /** REVIEW-001: the button for [summary]. */
    fun button(summary: ReviewSummary): ReviewButton = when {
        summary.dueCount > 0 -> ReviewButton.Due(summary.dueCount)
        !summary.hasReviewWords -> ReviewButton.NothingYet
        else -> ReviewButton.NothingDue(summary.nextDue)
    }

    /** REVIEW-005: the badge text for [dueCount], or null for no badge. */
    fun badgeText(dueCount: Int): String? = when {
        dueCount <= 0 -> null
        dueCount > BADGE_CAP -> "$BADGE_CAP+"
        else -> dueCount.toString()
    }

    /** REVIEW-001: right, wrong or "I don't know" for an answered record. */
    fun result(record: WordRecordEntity): HistoryResult = when {
        record.answeredDontKnow -> HistoryResult.DONT_KNOW
        record.correct == true -> HistoryResult.RIGHT
        else -> HistoryResult.WRONG
    }

    /**
     * REVIEW-005, REVIEW-007: today's local date from the app clock (CORE-CLOCK-001), emitted now
     * and again whenever it changes; the clock is read every [pollMillis].
     */
    fun currentDates(clock: Clock, pollMillis: Long = 60_000L): Flow<LocalDate> = flow {
        while (true) {
            emit(LocalDate.now(clock))
            delay(pollMillis)
        }
    }.distinctUntilChanged()

    /** REVIEW-001: a history date heading, "Friday, December 4, 2026" in en-US. */
    fun fullDate(date: LocalDate): String = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL))

    /** A short date in running text, "Dec 4, 2026" in en-US. */
    fun mediumDate(date: LocalDate): String = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
}
