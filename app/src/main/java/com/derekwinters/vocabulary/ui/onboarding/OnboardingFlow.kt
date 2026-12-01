package com.derekwinters.vocabulary.ui.onboarding

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.derekwinters.vocabulary.R
import com.derekwinters.vocabulary.ui.NavMotion
import com.derekwinters.vocabulary.words.TagInfo
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * PLACE-001: onboarding, one full-window step at a time, moving between steps with shared axis X
 * (HOME-006, from [NavMotion]); Back moves to the previous step, and on Welcome leaves the app.
 * [onSeeEveryQuestion] opens a placement record (WHY-005), or is null while that screen does not
 * exist.
 */
@Composable
fun OnboardingFlow(
    onSeeEveryQuestion: ((placementId: Long) -> Unit)?,
    viewModel: OnboardingViewModel = viewModel(factory = OnboardingViewModel.factory(LocalContext.current.vocabularyRepository)),
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val screen = ui.screen
    val slide = with(LocalDensity.current) { NavMotion.SLIDE.roundToPx() }

    // PLACE-001: Back on Welcome is left to the system, which leaves the app.
    BackHandler(enabled = screen != null && screen != OnboardingScreen.WELCOME) {
        viewModel.act { back() }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
        AnimatedContent(
            targetState = ui,
            contentKey = { it.screen },
            transitionSpec = {
                val from = initialState.screen
                val to = targetState.screen
                if (from == null || to == null) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    val motion = if (to.ordinal > from.ordinal) NavMotion.SHARED_AXIS_FORWARD else NavMotion.SHARED_AXIS_BACK
                    motion.enter(slide) togetherWith motion.exit(slide)
                }
            },
            label = "onboarding",
        ) { state ->
            OnboardingStepContent(state, viewModel, onSeeEveryQuestion)
        }
    }

    if (ui.confirmingStop) {
        StopTestDialog(
            onConfirm = { viewModel.act { confirmStop() } },
            onDismiss = { viewModel.controller.cancelStop() },
        )
    }
}

@Composable
private fun OnboardingStepContent(
    ui: OnboardingUi,
    viewModel: OnboardingViewModel,
    onSeeEveryQuestion: ((Long) -> Unit)?,
) {
    val enabled = !ui.busy
    when (ui.screen) {
        null -> Box(Modifier.fillMaxSize())
        OnboardingScreen.WELCOME -> WelcomeContent(enabled) { viewModel.act { next() } }
        OnboardingScreen.CONTEXTS -> StepLayout(
            actions = { NextButton(enabled) { viewModel.act { next() } } },
        ) {
            StepTitle(stringResource(R.string.onboarding_contexts_title))
            Text(stringResource(R.string.onboarding_contexts_body), style = MaterialTheme.typography.bodyLarge)
            ContextChips(ui.topics, ui.contexts) { id -> viewModel.act { toggleContext(id) } }
        }
        OnboardingScreen.PLACEMENT_INTRO -> PlacementIntroContent(
            showSkip = true,
            enabled = enabled,
            onStart = { viewModel.act { startTest() } },
            onSkip = { viewModel.act { skip() } },
        )
        OnboardingScreen.PLACEMENT_TEST -> ui.question?.let { question ->
            PlacementQuestionContent(question, enabled = enabled && !ui.confirmingStop, onAnswer = { viewModel.act { answer(it) } })
        }
        OnboardingScreen.PLACEMENT_RESULT -> ui.result?.let { result ->
            PlacementResultContent(
                result = result,
                enabled = enabled,
                onSeeEveryQuestion = onSeeEveryQuestion?.let { open -> { open(result.placementId) } },
                onContinue = { viewModel.act { continueFromResult() } },
            )
        }
        OnboardingScreen.REMINDER -> ReminderContent(ui, enabled, viewModel)
    }
}

@Composable
private fun NextButton(enabled: Boolean, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().testTag(PlacementTags.NEXT)) {
        Text(stringResource(R.string.onboarding_next))
    }
}

/** PLACE-001 step 1. */
@Composable
private fun WelcomeContent(enabled: Boolean, onNext: () -> Unit) {
    StepLayout(actions = { NextButton(enabled, onNext) }) {
        StepTitle(stringResource(R.string.app_name))
        Text(stringResource(R.string.onboarding_welcome_body), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.onboarding_welcome_privacy), style = MaterialTheme.typography.bodyLarge)
    }
}

/**
 * PLACE-002, SETTINGS-003: every topic tag as a multi-select chip, in the order given ([topics] is
 * in label order). Settings' Daily contexts screen shows the same chips.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ContextChips(
    topics: List<TagInfo>,
    selected: Set<String>,
    modifier: Modifier = Modifier,
    onToggle: (String) -> Unit,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        topics.forEach { tag ->
            FilterChip(
                selected = tag.id in selected,
                onClick = { onToggle(tag.id) },
                label = { Text(tag.label) },
                modifier = Modifier.testTag(PlacementTags.context(tag.id)),
            )
        }
    }
}

/**
 * NOTIF-002: "Get a reminder for your daily word", the time (changeable with the Material 3 time
 * picker, SETTINGS-005), "Turn on" and "Not now". "Turn on" enables the reminder and then, on
 * Android 13+, asks for POST_NOTIFICATIONS; onboarding completes whatever the answer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderContent(ui: OnboardingUi, enabled: Boolean, viewModel: OnboardingViewModel) {
    val context = LocalContext.current
    val is24Hour = android.text.format.DateFormat.is24HourFormat(context)
    var picking by rememberSaveable { mutableStateOf(false) }
    val time = LocalTime.of(ui.reminderMinuteOfDay / 60, ui.reminderMinuteOfDay % 60)
    val timeText = formatTime(time, is24Hour)
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // NOTIF-009: the reminder stays enabled whatever the answer.
        viewModel.act { finish() }
    }

    StepLayout(
        actions = {
            Button(
                onClick = {
                    viewModel.act {
                        turnOnReminder()
                        if (needsNotificationPermission(context)) {
                            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            finish()
                        }
                    }
                },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().testTag(PlacementTags.TURN_ON),
            ) {
                Text(stringResource(R.string.reminder_turn_on))
            }
            TextButton(
                onClick = { viewModel.act { finish() } },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().testTag(PlacementTags.NOT_NOW),
            ) {
                Text(stringResource(R.string.reminder_not_now))
            }
        },
    ) {
        StepTitle(stringResource(R.string.reminder_title))
        Text(stringResource(R.string.reminder_body), style = MaterialTheme.typography.bodyLarge)
        val changeTime = stringResource(R.string.reminder_change_time, timeText)
        OutlinedButton(
            onClick = { picking = true },
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = changeTime },
        ) {
            Text(timeText, style = MaterialTheme.typography.headlineSmall)
        }
    }

    if (picking) {
        val state = rememberTimePickerState(
            initialHour = time.hour,
            initialMinute = time.minute,
            is24Hour = is24Hour,
        )
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text(stringResource(R.string.reminder_time_label)) },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.controller.setReminderTime(state.hour * 60 + state.minute)
                    picking = false
                }) { Text(stringResource(R.string.dialog_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { picking = false }) { Text(stringResource(R.string.dialog_cancel)) }
            },
        )
    }
}

/** NOTIF-002: POST_NOTIFICATIONS is a runtime permission from Android 13. */
private fun needsNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

/** SETTINGS-005, SETTINGS-008: a time of day in the device's locale and 12/24-hour format. */
internal fun formatTime(time: LocalTime, is24Hour: Boolean, locale: Locale = Locale.getDefault()): String {
    val skeleton = if (is24Hour) "Hm" else "hm"
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton)
    return DateTimeFormatter.ofPattern(pattern, locale).format(time)
}
