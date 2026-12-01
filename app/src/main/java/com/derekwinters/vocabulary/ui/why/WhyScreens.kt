package com.derekwinters.vocabulary.ui.why

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.derekwinters.vocabulary.data.PlacementQuestionEntity
import com.derekwinters.vocabulary.data.TraceCandidateEntity
import com.derekwinters.vocabulary.data.VocabularyRepository
import com.derekwinters.vocabulary.ui.common.FullWindowScreen
import com.derekwinters.vocabulary.why.Fact
import com.derekwinters.vocabulary.why.LevelEventText
import com.derekwinters.vocabulary.why.PlacementText
import com.derekwinters.vocabulary.why.RulesText
import com.derekwinters.vocabulary.why.TraceLock
import com.derekwinters.vocabulary.why.TraceText
import com.derekwinters.vocabulary.why.WhyLabels
import com.derekwinters.vocabulary.why.WhyNumbers
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** WHY-001: the five entries of "How it works", in order. */
enum class WhyEntry(val key: String, val title: String, val subtitle: String, val route: String) {
    WORD_CHOICES("choices", "Word choices", "Why each word was chosen", WhyRoutes.WORD_CHOICES),
    TAG_WEIGHTS("tags", "Tag weights", "How your votes weigh each tag", WhyRoutes.TAG_WEIGHTS),
    LEVEL_HISTORY("levels", "Level history", "Every change to your level", WhyRoutes.LEVEL_HISTORY),
    PLACEMENTS("placements", "Placement tests", "Every placement question and result", WhyRoutes.PLACEMENTS),
    RULES("rules", "The rules", "The formulas and numbers in use now", WhyRoutes.RULES),
    ;

    val testTag: String get() = "why-entry-$key"
}

const val HOW_IT_WORKS_TITLE = "How it works"

/** Identifies the Word choices row of trace [traceId] in tests. */
fun traceRowTag(traceId: Long): String = "why-trace-$traceId"

/** Identifies the trace screen's lock message in tests. */
const val TRACE_LOCKED_TAG = "why-trace-locked"

// SETTINGS-008: dates and times in the device's locale format.
private fun dateText(date: LocalDate): String = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(date)

private fun dateTimeText(at: Instant, clock: Clock): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).format(at.atZone(clock.zone))

private inline fun <reified VM : androidx.lifecycle.ViewModel> factory(crossinline create: () -> VM) =
    viewModelFactory { initializer { create() } }

/** WHY-001: "How it works". */
@Composable
fun HowItWorksScreen(onOpen: (String) -> Unit, onBack: () -> Unit) {
    FullWindowScreen(HOW_IT_WORKS_TITLE, onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            Text(
                "Everything the app decides, and why. Nothing here changes your data.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
            WhyEntry.entries.forEach { entry ->
                ListItem(
                    headlineContent = { Text(entry.title) },
                    supportingContent = { Text(entry.subtitle) },
                    modifier = Modifier.clickable { onOpen(entry.route) }.testTag(entry.testTag),
                )
            }
        }
    }
}

/** WHY-003, WHY-002: every trace, newest first; an unanswered word's row cannot be opened. */
@Composable
fun WordChoicesScreen(repository: VocabularyRepository, onOpenTrace: (Long) -> Unit, onBack: () -> Unit) {
    val vm: WordChoicesViewModel = viewModel(factory = factory { WordChoicesViewModel(repository) })
    val rows by vm.rows.collectAsStateWithLifecycle()
    FullWindowScreen(WhyEntry.WORD_CHOICES.title, onBack) { padding ->
        val list = rows ?: return@FullWindowScreen
        if (list.isEmpty()) {
            Empty(padding, "No word has been chosen yet.")
            return@FullWindowScreen
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            items(list, key = { it.traceId }) { row ->
                val title = WhyLabels.purpose(row.purpose) + " · " + dateText(row.date)
                if (row.locked) {
                    // WHY-002 invariant: neither the word nor the trace is shown.
                    ListItem(
                        headlineContent = { Text(title) },
                        supportingContent = { Text(TraceLock.MESSAGE) },
                        leadingContent = { Icon(Icons.Filled.Lock, contentDescription = "Locked") },
                        modifier = Modifier.testTag(traceRowTag(row.traceId)),
                    )
                } else {
                    ListItem(
                        headlineContent = { Text(row.word) },
                        supportingContent = { Text(title) },
                        modifier = Modifier
                            .clickable(role = Role.Button) { onOpenTrace(row.traceId) }
                            .testTag(traceRowTag(row.traceId)),
                    )
                }
            }
        }
    }
}

/** WHY-003: one selection trace, or the lock message while its word is unanswered (WHY-002). */
@Composable
fun TraceScreen(repository: VocabularyRepository, traceId: Long, onBack: () -> Unit) {
    val vm: TraceViewModel = viewModel(key = "trace-$traceId", factory = factory { TraceViewModel(repository, traceId) })
    val state by vm.state.collectAsStateWithLifecycle()
    TraceContent(state, onBack)
}

/** WHY-003: the trace screen for [state]. Stateless, so the screen gallery and store shot can draw it. */
@Composable
internal fun TraceContent(state: TraceState, onBack: () -> Unit) {
    FullWindowScreen("Why this word?", onBack) { padding ->
        when (val s = state) {
            TraceState.Loading -> Unit
            TraceState.Locked -> Message(padding, TraceLock.MESSAGE, Modifier.testTag(TRACE_LOCKED_TAG), locked = true)
            TraceState.Missing -> Empty(padding, "This word choice is not on this phone.")
            is TraceState.Shown -> TraceDetail(s, padding)
        }
    }
}

@Composable
private fun TraceDetail(s: TraceState.Shown, padding: PaddingValues) {
    val trace = s.trace
    val chosen = s.candidates.firstOrNull { it.chosen }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        item {
            Column(Modifier.padding(16.dp)) {
                Text(trace.chosenWord, style = MaterialTheme.typography.headlineMedium)
                Text(
                    WhyLabels.purpose(trace.purpose) + " · " + dateText(trace.date),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (chosen != null) {
                    Text(TraceText.sentence(trace, chosen), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 12.dp))
                }
                Facts(TraceText.facts(trace), Modifier.padding(top = 12.dp))
                SectionTitle("Top candidates")
                Text(
                    "Tap a word to see its tags and their weights.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(s.candidates, key = { it.id }) { c -> CandidateCard(c, s.tagLabels) }
    }
}

@Composable
private fun CandidateCard(c: TraceCandidateEntity, tagLabels: Map<String, String>) {
    var expanded by rememberSaveable(c.id) { mutableStateOf(false) }
    val colors = if (c.chosen) {
        CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    } else {
        CardDefaults.cardColors()
    }
    Card(
        colors = colors,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clickable(onClickLabel = if (expanded) "Hide tags" else "Show tags") { expanded = !expanded },
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "#${c.poolRank} ${c.word}" + if (c.chosen) " · chosen" else "",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (c.chosen) FontWeight.Bold else null,
                    modifier = Modifier.weight(1f),
                )
                Text(WhyNumbers.percent(c.probability), style = MaterialTheme.typography.titleMedium)
            }
            Text("Level ${c.wordLevel} · ${c.pos}", style = MaterialTheme.typography.bodyMedium)
            Text(TraceText.scoreLine(c), style = MaterialTheme.typography.bodySmall)
            if (expanded) {
                if (c.tags.isEmpty()) {
                    Text("No tags", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                }
                c.tags.forEach { use ->
                    Text(
                        "${tagLabels[use.tag] ?: use.tag}: weight ${WhyNumbers.num(use.weight, 3)}",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

/** WHY-004: every tag's weight, heaviest first; a tag opens its votes. */
@Composable
fun TagWeightsScreen(repository: VocabularyRepository, clock: Clock, onOpenTag: (String) -> Unit, onBack: () -> Unit) {
    val vm: TagWeightsViewModel = viewModel(factory = factory { TagWeightsViewModel(repository) })
    val state by vm.state.collectAsStateWithLifecycle()
    TagWeightsContent(state, clock, onOpenTag, onBack)
}

/** WHY-004: the tag weights screen for [state] (null while loading). Stateless, so the screen gallery can draw it. */
@Composable
internal fun TagWeightsContent(state: TagWeightsState?, clock: Clock, onOpenTag: (String) -> Unit, onBack: () -> Unit) {
    FullWindowScreen(WhyEntry.TAG_WEIGHTS.title, onBack) { padding ->
        val s = state ?: return@FullWindowScreen
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            item {
                Text(
                    (s.resetAt?.let { "Last reset on ${dateTimeText(it, clock)}. " } ?: "") +
                        "u is the counted thumbs up, d the counted \"not relevant\" thumbs down.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
            items(s.rows, key = { it.tag.id }) { row ->
                ListItem(
                    headlineContent = { Text(row.tag.label) },
                    supportingContent = { Text("${row.tag.group.json} · u ${row.ups} · d ${row.downs}") },
                    trailingContent = { Text(WhyNumbers.num(row.weight, 3), style = MaterialTheme.typography.titleMedium) },
                    modifier = Modifier.clickable { onOpenTag(row.tag.id) },
                )
            }
        }
    }
}

/** WHY-004: the votes behind one tag; votes before the last reset are listed, not counted. */
@Composable
fun TagVotesScreen(repository: VocabularyRepository, clock: Clock, tagId: String, onBack: () -> Unit) {
    val vm: TagVotesViewModel = viewModel(key = "tag-$tagId", factory = factory { TagVotesViewModel(repository, tagId) })
    val state by vm.state.collectAsStateWithLifecycle()
    FullWindowScreen(state?.label ?: WhyEntry.TAG_WEIGHTS.title, onBack) { padding ->
        val s = state ?: return@FullWindowScreen
        if (s.rows.isEmpty()) {
            Empty(padding, "No votes have touched this tag.")
            return@FullWindowScreen
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            items(s.rows, key = { it.wordId }) { row ->
                val counted = if (row.counted) {
                    "counted"
                } else {
                    "not counted (before reset on ${s.resetAt?.let { dateTimeText(it, clock) } ?: ""})"
                }
                ListItem(
                    headlineContent = { Text(row.word) },
                    supportingContent = { Text("${dateTimeText(row.lastChangedAt, clock)} · $counted") },
                    trailingContent = { Text(if (row.up) "Up" else "Down") },
                )
            }
        }
    }
}

/** WHY-005: every level event, newest first. */
@Composable
fun LevelHistoryScreen(repository: VocabularyRepository, clock: Clock, onBack: () -> Unit) {
    val vm: LevelHistoryViewModel = viewModel(factory = factory { LevelHistoryViewModel(repository) })
    val events by vm.events.collectAsStateWithLifecycle()
    FullWindowScreen(WhyEntry.LEVEL_HISTORY.title, onBack) { padding ->
        val list = events ?: return@FullWindowScreen
        if (list.isEmpty()) {
            Empty(padding, "Your level has not changed yet.")
            return@FullWindowScreen
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            items(list, key = { it.id }) { event ->
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(LevelEventText.title(event), style = MaterialTheme.typography.titleMedium)
                    Text(dateTimeText(event.at, clock), style = MaterialTheme.typography.bodySmall)
                    Facts(LevelEventText.facts(event), Modifier.padding(top = 4.dp))
                }
                HorizontalDivider()
            }
        }
    }
}

/** WHY-005: every placement record, newest first. */
@Composable
fun PlacementsScreen(repository: VocabularyRepository, clock: Clock, onOpenPlacement: (Long) -> Unit, onBack: () -> Unit) {
    val vm: PlacementsViewModel = viewModel(factory = factory { PlacementsViewModel(repository) })
    val placements by vm.placements.collectAsStateWithLifecycle()
    FullWindowScreen(WhyEntry.PLACEMENTS.title, onBack) { padding ->
        val list = placements ?: return@FullWindowScreen
        if (list.isEmpty()) {
            Empty(padding, "No placement test yet.")
            return@FullWindowScreen
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            items(list, key = { it.id }) { p ->
                ListItem(
                    headlineContent = { Text("${WhyLabels.placementSource(p.source)} · level ${p.placedLevel}") },
                    supportingContent = { Text(dateTimeText(p.at, clock)) },
                    modifier = Modifier.clickable { onOpenPlacement(p.id) },
                )
            }
        }
    }
}

/** WHY-005: one placement record: the per-level table, every question, and the rule used. */
@Composable
fun PlacementDetailScreen(repository: VocabularyRepository, clock: Clock, placementId: Long, onBack: () -> Unit) {
    val vm: PlacementDetailViewModel = viewModel(
        key = "placement-$placementId",
        factory = factory { PlacementDetailViewModel(repository, placementId) },
    )
    val detail by vm.detail.collectAsStateWithLifecycle()
    FullWindowScreen(WhyEntry.PLACEMENTS.title, onBack) { padding ->
        val d = detail ?: return@FullWindowScreen
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            item {
                Column(Modifier.padding(16.dp)) {
                    Text(dateTimeText(d.placement.at, clock), style = MaterialTheme.typography.bodyMedium)
                    Facts(PlacementText.facts(d.placement), Modifier.padding(top = 8.dp))
                    if (d.questions.isNotEmpty()) {
                        SectionTitle("By level")
                        Row(Modifier.fillMaxWidth()) {
                            listOf("Level", "Asked", "Right", "Accuracy").forEach {
                                Text(it, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                            }
                        }
                        PlacementText.table(d.questions).forEach { row ->
                            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                                listOf(row.level.toString(), row.asked.toString(), row.correct.toString(), row.accuracy).forEach {
                                    Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                        SectionTitle("Every question")
                    }
                }
            }
            items(d.questions, key = { it.id }) { q -> PlacementQuestion(q) }
        }
    }
}

@Composable
private fun PlacementQuestion(q: PlacementQuestionEntity) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            "${q.number}. ${q.word} (${q.pos}) · asked at level ${q.askedLevel} · " + if (q.correct) "right" else "wrong",
            style = MaterialTheme.typography.titleSmall,
        )
        q.options.forEachIndexed { i, option ->
            val marks = buildList {
                if (i == q.correctOption) add("right answer")
                if (i == q.chosenOption) add("your answer")
            }
            Text(
                "${'A' + i}. ${option.definition}" + if (marks.isEmpty()) "" else " (${marks.joinToString(", ")})",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (marks.isEmpty()) null else FontWeight.Bold,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        if (q.chosenOption == null) {
            Text("Your answer: I don't know", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
        }
    }
    HorizontalDivider()
}

/** WHY-006: the formulas and constants, generated from the constants the code uses. */
@Composable
fun RulesScreen(onBack: () -> Unit) {
    FullWindowScreen(WhyEntry.RULES.title, onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
            RulesText.sections().forEach { section ->
                SectionTitle(section.title)
                Text(section.ids, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                section.lines.forEach { line ->
                    Text(line, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun Facts(facts: List<Fact>, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        facts.forEach { fact ->
            Row(Modifier.fillMaxWidth()) {
                Text(fact.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(fact.value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, textAlign = TextAlign.End)
            }
        }
    }
}

@Composable
private fun Empty(padding: PaddingValues, text: String) = Message(padding, text)

/** A centred message filling the screen; [locked] adds the lock icon (WHY-002). */
@Composable
private fun Message(padding: PaddingValues, text: String, modifier: Modifier = Modifier, locked: Boolean = false) {
    Column(
        Modifier.fillMaxSize().padding(padding).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (locked) {
            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(32.dp).padding(bottom = 8.dp))
        }
        Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = modifier)
    }
}
