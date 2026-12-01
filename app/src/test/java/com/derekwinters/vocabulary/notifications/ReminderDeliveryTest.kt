package com.derekwinters.vocabulary.notifications

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Requirement IDs refer to docs/spec/notifications.md. */
class ReminderDeliveryTest {

    private val zone = ZoneId.of("America/New_York")
    private val today = LocalDate.of(2026, 12, 4)
    private val scheduled = LocalDateTime.of(2026, 12, 4, 9, 0).atZone(zone).toInstant()

    private class Fakes(
        var enabled: Boolean = true,
        var word: DayWord? = DayWord(level = 6, answered = false),
        var lastNotified: LocalDate? = null,
    ) {
        val events = mutableListOf<String>()
        val posted = mutableListOf<Int>()
        val chosenFor = mutableListOf<LocalDate>()
    }

    private fun delivery(fakes: Fakes, lateBy: Duration = Duration.ofMinutes(3)): ReminderDelivery {
        val clock = Clock.fixed(scheduled.plus(lateBy), zone)
        return ReminderDelivery(
            clock = clock,
            rearm = { fakes.events += "rearm" },
            reminderEnabled = { fakes.events += "enabled?"; fakes.enabled },
            wordOfTheDay = { date -> fakes.events += "word"; fakes.chosenFor += date; fakes.word },
            lastNotified = object : LastNotifiedStore {
                override fun get(): LocalDate? = fakes.lastNotified
                override fun set(date: LocalDate) {
                    fakes.events += "remember"
                    fakes.lastNotified = date
                }
            },
            post = { level -> fakes.events += "post"; fakes.posted += level },
        )
    }

    // NOTIF-004: re-arms first, chooses the day's word for the current local date, then posts
    // with the word's level, remembering the date (NOTIF-010).
    @Test
    fun postsOnTime() = runBlocking {
        val fakes = Fakes()
        val decision = delivery(fakes).onAlarm(scheduled)
        assertEquals(DeliveryDecision.POST, decision)
        assertEquals(listOf("rearm", "enabled?", "word", "remember", "post"), fakes.events)
        assertEquals(listOf(today), fakes.chosenFor)
        assertEquals(listOf(6), fakes.posted)
        assertEquals(today, fakes.lastNotified)
    }

    // NOTIF-005 and its invariant: an answered word suppresses the notification, not the schedule.
    @Test
    fun answeredWordIsNotNotifiedButTheAlarmIsRearmed() = runBlocking {
        val fakes = Fakes(word = DayWord(level = 6, answered = true))
        assertEquals(DeliveryDecision.SKIP_ANSWERED, delivery(fakes).onAlarm(scheduled))
        assertEquals("rearm", fakes.events.first())
        assertEquals(emptyList<Int>(), fakes.posted)
        assertEquals(null, fakes.lastNotified)
    }

    // NOTIF-010: more than 2 hours late is not shown; exactly 2 hours is.
    @Test
    fun staleDeliveryIsNotShown() = runBlocking {
        val late = Fakes()
        assertEquals(
            DeliveryDecision.SKIP_STALE,
            delivery(late, Duration.ofHours(2).plusSeconds(1)).onAlarm(scheduled),
        )
        assertEquals("rearm", late.events.first())
        assertEquals(emptyList<Int>(), late.posted)

        val justInTime = Fakes()
        assertEquals(DeliveryDecision.POST, delivery(justInTime, Duration.ofHours(2)).onAlarm(scheduled))
    }

    // NOTIF-010: at most one notification per date.
    @Test
    fun secondDeliveryForTheSameDateIsIgnored() = runBlocking {
        val fakes = Fakes(lastNotified = today)
        assertEquals(DeliveryDecision.SKIP_ALREADY_NOTIFIED, delivery(fakes).onAlarm(scheduled))
        assertEquals("rearm", fakes.events.first())
        assertEquals(emptyList<Int>(), fakes.posted)
    }

    // NOTIF-010: yesterday's date does not block today.
    @Test
    fun yesterdaysNotificationDoesNotBlockToday() = runBlocking {
        val fakes = Fakes(lastNotified = today.minusDays(1))
        assertEquals(DeliveryDecision.POST, delivery(fakes).onAlarm(scheduled))
    }

    // NOTIF-008: a delivery racing a switch-off posts nothing and chooses nothing; the re-arm
    // (which cancels) still runs first.
    @Test
    fun disabledReminderPostsNothing() = runBlocking {
        val fakes = Fakes(enabled = false)
        assertEquals(DeliveryDecision.SKIP_DISABLED, delivery(fakes).onAlarm(scheduled))
        assertEquals(listOf("rearm", "enabled?"), fakes.events)
    }

    // TODAY-007: no word (the word list failed to load) means no notification.
    @Test
    fun noWordPostsNothing() = runBlocking {
        val fakes = Fakes(word = null)
        assertEquals(DeliveryDecision.SKIP_NO_WORD, delivery(fakes).onAlarm(scheduled))
        assertEquals(emptyList<Int>(), fakes.posted)
    }

    // NOTIF-010: the pure decision, in order: already notified, stale, answered.
    @Test
    fun decisionPrecedence() {
        val now = scheduled.plus(Duration.ofHours(3))
        assertEquals(
            DeliveryDecision.SKIP_ALREADY_NOTIFIED,
            ReminderDelivery.decide(scheduled, now, today, today, DayWord(1, answered = true)),
        )
        assertEquals(
            DeliveryDecision.SKIP_STALE,
            ReminderDelivery.decide(scheduled, now, today, null, DayWord(1, answered = true)),
        )
        assertEquals(
            DeliveryDecision.SKIP_ANSWERED,
            ReminderDelivery.decide(scheduled, scheduled, today, null, DayWord(1, answered = true)),
        )
        assertEquals(
            DeliveryDecision.POST,
            ReminderDelivery.decide(null, now, today, null, DayWord(1, answered = false)),
        )
    }
}
