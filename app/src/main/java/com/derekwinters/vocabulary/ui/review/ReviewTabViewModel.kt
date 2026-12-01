package com.derekwinters.vocabulary.ui.review

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.derekwinters.vocabulary.VocabularyApp
import com.derekwinters.vocabulary.data.VocabularyRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Clock

/** The app object, which holds the repository and the app clock (CORE-CLOCK-001). */
@Composable
internal fun vocabularyApp(): VocabularyApp = LocalContext.current.applicationContext as VocabularyApp

/**
 * REVIEW-001, REVIEW-005: the due count and next due date, recomputed when the date changes
 * (read from the app clock) and whenever the review states change.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun reviewSummaries(repository: VocabularyRepository, clock: Clock) =
    ReviewModels.currentDates(clock).flatMapLatest { repository.observeReviewSummary(it) }

/** REVIEW-001: the Review tab's state, null until first loaded. */
class ReviewTabViewModel(repository: VocabularyRepository, clock: Clock) : ViewModel() {
    val state: StateFlow<ReviewTabState?> =
        combine(repository.history, reviewSummaries(repository, clock), repository.levels) { history, summary, levels ->
            ReviewTabState(
                button = ReviewModels.button(summary),
                days = ReviewModels.groupByDate(history),
                levels = levels.associateBy { it.level },
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

/** REVIEW-005: the due count for the Review bar item's badge, 0 until known. */
@Composable
fun rememberReviewDueCount(): Int {
    val app = vocabularyApp()
    val counts: Flow<Int> = remember(app) { reviewSummaries(app.repository, app.clock).map { it.dueCount } }
    val count by counts.collectAsStateWithLifecycle(initialValue = 0)
    return count
}
