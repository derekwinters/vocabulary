package com.derekwinters.vocabulary.steering

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import kotlin.random.Random

/** Requirement IDs refer to docs/spec/steering.md. */
class TagWeightsTest {

    private val t0 = Instant.parse("2026-12-01T12:00:00Z")

    private fun up(vararg tags: String, at: Instant = t0) = CountedVote(tags.toList(), up = true, notRelevantTags = emptyList(), lastChangedAt = at)

    private fun down(vararg chosen: String, wordTags: List<String> = listOf("work", "formal", "money"), at: Instant = t0) =
        CountedVote(wordTags, up = false, notRelevantTags = chosen.toList(), lastChangedAt = at)

    // TAG-003: the examples on the page.
    @Test
    fun examples() {
        assertEquals(1.276, TagWeights.weight(5, 0), 0.0005)
        assertEquals(1.477, TagWeights.weight(8, 0), 0.0005)
        assertEquals(1.5, TagWeights.weight(9, 0), 0.0)
        assertEquals(0.614, TagWeights.weight(0, 3), 0.0005)
        assertEquals(0.25, TagWeights.weight(0, 9), 0.0)
        assertEquals(1.0, TagWeights.weight(0, 0), 0.0)
        assertEquals(1.05 * 0.85, TagWeights.weight(1, 1), 1e-12)
    }

    // TAG-003: u counts up votes on words carrying the tag; d counts down votes choosing it.
    @Test
    fun counting() {
        val w = TagWeights.compute(listOf(up("work", "casual"), up("work"), down("work"), down("formal", "formal")), null)
        assertEquals(2, w.getValue("work").ups)
        assertEquals(1, w.getValue("work").downs)
        assertEquals(1, w.getValue("casual").ups)
        assertEquals(1, w.getValue("formal").downs)
        assertEquals(1.05 * 1.05 * 0.85, w.getValue("work").weight, 1e-12)
        assertTrue("money" !in w)
    }

    // TAG-003: a down vote with no tags chosen is recorded and changes no weight.
    @Test
    fun untaggedDownVoteChangesNothing() = assertTrue(TagWeights.compute(listOf(down()), null).isEmpty())

    // TAG-005: votes last changed at or before the reset are not counted; later ones are.
    @Test
    fun resetCutOff() {
        val reset = t0.plusSeconds(60)
        val votes = listOf(up("work", at = t0), up("work", at = reset), up("travel", at = reset.plusMillis(1)))
        val w = TagWeights.compute(votes, reset)
        assertTrue("work" !in w)
        assertEquals(1, w.getValue("travel").ups)
        assertTrue(TagWeights.counts(reset.plusMillis(1), reset))
        assertTrue(!TagWeights.counts(reset, reset))
        assertTrue(TagWeights.counts(t0, null))
    }

    // TAG-003 invariant: casting, changing and clearing votes in any order ends at the weights a
    // fresh computation from the final votes gives; nothing depends on order.
    @Test
    fun orderDoesNotMatter() {
        val tags = listOf("work", "family", "food", "casual", "formal")
        val rnd = Random(7)
        repeat(100) {
            val log = HashMap<Int, CountedVote>()
            repeat(60) {
                val word = rnd.nextInt(12)
                when (rnd.nextInt(3)) {
                    0 -> log[word] = up(*tags.shuffled(rnd).take(1 + rnd.nextInt(3)).toTypedArray())
                    1 -> log[word] = down(*tags.shuffled(rnd).take(rnd.nextInt(3)).toTypedArray(), wordTags = tags)
                    else -> log.remove(word)
                }
            }
            val final = log.values.toList()
            assertEquals(TagWeights.compute(final, null), TagWeights.compute(final.shuffled(rnd), null))
            TagWeights.compute(final, null).values.forEach { assertTrue(it.weight in 0.25..1.5) }
        }
    }

    // TAG-003 invariant: undoing a vote restores exactly the weight before it, even past a clamp.
    @Test
    fun undoRestoresExactly() {
        val many = List(12) { up("work") }
        val before = TagWeights.compute(many, null).getValue("work").weight
        val after = TagWeights.compute(many + up("work"), null).getValue("work").weight
        assertEquals(1.5, after, 0.0)
        assertEquals(before, TagWeights.compute(many, null).getValue("work").weight, 0.0)
        val downs = List(10) { down("food") }
        assertEquals(TagWeights.weight(0, 10), TagWeights.compute(downs, null).getValue("food").weight, 0.0)
        assertEquals(TagWeights.weight(0, 9), TagWeights.compute(downs.drop(1), null).getValue("food").weight, 0.0)
    }

    @Test
    fun weightsMap() = assertEquals(mapOf("work" to 1.05), TagWeights.weights(listOf(up("work")), null))
}
