package com.derekwinters.vocabulary.data

import android.content.Context
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * A named value about the database itself (PRIV-002). It holds no user data; it is here so the
 * database, its schema export to `app/schemas/` and the Room compiler are in place before the
 * vocabulary tables are added.
 */
@Entity(tableName = "app_meta")
data class AppMeta(
    @PrimaryKey val name: String,
    val value: String,
)

/** The app's on-device database (PRIV-002). Its schema is exported to `app/schemas/`. */
@Database(entities = [AppMeta::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    companion object {
        const val NAME = "vocabulary.db"

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME).build()
    }
}
