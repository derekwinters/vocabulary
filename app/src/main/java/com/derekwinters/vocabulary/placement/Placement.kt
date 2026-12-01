package com.derekwinters.vocabulary.placement

import com.derekwinters.vocabulary.rules.Rules
import com.derekwinters.vocabulary.selection.Quiz
import com.derekwinters.vocabulary.selection.QuizBuilder
import com.derekwinters.vocabulary.selection.RandomSource
import com.derekwinters.vocabulary.words.Word
import kotlin.math.abs

/** PLACE-005: the staircase. */
object PlacementStaircase {
    /** One level up after a right answer, one down after a wrong one or "I don't know", within 1..10. */
    fun next(level: Int, correct: Boolean): Int = Rules.clampLevel(if (correct) level + 1 else level - 1)
}

/** One answered placement question as the estimator sees it: the level asked at, and right or not. */
data class PlacementAnswer(
    val askedLevel: Int,
    val correct: Boolean,
)

/** PLACE-009: questions asked and answered right at one level. */
data class LevelTally(
    val level: Int,
    val asked: Int,
    val correct: Int,
) {
    /** Whole percent, rounded half up. */
    val percent: Int get() = if (asked == 0) 0 else (correct * 200 + asked) / (asked * 2)

    /** PLACE-009 step 2: asked at least twice with at least 2/3 right (compared exactly). */
    val passes: Boolean
        get() = asked >= Rules.PLACEMENT_MIN_ASKED &&
            correct * Rules.PLACEMENT_PASS_DENOMINATOR >= asked * Rules.PLACEMENT_PASS_NUMERATOR
}

/** Which PLACE-009 rule gave the level (WHY-005). */
enum class PlacementRuleUsed { THRESHOLD, FALLBACK }

/** PLACE-009: the placed level, the rule that gave it, and the per-level table. */
data class PlacementEstimate(
    val level: Int,
    val rule: PlacementRuleUsed,
    val tallies: List<LevelTally>,
)

/**
 * PLACE-009: the placed level from the (level, correct) pairs.
 *
 * PLACE-009 invariant: a pure function of the pairs; changing it bumps
 * [Rules.PLACEMENT_ALGORITHM_VERSION].
 */
object PlacementEstimator {

    /** Every level asked, ascending. */
    fun tallies(answers: List<PlacementAnswer>): List<LevelTally> =
        answers.groupBy { it.askedLevel }.toSortedMap().map { (level, rows) ->
            LevelTally(level, rows.size, rows.count { it.correct })
        }

    fun estimate(answers: List<PlacementAnswer>): PlacementEstimate {
        val tallies = tallies(answers)
        val best = tallies.filter { it.passes }.maxOfOrNull { it.level }
        if (best != null) return PlacementEstimate(best, PlacementRuleUsed.THRESHOLD, tallies)
        val last = answers.takeLast(Rules.PLACEMENT_FALLBACK_LAST)
        if (last.isEmpty()) return PlacementEstimate(Rules.PLACEMENT_START_LEVEL, PlacementRuleUsed.FALLBACK, tallies)
        // Mean of the levels, rounded half up, in integers: floor(sum / n + 1/2) = (2·sum + n) div (2n).
        val sum = last.sumOf { it.askedLevel }
        val mean = (2 * sum + last.size) / (2 * last.size)
        return PlacementEstimate(Rules.clampLevel(mean), PlacementRuleUsed.FALLBACK, tallies)
    }
}

/** One placement question (PLACE-003): its 1-based [number], the level it is asked at, the quiz. */
data class PlacementQuestion(
    val number: Int,
    val askedLevel: Int,
    val quiz: Quiz,
)

/** An answered placement question; [chosenOption] null is "I don't know" (PLACE-007). */
data class AnsweredPlacementQuestion(
    val question: PlacementQuestion,
    val chosenOption: Int?,
    val correct: Boolean,
)

/**
 * PLACE-005 to PLACE-008: one run of the placement test, held in memory. Nothing is stored until
 * the repository finishes it; stopping simply drops the session (PLACE-008, PLACE-012).
 *
 * PLACE-006: the word for a question at level *L* is drawn uniformly (by [random], injected) from
 * placement-eligible words at *L* not yet asked in this test, preferring words never asked in an
 * earlier test ([previouslyAsked]).
 *
 * PLACE-006 invariant: no word is asked twice in one test.
 */
class PlacementSession(
    private val words: List<Word>,
    private val previouslyAsked: Set<String>,
    private val random: RandomSource,
    val questionCount: Int = Rules.PLACEMENT_QUESTIONS,
    startLevel: Int = Rules.PLACEMENT_START_LEVEL,
) {
    private val askedIds = HashSet<String>()
    private val _answered = mutableListOf<AnsweredPlacementQuestion>()
    private var nextLevel = Rules.clampLevel(startLevel)

    /** The questions answered so far, in order. */
    val answered: List<AnsweredPlacementQuestion> get() = _answered

    /** The question on screen; null once all [questionCount] are answered. */
    var current: PlacementQuestion? = ask(1, nextLevel)
        private set

    val isFinished: Boolean get() = current == null

    /**
     * PLACE-005, PLACE-007: answers the current question with option [chosenOption] (0 to 3) or
     * null for "I don't know", which is scored exactly as wrong, and moves on at once (PLACE-008).
     */
    fun answer(chosenOption: Int?): AnsweredPlacementQuestion {
        val question = checkNotNull(current) { "the test is finished" }
        require(chosenOption == null || chosenOption in question.quiz.options.indices) { "no option $chosenOption" }
        val correct = question.quiz.isCorrect(chosenOption)
        val answered = AnsweredPlacementQuestion(question, chosenOption, correct)
        _answered += answered
        nextLevel = PlacementStaircase.next(question.askedLevel, correct)
        current = if (_answered.size >= questionCount) null else ask(_answered.size + 1, nextLevel)
        return answered
    }

    /** PLACE-009: the result; only once the test is finished. */
    fun estimate(): PlacementEstimate {
        check(isFinished) { "the test is not finished" }
        return PlacementEstimator.estimate(_answered.map { PlacementAnswer(it.question.askedLevel, it.correct) })
    }

    private fun ask(number: Int, level: Int): PlacementQuestion {
        val word = pickWord(level)
        askedIds += word.id
        return PlacementQuestion(number, word.level, QuizBuilder.build(word, words, random))
    }

    /**
     * PLACE-006. A list that meets WORD-005 always has an unasked eligible word at every level;
     * for a smaller list (tests, a broken release list) the pick falls back to any unasked word at
     * the level, then to the nearest level that has one, and the question is asked at that level.
     */
    private fun pickWord(level: Int): Word {
        val unasked = words.filter { it.id !in askedIds }
        val eligible = unasked.filter { it.level == level && it.placementEligible }.sortedBy { it.id }
        val pool = eligible.filter { it.id !in previouslyAsked }.ifEmpty { eligible }
            .ifEmpty { unasked.filter { it.level == level }.sortedBy { it.id } }
            .ifEmpty {
                val nearest = unasked.minWithOrNull(compareBy<Word>({ abs(it.level - level) }, { it.level }))
                    ?: error("the word list has no word left to ask")
                unasked.filter { it.level == nearest.level }.sortedBy { it.id }
            }
        return pool[random.nextInt(pool.size)]
    }
}
