package com.derekwinters.vocabulary.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.derekwinters.vocabulary.selection.RegisterUse
import com.derekwinters.vocabulary.selection.TagWeightUse
import com.derekwinters.vocabulary.words.Example
import com.derekwinters.vocabulary.words.LevelInfo
import com.derekwinters.vocabulary.words.TagGroup
import com.derekwinters.vocabulary.words.TagInfo
import com.derekwinters.vocabulary.words.Word
import com.derekwinters.vocabulary.words.WordSnapshot
import java.time.Instant
import java.time.LocalDate

// ---------------------------------------------------------------------------------------------
// Dataset tables (WORD-009, WORD-010). Replaced or upserted on a re-seed; nothing user-written
// lives here and no user table has a foreign key to them (WORD-010 invariant).
// ---------------------------------------------------------------------------------------------

/** The seeded word list's version, licence and attribution (WORD-001, SETTINGS-009). One row. */
@Entity(tableName = "dataset_info")
data class DatasetInfoEntity(
    @PrimaryKey val id: Int = SINGLE_ROW,
    val datasetVersion: String,
    val schemaVersion: Int,
    val license: String,
    val attribution: List<String>,
) {
    companion object {
        const val SINGLE_ROW = 1
    }
}

/** WORD-002. */
@Entity(tableName = "levels")
data class LevelEntity(
    @PrimaryKey val level: Int,
    val name: String,
    val cefr: String,
    val zipfMin: Double,
    val zipfMax: Double,
) {
    fun toLevelInfo(): LevelInfo = LevelInfo(level, name, cefr, zipfMin, zipfMax)

    companion object {
        fun from(info: LevelInfo): LevelEntity = LevelEntity(info.level, info.name, info.cefr, info.zipfMin, info.zipfMax)
    }
}

/** WORD-003. The column is `tagGroup` because GROUP is an SQL keyword. */
@Entity(tableName = "tags")
data class TagEntity(
    @PrimaryKey val id: String,
    val label: String,
    val tagGroup: String,
) {
    fun toTagInfo(): TagInfo = TagInfo(id, label, TagGroup.fromJson(tagGroup) ?: TagGroup.TOPIC)

    companion object {
        fun from(info: TagInfo): TagEntity = TagEntity(info.id, info.label, info.group.json)
    }
}

/** WORD-004. List fields are JSON columns ([Converters]). */
@Entity(tableName = "words", indices = [Index("level")])
data class WordEntity(
    @PrimaryKey val id: String,
    val word: String,
    val level: Int,
    val zipf: Double,
    val pos: String,
    val ipa: String?,
    val definition: String,
    val otherDefinitions: List<String>,
    val forms: List<String>,
    val examples: List<Example>,
    val usageTip: String,
    val synonyms: List<String>,
    val tags: List<String>,
    val placementEligible: Boolean,
) {
    fun toWord(): Word = Word(
        id = id, word = word, level = level, zipf = zipf, pos = pos, ipa = ipa, definition = definition,
        otherDefinitions = otherDefinitions, forms = forms, examples = examples, usageTip = usageTip,
        synonyms = synonyms, tags = tags, placementEligible = placementEligible,
    )

    companion object {
        fun from(w: Word): WordEntity = WordEntity(
            id = w.id, word = w.word, level = w.level, zipf = w.zipf, pos = w.pos, ipa = w.ipa,
            definition = w.definition, otherDefinitions = w.otherDefinitions, forms = w.forms,
            examples = w.examples, usageTip = w.usageTip, synonyms = w.synonyms, tags = w.tags,
            placementEligible = w.placementEligible,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// User tables. All user data, settings included, lives here (BACKUP-007, SETTINGS-001). A word is
// referred to by its id plus a snapshot of word, pos, level and definition (WORD-010), never by a
// foreign key to the dataset tables.
// ---------------------------------------------------------------------------------------------

/** Onboarding's steps (PLACE-001). The test itself is never stored: an unfinished test restarts at [PLACEMENT]. */
object OnboardingStep {
    const val WELCOME = 0
    const val CONTEXTS = 1

    /** The placement intro; an unfinished test resumes here. */
    const val PLACEMENT = 2

    /** The test was completed; its result is shown next. */
    const val RESULT = 3
    const val REMINDER = 4
    const val DONE = 5
}

/**
 * The user's profile and settings, one row (SETTINGS-001, BACKUP-001): install id (SELECT-006),
 * level *L* and score *s* (TODAY-008), the last adaptive level change (TODAY-009), daily contexts
 * (PLACE-002), the reminder (NOTIF-002, NOTIF-003), onboarding progress (PLACE-001) and the tag
 * reset time (TAG-005). No tag weight is stored anywhere (TAG-003 invariant).
 */
@Entity(tableName = "profile")
data class ProfileEntity(
    @PrimaryKey val id: Int = SINGLE_ROW,
    val installId: String,
    val createdAt: Instant,
    val level: Int,
    val levelScore: Double,
    val lastLevelChangeDate: LocalDate?,
    val contexts: List<String>,
    val reminderEnabled: Boolean,
    val reminderMinuteOfDay: Int,
    val onboardingStep: Int,
    val tagResetAt: Instant?,
) {
    companion object {
        const val SINGLE_ROW = 1
    }
}

/** What a [WordRecordEntity] is (TODAY-012). */
object WordRecordKind {
    const val DAILY = "daily"
    const val PRACTICE = "practice"
}

/**
 * A word of the day or a practice word (SELECT-008, TODAY-002, TODAY-012): the word and its
 * snapshot, the four options in shown order, which one is right, the selection trace, and the
 * answer once given. (date, purpose) is unique, so the day's word is insert-if-absent (SELECT-008
 * invariant). An answer is [answeredAt] set; [chosenOption] null with an answer means "I don't know".
 * [expected] is the answer's *p* (TODAY-008), kept for a knew-it top-up (TODAY-015); [knewItAt] is
 * when "I already knew this" was tapped (TODAY-014). Both were added in database version 2.
 */
@Entity(
    tableName = "word_records",
    indices = [Index(value = ["date", "purpose"], unique = true), Index("wordId")],
)
data class WordRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: LocalDate,
    val kind: String,
    val purpose: String,
    val wordId: String,
    val word: String,
    val pos: String,
    val wordLevel: Int,
    val definition: String,
    val options: List<WordSnapshot>,
    val correctOption: Int,
    val chosenAt: Instant,
    val traceId: Long?,
    val answeredAt: Instant? = null,
    val chosenOption: Int? = null,
    val correct: Boolean? = null,
    val expected: Double? = null,
    val knewItAt: Instant? = null,
)

/** Where a vote was cast (TAG-004). */
object VoteSource {
    const val TODAY = "today"
    const val PRACTICE = "practice"
    const val HISTORY = "history"
}

/**
 * The current vote on a word (TAG-001, TAG-004): at most one per word. Clearing a vote deletes the
 * row. [notRelevantTags] are the tags a down vote marked as not relevant (TAG-002).
 */
@Entity(tableName = "votes")
data class VoteEntity(
    @PrimaryKey val wordId: String,
    val word: String,
    val pos: String,
    val wordLevel: Int,
    val definition: String,
    val up: Boolean,
    val notRelevantTags: List<String>,
    val firstCastAt: Instant,
    val lastChangedAt: Instant,
    val source: String,
)

/** A word's Leitner state (REVIEW-003). Due dates are local dates (REVIEW-007). */
@Entity(tableName = "review_states")
data class ReviewStateEntity(
    @PrimaryKey val wordId: String,
    val word: String,
    val pos: String,
    val wordLevel: Int,
    val definition: String,
    val box: Int,
    val dueDate: LocalDate,
    val enteredDate: LocalDate,
)

/** One review answer (REVIEW-004). Review answers live only here (REVIEW-004 invariant). */
@Entity(tableName = "review_answers", indices = [Index("wordId")])
data class ReviewAnswerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val wordId: String,
    val date: LocalDate,
    val answeredAt: Instant,
    val options: List<WordSnapshot>,
    val correctOption: Int,
    val chosenOption: Int?,
    val correct: Boolean,
    val boxBefore: Int,
    val boxAfter: Int,
    val dueAfter: LocalDate,
)

/** Sources of a level event (TODAY-010). */
object LevelEventSource {
    const val DAILY = "daily"
    const val PRACTICE = "practice"
    const val PLACEMENT = "placement"
    const val RETAKE = "retake"
    const val SKIPPED = "skipped"
    const val RESTORE = "restore"
}

/**
 * Every update of the level score or level (TODAY-010, PLACE-011, BACKUP-007). The word fields,
 * [outcome] and [expected] are null for placement, retake, skip and restore events. [knewIt] marks
 * a knew-it top-up (TODAY-015) and [weeklyLimitLifted] a move the knew-it streak lifted (TODAY-016);
 * both were added in database version 2.
 */
@Entity(tableName = "level_events", indices = [Index("at")])
data class LevelEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Instant,
    val date: LocalDate,
    val source: String,
    val wordId: String? = null,
    val word: String? = null,
    val pos: String? = null,
    val wordLevel: Int? = null,
    val definition: String? = null,
    val outcome: Int? = null,
    val expected: Double? = null,
    val scoreBefore: Double,
    val scoreAfter: Double,
    val levelBefore: Int,
    val levelAfter: Int,
    val heldByWeeklyLimit: Boolean = false,
    val knewIt: Boolean = false,
    val weeklyLimitLifted: Boolean = false,
)

/** Sources of a placement record (PLACE-013). */
object PlacementSource {
    const val PLACEMENT = "placement"
    const val SKIPPED = "skipped"
    const val RETAKE = "retake"
}

/** Which PLACE-009 rule gave the placed level (WHY-005). */
object PlacementRule {
    const val THRESHOLD = "threshold"
    const val FALLBACK = "fallback"
    const val SKIPPED = "skipped"
}

/** A placement test, completed or skipped (PLACE-010, PLACE-013). */
@Entity(tableName = "placements", indices = [Index("at")])
data class PlacementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Instant,
    val date: LocalDate,
    val source: String,
    val algorithmVersion: Int,
    val placedLevel: Int,
    val rule: String,
)

/** One question of a placement test (PLACE-013). [chosenOption] null means "I don't know". */
@Entity(
    tableName = "placement_questions",
    foreignKeys = [
        ForeignKey(
            entity = PlacementEntity::class,
            parentColumns = ["id"],
            childColumns = ["placementId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("placementId"), Index("wordId")],
)
data class PlacementQuestionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val placementId: Long,
    val number: Int,
    val wordId: String,
    val word: String,
    val pos: String,
    val wordLevel: Int,
    val definition: String,
    val askedLevel: Int,
    val options: List<WordSnapshot>,
    val correctOption: Int,
    val chosenOption: Int?,
    val correct: Boolean,
)

/**
 * A selection trace (SELECT-009): why a word was chosen. Kept forever (SELECT-010). [tagWeights]
 * are the weights in force for the draw, by tag id; [registers] each register tag's familiarity
 * (SELECT-011), empty for algorithm versions without it (before 3, and 4; added in database version 2).
 */
@Entity(
    tableName = "selection_traces",
    indices = [Index(value = ["date", "purpose"], unique = true)],
)
data class SelectionTraceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: LocalDate,
    val purpose: String,
    val at: Instant,
    val algorithmVersion: Int,
    val level: Int,
    val levelScore: Double,
    val targetLevel: Int,
    val rangeMin: Int,
    val rangeMax: Int,
    val poolSize: Int,
    val poolExhausted: Boolean,
    val seed: Long,
    val r: Double,
    val scoreSum: Double,
    val tagWeights: Map<String, Double>,
    val chosenWordId: String,
    val chosenWord: String,
    val chosenPos: String,
    val chosenLevel: Int,
    val chosenDefinition: String,
    val registers: List<RegisterUse> = emptyList(),
)

/**
 * One candidate row of a trace (SELECT-009): the ten highest-scoring pool words plus the chosen
 * word. [poolRank] is its 1-based place in the whole pool by score (ties by id). [registerOffset]
 * is its register offset (SELECT-012; added in database version 2).
 */
@Entity(
    tableName = "trace_candidates",
    foreignKeys = [
        ForeignKey(
            entity = SelectionTraceEntity::class,
            parentColumns = ["id"],
            childColumns = ["traceId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("traceId")],
)
data class TraceCandidateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val traceId: Long,
    val poolRank: Int,
    val wordId: String,
    val word: String,
    val pos: String,
    val wordLevel: Int,
    val definition: String,
    val levelFit: Double,
    val tags: List<TagWeightUse>,
    val tagFactor: Double,
    val noveltyFactor: Double,
    val score: Double,
    val probability: Double,
    val chosen: Boolean,
    val registerOffset: Int = 0,
)

// Derived values are extensions, not entity properties, so Room never tries to map them (as in
// the sibling apps).

/** PLACE-001, HOME-006. */
val ProfileEntity.onboardingComplete: Boolean get() = onboardingStep >= OnboardingStep.DONE

/** TODAY-001: answered once [WordRecordEntity.answeredAt] is set. */
val WordRecordEntity.answered: Boolean get() = answeredAt != null

/** TODAY-014: "I already knew this" was tapped. */
val WordRecordEntity.knewIt: Boolean get() = knewItAt != null

/**
 * TODAY-014: "I already knew this" may be offered: answered correctly, not yet marked, and its
 * answer's *p* stored (TODAY-015 needs it).
 */
val WordRecordEntity.knewItOffered: Boolean
    get() = answeredAt != null && correct == true && knewItAt == null && expected != null

/** TODAY-002: answered with "I don't know". */
val WordRecordEntity.answeredDontKnow: Boolean get() = answeredAt != null && chosenOption == null

val WordRecordEntity.isPractice: Boolean get() = kind == WordRecordKind.PRACTICE

val WordRecordEntity.snapshot: WordSnapshot get() = WordSnapshot(wordId, word, pos, wordLevel, definition)

val VoteEntity.snapshot: WordSnapshot get() = WordSnapshot(wordId, word, pos, wordLevel, definition)

val ReviewStateEntity.snapshot: WordSnapshot get() = WordSnapshot(wordId, word, pos, wordLevel, definition)

val PlacementQuestionEntity.snapshot: WordSnapshot get() = WordSnapshot(wordId, word, pos, wordLevel, definition)

val TraceCandidateEntity.snapshot: WordSnapshot get() = WordSnapshot(wordId, word, pos, wordLevel, definition)

val SelectionTraceEntity.chosenSnapshot: WordSnapshot
    get() = WordSnapshot(chosenWordId, chosenWord, chosenPos, chosenLevel, chosenDefinition)
