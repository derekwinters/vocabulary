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
        assertEquals(120, db.datasetDao().wordCount())
        assertEquals(12, db.datasetDao().levels().size)
        assertEquals(WordFixtures.dataset.datasetVersion, db.datasetDao().info()?.datasetVersion)
        assertEquals(listOf("became"), db.datasetDao().word("become")?.forms)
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
        val busy = WordFixtures.word("angry").snapshot()
        writeHistory(help, busy)
        val before = userTables()

        val versionB = WordFixtures.mutate { root ->
            root["datasetVersion"] = JsonPrimitive("B")
            root["words"] = JsonArray(
                root.getValue("words").jsonArray
                    .filter { it.jsonObject["id"] != JsonPrimitive("able") }
                    .map {
                        val o = it.jsonObject
                        if (o["id"] == JsonPrimitive("angry")) {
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
        assertEquals("with plenty to do", db.datasetDao().word("angry")?.definition)
        assertEquals(1, db.datasetDao().word("angry")?.level)
        assertEquals(2, busy.level)
        assertEquals(119, db.datasetDao().wordCount())
        assertEquals(before, userTables())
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
