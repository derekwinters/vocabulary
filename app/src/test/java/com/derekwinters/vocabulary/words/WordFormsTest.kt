package com.derekwinters.vocabulary.words

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Requirement IDs refer to docs/spec/words.md (WORD-004: finding the word in a sentence). */
class WordFormsTest {

    private fun found(text: String, word: String, forms: List<String> = emptyList()): String? =
        WordForms.findOccurrence(text, word, forms)?.let { text.substring(it.first, it.last + 1) }

    // WORD-004: the headword itself, any case.
    @Test
    fun headword() {
        assertEquals("Help", found("Help me out.", "help"))
        assertEquals(0..3, WordForms.findOccurrence("Help me out.", "help"))
    }

    // WORD-004: regular inflections and their spelling changes.
    @Test
    fun regularInflections() {
        assertEquals("helped", found("She helped us.", "help"))
        assertEquals("helping", found("Thanks for helping.", "help"))
        assertEquals("boxes", found("Two boxes.", "box"))
        assertEquals("worries", found("He worries.", "worry"))
        assertEquals("worried", found("I was worried.", "worry"))
        assertEquals("making", found("We're making soup.", "make"))
        assertEquals("dawdled", found("They dawdled.", "dawdle"))
        assertEquals("stopped", found("It stopped.", "stop"))
        assertEquals("travelled", found("I travelled.", "travel"))
        assertEquals("bigger", found("A bigger one.", "big"))
        assertEquals("happiest", found("The happiest day.", "happy"))
        assertEquals("dying", found("The battery is dying.", "die"))
        assertEquals("cheaper", found("It's cheaper.", "cheap"))
    }

    // WORD-004: irregular forms only count when listed.
    @Test
    fun irregularForms() {
        assertNull(found("We ate early.", "eat"))
        assertEquals("ate", found("We ate early.", "eat", listOf("ate", "eaten")))
        assertEquals("eaten", found("Have you eaten?", "eat", listOf("ate", "eaten")))
    }

    // WORD-004: whole words only.
    @Test
    fun wholeWordsOnly() {
        assertNull(found("What a treat.", "eat"))
        assertNull(found("Heating is on.", "eat"))
        assertEquals("eat", found("Let's eat-in tonight.", "eat"))
        assertEquals("help", found("\"help\"", "help"))
    }

    // WORD-004: the first whole-word occurrence wins ("helpers" is not an inflection of help).
    @Test
    fun firstWholeWordOccurrence() {
        assertEquals(12..15, WordForms.findOccurrence("The helpers help.", "help"))
        assertEquals(6..12, WordForms.findOccurrence("I was busiest.", "busy"))
    }

    // WORD-004: multi-word headwords match as a phrase.
    @Test
    fun phrase() {
        assertEquals("spending plan", found("Make a spending plan.", "spending plan"))
        assertEquals("spending plans", found("Our spending plans.", "spending plan"))
    }

    // WORD-004: the definition check is whole-word, any case.
    @Test
    fun containsWholeWord() {
        assertTrue(WordForms.containsWholeWord("Busy all day", "busy"))
        assertTrue(WordForms.containsWholeWord("so, busy.", "busy"))
        assertFalse(WordForms.containsWholeWord("a busybody", "busy"))
        assertFalse(WordForms.containsWholeWord("to take food in", "eat"))
        assertTrue(WordForms.containsWholeWord("to eat, eat again", "eat"))
        assertFalse(WordForms.containsWholeWord("anything", ""))
    }

    @Test
    fun inflectionSet() {
        val set = WordForms.regularInflections("Worry")
        assertTrue(set.containsAll(listOf("worry", "worries", "worried", "worrier", "worriest", "worrying")))
        assertTrue(WordForms.regularInflections("play").contains("played"))
        assertFalse(WordForms.regularInflections("play").contains("plaied"))
    }
}
