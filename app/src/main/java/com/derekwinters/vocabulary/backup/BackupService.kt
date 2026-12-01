package com.derekwinters.vocabulary.backup

import androidx.room.withTransaction
import com.derekwinters.vocabulary.data.AppDatabase
import com.derekwinters.vocabulary.data.LevelEventEntity
import com.derekwinters.vocabulary.data.LevelEventSource
import com.derekwinters.vocabulary.data.VocabularyRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

/** BACKUP-006: what a valid file holds, shown before anything changes. */
data class BackupPreview(
    val exportedAt: Instant,
    val appVersion: String,
    val level: Int,
    /** WORD-012, e.g. "Level 6 · B2 · Advanced"; "Level 6" when this app has no such level. */
    val levelLabel: String,
    val days: Int,
    val practiceWords: Int,
    val votes: Int,
    val reviewWords: Int,
    /** WORD-011: words referred to in the file that match no word of this app's list. */
    val unmatchedWords: Int,
)

/**
 * Backup export and restore on the database (BACKUP-003 to BACKUP-009). The file format is
 * [BackupCodec]; the mapping between rows and file is [BackupMapper]. The current date-time and
 * zone come only from [clock], the app clock (CORE-CLOCK-001). Holds no Android UI type: the
 * screens open the documents and pass text and files in and out.
 */
class BackupService(
    private val db: AppDatabase,
    private val repository: VocabularyRepository,
    private val clock: Clock,
    private val appVersion: String,
) {
    /** BACKUP-003: `simple-vocabulary-backup-<yyyy-MM-dd>.json`, today's date from the app clock. */
    fun fileName(): String = "simple-vocabulary-backup-${BackupTime.formatDate(LocalDate.now(clock))}.json"

    /**
     * BACKUP-001, BACKUP-004: the whole file's text, read in one transaction so it is one
     * consistent moment. `traces` only when [includeTraces].
     */
    suspend fun exportText(includeTraces: Boolean): String {
        repository.prepare()
        val (tables, datasetVersion) = db.withTransaction { readTables() to db.datasetDao().info()?.datasetVersion.orEmpty() }
        val header = BackupHeader(clock.instant(), clock.zone, appVersion, datasetVersion)
        return withContext(Dispatchers.Default) {
            BackupCodec.encode(BackupMapper.toFile(tables, header, includeTraces))
        }
    }

    /** BACKUP-006: the preview of a validated file; changes nothing. */
    suspend fun preview(file: BackupFile): BackupPreview {
        val index = repository.wordIndex()
        val info = repository.levelInfos().firstOrNull { it.level == file.level.level }
        return BackupPreview(
            exportedAt = checkNotNull(BackupTime.parseDateTime(file.exportedAt)),
            appVersion = file.appVersion,
            level = file.level.level,
            levelLabel = info?.label ?: "Level ${file.level.level}",
            days = file.days.size,
            practiceWords = file.practice.size,
            votes = file.votes.size,
            reviewWords = file.review.size,
            unmatchedWords = withContext(Dispatchers.Default) { BackupMapper.unmatchedWordCount(file, index) },
        )
    }

    /**
     * BACKUP-007: replaces all user data with [file]'s (which must have passed [BackupCodec]),
     * settings and install id included, and records a "restore" level event. Re-arming the
     * reminder (NOTIF-008, BACKUP-008) is the caller's job, after this returns.
     */
    suspend fun restore(file: BackupFile) {
        val index = repository.wordIndex()
        val tables = withContext(Dispatchers.Default) { BackupMapper.toTables(file, index) }
        restoreTables(tables)
    }

    /**
     * BACKUP-007 invariant: one transaction deletes every user table and inserts every row of
     * [tables]; any failure rolls back to exactly the data before. The dataset tables are never
     * touched (WORD-010).
     */
    internal suspend fun restoreTables(tables: BackupTables) {
        repository.prepare()
        val now = clock.instant()
        val today = LocalDate.now(clock)
        db.withTransaction {
            val before = db.profileDao().get()

            db.voteDao().deleteAll()
            db.reviewDao().deleteAnswers()
            db.reviewDao().deleteStates()
            db.wordRecordDao().deleteAll()
            db.traceDao().deleteAllCandidates()
            db.traceDao().deleteAll()
            db.placementDao().deleteAllQuestions()
            db.placementDao().deleteAll()
            db.levelEventDao().deleteAll()
            db.profileDao().deleteAll()

            val profile = tables.profile
            db.profileDao().insert(profile)

            val restoreEvent = LevelEventEntity(
                at = now,
                date = today,
                source = LevelEventSource.RESTORE,
                scoreBefore = before?.levelScore ?: profile.levelScore,
                scoreAfter = profile.levelScore,
                levelBefore = before?.level ?: profile.level,
                levelAfter = profile.level,
            )
            db.levelEventDao().insertAll(tables.levelEvents.map { it.copy(id = 0) } + restoreEvent)

            for ((placement, questions) in tables.placements) {
                val id = db.placementDao().insertPlacement(placement.copy(id = 0))
                if (questions.isNotEmpty()) db.placementDao().insertQuestions(questions.map { it.copy(id = 0, placementId = id) })
            }

            val traceIds = HashMap<Pair<LocalDate, String>, Long>()
            for ((trace, candidates) in tables.traces) {
                val id = db.traceDao().insertTrace(trace.copy(id = 0))
                traceIds[trace.date to trace.purpose] = id
                if (candidates.isNotEmpty()) db.traceDao().insertCandidates(candidates.map { it.copy(id = 0, traceId = id) })
            }

            db.wordRecordDao().insertAll(tables.records.map { it.copy(id = 0, traceId = traceIds[it.date to it.purpose]) })
            db.reviewDao().insertStates(tables.reviewStates)
            db.reviewDao().insertAnswers(tables.reviewAnswers.map { it.copy(id = 0) })
            // Last, so a test can break the restore in its final table (BACKUP-007 invariant).
            db.voteDao().insertAll(tables.votes)
        }
    }

    /** Every user table, in the DAOs' order (BACKUP-001). Call inside a transaction. */
    private suspend fun readTables(): BackupTables {
        val profile = checkNotNull(db.profileDao().get()) { "There is no data to back up yet" }
        val questions = db.placementDao().allQuestions().groupBy { it.placementId }
        val candidates = db.traceDao().allCandidates().groupBy { it.traceId }
        return BackupTables(
            profile = profile,
            levelEvents = db.levelEventDao().all(),
            placements = db.placementDao().placements().map { it to questions[it.id].orEmpty() },
            traces = db.traceDao().all().map { it to candidates[it.id].orEmpty() },
            records = db.wordRecordDao().all(),
            reviewStates = db.reviewDao().states(),
            reviewAnswers = db.reviewDao().answers(),
            votes = db.voteDao().all(),
        )
    }
}
