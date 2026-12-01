package com.derekwinters.vocabulary.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.derekwinters.vocabulary.R
import com.derekwinters.vocabulary.rules.Rules

/** Test tags for the onboarding and placement screens. */
object PlacementTags {
    const val NEXT = "onboarding-next"
    const val START_TEST = "placement-start"
    const val SKIP = "placement-skip"
    const val DONT_KNOW = "placement-dont-know"
    const val CONTINUE = "placement-continue"
    const val SEE_EVERY_QUESTION = "placement-see-every-question"
    const val TURN_ON = "reminder-turn-on"
    const val NOT_NOW = "reminder-not-now"

    fun option(index: Int) = "placement-option-$index"

    fun context(tagId: String) = "context-$tagId"
}

/**
 * A full-window step: [content] scrolls (so text at 200% font scale is never clipped, HOME-007)
 * above [actions], which stay at the bottom. The window's system bars are left clear.
 */
@Composable
internal fun StepLayout(
    modifier: Modifier = Modifier,
    actions: @Composable ColumnScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp), content = actions)
    }
}

/** A step's title, read as a heading. */
@Composable
internal fun StepTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.headlineMedium,
        modifier = Modifier.semantics { heading() },
    )
}

/**
 * PLACE-001 step 3: "20 quick questions, about 3 minutes", "Start test", and (in onboarding only,
 * [showSkip]) "Skip — start at level 4" (PLACE-010).
 */
@Composable
fun PlacementIntroContent(
    showSkip: Boolean,
    enabled: Boolean,
    onStart: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    StepLayout(
        modifier = modifier,
        actions = {
            Button(onClick = onStart, enabled = enabled, modifier = Modifier.fillMaxWidth().testTag(PlacementTags.START_TEST)) {
                Text(stringResource(R.string.placement_start))
            }
            if (showSkip) {
                TextButton(onClick = onSkip, enabled = enabled, modifier = Modifier.fillMaxWidth().testTag(PlacementTags.SKIP)) {
                    Text(stringResource(R.string.placement_skip, Rules.SKIP_LEVEL))
                }
            }
        },
    ) {
        StepTitle(stringResource(R.string.placement_intro_title))
        Text(
            stringResource(R.string.placement_intro_body, Rules.PLACEMENT_QUESTIONS),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(stringResource(R.string.placement_intro_how), style = MaterialTheme.typography.bodyLarge)
    }
}

/**
 * PLACE-003, PLACE-008: one question: "Question n of 20" and a progress bar, the word and its part
 * of speech, the four definitions and "I don't know". No right/wrong feedback is ever shown.
 */
@Composable
fun PlacementQuestionContent(
    question: PlacementQuestionUi,
    enabled: Boolean,
    onAnswer: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    StepLayout(
        modifier = modifier,
        actions = {
            TextButton(
                onClick = { onAnswer(null) },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().testTag(PlacementTags.DONT_KNOW),
            ) {
                Text(stringResource(R.string.placement_dont_know))
            }
        },
    ) {
        Text(
            stringResource(R.string.placement_question_header, question.number, question.total),
            style = MaterialTheme.typography.titleMedium,
        )
        LinearProgressIndicator(
            progress = { (question.number - 1).toFloat() / question.total },
            modifier = Modifier.fillMaxWidth(),
        )
        Column(Modifier.padding(vertical = 8.dp)) {
            Text(
                question.word,
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.semantics { heading() },
            )
            Text(question.pos, style = MaterialTheme.typography.titleMedium, fontStyle = FontStyle.Italic)
        }
        Text(stringResource(R.string.placement_question_prompt), style = MaterialTheme.typography.bodyLarge)
        question.options.forEachIndexed { index, definition ->
            OutlinedButton(
                onClick = { onAnswer(index) },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().testTag(PlacementTags.option(index)),
            ) {
                Text(definition, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), textAlign = TextAlign.Start)
            }
        }
    }
}

/** PLACE-008: "Stop the test? Your answers will be discarded." */
@Composable
fun StopTestDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.placement_stop_title)) },
        text = { Text(stringResource(R.string.placement_stop_text)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.placement_stop_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.placement_stop_keep_going)) } },
    )
}

/**
 * PLACE-012, SETTINGS-004: the confirmation Settings shows before a retake. On confirm, Settings
 * navigates to [PlacementRoutes.RETAKE].
 */
@Composable
fun RetakePlacementDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.retake_confirm_title)) },
        text = { Text(stringResource(R.string.retake_confirm_text)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.retake_confirm_button)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}

/**
 * PLACE-009: "Level n" with its CEFR label and name, "Your daily words will be one level above
 * this.", the per-level table, "See every question" (WHY-005; left out while [onSeeEveryQuestion]
 * is null) and Continue.
 */
@Composable
fun PlacementResultContent(
    result: PlacementResultUi,
    enabled: Boolean,
    onSeeEveryQuestion: (() -> Unit)?,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    StepLayout(
        modifier = modifier,
        actions = {
            if (onSeeEveryQuestion != null) {
                TextButton(
                    onClick = onSeeEveryQuestion,
                    modifier = Modifier.fillMaxWidth().testTag(PlacementTags.SEE_EVERY_QUESTION),
                ) {
                    Text(stringResource(R.string.placement_see_every_question))
                }
            }
            Button(onClick = onContinue, enabled = enabled, modifier = Modifier.fillMaxWidth().testTag(PlacementTags.CONTINUE)) {
                Text(stringResource(R.string.placement_continue))
            }
        },
    ) {
        Text(stringResource(R.string.placement_result_title), style = MaterialTheme.typography.titleMedium)
        Column {
            Text(
                stringResource(R.string.placement_result_level, result.level),
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.semantics { heading() },
            )
            result.levelDescription?.let {
                Text(it, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
        Text(stringResource(R.string.placement_result_sentence), style = MaterialTheme.typography.bodyLarge)
        TallyTable(result)
    }
}

@Composable
private fun TallyTable(result: PlacementResultUi) {
    Column(Modifier.fillMaxWidth()) {
        TallyRow(
            stringResource(R.string.placement_table_level),
            stringResource(R.string.placement_table_asked),
            stringResource(R.string.placement_table_correct),
            stringResource(R.string.placement_table_accuracy),
            header = true,
        )
        HorizontalDivider()
        result.tallies.forEach { tally ->
            TallyRow(
                tally.level.toString(),
                tally.asked.toString(),
                tally.correct.toString(),
                stringResource(R.string.placement_table_percent, tally.percent),
                header = false,
            )
        }
    }
}

@Composable
private fun TallyRow(level: String, asked: String, correct: String, accuracy: String, header: Boolean) {
    val style = if (header) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyLarge
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(level, style = style, modifier = Modifier.weight(1f))
        Text(asked, style = style, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
        Text(correct, style = style, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
        Text(accuracy, style = style, modifier = Modifier.weight(1.2f), textAlign = TextAlign.End)
    }
}
