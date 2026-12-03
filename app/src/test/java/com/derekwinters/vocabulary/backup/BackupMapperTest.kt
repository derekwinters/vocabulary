package com.derekwinters.vocabulary.backup

import com.derekwinters.vocabulary.data.OnboardingStep
import com.derekwinters.vocabulary.data.WordRecordKind
import com.derekwinters.vocabulary.selection.RegisterUse
import com.derekwinters.vocabulary.words.WordFixtures
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/** The pure mapping between rows and file. Requirement IDs refer to docs/spec/backup.md. */
class BackupMapperTest {

    private val fixture: BackupFile by lazy {
        val text = checkNotNull(javaClass.getResource("/backup/backup-v2.json")).readText(Charsets.UTF_8)
        (BackupCodec.decode(text) as BackupDecode.Valid).file
    }

    private val header = BackupHeader(
        exportedAt = Instant.parse("2026-12-04T14:40:00Z"),
        zone = ZoneId.of("America/New_York"),
        appVersion = "0.1.0",
        datasetVersion = "2026.12.01",
    )

    // BACKUP-009 invariant, without a database: a file turned into rows and back is the same file.
    @Test
    fun fileToRowsToFileIsLossless() {
        val tables = BackupMapper.toTables(fixture, WordFixtures.index)
        assertEquals(fixture, BackupMapper.toFile(tables, header, includeTraces = true))
        assertEquals(fixture.copy(traces = null), BackupMapper.toFile(tables, header, includeTraces = false))
    }

    // BACKUP-009 invariant, BACKUP-011: the knew-it and register fields go through rows and back.
    @Test
    fun knewItAndRegisterFieldsAreLossless() {
        val trace = fixture.traces!!.single()
        val file = fixture.copy(
            days = fixture.days.map { it.copy(expected = 0.75, knewItAt = "2026-12-03T09:01:00-05:00") },
            levelEvents = fixture.levelEvents + fixture.levelEvents.last().copy(
                at = "2026-12-03T09:01:00-05:00", knewIt = true, weeklyLimitLifted = true,
            ),
            traces = listOf(
                trace.copy(
                    registers = listOf(RegisterUse("casual", 6, 1, 0), RegisterUse("formal", 5, 4, 1)),
                    candidates = trace.candidates.map { it.copy(registerOffset = 1) },
                ),
            ),
        )
        val tables = BackupMapper.toTables(file, WordFixtures.index)
        val record = tables.records.first { it.kind == WordRecordKind.DAILY }
        assertEquals(0.75, record.expected!!, 0.0)
        assertEquals(Instant.parse("2026-12-03T14:01:00Z"), record.knewItAt)
        assertEquals(true, tables.levelEvents.last().weeklyLimitLifted)
        assertEquals(2, tables.traces.single().first.registers.size)
        assertEquals(file, BackupMapper.toFile(tables, header, includeTraces = true))
    }

    // BACKUP-007: settings and records become the profile and word records.
    @Test
    fun rows() {
        val tables = BackupMapper.toTables(fixture, WordFixtures.index)
        assertEquals(OnboardingStep.DONE, tables.profile.onboardingStep)
        assertEquals(8 * 60 + 30, tables.profile.reminderMinuteOfDay)
        assertEquals(listOf(WordRecordKind.DAILY, WordRecordKind.PRACTICE), tables.records.map { it.kind })
        assertEquals(listOf("daily", "practice-1"), tables.records.map { it.purpose })
        val notDone = fixture.copy(settings = fixture.settings.copy(onboardingDone = false))
        assertEquals(OnboardingStep.WELCOME, BackupMapper.toTables(notDone, WordFixtures.index).profile.onboardingStep)
    }

    // BACKUP-007, WORD-011: a missing id takes its match's id, or the word when nothing matches;
    // a missing word takes the text of the word with that id.
    @Test
    fun missingIdOrWordIsFilled() {
        val votes = fixture.votes
        val file = fixture.copy(
            votes = listOf(
                votes[0].copy(word = votes[0].word.copy(id = null)),
                votes[1].copy(word = votes[1].word.copy(id = null)),
            ),
            review = fixture.review.map { it.copy(word = it.word.copy(word = null)) },
        )
        val tables = BackupMapper.toTables(file, WordFixtures.index)
        assertEquals(listOf("accurate", "flibbertigibbet"), tables.votes.map { it.wordId })
        assertEquals("accurate", tables.reviewStates.single().word)
    }
}
