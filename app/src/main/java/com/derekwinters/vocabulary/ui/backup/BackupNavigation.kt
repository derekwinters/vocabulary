package com.derekwinters.vocabulary.ui.backup

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.derekwinters.vocabulary.ui.common.PlaceholderScreen

/**
 * BACKUP-003, BACKUP-005: the backup screens. Placeholders until the backup feature replaces this
 * file; their motion is the navigation host's shared default (HOME-005).
 */
@Suppress("UNUSED_PARAMETER")
fun NavGraphBuilder.backupGraph(navController: NavController) {
    composable(BackupRoutes.EXPORT) { PlaceholderScreen("Back up to a file") }
    composable(BackupRoutes.RESTORE) { PlaceholderScreen("Restore from a file") }
}
