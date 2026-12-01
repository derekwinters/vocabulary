package com.derekwinters.vocabulary.ui.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.derekwinters.vocabulary.data.ReviewAnswerEntity
import com.derekwinters.vocabulary.data.ReviewStateEntity
import com.derekwinters.vocabulary.data.VocabularyRepository
import com.derekwinters.vocabulary.data.VoteEntity
import com.derekwinters.vocabulary.data.VoteSource
import com.derekwinters.vocabulary.data.WordRecordEntity
import com.derekwinters.vocabulary.data.snapshot
import com.derekwinters.vocabulary.today.ExampleRanking
import com.derekwinters.vocabulary.today.RankedExample
import com.derekwinters.vocabulary.words.LevelInfo
import com.derekwinters.vocabulary.words.Word
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * REVIEW-002: everything the word detail shows. [word] is the current word the record matches
 * (WORD-011), or null when it no longer matches, and only the snapshot is shown. [examples] are
 * ranked for the user's contexts (TODAY-005), [tagLabels] name tags by id.
 */
data class WordDetailState(
    val record: WordRecordEntity,
    val word: Word?,
    val levels: Map<Int, LevelInfo>,
    val tagLabels: Map<String, String>,
    val examples: List<RankedExample>,
    val reviewState: ReviewStateEntity?,
    val reviewAnswers: List<ReviewAnswerEntity>,
    val vote: VoteEntity?,
)

/** The lists the detail reads alongside the record. */
private data class Reference(
    val levels: Map<Int, LevelInfo>,
    val tagLabels: Map<String, String>,
    val contexts: List<String>,
)

/** REVIEW-002: the word detail of the history record [recordId]. */
@OptIn(ExperimentalCoroutinesApi::class)
class WordDetailViewModel(private val repository: VocabularyRepository, recordId: Long) : ViewModel() {

    private val reference = combine(repository.levels, repository.tags, repository.profile) { levels, tags, profile ->
        Reference(levels.associateBy { it.level }, tags.associate { it.id to it.label }, profile?.contexts.orEmpty())
    }

    /** Null while loading. */
    val state: StateFlow<WordDetailState?> =
        repository.observeRecord(recordId).filterNotNull().flatMapLatest { record ->
            val wordId = record.wordId
            combine(
                repository.observeReviewState(wordId),
                repository.observeReviewAnswers(wordId),
                repository.observeVote(wordId),
                reference,
            ) { reviewState, answers, vote, ref ->
                val word = repository.currentWord(record.snapshot)
                WordDetailState(
                    record = record,
                    word = word,
                    levels = ref.levels,
                    tagLabels = ref.tagLabels,
                    examples = word?.let { ExampleRanking.rank(it.examples, ref.contexts) }.orEmpty(),
                    reviewState = reviewState,
                    reviewAnswers = answers,
                    vote = vote,
                )
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(ReviewTabViewModel.STOP_TIMEOUT_MILLIS), null)

    /**
     * TAG-001: tapping the selected thumb clears the vote; tapping the other casts or replaces it.
     * A down vote cast here marks no tag as not relevant (TAG-002's sheet dismissed).
     */
    fun tapThumb(up: Boolean) {
        val shown = state.value ?: return
        val record = shown.record
        viewModelScope.launch {
            if (shown.vote?.up == up) {
                repository.clearVote(record.wordId)
            } else {
                repository.vote(record.snapshot, up = up, notRelevantTags = emptyList(), source = VoteSource.HISTORY)
            }
        }
    }
}
