package com.derekwinters.vocabulary.ui.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.derekwinters.vocabulary.data.ReviewOutcome
import com.derekwinters.vocabulary.data.ReviewQuestion
import com.derekwinters.vocabulary.data.VocabularyRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** REVIEW-004: the answer to the shown question: the option chosen (null for "I don't know") and its outcome. */
data class ReviewFeedback(
    val chosenOption: Int?,
    val outcome: ReviewOutcome,
)

/**
 * REVIEW-004: a review session. [questions] are the due words, fixed when the session starts;
 * [index] is the shown one; [feedback] is set once it is answered, until "Next". [asked] and
 * [right] count the answers given, for "*n* of *m* right".
 */
data class ReviewSessionState(
    val questions: List<ReviewQuestion>,
    val index: Int = 0,
    val feedback: ReviewFeedback? = null,
    val asked: Int = 0,
    val right: Int = 0,
) {
    /** The shown question, or null once every due word was asked. */
    val current: ReviewQuestion? get() = questions.getOrNull(index)

    /** REVIEW-004: the session has ended; it shows "*n* of *m* right". */
    val finished: Boolean get() = index >= questions.size

    /** "Next" moves on to the following word, or to the end of the session. */
    fun next(): ReviewSessionState = if (feedback == null) this else copy(index = index + 1, feedback = null)
}

/**
 * REVIEW-004: runs a review session against the repository. Every answer goes through
 * [VocabularyRepository.answerReview], which writes only the review state and log (REVIEW-004
 * invariant: review never changes the level or tag weights).
 */
class ReviewSessionController(private val repository: VocabularyRepository) {

    /** The due words now, oldest due date first (REVIEW-004). */
    suspend fun start(): ReviewSessionState = ReviewSessionState(repository.dueReviews())

    /** Answers the shown word with [chosenOption] (null for "I don't know"); a shown answer is never answered twice. */
    suspend fun answer(state: ReviewSessionState, chosenOption: Int?): ReviewSessionState {
        val question = state.current ?: return state
        if (state.feedback != null) return state
        val outcome = repository.answerReview(question, chosenOption)
        return state.copy(
            feedback = ReviewFeedback(chosenOption, outcome),
            asked = state.asked + 1,
            right = state.right + if (outcome.correct) 1 else 0,
        )
    }
}

/** REVIEW-004: the review session screen's state holder. */
class ReviewSessionViewModel(repository: VocabularyRepository) : ViewModel() {
    private val controller = ReviewSessionController(repository)
    private val _state = MutableStateFlow<ReviewSessionState?>(null)
    private var answering = false

    /** Null while the due words load. */
    val state: StateFlow<ReviewSessionState?> = _state.asStateFlow()

    init {
        viewModelScope.launch { _state.value = controller.start() }
    }

    fun answer(chosenOption: Int?) {
        val shown = _state.value ?: return
        if (answering || shown.feedback != null || shown.current == null) return
        answering = true
        viewModelScope.launch {
            try {
                _state.value = controller.answer(shown, chosenOption)
            } finally {
                answering = false
            }
        }
    }

    fun next() {
        _state.value = _state.value?.next()
    }
}
