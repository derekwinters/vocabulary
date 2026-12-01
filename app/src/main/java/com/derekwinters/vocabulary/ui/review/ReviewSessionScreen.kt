package com.derekwinters.vocabulary.ui.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.derekwinters.vocabulary.R
import com.derekwinters.vocabulary.ui.TopTab

/** REVIEW-004: the review session, a full-window screen (HOME-004); [onClose] returns to the Review tab. */
@Composable
fun ReviewSessionRoute(onClose: () -> Unit) {
    val app = vocabularyApp()
    val viewModel = viewModel { ReviewSessionViewModel(app.repository) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    ReviewSessionContent(state, onAnswer = viewModel::answer, onNext = viewModel::next, onClose = onClose)
}

/** REVIEW-004: the session for [state] (null while loading). Stateless. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewSessionContent(
    state: ReviewSessionState?,
    onAnswer: (Int?) -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(TopTab.REVIEW.label) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.navigate_back))
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                state == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.questions.isEmpty() -> SessionEnd(stringResource(R.string.session_nothing_due), onClose)
                state.finished -> SessionEnd(stringResource(R.string.session_summary, state.right, state.asked), onClose)
                else -> SessionQuestion(state, onAnswer, onNext)
            }
        }
    }
}

@Composable
private fun SessionEnd(message: String, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            message,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag(SESSION_END_TAG),
        )
        Button(onClick = onClose, modifier = Modifier.padding(top = 24.dp)) {
            Text(stringResource(R.string.session_done))
        }
    }
}

/** PLACE-003: the word and four definitions plus "I don't know"; then the result and "Next". */
@Composable
private fun SessionQuestion(state: ReviewSessionState, onAnswer: (Int?) -> Unit, onNext: () -> Unit) {
    val question = state.current ?: return
    val quiz = question.quiz
    val feedback = state.feedback
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(R.string.session_progress, state.index + 1, state.questions.size),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(quiz.word.word, style = MaterialTheme.typography.headlineMedium)
        Text(quiz.word.pos, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        quiz.options.forEachIndexed { i, option ->
            val isRight = i == quiz.correctIndex
            val isChosen = feedback != null && feedback.chosenOption == i
            val marked = feedback != null && (isRight || isChosen)
            val description = when {
                feedback == null -> null
                isRight -> stringResource(R.string.session_option_right)
                isChosen -> stringResource(R.string.session_option_chosen)
                else -> null
            }
            val colors = when {
                feedback != null && isRight -> ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    disabledContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    disabledContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                isChosen -> ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    disabledContainerColor = MaterialTheme.colorScheme.errorContainer,
                    disabledContentColor = MaterialTheme.colorScheme.onErrorContainer,
                )
                else -> ButtonDefaults.outlinedButtonColors()
            }
            OutlinedButton(
                onClick = { onAnswer(i) },
                enabled = feedback == null,
                colors = colors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(optionTag(i))
                    .then(if (marked && description != null) Modifier.semantics { stateDescription = description } else Modifier),
            ) {
                Text(option.definition, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
            }
        }
        if (feedback == null) {
            TextButton(onClick = { onAnswer(null) }, modifier = Modifier.testTag(DONT_KNOW_TAG)) {
                Text(stringResource(R.string.quiz_dont_know))
            }
        } else {
            val result = when {
                feedback.outcome.correct -> HistoryResult.RIGHT
                feedback.chosenOption == null -> HistoryResult.DONT_KNOW
                else -> HistoryResult.WRONG
            }
            Text(
                stringResource(
                    when (result) {
                        HistoryResult.RIGHT -> R.string.review_result_right
                        HistoryResult.WRONG -> R.string.review_result_wrong
                        HistoryResult.DONT_KNOW -> R.string.review_result_dont_know
                    },
                ),
                style = MaterialTheme.typography.titleLarge,
                color = if (result == HistoryResult.RIGHT) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
            Text(
                stringResource(
                    R.string.session_moved,
                    feedback.outcome.boxAfter,
                    ReviewModels.mediumDate(feedback.outcome.dueAfter),
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = onNext, modifier = Modifier.fillMaxWidth().testTag(NEXT_TAG)) {
                Text(stringResource(R.string.session_next))
            }
        }
    }
}

const val SESSION_END_TAG = "review-session-end"
const val DONT_KNOW_TAG = "review-dont-know"
const val NEXT_TAG = "review-next"

fun optionTag(index: Int): String = "review-option-$index"
