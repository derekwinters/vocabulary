package com.derekwinters.vocabulary.store

import com.derekwinters.vocabulary.data.WordRecordEntity
import com.derekwinters.vocabulary.data.WordRecordKind
import com.derekwinters.vocabulary.rules.Rules
import com.derekwinters.vocabulary.today.TodayCards
import com.derekwinters.vocabulary.today.WordUiState
import com.derekwinters.vocabulary.words.Example
import com.derekwinters.vocabulary.words.LevelInfo
import com.derekwinters.vocabulary.words.TagGroup
import com.derekwinters.vocabulary.words.TagInfo
import com.derekwinters.vocabulary.words.Word
import com.derekwinters.vocabulary.words.WordSnapshot
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * STORE-SHOT-006: the showcase data behind every store shot, built straight into each screen's
 * state. No database, no `VocabularyApp`, no randomness: the time is a fixed clock
 * (CORE-CLOCK-001) and every value is written out here, so the same commit always draws the same
 * pixels. Each tab's showcase state is added here with its screen; tabs still placeholders
 * (HOME-001) need none.
 */
object ShowcaseFixture {
    /** STORE-SHOT-006: a weekday (Friday 4 December 2026) at 9:40 AM in New York. */
    val zone: ZoneId = ZoneId.of("America/New_York")
    val now: LocalDateTime = LocalDateTime.of(2026, 12, 4, 9, 40)
    val clock: Clock = Clock.fixed(now.atZone(zone).toInstant(), zone)
    val today: LocalDate = now.toLocalDate()

    /** The user's daily contexts (PLACE-002). */
    val contexts: List<String> = listOf("family", "entertainment")

    private val levels = listOf(LevelInfo(5, "Confident", "B2", 3.4, 3.8))

    private val tags = listOf(
        TagInfo("entertainment", "Entertainment", TagGroup.TOPIC),
        TagInfo("family", "Family", TagGroup.TOPIC),
        TagInfo("communication", "Communication", TagGroup.TOPIC),
        TagInfo("social", "Social", TagGroup.TOPIC),
        TagInfo("shopping", "Shopping", TagGroup.TOPIC),
        TagInfo("emotions", "Emotions", TagGroup.TOPIC),
        TagInfo("casual", "Casual", TagGroup.REGISTER),
    )

    /** The word of the day: "amusing", as in the bundled word list (CC BY-SA 4.0, docs/licenses.md). */
    private val amusing = Word(
        id = "amusing",
        word = "amusing",
        level = 5,
        zipf = 3.76,
        pos = "adjective",
        ipa = "əˈmjuːzɪŋ",
        definition = "providing enjoyment; pleasantly entertaining",
        otherDefinitions = listOf("arousing or provoking laughter"),
        forms = emptyList(),
        examples = listOf(
            Example("I found the movie amusing, but not as funny as everyone said.", listOf("entertainment")),
            Example("His texts are always amusing, even when he's complaining.", listOf("communication", "social")),
            Example("It was amusing to watch my dad try to use the self-checkout.", listOf("family", "shopping")),
        ),
        usageTip = "Milder than 'hilarious'; means something made you smile rather than laugh hard.",
        synonyms = listOf("diverting"),
        tags = listOf("entertainment", "emotions", "casual"),
        placementEligible = true,
    )

    private fun option(id: String, pos: String, definition: String) = WordSnapshot(id, id, pos, 5, definition)

    /** Today's word of the day, answered correctly a few minutes ago (TODAY-003). */
    private val todayRecord = WordRecordEntity(
        id = 12,
        date = today,
        kind = WordRecordKind.DAILY,
        purpose = Rules.PURPOSE_DAILY,
        wordId = amusing.id,
        word = amusing.word,
        pos = amusing.pos,
        wordLevel = amusing.level,
        definition = amusing.definition,
        options = listOf(
            option("akin", "adjective", "similar in quality or character"),
            amusing.snapshot(),
            option("abnormal", "adjective", "not normal; not typical or usual or regular or conforming to a norm"),
            option("credible", "adjective", "capable of being believed"),
        ),
        correctOption = 1,
        chosenAt = now.minusMinutes(5).atZone(zone).toInstant(),
        traceId = 12,
        answeredAt = now.minusMinutes(4).atZone(zone).toInstant(),
        chosenOption = 1,
        correct = true,
    )

    /** STORE-SHOT-001: the Today tab, its word revealed (TODAY-004). */
    val todayState: WordUiState = WordUiState.Revealed(
        today,
        TodayCards.card(todayRecord, amusing, levels, tags, contexts),
    )
}
