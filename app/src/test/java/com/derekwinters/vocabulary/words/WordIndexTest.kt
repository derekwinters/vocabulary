package com.derekwinters.vocabulary.words

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Requirement IDs refer to docs/spec/words.md. */
class WordIndexTest {

    private fun word(id: String, text: String, pos: String) = Word(
        id = id, word = text, level = 3, zipf = 4.3, pos = pos, ipa = null, definition = "d $id",
        otherDefinitions = emptyList(), forms = emptyList(), examples = listOf(Example(text)),
        usageTip = "tip", synonyms = emptyList(), tags = listOf("casual"), placementEligible = true,
    )

    private val index = WordIndex(
        listOf(
            word("run-v", "run", PartsOfSpeech.VERB),
            word("run-n", "run", PartsOfSpeech.NOUN),
            word("cozy-adj-2", "Cozy", PartsOfSpeech.ADJECTIVE),
        ),
    )

    // WORD-011: the id wins when it exists.
    @Test
    fun byId() = assertEquals("run-n", index.resolve("run-n", "anything", "verb")?.id)

    // WORD-011: then word + pos, case-insensitive.
    @Test
    fun byWordAndPos() {
        assertEquals("run-v", index.resolve("old-run", "RUN", "verb")?.id)
        assertEquals("cozy-adj-2", index.resolve("cozy-adj", "cozy", "adjective")?.id)
    }

    // WORD-011: then word alone, only when exactly one word has that text.
    @Test
    fun byWordAloneOnlyWhenUnique() {
        assertEquals("cozy-adj-2", index.resolve("cozy-x", "cozy", "noun")?.id)
        assertNull(index.resolve("run-x", "run", "adverb"))
    }

    // WORD-011: no match at all.
    @Test
    fun unmatched() {
        assertNull(index.resolve("gone-n", "gone", "noun"))
        assertNull(index.resolve(WordSnapshot("gone-n", "gone", "noun", 2, "d")))
    }
}
