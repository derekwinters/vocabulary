package com.derekwinters.vocabulary.selection

import com.derekwinters.vocabulary.rules.Rules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Requirement IDs refer to docs/spec/selection.md. */
class RegisterFamiliarityTest {

    private fun answers(tag: String, answered: Int, known: Int): List<RegisterAnswer> =
        List(answered) { i -> RegisterAnswer(listOf("work", tag), known = i < known) }

    // SELECT-011: familiar from the minimum sample on, at a knew-it rate of at least 1/2, exactly.
    @Test
    fun offsetNeedsTheSampleAndTheRate() {
        val min = Rules.REGISTER_MIN_ANSWERS
        assertEquals(0, RegisterFamiliarity.offset(min - 1, min - 1))
        assertEquals(Rules.REGISTER_OFFSET, RegisterFamiliarity.offset(min, (min + 1) / 2))
        assertEquals(Rules.REGISTER_OFFSET, RegisterFamiliarity.offset(10, 5))
        assertEquals(0, RegisterFamiliarity.offset(10, 4))
        assertEquals(0, RegisterFamiliarity.offset(0, 0))
        assertEquals(Rules.REGISTER_OFFSET, RegisterFamiliarity.offset(1000, 1000))
    }

    // SELECT-011: every register tag is listed, by id, with its counts; other tags do not count.
    @Test
    fun computeCountsEachRegister() {
        val list = answers("formal", 6, 4) + answers("casual", 8, 1) + RegisterAnswer(listOf("work"), known = true)
        val uses = RegisterFamiliarity.compute(listOf("written", "formal", "casual", "slang"), list)
        assertEquals(
            listOf(
                RegisterUse("casual", 8, 1, 0),
                RegisterUse("formal", 6, 4, Rules.REGISTER_OFFSET),
                RegisterUse("slang", 0, 0, 0),
                RegisterUse("written", 0, 0, 0),
            ),
            uses,
        )
        // Deterministic: the same answers give the same offsets.
        assertEquals(uses, RegisterFamiliarity.compute(listOf("casual", "formal", "slang", "written"), list.reversed()))
    }

    // SELECT-011: a word's offset is the largest of its registers'; 0 with none; never above the bound.
    @Test
    fun wordOffsetIsTheLargest() {
        val offsets = mapOf("casual" to 0, "slang" to 1)
        assertEquals(1, RegisterFamiliarity.wordOffset(listOf("casual", "slang"), offsets))
        assertEquals(0, RegisterFamiliarity.wordOffset(listOf("casual", "work"), offsets))
        assertEquals(0, RegisterFamiliarity.wordOffset(emptyList(), offsets))
        assertEquals(Rules.REGISTER_OFFSET, RegisterFamiliarity.wordOffset(listOf("slang"), mapOf("slang" to 9)))
    }

    // WHY-008: the register that gave the offset, the first by id when several tie.
    @Test
    fun registerThatGaveTheOffset() {
        val uses = listOf(RegisterUse("casual", 6, 3, 1), RegisterUse("slang", 5, 5, 1), RegisterUse("formal", 9, 0, 0))
        assertEquals("casual", RegisterFamiliarity.register(listOf("slang", "casual"), uses, 1)?.tag)
        assertNull(RegisterFamiliarity.register(listOf("formal"), uses, 0))
    }
}
