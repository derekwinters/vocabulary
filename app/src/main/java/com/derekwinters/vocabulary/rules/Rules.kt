package com.derekwinters.vocabulary.rules

/**
 * Every number the app's decisions rest on, in one place. The algorithms read them from here, and
 * so does "The rules" page (WHY-006 invariant: its numbers are never typed into strings).
 *
 * Changing a selection constant bumps [SELECTION_ALGORITHM_VERSION] (SELECT-010); changing a
 * placement constant bumps [PLACEMENT_ALGORITHM_VERSION] (PLACE-009 invariant).
 */
object Rules {
    // --- Levels (WORD-002) -----------------------------------------------------------------------

    const val MIN_LEVEL = 1

    /** WORD-002: the word list's level count; `DatasetParser` rejects a list with any other. */
    const val MAX_LEVEL = 15

    fun clampLevel(level: Int): Int = level.coerceIn(MIN_LEVEL, MAX_LEVEL)

    // --- Selection (SELECT-001 to SELECT-010) ----------------------------------------------------

    /**
     * SELECT-009, SELECT-010: stored with every trace. 2: levels run 1 to 12 (was 1 to 10).
     * 3: register familiarity (SELECT-011, SELECT-012) and [LEVEL_FIT_FAR], on 12 levels.
     * 4: the 15-level scale (WORD-002, WORD-014), without register familiarity.
     * 5: both: register familiarity on the 15-level scale.
     */
    const val SELECTION_ALGORITHM_VERSION = 5

    /** SELECT-001: the target level is the user's level plus this. */
    const val TARGET_LEVEL_OFFSET = 1

    /** SELECT-001: the level range is the target level plus or minus this. */
    const val LEVEL_RANGE_RADIUS = 1

    /** SELECT-004: levelFit for a word at the target level. */
    const val LEVEL_FIT_ON_TARGET = 1.0

    /** SELECT-004: levelFit for a word one level off the target. */
    const val LEVEL_FIT_OFF_TARGET = 0.5

    /** SELECT-004, SELECT-012: levelFit for a word two levels off its own target. */
    const val LEVEL_FIT_FAR = 0.25

    // --- Register familiarity (SELECT-011, SELECT-012) --------------------------------------------

    /** SELECT-011: a register needs at least this many answered words before it can be familiar. */
    const val REGISTER_MIN_ANSWERS = 5

    /** SELECT-011: ... and a knew-it rate of at least this fraction (compared exactly). */
    const val REGISTER_FAMILIAR_NUMERATOR = 1
    const val REGISTER_FAMILIAR_DENOMINATOR = 2

    /** SELECT-011, SELECT-012: a familiar register's offset to the target level, and the bound of every offset. */
    const val REGISTER_OFFSET = 1

    /** SELECT-003: how many least recently shown words an exhausted pool falls back to. */
    const val EXHAUSTED_POOL_SIZE = 20

    /** SELECT-005: noveltyFactor for a word never shown. */
    const val NOVELTY_NEW = 1.0

    /** SELECT-005: noveltyFactor for a word never shown but answered right in a placement test. */
    const val NOVELTY_KNOWN_FROM_PLACEMENT = 0.5

    /** SELECT-005: a recycled word's noveltyFactor is days since last shown over this, clamped. */
    const val NOVELTY_RECYCLE_DAYS = 180.0

    /** SELECT-005: the lowest and highest noveltyFactor of a recycled word. */
    const val NOVELTY_FLOOR = 0.1
    const val NOVELTY_CAP = 1.0

    /** SELECT-009: how many top-scoring pool words a trace keeps. */
    const val TRACE_TOP_CANDIDATES = 10

    /** SELECT-006: the purpose of the word of the day's draw, and the prefix of a practice draw's. */
    const val PURPOSE_DAILY = "daily"
    const val PURPOSE_PRACTICE_PREFIX = "practice-"

    fun practicePurpose(n: Int): String = PURPOSE_PRACTICE_PREFIX + n

    // --- Tag weights (TAG-003) --------------------------------------------------------------------

    /** TAG-003: each counted up vote multiplies a tag's weight by this. */
    const val TAG_UP_FACTOR = 1.05

    /** TAG-003: each counted "not relevant" down vote multiplies a tag's weight by this. */
    const val TAG_DOWN_FACTOR = 0.85

    /** TAG-003: a tag's weight stays within these. */
    const val TAG_WEIGHT_FLOOR = 0.25
    const val TAG_WEIGHT_CAP = 1.5

    /** TAG-003: the weight of a tag with no counted votes. */
    const val TAG_WEIGHT_NEUTRAL = 1.0

    // --- Level adaptation (TODAY-008, TODAY-009) --------------------------------------------------

    /** TODAY-008: s' = s + rate × (o − p). */
    const val LEVEL_LEARNING_RATE = 0.3

    /** TODAY-008: p = 1 / (1 + e^(level(w) − s − offset)): a word this far above s is a 50% chance. */
    const val LEVEL_EXPECTATION_OFFSET = 1.0

    /** TODAY-008: s is clamped to L plus or minus this. */
    const val LEVEL_SCORE_BAND = 1

    /** TODAY-009: at most one adaptive change of L per this many days. */
    const val LEVEL_CHANGE_HOLD_DAYS = 7L

    // --- I already knew this (TODAY-014 to TODAY-016) ---------------------------------------------

    /** TODAY-015: a knew-it answer's whole step; the tap adds this minus [LEVEL_LEARNING_RATE]. */
    const val KNEW_IT_LEARNING_RATE = 0.6

    /** TODAY-016: knew-it answers in a row that lift the weekly limit for one move. */
    const val KNEW_IT_STREAK_FOR_LIFT = 3

    // --- Examples (TODAY-005) ---------------------------------------------------------------------

    const val EXAMPLES_SHOWN = 3
    const val EXAMPLE_POINTS_PER_CONTEXT = 2
    const val EXAMPLE_POINTS_CASUAL = 1

    // --- Placement (PLACE-004 to PLACE-010) -------------------------------------------------------

    /**
     * PLACE-009 invariant: stored with every placement record. 2: levels run 1 to 12 (was 1 to 10).
     * 3: the 15-level scale (WORD-002, WORD-014), same start and rules.
     */
    const val PLACEMENT_ALGORITHM_VERSION = 3

    /** PLACE-005. */
    const val PLACEMENT_QUESTIONS = 20
    const val PLACEMENT_START_LEVEL = 4

    /** PLACE-010: skipping the placement test, and the level before any placement. */
    const val SKIP_LEVEL = 4

    /** PLACE-009: a level counts when asked at least this often ... */
    const val PLACEMENT_MIN_ASKED = 2

    /** ... with at least this share right (as a fraction, compared exactly). */
    const val PLACEMENT_PASS_NUMERATOR = 2
    const val PLACEMENT_PASS_DENOMINATOR = 3

    /** PLACE-009: the fallback averages the levels of this many last questions. */
    const val PLACEMENT_FALLBACK_LAST = 12

    /** PLACE-003, PLACE-004: options per question, and the starting distractor level window. */
    const val QUIZ_OPTIONS = 4
    const val DISTRACTOR_LEVEL_WINDOW = 1

    // --- Review (REVIEW-003) ----------------------------------------------------------------------

    /** REVIEW-003: days until due for boxes 1 to 5. */
    val LEITNER_INTERVAL_DAYS: List<Int> = listOf(1, 3, 7, 14, 30)
    const val LEITNER_FIRST_BOX = 1
    val LEITNER_LAST_BOX: Int get() = LEITNER_INTERVAL_DAYS.size

    // --- Reminder (NOTIF-002) ---------------------------------------------------------------------

    /** NOTIF-002: the reminder's default time, minutes after local midnight (09:00). */
    const val DEFAULT_REMINDER_MINUTE_OF_DAY = 9 * 60
}
