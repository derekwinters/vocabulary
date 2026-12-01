package com.derekwinters.vocabulary.ui.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.derekwinters.vocabulary.R
import com.derekwinters.vocabulary.rules.Rules
import com.derekwinters.vocabulary.ui.icons.VoteIcons

/**
 * REVIEW-002: the word detail, a full-window screen (HOME-004). [onOpenWhy] opens the record's
 * selection trace (WHY-002), or is null when the How it works trace screen is not in the app.
 */
@Composable
fun WordDetailRoute(recordId: Long, onBack: () -> Unit, onOpenWhy: ((traceId: Long) -> Unit)?) {
    val app = vocabularyApp()
    val viewModel = viewModel(key = "word-detail-$recordId") { WordDetailViewModel(app.repository, recordId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    WordDetailContent(state, onBack, onThumb = viewModel::tapThumb, onOpenWhy = onOpenWhy)
}

/** REVIEW-002: the detail for [state] (null while loading). Stateless. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WordDetailContent(
    state: WordDetailState?,
    onBack: () -> Unit,
    onThumb: (up: Boolean) -> Unit,
    onOpenWhy: ((traceId: Long) -> Unit)?,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state?.record?.word.orEmpty()) },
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
                    WordCard(state)
                    VoteRow(state, onThumb)
                    AnswerSection(state)
                    ReviewSection(state)
                    val traceId = state.record.traceId
                    if (onOpenWhy != null && traceId != null) {
                        TextButton(onClick = { onOpenWhy(traceId) }, modifier = Modifier.testTag(WHY_TAG)) {
                            Text(stringResource(R.string.card_why))
                        }
                    }
                }
            }
        }
    }
}

/**
 * TODAY-004 without "Practice another word", thumbs and "Why this word?" (drawn below it): the
 * word, IPA, part of speech, level, definition, other definitions, examples, usage tip and
 * synonyms. A word that no longer matches the list shows its snapshot only (REVIEW-002).
 */
@Composable
private fun WordCard(state: WordDetailState) {
    val record = state.record
    val word = state.word
    Card(Modifier.fillMaxWidth().testTag(WORD_CARD_TAG)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(word?.word ?: record.word, style = MaterialTheme.typography.headlineMedium)
            word?.ipa?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
            Text(word?.pos ?: record.pos, style = MaterialTheme.typography.titleSmall)
            Text(
                levelLabel(word?.level ?: record.wordLevel, state.levels),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(word?.definition ?: record.definition, style = MaterialTheme.typography.bodyLarge)
            if (word == null) return@Column
            if (word.otherDefinitions.isNotEmpty()) {
                SectionHeading(stringResource(R.string.card_also_means))
                word.otherDefinitions.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
            }
            state.examples.forEach { ranked ->
                Column {
                    Text("“${ranked.example.text}”", style = MaterialTheme.typography.bodyMedium)
                    if (ranked.matchedContexts.isNotEmpty()) {
                        Text(
                            ranked.matchedContexts.joinToString(" · ") { state.tagLabels[it] ?: it },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (word.usageTip.isNotBlank()) {
                SectionHeading(stringResource(R.string.card_use_it_today))
                Text(word.usageTip, style = MaterialTheme.typography.bodyMedium)
            }
            if (word.synonyms.isNotEmpty()) {
                Text(
                    stringResource(R.string.detail_synonyms, word.synonyms.joinToString(", ")),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

/** TAG-001: thumbs up and down; "Not for me: …" under a down vote that marked tags. */
@Composable
private fun VoteRow(state: WordDetailState, onThumb: (up: Boolean) -> Unit) {
    val vote = state.vote
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconToggleButton(
                checked = vote?.up == true,
                onCheckedChange = { onThumb(true) },
                modifier = Modifier.testTag(THUMB_UP_TAG),
            ) {
                Icon(
                    Icons.Filled.ThumbUp,
                    contentDescription = stringResource(R.string.review_vote_up),
                    tint = if (vote?.up == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                )
            }
            IconToggleButton(
                checked = vote?.up == false,
                onCheckedChange = { onThumb(false) },
                modifier = Modifier.testTag(THUMB_DOWN_TAG),
            ) {
                Icon(
                    VoteIcons.ThumbDownFilled,
                    contentDescription = stringResource(R.string.review_vote_down),
                    tint = if (vote?.up == false) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                )
            }
        }
        if (vote != null && !vote.up && vote.notRelevantTags.isNotEmpty()) {
            Text(
                stringResource(
                    R.string.detail_not_for_me,
                    vote.notRelevantTags.joinToString(", ") { state.tagLabels[it] ?: it },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** REVIEW-002: the date and the original answer; a wrong answer also shows the definition chosen. */
@Composable
private fun AnswerSection(state: WordDetailState) {
    val record = state.record
    val result = ReviewModels.result(record)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(R.string.detail_answered_on, ReviewModels.mediumDate(record.date), resultText(result)),
            style = MaterialTheme.typography.bodyLarge,
        )
        val chosen = record.chosenOption?.let { record.options.getOrNull(it) }
        if (result == HistoryResult.WRONG && chosen != null) {
            Text(
                stringResource(R.string.detail_you_chose, chosen.definition),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** REVIEW-002: the Leitner box and next due date, and every review answer with its date. */
@Composable
private fun ReviewSection(state: WordDetailState) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HorizontalDivider()
        SectionHeading(stringResource(R.string.detail_review_heading))
        val reviewState = state.reviewState
        Text(
            if (reviewState == null) {
                stringResource(R.string.detail_not_in_review)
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
private fun SectionHeading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun resultText(result: HistoryResult): String = stringResource(
    when (result) {
        HistoryResult.RIGHT -> R.string.review_result_right
        HistoryResult.WRONG -> R.string.review_result_wrong
        HistoryResult.DONT_KNOW -> R.string.review_result_dont_know
    },
)

const val WORD_CARD_TAG = "word-detail-card"
const val THUMB_UP_TAG = "word-detail-thumb-up"
const val THUMB_DOWN_TAG = "word-detail-thumb-down"
const val WHY_TAG = "word-detail-why"
