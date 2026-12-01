package com.derekwinters.vocabulary.notifications

import android.content.res.Resources
import com.derekwinters.vocabulary.R

/** NOTIF-006: the reminder's title and text. */
data class ReminderContent(val title: String, val text: String)

/**
 * NOTIF-006: builds the reminder's words from the level alone.
 *
 * NOTIF-006 invariant: the notification never reveals the word, so nothing here takes one; the
 * signature is checked by `ReminderNotificationsTest`.
 */
object ReminderMessage {
    fun content(resources: Resources, level: Int): ReminderContent = ReminderContent(
        title = resources.getString(R.string.notification_daily_title),
        text = resources.getString(R.string.notification_daily_text, level),
    )
}
