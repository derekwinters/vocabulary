package com.derekwinters.vocabulary.ui.settings

import android.Manifest
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.util.Date
import java.util.TimeZone

/**
 * NOTIF-008: re-arms the reminder alarm, or cancels it when the reminder is off, after Settings
 * turns the reminder on or off or changes its time.
 */
@Suppress("UNUSED_PARAMETER")
internal fun rescheduleReminder(context: Context) {
    // TODO(#12): call the ReminderScheduler's reschedule here once issue #12 lands.
}

/** NOTIF-001: the reminder's notification channel. */
private const val DAILY_WORD_CHANNEL_ID = "daily_word"

/** SETTINGS-002: whether POST_NOTIFICATIONS must be asked for (Android 13+ and not granted). */
internal fun needsNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

/**
 * NOTIF-009: notifications are blocked when the app's notifications are off (which includes the
 * permission denied on Android 13+) or the daily word channel is turned off.
 */
internal fun notificationsBlocked(context: Context): Boolean {
    if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return true
    val manager = context.getSystemService(NotificationManager::class.java) ?: return false
    val channel = manager.getNotificationChannel(DAILY_WORD_CHANNEL_ID) ?: return false
    return channel.importance == NotificationManager.IMPORTANCE_NONE
}

/** NOTIF-009 "Open settings": the app's system notification settings. */
internal fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/** SETTINGS-005: whether the device uses the 24-hour clock. */
internal fun is24Hour(context: Context): Boolean = android.text.format.DateFormat.is24HourFormat(context)

/**
 * SETTINGS-008: [minuteOfDay] as the device shows a time ("9:00 AM", "09:00"), in its locale and
 * 12/24-hour setting. No clock is read: the minute is formatted as a time on the epoch day in UTC.
 */
internal fun formatMinuteOfDay(context: Context, minuteOfDay: Int): String {
    val format = android.text.format.DateFormat.getTimeFormat(context)
    format.timeZone = TimeZone.getTimeZone("UTC")
    return format.format(Date(minuteOfDay * 60_000L))
}
