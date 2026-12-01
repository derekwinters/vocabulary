package com.derekwinters.vocabulary.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import com.derekwinters.vocabulary.BuildConfig
import com.derekwinters.vocabulary.ui.common.vocabularyApp
import com.derekwinters.vocabulary.ui.destination

/**
 * The Settings tab on the running app's repository and clock (CORE-CLOCK-001). [onOpen] opens a
 * full-window screen by route.
 */
@Composable
fun SettingsRoute(onOpen: (String) -> Unit) {
    val app = vocabularyApp()
    val context = LocalContext.current
    SettingsScreen(
        repository = app.repository,
        clock = app.clock,
        versionName = BuildConfig.VERSION_NAME,
        onOpen = onOpen,
        reschedule = { rescheduleReminder(context) },
    )
}

/**
 * Opens [route] from Settings. A route no screen has registered yet (the placement retake is
 * registered by the placement screens) is ignored rather than crashing the app.
 */
fun NavController.openFromSettings(route: String) {
    if (graph.findNode(route) != null) navigate(route)
}

/** SETTINGS-003, SETTINGS-009: the full-window screens Settings owns (HOME-004). */
fun NavGraphBuilder.settingsGraph(navController: NavController, slidePx: Int) {
    destination(SettingsRoutes.CONTEXTS, slidePx) {
        ContextsScreen(vocabularyApp().repository, onBack = { navController.popBackStack() })
    }
    destination(SettingsRoutes.ABOUT, slidePx) {
        AboutScreen(vocabularyApp().repository, BuildConfig.VERSION_NAME, onBack = { navController.popBackStack() })
    }
}
