package com.derekwinters.vocabulary.why

import com.derekwinters.vocabulary.data.LevelEventEntity
import com.derekwinters.vocabulary.data.LevelEventSource
import com.derekwinters.vocabulary.data.PlacementEntity
import com.derekwinters.vocabulary.data.PlacementQuestionEntity
import com.derekwinters.vocabulary.data.PlacementRule
import com.derekwinters.vocabulary.data.PlacementSource
import com.derekwinters.vocabulary.data.SelectionTraceEntity
import com.derekwinters.vocabulary.data.TraceCandidateEntity
import com.derekwinters.vocabulary.data.VoteEntity
import com.derekwinters.vocabulary.data.WordRecordEntity
import com.derekwinters.vocabulary.data.answered
import com.derekwinters.vocabulary.rules.Rules
import com.derekwinters.vocabulary.selection.RegisterFamiliarity
import com.derekwinters.vocabulary.selection.SelectionEngine
import com.derekwinters.vocabulary.steering.TagWeights
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import kotlin.math.abs

/**
 * Number formatting for the "How it works" screens (WHY-003 to WHY-006): a fixed number of
 * decimals, rounded half up, with trailing zeros dropped ("0.5", "1.08", "1.5"). The decimal point
 * is always a dot, so the formulas read the same in every locale.
 */
object WhyNumbers {
    fun num(x: Double, decimals: Int = 2): String =
        BigDecimal.valueOf(x).setScale(decimals, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

    /** A probability (0..1) as a percentage with one decimal: 0.031 is "3.1%". */
    fun percent(p: Double): String = num(p * 100, 1) + "%"

    /** SELECT-006: the 64-bit seed, unsigned, as stored. */
    fun seed(seed: Long): String = java.lang.Long.toUnsignedString(seed)
}

/** WHY-002 invariant: the transparency screens never spoil an unanswered word. */
object TraceLock {
    /** The message an unanswered word's trace shows instead of opening (WHY-002). */
    const val MESSAGE = "Answer today's word to see why it was chosen"

    /**
     * A trace is locked while the word it chose is unanswered, today or on an earlier day. A trace
     * with no stored word ([record] null) has nothing to spoil and opens.
     */
    fun isLocked(record: WordRecordEntity?): Boolean = record != null && !record.answered
}

/** Plain-words names for stored codes (WHY-003, WHY-005). */
object WhyLabels {
    /** SELECT-006: `daily`, or `practice-<n>`. */
    fun purpose(purpose: String): String = when {
        purpose == Rules.PURPOSE_DAILY -> "Word of the day"
        purpose.startsWith(Rules.PURPOSE_PRACTICE_PREFIX) ->
            "Practice word " + purpose.removePrefix(Rules.PURPOSE_PRACTICE_PREFIX)
        else -> purpose
    }

    /** TODAY-010: a level event's source. */
    fun levelEventSource(source: String): String = when (source) {
        LevelEventSource.DAILY -> "Word of the day"
        LevelEventSource.PRACTICE -> "Practice word"
        LevelEventSource.PLACEMENT -> "Placement test"
        LevelEventSource.RETAKE -> "Placement retake"
        LevelEventSource.SKIPPED -> "Placement skipped"
        LevelEventSource.RESTORE -> "Restored from a backup"
        else -> source
    }

    /** PLACE-013: a placement record's source. */
    fun placementSource(source: String): String = when (source) {
        PlacementSource.PLACEMENT -> "Placement test"
        PlacementSource.RETAKE -> "Placement retake"
        PlacementSource.SKIPPED -> "Skipped"
        else -> source
    }
}

/** A labelled value on a trace or record (WHY-003, WHY-005). */
data class Fact(val label: String, val value: String)

/** WHY-003: the text of one selection trace, built only from what the trace stored. */
object TraceText {
    /** How far from 1 a tagFactor may be and still read "slightly" above or below average. */
    const val SLIGHT_BAND = 0.1

    /**
     * WHY-003, WHY-008: every trace value, labelled in plain words, with one row per register
     * (answered, known, offset) when the trace stored them.
     */
    fun facts(trace: SelectionTraceEntity): List<Fact> = listOf(
        Fact("Your level (L)", trace.level.toString()),
        Fact("Your level score (s)", WhyNumbers.num(trace.levelScore)),
        Fact("Target level (T)", trace.targetLevel.toString()),
        Fact("Level range", "${trace.rangeMin} to ${trace.rangeMax}"),
        Fact("Pool size", trace.poolSize.toString() + if (trace.poolExhausted) " (pool exhausted)" else ""),
        Fact("Seed", WhyNumbers.seed(trace.seed)),
        Fact("Random number (r)", WhyNumbers.num(trace.r, 6)),
        Fact("Score sum", WhyNumbers.num(trace.scoreSum, 4)),
    ) + trace.registers.map { r ->
        Fact(
            "Register ${r.tag}",
            "knew ${r.known} of ${r.answered} · " +
                if (r.offset > 0) "target +${r.offset}" else "no change",
        )
    } + Fact("Algorithm version", trace.algorithmVersion.toString())

    /** WHY-008: a candidate's level and part of speech, with its register offset when above 0. */
    fun candidateLine(c: TraceCandidateEntity): String =
        "Level ${c.wordLevel} · ${c.pos}" + if (c.registerOffset > 0) " · register target +${c.registerOffset}" else ""

    /** "one level", "2 levels". */
    private fun levels(n: Int): String = if (n == 1) "one level" else "$n levels"

    /** "one level above your target", "at your target level", "2 levels below your target". */
    fun levelRelation(wordLevel: Int, targetLevel: Int): String {
        val diff = wordLevel - targetLevel
        return when {
            diff == 0 -> "at your target level"
            abs(diff) == 1 -> "one level " + (if (diff > 0) "above" else "below") + " your target"
            else -> "${abs(diff)} levels " + (if (diff > 0) "above" else "below") + " your target"
        }
    }

    /** How a tagFactor compares with an untouched tag's weight. */
    fun tagRelation(tagFactor: Double): String {
        val neutral = Rules.TAG_WEIGHT_NEUTRAL
        val delta = tagFactor - neutral
        return when {
            WhyNumbers.num(tagFactor) == WhyNumbers.num(neutral) -> "weigh the same as average"
            abs(delta) <= SLIGHT_BAND -> if (delta > 0) "weigh slightly above average" else "weigh slightly below average"
            else -> if (delta > 0) "weigh above average" else "weigh below average"
        }
    }

    /**
     * WHY-003: one sentence on why [chosen] was drawn, e.g. "*word* was drawn with a 3.1% chance.
     * It is one level above your target (levelFit 0.5) and its tags weigh slightly above average
     * (tagFactor 1.08)."
     */
    fun sentence(trace: SelectionTraceEntity, chosen: TraceCandidateEntity): String {
        val sb = StringBuilder()
        sb.append("${chosen.word} was drawn with a ${WhyNumbers.percent(chosen.probability)} chance. ")
        // WHY-008: a register offset compares the level with the word's own target, and says why.
        val register = RegisterFamiliarity.register(chosen.tags.map { it.tag }, trace.registers, chosen.registerOffset)
        val ownTarget = SelectionEngine.ownTarget(trace.targetLevel, if (register != null) chosen.registerOffset else 0)
        val forRegister = if (register != null) " for ${register.tag} words" else ""
        sb.append("It is ${levelRelation(chosen.wordLevel, ownTarget)}$forRegister (levelFit ${WhyNumbers.num(chosen.levelFit)})")
        sb.append(" and its tags ${tagRelation(chosen.tagFactor)} (tagFactor ${WhyNumbers.num(chosen.tagFactor)}).")
        if (register != null) {
            sb.append(
                " You already knew ${register.known} of the ${register.answered} ${register.tag} words you answered, " +
                    "so ${register.tag} words are aimed ${levels(chosen.registerOffset)} higher for you (target $ownTarget).",
            )
        }
        if (chosen.noveltyFactor < Rules.NOVELTY_NEW) {
            val why = if (trace.poolExhausted) {
                "It came back from an exhausted pool"
            } else {
                "You answered it right in a placement test"
            }
            sb.append(" $why (noveltyFactor ${WhyNumbers.num(chosen.noveltyFactor)}).")
        }
        return sb.toString()
    }

    /** WHY-003: a candidate's score as its product. */
    fun scoreLine(c: TraceCandidateEntity): String =
        "levelFit ${WhyNumbers.num(c.levelFit)} × tagFactor ${WhyNumbers.num(c.tagFactor)} × " +
            "noveltyFactor ${WhyNumbers.num(c.noveltyFactor)} = score ${WhyNumbers.num(c.score, 4)}"
}

/** WHY-004: one vote behind a tag's weight. */
data class TagVoteRow(
    val wordId: String,
    val word: String,
    val up: Boolean,
    val lastChangedAt: Instant,
    val counted: Boolean,
)

/** A vote with the voted word's current tags (WORD-011; empty when it no longer matches). */
data class VoteWithTags(val vote: VoteEntity, val wordTags: List<String>)

/** WHY-004: the votes that produced a tag's weight (TAG-003, TAG-005). */
object TagVotes {
    /**
     * Up votes on words carrying [tagId] and down votes that marked it not relevant, newest change
     * first. A vote last changed at or before [resetAt] is listed, not counted (TAG-005).
     */
    fun forTag(tagId: String, votes: List<VoteWithTags>, resetAt: Instant?): List<TagVoteRow> = votes
        .filter { (vote, tags) -> if (vote.up) tagId in tags else tagId in vote.notRelevantTags }
        .map { (vote, _) ->
            TagVoteRow(vote.wordId, vote.word, vote.up, vote.lastChangedAt, TagWeights.counts(vote.lastChangedAt, resetAt))
        }
        .sortedWith(compareByDescending<TagVoteRow> { it.lastChangedAt }.thenBy { it.wordId })
}

/** WHY-005: one level event in words. */
object LevelEventText {
    fun title(event: LevelEventEntity): String {
        val source = WhyLabels.levelEventSource(event.source)
        return if (event.word != null) "$source · ${event.word} (level ${event.wordLevel})" else source
    }

    /** WHY-005: a knew-it top-up (TODAY-015) and a lifted move (TODAY-016) say so. */
    fun facts(event: LevelEventEntity): List<Fact> = buildList {
        event.outcome?.let {
            val outcome = when {
                event.knewIt -> "I already knew this"
                it == 1 -> "Right"
                else -> "Wrong or I don't know"
            }
            add(Fact("Outcome", outcome))
        }
        if (event.knewIt) {
            val step = Rules.KNEW_IT_LEARNING_RATE - Rules.LEVEL_LEARNING_RATE
            add(Fact("Step", "knew-it top-up: ${WhyNumbers.num(step, 3)} × (1 − p)"))
        }
        event.expected?.let { add(Fact("Expected chance (p)", WhyNumbers.percent(it))) }
        add(Fact("Level score (s)", "${WhyNumbers.num(event.scoreBefore)} → ${WhyNumbers.num(event.scoreAfter)}"))
        add(Fact("Level (L)", "${event.levelBefore} → ${event.levelAfter}"))
        if (event.heldByWeeklyLimit) add(Fact("Note", "held by the weekly limit"))
        if (event.weeklyLimitLifted) {
            add(Fact("Note", "weekly limit lifted by ${Rules.KNEW_IT_STREAK_FOR_LIFT} knew-it answers in a row"))
        }
    }
}

/** WHY-005: one level's row of a placement record's table. */
data class PlacementLevelRow(val level: Int, val asked: Int, val correct: Int) {
    val accuracy: String get() = WhyNumbers.num(correct * 100.0 / asked, 0) + "%"
}

/** WHY-005: a placement record in words. */
object PlacementText {
    /** Every level asked, ascending, with asked, correct and accuracy (PLACE-009). */
    fun table(questions: List<PlacementQuestionEntity>): List<PlacementLevelRow> = questions
        .groupBy { it.askedLevel }
        .toSortedMap()
        .map { (level, qs) -> PlacementLevelRow(level, qs.size, qs.count { it.correct }) }

    /** The PLACE-009 or PLACE-010 rule that gave the placed level. */
    fun rule(placement: PlacementEntity): String = when (placement.rule) {
        PlacementRule.THRESHOLD ->
            "Highest level asked at least ${Rules.PLACEMENT_MIN_ASKED} times with at least " +
                "${Rules.PLACEMENT_PASS_NUMERATOR}/${Rules.PLACEMENT_PASS_DENOMINATOR} right"
        PlacementRule.FALLBACK ->
            "Fallback: no level had at least ${Rules.PLACEMENT_PASS_NUMERATOR}/${Rules.PLACEMENT_PASS_DENOMINATOR} " +
                "right, so the average level of the last ${Rules.PLACEMENT_FALLBACK_LAST} questions, rounded"
        PlacementRule.SKIPPED -> "Skipped: placed at level ${Rules.SKIP_LEVEL}"
        else -> placement.rule
    }

    fun facts(placement: PlacementEntity): List<Fact> = listOf(
        Fact("Source", WhyLabels.placementSource(placement.source)),
        Fact("Placed level", placement.placedLevel.toString()),
        Fact("Rule", rule(placement)),
        Fact("Algorithm version", placement.algorithmVersion.toString()),
    )
}

/** One section of "The rules" (WHY-006). */
data class RuleSection(val title: String, val ids: String, val lines: List<String>)

/**
 * WHY-006: the current formulas and constants in words.
 *
 * WHY-006 invariant: every number here is read from [Rules], the constants the algorithms use,
 * never typed into a string, so the page cannot drift from the code.
 */
object RulesText {
    private fun n(x: Double) = WhyNumbers.num(x, 3)

    fun sections(): List<RuleSection> = listOf(
        RuleSection(
            "Which levels are drawn from",
            "SELECT-001",
            listOf(
                "Target level T = your level L + ${Rules.TARGET_LEVEL_OFFSET}, kept within " +
                    "${Rules.MIN_LEVEL} to ${Rules.MAX_LEVEL}.",
                "The level range is T − ${Rules.LEVEL_RANGE_RADIUS} to T + ${Rules.LEVEL_RANGE_RADIUS}, " +
                    "kept within ${Rules.MIN_LEVEL} to ${Rules.MAX_LEVEL}.",
            ),
        ),
        RuleSection(
            "The pool",
            "SELECT-002, SELECT-003",
            listOf(
                "The pool is every word in the level range never shown as a word of the day or a practice word.",
                "If the pool is empty, it is the ${Rules.EXHAUSTED_POOL_SIZE} words in the range shown longest " +
                    "ago, and the trace says \"pool exhausted\".",
            ),
        ),
        RuleSection(
            "Each word's score",
            "SELECT-004, SELECT-005",
            listOf(
                "score = levelFit × tagFactor × noveltyFactor.",
                "levelFit is ${n(Rules.LEVEL_FIT_ON_TARGET)} at the target level, " +
                    "${n(Rules.LEVEL_FIT_OFF_TARGET)} one level off it and ${n(Rules.LEVEL_FIT_FAR)} two levels off " +
                    "(only for a familiar register's words).",
                "tagFactor is the geometric mean of the weights of the word's tags; a tag with no counted " +
                    "votes weighs ${n(Rules.TAG_WEIGHT_NEUTRAL)}.",
                "noveltyFactor is ${n(Rules.NOVELTY_NEW)} for a word never shown, " +
                    "${n(Rules.NOVELTY_KNOWN_FROM_PLACEMENT)} for a word never shown that you answered right in " +
                    "a placement test, and days since last shown ÷ ${n(Rules.NOVELTY_RECYCLE_DAYS)}, kept within " +
                    "${n(Rules.NOVELTY_FLOOR)} to ${n(Rules.NOVELTY_CAP)}, for a word back from an exhausted pool.",
                "Every factor has a floor above zero, so every pool word can be drawn: tags steer, never exclude.",
            ),
        ),
        RuleSection(
            "Registers you already know",
            "SELECT-011, SELECT-012",
            listOf(
                "For each register (casual, formal, written, slang), the words you answered with it are counted, " +
                    "and how many of them you marked \"I already knew this\".",
                "After at least ${Rules.REGISTER_MIN_ANSWERS} answered words, a register you knew at least " +
                    "${Rules.REGISTER_FAMILIAR_NUMERATOR}/${Rules.REGISTER_FAMILIAR_DENOMINATOR} of is familiar: its words " +
                    "are aimed ${Rules.REGISTER_OFFSET} level higher (their own target is T + ${Rules.REGISTER_OFFSET}), " +
                    "and its words one level above the range join the pool.",
                "No word ever leaves the pool: familiarity shifts the target, never excludes.",
            ),
        ),
        RuleSection(
            "The draw",
            "SELECT-006",
            listOf(
                "A seed is made from your install id, the date and the purpose (word of the day or the " +
                    "nth practice word), and gives a random number r between 0 and 1.",
                "Pool words are taken in id order, and the first whose running total of scores passes " +
                    "r × the score sum is chosen. The same day always gives the same word.",
                "The trace keeps the ${Rules.TRACE_TOP_CANDIDATES} highest-scoring words and the chosen one.",
            ),
        ),
        RuleSection(
            "Tag weights",
            "TAG-003",
            listOf(
                "weight = ${n(Rules.TAG_UP_FACTOR)}^u × ${n(Rules.TAG_DOWN_FACTOR)}^d, kept within " +
                    "${n(Rules.TAG_WEIGHT_FLOOR)} to ${n(Rules.TAG_WEIGHT_CAP)}.",
                "u counts thumbs up on words with the tag; d counts thumbs down that marked the tag not " +
                    "relevant. Only votes changed after the last reset count.",
            ),
        ),
        RuleSection(
            "Your level score",
            "TODAY-008",
            listOf(
                "Expected chance p = 1 / (1 + e^(word level − s − ${n(Rules.LEVEL_EXPECTATION_OFFSET)})).",
                "After each answered word, s moves by ${n(Rules.LEVEL_LEARNING_RATE)} × (outcome − p), " +
                    "where outcome is 1 if right and 0 if wrong or \"I don't know\", and stays within " +
                    "L − ${Rules.LEVEL_SCORE_BAND} to L + ${Rules.LEVEL_SCORE_BAND}.",
            ),
        ),
        RuleSection(
            "Your level",
            "TODAY-009",
            listOf(
                "When s rounds to a different level, L moves one step toward it, at most once every " +
                    "${Rules.LEVEL_CHANGE_HOLD_DAYS} days; otherwise the change is held by the weekly limit.",
                "A placement test, retake or skip sets L and s = L at once.",
            ),
        ),
        RuleSection(
            "I already knew this",
            "TODAY-014, TODAY-015, TODAY-016, REVIEW-008",
            listOf(
                "After a right answer, the card offers \"I already knew this\". Tap it when the word was not new to you.",
                "It counts as double a right answer: s moves by ${n(Rules.KNEW_IT_LEARNING_RATE)} × (1 − p) in all, " +
                    "the ${n(Rules.LEVEL_LEARNING_RATE)} × (1 − p) of the answer plus a top-up of " +
                    "${n(Rules.KNEW_IT_LEARNING_RATE - Rules.LEVEL_LEARNING_RATE)} × (1 − p), never more.",
                "The word skips review.",
                "${Rules.KNEW_IT_STREAK_FOR_LIFT} knew-it answers in a row lift the weekly limit for one step up; " +
                    "any other answer starts the count again, and so does the lifted step.",
            ),
        ),
        RuleSection(
            "The placement test",
            "PLACE-005",
            listOf(
                "${Rules.PLACEMENT_QUESTIONS} questions, the first at level ${Rules.PLACEMENT_START_LEVEL}.",
                "After a right answer the next is one level up; after a wrong answer or \"I don't know\", one " +
                    "level down, within ${Rules.MIN_LEVEL} to ${Rules.MAX_LEVEL}.",
            ),
        ),
        RuleSection(
            "Your placed level",
            "PLACE-009",
            listOf(
                "The highest level asked at least ${Rules.PLACEMENT_MIN_ASKED} times with at least " +
                    "${Rules.PLACEMENT_PASS_NUMERATOR}/${Rules.PLACEMENT_PASS_DENOMINATOR} right.",
                "If no level qualifies, the average level of the last ${Rules.PLACEMENT_FALLBACK_LAST} questions, " +
                    "rounded half up.",
                "Skipping the test places you at level ${Rules.SKIP_LEVEL}.",
            ),
        ),
        RuleSection(
            "Review",
            "REVIEW-003",
            listOf(
                "Answered words enter box ${Rules.LEITNER_FIRST_BOX}. Boxes ${Rules.LEITNER_FIRST_BOX} to " +
                    "${Rules.LEITNER_LAST_BOX} come due after " +
                    Rules.LEITNER_INTERVAL_DAYS.joinToString(", ") + " days.",
                "A right review answer moves the word up a box; a wrong one moves it back to box " +
                    "${Rules.LEITNER_FIRST_BOX}.",
            ),
        ),
        RuleSection(
            "Versions",
            "SELECT-010, PLACE-009",
            listOf(
                "Selection algorithm version ${Rules.SELECTION_ALGORITHM_VERSION}.",
                "Placement algorithm version ${Rules.PLACEMENT_ALGORITHM_VERSION}.",
            ),
        ),
    )
}
