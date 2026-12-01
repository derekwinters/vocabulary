package com.derekwinters.vocabulary.today

import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import com.derekwinters.vocabulary.data.WordRecordEntity
import com.derekwinters.vocabulary.data.WordRecordKind
import com.derekwinters.vocabulary.words.Example
import com.derekwinters.vocabulary.words.LevelInfo
import com.derekwinters.vocabulary.words.TagGroup
import com.derekwinters.vocabulary.words.TagInfo
import com.derekwinters.vocabulary.words.Word
import com.derekwinters.vocabulary.words.WordSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** Requirement IDs refer to docs/spec/today.md (TODAY-) and docs/spec/words.md (WORD-). */
class TodayCardsTest {

    private val tags = listOf(
        TagInfo("work", "Work", TagGroup.TOPIC),
        TagInfo("family", "Family", TagGroup.TOPIC),
        TagInfo("food", "Food", TagGroup.TOPIC),
        TagInfo("casual", "Casual", TagGroup.REGISTER),
    )

    private val levels = listOf(LevelInfo(5, "Confident", "B2", 3.4, 3.8))

    private fun word(
        text: String = "collaborate",
        forms: List<String> = emptyList(),
        examples: List<Example> = emptyList(),
    ) = Word(
        id = text,
        word = text,
        level = 5,
        zipf = 3.5,
        pos = "verb",
        ipa = "kəˈlabəɹeɪt",
        definition = "work together on a common enterprise or project",
        otherDefinitions = listOf("cooperate as a traitor"),
        forms = forms,
        examples = examples,
        usageTip = "Means to work together on something.",
        synonyms = listOf("join forces", "cooperate"),
        tags = listOf("work", "formal"),
        placementEligible = true,
    )

    private fun option(id: String, definition: String) = WordSnapshot(id, id, "verb", 5, definition)

    private fun record(chosenOption: Int?, answered: Boolean = true) = WordRecordEntity(
        id = 7,
        date = LocalDate.of(2026, 12, 4),
        kind = WordRecordKind.DAILY,
        purpose = "daily",
        wordId = "collaborate",
        word = "collaborate",
        pos = "verb",
        wordLevel = 5,
        definition = "work together on a common enterprise or project",
        options = listOf(
            option("hurry", "move fast"),
            option("collaborate", "work together on a common enterprise or project"),
            option("argue", "have a disagreement"),
            option("borrow", "take for a while"),
        ),
        correctOption = 1,
        chosenAt = Instant.parse("2026-12-04T14:40:00Z"),
        traceId = 3,
        answeredAt = if (answered) Instant.parse("2026-12-04T14:41:00Z") else null,
        chosenOption = chosenOption,
        correct = if (answered) chosenOption == 1 else null,
    )

    // TODAY-005: a regular inflection of the headword is highlighted where it occurs.
    @Test
    fun highlightsARegularInflection() {
        val shown = TodayCards.examples(
            word(examples = listOf(Example("We collaborated on the presentation.", listOf("work")))),
            contexts = emptyList(),
            tags = tags,
        )
        assertEquals(3 until 15, shown.single().highlight)
        assertEquals("collaborated", shown.single().text.substring(shown.single().highlight!!))
    }

    // TODAY-005, WORD-004: a listed irregular form is highlighted too, ignoring case.
    @Test
    fun highlightsAnIrregularFormIgnoringCase() {
        val shown = TodayCards.examples(
            word(text = "go", forms = listOf("went"), examples = listOf(Example("Went home early, then slept.", emptyList()))),
            contexts = emptyList(),
            tags = tags,
        )
        assertEquals(0 until 4, shown.single().highlight)
    }

    // TODAY-005: an example without the word is still shown, with nothing highlighted.
    @Test
    fun noOccurrenceHighlightsNothing() {
        val shown = TodayCards.examples(
            word(examples = listOf(Example("Nothing to see here.", emptyList()))),
            contexts = emptyList(),
            tags = tags,
        )
        assertNull(shown.single().highlight)
    }

    // TODAY-005: examples are ranked by the user's contexts (ExampleRanking) and each lists the
    // contexts it matched, by label.
    @Test
    fun examplesAreRankedAndLabelled() {
        val w = word(
            examples = listOf(
                Example("We collaborated on the presentation.", listOf("work")),
                Example("Let's collaborate on the grocery list.", listOf("food", "family")),
                Example("They collaborate on songs.", listOf("casual")),
                Example("Collaborate with your sister.", listOf("family")),
            ),
        )
        val shown = TodayCards.examples(w, contexts = listOf("family", "food"), tags = tags)
        assertEquals(
            listOf(
                "Let's collaborate on the grocery list.",
                "Collaborate with your sister.",
                "They collaborate on songs.",
            ),
            shown.map { it.text },
        )
        assertEquals(listOf("Food", "Family"), shown[0].matchedContexts)
        assertEquals(listOf("Family"), shown[1].matchedContexts)
        assertEquals(emptyList<String>(), shown[2].matchedContexts)
    }

    // TODAY-005: the highlight is drawn as a style over exactly the matched characters.
    @Test
    fun highlightedTextStylesTheRange() {
        val style = SpanStyle(fontWeight = FontWeight.Bold)
        val text = TodayCards.highlighted(ExampleUi("We collaborated on it.", 3 until 15, emptyList()), style)
        assertEquals("We collaborated on it.", text.text)
        val span = text.spanStyles.single()
        assertEquals(3, span.start)
        assertEquals(15, span.end)
        assertEquals(style, span.item)
        assertTrue(TodayCards.highlighted(ExampleUi("No word.", null, emptyList()), style).spanStyles.isEmpty())
    }

    // TODAY-002: the quiz is the stored options in stored order, with the word and its level.
    @Test
    fun quizUsesTheStoredOptions() {
        val quiz = TodayCards.quiz(record(chosenOption = null, answered = false))
        assertEquals(7L, quiz.recordId)
        assertEquals("collaborate", quiz.word)
        assertEquals("verb", quiz.pos)
        assertEquals(5, quiz.level)
        assertEquals(listOf("move fast", "work together on a common enterprise or project", "have a disagreement", "take for a while"), quiz.options)
    }

    // TODAY-003, TODAY-004: the card holds the answer and every TODAY-004 field.
    @Test
    fun cardHoldsTheAnswerAndTheWord() {
        val w = word(examples = listOf(Example("We collaborated on the presentation.", listOf("work"))))
        val card = TodayCards.card(record(chosenOption = 2), w, levels, tags, contexts = listOf("work"))
        assertEquals(AnswerKind.WRONG, card.answer.kind)
        assertEquals("have a disagreement", card.answer.chosenDefinition)
        assertEquals("work together on a common enterprise or project", card.answer.rightDefinition)
        assertEquals("collaborate", card.word)
        assertEquals("kəˈlabəɹeɪt", card.ipa)
        assertEquals("verb", card.pos)
        assertEquals("Level 5 · B2 · Confident", card.levelLabel)
        assertEquals(listOf("cooperate as a traitor"), card.otherDefinitions)
        assertEquals(listOf("Work"), card.examples.single().matchedContexts)
        assertEquals("Means to work together on something.", card.usageTip)
        assertEquals(listOf("join forces", "cooperate"), card.synonyms)
        assertEquals(3L, card.traceId)
        assertEquals(WordSnapshot("collaborate", "collaborate", "verb", 5, "work together on a common enterprise or project"), card.snapshot)

        assertEquals(AnswerKind.CORRECT, TodayCards.card(record(chosenOption = 1), w, levels, tags, emptyList()).answer.kind)
        val dontKnow = TodayCards.card(record(chosenOption = null), w, levels, tags, emptyList()).answer
        assertEquals(AnswerKind.DONT_KNOW, dontKnow.kind)
        assertNull(dontKnow.chosenDefinition)
    }

    // WORD-011: a word no longer in the list shows its snapshot only.
    @Test
    fun missingWordShowsTheSnapshotOnly() {
        val card = TodayCards.card(record(chosenOption = 1), word = null, levels = emptyList(), tags = tags, contexts = emptyList())
        assertEquals("collaborate", card.word)
        assertEquals("work together on a common enterprise or project", card.definition)
        assertEquals("Level 5", card.levelLabel)
        assertNull(card.ipa)
        assertNull(card.usageTip)
        assertTrue(card.examples.isEmpty())
        assertTrue(card.otherDefinitions.isEmpty())
        assertTrue(card.synonyms.isEmpty())
    }
}
