package com.derekwinters.vocabulary.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraphBuilder
import com.derekwinters.vocabulary.R
import com.derekwinters.vocabulary.VocabularyApp
import com.derekwinters.vocabulary.data.VocabularyRepository
import com.derekwinters.vocabulary.data.VoteSource
import com.derekwinters.vocabulary.steering.VoteController
import com.derekwinters.vocabulary.steering.WordVoteRow
import com.derekwinters.vocabulary.ui.destination
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * TODAY-012: the practice screen's state. Each word is chosen by SELECT with purpose
 * `practice-<n>` ([VocabularyRepository.nextPracticeWord]) and stored like the word of the day,
 * which it never changes. The first word is drawn when the screen opens.
 */
class PracticeViewModel(private val repository: VocabularyRepository) : ViewModel() {

    private sealed interface Slot {
        data object Choosing : Slot

        data object Unavailable : Slot

        data class Shown(val recordId: Long) : Slot
    }

    /** TAG-001, TAG-002: the revealed card's thumbs up and down, cast from "practice". */
    val votes = VoteController(repository, viewModelScope, VoteSource.PRACTICE)

    private val slot = MutableStateFlow<Slot>(Slot.Choosing)
    private var job: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<WordUiState> = slot
        .flatMapLatest { current ->
            when (current) {
                Slot.Choosing -> flowOf<WordUiState>(WordUiState.Loading)
                Slot.Unavailable -> flowOf<WordUiState>(WordUiState.Unavailable)
                is Slot.Shown -> repository.observeWordState(repository.observeRecord(current.recordId))
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, WordUiState.Loading)

    init {
        another()
    }

    /** TODAY-012: "Another word". The shown card stays until the next quiz is ready. */
    fun another() {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            val record = repository.nextPracticeWord()
            slot.value = if (record == null) Slot.Unavailable else Slot.Shown(record.id)
        }
    }

    /** TODAY-002, TODAY-012: answers the shown practice word once; it counts for level adaptation. */
    fun answer(option: Int?) {
        val quiz = state.value as? WordUiState.Quiz ?: return
        if (job?.isActive == true) return
        job = viewModelScope.launch { repository.answerWord(quiz.quiz.recordId, option) }
    }

    private var knewItJob: Job? = null

    /** TODAY-014: "I already knew this" on the shown practice word; the repository applies it once. */
    fun knewIt() {
        val card = (state.value as? WordUiState.Revealed)?.card ?: return
        if (card.knewIt != KnewItUi.OFFERED || knewItJob?.isActive == true) return
        knewItJob = viewModelScope.launch { repository.knewIt(card.recordId) }
    }

    companion object {
        fun factory(app: VocabularyApp): ViewModelProvider.Factory = viewModelFactory {
            initializer { PracticeViewModel(app.repository) }
        }
    }
}

/**
 * HOME-004, TODAY-012: the full-window practice screen, stateless: a back arrow, the quiz, then
 * the TODAY-004 card without "Practice another word", with "Another word" and "Done".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PracticeContent(
    state: WordUiState,
    onAnswer: (Int?) -> Unit,
    onWhy: (Long) -> Unit,
    onAnother: () -> Unit,
    onDone: () -> Unit,
    voteRow: @Composable (WordCardUi) -> Unit = {},
    onKnewIt: () -> Unit = {},
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.practice_title)) },
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.navigate_back))
                    }
                },
            )
        },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when (state) {
            WordUiState.Loading -> WordLoading(modifier)
            WordUiState.Unavailable -> WordUnavailable(modifier)
            is WordUiState.Quiz -> WordPage(modifier) {
                WordQuiz(state.quiz, stringResource(R.string.practice_quiz_header, state.quiz.level), onAnswer)
            }
            is WordUiState.Revealed -> WordPage(modifier) {
                WordCard(
                    card = state.card,
                    onWhy = onWhy,
                    onKnewIt = onKnewIt,
                    voteRow = { voteRow(state.card) },
                    actions = {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onAnother, modifier = Modifier.fillMaxWidth().testTag(WordTags.ANOTHER)) {
                                Text(stringResource(R.string.practice_another))
                            }
                            OutlinedButton(onClick = onDone, modifier = Modifier.fillMaxWidth().testTag(WordTags.DONE)) {
                                Text(stringResource(R.string.practice_done))
                            }
                        }
                    },
                )
            }
        }
    }
}

/** The practice screen around [viewModel]. */
@Composable
fun PracticeScreen(viewModel: PracticeViewModel, onDone: () -> Unit, onWhy: (Long) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    PracticeContent(
        state = state,
        onAnswer = viewModel::answer,
        onWhy = onWhy,
        onAnother = viewModel::another,
        onDone = onDone,
        voteRow = { card -> WordVoteRow(card.snapshot, viewModel.votes) },
        onKnewIt = viewModel::knewIt,
    )
}

/**
 * HOME-004, TODAY-012: the practice screen as a full-window destination at
 * [TodayRoutes.PRACTICE], its ViewModel kept by its navigation entry, so each opening starts a
 * new practice word.
 */
fun NavGraphBuilder.practiceDestination(slidePx: Int, onDone: () -> Unit, onWhy: (Long) -> Unit) {
    destination(TodayRoutes.PRACTICE, slidePx) {
        val app = LocalContext.current.applicationContext as VocabularyApp
        val viewModel: PracticeViewModel = viewModel(factory = PracticeViewModel.factory(app))
        PracticeScreen(viewModel, onDone, onWhy)
    }
}
