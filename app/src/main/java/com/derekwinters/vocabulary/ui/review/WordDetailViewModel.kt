package com.derekwinters.vocabulary.ui.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.derekwinters.vocabulary.data.ReviewAnswerEntity
import com.derekwinters.vocabulary.data.ReviewStateEntity
import com.derekwinters.vocabulary.data.VocabularyRepository
import com.derekwinters.vocabulary.today.WordCardUi
import com.derekwinters.vocabulary.today.WordUiState
import com.derekwinters.vocabulary.today.observeWordState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

/**
 * REVIEW-002: everything the word detail shows: the revealed card Today and practice show
 * (TODAY-003, TODAY-004; snapshot only for a word that no longer matches the list, WORD-011),
 * the record's [date], and the word's Leitner state and review answers.
 */
data class WordDetailState(
    val date: LocalDate,
    val card: WordCardUi,
    val reviewState: ReviewStateEntity?,
    val reviewAnswers: List<ReviewAnswerEntity>,
)

/** REVIEW-002: the word detail of the history record [recordId]. */
@OptIn(ExperimentalCoroutinesApi::class)
class WordDetailViewModel(repository: VocabularyRepository, recordId: Long) : ViewModel() {

    /** Null while loading. History records are answered, so the card is always revealed. */
    val state: StateFlow<WordDetailState?> =
        repository.observeWordState(repository.observeRecord(recordId))
            .filterIsInstance<WordUiState.Revealed>()
            .flatMapLatest { revealed ->
                val wordId = revealed.card.snapshot.id
                combine(repository.observeReviewState(wordId), repository.observeReviewAnswers(wordId)) { reviewState, answers ->
                    WordDetailState(revealed.date, revealed.card, reviewState, answers)
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(ReviewTabViewModel.STOP_TIMEOUT_MILLIS), null)
}
