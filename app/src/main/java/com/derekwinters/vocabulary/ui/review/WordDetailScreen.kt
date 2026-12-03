package com.derekwinters.vocabulary.ui.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.derekwinters.vocabulary.R
import com.derekwinters.vocabulary.data.VoteSource
import com.derekwinters.vocabulary.rules.Rules
import com.derekwinters.vocabulary.steering.WordVoteRow
import com.derekwinters.vocabulary.today.KnewItUi
import com.derekwinters.vocabulary.today.WordCard
import com.derekwinters.vocabulary.words.WordSnapshot

/** TAG-004: where a vote cast on the word detail is recorded as cast. */
const val DETAIL_VOTE_SOURCE = VoteSource.HISTORY

/**
 * REVIEW-002: the word detail, a full-window screen (HOME-004). [onWhy] opens the record's
 * selection trace (WHY-002) the way Today does.
 */
@Composable
fun WordDetailRoute(recordId: Long, onBack: () -> Unit, onWhy: (traceId: Long) -> Unit) {
    val app = vocabularyApp()
    val viewModel = viewModel(key = "word-detail-$recordId") { WordDetailViewModel(app.repository, recordId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    WordDetailContent(
        state,
        onBack = onBack,
        onWhy = onWhy,
        voteRow = { snapshot -> WordVoteRow(snapshot, source = DETAIL_VOTE_SOURCE) },
    )
}

/**
 * REVIEW-002: the detail for [state] (null while loading): the date, the shared revealed card
 * (TODAY-003, TODAY-004) with [voteRow] in its vote slot (TAG-001, TAG-002), then the Leitner box,
 * next due date and review answers. Stateless.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WordDetailContent(
    state: WordDetailState?,
    onBack: () -> Unit,
    onWhy: (traceId: Long) -> Unit,
    voteRow: @Composable (WordSnapshot) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state?.card?.word.orEmpty()) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.navigate_back))
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (state == null) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        stringResource(R.string.detail_answered, ReviewModels.mediumDate(state.date)),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag(DETAIL_DATE_TAG),
                    )
                    WordCard(state.card, onWhy = onWhy, voteRow = { voteRow(state.card.snapshot) })
                    ReviewSection(state)
                }
            }
        }
    }
}

/** REVIEW-002: the Leitner box and next due date, and every review answer with its date. */
@Composable
private fun ReviewSection(state: WordDetailState) {
    Column(Modifier.testTag(DETAIL_REVIEW_TAG), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HorizontalDivider()
        Text(
            stringResource(R.string.detail_review_heading),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() },
        )
        val reviewState = state.reviewState
        Text(
            if (reviewState == null) {
                // REVIEW-008: a word marked known skipped review.
                if (state.card.knewIt == KnewItUi.KNOWN) {
                    stringResource(R.string.detail_skipped_review)
                } else {
                    stringResource(R.string.detail_not_in_review)
                }
            } else {
                stringResource(
                    R.string.detail_box,
                    reviewState.box,
                    Rules.LEITNER_LAST_BOX,
                    ReviewModels.mediumDate(reviewState.dueDate),
                )
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        if (state.reviewAnswers.isEmpty()) {
            Text(
                stringResource(R.string.detail_no_reviews),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        state.reviewAnswers.forEach { answer ->
            val result = when {
                answer.correct -> HistoryResult.RIGHT
                answer.chosenOption == null -> HistoryResult.DONT_KNOW
                else -> HistoryResult.WRONG
            }
            Text(
                stringResource(R.string.detail_review_answer, ReviewModels.mediumDate(answer.date), resultText(result)),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun resultText(result: HistoryResult): String = stringResource(
    when (result) {
        HistoryResult.RIGHT -> R.string.review_result_right
        HistoryResult.WRONG -> R.string.review_result_wrong
        HistoryResult.DONT_KNOW -> R.string.review_result_dont_know
    },
)

const val DETAIL_DATE_TAG = "word-detail-date"
const val DETAIL_REVIEW_TAG = "word-detail-review"
