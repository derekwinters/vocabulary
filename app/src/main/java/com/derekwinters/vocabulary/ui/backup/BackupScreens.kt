package com.derekwinters.vocabulary.ui.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.derekwinters.vocabulary.VocabularyApp
import com.derekwinters.vocabulary.backup.BackupCodec
import com.derekwinters.vocabulary.backup.BackupPreview
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** HOME-004: a full-window screen's frame: a top bar with [title] and a back arrow. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullWindow(
    title: String,
    onBack: () -> Unit,
    snackbar: SnackbarHostState? = null,
    content: @Composable () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        snackbarHost = { if (snackbar != null) SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) { content() }
    }
}

private fun app(context: android.content.Context): VocabularyApp = context.applicationContext as VocabularyApp

/**
 * BACKUP-003, BACKUP-004: "Back up to a file". The checkbox decides whether the reasoning
 * (`traces`) is included, checked by default; "Save backup" opens the system save dialog.
 */
@Composable
fun BackupExportScreen(onBack: () -> Unit) {
    val app = app(LocalContext.current)
    val viewModel: BackupExportViewModel = viewModel { BackupExportViewModel(app) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BackupCodec.MIME_TYPE)) { uri ->
        if (uri != null) viewModel.save(uri)
    }
    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        viewModel.messageShown()
    }
    BackupExportContent(
        state = state,
        onBack = onBack,
        onIncludeTraces = viewModel::setIncludeTraces,
        onSave = { launcher.launch(viewModel.fileName()) },
        snackbar = snackbar,
    )
}

/** BACKUP-003, BACKUP-004: the export screen for [state]. Stateless, so the screen gallery can draw it. */
@Composable
internal fun BackupExportContent(
    state: BackupExportState,
    onBack: () -> Unit,
    onIncludeTraces: (Boolean) -> Unit,
    onSave: () -> Unit,
    snackbar: SnackbarHostState? = null,
) {
    FullWindow("Back up to a file", onBack, snackbar) {
        Text(
            "Save everything to one file: your level, your words and answers, votes, review and " +
                "settings. Keep it somewhere safe, then use Restore from a file in Settings on this " +
                "or another phone.",
            style = MaterialTheme.typography.bodyLarge,
        )
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(
                    value = state.includeTraces,
                    role = Role.Checkbox,
                    onValueChange = onIncludeTraces,
                )
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = state.includeTraces, onCheckedChange = null)
            Spacer(Modifier.width(16.dp))
            Text("Include the reasoning behind each word (larger file)", style = MaterialTheme.typography.bodyLarge)
        }
        Button(
            onClick = onSave,
            enabled = !state.saving,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Save backup") }
        if (state.saving) LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}

/**
 * BACKUP-005 to BACKUP-008: "Restore from a file". Opens the system file picker at once
 * (cancelling it goes back), then shows the file's preview or why it was refused; "Replace
 * everything on this phone" asks before restoring, and a restore ends on Today.
 */
@Composable
fun BackupRestoreScreen(onBack: () -> Unit, onRestored: () -> Unit) {
    val app = app(LocalContext.current)
    val viewModel: BackupRestoreViewModel = viewModel { BackupRestoreViewModel(app) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            viewModel.open(uri)
        } else if (viewModel.state.value == RestoreState.Picking) {
            onBack()
        }
    }
    LaunchedEffect(state) {
        if (state == RestoreState.Picking && !viewModel.pickerLaunched) {
            viewModel.pickerLaunched = true
            launcher.launch(BackupCodec.OPEN_MIME_TYPES)
        }
        if (state == RestoreState.Done) onRestored()
    }
    val chooseAnother = {
        viewModel.pickAgain()
        viewModel.pickerLaunched = true
        launcher.launch(BackupCodec.OPEN_MIME_TYPES)
    }
    BackupRestoreContent(
        state = state,
        zone = viewModel.zone,
        onBack = onBack,
        onChooseAnother = chooseAnother,
        onAskToReplace = viewModel::askToReplace,
        onCancelReplace = viewModel::cancelReplace,
        onReplace = viewModel::replace,
    )
}

/** BACKUP-005 to BACKUP-008: the restore screen for [state]. Stateless, so the screen gallery can draw it. */
@Composable
internal fun BackupRestoreContent(
    state: RestoreState,
    zone: ZoneId,
    onBack: () -> Unit,
    onChooseAnother: () -> Unit,
    onAskToReplace: () -> Unit,
    onCancelReplace: () -> Unit,
    onReplace: () -> Unit,
) {
    FullWindow("Restore from a file", onBack) {
        when (val s = state) {
            RestoreState.Picking, RestoreState.Reading, RestoreState.Done -> LinearProgressIndicator(Modifier.fillMaxWidth())
            RestoreState.Restoring -> {
                Text("Restoring…", style = MaterialTheme.typography.bodyLarge)
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            is RestoreState.Refused -> Problem(s.message, onChooseAnother)
            is RestoreState.Failed -> Problem(s.message, onChooseAnother)
            is RestoreState.Preview -> {
                PreviewDetails(s.preview, zone)
                Button(onClick = onAskToReplace, modifier = Modifier.fillMaxWidth()) {
                    Text("Replace everything on this phone")
                }
                if (s.confirming) {
                    AlertDialog(
                        onDismissRequest = onCancelReplace,
                        text = { Text("Replace all your data with this backup? This can't be undone.") },
                        confirmButton = { TextButton(onClick = onReplace) { Text("Replace") } },
                        dismissButton = { TextButton(onClick = onCancelReplace) { Text("Cancel") } },
                    )
                }
            }
        }
    }
}

@Composable
private fun Problem(message: String, onChooseAnother: () -> Unit) {
    Text(message, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
    OutlinedButton(onClick = onChooseAnother, modifier = Modifier.fillMaxWidth()) { Text("Choose another file") }
}

/** BACKUP-006: export date, app version, level, counts and unmatched words. */
@Composable
private fun PreviewDetails(preview: BackupPreview, zone: ZoneId) {
    // SETTINGS-008: the device's locale format.
    val formatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withZone(zone)
    Text("This backup holds", style = MaterialTheme.typography.titleMedium)
    Column {
        Detail("Backed up", formatter.format(preview.exportedAt))
        Detail("App version", preview.appVersion)
        Detail("Level", preview.levelLabel)
        Detail("Days", preview.days.toString())
        Detail("Practice words", preview.practiceWords.toString())
        Detail("Votes", preview.votes.toString())
        Detail("Review words", preview.reviewWords.toString())
        Detail("Words not in this app's word list", preview.unmatchedWords.toString())
    }
    Text(
        "Restoring replaces everything on this phone, settings included, with this backup.",
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun Detail(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(16.dp))
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
    HorizontalDivider()
}
