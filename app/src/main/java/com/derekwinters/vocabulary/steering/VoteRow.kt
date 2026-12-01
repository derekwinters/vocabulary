package com.derekwinters.vocabulary.steering

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.derekwinters.vocabulary.R
import com.derekwinters.vocabulary.words.TagInfo
import com.derekwinters.vocabulary.words.WordSnapshot
import kotlinx.coroutines.launch

/** Test tags of the vote row and its sheet. */
object VoteTags {
    const val ROW = "vote-row"
    const val UP = "vote-up"
    const val DOWN = "vote-down"
    const val NOT_FOR_ME = "vote-not-for-me"
    const val SHEET = "vote-sheet"
    const val SHEET_DONE = "vote-sheet-done"

    fun chip(tagId: String): String = "vote-chip-$tagId"
}

/**
 * TAG-001, TAG-002: a revealed word's thumbs up and thumbs down, stateless. The selected thumb
 * is filled. A current down vote shows its tags as "Not for me: work, formal" (or "Not for me:
 * no tags chosen"), which [onEditTags] reopens the sheet from.
 */
@Composable
fun VoteRow(
    ui: VoteRowUi,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onEditTags: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().testTag(VoteTags.ROW)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val up = ui.choice == VoteChoice.UP
            val down = ui.choice == VoteChoice.DOWN
            IconToggleButton(checked = up, onCheckedChange = { onUp() }, modifier = Modifier.testTag(VoteTags.UP)) {
                Icon(
                    if (up) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                    contentDescription = stringResource(R.string.vote_up),
                )
            }
            // Material's thumb-down glyph is its thumb-up turned half a circle, so the core icon
            // set's ThumbUp is drawn rotated rather than vendoring material-icons-extended.
            IconToggleButton(checked = down, onCheckedChange = { onDown() }, modifier = Modifier.testTag(VoteTags.DOWN)) {
                Icon(
                    if (down) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                    contentDescription = stringResource(R.string.vote_down),
                    modifier = Modifier.rotate(180f),
                )
            }
        }
        if (ui.choice == VoteChoice.DOWN) {
            val line = if (ui.notRelevantLabels.isEmpty()) {
                stringResource(R.string.vote_not_for_me_none)
            } else {
                stringResource(R.string.vote_not_for_me, ui.notRelevantLabels.joinToString(", "))
            }
            TextButton(onClick = onEditTags, modifier = Modifier.testTag(VoteTags.NOT_FOR_ME)) { Text(line) }
        }
    }
}

/**
 * TAG-002: "Which of these aren't relevant to you?" with each of [tags] (already in the sheet's
 * order) as a filter chip, [initiallySelected] selected, and Done, which passes the selected ids
 * to [onDone]. [onDismiss] closes the sheet without saving.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NotRelevantSheet(
    tags: List<TagInfo>,
    initiallySelected: Set<String>,
    onDone: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf(initiallySelected) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag(VoteTags.SHEET),
    ) {
        Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
            Text(
                stringResource(R.string.vote_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(16.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                tags.forEach { tag ->
                    val isSelected = tag.id in selected
                    FilterChip(
                        selected = isSelected,
                        onClick = { selected = if (isSelected) selected - tag.id else selected + tag.id },
                        label = { Text(tag.label) },
                        leadingIcon = if (isSelected) {
                            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                        } else {
                            null
                        },
                        modifier = Modifier.testTag(VoteTags.chip(tag.id)),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    val chosen = selected
                    scope.launch { sheetState.hide() }.invokeOnCompletion { onDone(chosen) }
                },
                modifier = Modifier.align(Alignment.End).testTag(VoteTags.SHEET_DONE),
            ) { Text(stringResource(R.string.vote_sheet_done)) }
        }
    }
}

/**
 * TAG-001, TAG-002: a word's vote row with its sheet, saving through [controller]. Thumbs down
 * saves the down vote at once and opens the sheet; Done saves the chosen tags (keeping any the
 * sheet could not show, TAG-006); dismissing keeps the vote's tags as they are.
 */
@Composable
fun WordVoteRow(snapshot: WordSnapshot, controller: VoteController, modifier: Modifier = Modifier) {
    val flow = remember(snapshot, controller) { controller.observe(snapshot) }
    val ui by flow.collectAsStateWithLifecycle(initialValue = null)
    var sheetOpen by rememberSaveable(snapshot.id) { mutableStateOf(false) }
    val current = ui ?: return
    VoteRow(
        ui = current,
        onUp = { controller.tap(snapshot, current.choice, VoteChoice.UP) },
        onDown = {
            controller.tap(snapshot, current.choice, VoteChoice.DOWN)
            if (VoteRows.tap(current.choice, VoteChoice.DOWN) == VoteChoice.DOWN) sheetOpen = true
        },
        onEditTags = { sheetOpen = true },
        modifier = modifier,
    )
    if (sheetOpen) {
        NotRelevantSheet(
            tags = current.sheetTags,
            initiallySelected = current.notRelevantTags.toSet(),
            onDone = { chosen ->
                sheetOpen = false
                controller.saveNotRelevant(snapshot, VoteRows.downTags(chosen, current.sheetTags, current.notRelevantTags))
            },
            onDismiss = { sheetOpen = false },
        )
    }
}

/**
 * TAG-001: the public entry point for a revealed word's thumbs up and down, for screens without
 * a [VoteController] of their own, such as the Review tab's history detail (REVIEW-002, [source]
 * [com.derekwinters.vocabulary.data.VoteSource.HISTORY]). It reads the app's repository through
 * the current navigation entry's [SteeringViewModel], so it needs the app's
 * [com.derekwinters.vocabulary.VocabularyApp]; tests pass a controller to the overload instead.
 */
@Composable
fun WordVoteRow(snapshot: WordSnapshot, source: String, modifier: Modifier = Modifier) {
    WordVoteRow(snapshot, steeringViewModel().votes(source), modifier)
}
