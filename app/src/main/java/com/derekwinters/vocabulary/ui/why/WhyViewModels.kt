package com.derekwinters.vocabulary.ui.why

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.derekwinters.vocabulary.data.LevelEventEntity
import com.derekwinters.vocabulary.data.PlacementEntity
import com.derekwinters.vocabulary.data.PlacementQuestionEntity
import com.derekwinters.vocabulary.data.SelectionTraceEntity
import com.derekwinters.vocabulary.data.TagWeightRow
import com.derekwinters.vocabulary.data.TraceCandidateEntity
import com.derekwinters.vocabulary.data.VocabularyRepository
import com.derekwinters.vocabulary.data.snapshot
import com.derekwinters.vocabulary.why.TagVoteRow
import com.derekwinters.vocabulary.why.TagVotes
import com.derekwinters.vocabulary.why.TraceLock
import com.derekwinters.vocabulary.why.VoteWithTags
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate

// WHY-007: every screen here is read-only. These ViewModels expose state only, never a method that
// changes data; WhyViewModelsTest checks that each has no public method but property getters.

private const val STOP_TIMEOUT_MILLIS = 5_000L

private fun <T> Flow<T>.stateInVm(vm: ViewModel, initial: T): StateFlow<T> =
    stateIn(vm.viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), initial)

/** WHY-003: one row of Word choices. A [locked] row's word is not shown (WHY-002 invariant). */
data class TraceRow(
    val traceId: Long,
    val date: LocalDate,
    val purpose: String,
    val word: String,
    val locked: Boolean,
)

/** WHY-003: every selection trace, newest first, each locked while its word is unanswered. */
class WordChoicesViewModel(repository: VocabularyRepository) : ViewModel() {
    val rows: StateFlow<List<TraceRow>?> =
        combine(repository.traces, repository.wordRecords) { traces, records ->
            val byTrace = records.filter { it.traceId != null }.associateBy { it.traceId }
            traces.map { t -> TraceRow(t.id, t.date, t.purpose, t.chosenWord, TraceLock.isLocked(byTrace[t.id])) }
        }.stateInVm(this, null)
}

/** WHY-003: what the trace screen shows. */
sealed interface TraceState {
    data object Loading : TraceState

    /** WHY-002 invariant: the word is unanswered, so the trace cannot be opened. */
    data object Locked : TraceState

    data object Missing : TraceState

    data class Shown(
        val trace: SelectionTraceEntity,
        val candidates: List<TraceCandidateEntity>,
        /** Tag id to label (WORD-003); an id no longer in the list shows as itself. */
        val tagLabels: Map<String, String>,
    ) : TraceState
}

/** WHY-003: one trace, unless its word is unanswered (WHY-002). */
class TraceViewModel(repository: VocabularyRepository, traceId: Long) : ViewModel() {
    val state: StateFlow<TraceState> =
        combine(repository.wordRecords, repository.tags) { records, tags ->
            val locked = TraceLock.isLocked(records.firstOrNull { it.traceId == traceId })
            // WHY-002 invariant: a locked trace is never even read.
            val trace = if (locked) null else repository.trace(traceId)
            val result: TraceState = when {
                locked -> TraceState.Locked
                trace == null -> TraceState.Missing
                else -> TraceState.Shown(trace, repository.traceCandidates(traceId), tags.associate { it.id to it.label })
            }
            result
        }.stateInVm(this, TraceState.Loading)
}

/** WHY-004: every tag's weight, and the time of the last reset (TAG-005). */
data class TagWeightsState(val rows: List<TagWeightRow>, val resetAt: Instant?)

class TagWeightsViewModel(repository: VocabularyRepository) : ViewModel() {
    val state: StateFlow<TagWeightsState?> =
        combine(repository.observeTagWeights(), repository.profile) { rows, profile ->
            TagWeightsState(rows, profile?.tagResetAt)
        }.stateInVm(this, null)
}

/** WHY-004: the votes behind one tag's weight. */
data class TagVotesState(val label: String, val rows: List<TagVoteRow>, val resetAt: Instant?)

class TagVotesViewModel(repository: VocabularyRepository, tagId: String) : ViewModel() {
    val state: StateFlow<TagVotesState?> =
        combine(repository.votes, repository.profile, repository.tags) { votes, profile, tags ->
            // WORD-011: an up vote counts for the tags of the word it matches now.
            val withTags = votes.map { VoteWithTags(it, repository.currentWord(it.snapshot)?.tags.orEmpty()) }
            TagVotesState(
                label = tags.firstOrNull { it.id == tagId }?.label ?: tagId,
                rows = TagVotes.forTag(tagId, withTags, profile?.tagResetAt),
                resetAt = profile?.tagResetAt,
            )
        }.stateInVm(this, null)
}

/** WHY-005: every level event, newest first. */
class LevelHistoryViewModel(repository: VocabularyRepository) : ViewModel() {
    val events: StateFlow<List<LevelEventEntity>?> = repository.levelEvents.stateInVm(this, null)
}

/** WHY-005: every placement record, newest first. */
class PlacementsViewModel(repository: VocabularyRepository) : ViewModel() {
    val placements: StateFlow<List<PlacementEntity>?> = repository.placements.stateInVm(this, null)
}

/** WHY-005: one placement record and its questions. */
data class PlacementDetail(val placement: PlacementEntity, val questions: List<PlacementQuestionEntity>)

class PlacementDetailViewModel(repository: VocabularyRepository, placementId: Long) : ViewModel() {
    val detail: StateFlow<PlacementDetail?> =
        repository.placements.map { list ->
            list.firstOrNull { it.id == placementId }?.let { PlacementDetail(it, repository.placementQuestions(placementId)) }
        }.stateInVm(this, null)
}
