package com.derekwinters.vocabulary.selection

import com.derekwinters.vocabulary.rules.Rules
import com.derekwinters.vocabulary.words.Word

/** One question (PLACE-003): the asked word and four options in shown order. */
data class Quiz(
    val word: Word,
    val options: List<Word>,
    val correctIndex: Int,
) {
    fun isCorrect(chosenOption: Int?): Boolean = chosenOption == correctIndex
}

/**
 * Builds the PLACE-003 question: the word's definition and three distractors' definitions, in
 * random order. Pure: the result depends only on the word list, the word and the random source,
 * so a seeded source repeats it exactly (SELECT-006).
 */
object QuizBuilder {

    private val distractorCount = Rules.QUIZ_OPTIONS - 1

    /**
     * PLACE-004: the words that may be distractors for [word], before the random draw. They have
     * the same `pos`, a level within ±1, a different id, different word text and definition text
     * (case-insensitive), and neither word lists the other as a synonym. While fewer than three
     * distinct definitions qualify the level window widens to ±2, ±3, … up to all levels, and then
     * the `pos` rule is dropped. Sorted by id.
     */
    fun candidates(word: Word, all: List<Word>): List<Word> {
        val base = all.filter { compatible(word, it) }.sortedBy { it.id }
        val maxWindow = Rules.MAX_LEVEL - Rules.MIN_LEVEL
        for (window in Rules.DISTRACTOR_LEVEL_WINDOW..maxWindow) {
            val qualified = base.filter { it.pos == word.pos && kotlin.math.abs(it.level - word.level) <= window }
            if (distinctDefinitions(qualified) >= distractorCount) return qualified
        }
        return base
    }

    /**
     * PLACE-003, PLACE-004, SELECT-006 step 4: draws three distractors one at a time, each a
     * uniform pick ([RandomSource.nextInt]) among the remaining [candidates] whose definition
     * differs from those already chosen, then shuffles the four options with Fisher–Yates using
     * the same source. Throws when the word list cannot supply three distinct definitions.
     */
    fun build(word: Word, all: List<Word>, random: RandomSource): Quiz {
        val pool = candidates(word, all)
        val chosen = mutableListOf<Word>()
        val used = mutableSetOf(norm(word.definition))
        repeat(distractorCount) {
            val remaining = pool.filter { norm(it.definition) !in used }
            check(remaining.isNotEmpty()) { "the word list has too few distinct definitions for a question about ${word.id}" }
            val pick = remaining[random.nextInt(remaining.size)]
            chosen += pick
            used += norm(pick.definition)
        }
        val options = (listOf(word) + chosen).toMutableList()
        for (i in options.size - 1 downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = options[i]
            options[i] = options[j]
            options[j] = tmp
        }
        return Quiz(word, options, options.indexOf(word))
    }

    private fun compatible(word: Word, other: Word): Boolean {
        if (other.id == word.id) return false
        if (other.word.equals(word.word, ignoreCase = true)) return false
        if (norm(other.definition) == norm(word.definition)) return false
        if (word.synonyms.any { it.equals(other.word, ignoreCase = true) }) return false
        if (other.synonyms.any { it.equals(word.word, ignoreCase = true) }) return false
        return true
    }

    private fun distinctDefinitions(words: List<Word>): Int = words.mapTo(HashSet()) { norm(it.definition) }.size

    private fun norm(text: String): String = text.trim().lowercase()
}
