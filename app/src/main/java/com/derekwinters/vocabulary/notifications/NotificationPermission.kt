package com.derekwinters.vocabulary.notifications

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

/**
 * NOTIF-002, SETTINGS-002: returns a function that asks for `POST_NOTIFICATIONS` and then calls
 * [onResult] with whether it is granted. Notifications can still be off for the app or the
 * channel; Settings checks that with [ReminderNotifications.notificationsBlocked] (NOTIF-009).
 *
 * On Android 13+ it shows the system prompt unless the permission is already granted. Below
 * Android 13 there is no such permission: it calls [onResult] at once with `true`. The prompt is
 * only ever shown when the returned function is called (NOTIF-002: "asked nowhere else
 * automatically"). Whatever the answer, the caller keeps the reminder enabled (NOTIF-009) and
 * re-arms it with [ReminderScheduler.reschedule].
 */
@Composable
fun rememberNotificationPermissionRequester(onResult: (granted: Boolean) -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    val latestOnResult by rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        latestOnResult(granted)
    }
    return remember(context, launcher) {
        {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !ReminderNotifications.permissionGranted(context)
            ) {
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                latestOnResult(true)
            }
        }
    }
}
