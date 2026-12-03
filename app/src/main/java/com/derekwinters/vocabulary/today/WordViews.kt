package com.derekwinters.vocabulary.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.derekwinters.vocabulary.R

/** Test tags of the quiz and the revealed card. */
object WordTags {
    const val QUIZ = "word-quiz"
    const val DONT_KNOW = "quiz-dont-know"
    const val CARD = "word-card"
    const val WHY = "card-why"
    const val KNEW_IT = "card-knew-it"
    const val KNEW_IT_DONE = "card-knew-it-done"
    const val PRACTICE = "card-practice"
    const val ANOTHER = "practice-another"
    const val DONE = "practice-done"
    const val UNAVAILABLE = "word-unavailable"

    fun option(index: Int): String = "quiz-option-$index"
}

private val PagePadding = 16.dp
private val SectionGap = 20.dp

/** A scrolling page for the quiz or the card, with the screen's own padding. */
@Composable
internal fun WordPage(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(PagePadding),
    ) { content() }
}

/** While the word is being chosen. */
@Composable
internal fun WordLoading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

/** TODAY-007, WORD-007: the word list could not be loaded; nothing else is shown. */
@Composable
internal fun WordUnavailable(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(PagePadding).testTag(WordTags.UNAVAILABLE), contentAlignment = Alignment.Center) {
        Text(
            stringResource(R.string.word_list_unavailable),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * PLACE-003, TODAY-002: the question under [header]: the word with its part of speech, its four
 * definitions and "I don't know". A tap answers at once ([onAnswer] with the option's index, or
 * null for "I don't know"); there is no submit.
 */
@Composable
fun WordQuiz(quiz: QuizUi, header: String, onAnswer: (Int?) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().testTag(WordTags.QUIZ)) {
        Text(header, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(8.dp))
        Text(
            quiz.word,
            style = MaterialTheme.typography.displaySmall,
            modifier = Modifier.semantics { heading() },
        )
        Text(quiz.pos, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(SectionGap))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            quiz.options.forEachIndexed { index, definition ->
                OutlinedCard(
                    onClick = { onAnswer(index) },
                    modifier = Modifier.fillMaxWidth().testTag(WordTags.option(index)),
                ) {
                    Text(definition, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        TextButton(
            onClick = { onAnswer(null) },
            modifier = Modifier.align(Alignment.CenterHorizontally).testTag(WordTags.DONT_KNOW),
        ) { Text(stringResource(R.string.quiz_dont_know)) }
    }
}

/** TODAY-003: "Correct", "Not quite" with the choice struck through, or "You didn't know this one"; the right definition highlighted. */
@Composable
private fun AnswerBanner(answer: AnswerUi) {
    val title = when (answer.kind) {
        AnswerKind.CORRECT -> R.string.answer_correct
        AnswerKind.WRONG -> R.string.answer_wrong
        AnswerKind.DONT_KNOW -> R.string.answer_dont_know
    }
    val titleColor = if (answer.kind == AnswerKind.CORRECT) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium, color = titleColor)
        val chosen = answer.chosenDefinition
        if (answer.kind == AnswerKind.WRONG && chosen != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                chosen,
                style = MaterialTheme.typography.bodyMedium,
                textDecoration = TextDecoration.LineThrough,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(answer.rightDefinition, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(12.dp))
        }
    }
}

/**
 * TODAY-014: "I already knew this" under a correct answer, offered only where [onKnewIt] is given
 * (Today and practice, never the word detail); once tapped, the note "You already knew this".
 */
@Composable
private fun KnewItRow(knewIt: KnewItUi, onKnewIt: (() -> Unit)?) {
    when (knewIt) {
        KnewItUi.NONE -> Unit
        KnewItUi.OFFERED -> if (onKnewIt != null) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onKnewIt, modifier = Modifier.testTag(WordTags.KNEW_IT)) {
                Text(stringResource(R.string.card_knew_it))
            }
        }
        KnewItUi.KNOWN -> {
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.card_knew_it_done),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag(WordTags.KNEW_IT_DONE),
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(6.dp))
}

/** TODAY-005: one example, the word highlighted, with the user's contexts it matched as small labels. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExampleRow(example: ExampleUi) {
    val highlight = SpanStyle(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
    Column(Modifier.fillMaxWidth()) {
        Text(TodayCards.highlighted(example, highlight), style = MaterialTheme.typography.bodyLarge)
        if (example.matchedContexts.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                example.matchedContexts.forEach { label ->
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                    }
                }
            }
        }
    }
}

/**
 * TODAY-003, TODAY-004: the revealed card, in order: the answer, with "I already knew this" under
 * a correct one where [onKnewIt] is given (TODAY-014; the note "You already knew this" once
 * tapped, wherever the card shows); the word; IPA; part of speech;
 * level; definition; "Also means"; examples (TODAY-005); "Use it today"; synonyms; [voteRow]
 * (thumbs up and down, TAG-001); "Why this word?" (WHY-002, shown when the card has a trace);
 * then [actions] ("Practice another word" on Today, TODAY-012's buttons on practice).
 */
@Composable
fun WordCard(
    card: WordCardUi,
    onWhy: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onKnewIt: (() -> Unit)? = null,
    voteRow: @Composable () -> Unit = {},
    actions: @Composable () -> Unit = {},
) {
    Column(modifier.fillMaxWidth().testTag(WordTags.CARD)) {
        AnswerBanner(card.answer)
        KnewItRow(card.knewIt, onKnewIt)
        Spacer(Modifier.height(SectionGap))
        HorizontalDivider()
        Spacer(Modifier.height(SectionGap))

        Text(card.word, style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { heading() })
        card.ipa?.let {
            Text("/$it/", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(card.pos, style = MaterialTheme.typography.titleMedium, fontStyle = FontStyle.Italic)
        Spacer(Modifier.height(4.dp))
        Text(card.levelLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(12.dp))
        Text(card.definition, style = MaterialTheme.typography.bodyLarge)

        if (card.otherDefinitions.isNotEmpty()) {
            Spacer(Modifier.height(SectionGap))
            SectionTitle(stringResource(R.string.card_also_means))
            card.otherDefinitions.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
        }

        if (card.examples.isNotEmpty()) {
            Spacer(Modifier.height(SectionGap))
            SectionTitle(stringResource(R.string.card_examples))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                card.examples.forEach { ExampleRow(it) }
            }
        }

        card.usageTip?.let { tip ->
            Spacer(Modifier.height(SectionGap))
            SectionTitle(stringResource(R.string.card_use_it_today))
            Text(tip, style = MaterialTheme.typography.bodyLarge)
        }

        if (card.synonyms.isNotEmpty()) {
            Spacer(Modifier.height(SectionGap))
            SectionTitle(stringResource(R.string.card_synonyms))
            Text(card.synonyms.joinToString(", "), style = MaterialTheme.typography.bodyLarge)
        }

        Spacer(Modifier.height(SectionGap))
        voteRow()

        card.traceId?.let { traceId ->
            TextButton(onClick = { onWhy(traceId) }, modifier = Modifier.testTag(WordTags.WHY)) {
                Text(stringResource(R.string.card_why))
            }
        }
        Spacer(Modifier.height(8.dp))
        actions()
    }
}
