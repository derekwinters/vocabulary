package com.derekwinters.vocabulary.today

import com.derekwinters.vocabulary.words.Example
import org.junit.Assert.assertEquals
import org.junit.Test

/** Requirement IDs refer to docs/spec/today.md. */
class ExampleRankingTest {

    private val examples = listOf(
        Example("one", listOf("work")),
        Example("two", listOf("casual")),
        Example("three", listOf("family", "food")),
        Example("four", emptyList()),
        Example("five", listOf("food", "casual")),
    )

    // TODAY-005: 2 points per chosen context, 1 for casual, ties in dataset order, at most 3.
    @Test
    fun ranking() {
        val ranked = ExampleRanking.rank(examples, listOf("food", "family"))
        assertEquals(listOf("three", "five", "two"), ranked.map { it.example.text })
        assertEquals(listOf(4, 3, 1), ranked.map { it.points })
        assertEquals(listOf("family", "food"), ranked[0].matchedContexts)
        assertEquals(listOf("food"), ranked[1].matchedContexts)
    }

    // TODAY-005: with no contexts chosen, casual examples first, then the dataset's order.
    @Test
    fun noContexts() {
        val ranked = ExampleRanking.rank(examples, emptySet())
        assertEquals(listOf("two", "five", "one"), ranked.map { it.example.text })
        assertEquals(emptyList<String>(), ranked[0].matchedContexts)
    }

    @Test
    fun fewerThanThree() = assertEquals(1, ExampleRanking.rank(examples.take(1), setOf("work")).size)
}
