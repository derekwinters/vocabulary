package com.derekwinters.vocabulary.steering

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.derekwinters.vocabulary.R

/** Test tags of [ResetTagPreferencesDialog]. */
object ResetTagPreferencesTags {
    const val CONFIRM = "reset-tags-confirm"
    const val CANCEL = "reset-tags-cancel"
}

/**
 * TAG-005, SETTINGS-004: the confirmation "Reset tag preferences" asks first. Reset calls
 * [onConfirm] (in the app, [SteeringViewModel.resetTagPreferences], which stores the reset
 * date-time) and then [onDismiss]; Cancel, Back or a tap outside calls [onDismiss] only.
 */
@Composable
fun ResetTagPreferencesDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(stringResource(R.string.reset_tags_text)) },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
                modifier = Modifier.testTag(ResetTagPreferencesTags.CONFIRM),
            ) { Text(stringResource(R.string.reset_tags_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag(ResetTagPreferencesTags.CANCEL)) {
                Text(stringResource(R.string.reset_tags_cancel))
            }
        },
    )
}
