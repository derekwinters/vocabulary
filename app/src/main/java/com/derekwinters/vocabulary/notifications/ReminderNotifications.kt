package com.derekwinters.vocabulary.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.derekwinters.vocabulary.MainActivity
import com.derekwinters.vocabulary.R
import com.derekwinters.vocabulary.ui.Routes

/**
 * The daily reminder notification: its channel (NOTIF-001), the notification itself (NOTIF-006,
 * NOTIF-007), cancelling it (NOTIF-005, TODAY-006) and whether the system blocks it (NOTIF-009).
 */
object ReminderNotifications {
    /** NOTIF-001. */
    const val CHANNEL_ID = "daily_word"

    /** The one reminder notification's id; posting again replaces it. */
    const val NOTIFICATION_ID = 1

    /**
     * NOTIF-007: the screen the tap asks MainActivity to open, a [Routes] value. While onboarding
     * is incomplete the app's start routing opens onboarding instead (HOME-006).
     */
    const val EXTRA_ROUTE = "com.derekwinters.vocabulary.extra.ROUTE"

    private const val TAP_REQUEST_CODE = 1

    /** NOTIF-001: creates the channel, or updates its name; called at app start. Never raises its importance. */
    fun ensureChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_daily_word),
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /**
     * NOTIF-006, NOTIF-007: posts the reminder for a word of [level]. It has only the level, so it
     * cannot reveal the word (NOTIF-006 invariant). Does nothing when the permission is missing.
     */
    @SuppressLint("MissingPermission") // checked by permissionGranted, and the post is guarded too
    fun post(context: Context, level: Int) {
        if (!permissionGranted(context)) return
        val content = ReminderMessage.content(context.resources, level)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(content.title)
            .setContentText(content.text)
            .setContentIntent(tapIntent(context))
            .setAutoCancel(true)
            // NOTIF-006 invariant: the lock screen shows the same text; nothing in it is private.
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            // The permission was revoked between the check and the post: nothing to show.
        }
    }

    /** NOTIF-005, TODAY-006: removes the reminder if it is showing. Call it when the day's word is answered. */
    fun cancel(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    /** NOTIF-007: opens MainActivity on Today; immutable. */
    private fun tapIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_ROUTE, Routes.TODAY)
        return PendingIntent.getActivity(
            context,
            TAP_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    /** NOTIF-002: whether `POST_NOTIFICATIONS` is granted; always true below Android 13, where there is none. */
    fun permissionGranted(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * NOTIF-009: true when the reminder cannot be shown: the permission is denied (Android 13+),
     * notifications are off for the app, or the `daily_word` channel is turned off. Settings shows
     * its "Notifications are blocked for this app" row when this is true and the reminder is on,
     * and re-checks on resume.
     */
    fun notificationsBlocked(context: Context): Boolean {
        if (!permissionGranted(context)) return true
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return true
        val channel = context.getSystemService(NotificationManager::class.java).getNotificationChannel(CHANNEL_ID)
        return channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE
    }

    /** NOTIF-009: "Open settings": the app's system notification settings. */
    fun notificationSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
