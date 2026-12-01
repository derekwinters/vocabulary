package com.derekwinters.vocabulary.ui.settings

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.derekwinters.vocabulary.data.VocabularyRepository
import com.derekwinters.vocabulary.ui.TopTab
import com.derekwinters.vocabulary.ui.backup.BackupRoutes
import com.derekwinters.vocabulary.ui.why.WhyRoutes
import java.time.Clock
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** SETTINGS-001: the items, in order. [key] names each one's test tag. */
enum class SettingsItem(val key: String, val title: String) {
    REMINDER("reminder", "Daily reminder"),
    REMINDER_TIME("reminder-time", "Reminder time"),
    NOTIFICATIONS_BLOCKED("notifications-blocked", "Notifications are blocked for this app"),
    CONTEXTS("contexts", "Daily contexts"),
    RETAKE("retake", "Retake placement test"),
    RESET_TAGS("reset-tags", "Reset tag preferences"),
    BACKUP("backup", "Back up to a file"),
    RESTORE("restore", "Restore from a file"),
    HOW_IT_WORKS("how-it-works", "How it works"),
    ABOUT("about", "About and licences"),
    ;

    val testTag: String get() = "settings-item-$key"
}

/** SETTINGS-004, PLACE-012: the retake confirm. */
const val RETAKE_CONFIRM_TEXT =
    "Retake the placement test? Your level will be replaced by the new result. Your history, votes and review are kept."

/** SETTINGS-004, TAG-005: the reset confirm. */
const val RESET_TAGS_CONFIRM_TEXT =
    "Reset all tag preferences? Every tag goes back to equal weight. Your votes stay in history."

/** NOTIF-009: the blocked row's button. */
const val OPEN_SETTINGS_LABEL = "Open settings"

/** Identifies the reminder time picker dialog in tests. */
const val TIME_PICKER_TAG = "settings-time-picker"

/** SETTINGS-001: what each item's subtitle shows, already formatted (SETTINGS-008). */
data class SettingsUiState(
    val reminderEnabled: Boolean,
    val reminderTime: String,
    val notificationsBlocked: Boolean,
    val contexts: String,
    val level: String,
    val tagReset: String,
    val versionName: String,
)

/** The Settings tab's actions; each defaults to doing nothing. */
data class SettingsActions(
    val onReminderChange: (Boolean) -> Unit = {},
    val onReminderTimeClick: () -> Unit = {},
    val onOpenNotificationSettings: () -> Unit = {},
    val onRetakeClick: () -> Unit = {},
    val onResetTagsClick: () -> Unit = {},
    /** Opens a full-window screen by route. */
    val onOpen: (String) -> Unit = {},
)

/**
 * SETTINGS-001: the Settings tab's sections and items, in order, each with its current value as
 * subtitle. Stateless: the store shot draws it from the showcase fixture.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsContent(state: SettingsUiState, actions: SettingsActions = SettingsActions()) {
    Scaffold(topBar = { TopAppBar(title = { Text(TopTab.SETTINGS.label) }) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            SectionHeader("Reminder")
            ListItem(
                headlineContent = { Text(SettingsItem.REMINDER.title) },
                supportingContent = { Text(if (state.reminderEnabled) "On" else "Off") },
                trailingContent = { Switch(checked = state.reminderEnabled, onCheckedChange = null) },
                modifier = Modifier
                    .toggleable(value = state.reminderEnabled, role = Role.Switch, onValueChange = actions.onReminderChange)
                    .testTag(SettingsItem.REMINDER.testTag),
            )
            // SETTINGS-001: shown, and so enabled, only while the reminder is on.
            if (state.reminderEnabled) {
                Item(SettingsItem.REMINDER_TIME, state.reminderTime, actions.onReminderTimeClick)
                if (state.notificationsBlocked) BlockedRow(actions.onOpenNotificationSettings)
            }

            SectionHeader("Learning")
            Item(SettingsItem.CONTEXTS, state.contexts) { actions.onOpen(SettingsRoutes.CONTEXTS) }
            Item(SettingsItem.RETAKE, state.level, actions.onRetakeClick)
            Item(SettingsItem.RESET_TAGS, state.tagReset, actions.onResetTagsClick)

            SectionHeader("Your data")
            Item(SettingsItem.BACKUP, "Save everything to a file you choose") { actions.onOpen(BackupRoutes.EXPORT) }
            Item(SettingsItem.RESTORE, "Replace this phone's data with a backup") { actions.onOpen(BackupRoutes.RESTORE) }

            SectionHeader("Advanced")
            Item(SettingsItem.HOW_IT_WORKS, "See why each word was chosen") { actions.onOpen(WhyRoutes.HOME) }

            SectionHeader("About")
            Item(SettingsItem.ABOUT, "Version ${state.versionName}") { actions.onOpen(SettingsRoutes.ABOUT) }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    HorizontalDivider(Modifier.padding(top = 8.dp))
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun Item(item: SettingsItem, subtitle: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(item.title) },
        supportingContent = { Text(subtitle) },
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag(item.testTag),
    )
}

/** NOTIF-009: under the reminder while notifications are blocked. */
@Composable
private fun BlockedRow(onOpenSettings: () -> Unit) {
    ListItem(
        headlineContent = { Text(SettingsItem.NOTIFICATIONS_BLOCKED.title) },
        trailingContent = { TextButton(onClick = onOpenSettings) { Text(OPEN_SETTINGS_LABEL) } },
        colors = ListItemDefaults.colors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            headlineColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
        modifier = Modifier.testTag(SettingsItem.NOTIFICATIONS_BLOCKED.testTag),
    )
}

/** SETTINGS-008: a date in the device's locale format. */
internal fun localizedDate(): DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

/** SETTINGS-001: [data] as the subtitles show it. */
internal fun settingsUiState(
    context: Context,
    data: SettingsData,
    clock: Clock,
    notificationsBlocked: Boolean,
    versionName: String,
): SettingsUiState = SettingsUiState(
    reminderEnabled = data.reminderEnabled,
    reminderTime = formatMinuteOfDay(context, data.reminderMinuteOfDay),
    notificationsBlocked = notificationsBlocked,
    contexts = data.contextLabels.joinToString(", ").ifEmpty { "None chosen" },
    level = data.levelInfo?.shortLabel ?: "Level ${data.level}",
    tagReset = data.tagResetAt
        ?.let { "Last reset on " + localizedDate().format(it.atZone(clock.zone).toLocalDate()) }
        ?: "Every tag at equal weight until you vote",
    versionName = versionName,
)

/**
 * SETTINGS-001 to SETTINGS-005, NOTIF-009: the Settings tab on [repository]. [onOpen] opens a
 * full-window screen by route; [reschedule] re-arms the reminder after a change (NOTIF-008).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    repository: VocabularyRepository,
    clock: Clock,
    versionName: String,
    onOpen: (String) -> Unit,
    reschedule: () -> Unit,
) {
    val vm: SettingsViewModel = viewModel(
        factory = viewModelFactory { initializer { SettingsViewModel(repository, reschedule) } },
    )
    val data by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var blocked by remember { mutableStateOf(notificationsBlocked(context)) }
    // NOTIF-009: re-checked on resume.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { blocked = notificationsBlocked(context) }
    // SETTINGS-002: the answer only changes whether the blocked row shows; the reminder stays on.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        blocked = notificationsBlocked(context)
    }
    var dialog by rememberSaveable { mutableStateOf(SettingsDialog.NONE) }

    val current = data ?: return
    val state = settingsUiState(context, current, clock, blocked, versionName)
    SettingsContent(
        state,
        SettingsActions(
            onReminderChange = { on ->
                vm.setReminderEnabled(on)
                // SETTINGS-002: asked when turned on here and not granted; if the system no longer
                // shows the prompt, the result is a denial and the blocked row shows (NOTIF-009).
                if (on && needsNotificationPermission(context)) {
                    permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onReminderTimeClick = { dialog = SettingsDialog.TIME },
            onOpenNotificationSettings = { openAppNotificationSettings(context) },
            onRetakeClick = { dialog = SettingsDialog.RETAKE },
            onResetTagsClick = { dialog = SettingsDialog.RESET_TAGS },
            onOpen = onOpen,
        ),
    )

    when (dialog) {
        SettingsDialog.NONE -> Unit
        SettingsDialog.TIME -> ReminderTimeDialog(
            minuteOfDay = current.reminderMinuteOfDay,
            is24Hour = is24Hour(context),
            onDismiss = { dialog = SettingsDialog.NONE },
            onConfirm = { minute ->
                dialog = SettingsDialog.NONE
                vm.setReminderTime(minute)
            },
        )
        SettingsDialog.RETAKE -> ConfirmDialog(
            text = RETAKE_CONFIRM_TEXT,
            confirmLabel = "Retake",
            onDismiss = { dialog = SettingsDialog.NONE },
            onConfirm = {
                dialog = SettingsDialog.NONE
                onOpen(SettingsRoutes.PLACEMENT_RETAKE)
            },
        )
        SettingsDialog.RESET_TAGS -> ConfirmDialog(
            text = RESET_TAGS_CONFIRM_TEXT,
            confirmLabel = "Reset",
            onDismiss = { dialog = SettingsDialog.NONE },
            onConfirm = {
                dialog = SettingsDialog.NONE
                vm.resetTagPreferences()
            },
        )
    }
}

private enum class SettingsDialog { NONE, TIME, RETAKE, RESET_TAGS }

/** SETTINGS-004: retake and reset confirm first. */
@Composable
private fun ConfirmDialog(text: String, confirmLabel: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** SETTINGS-005: the Material 3 time picker, in the device's 12/24-hour format. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderTimeDialog(minuteOfDay: Int, is24Hour: Boolean, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    val picker = rememberTimePickerState(
        initialHour = minuteOfDay / 60,
        initialMinute = minuteOfDay % 60,
        is24Hour = is24Hour,
    )
    BasicAlertDialog(onDismissRequest = onDismiss, modifier = Modifier.testTag(TIME_PICKER_TAG)) {
        Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp) {
            Column(Modifier.padding(24.dp)) {
                Text(
                    SettingsItem.REMINDER_TIME.title,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(bottom = 20.dp),
                )
                TimePicker(state = picker)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    TextButton(onClick = { onConfirm(picker.hour * 60 + picker.minute) }) { Text("OK") }
                }
            }
        }
    }
}
