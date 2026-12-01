package com.derekwinters.vocabulary.steering

import com.derekwinters.vocabulary.data.VoteEntity
import com.derekwinters.vocabulary.words.TagGroup
import com.derekwinters.vocabulary.words.TagInfo

/** A cast vote (TAG-001); no vote is null. */
enum class VoteChoice { UP, DOWN }

/**
 * TAG-001, TAG-002: what a word's vote row shows. [sheetTags] are the word's tags in the sheet's
 * order; [notRelevantTags] are the current down vote's tag ids as stored (TAG-006: including ids
 * the list no longer has); [notRelevantLabels] name the known ones, in lower case, for
 * "Not for me: work, formal".
 */
data class VoteRowUi(
    val choice: VoteChoice?,
    val sheetTags: List<TagInfo>,
    val notRelevantTags: List<String>,
    val notRelevantLabels: List<String>,
)

/** The vote row's pure rules (TAG-001, TAG-002, TAG-006). */
object VoteRows {

    /** TAG-002: topic tags first, then register tags, each by label. */
    fun sheetOrder(tags: Collection<TagInfo>): List<TagInfo> = tags.sortedWith(
        compareBy<TagInfo> { if (it.group == TagGroup.TOPIC) 0 else 1 }
            .thenBy { it.label.lowercase() }
            .thenBy { it.id },
    )

    /** TAG-002: the word's tags ([wordTags], ids) that the list knows, in the sheet's order. */
    fun sheetTags(wordTags: List<String>, tags: List<TagInfo>): List<TagInfo> {
        val ids = wordTags.toSet()
        return sheetOrder(tags.filter { it.id in ids })
    }

    /** TAG-001: tapping the selected thumb clears the vote (null); tapping the other replaces it. */
    fun tap(current: VoteChoice?, tapped: VoteChoice): VoteChoice? = if (current == tapped) null else tapped

    /** TAG-001, TAG-002: the row's state for the current [vote] on a word tagged [wordTags]. */
    fun ui(vote: VoteEntity?, wordTags: List<String>, tags: List<TagInfo>): VoteRowUi {
        val choice = when {
            vote == null -> null
            vote.up -> VoteChoice.UP
            else -> VoteChoice.DOWN
        }
        val notRelevant = if (choice == VoteChoice.DOWN) vote!!.notRelevantTags else emptyList()
        val chosen = notRelevant.toSet()
        return VoteRowUi(
            choice = choice,
            sheetTags = sheetTags(wordTags, tags),
            notRelevantTags = notRelevant,
            notRelevantLabels = sheetOrder(tags.filter { it.id in chosen }).map { it.label.lowercase() },
        )
    }

    /**
     * TAG-002, TAG-006: the tags Done saves: the [chosen] ones of [sheetTags], in the sheet's
     * order, then the [previous] tags the sheet did not show, kept as they were.
     */
    fun downTags(chosen: Set<String>, sheetTags: List<TagInfo>, previous: List<String>): List<String> {
        val shown = sheetTags.map { it.id }.toSet()
        return sheetTags.filter { it.id in chosen }.map { it.id } + previous.filter { it !in shown }
    }
}
