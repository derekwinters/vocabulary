package com.derekwinters.vocabulary.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.derekwinters.vocabulary.notifications.ReminderNotifications
import com.derekwinters.vocabulary.notifications.ReminderScheduler
import java.util.Date
import java.util.TimeZone

/**
 * NOTIF-008: re-arms the reminder alarm, or cancels it when the reminder is off, after Settings
 * turns the reminder on or off or changes its time (called once the setting is saved).
 */
internal fun rescheduleReminder(context: Context) = ReminderScheduler.reschedule(context)

/** NOTIF-009 "Open settings": the app's system notification settings, or its app info page. */
internal fun openAppNotificationSettings(context: Context) {
    try {
        context.startActivity(ReminderNotifications.notificationSettingsIntent(context))
    } catch (e: ActivityNotFoundException) {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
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
