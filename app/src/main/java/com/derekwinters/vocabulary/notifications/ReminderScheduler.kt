package com.derekwinters.vocabulary.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.derekwinters.vocabulary.VocabularyApp
import com.derekwinters.vocabulary.rules.Rules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Instant

/**
 * Arms the one daily reminder alarm (NOTIF-003) from the stored profile, or cancels it while the
 * reminder is off.
 *
 * Call [reschedule] whenever NOTIF-008 says the alarm is recomputed: after the reminder is turned
 * on or off or its time changes (Settings, onboarding), after a restore (BACKUP-008). App start,
 * each delivery, boot, time and zone changes and app updates are already wired here.
 *
 * NOTIF-003 invariant: the alarm is inexact, `setAndAllowWhileIdle(RTC_WAKEUP, …)`; the app never
 * uses or declares exact alarms (`pr.yml` fails on any exact-alarm call under app/src/main).
 */
object ReminderScheduler {
    private const val TAG = "ReminderScheduler"
    private const val ALARM_REQUEST_CODE = 1

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()

    /**
     * Fire-and-forget: re-reads the reminder setting and re-arms or cancels the alarm in the
     * background, so it is safe to call from the main thread right after saving the setting
     * (the database write must have finished, e.g. after `setReminderEnabled` returns). Failures
     * are logged, never thrown.
     */
    fun reschedule(context: Context) {
        val app = context.applicationContext
        scope.launch {
            try {
                rescheduleNow(app)
            } catch (e: Exception) {
                Log.w(TAG, "could not re-arm the reminder", e)
            }
        }
    }

    /**
     * Re-reads the reminder setting and re-arms or cancels the alarm, returning when it is done.
     * Returns the instant armed, or null when the reminder is off (or there is no profile yet).
     */
    suspend fun rescheduleNow(context: Context): Instant? {
        val app = context.applicationContext as VocabularyApp
        // The stored profile only: no need to load the word list to read two settings.
        val profile = app.repository.profile.first()
        return mutex.withLock {
            arm(
                context = app,
                clock = app.clock,
                enabled = profile?.reminderEnabled == true,
                minuteOfDay = profile?.reminderMinuteOfDay ?: Rules.DEFAULT_REMINDER_MINUTE_OF_DAY,
            )
        }
    }

    /**
     * NOTIF-003, NOTIF-008: arms the alarm at the next [minuteOfDay] strictly after now, in the
     * clock's current zone, replacing any armed one; or cancels it when not [enabled]. Returns
     * the instant armed, or null.
     */
    internal fun arm(context: Context, clock: Clock, enabled: Boolean, minuteOfDay: Int): Instant? {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        if (!enabled) {
            PendingIntent.getBroadcast(
                context,
                ALARM_REQUEST_CODE,
                alarmIntent(context),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )?.let {
                alarmManager.cancel(it)
                it.cancel()
            }
            return null
        }
        val at = nextTriggerTime(clock.instant(), clock.zone, minuteOfDay).toInstant()
        val operation = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            alarmIntent(context).putExtra(ReminderAlarmReceiver.EXTRA_SCHEDULED_AT, at.toEpochMilli()),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), operation)
        return at
    }

    private fun alarmIntent(context: Context): Intent =
        Intent(context, ReminderAlarmReceiver::class.java).setAction(ReminderAlarmReceiver.ACTION_ALARM)
}
