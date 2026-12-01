package com.derekwinters.vocabulary

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.derekwinters.vocabulary.notifications.ReminderNotifications
import com.derekwinters.vocabulary.ui.onboarding.AppStart
import com.derekwinters.vocabulary.ui.theme.VocabularyTheme

class MainActivity : ComponentActivity() {
    /** NOTIF-007: the screen a notification tap asked for, until the navigation has opened it. */
    private var pendingRoute by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) pendingRoute = routeFrom(intent)
        setContent {
            VocabularyTheme {
                // HOME-006: onboarding until it is complete, then the tabs; a notification's
                // route opens over Today once it is (NOTIF-007).
                AppStart(
                    pendingRoute = pendingRoute,
                    onPendingRouteHandled = { pendingRoute = null },
                )
            }
        }
    }

    // singleTop: a tap while the app is open arrives here.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        routeFrom(intent)?.let { pendingRoute = it }
    }

    private fun routeFrom(intent: Intent?): String? = intent?.getStringExtra(ReminderNotifications.EXTRA_ROUTE)
}
