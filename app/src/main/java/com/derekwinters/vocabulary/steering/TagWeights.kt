package com.derekwinters.vocabulary.steering

import com.derekwinters.vocabulary.rules.Rules
import java.time.Instant

/**
 * A vote as the weights see it (TAG-003): the voted word's tags (from the current word list, by
 * WORD-011; empty when the word no longer matches), up or down, the tags a down vote marked not
 * relevant, and when it last changed (TAG-005).
 */
data class CountedVote(
    val wordTags: List<String>,
    val up: Boolean,
    val notRelevantTags: List<String>,
    val lastChangedAt: Instant,
)

/** A tag's weight and the counted votes behind it (TAG-003, WHY-004). */
data class TagWeight(
    val tag: String,
    val weight: Double,
    val ups: Int,
    val downs: Int,
)

/**
 * TAG-003, TAG-005: tag weights, always recomputed from the vote log.
 *
 * TAG-003 invariant: nothing here stores or adjusts a running weight; the weight depends only on
 * the counts, so vote order does not matter and undoing a vote restores the weight before it.
 */
object TagWeights {

    /** TAG-003: clamp(1.05^u × 0.85^d, 0.25, 1.5). StrictMath, so every device agrees. */
    fun weight(ups: Int, downs: Int): Double {
        if (ups == 0 && downs == 0) return Rules.TAG_WEIGHT_NEUTRAL
        val raw = StrictMath.pow(Rules.TAG_UP_FACTOR, ups.toDouble()) * StrictMath.pow(Rules.TAG_DOWN_FACTOR, downs.toDouble())
        return raw.coerceIn(Rules.TAG_WEIGHT_FLOOR, Rules.TAG_WEIGHT_CAP)
    }

    /** TAG-005: a vote counts when there was no reset, or it last changed after the reset. */
    fun counts(lastChangedAt: Instant, resetAt: Instant?): Boolean = resetAt == null || lastChangedAt.isAfter(resetAt)

    /**
     * TAG-003: every tag with at least one counted vote, by id. *u* = counted up votes on words
     * carrying the tag; *d* = counted down votes that chose it. A down vote with no tags chosen
     * changes nothing. Tags missing from the map weigh 1.0.
     */
    fun compute(votes: List<CountedVote>, resetAt: Instant?): Map<String, TagWeight> {
        val ups = HashMap<String, Int>()
        val downs = HashMap<String, Int>()
        for (vote in votes) {
            if (!counts(vote.lastChangedAt, resetAt)) continue
            if (vote.up) {
                vote.wordTags.distinct().forEach { ups[it] = (ups[it] ?: 0) + 1 }
            } else {
                vote.notRelevantTags.distinct().forEach { downs[it] = (downs[it] ?: 0) + 1 }
            }
        }
        return (ups.keys + downs.keys).sorted().associateWith { tag ->
            val u = ups[tag] ?: 0
            val d = downs[tag] ?: 0
            TagWeight(tag, weight(u, d), u, d)
        }
    }

    /** The weights alone, as selection reads them (SELECT-004). */
    fun weights(votes: List<CountedVote>, resetAt: Instant?): Map<String, Double> =
        compute(votes, resetAt).mapValues { it.value.weight }
}
