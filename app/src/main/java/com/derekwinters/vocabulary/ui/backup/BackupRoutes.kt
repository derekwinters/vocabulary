package com.derekwinters.vocabulary.ui.backup

/**
 * The backup screens' routes (SETTINGS-006): Settings' "Back up to a file" opens [EXPORT]
 * (BACKUP-003, BACKUP-004) and "Restore from a file" opens [RESTORE] (BACKUP-005 to BACKUP-008).
 * Both are full-window screens (HOME-004).
 */
object BackupRoutes {
    const val EXPORT = "backup/export"
    const val RESTORE = "backup/restore"
}
