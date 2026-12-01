package com.derekwinters.vocabulary.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * The app's on-device database (PRIV-002). The dataset tables hold the seeded word list
 * (WORD-009); the user tables hold everything the user did and every setting (BACKUP-007), with no
 * foreign key from a user table to a dataset table (WORD-010 invariant). Its schema is exported to
 * `app/schemas/`.
 *
 * Version 1 holds every table the first release needs, so feature work does not change the schema
 * before it ships. Its exported schema, `app/schemas/com.derekwinters.vocabulary.data.AppDatabase/1.json`,
 * is written by the first build (CI uploads it as the `room-schemas` artifact) and committed from
 * there.
 */
@Database(
    entities = [
        DatasetInfoEntity::class,
        LevelEntity::class,
        TagEntity::class,
        WordEntity::class,
        ProfileEntity::class,
        WordRecordEntity::class,
        VoteEntity::class,
        ReviewStateEntity::class,
        ReviewAnswerEntity::class,
        LevelEventEntity::class,
        PlacementEntity::class,
        PlacementQuestionEntity::class,
        SelectionTraceEntity::class,
        TraceCandidateEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun datasetDao(): DatasetDao

    abstract fun profileDao(): ProfileDao

    abstract fun wordRecordDao(): WordRecordDao

    abstract fun voteDao(): VoteDao

    abstract fun reviewDao(): ReviewDao

    abstract fun levelEventDao(): LevelEventDao

    abstract fun placementDao(): PlacementDao

    abstract fun traceDao(): TraceDao

    companion object {
        const val NAME = "vocabulary.db"

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME).build()

        /** An in-memory database for tests. */
        fun inMemory(context: Context): AppDatabase =
            Room.inMemoryDatabaseBuilder(context.applicationContext, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
    }
}
