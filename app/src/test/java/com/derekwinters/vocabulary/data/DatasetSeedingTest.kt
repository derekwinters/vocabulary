package com.derekwinters.vocabulary.data

import android.app.Application
import com.derekwinters.vocabulary.selection.TagWeightUse
import com.derekwinters.vocabulary.words.DatasetLimits
import com.derekwinters.vocabulary.words.WordFixtures
import com.derekwinters.vocabulary.words.WordSnapshot
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

/** Requirement IDs refer to docs/spec/words.md. Room runs in memory on Robolectric. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DatasetSeedingTest {

    private val db = RepositoryTestSupport.database()

    @After
    fun close() = db.close()

    // WORD-009: first run copies levels, tags and words into Room with the version; the profile
    // is created with a new install id at level 4 (PLACE-010) and onboarding at Welcome.
    @Test
    fun firstRunSeeds() = runBlocking<Unit> {
        val repo = RepositoryTestSupport.repository(db)
        val state = repo.prepare()
        assertTrue(state is DatasetState.Ready)
        assertEquals(150, db.datasetDao().wordCount())
        assertEquals(15, db.datasetDao().levels().size)
        assertEquals(WordFixtures.dataset.datasetVersion, db.datasetDao().info()?.datasetVersion)
        assertEquals(listOf("abetted", "abetting"), db.datasetDao().word("abet")?.forms)
        val profile = repo.currentProfile()
        assertEquals("install-1", profile.installId)
        assertEquals(4, profile.level)
        assertEquals(4.0, profile.levelScore, 0.0)
        assertEquals(OnboardingStep.WELCOME, profile.onboardingStep)
        assertEquals(9 * 60, profile.reminderMinuteOfDay)
        assertEquals(state, repo.datasetState.value)
    }

    // WORD-010: the same datasetVersion is not re-seeded.
    @Test
    fun sameVersionIsNotReseeded() = runBlocking<Unit> {
        RepositoryTestSupport.repository(db).prepare()
        val able = db.datasetDao().word("able")!!
        db.datasetDao().upsertWords(listOf(able.copy(definition = "changed in place")))
        RepositoryTestSupport.repository(db, installId = "install-2").prepare()
        assertEquals("changed in place", db.datasetDao().word("able")?.definition)
        assertEquals("install-1", db.profileDao().get()?.installId)
    }

    // WORD-007: a broken list in a release build seeds nothing.
    @Test
    fun failedListSeedsNothing() = runBlocking<Unit> {
        val repo = RepositoryTestSupport.repository(db, json = "{}", strict = false)
        assertTrue(repo.prepare() is DatasetState.Failed)
        assertEquals(0, db.datasetDao().wordCount())
        assertNull(db.profileDao().get())
    }

    // WORD-010 invariant: re-seeding never deletes or rewrites user data. Version A is seeded and
    // history written; version B removes one word, and changes another's definition and moves it a
    // level down as a demoted derivative (WORD-004 frequencyLevel); every user row is unchanged.
    @Test
    fun reseedKeepsUserData() = runBlocking<Unit> {
        RepositoryTestSupport.repository(db).prepare()
        val help = WordFixtures.word("able").snapshot()
        val busy = WordFixtures.word("admire").snapshot()
        writeHistory(help, busy)
        val before = userTables()

        val versionB = WordFixtures.mutate { root ->
            root["datasetVersion"] = JsonPrimitive("B")
            root["words"] = JsonArray(
                root.getValue("words").jsonArray
                    .filter { it.jsonObject["id"] != JsonPrimitive("able") }
                    .map {
                        val o = it.jsonObject
                        if (o["id"] == JsonPrimitive("admire")) {
                            kotlinx.serialization.json.JsonObject(
                                o + mapOf(
                                    "definition" to JsonPrimitive("with plenty to do"),
                                    "level" to JsonPrimitive(1),
                                    "frequencyLevel" to JsonPrimitive(2),
                                ),
                            )
                        } else {
                            o
                        }
                    },
            )
        }
        val state = RepositoryTestSupport.repository(db, json = versionB, limits = DatasetLimits(1, 1)).prepare()
        assertEquals("B", (state as DatasetState.Ready).datasetVersion)
        assertNull(db.datasetDao().word("able"))
        assertEquals("with plenty to do", db.datasetDao().word("admire")?.definition)
        assertEquals(1, db.datasetDao().word("admire")?.level)
        assertEquals(2, busy.level)
        assertEquals(149, db.datasetDao().wordCount())
        assertEquals(before, userTables())
    }

    // WORD-014: a re-seed that replaces the old 12-level list with the 15-level one remaps the
    // profile's L and s and every level event's L and s; every other user row is unchanged.
    // WORD-014 invariant: a later re-seed (15 levels to 15) remaps nothing again.
    @Test
    fun reseedFromTheTwelveLevelScaleRemapsOnce() = runBlocking<Unit> {
        RepositoryTestSupport.repository(db).prepare()
        val help = WordFixtures.word("able").snapshot()
        val busy = WordFixtures.word("admire").snapshot()
        writeHistory(help, busy)
        // The stored list is the old 12-level one (a re-seed from 15 to 12 levels remaps nothing).
        val dao = db.datasetDao()
        dao.seed(
            info = dao.info()!!.copy(datasetVersion = "old"),
            levels = (1..12).map { LevelEntity(it, "Old $it", "X", 0.0, 1.0) },
            tags = dao.tags(),
            words = dao.words(),
        )
        assertEquals(12, dao.levelCount())
        db.profileDao().update(db.profileDao().get()!!.copy(level = 8, levelScore = 8.4))
        val at = Instant.parse("2026-12-02T14:00:00Z")
        db.levelEventDao().insert(
            LevelEventEntity(at = at, date = LocalDate.of(2026, 12, 2), source = LevelEventSource.DAILY, wordId = busy.id, word = busy.word, pos = busy.pos, wordLevel = busy.level, definition = busy.definition, outcome = 1, expected = 0.5, scoreBefore = 7.4, scoreAfter = 7.6, levelBefore = 7, levelAfter = 8),
        )
        val untouched = userTables().filterIndexed { i, _ -> i != PROFILE && i != LEVEL_EVENTS }

        RepositoryTestSupport.repository(db).prepare()

        assertEquals(15, dao.levelCount())
        val profile = db.profileDao().get()!!
        assertEquals(8, profile.level)
        assertEquals(8.8, profile.levelScore, 1e-9)
        val events = db.levelEventDao().all()
        // Old 1 -> 1; s 1.0 and 1.03 both map to 1.0.
        assertEquals(listOf(1, 1, 1.0, 1.0), events[0].let { listOf(it.levelBefore, it.levelAfter, it.scoreBefore, it.scoreAfter) })
        // Old 7 -> 6 and 8 -> 8; s 7.4 -> 6.8, s 7.6 -> 7.2.
        assertEquals(6, events[1].levelBefore)
        assertEquals(8, events[1].levelAfter)
        assertEquals(6.8, events[1].scoreBefore, 1e-9)
        assertEquals(7.2, events[1].scoreAfter, 1e-9)
        // The word snapshot keeps the level it was written with (WORD-010).
        assertEquals(busy.level, events[1].wordLevel)
        assertEquals(untouched, userTables().filterIndexed { i, _ -> i != PROFILE && i != LEVEL_EVENTS })

        val remapped = userTables()
        val versionC = WordFixtures.mutate { root -> root["datasetVersion"] = JsonPrimitive("C") }
        RepositoryTestSupport.repository(db, json = versionC).prepare()
        assertEquals(remapped, userTables())
    }

    private suspend fun writeHistory(help: WordSnapshot, busy: WordSnapshot) {
        val day = LocalDate.of(2026, 12, 1)
        val at = Instant.parse("2026-12-01T14:00:00Z")
        val traceId = db.traceDao().insertTrace(
            SelectionTraceEntity(
                date = day, purpose = "daily", at = at, algorithmVersion = 1, level = 1, levelScore = 1.0,
                targetLevel = 2, rangeMin = 1, rangeMax = 3, poolSize = 30, poolExhausted = false, seed = 42L,
                r = 0.5, scoreSum = 20.0, tagWeights = mapOf("casual" to 1.0),
                chosenWordId = help.id, chosenWord = help.word, chosenPos = help.pos, chosenLevel = help.level,
                chosenDefinition = help.definition,
            ),
        )
        db.traceDao().insertCandidates(
            listOf(
                TraceCandidateEntity(
                    traceId = traceId, poolRank = 1, wordId = help.id, word = help.word, pos = help.pos,
                    wordLevel = help.level, definition = help.definition, levelFit = 0.5,
                    tags = listOf(TagWeightUse("casual", 1.0)), tagFactor = 1.0, noveltyFactor = 1.0, score = 0.5,
                    probability = 0.025, chosen = true,
                ),
            ),
        )
        db.wordRecordDao().insertIfAbsent(
            WordRecordEntity(
                date = day, kind = WordRecordKind.DAILY, purpose = "daily", wordId = help.id, word = help.word,
                pos = help.pos, wordLevel = help.level, definition = help.definition, options = listOf(help, busy, busy, busy),
                correctOption = 0, chosenAt = at, traceId = traceId, answeredAt = at, chosenOption = 0, correct = true,
            ),
        )
        db.voteDao().upsert(
            VoteEntity(help.id, help.word, help.pos, help.level, help.definition, up = false, notRelevantTags = listOf("work"), firstCastAt = at, lastChangedAt = at, source = VoteSource.TODAY),
        )
        db.reviewDao().upsertState(ReviewStateEntity(help.id, help.word, help.pos, help.level, help.definition, box = 2, dueDate = day.plusDays(3), enteredDate = day))
        db.reviewDao().insertAnswer(
            ReviewAnswerEntity(wordId = busy.id, date = day, answeredAt = at, options = listOf(busy, help, help, help), correctOption = 0, chosenOption = null, correct = false, boxBefore = 2, boxAfter = 1, dueAfter = day.plusDays(1)),
        )
        db.levelEventDao().insert(
            LevelEventEntity(at = at, date = day, source = LevelEventSource.DAILY, wordId = help.id, word = help.word, pos = help.pos, wordLevel = help.level, definition = help.definition, outcome = 1, expected = 0.9, scoreBefore = 1.0, scoreAfter = 1.03, levelBefore = 1, levelAfter = 1),
        )
        val placementId = db.placementDao().insertPlacement(PlacementEntity(at = at, date = day, source = PlacementSource.PLACEMENT, algorithmVersion = 1, placedLevel = 1, rule = PlacementRule.FALLBACK))
        db.placementDao().insertQuestions(
            listOf(PlacementQuestionEntity(placementId = placementId, number = 1, wordId = busy.id, word = busy.word, pos = busy.pos, wordLevel = busy.level, definition = busy.definition, askedLevel = 2, options = listOf(busy, help, help, help), correctOption = 0, chosenOption = 1, correct = false)),
        )
    }

    private companion object {
        const val PROFILE = 0
        const val LEVEL_EVENTS = 5
    }

    private suspend fun userTables(): List<Any?> = listOf(
        db.profileDao().get(),
        db.wordRecordDao().all(),
        db.voteDao().all(),
        db.reviewDao().states(),
        db.reviewDao().answers(),
        db.levelEventDao().all(),
        db.placementDao().placements(),
        db.placementDao().allQuestions(),
        db.traceDao().all(),
        db.traceDao().allCandidates(),
    )
}
