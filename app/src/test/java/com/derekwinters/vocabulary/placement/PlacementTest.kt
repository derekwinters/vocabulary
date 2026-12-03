package com.derekwinters.vocabulary.placement

import com.derekwinters.vocabulary.selection.SplitMix64
import com.derekwinters.vocabulary.words.WordFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Requirement IDs refer to docs/spec/placement.md. */
class PlacementTest {

    // PLACE-005: up after right, down after wrong, bounded to 1..15.
    @Test
    fun staircase() {
        assertEquals(5, PlacementStaircase.next(4, true))
        assertEquals(3, PlacementStaircase.next(4, false))
        assertEquals(11, PlacementStaircase.next(10, true))
        assertEquals(13, PlacementStaircase.next(12, true))
        assertEquals(15, PlacementStaircase.next(14, true))
        assertEquals(15, PlacementStaircase.next(15, true))
        assertEquals(14, PlacementStaircase.next(15, false))
        assertEquals(1, PlacementStaircase.next(1, false))
    }

    private fun answers(spec: String): List<PlacementAnswer> =
        spec.trim().split(Regex("\\s+")).map { PlacementAnswer(it.dropLast(1).toInt(), it.last() == '+') }

    // PLACE-009: the worked example gives level 7.
    @Test
    fun workedExample() {
        val example = answers("4+ 5+ 6+ 7- 6+ 7+ 8- 7- 6+ 7+ 8- 7+ 8+ 9- 8- 7+ 8- 7+ 8- 7+")
        assertEquals(20, example.size)
        val estimate = PlacementEstimator.estimate(example)
        assertEquals(7, estimate.level)
        assertEquals(PlacementRuleUsed.THRESHOLD, estimate.rule)
        val byLevel = estimate.tallies.associateBy { it.level }
        assertEquals(LevelTally(7, 8, 6), byLevel[7])
        assertEquals(LevelTally(8, 6, 1), byLevel[8])
        assertEquals(LevelTally(9, 1, 0), byLevel[9])
        assertEquals(LevelTally(6, 3, 3), byLevel[6])
        assertEquals(75, byLevel.getValue(7).percent)
    }

    // PLACE-009: exactly 2/3 passes; a single right answer does not.
    @Test
    fun threshold() {
        assertTrue(LevelTally(5, 3, 2).passes)
        assertFalse(LevelTally(5, 4, 2).passes)
        assertFalse(LevelTally(5, 1, 1).passes)
        assertTrue(LevelTally(5, 2, 2).passes)
    }

    // PLACE-009: no level qualifies: the mean of the levels of the last 12 questions, rounded
    // half up, clamped to 1..15.
    @Test
    fun fallback() {
        val list = answers("2+ " + "3- 4- ".repeat(9) + "3-")
        assertEquals(20, list.size)
        assertTrue(PlacementEstimator.tallies(list).none { it.passes })
        val estimate = PlacementEstimator.estimate(list)
        assertEquals(PlacementRuleUsed.FALLBACK, estimate.rule)
        // The last 12 are six 3s and six 4s: 3.5 rounds half up to 4.
        assertEquals(4, estimate.level)
        // Seven 7s and five 8s average 7.42: 7.
        assertEquals(7, PlacementEstimator.estimate(answers("7- 8- 7- 8- 7- 8- 7- 8- 7- 8- 7- 7-")).level)
        // Only the last 12 count.
        assertEquals(1, PlacementEstimator.estimate(answers("9- ".repeat(8) + "1- ".repeat(12))).level)
    }

    // PLACE-009 invariant: the same pairs always give the same level.
    @Test
    fun pure() {
        val rnd = Random(3)
        repeat(100) {
            val list = List(20) { PlacementAnswer(rnd.nextInt(1, 16), rnd.nextBoolean()) }
            assertEquals(PlacementEstimator.estimate(list), PlacementEstimator.estimate(list.toList()))
            assertTrue(PlacementEstimator.estimate(list).level in 1..15)
        }
    }

    // PLACE-005, PLACE-006 invariant: a 20-question run starts at 4, follows the staircase and
    // never asks a word twice.
    @Test
    fun twentyQuestionsNoRepeats() {
        repeat(30) { seed ->
            val session = PlacementSession(WordFixtures.words, emptySet(), SplitMix64(seed.toLong()))
            val rnd = Random(seed)
            assertEquals(4, session.current!!.askedLevel)
            assertEquals(1, session.current!!.number)
            var expectedLevel = 4
            while (!session.isFinished) {
                val q = session.current!!
                // The fixture has only ten words a level; once a level is used up the pick moves
                // to the nearest level that has words left (a WORD-005 list never runs out).
                val asked = session.answered.map { it.question.quiz.word.id }.toSet()
                val left = WordFixtures.words.count { it.level == expectedLevel && it.id !in asked }
                if (left > 0) assertEquals(expectedLevel, q.askedLevel)
                assertEquals(q.askedLevel, q.quiz.word.level)
                val choice = when (rnd.nextInt(3)) {
                    0 -> q.quiz.correctIndex
                    1 -> null
                    else -> (q.quiz.correctIndex + 1) % 4
                }
                val a = session.answer(choice)
                expectedLevel = PlacementStaircase.next(q.askedLevel, a.correct)
            }
            assertEquals(20, session.answered.size)
            assertEquals(20, session.answered.map { it.question.quiz.word.id }.toSet().size)
            assertEquals((1..20).toList(), session.answered.map { it.question.number })
            assertNull(session.current)
            session.estimate()
        }
    }

    // PLACE-007: "I don't know" is scored exactly as wrong.
    @Test
    fun dontKnowIsWrong() {
        val a = PlacementSession(WordFixtures.words, emptySet(), SplitMix64(5))
        val b = PlacementSession(WordFixtures.words, emptySet(), SplitMix64(5))
        val dontKnow = a.answer(null)
        val wrong = b.answer((b.current!!.quiz.correctIndex + 1) % 4)
        assertFalse(dontKnow.correct)
        assertFalse(wrong.correct)
        assertEquals(a.current!!.askedLevel, b.current!!.askedLevel)
        assertEquals(3, a.current!!.askedLevel)
    }

    // PLACE-006: words never asked in an earlier test are preferred.
    @Test
    fun prefersWordsNotAskedBefore() {
        val level4 = WordFixtures.words.filter { it.level == 4 }.map { it.id }
        val previously = level4.drop(1).toSet()
        repeat(10) { seed ->
            val session = PlacementSession(WordFixtures.words, previously, SplitMix64(seed.toLong()))
            assertEquals(level4.first(), session.current!!.quiz.word.id)
        }
        // All asked before: falls back to any unasked word at the level.
        val all = PlacementSession(WordFixtures.words, level4.toSet(), SplitMix64(1))
        assertTrue(all.current!!.quiz.word.id in level4)
    }

    // PLACE-006: the injected source makes a run repeatable.
    @Test
    fun repeatable() {
        val a = PlacementSession(WordFixtures.words, emptySet(), SplitMix64(11))
        val b = PlacementSession(WordFixtures.words, emptySet(), SplitMix64(11))
        repeat(20) {
            assertEquals(a.current, b.current)
            a.answer(0)
            b.answer(0)
        }
        assertEquals(a.estimate(), b.estimate())
    }

    @Test(expected = IllegalStateException::class)
    fun unfinishedHasNoEstimate() {
        PlacementSession(WordFixtures.words, emptySet(), SplitMix64(1)).estimate()
    }
}
