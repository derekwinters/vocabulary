package com.derekwinters.vocabulary.today

import com.derekwinters.vocabulary.rules.Rules
import com.derekwinters.vocabulary.words.Example
import com.derekwinters.vocabulary.words.RegisterTags

/** A shown example and the user's contexts it matched (TODAY-005). */
data class RankedExample(
    val example: Example,
    val matchedContexts: List<String>,
    val points: Int,
)

/**
 * TODAY-005: which examples to show. Up to 3, ranked by 2 points per context the user chose plus
 * 1 for the `casual` tag; ties keep the dataset's order.
 *
 * TODAY-005 invariant: this is the only place the user's contexts are read.
 */
object ExampleRanking {
    fun rank(examples: List<Example>, userContexts: Collection<String>): List<RankedExample> {
        val chosen = userContexts.toSet()
        return examples
            .map { example ->
                val matched = example.contexts.filter { it in chosen }.distinct()
                val casual = if (RegisterTags.CASUAL in example.contexts) Rules.EXAMPLE_POINTS_CASUAL else 0
                RankedExample(example, matched, matched.size * Rules.EXAMPLE_POINTS_PER_CONTEXT + casual)
            }
            // sortedByDescending is stable, so ties keep the dataset's order.
            .sortedByDescending { it.points }
            .take(Rules.EXAMPLES_SHOWN)
    }
}
