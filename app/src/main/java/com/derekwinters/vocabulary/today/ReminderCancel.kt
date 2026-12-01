package com.derekwinters.vocabulary.today

import android.content.Context
import androidx.core.app.NotificationManagerCompat

/**
 * TODAY-006, NOTIF-005: answering the word of the day cancels the day's reminder if it is showing.
 * The daily reminder is the only notification the app posts (NOTIF-001), so cancelling the app's
 * notifications cancels exactly it, whatever id the reminder is posted under. The schedule is
 * not touched (NOTIF-005 invariant: tomorrow's alarm stays armed).
 *
 * TODO(notifications): once the reminder code exists, cancel by its own notification id here.
 */
object ReminderCancel {
    fun cancelShowingReminder(context: Context) {
        NotificationManagerCompat.from(context).cancelAll()
    }
}
