package com.derekwinters.vocabulary.ui.review

import com.derekwinters.vocabulary.data.HistoryItem
import com.derekwinters.vocabulary.data.ReviewSummary
import com.derekwinters.vocabulary.data.WordRecordEntity
import com.derekwinters.vocabulary.data.WordRecordKind
import com.derekwinters.vocabulary.words.WordSnapshot
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** Requirement IDs refer to docs/spec/review.md. Pure functions behind the Review tab. */
class ReviewModelsTest {

    private val dec4: LocalDate = LocalDate.of(2026, 12, 4)

    private fun record(id: Long, date: LocalDate, chosen: Int?, correctOption: Int = 0): WordRecordEntity {
        val snap = WordSnapshot("w$id", "word$id", "noun", 5, "def $id")
        val at = date.atStartOfDay().toInstant(ZoneOffset.UTC)
        return WordRecordEntity(
            id = id, date = date, kind = WordRecordKind.DAILY, purpose = "daily", wordId = snap.id,
            word = snap.word, pos = snap.pos, wordLevel = snap.level, definition = snap.definition,
            options = listOf(snap, snap.copy(id = "a"), snap.copy(id = "b"), snap.copy(id = "c")),
            correctOption = correctOption, chosenAt = at, traceId = null, answeredAt = at,
            chosenOption = chosen, correct = chosen == correctOption,
        )
    }

    // REVIEW-001: grouped by date, newest first, each group keeping the history's order.
    @Test
    fun groupsByDateKeepingOrder() {
        val a = HistoryItem(record(3, dec4, 0), null)
        val b = HistoryItem(record(2, dec4, 1), null)
        val c = HistoryItem(record(1, dec4.minusDays(2), null), null)
        val days = ReviewModels.groupByDate(listOf(a, b, c))
        assertEquals(listOf(dec4, dec4.minusDays(2)), days.map { it.date })
        assertEquals(listOf(a, b), days[0].items)
        assertEquals(listOf(c), days[1].items)
        assertEquals(emptyList<HistoryDay>(), ReviewModels.groupByDate(emptyList()))
    }

    // REVIEW-001: "Review n due words", "Nothing due — next review date", "Nothing to review yet".
    @Test
    fun buttonFollowsTheSummary() {
        assertEquals(ReviewButton.Due(2), ReviewModels.button(ReviewSummary(2, null, true)))
        assertEquals(ReviewButton.NothingDue(dec4), ReviewModels.button(ReviewSummary(0, dec4, true)))
        assertEquals(ReviewButton.NothingYet, ReviewModels.button(ReviewSummary(0, null, false)))
    }

    // REVIEW-005: no badge at 0, the count up to 99, then "99+".
    @Test
    fun badgeIsCappedAt99() {
        assertNull(ReviewModels.badgeText(0))
        assertEquals("1", ReviewModels.badgeText(1))
        assertEquals("99", ReviewModels.badgeText(99))
        assertEquals("99+", ReviewModels.badgeText(100))
    }

    // REVIEW-001: ✓ right, ✗ wrong, ? "I don't know".
    @Test
    fun resultOfARecord() {
        assertEquals(HistoryResult.RIGHT, ReviewModels.result(record(1, dec4, 0)))
        assertEquals(HistoryResult.WRONG, ReviewModels.result(record(1, dec4, 2)))
        assertEquals(HistoryResult.DONT_KNOW, ReviewModels.result(record(1, dec4, null)))
    }

    // REVIEW-005, REVIEW-007: the date is re-read from the app clock and emitted only when it changes.
    @Test
    fun currentDatesFollowTheClock() = runBlocking {
        val zone = ZoneId.of("America/New_York")
        val instants = ArrayDeque(
            listOf(
                dec4.atTime(23, 58).atZone(zone).toInstant(),
                dec4.atTime(23, 59).atZone(zone).toInstant(),
                dec4.plusDays(1).atTime(0, 1).atZone(zone).toInstant(),
            ),
        )
        val clock = object : Clock() {
            override fun getZone(): ZoneId = zone

            override fun withZone(zone: ZoneId?): Clock = this

            override fun instant(): Instant = instants.removeFirst()
        }
        assertEquals(listOf(dec4, dec4.plusDays(1)), ReviewModels.currentDates(clock, pollMillis = 0).take(2).toList())
    }
}
