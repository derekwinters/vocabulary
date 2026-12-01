package com.derekwinters.vocabulary.selection

import com.derekwinters.vocabulary.words.Example
import com.derekwinters.vocabulary.words.PartsOfSpeech
import com.derekwinters.vocabulary.words.Word
import com.derekwinters.vocabulary.words.WordFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Requirement IDs refer to docs/spec/placement.md (PLACE-003, PLACE-004) and selection.md. */
class QuizBuilderTest {

    private fun w(
        id: String,
        level: Int,
        pos: String = PartsOfSpeech.NOUN,
        word: String = id,
        definition: String = "meaning of $id",
        synonyms: List<String> = emptyList(),
    ) = Word(
        id = id, word = word, level = level, zipf = 3.0, pos = pos, ipa = null, definition = definition,
        otherDefinitions = emptyList(), forms = emptyList(), examples = listOf(Example(word)), usageTip = "tip",
        synonyms = synonyms, tags = listOf("casual"), placementEligible = true,
    )

    private val target = w("target", 5)

    // PLACE-004: same pos, level within ±1, different id, word text and definition, no synonym link.
    @Test
    fun everyRule() {
        val all = listOf(
            target,
            w("a", 4), w("b", 5), w("c", 6),
            w("far", 7),
            w("verb", 5, pos = PartsOfSpeech.VERB),
            w("same-text", 5, word = "TARGET"),
            w("same-def", 5, definition = "Meaning of target "),
            w("synonym-of-target", 5, word = "alias"),
            w("lists-target", 5, synonyms = listOf("Target")),
        ).let { list -> list.map { if (it.id == "target") it.copy(synonyms = listOf("alias")) else it } }
        val candidates = QuizBuilder.candidates(all.first { it.id == "target" }, all)
        assertEquals(listOf("a", "b", "c"), candidates.map { it.id })
    }

    // PLACE-004: fewer than three at ±1 widens to ±2, then further.
    @Test
    fun windowWidens() {
        val all = listOf(target, w("a", 4), w("b", 7), w("c", 3), w("d", 9))
        assertEquals(listOf("a", "b", "c"), QuizBuilder.candidates(target, all).map { it.id })
        val wider = listOf(target, w("a", 4), w("d", 9), w("e", 1))
        assertEquals(listOf("a", "d", "e"), QuizBuilder.candidates(target, wider).map { it.id })
    }

    // PLACE-004: still fewer at all levels drops the pos rule.
    @Test
    fun posRuleDropsLast() {
        val all = listOf(target, w("a", 5), w("v1", 5, pos = PartsOfSpeech.VERB), w("v2", 9, pos = PartsOfSpeech.ADVERB))
        assertEquals(listOf("a", "v1", "v2"), QuizBuilder.candidates(target, all).map { it.id })
    }

    // PLACE-004: the window counts distinct definitions, and the options are four distinct texts.
    @Test
    fun distinctDefinitions() {
        val all = listOf(target, w("a", 5, definition = "same"), w("b", 5, definition = "same"), w("c", 5), w("d", 7))
        val candidates = QuizBuilder.candidates(target, all)
        assertEquals(listOf("a", "b", "c", "d"), candidates.map { it.id })
        repeat(50) { seed ->
            val quiz = QuizBuilder.build(target, all, SplitMix64(seed.toLong()))
            assertEquals(4, quiz.options.map { it.definition.lowercase() }.toSet().size)
        }
    }

    // PLACE-003: the word plus three distractors, in random order, the correct index pointing at the word.
    @Test
    fun quizShape() {
        val words = WordFixtures.words
        val word = WordFixtures.word("admire")
        val positions = HashSet<Int>()
        repeat(40) { seed ->
            val quiz = QuizBuilder.build(word, words, SplitMix64(seed.toLong()))
            assertEquals(4, quiz.options.size)
            assertEquals(word, quiz.options[quiz.correctIndex])
            assertEquals(4, quiz.options.map { it.id }.toSet().size)
            assertTrue(quiz.isCorrect(quiz.correctIndex))
            assertFalse(quiz.isCorrect(null))
            positions += quiz.correctIndex
        }
        assertEquals(setOf(0, 1, 2, 3), positions)
    }

    // SELECT-006: the same source gives the same question.
    @Test
    fun repeatable() {
        val word = WordFixtures.word("ability")
        val a = QuizBuilder.build(word, WordFixtures.words, SplitMix64(99))
        val b = QuizBuilder.build(word, WordFixtures.words, SplitMix64(99))
        assertEquals(a, b)
    }
}
