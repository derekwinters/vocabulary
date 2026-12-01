package com.derekwinters.vocabulary.steering

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.derekwinters.vocabulary.VocabularyApp
import com.derekwinters.vocabulary.data.VocabularyRepository
import com.derekwinters.vocabulary.words.WordSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * TAG-001, TAG-002, TAG-004: reads and writes the votes cast from one place ([source], a
 * [com.derekwinters.vocabulary.data.VoteSource]). Writes run in [scope] (a ViewModel's, so a vote
 * is not lost when the screen goes away) one at a time, in the order they were asked for.
 */
class VoteController(
    private val repository: VocabularyRepository,
    private val scope: CoroutineScope,
    val source: String,
) {
    private val writes = Mutex()

    /** The vote row's state for [snapshot], as the vote changes. */
    fun observe(snapshot: WordSnapshot): Flow<VoteRowUi> = combine(
        repository.observeVote(snapshot.id),
        repository.tags,
        flow { emit(repository.currentWord(snapshot)?.tags.orEmpty()) },
    ) { vote, tags, wordTags -> VoteRows.ui(vote, wordTags, tags) }

    /**
     * TAG-001: a tap on [tapped] while [current] is the vote. Tapping the selected thumb clears
     * the vote; otherwise the tapped one replaces it. A thumbs down is saved at once with no tags
     * (what dismissing the sheet keeps, TAG-002); the caller opens the sheet.
     */
    fun tap(snapshot: WordSnapshot, current: VoteChoice?, tapped: VoteChoice): Job =
        when (VoteRows.tap(current, tapped)) {
            null -> write { repository.clearVote(snapshot.id) }
            VoteChoice.UP -> write { repository.vote(snapshot, up = true, notRelevantTags = emptyList(), source = source) }
            VoteChoice.DOWN -> write { repository.vote(snapshot, up = false, notRelevantTags = emptyList(), source = source) }
        }

    /** TAG-002: Done saves the down vote with [tagIds] not relevant (zero or more). */
    fun saveNotRelevant(snapshot: WordSnapshot, tagIds: List<String>): Job =
        write { repository.vote(snapshot, up = false, notRelevantTags = tagIds, source = source) }

    private fun write(block: suspend () -> Unit): Job = scope.launch { writes.withLock { block() } }
}

/**
 * The vote controls and tag reset for screens that have no ViewModel of their own to hold them,
 * such as the Review tab's history detail and Settings. One [VoteController] per source.
 */
class SteeringViewModel(private val repository: VocabularyRepository) : ViewModel() {
    private val controllers = mutableMapOf<String, VoteController>()

    fun votes(source: String): VoteController =
        controllers.getOrPut(source) { VoteController(repository, viewModelScope, source) }

    /** TAG-005: confirmed "Reset tag preferences"; stores the reset date-time. */
    fun resetTagPreferences(): Job = viewModelScope.launch { repository.resetTagPreferences() }

    companion object {
        fun factory(app: VocabularyApp): ViewModelProvider.Factory = viewModelFactory {
            initializer { SteeringViewModel(app.repository) }
        }
    }
}

/** The [SteeringViewModel] of the current navigation entry, on the app's repository. */
@Composable
fun steeringViewModel(): SteeringViewModel {
    val app = LocalContext.current.applicationContext as VocabularyApp
    return viewModel(factory = SteeringViewModel.factory(app))
}
