package com.derekwinters.vocabulary.selection

import com.derekwinters.vocabulary.rules.Rules
import kotlinx.serialization.Serializable

/**
 * SELECT-011: one register tag's familiarity in a draw: [answered] words carrying it, [known] of
 * them marked "I already knew this" (TODAY-014), and the [offset] it gave the target level.
 * Stored with the trace (SELECT-009, WHY-008).
 */
@Serializable
data class RegisterUse(
    val tag: String,
    val answered: Int,
    val known: Int,
    val offset: Int,
)

/** SELECT-011: an answered word of the day or practice word, by its current tags (WORD-011). */
data class RegisterAnswer(
    val wordTags: List<String>,
    val known: Boolean,
)

/**
 * SELECT-011, SELECT-012: register familiarity. Pure and deterministic: the same answers give the
 * same offsets.
 *
 * SELECT-012 invariant: an offset only shifts a word's own target up; it never removes a word.
 */
object RegisterFamiliarity {

    /** SELECT-011: each register tag in [registerTags], by id, with its counts and offset. */
    fun compute(registerTags: Collection<String>, answers: List<RegisterAnswer>): List<RegisterUse> =
        registerTags.distinct().sorted().map { tag ->
            val with = answers.filter { tag in it.wordTags }
            val known = with.count { it.known }
            RegisterUse(tag, with.size, known, offset(with.size, known))
        }

    /**
     * SELECT-011: [Rules.REGISTER_OFFSET] when at least [Rules.REGISTER_MIN_ANSWERS] were answered
     * and the knew-it rate is at least 1/2, compared exactly; 0 otherwise. Never above
     * [Rules.REGISTER_OFFSET].
     */
    fun offset(answered: Int, known: Int): Int {
        val familiar = answered >= Rules.REGISTER_MIN_ANSWERS &&
            known.toLong() * Rules.REGISTER_FAMILIAR_DENOMINATOR >= answered.toLong() * Rules.REGISTER_FAMILIAR_NUMERATOR
        return if (familiar) Rules.REGISTER_OFFSET else 0
    }

    /** SELECT-011: a word's register offset, the largest of its tags' offsets; 0 with none. */
    fun wordOffset(tags: List<String>, offsets: Map<String, Int>): Int =
        tags.maxOfOrNull { (offsets[it] ?: 0).coerceIn(0, Rules.REGISTER_OFFSET) } ?: 0

    /**
     * WHY-008: the register that gave a word its [offset] (the first by tag id when several tie),
     * or null when the offset is 0.
     */
    fun register(tags: List<String>, registers: List<RegisterUse>, offset: Int): RegisterUse? {
        if (offset <= 0) return null
        val byTag = registers.associateBy { it.tag }
        return tags.mapNotNull { byTag[it] }.filter { it.offset == offset }.minByOrNull { it.tag }
    }
}
