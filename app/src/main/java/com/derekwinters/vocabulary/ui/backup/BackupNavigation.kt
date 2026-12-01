package com.derekwinters.vocabulary.ui.backup

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.derekwinters.vocabulary.ui.Routes

/**
 * Registers the backup screens (SETTINGS-006). They set no motion of their own, so they take the
 * navigation host's, which is the shared NavMotion definition (HOME-005).
 */
fun NavGraphBuilder.backupGraph(navController: NavController) {
    composable(BackupRoutes.EXPORT) {
        BackupExportScreen(onBack = { navController.popBackStack() })
    }
    composable(BackupRoutes.RESTORE) {
        BackupRestoreScreen(
            onBack = { navController.popBackStack() },
            onRestored = { navController.showTodayAfterRestore() },
        )
    }
}

/** BACKUP-008: after a restore the app shows Today, with nothing above it. */
internal fun NavController.showTodayAfterRestore() {
    if (!popBackStack(Routes.TODAY, inclusive = false)) {
        navigate(Routes.TODAY) {
            popUpTo(graph.id) { inclusive = true }
            launchSingleTop = true
        }
    }
}
