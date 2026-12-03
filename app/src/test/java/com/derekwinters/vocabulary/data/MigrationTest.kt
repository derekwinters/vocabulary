package com.derekwinters.vocabulary.data

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import com.derekwinters.vocabulary.store.repoFile
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

/**
 * Database version 1 to 2 ([Migrations.MIGRATION_1_2]): a database made from the committed version
 * 1 schema, with a row in every table the migration changes, opens as version 2 with every row
 * kept and the new columns at their defaults. Room checks the migrated schema against the
 * entities when it opens, so a column the migration gets wrong fails here. Requirement IDs refer
 * to docs/spec/today.md, selection.md and backup.md.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MigrationTest {

    private val context = RuntimeEnvironment.getApplication()
    private val name = "migration-test.db"
    private var opened: AppDatabase? = null

    @After
    fun close() {
        opened?.close()
        context.deleteDatabase(name)
    }

    /** The version 1 database, built from the committed schema's own SQL. */
    private fun createVersion1() {
        context.deleteDatabase(name)
        val schema = Json.parseToJsonElement(
            repoFile("app/schemas/com.derekwinters.vocabulary.data.AppDatabase/1.json").readText(),
        ).jsonObject.getValue("database").jsonObject
        assertEquals(1, schema.getValue("version").jsonPrimitive.content.toInt())
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        for (entity in schema.getValue("entities").jsonArray) {
            val e = entity.jsonObject
            val table = e.getValue("tableName").jsonPrimitive.content
            db.execSQL(e.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
            e["indices"]?.jsonArray?.forEach { index ->
                db.execSQL(index.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
            }
        }
        schema.getValue("setupQueries").jsonArray.forEach { db.execSQL(it.jsonPrimitive.content) }
        val at = Instant.parse("2026-12-04T14:40:00Z").toEpochMilli()
        db.execSQL(
            "INSERT INTO word_records (id, date, kind, purpose, wordId, word, pos, wordLevel, definition, options, " +
                "correctOption, chosenAt, traceId, answeredAt, chosenOption, correct) VALUES " +
                "(1, '2026-12-04', 'daily', 'daily', 'abrupt', 'abrupt', 'adjective', 6, 'sudden', '[]', 0, $at, 1, $at, 0, 1)",
        )
        db.execSQL(
            "INSERT INTO level_events (id, at, date, source, wordId, word, pos, wordLevel, definition, outcome, expected, " +
                "scoreBefore, scoreAfter, levelBefore, levelAfter, heldByWeeklyLimit) VALUES " +
                "(1, $at, '2026-12-04', 'daily', 'abrupt', 'abrupt', 'adjective', 6, 'sudden', 1, 0.5, 6.0, 6.15, 6, 6, 0)",
        )
        db.execSQL(
            "INSERT INTO selection_traces (id, date, purpose, at, algorithmVersion, level, levelScore, targetLevel, " +
                "rangeMin, rangeMax, poolSize, poolExhausted, seed, r, scoreSum, tagWeights, chosenWordId, chosenWord, " +
                "chosenPos, chosenLevel, chosenDefinition) VALUES " +
                "(1, '2026-12-04', 'daily', $at, 2, 5, 5.0, 6, 5, 7, 30, 0, 42, 0.5, 20.0, '{}', 'abrupt', 'abrupt', " +
                "'adjective', 6, 'sudden')",
        )
        db.execSQL(
            "INSERT INTO trace_candidates (id, traceId, poolRank, wordId, word, pos, wordLevel, definition, levelFit, " +
                "tags, tagFactor, noveltyFactor, score, probability, chosen) VALUES " +
                "(1, 1, 1, 'abrupt', 'abrupt', 'adjective', 6, 'sudden', 1.0, '[]', 1.0, 1.0, 1.0, 0.05, 1)",
        )
        db.version = 1
        db.close()
    }

    // CORE-SCHEMA-001, TODAY-014 to TODAY-016, SELECT-011, BACKUP-011: rows are kept; old records
    // store no p and are not marked known, old events are neither top-ups nor lifted, old traces
    // have no register data and every candidate's offset is 0.
    @Test
    fun migratesVersion1To2() = runBlocking<Unit> {
        createVersion1()
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(*Migrations.ALL)
            .allowMainThreadQueries()
            .build()
            .also { opened = it }

        val record = db.wordRecordDao().all().single()
        assertEquals(LocalDate.of(2026, 12, 4), record.date)
        assertEquals(true, record.correct)
        assertNull(record.expected)
        assertNull(record.knewItAt)
        assertFalse(record.knewItOffered)

        val event = db.levelEventDao().all().single()
        assertEquals(6.15, event.scoreAfter, 0.0)
        assertFalse(event.knewIt)
        assertFalse(event.weeklyLimitLifted)

        val trace = db.traceDao().all().single()
        assertTrue(trace.registers.isEmpty())
        assertEquals(0, db.traceDao().candidates(trace.id).single().registerOffset)

        // The migrated tables take the new values; a record with no stored p cannot be marked.
        assertEquals(0, db.wordRecordDao().setKnewIt(record.id, Instant.parse("2026-12-05T14:40:00Z")))
        assertNull(db.levelEventDao().lastLiftAt())
        db.levelEventDao().insert(event.copy(id = 0, knewIt = true, weeklyLimitLifted = true))
        assertEquals(event.at, db.levelEventDao().lastLiftAt())
    }
}
