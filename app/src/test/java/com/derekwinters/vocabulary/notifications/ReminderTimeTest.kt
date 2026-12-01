package com.derekwinters.vocabulary.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Requirement IDs refer to docs/spec/notifications.md. */
class ReminderTimeTest {

    private val newYork = ZoneId.of("America/New_York")
    private val nine = 9 * 60

    private fun at(zone: ZoneId, y: Int, m: Int, d: Int, h: Int, min: Int) =
        LocalDateTime.of(y, m, d, h, min).atZone(zone).toInstant()

    // NOTIF-003: before the reminder time, the alarm is today at that time.
    @Test
    fun beforeTheTimeIsToday() {
        val next = nextTriggerTime(at(newYork, 2026, 12, 4, 8, 15), newYork, nine)
        assertEquals(LocalDateTime.of(2026, 12, 4, 9, 0), next.toLocalDateTime())
    }

    // NOTIF-003: strictly after now; at exactly the reminder time it is tomorrow's.
    @Test
    fun exactlyNowRollsToTomorrow() {
        val now = at(newYork, 2026, 12, 4, 9, 0)
        val next = nextTriggerTime(now, newYork, nine)
        assertEquals(LocalDateTime.of(2026, 12, 5, 9, 0), next.toLocalDateTime())
        assertTrue(next.toInstant().isAfter(now))
    }

    // NOTIF-003: after the time, tomorrow; across a month and year end too.
    @Test
    fun afterTheTimeIsTomorrow() {
        val next = nextTriggerTime(at(newYork, 2026, 12, 31, 9, 1), newYork, nine)
        assertEquals(LocalDateTime.of(2027, 1, 1, 9, 0), next.toLocalDateTime())
    }

    // NOTIF-003: minute precision, including the last minute of the day.
    @Test
    fun lastMinuteOfTheDay() {
        val next = nextTriggerTime(at(newYork, 2026, 12, 4, 23, 58), newYork, 23 * 60 + 59)
        assertEquals(LocalDateTime.of(2026, 12, 4, 23, 59), next.toLocalDateTime())
    }

    // NOTIF-003: 02:30 does not exist on 8 March 2026 in New York (02:00 jumps to 03:00), so the
    // alarm fires at the first instant after the gap, 03:00 EDT.
    @Test
    fun daylightSavingGapFiresAtTheEndOfTheGap() {
        val now = at(newYork, 2026, 3, 8, 0, 30)
        val next = nextTriggerTime(now, newYork, 2 * 60 + 30)
        assertEquals(LocalDateTime.of(2026, 3, 8, 3, 0), next.toLocalDateTime())
        assertEquals(ZoneOffset.ofHours(-4), next.offset)
    }

    // NOTIF-003: 01:30 happens twice on 1 November 2026 in New York; the alarm is the first, EDT.
    @Test
    fun daylightSavingOverlapFiresAtTheFirstOccurrence() {
        val now = at(newYork, 2026, 11, 1, 0, 10)
        val next = nextTriggerTime(now, newYork, 90)
        assertEquals(LocalDateTime.of(2026, 11, 1, 1, 30), next.toLocalDateTime())
        assertEquals(ZoneOffset.ofHours(-4), next.offset)
    }

    // NOTIF-003: once the first 01:30 has passed, the second 01:30 does not fire again that day.
    @Test
    fun overlapDoesNotFireTwice() {
        val firstOccurrence = LocalDateTime.of(2026, 11, 1, 1, 30).atOffset(ZoneOffset.ofHours(-4)).toInstant()
        val next = nextTriggerTime(firstOccurrence.plusSeconds(60), newYork, 90)
        assertEquals(LocalDateTime.of(2026, 11, 2, 1, 30), next.toLocalDateTime())
    }

    // NOTIF-003: the reminder is local wall-clock time; after moving zones it stays 09:00 there.
    @Test
    fun zoneChangeKeepsTheWallClockTime() {
        val now = at(newYork, 2026, 12, 4, 6, 0) // 11:00 in London
        val inNewYork = nextTriggerTime(now, newYork, nine)
        val london = ZoneId.of("Europe/London")
        val inLondon = nextTriggerTime(now, london, nine)
        assertEquals(LocalDateTime.of(2026, 12, 4, 9, 0), inNewYork.toLocalDateTime())
        assertEquals(LocalDateTime.of(2026, 12, 5, 9, 0), inLondon.toLocalDateTime())
        assertEquals(london, inLondon.zone)
    }

    // NOTIF-003: out-of-range minutes are a programming error.
    @Test(expected = IllegalArgumentException::class)
    fun rejectsMinutePastTheDay() {
        nextTriggerTime(at(newYork, 2026, 12, 4, 8, 0), newYork, 24 * 60)
    }
}
