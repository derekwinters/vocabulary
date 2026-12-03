package com.derekwinters.vocabulary.backup

import com.derekwinters.vocabulary.selection.RegisterUse
import com.derekwinters.vocabulary.selection.TagWeightUse
import kotlinx.serialization.Serializable

// The backup file, BACKUP-001 (docs/spec/backup.md). Property order is the order fields are
// written. Dates, times and date-times are kept as the text the file holds and checked by
// [BackupValidator], so a file read and written again says exactly what it said (BACKUP-009).
// Nullable fields default to null and are left out when null; anything the file has that is not
// declared here is ignored, at every level (BACKUP-002).

/** BACKUP-001: one backup file. [traces] is null when the reasoning was left out (BACKUP-004). */
@Serializable
data class BackupFile(
    val format: String,
    val formatVersion: Int,
    val exportedAt: String,
    val appVersion: String,
    val datasetVersion: String,
    val installId: String,
    val createdAt: String,
    val settings: BackupSettings,
    val level: BackupLevel,
    val levelEvents: List<BackupLevelEvent>,
    val placements: List<BackupPlacement>,
    val days: List<BackupDay>,
    val practice: List<BackupPractice>,
    val votes: List<BackupVote>,
    val review: List<BackupReview>,
    val traces: List<BackupTrace>? = null,
)

/**
 * BACKUP-001: a reference to a word, its id plus its snapshot (WORD-010). A file must give [id]
 * or [word] (BACKUP-005); the other is filled in at restore (BACKUP-007).
 */
@Serializable
data class BackupWordRef(
    val id: String? = null,
    val word: String? = null,
    val pos: String,
    val level: Int,
    val definition: String,
)

/** SETTINGS-001, NOTIF-002, NOTIF-003, PLACE-001, PLACE-002, TAG-005. [reminderTime] is `HH:mm`. */
@Serializable
data class BackupSettings(
    val reminderEnabled: Boolean,
    val reminderTime: String,
    val contexts: List<String>,
    val onboardingDone: Boolean,
    val tagResetAt: String? = null,
)

/** TODAY-008, TODAY-009: *L*, *s* and the last adaptive change. */
@Serializable
data class BackupLevel(
    val level: Int,
    val score: Double,
    val lastChangeDate: String? = null,
)

/** TODAY-010; [knewIt] and [weeklyLimitLifted] default to false in an older file (BACKUP-011). */
@Serializable
data class BackupLevelEvent(
    val at: String,
    val date: String,
    val source: String,
    val word: BackupWordRef? = null,
    val outcome: Int? = null,
    val expected: Double? = null,
    val scoreBefore: Double,
    val scoreAfter: Double,
    val levelBefore: Int,
    val levelAfter: Int,
    val heldByWeeklyLimit: Boolean,
    val knewIt: Boolean = false,
    val weeklyLimitLifted: Boolean = false,
)

/** PLACE-013. */
@Serializable
data class BackupPlacement(
    val at: String,
    val date: String,
    val source: String,
    val algorithmVersion: Int,
    val placedLevel: Int,
    val rule: String,
    val questions: List<BackupPlacementQuestion>,
)

/** PLACE-013: [chosenOption] null is "I don't know". */
@Serializable
data class BackupPlacementQuestion(
    val number: Int,
    val word: BackupWordRef,
    val askedLevel: Int,
    val options: List<BackupWordRef>,
    val correctOption: Int,
    val chosenOption: Int? = null,
    val correct: Boolean,
)

/**
 * SELECT-008, TODAY-002: a word of the day. Answered when [answeredAt] is set. [expected] is the
 * answer's *p* (TODAY-008) and [knewItAt] when it was marked known (TODAY-014); both absent in an
 * older file (BACKUP-011).
 */
@Serializable
data class BackupDay(
    val date: String,
    val word: BackupWordRef,
    val options: List<BackupWordRef>,
    val correctOption: Int,
    val chosenAt: String,
    val answeredAt: String? = null,
    val chosenOption: Int? = null,
    val correct: Boolean? = null,
    val expected: Double? = null,
    val knewItAt: String? = null,
)

/** TODAY-012: a practice word, [purpose] `practice-<n>`. */
@Serializable
data class BackupPractice(
    val date: String,
    val purpose: String,
    val word: BackupWordRef,
    val options: List<BackupWordRef>,
    val correctOption: Int,
    val chosenAt: String,
    val answeredAt: String? = null,
    val chosenOption: Int? = null,
    val correct: Boolean? = null,
    val expected: Double? = null,
    val knewItAt: String? = null,
)

/** TAG-004. */
@Serializable
data class BackupVote(
    val word: BackupWordRef,
    val up: Boolean,
    val notRelevantTags: List<String>,
    val firstCastAt: String,
    val lastChangedAt: String,
    val source: String,
)

/** REVIEW-003: a word's Leitner state, with its answers (REVIEW-004). */
@Serializable
data class BackupReview(
    val word: BackupWordRef,
    val box: Int,
    val dueDate: String,
    val enteredDate: String,
    val answers: List<BackupReviewAnswer>,
)

/** REVIEW-004. */
@Serializable
data class BackupReviewAnswer(
    val date: String,
    val answeredAt: String,
    val options: List<BackupWordRef>,
    val correctOption: Int,
    val chosenOption: Int? = null,
    val correct: Boolean,
    val boxBefore: Int,
    val boxAfter: Int,
    val dueAfter: String,
)

/**
 * SELECT-009: a selection trace; linked to its word by [date] and [purpose]. [registers] is empty
 * in an older file or trace (SELECT-011, BACKUP-011).
 */
@Serializable
data class BackupTrace(
    val date: String,
    val purpose: String,
    val at: String,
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
    val chosen: BackupWordRef,
    val candidates: List<BackupCandidate>,
    val registers: List<RegisterUse> = emptyList(),
)

/** SELECT-009: one candidate row of a trace; [registerOffset] is 0 in an older file (BACKUP-011). */
@Serializable
data class BackupCandidate(
    val poolRank: Int,
    val word: BackupWordRef,
    val levelFit: Double,
    val tags: List<TagWeightUse>,
    val tagFactor: Double,
    val noveltyFactor: Double,
    val score: Double,
    val probability: Double,
    val chosen: Boolean,
    val registerOffset: Int = 0,
)
