package com.derekwinters.vocabulary.data

import androidx.room.withTransaction
import com.derekwinters.vocabulary.placement.PlacementRuleUsed
import com.derekwinters.vocabulary.placement.PlacementSession
import com.derekwinters.vocabulary.progress.AccuracyRow
import com.derekwinters.vocabulary.progress.AnsweredWord
import com.derekwinters.vocabulary.progress.LevelEventPoint
import com.derekwinters.vocabulary.progress.LevelPoint
import com.derekwinters.vocabulary.progress.ProgressMath
import com.derekwinters.vocabulary.review.Leitner
import com.derekwinters.vocabulary.rules.Rules
import com.derekwinters.vocabulary.selection.Quiz
import com.derekwinters.vocabulary.selection.QuizBuilder
import com.derekwinters.vocabulary.selection.RegisterAnswer
import com.derekwinters.vocabulary.selection.RegisterFamiliarity
import com.derekwinters.vocabulary.selection.Seeds
import com.derekwinters.vocabulary.selection.SelectionEngine
import com.derekwinters.vocabulary.selection.SelectionInput
import com.derekwinters.vocabulary.selection.SelectionTrace
import com.derekwinters.vocabulary.steering.CountedVote
import com.derekwinters.vocabulary.steering.TagWeights
import com.derekwinters.vocabulary.today.LevelModel
import com.derekwinters.vocabulary.today.LevelUpdate
import com.derekwinters.vocabulary.today.StreakAnswer
import com.derekwinters.vocabulary.words.DatasetIssue
import com.derekwinters.vocabulary.words.DatasetLimits
import com.derekwinters.vocabulary.words.DatasetLoad
import com.derekwinters.vocabulary.words.DatasetParser
import com.derekwinters.vocabulary.words.LevelInfo
import com.derekwinters.vocabulary.words.TagGroup
import com.derekwinters.vocabulary.words.TagInfo
import com.derekwinters.vocabulary.words.Word
import com.derekwinters.vocabulary.words.WordIndex
import com.derekwinters.vocabulary.words.WordSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.Instant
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

/** TODAY-002: the stored answer and the level update it made; [levelUpdate] is null when the word was already answered. */
data class AnswerResult(
    val record: WordRecordEntity,
    val levelUpdate: LevelUpdate?,
)

/** REVIEW-004: one due word's question, with fresh distractors. */
data class ReviewQuestion(
    val state: ReviewStateEntity,
    val quiz: Quiz,
)

/** REVIEW-004: the result of one review answer. */
data class ReviewOutcome(
    val correct: Boolean,
    val boxBefore: Int,
    val boxAfter: Int,
    val dueAfter: LocalDate,
)

/** REVIEW-001, REVIEW-005: the due count, the next due date when none is due, and whether any word is in review. */
data class ReviewSummary(
    val dueCount: Int,
    val nextDue: LocalDate?,
    val hasReviewWords: Boolean,
)

/** REVIEW-001: an answered word and its current vote. */
data class HistoryItem(
    val record: WordRecordEntity,
    val vote: VoteEntity?,
)

/** WHY-004: a tag's current weight and its counted votes. */
data class TagWeightRow(
    val tag: TagInfo,
    val weight: Double,
    val ups: Int,
    val downs: Int,
)

/** PROG-001 to PROG-006. [nextChangeDate] is set while the weekly limit holds (PROG-002). */
data class ProgressStats(
    val level: Int,
    val levelScore: Double,
    val nextChangeDate: LocalDate?,
    val currentStreak: Int,
    val longestStreak: Int,
    val wordsLearned: Int,
    val mastered: Int,
    val dueForReview: Int,
    val accuracy: List<AccuracyRow>,
    val levelPoints: List<LevelPoint>,
)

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

    // --- Word of the day and practice (SELECT-007, SELECT-008, TODAY-001, TODAY-012) ------------

    /** TODAY-001: the word of the day stored for [date], as it changes; null until chosen. */
    fun observeWordOfTheDay(date: LocalDate): Flow<WordRecordEntity?> =
        db.wordRecordDao().observeByDateAndPurpose(date, Rules.PURPOSE_DAILY)

    fun observeRecord(id: Long): Flow<WordRecordEntity?> = db.wordRecordDao().observeById(id)

    /** SELECT-007: today's word of the day, chosen now if none is chosen yet. */
    suspend fun todayWord(): WordRecordEntity? = wordOfTheDay(today())

    /**
     * SELECT-007, SELECT-008: the word of the day for [date], chosen if none is chosen yet (the
     * Today screen and the reminder both call this). Null only when the word list failed to load
     * (TODAY-007).
     *
     * SELECT-008 invariant: once chosen, a day's word never changes.
     */
    suspend fun wordOfTheDay(date: LocalDate): WordRecordEntity? =
        select(date, Rules.PURPOSE_DAILY, WordRecordKind.DAILY)

    /** TODAY-012: a new practice word for today, purpose `practice-<n>`. Never changes the word of the day. */
    suspend fun nextPracticeWord(): WordRecordEntity? {
        if (prepare() !is DatasetState.Ready) return null
        val date = today()
        val n = db.wordRecordDao().countOn(date, WordRecordKind.PRACTICE) + 1
        return select(date, Rules.practicePurpose(n), WordRecordKind.PRACTICE)
    }

    private suspend fun select(date: LocalDate, purpose: String, kind: String): WordRecordEntity? {
        if (prepare() !is DatasetState.Ready) return null
        db.wordRecordDao().byDateAndPurpose(date, purpose)?.let { return it }
        val profile = currentProfile()
        val index = wordIndex()

        // SELECT-002 and WORD-011: every word shown before, by its current id, with its last date.
        val lastShown = HashMap<String, LocalDate>()
        val allRecords = db.wordRecordDao().all()
        for (record in allRecords) {
            val word = index.resolve(record.wordId, record.word, record.pos) ?: continue
            val previous = lastShown[word.id]
            if (previous == null || record.date.isAfter(previous)) lastShown[word.id] = record.date
        }
        val placementCorrect = db.placementDao().allQuestions()
            .filter { it.correct }
            .mapNotNull { index.resolve(it.wordId, it.word, it.pos)?.id }
            .toSet()
        val weights = TagWeights.weights(countedVotes(index, db.voteDao().all()), profile.tagResetAt)
        // SELECT-011: register familiarity from the answered records that match a current word.
        val registerTags = db.datasetDao().tags().filter { it.toTagInfo().group == TagGroup.REGISTER }.map { it.id }
        val registers = RegisterFamiliarity.compute(
            registerTags,
            allRecords.filter { it.answered }.mapNotNull { record ->
                index.resolve(record.wordId, record.word, record.pos)?.let { RegisterAnswer(it.tags, record.knewIt) }
            },
        )
        val selection = SelectionEngine.select(
            SelectionInput(
                installId = profile.installId,
                date = date,
                purpose = purpose,
                level = profile.level,
                levelScore = profile.levelScore,
                words = index.words,
                lastShown = lastShown,
                placementCorrect = placementCorrect,
                tagWeights = weights,
                registers = registers,
            ),
        ) ?: return null
        val now = clock.instant()

        // SELECT-008: the word, its options and its trace in one transaction, insert-if-absent.
        return db.withTransaction {
            db.wordRecordDao().byDateAndPurpose(date, purpose)?.let { return@withTransaction it }
            val traceId = db.traceDao().insertTrace(selection.trace.toEntity(now))
            db.traceDao().insertCandidates(selection.trace.candidateEntities(traceId))
            val quiz = selection.quiz
            val word = quiz.word
            val record = WordRecordEntity(
                date = date,
                kind = kind,
                purpose = purpose,
                wordId = word.id,
                word = word.word,
                pos = word.pos,
                wordLevel = word.level,
                definition = word.definition,
                options = quiz.options.map { it.snapshot() },
                correctOption = quiz.correctIndex,
                chosenAt = now,
                traceId = traceId,
            )
            val id = db.wordRecordDao().insertIfAbsent(record)
            if (id == -1L) checkNotNull(db.wordRecordDao().byDateAndPurpose(date, purpose)) else record.copy(id = id)
        }
    }

    /**
     * TODAY-002, TODAY-008 to TODAY-010, REVIEW-003: answers a word of the day or practice word
     * with option [chosenOption] (0 to 3), or null for "I don't know". In one transaction: the
     * answer is stored once (a second answer changes nothing and returns a null update), the level
     * score and level are updated with a level event, and the word enters review in box 1 unless
     * it already has a review state. Cancelling a showing reminder is the caller's job (TODAY-006).
     * Null, changing nothing, when no record has [recordId] any more: a restore replaced every
     * record (BACKUP-007, TODAY-013), and the caller re-reads its word from the database.
     */
    suspend fun answerWord(recordId: Long, chosenOption: Int?): AnswerResult? {
        prepare()
        val now = clock.instant()
        val today = today()
        return db.withTransaction {
            val record = db.wordRecordDao().byId(recordId) ?: return@withTransaction null
            if (record.answered) return@withTransaction AnswerResult(record, null)
            require(chosenOption == null || chosenOption in record.options.indices) { "no option $chosenOption" }
            val correct = chosenOption == record.correctOption
            val profile = checkNotNull(db.profileDao().get())
            val update = LevelModel.update(
                level = profile.level,
                score = profile.levelScore,
                lastChangeDate = profile.lastLevelChangeDate,
                wordLevel = record.wordLevel,
                correct = correct,
                today = today,
            )
            // TODAY-008: the answer's p is stored with it, for a knew-it top-up (TODAY-015).
            if (db.wordRecordDao().setAnswer(recordId, now, chosenOption, correct, update.expected) == 0) {
                return@withTransaction AnswerResult(checkNotNull(db.wordRecordDao().byId(recordId)), null)
            }
            db.profileDao().update(
                profile.copy(level = update.levelAfter, levelScore = update.scoreAfter, lastLevelChangeDate = update.lastChangeDate),
            )
            db.levelEventDao().insert(
                LevelEventEntity(
                    at = now,
                    date = today,
                    source = if (record.isPractice) LevelEventSource.PRACTICE else LevelEventSource.DAILY,
                    wordId = record.wordId,
                    word = record.word,
                    pos = record.pos,
                    wordLevel = record.wordLevel,
                    definition = record.definition,
                    outcome = update.outcome,
                    expected = update.expected,
                    scoreBefore = update.scoreBefore,
                    scoreAfter = update.scoreAfter,
                    levelBefore = update.levelBefore,
                    levelAfter = update.levelAfter,
                    heldByWeeklyLimit = update.heldByWeeklyLimit,
                ),
            )
            val entry = Leitner.enter(today)
            db.reviewDao().insertStateIfAbsent(
                ReviewStateEntity(
                    wordId = record.wordId,
                    word = record.word,
                    pos = record.pos,
                    wordLevel = record.wordLevel,
                    definition = record.definition,
                    box = entry.box,
                    dueDate = entry.due,
                    enteredDate = today,
                ),
            )
            AnswerResult(checkNotNull(db.wordRecordDao().byId(recordId)), update)
        }
    }

    /**
     * TODAY-014 to TODAY-016, REVIEW-008: "I already knew this" on the correctly answered record
     * [recordId]. In one transaction: the record is marked known (once), the level score gets the
     * knew-it top-up with the *p* stored at the answer, with the weekly limit lifted when the
     * knew-it streak counting this word reaches [Rules.KNEW_IT_STREAK_FOR_LIFT], a level event
     * records it, and the word leaves review (a word with earlier review answers keeps them, in
     * the last box). Null, changing nothing, when the record is gone (TODAY-013), was not answered
     * correctly, stores no *p*, or is already marked.
     *
     * TODAY-015 invariant: the mark and the top-up are written together, and only when the mark
     * was not set, so the top-up is applied at most once per record.
     */
    suspend fun knewIt(recordId: Long): LevelUpdate? {
        prepare()
        val now = clock.instant()
        val today = today()
        return db.withTransaction {
            val record = db.wordRecordDao().byId(recordId) ?: return@withTransaction null
            val expected = record.expected ?: return@withTransaction null
            if (db.wordRecordDao().setKnewIt(recordId, now) == 0) return@withTransaction null
            val profile = checkNotNull(db.profileDao().get())
            val streak = LevelModel.knewItStreak(
                db.wordRecordDao().all().mapNotNull { r -> r.answeredAt?.let { StreakAnswer(r.id, it, r.knewItAt) } },
                db.levelEventDao().lastLiftAt(),
            )
            val update = LevelModel.knewItTopUp(
                level = profile.level,
                score = profile.levelScore,
                lastChangeDate = profile.lastLevelChangeDate,
                expected = expected,
                streak = streak,
                today = today,
            )
            db.profileDao().update(
                profile.copy(level = update.levelAfter, levelScore = update.scoreAfter, lastLevelChangeDate = update.lastChangeDate),
            )
            db.levelEventDao().insert(
                LevelEventEntity(
                    at = now,
                    date = today,
                    source = if (record.isPractice) LevelEventSource.PRACTICE else LevelEventSource.DAILY,
                    wordId = record.wordId,
                    word = record.word,
                    pos = record.pos,
                    wordLevel = record.wordLevel,
                    definition = record.definition,
                    outcome = update.outcome,
                    expected = update.expected,
                    scoreBefore = update.scoreBefore,
                    scoreAfter = update.scoreAfter,
                    levelBefore = update.levelBefore,
                    levelAfter = update.levelAfter,
                    heldByWeeklyLimit = update.heldByWeeklyLimit,
                    knewIt = true,
                    weeklyLimitLifted = update.weeklyLimitLifted,
                ),
            )
            // REVIEW-008 and its invariant: out of review, never deleting a review answer.
            val state = db.reviewDao().state(record.wordId)
            if (state != null) {
                if (db.reviewDao().answerCount(record.wordId) == 0) {
                    db.reviewDao().deleteState(record.wordId)
                } else {
                    val kept = Leitner.known(today)
                    db.reviewDao().upsertState(state.copy(box = kept.box, dueDate = kept.due))
                }
            }
            update
        }
    }

    /** WORD-011: the current word a snapshot refers to; null shows the snapshot only (REVIEW-002). */
    suspend fun currentWord(snapshot: WordSnapshot): Word? = wordIndex().resolve(snapshot)

    // --- Votes and tag weights (TAG-001 to TAG-006) ---------------------------------------------

    /** REVIEW-001: answered words, newest first, with their current votes. */
    val history: Flow<List<HistoryItem>> =
        combine(db.wordRecordDao().observeAnswered(), db.voteDao().observeAll()) { records, votes ->
            val byWord = votes.associateBy { it.wordId }
            records.map { HistoryItem(it, byWord[it.wordId]) }
        }

    val votes: Flow<List<VoteEntity>> = db.voteDao().observeAll()

    fun observeVote(wordId: String): Flow<VoteEntity?> = db.voteDao().observe(wordId)

    /**
     * TAG-001, TAG-002, TAG-004: casts or replaces the vote on [word]. An up vote keeps no tags;
     * a down vote keeps [notRelevantTags] (zero or more). The first-cast time and place are kept
     * when a vote is changed. Votes never change the level or review state.
     */
    suspend fun vote(word: WordSnapshot, up: Boolean, notRelevantTags: List<String>, source: String): VoteEntity {
        prepare()
        val now = clock.instant()
        return db.withTransaction {
            val existing = db.voteDao().get(word.id)
            val vote = VoteEntity(
                wordId = word.id,
                word = existing?.word ?: word.word,
                pos = existing?.pos ?: word.pos,
                wordLevel = existing?.wordLevel ?: word.level,
                definition = existing?.definition ?: word.definition,
                up = up,
                notRelevantTags = if (up) emptyList() else notRelevantTags.distinct(),
                firstCastAt = existing?.firstCastAt ?: now,
                lastChangedAt = now,
                source = existing?.source ?: source,
            )
            db.voteDao().upsert(vote)
            vote
        }
    }

    /** TAG-001, TAG-004: clearing a vote deletes it. */
    suspend fun clearVote(wordId: String) {
        prepare()
        db.voteDao().delete(wordId)
    }

    /** TAG-005: every tag back to equal weight; votes stay in history. */
    suspend fun resetTagPreferences() {
        prepare()
        db.profileDao().setTagResetAt(clock.instant())
    }

    /** WHY-004: every tag with its weight and counted votes, heaviest first, then by label. */
    fun observeTagWeights(): Flow<List<TagWeightRow>> =
        combine(db.voteDao().observeAll(), db.profileDao().observe(), db.datasetDao().observeTags()) { votes, profile, tags ->
            val computed = TagWeights.compute(countedVotes(wordIndex(), votes), profile?.tagResetAt)
            tags.map { it.toTagInfo() }
                .map { tag ->
                    val w = computed[tag.id]
                    TagWeightRow(tag, w?.weight ?: Rules.TAG_WEIGHT_NEUTRAL, w?.ups ?: 0, w?.downs ?: 0)
                }
                .sortedWith(compareByDescending<TagWeightRow> { it.weight }.thenBy { it.tag.label.lowercase() })
        }

    /** TAG-005: whether a vote counts towards the weights now. */
    fun voteCounts(vote: VoteEntity, resetAt: Instant?): Boolean = TagWeights.counts(vote.lastChangedAt, resetAt)

    private fun countedVotes(index: WordIndex, votes: List<VoteEntity>): List<CountedVote> = votes.map {
        CountedVote(
            wordTags = index.resolve(it.wordId, it.word, it.pos)?.tags.orEmpty(),
            up = it.up,
            notRelevantTags = it.notRelevantTags,
            lastChangedAt = it.lastChangedAt,
        )
    }

    // --- Placement (PLACE-005 to PLACE-013) -----------------------------------------------------

    /**
     * PLACE-005, PLACE-006: a new test, in memory. Answer it with [PlacementSession.answer]; then
     * [finishPlacement]. Dropping the session discards the test (PLACE-008, PLACE-012).
     */
    suspend fun startPlacement(): PlacementSession {
        check(prepare() is DatasetState.Ready) { "the word list failed to load" }
        val profile = currentProfile()
        val index = wordIndex()
        val previouslyAsked = db.placementDao().allQuestions()
            .mapNotNull { index.resolve(it.wordId, it.word, it.pos)?.id }
            .toSet()
        val random = Seeds.generator(profile.installId, today(), "placement-${clock.millis()}")
        return PlacementSession(index.words, previouslyAsked, random)
    }

    /**
     * PLACE-009, PLACE-011, PLACE-012, PLACE-013: stores the finished test and sets *L* and
     * *s* = *L*, unsets the last change date, records a level event, and (during onboarding)
     * moves onboarding to the result step, in one transaction. [source] is
     * [PlacementSource.PLACEMENT] or [PlacementSource.RETAKE].
     *
     * PLACE-011 invariant: no history, review or vote row is written, and tag weights are untouched.
     */
    suspend fun finishPlacement(session: PlacementSession, source: String = PlacementSource.PLACEMENT): PlacementEntity {
        require(source == PlacementSource.PLACEMENT || source == PlacementSource.RETAKE) { "source $source" }
        val estimate = session.estimate()
        val rule = when (estimate.rule) {
            PlacementRuleUsed.THRESHOLD -> PlacementRule.THRESHOLD
            PlacementRuleUsed.FALLBACK -> PlacementRule.FALLBACK
        }
        return storePlacement(source, estimate.level, rule, OnboardingStep.RESULT) { placementId ->
            session.answered.map { a ->
                val word = a.question.quiz.word
                PlacementQuestionEntity(
                    placementId = placementId,
                    number = a.question.number,
                    wordId = word.id,
                    word = word.word,
                    pos = word.pos,
                    wordLevel = word.level,
                    definition = word.definition,
                    askedLevel = a.question.askedLevel,
                    options = a.question.quiz.options.map { it.snapshot() },
                    correctOption = a.question.quiz.correctIndex,
                    chosenOption = a.chosenOption,
                    correct = a.correct,
                )
            }
        }
    }

    /** PLACE-010, PLACE-011: skipping places the user at level 4, recorded with no questions. */
    suspend fun skipPlacement(): PlacementEntity =
        storePlacement(PlacementSource.SKIPPED, Rules.SKIP_LEVEL, PlacementRule.SKIPPED, OnboardingStep.REMINDER) { emptyList() }

    private suspend fun storePlacement(
        source: String,
        level: Int,
        rule: String,
        onboardingStepIfOnboarding: Int,
        questions: (Long) -> List<PlacementQuestionEntity>,
    ): PlacementEntity {
        prepare()
        val now = clock.instant()
        val today = today()
        return db.withTransaction {
            val profile = checkNotNull(db.profileDao().get())
            val placement = PlacementEntity(
                at = now,
                date = today,
                source = source,
                algorithmVersion = Rules.PLACEMENT_ALGORITHM_VERSION,
                placedLevel = level,
                rule = rule,
            )
            val id = db.placementDao().insertPlacement(placement)
            val rows = questions(id)
            if (rows.isNotEmpty()) db.placementDao().insertQuestions(rows)
            db.profileDao().update(
                profile.copy(
                    level = level,
                    levelScore = level.toDouble(),
                    lastLevelChangeDate = null,
                    onboardingStep = if (profile.onboardingComplete) profile.onboardingStep else onboardingStepIfOnboarding,
                ),
            )
            db.levelEventDao().insert(
                LevelEventEntity(
                    at = now,
                    date = today,
                    source = source,
                    scoreBefore = profile.levelScore,
                    scoreAfter = level.toDouble(),
                    levelBefore = profile.level,
                    levelAfter = level,
                ),
            )
            placement.copy(id = id)
        }
    }

    /** WHY-005: placement records, newest first. */
    val placements: Flow<List<PlacementEntity>> = db.placementDao().observePlacements()

    suspend fun placementQuestions(placementId: Long): List<PlacementQuestionEntity> = db.placementDao().questions(placementId)

    // --- Review (REVIEW-001 to REVIEW-007) ------------------------------------------------------

    fun observeReviewState(wordId: String): Flow<ReviewStateEntity?> = db.reviewDao().observeState(wordId)

    fun observeReviewAnswers(wordId: String): Flow<List<ReviewAnswerEntity>> = db.reviewDao().observeAnswers(wordId)

    /** REVIEW-001, REVIEW-005, REVIEW-006: due count and next due date on [date], matched words only. */
    fun observeReviewSummary(date: LocalDate): Flow<ReviewSummary> =
        db.reviewDao().observeStates().map { states -> reviewSummary(states, wordIndex(), date) }

    /**
     * REVIEW-004: every due word (due date ≤ today), oldest due date first, ties by word, each as
     * a question with fresh distractors. Words that no longer match the list are left out
     * (REVIEW-006).
     */
    suspend fun dueReviews(): List<ReviewQuestion> {
        if (prepare() !is DatasetState.Ready) return emptyList()
        val profile = currentProfile()
        val index = wordIndex()
        val today = today()
        return db.reviewDao().states()
            .filter { Leitner.isDue(it.dueDate, today) }
            .mapNotNull { state -> index.resolve(state.wordId, state.word, state.pos)?.let { state to it } }
            .sortedWith(compareBy<Pair<ReviewStateEntity, Word>>({ it.first.dueDate }, { it.first.word.lowercase() }, { it.first.wordId }))
            .map { (state, word) ->
                // Fresh distractors: a seed of its own per word and per answer, repeatable in tests.
                val n = db.reviewDao().answerCount(state.wordId)
                val random = Seeds.generator(profile.installId, today, "review-${state.wordId}-$n")
                ReviewQuestion(state, QuizBuilder.build(word, index.words, random))
            }
    }

    /**
     * REVIEW-004: right moves the word up a box, wrong or "I don't know" (null) back to box 1, due
     * on today plus the new box's interval; the answer is logged.
     *
     * REVIEW-004 invariant: the level, level score and tag weights are never touched.
     */
    suspend fun answerReview(question: ReviewQuestion, chosenOption: Int?): ReviewOutcome {
        prepare()
        val now = clock.instant()
        val today = today()
        val correct = question.quiz.isCorrect(chosenOption)
        return db.withTransaction {
            val state = db.reviewDao().state(question.state.wordId) ?: question.state
            val next = Leitner.next(state.box, correct, today)
            db.reviewDao().upsertState(state.copy(box = next.box, dueDate = next.due))
            db.reviewDao().insertAnswer(
                ReviewAnswerEntity(
                    wordId = state.wordId,
                    date = today,
                    answeredAt = now,
                    options = question.quiz.options.map { it.snapshot() },
                    correctOption = question.quiz.correctIndex,
                    chosenOption = chosenOption,
                    correct = correct,
                    boxBefore = state.box,
                    boxAfter = next.box,
                    dueAfter = next.due,
                ),
            )
            ReviewOutcome(correct, state.box, next.box, next.due)
        }
    }

    private fun reviewSummary(states: List<ReviewStateEntity>, index: WordIndex, date: LocalDate): ReviewSummary {
        val matched = states.filter { index.resolve(it.wordId, it.word, it.pos) != null }
        val due = matched.count { Leitner.isDue(it.dueDate, date) }
        val next = if (due > 0) null else matched.minOfOrNull { it.dueDate }
        return ReviewSummary(due, next, states.isNotEmpty())
    }

    // --- Progress (PROG-001 to PROG-006) --------------------------------------------------------

    /** PROG-001 to PROG-006, recomputed on every change with the date read at that moment. */
    fun observeProgress(): Flow<ProgressStats> =
        combine(
            db.profileDao().observe().filterNotNull(),
            db.wordRecordDao().observeAll(),
            db.reviewDao().observeStates(),
            db.levelEventDao().observeAll(),
        ) { profile, records, states, events ->
            progress(profile, records, states, events, wordIndex(), today())
        }

    suspend fun progressStats(): ProgressStats {
        val profile = currentProfile()
        return progress(
            profile,
            db.wordRecordDao().all(),
            db.reviewDao().states(),
            db.levelEventDao().all(),
            wordIndex(),
            today(),
        )
    }

    private fun progress(
        profile: ProfileEntity,
        records: List<WordRecordEntity>,
        states: List<ReviewStateEntity>,
        events: List<LevelEventEntity>,
        index: WordIndex,
        today: LocalDate,
    ): ProgressStats {
        val answered = records.filter { it.answered }
        val dailyDates = answered.filter { !it.isPractice }.mapTo(HashSet()) { it.date }
        val words = answered.map {
            AnsweredWord(
                wordId = index.resolve(it.wordId, it.word, it.pos)?.id ?: it.wordId,
                date = it.date,
                wordLevel = it.wordLevel,
                correct = it.correct == true,
                practice = it.isPractice,
            )
        }
        val points = events.map { LevelEventPoint(it.date, it.source, it.levelBefore, it.levelAfter) }
        return ProgressStats(
            level = profile.level,
            levelScore = profile.levelScore,
            nextChangeDate = LevelModel.nextChangeDate(profile.lastLevelChangeDate, today),
            currentStreak = ProgressMath.currentStreak(dailyDates, today),
            longestStreak = ProgressMath.longestStreak(dailyDates),
            wordsLearned = ProgressMath.wordsLearned(words),
            mastered = states.count { it.box == Rules.LEITNER_LAST_BOX },
            dueForReview = reviewSummary(states, index, today).dueCount,
            accuracy = ProgressMath.accuracy(words),
            levelPoints = ProgressMath.levelPoints(points, profile.level, today),
        )
    }

    // --- How it works (WHY-001 to WHY-007; read-only) -------------------------------------------

    /** WHY-003: selection traces, newest first. */
    val traces: Flow<List<SelectionTraceEntity>> = db.traceDao().observeNewestFirst()

    /** WHY-002: every word of the day and practice word, so a trace's answered state can be checked. */
    val wordRecords: Flow<List<WordRecordEntity>> = db.wordRecordDao().observeAll()

    suspend fun trace(traceId: Long): SelectionTraceEntity? = db.traceDao().trace(traceId)

    /** WHY-003: a trace's top ten candidates plus the chosen word, by pool rank. */
    suspend fun traceCandidates(traceId: Long): List<TraceCandidateEntity> = db.traceDao().candidates(traceId)

    /** WHY-005: level events, newest first. */
    val levelEvents: Flow<List<LevelEventEntity>> = db.levelEventDao().observeNewestFirst()

    companion object {
        /** WORD-001: the bundled word list. */
        const val ASSET_PATH = "vocabulary/words.json"
    }
}

/** SELECT-009: the trace row. */
internal fun SelectionTrace.toEntity(at: Instant): SelectionTraceEntity = SelectionTraceEntity(
    date = date,
    purpose = purpose,
    at = at,
    algorithmVersion = algorithmVersion,
    level = level,
    levelScore = levelScore,
    targetLevel = targetLevel,
    rangeMin = rangeMin,
    rangeMax = rangeMax,
    poolSize = poolSize,
    poolExhausted = poolExhausted,
    seed = seed,
    r = r,
    scoreSum = scoreSum,
    tagWeights = tagWeights,
    chosenWordId = chosen.word.id,
    chosenWord = chosen.word.word,
    chosenPos = chosen.word.pos,
    chosenLevel = chosen.word.level,
    chosenDefinition = chosen.word.definition,
    registers = registers,
)

/** SELECT-009: the trace's candidate rows. */
internal fun SelectionTrace.candidateEntities(traceId: Long): List<TraceCandidateEntity> = candidates.map { c ->
    TraceCandidateEntity(
        traceId = traceId,
        poolRank = c.poolRank,
        wordId = c.word.id,
        word = c.word.word,
        pos = c.word.pos,
        wordLevel = c.word.level,
        definition = c.word.definition,
        levelFit = c.levelFit,
        tags = c.tags,
        tagFactor = c.tagFactor,
        noveltyFactor = c.noveltyFactor,
        score = c.score,
        probability = c.probability,
        chosen = c.word.id == chosen.word.id,
        registerOffset = c.registerOffset,
    )
}
