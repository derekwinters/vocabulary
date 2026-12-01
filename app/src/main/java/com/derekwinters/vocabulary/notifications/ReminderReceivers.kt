package com.derekwinters.vocabulary.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.derekwinters.vocabulary.VocabularyApp
import com.derekwinters.vocabulary.data.answered
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant

/** Runs [block] off the main thread for a receiver, keeping the broadcast alive until it ends. */
private fun BroadcastReceiver.runAsync(tag: String, block: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
        try {
            block()
        } catch (e: Exception) {
            Log.w(tag, "reminder work failed", e)
        } finally {
            pending.finish()
        }
    }
}

/**
 * NOTIF-004: the reminder alarm. Re-arms tomorrow's alarm first, then, for the current local date,
 * chooses the word of the day if needed (SELECT-007) and posts the notification unless it is
 * answered (NOTIF-005), late (NOTIF-010) or already posted for that date (NOTIF-010). Not
 * exported: only the app's own alarm reaches it.
 */
class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_ALARM) return
        val app = context.applicationContext as VocabularyApp
        val scheduledAt = intent.getLongExtra(EXTRA_SCHEDULED_AT, NO_TIME)
            .takeIf { it != NO_TIME }
            ?.let { Instant.ofEpochMilli(it) }
        runAsync(TAG) {
            val delivery = ReminderDelivery(
                clock = app.clock,
                rearm = { ReminderScheduler.rescheduleNow(app) },
                reminderEnabled = { app.repository.profile.first()?.reminderEnabled == true },
                wordOfTheDay = { date ->
                    app.repository.wordOfTheDay(date)?.let { DayWord(level = it.wordLevel, answered = it.answered) }
                },
                lastNotified = SharedPrefsLastNotifiedStore(app),
                post = { level -> ReminderNotifications.post(app, level) },
            )
            delivery.onAlarm(scheduledAt)
        }
    }

    companion object {
        private const val TAG = "ReminderAlarmReceiver"
        private const val NO_TIME = Long.MIN_VALUE
        const val ACTION_ALARM = "com.derekwinters.vocabulary.action.REMINDER_ALARM"

        /** The epoch millisecond the alarm was armed for, for the NOTIF-010 staleness check. */
        const val EXTRA_SCHEDULED_AT = "com.derekwinters.vocabulary.extra.SCHEDULED_AT"
    }
}

/**
 * NOTIF-008: recomputes the alarm after a restart, a clock or time-zone change, and an app update,
 * since Android drops alarms on reboot and the next 09:00 moves with the zone.
 */
class ReminderRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in ACTIONS) return
        runAsync(TAG) { ReminderScheduler.rescheduleNow(context.applicationContext) }
    }

    companion object {
        private const val TAG = "ReminderReschedule"

        /** The broadcasts the manifest registers this receiver for. */
        val ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
        )
    }
}
