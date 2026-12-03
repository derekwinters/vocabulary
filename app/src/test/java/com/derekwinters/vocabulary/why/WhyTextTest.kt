package com.derekwinters.vocabulary.why

import com.derekwinters.vocabulary.data.DatasetInfoEntity
import com.derekwinters.vocabulary.data.LevelEventEntity
import com.derekwinters.vocabulary.data.LevelEventSource
import com.derekwinters.vocabulary.data.PlacementEntity
import com.derekwinters.vocabulary.data.PlacementQuestionEntity
import com.derekwinters.vocabulary.data.PlacementRule
import com.derekwinters.vocabulary.data.PlacementSource
import com.derekwinters.vocabulary.data.SelectionTraceEntity
import com.derekwinters.vocabulary.data.TraceCandidateEntity
import com.derekwinters.vocabulary.data.VoteEntity
import com.derekwinters.vocabulary.data.VoteSource
import com.derekwinters.vocabulary.data.WordRecordEntity
import com.derekwinters.vocabulary.data.WordRecordKind
import com.derekwinters.vocabulary.rules.Rules
import com.derekwinters.vocabulary.selection.RegisterUse
import com.derekwinters.vocabulary.selection.TagWeightUse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** Requirement IDs refer to docs/spec/transparency.md (WHY-) and docs/spec/settings.md (SETTINGS-). */
class WhyTextTest {

    private val date = LocalDate.of(2026, 12, 4)
    private val at = Instant.parse("2026-12-04T14:40:00Z")

    private fun trace(target: Int = 7, exhausted: Boolean = false) = SelectionTraceEntity(
        id = 1, date = date, purpose = Rules.PURPOSE_DAILY, at = at, algorithmVersion = Rules.SELECTION_ALGORITHM_VERSION,
        level = target - 1, levelScore = 6.125, targetLevel = target, rangeMin = target - 1, rangeMax = target + 1,
        poolSize = 120, poolExhausted = exhausted, seed = -1L, r = 0.4242424242, scoreSum = 61.3,
        tagWeights = mapOf("work" to 1.05), chosenWordId = "w1", chosenWord = "candid", chosenPos = "adjective",
        chosenLevel = 8, chosenDefinition = "frank",
    )

    private fun candidate(level: Int = 8, levelFit: Double = 0.5, tagFactor: Double = 1.08, novelty: Double = 1.0, p: Double = 0.031) =
        TraceCandidateEntity(
            traceId = 1, poolRank = 12, wordId = "w1", word = "candid", pos = "adjective", wordLevel = level,
            definition = "frank", levelFit = levelFit, tags = listOf(TagWeightUse("work", 1.08)), tagFactor = tagFactor,
            noveltyFactor = novelty, score = levelFit * tagFactor * novelty, probability = p, chosen = true,
        )

    // WHY-003: the sentence is built from the stored trace, as in the spec's example.
    @Test
    fun sentenceMatchesTheSpecExample() {
        assertEquals(
            "candid was drawn with a 3.1% chance. It is one level above your target (levelFit 0.5) and its " +
                "tags weigh slightly above average (tagFactor 1.08).",
            TraceText.sentence(trace(), candidate()),
        )
    }

    // WHY-003: level and tag relations, and the novelty clause.
    @Test
    fun sentenceDescribesLevelTagsAndNovelty() {
        val onTarget = TraceText.sentence(trace(), candidate(level = 7, levelFit = 1.0, tagFactor = 1.0))
        assertTrue(onTarget, onTarget.contains("It is at your target level (levelFit 1)"))
        assertTrue(onTarget, onTarget.contains("weigh the same as average (tagFactor 1)"))
        val below = TraceText.sentence(trace(), candidate(level = 6, tagFactor = 0.61))
        assertTrue(below, below.contains("one level below your target"))
        assertTrue(below, below.contains("weigh below average (tagFactor 0.61)"))
        val known = TraceText.sentence(trace(), candidate(novelty = Rules.NOVELTY_KNOWN_FROM_PLACEMENT))
        assertTrue(known, known.endsWith("You answered it right in a placement test (noveltyFactor 0.5)."))
        val recycled = TraceText.sentence(trace(exhausted = true), candidate(novelty = 0.42))
        assertTrue(recycled, recycled.endsWith("It came back from an exhausted pool (noveltyFactor 0.42)."))
        assertEquals("2 levels above your target", TraceText.levelRelation(9, 7))
        assertEquals("weigh slightly below average", TraceText.tagRelation(0.95))
    }

    // WHY-003: every trace value is labelled; the pool says when it was exhausted.
    @Test
    fun traceFactsAreLabelled() {
        val facts = TraceText.facts(trace(exhausted = true)).associate { it.label to it.value }
        assertEquals("6", facts["Your level (L)"])
        assertEquals("6.13", facts["Your level score (s)"])
        assertEquals("7", facts["Target level (T)"])
        assertEquals("6 to 8", facts["Level range"])
        assertEquals("120 (pool exhausted)", facts["Pool size"])
        assertEquals("18446744073709551615", facts["Seed"])
        assertEquals("0.424242", facts["Random number (r)"])
        assertEquals("61.3", facts["Score sum"])
        assertEquals(Rules.SELECTION_ALGORITHM_VERSION.toString(), facts["Algorithm version"])
    }

    // WHY-008: a familiar register's word is compared with its own target, and the sentence says why,
    // from the trace's stored counts only.
    @Test
    fun sentenceExplainsARegisterShift() {
        val registers = listOf(RegisterUse("casual", 9, 2, 0), RegisterUse("formal", 8, 6, 1))
        val t = trace().copy(registers = registers)
        val c = candidate(level = 8, levelFit = 1.0, tagFactor = 1.0).copy(
            tags = listOf(TagWeightUse("work", 1.0), TagWeightUse("formal", 1.0)),
            registerOffset = 1,
        )
        assertEquals(
            "candid was drawn with a 3.1% chance. It is at your target level for formal words (levelFit 1) and its " +
                "tags weigh the same as average (tagFactor 1). You already knew 6 of the 8 formal words you " +
                "answered, so formal words are aimed one level higher for you (target 8).",
            TraceText.sentence(t, c),
        )
        // Without an offset the sentence reads as before.
        assertEquals(TraceText.sentence(trace(), candidate()), TraceText.sentence(t, candidate()))
        val facts = TraceText.facts(t).associate { it.label to it.value }
        assertEquals("knew 6 of 8 · target +1", facts["Register formal"])
        assertEquals("knew 2 of 9 · no change", facts["Register casual"])
        assertEquals("Level 8 · adjective · register target +1", TraceText.candidateLine(c))
        assertEquals("Level 8 · adjective", TraceText.candidateLine(candidate()))
        // A trace without register data (before version 3, or version 4) has no register rows.
        assertFalse(TraceText.facts(trace()).any { it.label.startsWith("Register") })
    }

    // WHY-002 invariant: an unanswered word's trace is locked; an answered one, or none, opens.
    @Test
    fun unansweredTracesAreLocked() {
        val record = WordRecordEntity(
            id = 1, date = date, kind = WordRecordKind.DAILY, purpose = Rules.PURPOSE_DAILY, wordId = "w1", word = "candid",
            pos = "adjective", wordLevel = 8, definition = "frank", options = emptyList(), correctOption = 0,
            chosenAt = at, traceId = 1,
        )
        assertTrue(TraceLock.isLocked(record))
        assertFalse(TraceLock.isLocked(record.copy(answeredAt = at, chosenOption = null, correct = false)))
        assertFalse(TraceLock.isLocked(null))
    }

    // WHY-006 invariant: every number on the rules page is read from Rules.
    @Test
    fun rulesAreBuiltFromTheConstants() {
        val text = RulesText.sections().flatMap { it.lines }.joinToString("\n")
        fun has(s: String) = assertTrue("missing \"$s\" in\n$text", text.contains(s))
        has("Target level T = your level L + ${Rules.TARGET_LEVEL_OFFSET}")
        has("T − ${Rules.LEVEL_RANGE_RADIUS} to T + ${Rules.LEVEL_RANGE_RADIUS}")
        has("${Rules.EXHAUSTED_POOL_SIZE} words")
        has("levelFit is ${WhyNumbers.num(Rules.LEVEL_FIT_ON_TARGET)} at the target level, ${WhyNumbers.num(Rules.LEVEL_FIT_OFF_TARGET)}")
        has("${WhyNumbers.num(Rules.LEVEL_FIT_FAR)} two levels off")
        // TODAY-014 to TODAY-016, SELECT-011: the button and register familiarity, from the constants.
        has("I already knew this")
        has("s moves by ${WhyNumbers.num(Rules.KNEW_IT_LEARNING_RATE)} × (1 − p) in all")
        has("${WhyNumbers.num(Rules.KNEW_IT_LEARNING_RATE - Rules.LEVEL_LEARNING_RATE, 3)} × (1 − p)")
        has("${Rules.KNEW_IT_STREAK_FOR_LIFT} knew-it answers in a row lift the weekly limit")
        has("After at least ${Rules.REGISTER_MIN_ANSWERS} answered words")
        has("${Rules.REGISTER_FAMILIAR_NUMERATOR}/${Rules.REGISTER_FAMILIAR_DENOMINATOR}")
        has("÷ ${WhyNumbers.num(Rules.NOVELTY_RECYCLE_DAYS)}")
        has("weight = ${WhyNumbers.num(Rules.TAG_UP_FACTOR)}^u × ${WhyNumbers.num(Rules.TAG_DOWN_FACTOR)}^d")
        has("${WhyNumbers.num(Rules.TAG_WEIGHT_FLOOR)} to ${WhyNumbers.num(Rules.TAG_WEIGHT_CAP)}")
        has("s moves by ${WhyNumbers.num(Rules.LEVEL_LEARNING_RATE)} × (outcome − p)")
        has("at most once every ${Rules.LEVEL_CHANGE_HOLD_DAYS} days")
        has("${Rules.PLACEMENT_QUESTIONS} questions, the first at level ${Rules.PLACEMENT_START_LEVEL}")
        has("${Rules.PLACEMENT_PASS_NUMERATOR}/${Rules.PLACEMENT_PASS_DENOMINATOR} right")
        has("last ${Rules.PLACEMENT_FALLBACK_LAST} questions")
        has(Rules.LEITNER_INTERVAL_DAYS.joinToString(", ") + " days")
        has("Selection algorithm version ${Rules.SELECTION_ALGORITHM_VERSION}")
        has("Placement algorithm version ${Rules.PLACEMENT_ALGORITHM_VERSION}")
        // WHY-006: the pages it must cover.
        val ids = RulesText.sections().joinToString(" ") { it.ids }
        listOf(
            "SELECT-001", "SELECT-002", "SELECT-003", "SELECT-004", "SELECT-005", "SELECT-006", "TAG-003",
            "TODAY-008", "TODAY-009", "PLACE-005", "PLACE-009", "REVIEW-003",
            "SELECT-011", "SELECT-012", "TODAY-014", "TODAY-015", "TODAY-016", "REVIEW-008",
        ).forEach { assertTrue(it, ids.contains(it)) }
    }

    // WHY-004, TAG-005: the votes behind a tag, those before the reset not counted.
    @Test
    fun tagVotesListUpsOnTaggedWordsAndDownsThatChoseTheTag() {
        fun vote(id: String, up: Boolean, notRelevant: List<String>, changed: String) = VoteEntity(
            wordId = id, word = id, pos = "noun", wordLevel = 5, definition = "d", up = up, notRelevantTags = notRelevant,
            firstCastAt = Instant.parse(changed), lastChangedAt = Instant.parse(changed), source = VoteSource.TODAY,
        )
        val votes = listOf(
            VoteWithTags(vote("a", true, emptyList(), "2026-12-01T10:00:00Z"), listOf("work", "casual")),
            VoteWithTags(vote("b", false, listOf("work"), "2026-12-03T10:00:00Z"), listOf("work")),
            VoteWithTags(vote("c", false, listOf("food"), "2026-12-03T11:00:00Z"), listOf("work", "food")),
            VoteWithTags(vote("d", true, emptyList(), "2026-12-03T12:00:00Z"), listOf("food")),
        )
        val rows = TagVotes.forTag("work", votes, resetAt = Instant.parse("2026-12-02T00:00:00Z"))
        assertEquals(listOf("b", "a"), rows.map { it.wordId })
        assertEquals(listOf(true, false), rows.map { it.counted })
        assertEquals(listOf(false, true), rows.map { it.up })
    }

    // WHY-005: a level event's values, and the weekly-limit note.
    @Test
    fun levelEventText() {
        val event = LevelEventEntity(
            at = at, date = date, source = LevelEventSource.DAILY, wordId = "w1", word = "candid", pos = "adjective",
            wordLevel = 7, definition = "frank", outcome = 1, expected = 0.5, scoreBefore = 6.0, scoreAfter = 6.15,
            levelBefore = 6, levelAfter = 6, heldByWeeklyLimit = true,
        )
        assertEquals("Word of the day · candid (level 7)", LevelEventText.title(event))
        val facts = LevelEventText.facts(event).associate { it.label to it.value }
        assertEquals("Right", facts["Outcome"])
        assertEquals("50%", facts["Expected chance (p)"])
        assertEquals("6 → 6.15", facts["Level score (s)"])
        assertEquals("6 → 6", facts["Level (L)"])
        assertEquals("held by the weekly limit", facts["Note"])
        val placement = event.copy(source = LevelEventSource.PLACEMENT, word = null, outcome = null, expected = null, heldByWeeklyLimit = false)
        assertEquals("Placement test", LevelEventText.title(placement))
        assertEquals(listOf("Level score (s)", "Level (L)"), LevelEventText.facts(placement).map { it.label })
        // TODAY-015, TODAY-016: a knew-it top-up and a lifted move say so.
        val top = event.copy(knewIt = true, heldByWeeklyLimit = false, weeklyLimitLifted = true, levelAfter = 7)
        val topFacts = LevelEventText.facts(top).associate { it.label to it.value }
        assertEquals("I already knew this", topFacts["Outcome"])
        assertEquals("knew-it top-up: ${WhyNumbers.num(Rules.KNEW_IT_LEARNING_RATE - Rules.LEVEL_LEARNING_RATE, 3)} × (1 − p)", topFacts["Step"])
        assertEquals("weekly limit lifted by ${Rules.KNEW_IT_STREAK_FOR_LIFT} knew-it answers in a row", topFacts["Note"])
    }

    // WHY-005: the per-level table and the rule that placed the user.
    @Test
    fun placementTableAndRule() {
        fun q(n: Int, level: Int, correct: Boolean) = PlacementQuestionEntity(
            placementId = 1, number = n, wordId = "w$n", word = "w$n", pos = "noun", wordLevel = level, definition = "d",
            askedLevel = level, options = emptyList(), correctOption = 0, chosenOption = if (correct) 0 else null, correct = correct,
        )
        val table = PlacementText.table(listOf(q(1, 4, true), q(2, 5, true), q(3, 6, false), q(4, 5, false), q(5, 4, true), q(6, 5, true)))
        assertEquals(listOf(4, 5, 6), table.map { it.level })
        assertEquals(listOf(2, 3, 1), table.map { it.asked })
        assertEquals(listOf(2, 2, 0), table.map { it.correct })
        assertEquals(listOf("100%", "67%", "0%"), table.map { it.accuracy })
        val placement = PlacementEntity(1, at, date, PlacementSource.PLACEMENT, 1, 5, PlacementRule.THRESHOLD)
        assertEquals(
            "Highest level asked at least ${Rules.PLACEMENT_MIN_ASKED} times with at least " +
                "${Rules.PLACEMENT_PASS_NUMERATOR}/${Rules.PLACEMENT_PASS_DENOMINATOR} right",
            PlacementText.rule(placement),
        )
        assertTrue(PlacementText.rule(placement.copy(rule = PlacementRule.FALLBACK)).startsWith("Fallback"))
        assertEquals("Skipped: placed at level ${Rules.SKIP_LEVEL}", PlacementText.rule(placement.copy(rule = PlacementRule.SKIPPED)))
    }

    // SETTINGS-009: the dataset line and attribution lines come from the stored file's values.
    @Test
    fun aboutTextReadsTheDataset() {
        val info = DatasetInfoEntity(datasetVersion = "2030.01.01", schemaVersion = 1, license = "CC0", attribution = listOf("One · x · https://example.org/a.", "Two"))
        assertEquals("Words: dataset 2030.01.01, CC0", AboutText.datasetLine(info))
        assertEquals(listOf("One · x · https://example.org/a.", "Two"), AboutText.attributionLines(info))
        assertEquals("https://example.org/a", AboutText.linkIn(info.attribution[0]))
        assertEquals(null, AboutText.linkIn("Two"))
    }

    @Test
    fun numbers() {
        assertEquals("0.5", WhyNumbers.num(0.5))
        assertEquals("1.08", WhyNumbers.num(1.0791))
        assertEquals("180", WhyNumbers.num(180.0))
        assertEquals("3.1%", WhyNumbers.percent(0.031))
        assertEquals("Practice word 2", WhyLabels.purpose(Rules.practicePurpose(2)))
    }
}
