package com.derekwinters.vocabulary.selection

import com.derekwinters.vocabulary.rules.Rules
import com.derekwinters.vocabulary.words.Word
import com.derekwinters.vocabulary.words.WordFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

/** Requirement IDs refer to docs/spec/selection.md. */
class SelectionEngineTest {

    private val date = LocalDate.of(2026, 12, 4)
    private val words = WordFixtures.words

    private fun input(
        level: Int = 4,
        lastShown: Map<String, LocalDate> = emptyMap(),
        placementCorrect: Set<String> = emptySet(),
        tagWeights: Map<String, Double> = emptyMap(),
        purpose: String = "daily",
        on: LocalDate = date,
        list: List<Word> = words,
        registers: List<RegisterUse> = emptyList(),
    ) = SelectionInput(
        installId = "install-1", date = on, purpose = purpose, level = level, levelScore = level + 0.2,
        words = list, lastShown = lastShown, placementCorrect = placementCorrect, tagWeights = tagWeights,
        registers = registers,
    )

    private val registerTags = listOf("casual", "formal", "slang", "written")

    /** SELECT-011: [familiar] registers at offset 1 (8 of 10 known), the rest at 0 (1 of 10). */
    private fun registers(vararg familiar: String): List<RegisterUse> = registerTags.map {
        if (it in familiar) RegisterUse(it, 10, 8, Rules.REGISTER_OFFSET) else RegisterUse(it, 10, 1, 0)
    }

    // SELECT-001: T = clamp(L + 1, 1, 15); the range is T ± 1 within 1..15.
    @Test
    fun targetAndRange() {
        assertEquals(5, SelectionEngine.targetLevel(4))
        assertEquals(11, SelectionEngine.targetLevel(10))
        assertEquals(13, SelectionEngine.targetLevel(12))
        assertEquals(15, SelectionEngine.targetLevel(15))
        assertEquals(2, SelectionEngine.targetLevel(1))
        assertEquals(4..6, SelectionEngine.levelRange(5))
        assertEquals(9..11, SelectionEngine.levelRange(10))
        assertEquals(11..13, SelectionEngine.levelRange(12))
        assertEquals(14..15, SelectionEngine.levelRange(15))
        assertEquals(1..3, SelectionEngine.levelRange(2))
    }

    // SELECT-004: levelFit and the geometric mean of tag weights.
    @Test
    fun factors() {
        assertEquals(1.0, SelectionEngine.levelFit(5, 5), 0.0)
        assertEquals(0.5, SelectionEngine.levelFit(6, 5), 0.0)
        assertEquals(0.5, SelectionEngine.levelFit(4, 5), 0.0)
        assertEquals(1.0, SelectionEngine.tagFactor(listOf("a", "b"), emptyMap()), 1e-12)
        assertEquals(Math.sqrt(1.5 * 0.25), SelectionEngine.tagFactor(listOf("a", "b"), mapOf("a" to 1.5, "b" to 0.25)), 1e-12)
        assertEquals(Math.cbrt(0.5), SelectionEngine.tagFactor(listOf("a", "b", "c"), mapOf("a" to 0.5)), 1e-12)
    }

    // SELECT-004, SELECT-012: levelFit is 0.25 two levels off the word's own target.
    @Test
    fun levelFitFar() {
        assertEquals(Rules.LEVEL_FIT_FAR, SelectionEngine.levelFit(4, 6), 0.0)
        assertEquals(Rules.LEVEL_FIT_FAR, SelectionEngine.levelFit(8, 6), 0.0)
        assertEquals(6, SelectionEngine.ownTarget(5, 1))
        assertEquals(Rules.MAX_LEVEL, SelectionEngine.ownTarget(Rules.MAX_LEVEL, 1))
        assertTrue(SelectionEngine.isInRange(7, 5, 1))
        assertFalse(SelectionEngine.isInRange(7, 5, 0))
        assertTrue(SelectionEngine.isInRange(4, 5, 1))
    }

    // SELECT-012: a familiar register (formal) at T = 5 aims its words at 6: formal words at 7 join
    // the pool, formal words at 4 stay with levelFit 0.25, other registers are unchanged.
    @Test
    fun familiarRegisterShiftsItsWords() {
        val t = SelectionEngine.select(input(level = 4, registers = registers("formal")))!!.trace
        // 30 words at 4..6 plus the 7 formal words at 7. Sum: at 4, 3 formal × 0.25 + 7 × 0.5;
        // at 5, 5 formal × 0.5 + 5 × 1.0; at 6, 5 formal × 1.0 + 5 × 0.5; at 7, 7 formal × 0.5.
        assertEquals(37, t.poolSize)
        assertEquals(22.75, t.scoreSum, 1e-9)
        assertEquals(registers("formal"), t.registers)
        val all = SelectionEngine.select(input(level = 4, registers = registers("formal"), list = words.filter { it.id in setOf("abdicate", "acclaim", "abhorrent", "abstain", "alibi") }))!!.trace
        val byId = all.candidates.associateBy { it.word.id }
        assertEquals(0.5, byId.getValue("abdicate").levelFit, 0.0) // formal 7, new to the pool
        assertEquals(0.25, byId.getValue("acclaim").levelFit, 0.0) // formal 4
        assertEquals(1.0, byId.getValue("abhorrent").levelFit, 0.0) // formal 6, its own target
        assertEquals(0.5, byId.getValue("abstain").levelFit, 0.0) // formal 5
        assertEquals(1.0, byId.getValue("alibi").levelFit, 0.0) // casual 5, T
        assertEquals(1, byId.getValue("abdicate").registerOffset)
        assertEquals(0, byId.getValue("alibi").registerOffset)
        // A casual word at 7 does not join.
        val casualSeven = SelectionEngine.select(input(level = 4, registers = registers("formal"), list = words.filter { it.id == "aggravation" }))
        assertNull(casualSeven)
    }

    // SELECT-012 invariant: with any registers familiar, every word of the level range is still in
    // the pool with levelFit at least 0.25; words above it join only for a familiar register.
    @Test
    fun familiarityShiftsNeverExcludes() {
        for (level in Rules.MIN_LEVEL until Rules.MAX_LEVEL) {
            val target = SelectionEngine.targetLevel(level)
            val range = SelectionEngine.levelRange(target)
            val base = words.filter { it.level in range }
            for (familiar in listOf(emptyList(), listOf("formal"), registerTags)) {
                val uses = registers(*familiar.toTypedArray())
                val t = SelectionEngine.select(input(level = level, registers = uses))!!.trace
                val offsets = uses.associate { it.tag to it.offset }
                val added = words.filter { w ->
                    w.level !in range && w.tags.any { it in familiar } &&
                        w.level in SelectionEngine.levelRange(SelectionEngine.ownTarget(target, RegisterFamiliarity.wordOffset(w.tags, offsets)))
                }
                assertEquals("level $level, $familiar", base.size + added.size, t.poolSize)
                assertTrue(added.all { it.level > range.last })
                for (w in base) {
                    val own = SelectionEngine.ownTarget(target, RegisterFamiliarity.wordOffset(w.tags, offsets))
                    assertTrue(SelectionEngine.levelFit(w.level, own) >= Rules.LEVEL_FIT_FAR)
                }
                assertTrue(t.candidates.all { it.score > 0 && it.probability > 0 })
                if (familiar.isEmpty()) assertTrue(added.isEmpty())
            }
        }
    }

    // SELECT-010: with no familiar register (none listed, or all at offset 0) the draw is version 4's.
    @Test
    fun noFamiliarRegisterDrawsAsBefore() {
        repeat(20) { d ->
            val on = date.plusDays(d.toLong())
            val plain = SelectionEngine.select(input(on = on, level = 5))!!
            val zero = SelectionEngine.select(input(on = on, level = 5, registers = registers()))!!
            assertEquals(plain.quiz, zero.quiz)
            assertEquals(plain.trace.r, zero.trace.r, 0.0)
            assertEquals(plain.trace.candidates, zero.trace.candidates)
            assertEquals(plain.trace.scoreSum, zero.trace.scoreSum, 0.0)
        }
    }

    // SELECT-005: a recycled word's novelty is clamp(d / 180, 0.1, 1.0).
    @Test
    fun recycledNovelty() {
        assertEquals(0.1, SelectionEngine.recycledNovelty(date.minusDays(3), date), 0.0)
        assertEquals(0.5, SelectionEngine.recycledNovelty(date.minusDays(90), date), 1e-12)
        assertEquals(1.0, SelectionEngine.recycledNovelty(date.minusDays(400), date), 0.0)
    }

    // SELECT-002, SELECT-009: the pool is the unshown words in range; the trace says so.
    @Test
    fun poolAndTrace() {
        val shown = mapOf("abnormal" to date.minusDays(1), "able" to date.minusDays(2))
        val s = SelectionEngine.select(input(level = 2, lastShown = shown))!!
        val t = s.trace
        assertEquals(3, t.targetLevel)
        assertEquals(2, t.rangeMin)
        assertEquals(4, t.rangeMax)
        assertEquals(29, t.poolSize)
        assertFalse(t.poolExhausted)
        assertEquals(Rules.SELECTION_ALGORITHM_VERSION, t.algorithmVersion)
        assertEquals(2, t.level)
        assertEquals(2.2, t.levelScore, 0.0)
        assertTrue(s.quiz.word.id !in shown)
        assertTrue(s.quiz.word.level in 2..4)
        // Sum: 9 at the target (1.0 each, abnormal shown; able is level 1, outside the range) and 20 off by one (0.5 each).
        assertEquals(19.0, t.scoreSum, 1e-9)
    }

    // SELECT-006: the draw is the first word by id whose running total exceeds r × sum.
    @Test
    fun drawFollowsTheSpec() {
        for (day in 0L until 30L) {
            val on = date.plusDays(day)
            val s = SelectionEngine.select(input(on = on))!!
            val seed = Seeds.seed("install-1", on, "daily")
            val r = SplitMix64(seed).nextDouble()
            assertEquals(seed, s.trace.seed)
            assertEquals(r, s.trace.r, 0.0)
            val pool = words.filter { it.level in 4..6 }.sortedBy { it.id }
            val scores = pool.map { if (it.level == 5) 1.0 else 0.5 }
            var running = 0.0
            var expected = pool.last().id
            for (i in pool.indices) {
                running += scores[i]
                if (running > r * scores.sum()) {
                    expected = pool[i].id
                    break
                }
            }
            assertEquals(expected, s.quiz.word.id)
        }
    }

    // SELECT-006: a fixed seed gives a fixed word; recomputing gives the same word and options.
    @Test
    fun fixedSeedGivesAFixedWord() {
        val a = SelectionEngine.select(input())!!
        val b = SelectionEngine.select(input())!!
        assertEquals(a, b)
        // Regression vector (unchanged since algorithm version 1) on the fixture: r = 0.02928… and the sum is
        // 20, so the draw takes the first word by id whose running total passes 0.586: the
        // first id, aback (level 6), scores 0.5; the second, abbreviated, is at the target level
        // and takes the total to 1.5.
        assertEquals(0.029280485929241595, a.trace.r, 0.0)
        assertEquals("abbreviated", a.quiz.word.id)
        val practice = SelectionEngine.select(input(purpose = "practice-1"))!!
        assertTrue(practice.trace.seed != a.trace.seed)
    }

    // SELECT-003: an empty pool falls back to the 20 least recently shown words (ties by id),
    // with recycled novelty.
    @Test
    fun exhaustedPool() {
        val inRange = words.filter { it.level in 4..6 }.sortedBy { it.id }
        val shown = inRange.mapIndexed { i, w -> w.id to date.minusDays(if (i < 5) 200L else 10L + i) }.toMap()
        val s = SelectionEngine.select(input(lastShown = shown))!!
        val t = s.trace
        assertTrue(t.poolExhausted)
        assertEquals(20, t.poolSize)
        val expectedPool = inRange.sortedWith(compareBy<Word>({ shown.getValue(it.id) }, { it.id })).take(20).map { it.id }.toSet()
        assertTrue(s.quiz.word.id in expectedPool)
        val oldest = t.candidates.first { it.word.id == inRange[0].id }
        assertEquals(1.0, oldest.noveltyFactor, 0.0)
        assertTrue(t.candidates.all { it.noveltyFactor in 0.1..1.0 })
    }

    // SELECT-005: a word answered right in placement has novelty 0.5.
    @Test
    fun placementCorrectHalvesNovelty() {
        val t = SelectionEngine.select(input(placementCorrect = setOf("abbreviated")))!!.trace
        val vague = t.candidates.firstOrNull { it.word.id == "abbreviated" }
        val all = t.candidates.associateBy { it.word.id }
        if (vague != null) assertEquals(0.5, vague.noveltyFactor, 0.0)
        assertTrue(all.values.filter { it.word.id != "abbreviated" }.all { it.noveltyFactor == 1.0 })
        assertEquals(19.5, t.scoreSum, 1e-9)
    }

    // SELECT-009: top 10 by score (ties by id) plus the chosen word; probabilities are score ÷ sum.
    @Test
    fun traceCandidates() {
        repeat(40) { d ->
            val s = SelectionEngine.select(input(on = date.plusDays(d.toLong()), level = 6))!!
            val t = s.trace
            val top = t.candidates.take(10)
            assertEquals(top.sortedWith(compareByDescending<Candidate> { it.score }.thenBy { it.word.id }), top)
            assertEquals((1..10).toList(), top.map { it.poolRank })
            assertTrue(t.candidates.any { it.word.id == s.quiz.word.id })
            assertEquals(s.quiz.word.id, t.chosen.word.id)
            assertTrue(t.candidates.size == 10 || (t.candidates.size == 11 && t.candidates.last() == t.chosen))
            t.candidates.forEach { assertEquals(it.score / t.scoreSum, it.probability, 1e-12) }
        }
    }

    // SELECT-009: probabilities over the whole pool sum to 1 (a pool of ten is listed whole).
    @Test
    fun probabilitiesSumToOne() {
        val small = words.filter { it.level == 15 }
        val t = SelectionEngine.select(input(level = 14, list = small))!!.trace
        assertEquals(14..15, t.rangeMin..t.rangeMax)
        assertEquals(10, t.poolSize)
        assertEquals(10, t.candidates.size)
        assertEquals(1.0, t.candidates.sumOf { it.probability }, 1e-12)
    }

    // SELECT-005 invariant: with tag weights anywhere between the floor and the cap, every pool
    // word has a probability above zero.
    @Test
    fun tagsSteerNeverExclude() {
        val tags = WordFixtures.dataset.tags.map { it.id }
        val rnd = Random(1)
        repeat(200) {
            val weights = tags.associateWith { if (rnd.nextBoolean()) Rules.TAG_WEIGHT_FLOOR else rnd.nextDouble(Rules.TAG_WEIGHT_FLOOR, Rules.TAG_WEIGHT_CAP) }
            val t = SelectionEngine.select(input(tagWeights = weights, level = rnd.nextInt(1, 11)))!!.trace
            assertTrue(t.candidates.all { it.score > 0 && it.probability > 0 })
            assertTrue(t.scoreSum > 0)
        }
    }

    // SELECT-004: tag weights steer: a heavier tag raises its words' scores.
    @Test
    fun tagWeightsAreUsed() {
        val t = SelectionEngine.select(input(tagWeights = mapOf("law" to 1.5)))!!.trace
        // alibi (level 5, the target) carries law and casual.
        val alibi = t.candidates.first { it.word.id == "alibi" }
        assertEquals(1.5, alibi.tags.first { it.tag == "law" }.weight, 0.0)
        assertEquals(Math.sqrt(1.5), alibi.tagFactor, 1e-12)
        assertEquals(1, alibi.poolRank)
        assertEquals(1.5, t.tagWeights["law"]!!, 0.0)
        assertEquals(1.0, t.tagWeights["casual"]!!, 0.0)
    }

    // TODAY-007: no word in range at all gives no selection.
    @Test
    fun emptyListSelectsNothing() = assertNull(SelectionEngine.select(input(list = emptyList())))
}
