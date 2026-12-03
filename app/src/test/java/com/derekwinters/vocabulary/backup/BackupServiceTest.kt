package com.derekwinters.vocabulary.backup

import android.app.Application
import com.derekwinters.vocabulary.data.AppDatabase
import com.derekwinters.vocabulary.data.LevelEventSource
import com.derekwinters.vocabulary.data.OnboardingStep
import com.derekwinters.vocabulary.data.RepositoryTestSupport
import com.derekwinters.vocabulary.data.VocabularyRepository
import com.derekwinters.vocabulary.data.VoteSource
import com.derekwinters.vocabulary.data.WordRecordKind
import com.derekwinters.vocabulary.data.snapshot
import com.derekwinters.vocabulary.rules.Rules
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * Export and restore on in-memory Room databases (Robolectric) with a fixed clock
 * (CORE-CLOCK-001). Requirement IDs refer to docs/spec/backup.md.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class BackupServiceTest {

    private val clock = RepositoryTestSupport.clock()
    private val opened = ArrayList<AppDatabase>()

    private class Phone(val db: AppDatabase, val repo: VocabularyRepository, val backup: BackupService)

    private fun phone(installId: String): Phone {
        val db = RepositoryTestSupport.database().also { opened += it }
        val repo = RepositoryTestSupport.repository(db, clock, installId = installId)
        return Phone(db, repo, BackupService(db, repo, clock, appVersion = "0.1.0"))
    }

    @After
    fun close() = opened.forEach { it.close() }

    private val fixture: BackupFile by lazy {
        val text = checkNotNull(javaClass.getResource("/backup/backup-v2.json")).readText(Charsets.UTF_8)
        (BackupCodec.decode(text) as BackupDecode.Valid).file
    }

    private fun decode(text: String): BackupFile {
        val decode = BackupCodec.decode(text)
        assertTrue("exported file must be valid: $decode", decode is BackupDecode.Valid)
        return (decode as BackupDecode.Valid).file
    }

    /** A phone used for a few days: placement, words of the day, practice, a vote, a tag reset, a review. */
    private suspend fun used(installId: String): Phone {
        val p = phone(installId)
        val repo = p.repo
        val session = repo.startPlacement()
        var n = 0
        while (!session.isFinished) {
            val quiz = session.current!!.quiz
            session.answer(if (n++ % 3 == 0) null else quiz.correctIndex)
        }
        repo.finishPlacement(session)
        repo.setOnboardingStep(OnboardingStep.DONE)
        repo.setContexts(listOf("work", "food"))
        repo.setReminderEnabled(true)
        repo.setReminderTime(8 * 60 + 30)

        val day1 = repo.todayWord()!!
        repo.answerWord(day1.id, day1.correctOption)
        val practice = repo.nextPracticeWord()!!
        repo.answerWord(practice.id, null)
        repo.vote(day1.snapshot, up = false, notRelevantTags = listOf("work"), source = VoteSource.TODAY)
        repo.vote(practice.snapshot, up = true, notRelevantTags = emptyList(), source = VoteSource.PRACTICE)

        clock.plusDays(1)
        repo.resetTagPreferences()
        val due = repo.dueReviews()
        assertTrue(due.isNotEmpty())
        repo.answerReview(due.first(), due.first().quiz.correctIndex)
        repo.todayWord()!!
        repo.nextPracticeWord()!!
        return p
    }

    private fun json(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    // BACKUP-009 invariant: restoring a file into an empty app and exporting again gives the same
    // JSON apart from exportedAt and the restore's own level event (BACKUP-007).
    @Test
    fun exportThenImportIsLossless() = runBlocking<Unit> {
        for (includeTraces in listOf(true, false)) {
            val a = used("install-a-$includeTraces")
            val first = a.backup.exportText(includeTraces)

            clock.plusDays(1)
            val b = phone("install-b-$includeTraces")
            b.backup.restore(decode(first))
            val second = b.backup.exportText(includeTraces)

            val expected = json(first) - "exportedAt"
            val actualAll = json(second)
            val events = actualAll.getValue("levelEvents").jsonArray
            assertEquals(LevelEventSource.RESTORE, events.last().jsonObject.getValue("source").jsonPrimitive.content)
            val actual = actualAll - "exportedAt" + ("levelEvents" to JsonArray(events.dropLast(1)))
            assertEquals(JsonObject(expected), JsonObject(actual))
            assertEquals(includeTraces, "traces" in actualAll)
        }
    }

    // BACKUP-001, BACKUP-003: the header comes from the app clock; the file name carries today's date.
    @Test
    fun headerAndFileName() = runBlocking<Unit> {
        val p = phone("install-1")
        val file = json(p.backup.exportText(includeTraces = true))
        assertEquals("simple-vocabulary-backup", file.getValue("format").jsonPrimitive.content)
        assertEquals(2, file.getValue("formatVersion").jsonPrimitive.content.toInt())
        assertEquals("2026-12-04T09:40:00-05:00", file.getValue("exportedAt").jsonPrimitive.content)
        assertEquals("0.1.0", file.getValue("appVersion").jsonPrimitive.content)
        assertEquals("install-1", file.getValue("installId").jsonPrimitive.content)
        assertEquals("simple-vocabulary-backup-2026-12-04.json", p.backup.fileName())
    }

    // BACKUP-007: a restore replaces every user table with the file's, settings and install id
    // included, links each word to its trace, leaves the word list alone and records a restore event.
    @Test
    fun restoreReplacesAllUserData() = runBlocking<Unit> {
        val p = used("install-old")
        val before = p.repo.currentProfile()
        val wordCount = p.db.datasetDao().wordCount()

        p.backup.restore(fixture)

        val profile = p.repo.currentProfile()
        assertEquals("11111111-2222-3333-4444-555555555555", profile.installId)
        assertEquals(3, profile.level)
        assertEquals(3.3, profile.levelScore, 0.0)
        assertEquals(LocalDate.of(2026, 12, 3), profile.lastLevelChangeDate)
        assertEquals(listOf("work", "food"), profile.contexts)
        assertTrue(profile.reminderEnabled)
        assertEquals(8 * 60 + 30, profile.reminderMinuteOfDay)
        assertEquals(OnboardingStep.DONE, profile.onboardingStep)
        assertNotNull(profile.tagResetAt)

        val records = p.db.wordRecordDao().all()
        assertEquals(2, records.size)
        val day = records.single { it.kind == WordRecordKind.DAILY }
        assertEquals(Rules.PURPOSE_DAILY, day.purpose)
        val trace = p.db.traceDao().trace(day.traceId!!)!!
        assertEquals("accurate", trace.chosenWordId)
        assertEquals(1, p.db.traceDao().candidates(trace.id).size)
        assertNull(records.single { it.kind == WordRecordKind.PRACTICE }.traceId)

        assertEquals(2, p.db.voteDao().all().size)
        assertEquals(1, p.db.reviewDao().states().size)
        assertEquals(1, p.db.reviewDao().answers().size)
        assertEquals(1, p.db.placementDao().placements().size)
        assertEquals(1, p.db.placementDao().allQuestions().size)

        val events = p.db.levelEventDao().all()
        assertEquals(3, events.size)
        val restore = events.last()
        assertEquals(LevelEventSource.RESTORE, restore.source)
        assertEquals(before.level, restore.levelBefore)
        assertEquals(before.levelScore, restore.scoreBefore, 0.0)
        assertEquals(3, restore.levelAfter)
        assertEquals(3.3, restore.scoreAfter, 0.0)
        assertEquals(clock.instant(), restore.at)

        assertEquals(wordCount, p.db.datasetDao().wordCount())
    }

    // BACKUP-007, WORD-011: a reference without an id takes its match's id; an unmatched one keeps its snapshot.
    @Test
    fun missingIdsAreFilledFromTheMatch() = runBlocking<Unit> {
        val p = phone("install-1")
        val noId = fixture.copy(
            votes = fixture.votes.map { it.copy(word = it.word.copy(id = null)) },
        )
        p.backup.restore(noId)
        val ids = p.db.voteDao().all().map { it.wordId }.toSet()
        assertEquals(setOf("accurate", "flibbertigibbet"), ids)
    }

    // BACKUP-006: the preview's counts, level and unmatched words; it changes nothing.
    @Test
    fun previewCountsAndChangesNothing() = runBlocking<Unit> {
        val p = phone("install-1")
        val before = p.repo.currentProfile()
        val preview = p.backup.preview(fixture)
        assertEquals("0.1.0", preview.appVersion)
        assertEquals(3, preview.level)
        assertTrue(preview.levelLabel, preview.levelLabel.startsWith("Level 3 · "))
        assertEquals(1, preview.days)
        assertEquals(1, preview.practiceWords)
        assertEquals(2, preview.votes)
        assertEquals(1, preview.reviewWords)
        assertEquals(1, preview.unmatchedWords)
        assertEquals(BackupTime.parseDateTime("2026-12-04T09:40:00-05:00"), preview.exportedAt)
        assertEquals(before, p.repo.currentProfile())
    }

    /** Every user table's rows, ids included. */
    private suspend fun everything(db: AppDatabase): List<Any?> = listOf(
        db.profileDao().get(),
        db.levelEventDao().all(),
        db.placementDao().placements(),
        db.placementDao().allQuestions(),
        db.traceDao().all(),
        db.traceDao().allCandidates(),
        db.wordRecordDao().all(),
        db.reviewDao().states(),
        db.reviewDao().answers(),
        db.voteDao().all(),
    )

    // BACKUP-007 invariant: a restore that fails in its last table (a duplicate vote breaks the
    // votes table's primary key) leaves every table exactly as it was.
    @Test
    fun aFailedRestoreChangesNothing() = runBlocking<Unit> {
        val p = used("install-old")
        val before = everything(p.db)
        assertTrue((before[9] as List<*>).isNotEmpty())

        val tables = BackupMapper.toTables(fixture, p.repo.wordIndex())
        val broken = tables.copy(votes = tables.votes + tables.votes.first())
        try {
            p.backup.restoreTables(broken)
            fail("the duplicate vote must fail the restore")
        } catch (e: AssertionError) {
            throw e
        } catch (e: Exception) {
            // Expected: SQLiteConstraintException from the votes table.
        }

        assertEquals(before, everything(p.db))
        assertFalse(p.repo.currentProfile().installId == fixture.installId)
    }

    // BACKUP-005: export writes a file this app reads back as valid, with the reasoning or without.
    @Test
    fun exportedFilesAreValid() = runBlocking<Unit> {
        val p = used("install-1")
        val withTraces = decode(p.backup.exportText(includeTraces = true))
        assertTrue(withTraces.traces!!.isNotEmpty())
        assertNull(decode(p.backup.exportText(includeTraces = false)).traces)
    }
}
