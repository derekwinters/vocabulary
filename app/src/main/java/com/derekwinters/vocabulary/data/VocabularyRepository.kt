package com.derekwinters.vocabulary.data

import androidx.room.withTransaction
import com.derekwinters.vocabulary.rules.Rules
import com.derekwinters.vocabulary.words.DatasetIssue
import com.derekwinters.vocabulary.words.DatasetLimits
import com.derekwinters.vocabulary.words.DatasetLoad
import com.derekwinters.vocabulary.words.DatasetParser
import com.derekwinters.vocabulary.words.LevelInfo
import com.derekwinters.vocabulary.words.TagInfo
import com.derekwinters.vocabulary.words.WordIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.LocalDate
import java.util.UUID

/** Whether the word list is ready (WORD-007, TODAY-007). */
sealed interface DatasetState {
    data object Loading : DatasetState

    /** Seeded and usable; [dropped] words failed validation in a release build (WORD-007). */
    data class Ready(val datasetVersion: String, val dropped: List<DatasetIssue>) : DatasetState

    /** WORD-007: "The word list could not be loaded"; nothing was seeded. */
    data class Failed(val issues: List<DatasetIssue>) : DatasetState
}

/**
 * The single entry point for reading and changing app data. Screens, ViewModels, the reminder
 * receiver and backup call it; it holds no Android UI types.
 *
 * The current date, time and zone come from [clock], the app clock (CORE-CLOCK-001): "today" is
 * `LocalDate.now(clock)` at the moment of the call.
 *
 * [datasetText] reads the bundled word list (WORD-001); [strictDataset] is true in debug builds,
 * where any validation failure throws (WORD-007).
 */
class VocabularyRepository(
    private val db: AppDatabase,
    private val clock: Clock,
    private val datasetText: () -> String,
    private val strictDataset: Boolean,
    private val datasetLimits: DatasetLimits = DatasetLimits.SPEC,
    private val newInstallId: () -> String = { UUID.randomUUID().toString() },
) {
    private val prepareMutex = Mutex()
    private val indexMutex = Mutex()
    private val _datasetState = MutableStateFlow<DatasetState>(DatasetState.Loading)

    @Volatile
    private var cachedIndex: WordIndex? = null

    /** WORD-007: Loading until [prepare] finishes, then Ready or Failed. */
    val datasetState: StateFlow<DatasetState> = _datasetState.asStateFlow()

    /** The profile and settings, null only before the first [prepare]. */
    val profile: Flow<ProfileEntity?> = db.profileDao().observe()

    /** The seeded list's version, licence and attribution lines (SETTINGS-009). */
    val datasetInfo: Flow<DatasetInfoEntity?> = db.datasetDao().observeInfo()

    /** WORD-002, WORD-012. */
    val levels: Flow<List<LevelInfo>> = db.datasetDao().observeLevels().map { rows -> rows.map { it.toLevelInfo() } }

    /** WORD-003, by label. */
    val tags: Flow<List<TagInfo>> = db.datasetDao().observeTags().map { rows -> rows.map { it.toTagInfo() } }

    /** The current local date from the app clock (CORE-CLOCK-001). */
    fun today(): LocalDate = LocalDate.now(clock)

    /**
     * WORD-006 to WORD-010: parses and validates the bundled list once per process, re-seeds the
     * dataset tables when its `datasetVersion` differs from the stored one, and creates the
     * profile on first run. Safe to call from anywhere, any number of times; every use case
     * below calls it first.
     *
     * In a debug build a validation failure throws [com.derekwinters.vocabulary.words.DatasetValidationException].
     */
    suspend fun prepare(): DatasetState = prepareMutex.withLock {
        val current = _datasetState.value
        if (current !is DatasetState.Loading) return@withLock current
        val load = withContext(Dispatchers.Default) {
            DatasetParser.load(datasetText(), strictDataset, datasetLimits)
        }
        val state = when (load) {
            is DatasetLoad.Failed -> DatasetState.Failed(load.issues)
            is DatasetLoad.Loaded -> {
                val dataset = load.dataset
                if (db.datasetDao().info()?.datasetVersion != dataset.datasetVersion) {
                    db.datasetDao().seed(
                        info = DatasetInfoEntity(
                            datasetVersion = dataset.datasetVersion,
                            schemaVersion = dataset.schemaVersion,
                            license = dataset.license,
                            attribution = dataset.attribution,
                        ),
                        levels = dataset.levels.map { LevelEntity.from(it) },
                        tags = dataset.tags.map { TagEntity.from(it) },
                        words = dataset.words.map { WordEntity.from(it) },
                    )
                    cachedIndex = null
                }
                ensureProfile()
                DatasetState.Ready(dataset.datasetVersion, load.dropped)
            }
        }
        _datasetState.value = state
        state
    }

    /** Creates the profile row on first run with a new install id (SELECT-006). */
    private suspend fun ensureProfile() {
        db.profileDao().insertIfAbsent(
            ProfileEntity(
                installId = newInstallId(),
                createdAt = clock.instant(),
                level = Rules.SKIP_LEVEL,
                levelScore = Rules.SKIP_LEVEL.toDouble(),
                lastLevelChangeDate = null,
                contexts = emptyList(),
                reminderEnabled = false,
                reminderMinuteOfDay = Rules.DEFAULT_REMINDER_MINUTE_OF_DAY,
                onboardingStep = OnboardingStep.WELCOME,
                tagResetAt = null,
            ),
        )
    }

    /** The profile row; [prepare] first. */
    suspend fun currentProfile(): ProfileEntity {
        prepare()
        return checkNotNull(db.profileDao().get()) { "no profile: the word list failed to load" }
    }

    /** The seeded words, read from Room (WORD-009) and cached until the next re-seed. */
    suspend fun wordIndex(): WordIndex {
        prepare()
        cachedIndex?.let { return it }
        return indexMutex.withLock {
            cachedIndex ?: WordIndex(db.datasetDao().words().map { it.toWord() }).also { cachedIndex = it }
        }
    }

    suspend fun levelInfos(): List<LevelInfo> {
        prepare()
        return db.datasetDao().levels().map { it.toLevelInfo() }
    }

    suspend fun tagInfos(): List<TagInfo> {
        prepare()
        return db.datasetDao().tags().map { it.toTagInfo() }
    }

    // --- Settings (SETTINGS-001) ----------------------------------------------------------------

    /** PLACE-002, SETTINGS-003: the user's daily contexts (topic tag ids). */
    suspend fun setContexts(contexts: List<String>) {
        prepare()
        db.withTransaction {
            val profile = checkNotNull(db.profileDao().get())
            db.profileDao().update(profile.copy(contexts = contexts.distinct()))
        }
    }

    /** NOTIF-002, SETTINGS-001. Re-arming the alarm is the caller's job (NOTIF-008). */
    suspend fun setReminderEnabled(enabled: Boolean) {
        prepare()
        db.profileDao().setReminderEnabled(enabled)
    }

    /** NOTIF-003: minutes after local midnight, 0..1439. */
    suspend fun setReminderTime(minuteOfDay: Int) {
        require(minuteOfDay in 0 until 24 * 60) { "minuteOfDay out of range: $minuteOfDay" }
        prepare()
        db.profileDao().setReminderMinuteOfDay(minuteOfDay)
    }

    /** PLACE-001: the onboarding step reached ([OnboardingStep]). */
    suspend fun setOnboardingStep(step: Int) {
        prepare()
        db.profileDao().setOnboardingStep(step)
    }

    companion object {
        /** WORD-001: the bundled word list. */
        const val ASSET_PATH = "vocabulary/words.json"
    }
}
