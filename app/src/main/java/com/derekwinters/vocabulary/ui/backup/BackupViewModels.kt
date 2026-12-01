package com.derekwinters.vocabulary.ui.backup

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.derekwinters.vocabulary.BuildConfig
import com.derekwinters.vocabulary.VocabularyApp
import com.derekwinters.vocabulary.backup.BackupCodec
import com.derekwinters.vocabulary.backup.BackupDecode
import com.derekwinters.vocabulary.backup.BackupFile
import com.derekwinters.vocabulary.backup.BackupPreview
import com.derekwinters.vocabulary.backup.BackupService
import com.derekwinters.vocabulary.notifications.ReminderScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.IOException
import java.time.ZoneId

internal fun backupService(app: VocabularyApp): BackupService =
    BackupService(app.database, app.repository, app.clock, BuildConfig.VERSION_NAME)

/**
 * NOTIF-008, BACKUP-008: re-arms (or cancels) the daily reminder from the restored settings,
 * called only after the restore's transaction has committed. The one place a restore touches the
 * reminder; the last-notified date (NOTIF-010) is device-local and not restored.
 */
internal fun recomputeReminderAfterRestore(app: VocabularyApp) {
    ReminderScheduler.reschedule(app)
}

/** BACKUP-003, BACKUP-004: the export screen's state. [message] is shown once, then cleared. */
data class BackupExportState(
    val includeTraces: Boolean = true,
    val saving: Boolean = false,
    val message: String? = null,
)

/** BACKUP-003, BACKUP-004. */
class BackupExportViewModel(private val app: VocabularyApp) : ViewModel() {
    private val service = backupService(app)
    private val _state = MutableStateFlow(BackupExportState())
    val state: StateFlow<BackupExportState> = _state.asStateFlow()

    fun setIncludeTraces(include: Boolean) = _state.update { it.copy(includeTraces = include) }

    /** BACKUP-003: the name the save dialog suggests. */
    fun fileName(): String = service.fileName()

    fun messageShown() = _state.update { it.copy(message = null) }

    /**
     * BACKUP-003: builds the whole file first, then writes it to [uri]. Only a completed write
     * reports "Backup saved"; on any failure the error is shown and the document is deleted
     * where its provider allows, so no partial file is reported as saved.
     */
    fun save(uri: Uri) {
        if (_state.value.saving) return
        val includeTraces = _state.value.includeTraces
        _state.update { it.copy(saving = true, message = null) }
        viewModelScope.launch {
            val message = try {
                val bytes = service.exportText(includeTraces).toByteArray(Charsets.UTF_8)
                withContext(Dispatchers.IO) { write(app.contentResolver, uri, bytes) }
                SAVED
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                withContext(Dispatchers.IO) { deleteQuietly(app.contentResolver, uri) }
                "Couldn't save the backup: ${e.message ?: e.javaClass.simpleName}"
            }
            _state.update { it.copy(saving = false, message = message) }
        }
    }

    private fun write(resolver: ContentResolver, uri: Uri, bytes: ByteArray) {
        // "wt" truncates; a provider that does not know it may take "w" (a new document is empty).
        val truncating = try {
            resolver.openOutputStream(uri, "wt")
        } catch (e: FileNotFoundException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
        val stream = truncating
            ?: resolver.openOutputStream(uri, "w")
            ?: throw IOException("the file could not be opened")
        stream.use {
            it.write(bytes)
            it.flush()
        }
    }

    private fun deleteQuietly(resolver: ContentResolver, uri: Uri) {
        try {
            DocumentsContract.deleteDocument(resolver, uri)
        } catch (e: Exception) {
            // Not every provider can delete; the failure was already reported.
        }
    }

    companion object {
        const val SAVED = "Backup saved"
    }
}

/** BACKUP-005 to BACKUP-008: the restore screen's steps. */
sealed interface RestoreState {
    /** The system file picker is open (or about to be). */
    data object Picking : RestoreState

    data object Reading : RestoreState

    /** BACKUP-002, BACKUP-005: the file was refused; nothing changed. */
    data class Refused(val message: String) : RestoreState

    /** BACKUP-006. */
    data class Preview(val preview: BackupPreview, val confirming: Boolean = false) : RestoreState

    data object Restoring : RestoreState

    /** The restore failed and rolled back (BACKUP-007 invariant). */
    data class Failed(val message: String) : RestoreState

    /** BACKUP-008: restored and the reminder re-armed; the screen shows Today next. */
    data object Done : RestoreState
}

/** BACKUP-005 to BACKUP-008. */
class BackupRestoreViewModel(private val app: VocabularyApp) : ViewModel() {
    private val service = backupService(app)
    private val _state = MutableStateFlow<RestoreState>(RestoreState.Picking)
    val state: StateFlow<RestoreState> = _state.asStateFlow()
    private var file: BackupFile? = null

    /** The picker opens once on entry, not again after a configuration change. */
    var pickerLaunched: Boolean = false

    /** SETTINGS-008: dates in the device's zone, from the app clock (CORE-CLOCK-001). */
    val zone: ZoneId get() = app.clock.zone

    fun pickAgain() {
        file = null
        _state.value = RestoreState.Picking
    }

    /** BACKUP-005: reads and validates the whole file before anything changes. */
    fun open(uri: Uri) {
        _state.value = RestoreState.Reading
        viewModelScope.launch {
            val next = try {
                val decode = withContext(Dispatchers.IO) {
                    val input = app.contentResolver.openInputStream(uri) ?: throw IOException("the file could not be opened")
                    input.use { BackupCodec.read(it) }
                }
                when (decode) {
                    is BackupDecode.Valid -> {
                        file = decode.file
                        RestoreState.Preview(service.preview(decode.file))
                    }
                    else -> RestoreState.Refused(checkNotNull(BackupCodec.message(decode)))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RestoreState.Refused("Couldn't read the file: ${e.message ?: e.javaClass.simpleName}")
            }
            _state.value = next
        }
    }

    /** BACKUP-006: "Replace everything on this phone" asks first. */
    fun askToReplace() = _state.update { if (it is RestoreState.Preview) it.copy(confirming = true) else it }

    /** BACKUP-006: Cancel changes nothing. */
    fun cancelReplace() = _state.update { if (it is RestoreState.Preview) it.copy(confirming = false) else it }

    /** BACKUP-007, BACKUP-008: restores, then re-arms the reminder. */
    fun replace() {
        val chosen = file ?: return
        if (_state.value !is RestoreState.Preview) return
        _state.value = RestoreState.Restoring
        viewModelScope.launch {
            try {
                service.restore(chosen)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // BACKUP-007 invariant: the transaction rolled back.
                _state.value = RestoreState.Failed("Couldn't restore the backup. Nothing was changed. (${e.message ?: e.javaClass.simpleName})")
                return@launch
            }
            // Fire-and-forget; it logs rather than throws, and the next app start re-arms anyway.
            recomputeReminderAfterRestore(app)
            _state.value = RestoreState.Done
        }
    }
}
