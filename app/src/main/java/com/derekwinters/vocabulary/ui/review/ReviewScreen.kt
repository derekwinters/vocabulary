package com.derekwinters.vocabulary.ui.review

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.derekwinters.vocabulary.R
import com.derekwinters.vocabulary.data.HistoryItem
import com.derekwinters.vocabulary.data.VoteEntity
import com.derekwinters.vocabulary.data.isPractice
import com.derekwinters.vocabulary.ui.TopTab
import com.derekwinters.vocabulary.words.LevelInfo

/** REVIEW-001: the Review tab, fed by [ReviewTabViewModel]. */
@Composable
fun ReviewTab(onStartReview: () -> Unit, onOpenWord: (recordId: Long) -> Unit) {
    val app = vocabularyApp()
    val viewModel = viewModel { ReviewTabViewModel(app.repository, app.clock) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    ReviewContent(state, onStartReview, onOpenWord)
}

/**
 * REVIEW-001: the Review tab's content for [state] (null while loading): the review button, then
 * the history grouped by date, newest first. Stateless, so the store shots draw it from the
 * showcase fixture (STORE-SHOT-002).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewContent(state: ReviewTabState?, onStartReview: () -> Unit, onOpenWord: (recordId: Long) -> Unit) {
    Scaffold(topBar = { TopAppBar(title = { Text(TopTab.REVIEW.label) }) }) { padding ->
        if (state == null) {
            Box(Modifier.fillMaxSize().padding(padding))
        } else {
            HistoryList(state, padding, onStartReview, onOpenWord)
        }
    }
}

@Composable
private fun HistoryList(
    state: ReviewTabState,
    padding: PaddingValues,
    onStartReview: () -> Unit,
    onOpenWord: (recordId: Long) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize().padding(padding).testTag(HISTORY_LIST_TAG)) {
        item(key = "button") {
            ReviewButtonRow(state.button, onStartReview)
        }
        if (state.days.isEmpty()) {
            item(key = "empty") {
                Text(
                    stringResource(R.string.review_history_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
                )
            }
        }
        for (day in state.days) {
            item(key = "day-${day.date}") {
                Text(
                    ReviewModels.fullDate(day.date),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)
                        .semantics { heading() },
                )
            }
            items(day.items, key = { "record-${it.record.id}" }) { item ->
                HistoryRow(item, state.levels, onClick = { onOpenWord(item.record.id) })
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun ReviewButtonRow(button: ReviewButton, onStartReview: () -> Unit) {
    val label = when (button) {
        is ReviewButton.Due -> pluralStringResource(R.plurals.review_start, button.count, button.count)
        is ReviewButton.NothingDue -> button.next?.let {
            stringResource(R.string.review_nothing_due_next, ReviewModels.mediumDate(it))
        } ?: stringResource(R.string.review_nothing_due)
        ReviewButton.NothingYet -> stringResource(R.string.review_nothing_yet)
    }
    Button(
        onClick = onStartReview,
        enabled = button is ReviewButton.Due,
        modifier = Modifier.fillMaxWidth().padding(16.dp).testTag(REVIEW_BUTTON_TAG),
    ) {
        Text(label)
    }
}

/** REVIEW-001: one answered word: the word, its level, "Practice", the result and the vote. */
@Composable
private fun HistoryRow(item: HistoryItem, levels: Map<Int, LevelInfo>, onClick: () -> Unit) {
    val record = item.record
    val level = levelLabel(record.wordLevel, levels)
    val supporting = if (record.isPractice) "$level · ${stringResource(R.string.review_practice)}" else level
    ListItem(
        headlineContent = { Text(record.word) },
        supportingContent = { Text(supporting) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                VoteMark(item.vote)
                Spacer(Modifier.width(12.dp))
                ResultMark(ReviewModels.result(record))
            }
        },
        modifier = Modifier.clickable(onClick = onClick).testTag(historyRowTag(record.id)),
    )
}

/** WORD-012: "Level 6 · B2 · Advanced", or "Level 6" while the levels are not loaded. */
@Composable
internal fun levelLabel(level: Int, levels: Map<Int, LevelInfo>): String =
    levels[level]?.label ?: stringResource(R.string.level_number, level)

/** REVIEW-001: ✓ right, ✗ wrong, ? "I don't know", each with its spoken label. */
@Composable
internal fun ResultMark(result: HistoryResult) {
    val (symbol, description) = when (result) {
        HistoryResult.RIGHT -> "✓" to stringResource(R.string.review_result_right)
        HistoryResult.WRONG -> "✗" to stringResource(R.string.review_result_wrong)
        HistoryResult.DONT_KNOW -> "?" to stringResource(R.string.review_result_dont_know)
    }
    val color = when (result) {
        HistoryResult.RIGHT -> MaterialTheme.colorScheme.primary
        HistoryResult.WRONG -> MaterialTheme.colorScheme.error
        HistoryResult.DONT_KNOW -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        symbol,
        style = MaterialTheme.typography.titleLarge,
        color = color,
        modifier = Modifier.semantics { contentDescription = description },
    )
}

/** REVIEW-001: the current vote, or nothing when there is none. */
@Composable
private fun VoteMark(vote: VoteEntity?) {
    if (vote == null) return
    Icon(
        Icons.Filled.ThumbUp,
        contentDescription = stringResource(if (vote.up) R.string.vote_up else R.string.vote_down),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        // Thumbs down is thumbs up turned half a circle, as the vote row draws it (TAG-001).
        modifier = Modifier.size(20.dp).rotate(if (vote.up) 0f else 180f),
    )
}

const val HISTORY_LIST_TAG = "review-history"
const val REVIEW_BUTTON_TAG = "review-start"

fun historyRowTag(recordId: Long): String = "history-row-$recordId"
