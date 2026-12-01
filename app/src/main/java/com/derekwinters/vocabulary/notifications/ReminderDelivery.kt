package com.derekwinters.vocabulary.notifications

import android.content.Context
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** What a delivered alarm needs to know about the day's word: its level and whether it is answered. */
data class DayWord(val level: Int, val answered: Boolean)

/** What [ReminderDelivery.onAlarm] did. */
enum class DeliveryDecision {
    /** NOTIF-004: posted. */
    POST,

    /** NOTIF-008: the reminder was turned off after the alarm was armed. */
    SKIP_DISABLED,

    /** NOTIF-010: this date already had its notification. */
    SKIP_ALREADY_NOTIFIED,

    /** NOTIF-010: delivered more than [ReminderDelivery.STALE_AFTER] after its scheduled time. */
    SKIP_STALE,

    /** NOTIF-005: the day's word is already answered. */
    SKIP_ANSWERED,

    /** TODAY-007: no word could be chosen (the word list failed to load). */
    SKIP_NO_WORD,
}

/** NOTIF-010: the last date a reminder was posted for, kept locally (not in Room, not restored). */
interface LastNotifiedStore {
    fun get(): LocalDate?

    fun set(date: LocalDate)
}

/** [LastNotifiedStore] in the app's private SharedPreferences. */
class SharedPrefsLastNotifiedStore(context: Context) : LastNotifiedStore {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    override fun get(): LocalDate? = prefs.getString(KEY, null)?.let {
        try {
            LocalDate.parse(it)
        } catch (e: DateTimeParseException) {
            null
        }
    }

    override fun set(date: LocalDate) {
        prefs.edit().putString(KEY, date.toString()).apply()
    }

    companion object {
        const val FILE = "reminder"
        private const val KEY = "last_notified_date"
    }
}

/**
 * NOTIF-004: what happens when the reminder alarm is delivered. Everything Android-specific is
 * passed in, so the order and the decision are unit tested.
 *
 * [rearm] arms the next alarm (or cancels it when the reminder is off); [wordOfTheDay] chooses the
 * date's word if none is chosen yet (SELECT-007); [post] shows the notification for a level. The
 * current instant and local date come from [clock] (CORE-CLOCK-001).
 */
class ReminderDelivery(
    private val clock: Clock,
    private val rearm: suspend () -> Unit,
    private val reminderEnabled: suspend () -> Boolean,
    private val wordOfTheDay: suspend (LocalDate) -> DayWord?,
    private val lastNotified: LastNotifiedStore,
    private val post: (level: Int) -> Unit,
) {
    /**
     * Handles one delivery of the alarm that was scheduled for [scheduledAt] (null when the alarm
     * carried no time; it is then never stale).
     *
     * NOTIF-005 invariant: the next alarm is armed first, before anything can return early, so
     * answering (or any skip) suppresses only this notification, never the schedule.
     */
    suspend fun onAlarm(scheduledAt: Instant?): DeliveryDecision {
        rearm()
        if (!reminderEnabled()) return DeliveryDecision.SKIP_DISABLED
        val now = clock.instant()
        val today = LocalDate.now(clock)
        val word = wordOfTheDay(today)
        val decision = decide(scheduledAt, now, today, lastNotified.get(), word)
        if (decision == DeliveryDecision.POST && word != null) {
            lastNotified.set(today)
            post(word.level)
        }
        return decision
    }

    companion object {
        /** NOTIF-010: a delivery later than this after its scheduled time is not shown. */
        val STALE_AFTER: Duration = Duration.ofHours(2)

        /** NOTIF-005, NOTIF-010: whether to post for [today], given the chosen [word]. */
        fun decide(
            scheduledAt: Instant?,
            now: Instant,
            today: LocalDate,
            lastNotified: LocalDate?,
            word: DayWord?,
        ): DeliveryDecision = when {
            lastNotified == today -> DeliveryDecision.SKIP_ALREADY_NOTIFIED
            scheduledAt != null && Duration.between(scheduledAt, now) > STALE_AFTER -> DeliveryDecision.SKIP_STALE
            word == null -> DeliveryDecision.SKIP_NO_WORD
            word.answered -> DeliveryDecision.SKIP_ANSWERED
            else -> DeliveryDecision.POST
        }
    }
}
