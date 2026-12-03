package com.derekwinters.vocabulary.selection

import com.derekwinters.vocabulary.rules.Rules
import com.derekwinters.vocabulary.words.Word
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Everything a draw depends on (SELECT-006: the same inputs always give the same word and
 * options). Word ids are those of the current list, already matched by WORD-011.
 *
 * TODAY-005 invariant: there is deliberately no field for the user's daily contexts.
 */
data class SelectionInput(
    val installId: String,
    val date: LocalDate,
    val purpose: String,
    /** *L* (TODAY-008). */
    val level: Int,
    /** *s* (TODAY-008), recorded in the trace only. */
    val levelScore: Double,
    val words: List<Word>,
    /** SELECT-002: every word shown as a word of the day or practice word, with its last date shown. */
    val lastShown: Map<String, LocalDate>,
    /** SELECT-005: words answered correctly in any placement test. */
    val placementCorrect: Set<String>,
    /** TAG-003: tag weights by tag id; a tag not listed weighs [Rules.TAG_WEIGHT_NEUTRAL]. */
    val tagWeights: Map<String, Double>,
    /** SELECT-011: every register tag's familiarity; empty or all offsets 0 draws as version 2. */
    val registers: List<RegisterUse> = emptyList(),
)

/** One scored pool word (SELECT-004, SELECT-009). [poolRank] is 1-based, by score then id. */
data class Candidate(
    val word: Word,
    /** SELECT-011, SELECT-012: the word's register offset; its own target is the target plus this. */
    val registerOffset: Int,
    val levelFit: Double,
    val tags: List<TagWeightUse>,
    val tagFactor: Double,
    val noveltyFactor: Double,
    val score: Double,
    val probability: Double,
    val poolRank: Int,
)

/** SELECT-009: why a word was chosen. [candidates] are the top ten plus the chosen word. */
data class SelectionTrace(
    val date: LocalDate,
    val purpose: String,
    val algorithmVersion: Int,
    val level: Int,
    val levelScore: Double,
    val targetLevel: Int,
    val rangeMin: Int,
    val rangeMax: Int,
    val poolSize: Int,
    val poolExhausted: Boolean,
    val seed: Long,
    val r: Double,
    val scoreSum: Double,
    val tagWeights: Map<String, Double>,
    val candidates: List<Candidate>,
    val chosen: Candidate,
    /** SELECT-011: every register tag's counts and offset in this draw. */
    val registers: List<RegisterUse> = emptyList(),
)

/** A draw's result: the word's question (SELECT-006 step 4) and its trace (SELECT-009). */
data class Selection(
    val quiz: Quiz,
    val trace: SelectionTrace,
)

/** SELECT-001 to SELECT-009: choosing a word of the day or practice word. Pure. */
object SelectionEngine {

    /** SELECT-001: *T* = clamp(*L* + 1, 1, [Rules.MAX_LEVEL]). */
    fun targetLevel(level: Int): Int = Rules.clampLevel(level + Rules.TARGET_LEVEL_OFFSET)

    /** SELECT-001: *T* − 1 to *T* + 1, limited to the levels. */
    fun levelRange(target: Int): IntRange =
        Rules.clampLevel(target - Rules.LEVEL_RANGE_RADIUS)..Rules.clampLevel(target + Rules.LEVEL_RANGE_RADIUS)

    /** SELECT-012: a word's own target, *T* + its register offset, no higher than the top level. */
    fun ownTarget(target: Int, registerOffset: Int): Int = minOf(target + registerOffset, Rules.MAX_LEVEL)

    /**
     * SELECT-002, SELECT-012: in range when the word's level is in the level range of [target]
     * or in the range of its own target. The level range never shrinks (SELECT-012 invariant).
     */
    fun isInRange(wordLevel: Int, target: Int, registerOffset: Int): Boolean =
        wordLevel in levelRange(target) || wordLevel in levelRange(ownTarget(target, registerOffset))

    /** SELECT-004: against the word's own target (SELECT-012): 1.0 on it, 0.5 one off, 0.25 further. */
    fun levelFit(wordLevel: Int, target: Int): Double = when (kotlin.math.abs(wordLevel - target)) {
        0 -> Rules.LEVEL_FIT_ON_TARGET
        1 -> Rules.LEVEL_FIT_OFF_TARGET
        else -> Rules.LEVEL_FIT_FAR
    }

    /**
     * SELECT-004: the geometric mean of the word's tag weights, (∏ weight)^(1/k); 1.0 for a tag
     * with no votes. StrictMath, so every device computes the same bits and a restored install
     * draws the same words (BACKUP-007).
     */
    fun tagFactor(tags: List<String>, weights: Map<String, Double>): Double {
        if (tags.isEmpty()) return Rules.TAG_WEIGHT_NEUTRAL
        var product = 1.0
        for (tag in tags) product *= weights[tag] ?: Rules.TAG_WEIGHT_NEUTRAL
        return StrictMath.pow(product, 1.0 / tags.size)
    }

    /** SELECT-005: a recycled word's novelty, clamp(d / 180, 0.1, 1.0). */
    fun recycledNovelty(lastShown: LocalDate, date: LocalDate): Double {
        val days = ChronoUnit.DAYS.between(lastShown, date).toDouble()
        return (days / Rules.NOVELTY_RECYCLE_DAYS).coerceIn(Rules.NOVELTY_FLOOR, Rules.NOVELTY_CAP)
    }

    /**
     * Runs the draw. Null only when the level range holds no words at all (an empty or broken
     * word list, TODAY-007).
     */
    fun select(input: SelectionInput): Selection? {
        val target = targetLevel(input.level)
        val range = levelRange(target)
        // SELECT-011, SELECT-012: each word's register offset, and the words in range for it.
        val offsets = input.registers.associate { it.tag to it.offset }
        fun offsetOf(w: Word): Int = RegisterFamiliarity.wordOffset(w.tags, offsets)
        val inRange = input.words.filter { isInRange(it.level, target, offsetOf(it)) }
        if (inRange.isEmpty()) return null

        // SELECT-002, SELECT-003: the pool, or the 20 least recently shown words when it is empty.
        val fresh = inRange.filter { it.id !in input.lastShown }
        val exhausted = fresh.isEmpty()
        val pool = if (!exhausted) {
            fresh
        } else {
            inRange.sortedWith(compareBy<Word>({ input.lastShown.getValue(it.id) }, { it.id }))
                .take(Rules.EXHAUSTED_POOL_SIZE)
        }

        // SELECT-004, SELECT-005: the score factors.
        data class Scored(
            val word: Word,
            val registerOffset: Int,
            val levelFit: Double,
            val tags: List<TagWeightUse>,
            val tagFactor: Double,
            val novelty: Double,
        ) {
            val score: Double get() = levelFit * tagFactor * novelty
        }
        val scored = pool.map { w ->
            val novelty = when {
                exhausted -> recycledNovelty(input.lastShown.getValue(w.id), input.date)
                w.id in input.placementCorrect -> Rules.NOVELTY_KNOWN_FROM_PLACEMENT
                else -> Rules.NOVELTY_NEW
            }
            val offset = offsetOf(w)
            Scored(
                word = w,
                registerOffset = offset,
                levelFit = levelFit(w.level, ownTarget(target, offset)),
                tags = w.tags.map { TagWeightUse(it, input.tagWeights[it] ?: Rules.TAG_WEIGHT_NEUTRAL) },
                tagFactor = tagFactor(w.tags, input.tagWeights),
                novelty = novelty,
            )
        }
        val sum = scored.sumOf { it.score }

        // SELECT-006: seed, r, and the first word (by id) whose running total exceeds r × sum.
        val seed = Seeds.seed(input.installId, input.date, input.purpose)
        val random = SplitMix64(seed)
        val r = random.nextDouble()
        val byId = scored.sortedBy { it.word.id }
        val threshold = r * sum
        var running = 0.0
        var picked = byId.last()
        for (s in byId) {
            running += s.score
            if (running > threshold) {
                picked = s
                break
            }
        }
        val quiz = QuizBuilder.build(picked.word, input.words, random)

        // SELECT-009: the trace.
        val ranked = scored.sortedWith(compareByDescending<Scored> { it.score }.thenBy { it.word.id })
        val candidates = ranked.mapIndexed { i, s ->
            Candidate(s.word, s.registerOffset, s.levelFit, s.tags, s.tagFactor, s.novelty, s.score, s.score / sum, poolRank = i + 1)
        }
        val chosen = candidates.first { it.word.id == picked.word.id }
        val top = candidates.take(Rules.TRACE_TOP_CANDIDATES)
        val listed = if (top.any { it.word.id == chosen.word.id }) top else top + chosen
        val usedWeights = pool.flatMap { it.tags }.distinct().sorted()
            .associateWith { input.tagWeights[it] ?: Rules.TAG_WEIGHT_NEUTRAL }
        val trace = SelectionTrace(
            date = input.date,
            purpose = input.purpose,
            algorithmVersion = Rules.SELECTION_ALGORITHM_VERSION,
            level = input.level,
            levelScore = input.levelScore,
            targetLevel = target,
            rangeMin = range.first,
            rangeMax = range.last,
            poolSize = pool.size,
            poolExhausted = exhausted,
            seed = seed,
            r = r,
            scoreSum = sum,
            tagWeights = usedWeights,
            candidates = listed,
            chosen = chosen,
            registers = input.registers,
        )
        return Selection(quiz, trace)
    }
}
