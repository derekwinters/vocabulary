package com.derekwinters.vocabulary.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.derekwinters.vocabulary.rules.Rules
import com.derekwinters.vocabulary.words.LevelScale
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

/** The dataset tables (WORD-009, WORD-010). */
@Dao
abstract class DatasetDao {
    @Query("SELECT * FROM dataset_info WHERE id = 1")
    abstract suspend fun info(): DatasetInfoEntity?

    @Query("SELECT * FROM dataset_info WHERE id = 1")
    abstract fun observeInfo(): Flow<DatasetInfoEntity?>

    @Query("SELECT * FROM levels ORDER BY level")
    abstract suspend fun levels(): List<LevelEntity>

    @Query("SELECT * FROM levels ORDER BY level")
    abstract fun observeLevels(): Flow<List<LevelEntity>>

    @Query("SELECT * FROM tags ORDER BY label COLLATE NOCASE")
    abstract suspend fun tags(): List<TagEntity>

    @Query("SELECT * FROM tags ORDER BY label COLLATE NOCASE")
    abstract fun observeTags(): Flow<List<TagEntity>>

    @Query("SELECT * FROM words ORDER BY id")
    abstract suspend fun words(): List<WordEntity>

    @Query("SELECT * FROM words WHERE id = :id")
    abstract suspend fun word(id: String): WordEntity?

    @Query("SELECT id FROM words")
    abstract suspend fun wordIds(): List<String>

    @Query("SELECT COUNT(*) FROM words")
    abstract suspend fun wordCount(): Int

    @Upsert
    abstract suspend fun upsertInfo(info: DatasetInfoEntity)

    @Upsert
    abstract suspend fun upsertWords(words: List<WordEntity>)

    @Query("DELETE FROM words WHERE id = :id")
    abstract suspend fun deleteWord(id: String)

    @Query("DELETE FROM levels")
    abstract suspend fun deleteLevels()

    @Insert
    abstract suspend fun insertLevels(levels: List<LevelEntity>)

    @Query("DELETE FROM tags")
    abstract suspend fun deleteTags()

    @Insert
    abstract suspend fun insertTags(tags: List<TagEntity>)

    @Query("SELECT COUNT(*) FROM levels")
    abstract suspend fun levelCount(): Int

    /** WORD-014: the profile row, read only by the level-scale remap. */
    @Query("SELECT * FROM profile WHERE id = 1")
    abstract suspend fun profileToRemap(): ProfileEntity?

    @Update
    abstract suspend fun updateRemappedProfile(profile: ProfileEntity)

    /** WORD-014: every level event, read only by the level-scale remap. */
    @Query("SELECT * FROM level_events")
    abstract suspend fun levelEventsToRemap(): List<LevelEventEntity>

    @Update
    abstract suspend fun updateRemappedLevelEvents(events: List<LevelEventEntity>)

    /**
     * WORD-009, WORD-010: (re-)seeds the dataset tables in one transaction. Words are upserted by
     * id, words no longer in the list are deleted, levels and tags are replaced, and the version
     * is stored. Only dataset tables are written (WORD-010 invariant), except that a re-seed
     * replacing the old 12-level list with the 15-level one also remaps the user's level and the
     * level events in the same transaction (WORD-014), keyed on the stored level count so it
     * happens exactly once.
     */
    @Transaction
    open suspend fun seed(
        info: DatasetInfoEntity,
        levels: List<LevelEntity>,
        tags: List<TagEntity>,
        words: List<WordEntity>,
    ) {
        val remapLevelScale = levelCount() == LevelScale.OLD_LEVEL_COUNT && levels.size == Rules.MAX_LEVEL
        val keep = words.mapTo(HashSet()) { it.id }
        // One statement per id: a list parameter could meet the List<String> type converter.
        wordIds().filter { it !in keep }.forEach { deleteWord(it) }
        upsertWords(words)
        deleteLevels()
        insertLevels(levels)
        deleteTags()
        insertTags(tags)
        upsertInfo(info)
        if (remapLevelScale) remapUserLevels()
    }

    /** WORD-014: the profile's L and s and every level event's L and s, before and after. */
    private suspend fun remapUserLevels() {
        profileToRemap()?.let { p ->
            val level = LevelScale.level(p.level)
            updateRemappedProfile(p.copy(level = level, levelScore = LevelScale.score(p.levelScore, level)))
        }
        val events = levelEventsToRemap()
        if (events.isNotEmpty()) {
            updateRemappedLevelEvents(
                events.map { e ->
                    val before = LevelScale.level(e.levelBefore)
                    val after = LevelScale.level(e.levelAfter)
                    e.copy(
                        levelBefore = before,
                        levelAfter = after,
                        scoreBefore = LevelScale.score(e.scoreBefore, before),
                        scoreAfter = LevelScale.score(e.scoreAfter, after),
                    )
                },
            )
        }
    }
}

/** The profile and settings row (SETTINGS-001). */
@Dao
interface ProfileDao {
    @Query("SELECT * FROM profile WHERE id = 1")
    suspend fun get(): ProfileEntity?

    @Query("SELECT * FROM profile WHERE id = 1")
    fun observe(): Flow<ProfileEntity?>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(profile: ProfileEntity): Long

    /** BACKUP-007: a restore's profile; fails rather than ignore a conflict. */
    @Insert
    suspend fun insert(profile: ProfileEntity)

    @Update
    suspend fun update(profile: ProfileEntity)

    @Query("UPDATE profile SET reminderEnabled = :enabled WHERE id = 1")
    suspend fun setReminderEnabled(enabled: Boolean)

    @Query("UPDATE profile SET reminderMinuteOfDay = :minuteOfDay WHERE id = 1")
    suspend fun setReminderMinuteOfDay(minuteOfDay: Int)

    @Query("UPDATE profile SET onboardingStep = :step WHERE id = 1")
    suspend fun setOnboardingStep(step: Int)

    @Query("UPDATE profile SET tagResetAt = :at WHERE id = 1")
    suspend fun setTagResetAt(at: Instant)

    @Query("DELETE FROM profile")
    suspend fun deleteAll()
}

/** Words of the day and practice words (SELECT-008, TODAY-002, TODAY-012). */
@Dao
interface WordRecordDao {
    /** SELECT-008 invariant: insert-if-absent; returns -1 when the (date, purpose) row exists. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(record: WordRecordEntity): Long

    @Insert
    suspend fun insertAll(records: List<WordRecordEntity>)

    @Query("SELECT * FROM word_records WHERE id = :id")
    suspend fun byId(id: Long): WordRecordEntity?

    @Query("SELECT * FROM word_records WHERE id = :id")
    fun observeById(id: Long): Flow<WordRecordEntity?>

    @Query("SELECT * FROM word_records WHERE date = :date AND purpose = :purpose")
    suspend fun byDateAndPurpose(date: LocalDate, purpose: String): WordRecordEntity?

    @Query("SELECT * FROM word_records WHERE date = :date AND purpose = :purpose")
    fun observeByDateAndPurpose(date: LocalDate, purpose: String): Flow<WordRecordEntity?>

    @Query("SELECT COUNT(*) FROM word_records WHERE date = :date AND kind = :kind")
    suspend fun countOn(date: LocalDate, kind: String): Int

    /**
     * TODAY-002: the answer, with its *p* (TODAY-008, kept for TODAY-015), is written once;
     * returns 0 when the record was already answered.
     */
    @Query(
        "UPDATE word_records SET answeredAt = :answeredAt, chosenOption = :chosenOption, correct = :correct, " +
            "expected = :expected WHERE id = :id AND answeredAt IS NULL",
    )
    suspend fun setAnswer(id: Long, answeredAt: Instant, chosenOption: Int?, correct: Boolean, expected: Double): Int

    /**
     * TODAY-014, TODAY-015 invariant: marks a correctly answered record known, once; returns 0 when
     * it is not answered correctly, has no stored *p*, or is already marked.
     */
    @Query(
        "UPDATE word_records SET knewItAt = :at WHERE id = :id AND answeredAt IS NOT NULL AND correct = 1 " +
            "AND expected IS NOT NULL AND knewItAt IS NULL",
    )
    suspend fun setKnewIt(id: Long, at: Instant): Int

    @Query("SELECT * FROM word_records ORDER BY date, id")
    suspend fun all(): List<WordRecordEntity>

    @Query("SELECT * FROM word_records ORDER BY date, id")
    fun observeAll(): Flow<List<WordRecordEntity>>

    /** REVIEW-001: answered words, newest first. */
    @Query("SELECT * FROM word_records WHERE answeredAt IS NOT NULL ORDER BY date DESC, answeredAt DESC, id DESC")
    fun observeAnswered(): Flow<List<WordRecordEntity>>

    @Query("SELECT * FROM word_records WHERE wordId = :wordId ORDER BY date, id")
    suspend fun forWord(wordId: String): List<WordRecordEntity>

    @Query("DELETE FROM word_records")
    suspend fun deleteAll()
}

/** Votes (TAG-001, TAG-004). */
@Dao
interface VoteDao {
    @Upsert
    suspend fun upsert(vote: VoteEntity)

    @Insert
    suspend fun insertAll(votes: List<VoteEntity>)

    @Query("SELECT * FROM votes WHERE wordId = :wordId")
    suspend fun get(wordId: String): VoteEntity?

    @Query("SELECT * FROM votes WHERE wordId = :wordId")
    fun observe(wordId: String): Flow<VoteEntity?>

    @Query("SELECT * FROM votes ORDER BY lastChangedAt, wordId")
    suspend fun all(): List<VoteEntity>

    @Query("SELECT * FROM votes ORDER BY lastChangedAt, wordId")
    fun observeAll(): Flow<List<VoteEntity>>

    @Query("DELETE FROM votes WHERE wordId = :wordId")
    suspend fun delete(wordId: String)

    @Query("DELETE FROM votes")
    suspend fun deleteAll()
}

/** Leitner review (REVIEW-003, REVIEW-004). */
@Dao
interface ReviewDao {
    @Query("SELECT * FROM review_states WHERE wordId = :wordId")
    suspend fun state(wordId: String): ReviewStateEntity?

    @Query("SELECT * FROM review_states WHERE wordId = :wordId")
    fun observeState(wordId: String): Flow<ReviewStateEntity?>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertStateIfAbsent(state: ReviewStateEntity): Long

    @Upsert
    suspend fun upsertState(state: ReviewStateEntity)

    @Insert
    suspend fun insertStates(states: List<ReviewStateEntity>)

    @Query("SELECT * FROM review_states ORDER BY dueDate, wordId")
    suspend fun states(): List<ReviewStateEntity>

    @Query("SELECT * FROM review_states ORDER BY dueDate, wordId")
    fun observeStates(): Flow<List<ReviewStateEntity>>

    @Insert
    suspend fun insertAnswer(answer: ReviewAnswerEntity): Long

    @Insert
    suspend fun insertAnswers(answers: List<ReviewAnswerEntity>)

    @Query("SELECT * FROM review_answers WHERE wordId = :wordId ORDER BY answeredAt, id")
    fun observeAnswers(wordId: String): Flow<List<ReviewAnswerEntity>>

    @Query("SELECT COUNT(*) FROM review_answers WHERE wordId = :wordId")
    suspend fun answerCount(wordId: String): Int

    /** REVIEW-008: a word marked known with no review answers leaves review. */
    @Query("DELETE FROM review_states WHERE wordId = :wordId")
    suspend fun deleteState(wordId: String)

    @Query("SELECT * FROM review_answers ORDER BY answeredAt, id")
    suspend fun answers(): List<ReviewAnswerEntity>

    @Query("DELETE FROM review_states")
    suspend fun deleteStates()

    @Query("DELETE FROM review_answers")
    suspend fun deleteAnswers()
}

/** Level events (TODAY-010). */
@Dao
interface LevelEventDao {
    @Insert
    suspend fun insert(event: LevelEventEntity): Long

    @Insert
    suspend fun insertAll(events: List<LevelEventEntity>)

    /** WHY-005: newest first. */
    @Query("SELECT * FROM level_events ORDER BY at DESC, id DESC")
    fun observeNewestFirst(): Flow<List<LevelEventEntity>>

    @Query("SELECT * FROM level_events ORDER BY at, id")
    suspend fun all(): List<LevelEventEntity>

    /** TODAY-016: when the knew-it streak last lifted the weekly limit; null when it never did. */
    @Query("SELECT MAX(at) FROM level_events WHERE weeklyLimitLifted = 1")
    suspend fun lastLiftAt(): Instant?

    @Query("SELECT * FROM level_events ORDER BY at, id")
    fun observeAll(): Flow<List<LevelEventEntity>>

    @Query("DELETE FROM level_events")
    suspend fun deleteAll()
}

/** Placement records (PLACE-013). */
@Dao
interface PlacementDao {
    @Insert
    suspend fun insertPlacement(placement: PlacementEntity): Long

    @Insert
    suspend fun insertQuestions(questions: List<PlacementQuestionEntity>)

    @Query("SELECT * FROM placements WHERE id = :id")
    suspend fun placement(id: Long): PlacementEntity?

    /** WHY-005: newest first. */
    @Query("SELECT * FROM placements ORDER BY at DESC, id DESC")
    fun observePlacements(): Flow<List<PlacementEntity>>

    @Query("SELECT * FROM placements ORDER BY at, id")
    suspend fun placements(): List<PlacementEntity>

    @Query("SELECT * FROM placement_questions WHERE placementId = :placementId ORDER BY number")
    suspend fun questions(placementId: Long): List<PlacementQuestionEntity>

    @Query("SELECT * FROM placement_questions WHERE placementId = :placementId ORDER BY number")
    fun observeQuestions(placementId: Long): Flow<List<PlacementQuestionEntity>>

    @Query("SELECT * FROM placement_questions ORDER BY placementId, number")
    suspend fun allQuestions(): List<PlacementQuestionEntity>

    @Query("DELETE FROM placements")
    suspend fun deleteAll()

    /** BACKUP-007: stated, not left to the foreign key's cascade. */
    @Query("DELETE FROM placement_questions")
    suspend fun deleteAllQuestions()
}

/** Selection traces (SELECT-009, WHY-003). */
@Dao
interface TraceDao {
    @Insert
    suspend fun insertTrace(trace: SelectionTraceEntity): Long

    @Insert
    suspend fun insertCandidates(candidates: List<TraceCandidateEntity>)

    @Query("SELECT * FROM selection_traces WHERE id = :id")
    suspend fun trace(id: Long): SelectionTraceEntity?

    @Query("SELECT * FROM selection_traces WHERE date = :date AND purpose = :purpose")
    suspend fun byDateAndPurpose(date: LocalDate, purpose: String): SelectionTraceEntity?

    /** WHY-003: newest first. */
    @Query("SELECT * FROM selection_traces ORDER BY date DESC, at DESC, id DESC")
    fun observeNewestFirst(): Flow<List<SelectionTraceEntity>>

    @Query("SELECT * FROM selection_traces ORDER BY date, id")
    suspend fun all(): List<SelectionTraceEntity>

    @Query("SELECT * FROM trace_candidates WHERE traceId = :traceId ORDER BY poolRank")
    suspend fun candidates(traceId: Long): List<TraceCandidateEntity>

    @Query("SELECT * FROM trace_candidates ORDER BY traceId, poolRank")
    suspend fun allCandidates(): List<TraceCandidateEntity>

    @Query("DELETE FROM selection_traces")
    suspend fun deleteAll()

    /** BACKUP-007: stated, not left to the foreign key's cascade. */
    @Query("DELETE FROM trace_candidates")
    suspend fun deleteAllCandidates()
}
