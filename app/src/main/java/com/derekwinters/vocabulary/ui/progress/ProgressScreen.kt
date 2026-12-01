package com.derekwinters.vocabulary.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.derekwinters.vocabulary.R
import com.derekwinters.vocabulary.progress.AccuracyRow
import com.derekwinters.vocabulary.ui.TopTab
import com.derekwinters.vocabulary.ui.review.ReviewModels
import com.derekwinters.vocabulary.ui.review.levelLabel
import com.derekwinters.vocabulary.ui.review.vocabularyApp
import com.derekwinters.vocabulary.words.LevelInfo

/** PROG-001: the Progress tab, fed by [ProgressViewModel]; the chart's range is kept per tab. */
@Composable
fun ProgressTab() {
    val app = vocabularyApp()
    val viewModel = viewModel { ProgressViewModel(app.repository) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var range by rememberSaveable { mutableStateOf(ChartRange.DEFAULT) }
    ProgressContent(state, range, onRange = { range = it })
}

/**
 * PROG-001: from the top, the level card (PROG-002), the level chart (PROG-003), streak
 * (PROG-004), counts (PROG-005) and accuracy by level (PROG-006), for [state] (null while
 * loading). Stateless, so the store shots draw it from the showcase fixture (STORE-SHOT-003).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgressContent(state: ProgressTabState?, range: ChartRange, onRange: (ChartRange) -> Unit) {
    Scaffold(topBar = { TopAppBar(title = { Text(TopTab.PROGRESS.label) }) }) { padding ->
        if (state == null) {
            Box(Modifier.fillMaxSize().padding(padding))
        } else {
            Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                LevelCard(state)
                ChartCard(state, range, onRange)
                StreakCard(state)
                CountsCard(state)
                AccuracyCard(state)
            }
        }
    }
}

@Composable
private fun SectionCard(title: String?, tag: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth().testTag(tag)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (title != null) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            }
            content()
        }
    }
}

/** PROG-002: the level, the score to one decimal and, while the weekly limit holds, the next change. */
@Composable
private fun LevelCard(state: ProgressTabState) {
    val stats = state.stats
    SectionCard(title = null, tag = LEVEL_CARD_TAG) {
        Text(levelLabel(stats.level, state.levels), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.progress_score, stats.levelScore), style = MaterialTheme.typography.bodyLarge)
        stats.nextChangeDate?.let {
            Text(
                stringResource(R.string.progress_next_change, ReviewModels.mediumDate(it)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** PROG-003, PROG-007: the chart with "30 days / 90 days / All". */
@Composable
private fun ChartCard(state: ProgressTabState, range: ChartRange, onRange: (ChartRange) -> Unit) {
    val points = state.stats.levelPoints
    SectionCard(stringResource(R.string.progress_chart_title), CHART_CARD_TAG) {
        if (LevelChartModel.isStart(points)) {
            Text(levelLabel(points.last().level, state.levels), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(R.string.progress_chart_start),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            RangedChart(state, range, onRange)
        }
    }
}

@Composable
private fun RangedChart(state: ProgressTabState, range: ChartRange, onRange: (ChartRange) -> Unit) {
    val points = state.stats.levelPoints
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChartRange.entries.forEach { option ->
                FilterChip(
                    selected = option == range,
                    onClick = { onRange(option) },
                    label = { Text(rangeLabel(option)) },
                    modifier = Modifier.testTag(rangeTag(option)),
                )
            }
        }
        LevelChart(LevelChartModel.series(points, range, state.today))
        if (points.any { it.marked }) {
            Text(
                stringResource(R.string.progress_chart_legend),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun rangeLabel(range: ChartRange): String = stringResource(
    when (range) {
        ChartRange.DAYS_30 -> R.string.progress_range_30
        ChartRange.DAYS_90 -> R.string.progress_range_90
        ChartRange.ALL -> R.string.progress_range_all
    },
)

/** PROG-004: the current and the longest streak. */
@Composable
private fun StreakCard(state: ProgressTabState) {
    val stats = state.stats
    SectionCard(stringResource(R.string.progress_streak_title), STREAK_CARD_TAG) {
        Text(
            pluralStringResource(R.plurals.progress_days, stats.currentStreak, stats.currentStreak),
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            stringResource(
                R.string.progress_longest,
                pluralStringResource(R.plurals.progress_days, stats.longestStreak, stats.longestStreak),
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** PROG-005: words learned, mastered and due for review. */
@Composable
private fun CountsCard(state: ProgressTabState) {
    val stats = state.stats
    SectionCard(title = null, tag = COUNTS_CARD_TAG) {
        CountRow(stringResource(R.string.progress_words_learned), stats.wordsLearned)
        CountRow(stringResource(R.string.progress_mastered), stats.mastered)
        CountRow(stringResource(R.string.progress_due), stats.dueForReview)
    }
}

@Composable
private fun CountRow(label: String, value: Int) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Text(value.toString(), style = MaterialTheme.typography.titleMedium)
    }
}

/** PROG-006: a row per level with answers. */
@Composable
private fun AccuracyCard(state: ProgressTabState) {
    val rows = state.stats.accuracy
    SectionCard(stringResource(R.string.progress_accuracy_title), ACCURACY_CARD_TAG) {
        if (rows.isEmpty()) {
            Text(
                stringResource(R.string.progress_accuracy_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        rows.forEach { AccuracyLine(it, state.levels) }
    }
}

@Composable
private fun AccuracyLine(row: AccuracyRow, levels: Map<Int, LevelInfo>) {
    Column(Modifier.fillMaxWidth().testTag(accuracyRowTag(row.level)).semantics(mergeDescendants = true) {}) {
        Text(levelLabel(row.level, levels), style = MaterialTheme.typography.bodyLarge)
        Text(
            stringResource(R.string.progress_accuracy_row, row.correct, row.answered, row.percent),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

const val LEVEL_CARD_TAG = "progress-level"
const val CHART_CARD_TAG = "progress-chart"
const val STREAK_CARD_TAG = "progress-streak"
const val COUNTS_CARD_TAG = "progress-counts"
const val ACCURACY_CARD_TAG = "progress-accuracy"

fun rangeTag(range: ChartRange): String = "progress-range-${range.name}"

fun accuracyRowTag(level: Int): String = "progress-accuracy-$level"
