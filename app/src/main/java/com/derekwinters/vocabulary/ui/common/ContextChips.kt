package com.derekwinters.vocabulary.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.derekwinters.vocabulary.words.TagGroup
import com.derekwinters.vocabulary.words.TagInfo

/** PLACE-002: the question above the context chips. */
const val CONTEXTS_PROMPT = "Where do you talk most? Pick any."

/** Identifies the chip for tag [tagId] in tests. */
fun contextChipTag(tagId: String): String = "context-chip-$tagId"

/**
 * PLACE-002, SETTINGS-003: every `topic` tag as a multi-select chip, in label order, under
 * [CONTEXTS_PROMPT]. Zero or more may be [selected]; [onToggle] gets the tapped tag's id. Shared
 * by onboarding and Settings.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ContextChips(
    tags: List<TagInfo>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val topics = tags.filter { it.group == TagGroup.TOPIC }.sortedBy { it.label.lowercase() }
    Column(modifier) {
        Text(CONTEXTS_PROMPT, style = MaterialTheme.typography.titleMedium)
        FlowRow(
            modifier = Modifier.padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            topics.forEach { tag ->
                FilterChip(
                    selected = tag.id in selected,
                    onClick = { onToggle(tag.id) },
                    label = { Text(tag.label) },
                    modifier = Modifier.testTag(contextChipTag(tag.id)),
                )
            }
        }
    }
}
