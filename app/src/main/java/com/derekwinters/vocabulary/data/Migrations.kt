package com.derekwinters.vocabulary.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Database migrations. Each keeps every user row (BACKUP-007: all user data lives in Room) and
 * fills new columns so old rows read as they did before.
 */
object Migrations {
    /**
     * Version 1 to 2: "I already knew this" (TODAY-014 to TODAY-016) and register familiarity
     * (SELECT-011, SELECT-012). Old records store no *p* and are not marked known, so the button is
     * not offered for them; old events are neither top-ups nor lifted; old traces have no register
     * data and every candidate's register offset is 0.
     */
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `word_records` ADD COLUMN `expected` REAL")
            db.execSQL("ALTER TABLE `word_records` ADD COLUMN `knewItAt` INTEGER")
            db.execSQL("ALTER TABLE `level_events` ADD COLUMN `knewIt` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `level_events` ADD COLUMN `weeklyLimitLifted` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `selection_traces` ADD COLUMN `registers` TEXT NOT NULL DEFAULT '[]'")
            db.execSQL("ALTER TABLE `trace_candidates` ADD COLUMN `registerOffset` INTEGER NOT NULL DEFAULT 0")
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2)
}
