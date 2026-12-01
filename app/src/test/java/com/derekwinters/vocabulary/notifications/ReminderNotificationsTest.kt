package com.derekwinters.vocabulary.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.res.Resources
import android.provider.Settings
import com.derekwinters.vocabulary.MainActivity
import com.derekwinters.vocabulary.R
import com.derekwinters.vocabulary.ui.Routes
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Requirement IDs refer to docs/spec/notifications.md. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ReminderNotificationsTest {

    private val app: Application = RuntimeEnvironment.getApplication()
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val alarms = app.getSystemService(AlarmManager::class.java)
    private val zone = ZoneId.of("America/New_York")

    @After
    fun clearPrefs() {
        app.getSharedPreferences(SharedPrefsLastNotifiedStore.FILE, Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun posted(): Notification {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ReminderNotifications.ensureChannel(app)
        ReminderNotifications.post(app, level = 6)
        return checkNotNull(shadowOf(manager).getNotification(ReminderNotifications.NOTIFICATION_ID))
    }

    // NOTIF-001: one channel, daily_word, "Daily word", default importance.
    @Test
    fun channelIsCreated() {
        ReminderNotifications.ensureChannel(app)
        val channels = manager.notificationChannels
        assertEquals(1, channels.size)
        val channel = channels.single()
        assertEquals("daily_word", channel.id)
        assertEquals("Daily word", channel.name.toString())
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, channel.importance)
    }

    // NOTIF-006: the text is built from the level only.
    @Test
    fun textNamesOnlyTheLevel() {
        val content = ReminderMessage.content(app.resources, level = 6)
        assertEquals("Word of the day", content.title)
        assertEquals("Your word of the day is ready — level 6", content.text)
    }

    // NOTIF-006 invariant: the builder's signature takes no word: only the resources and the level.
    @Test
    fun textBuilderTakesNoWord() {
        val builders = ReminderMessage::class.java.declaredMethods.filter { it.name == "content" }
        assertEquals(1, builders.size)
        assertEquals(
            listOf(Resources::class.java, Int::class.javaPrimitiveType),
            builders.single().parameterTypes.toList(),
        )
    }

    // NOTIF-006, NOTIF-007: title, text, channel, auto-cancel, no actions, lock screen the same
    // as the full notification, and no word anywhere (it has only the level to show).
    @Test
    fun notificationContent() {
        val n = posted()
        assertEquals("daily_word", n.channelId)
        assertEquals("Word of the day", n.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals(
            "Your word of the day is ready — level 6",
            n.extras.getCharSequence(Notification.EXTRA_TEXT).toString(),
        )
        assertNull(n.extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
        assertNull(n.tickerText)
        assertTrue(n.flags and Notification.FLAG_AUTO_CANCEL != 0)
        assertTrue(n.actions == null || n.actions.isEmpty())
        assertEquals(Notification.VISIBILITY_PUBLIC, n.visibility)
        assertNull(n.publicVersion)
        assertEquals(R.drawable.ic_notification, n.smallIcon.resId)
    }

    // NOTIF-007: the tap opens MainActivity on Today through an immutable PendingIntent.
    @Test
    fun tapOpensTodayImmutably() {
        val tap: PendingIntent = checkNotNull(posted().contentIntent)
        val shadow = shadowOf(tap)
        assertTrue(shadow.isActivityIntent)
        assertTrue(shadow.flags and PendingIntent.FLAG_IMMUTABLE != 0)
        val intent = shadow.savedIntent
        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertEquals(Routes.TODAY, intent.getStringExtra(ReminderNotifications.EXTRA_ROUTE))
    }

    // NOTIF-005, TODAY-006: answering cancels a showing notification.
    @Test
    fun cancelRemovesIt() {
        posted()
        ReminderNotifications.cancel(app)
        assertNull(shadowOf(manager).getNotification(ReminderNotifications.NOTIFICATION_ID))
    }

    // NOTIF-009: blocked when the permission is denied (Android 13+), notifications are off for
    // the app, or the channel is turned off.
    @Test
    fun blockedStates() {
        ReminderNotifications.ensureChannel(app)
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(ReminderNotifications.notificationsBlocked(app))

        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(ReminderNotifications.notificationsBlocked(app))

        shadowOf(manager).setNotificationsEnabled(false)
        assertTrue(ReminderNotifications.notificationsBlocked(app))
        shadowOf(manager).setNotificationsEnabled(true)

        assertFalse(ReminderNotifications.notificationsBlocked(app))
        // The user turning the channel off; Robolectric hands back the stored channel itself.
        manager.getNotificationChannel(ReminderNotifications.CHANNEL_ID).importance =
            NotificationManager.IMPORTANCE_NONE
        assertTrue(ReminderNotifications.notificationsBlocked(app))
        // Re-creating the channel at the next start never turns it back on.
        ReminderNotifications.ensureChannel(app)
        assertTrue(ReminderNotifications.notificationsBlocked(app))
    }

    // NOTIF-009: "Open settings" opens the app's system notification settings.
    @Test
    fun settingsIntentNamesTheApp() {
        val intent = ReminderNotifications.notificationSettingsIntent(app)
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, intent.action)
        assertEquals(app.packageName, intent.getStringExtra(Settings.EXTRA_APP_PACKAGE))
    }

    // NOTIF-003: an enabled reminder arms one inexact, allow-while-idle RTC_WAKEUP alarm at the
    // next reminder time, carrying its scheduled time for NOTIF-010.
    @Test
    fun armsOneAllowWhileIdleAlarm() {
        val now = LocalDateTime.of(2026, 12, 4, 9, 40).atZone(zone).toInstant()
        val clock = Clock.fixed(now, zone)
        val at = ReminderScheduler.arm(app, clock, enabled = true, minuteOfDay = 9 * 60)
        val expected = LocalDateTime.of(2026, 12, 5, 9, 0).atZone(zone).toInstant()
        assertEquals(expected, at)

        // Re-arming replaces the alarm rather than adding one.
        ReminderScheduler.arm(app, clock, enabled = true, minuteOfDay = 9 * 60)
        val scheduled = shadowOf(alarms).scheduledAlarms
        assertEquals(1, scheduled.size)
        val alarm = scheduled.single()
        assertEquals(AlarmManager.RTC_WAKEUP, alarm.getType())
        assertEquals(expected.toEpochMilli(), alarm.triggerAtMs)
        assertTrue(alarm.isAllowWhileIdle)
        val operation = checkNotNull(alarm.operation)
        assertTrue(shadowOf(operation).isBroadcastIntent)
        assertTrue(shadowOf(operation).flags and PendingIntent.FLAG_IMMUTABLE != 0)
        val intent = shadowOf(operation).savedIntent
        assertEquals(ReminderAlarmReceiver::class.java.name, intent.component?.className)
        assertEquals(expected.toEpochMilli(), intent.getLongExtra(ReminderAlarmReceiver.EXTRA_SCHEDULED_AT, -1))
    }

    // NOTIF-008: turning the reminder off cancels the alarm.
    @Test
    fun disablingCancelsTheAlarm() {
        val clock = Clock.fixed(LocalDateTime.of(2026, 12, 4, 9, 40).atZone(zone).toInstant(), zone)
        ReminderScheduler.arm(app, clock, enabled = true, minuteOfDay = 9 * 60)
        assertNotNull(shadowOf(alarms).peekNextScheduledAlarm())
        assertNull(ReminderScheduler.arm(app, clock, enabled = false, minuteOfDay = 9 * 60))
        assertEquals(0, shadowOf(alarms).scheduledAlarms.size)
    }

    // NOTIF-010: the last notified date is kept in local preferences.
    @Test
    fun lastNotifiedDateIsRemembered() {
        val store = SharedPrefsLastNotifiedStore(app)
        assertNull(store.get())
        store.set(LocalDate.of(2026, 12, 4))
        assertEquals(LocalDate.of(2026, 12, 4), SharedPrefsLastNotifiedStore(app).get())
    }
}
