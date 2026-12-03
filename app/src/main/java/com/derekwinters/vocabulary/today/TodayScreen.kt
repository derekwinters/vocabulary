package com.derekwinters.vocabulary.today

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.derekwinters.vocabulary.R
import com.derekwinters.vocabulary.VocabularyApp
import com.derekwinters.vocabulary.data.VocabularyRepository
import com.derekwinters.vocabulary.data.VoteSource
import com.derekwinters.vocabulary.notifications.ReminderNotifications
import com.derekwinters.vocabulary.steering.VoteController
import com.derekwinters.vocabulary.steering.WordVoteRow
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

/**
 * The Today tab's state (TODAY-001 to TODAY-011). The date shown is read from the app clock
 * through [repository] (CORE-CLOCK-001), on resume and once a minute while the screen is shown
 * ([onResume], [onPause]). [cancelReminder] cancels the day's showing reminder (TODAY-006).
 */
class TodayViewModel(
    private val repository: VocabularyRepository,
    private val cancelReminder: () -> Unit,
) : ViewModel() {

    /** TAG-001, TAG-002: the revealed card's thumbs up and down, cast from "today". */
    val votes = VoteController(repository, viewModelScope, VoteSource.TODAY)

    private val shownDate = MutableStateFlow(repository.today())
    private var answerJob: Job? = null
    private var ticker: Job? = null

    /** TODAY-001: the word of the day for the shown date, as a quiz or revealed. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<WordUiState> = shownDate
        .flatMapLatest { date -> dayState(date) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, WordUiState.Loading)

    /**
     * TODAY-013: the day's word is observed by its date, never by a remembered record id, so a
     * restore that replaces it (BACKUP-008) shows the restored word. When the date has no word
     * (none chosen yet, or a restore removed it), today's is chosen now (SELECT-007); a past date
     * left without its word moves on to today instead of choosing a word for a day gone by.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun dayState(date: LocalDate): Flow<WordUiState> =
        repository.observeWordOfTheDay(date).transformLatest { record ->
            if (record != null) {
                emitAll(repository.observeWordState(flowOf(record)))
                return@transformLatest
            }
            emit(WordUiState.Loading)
            val now = repository.today()
            if (now != date) {
                shownDate.value = now
                return@transformLatest
            }
            // SELECT-007: chosen now; it then arrives through the observed flow. Null only when
            // the word list failed (TODAY-007).
            if (repository.wordOfTheDay(date) == null) emit(WordUiState.Unavailable)
        }

    /**
     * TODAY-011: re-reads the date. A new day's word shows from local midnight, except that a
     * quiz still unanswered stays on screen (its answer is recorded for its own date); after its
     * reveal, the next re-read moves on.
     */
    fun refreshDate() {
        val now = repository.today()
        if (now == shownDate.value) return
        if (state.value is WordUiState.Quiz) return
        shownDate.value = now
    }

    /** TODAY-011: re-read now and then once a minute, while the screen is resumed. */
    fun onResume() {
        refreshDate()
        ticker?.cancel()
        ticker = viewModelScope.launch {
            while (true) {
                delay(REFRESH_MILLIS)
                refreshDate()
            }
        }
    }

    fun onPause() {
        ticker?.cancel()
        ticker = null
    }

    /**
     * TODAY-002: answers the shown quiz with option [option], or null for "I don't know". Stored
     * once (the repository ignores a second answer, and a second tap is ignored here). TODAY-006:
     * answering today's word cancels today's showing reminder; a word answered for a date already
     * past (TODAY-011) leaves today's reminder alone.
     */
    fun answer(option: Int?) {
        val quiz = state.value as? WordUiState.Quiz ?: return
        if (answerJob?.isActive == true) return
        answerJob = viewModelScope.launch {
            // TODAY-013: null when a restore removed the record; the observed day then shows the
            // word that replaced it, so there is nothing to do here.
            val result = repository.answerWord(quiz.quiz.recordId, option) ?: return@launch
            if (result.levelUpdate != null && result.record.date == repository.today()) cancelReminder()
        }
    }

    private var knewItJob: Job? = null

    /**
     * TODAY-014: "I already knew this" on the revealed word of the day. The repository marks it and
     * applies the top-up once (TODAY-015 invariant); a second tap is ignored here as well.
     */
    fun knewIt() {
        val card = (state.value as? WordUiState.Revealed)?.card ?: return
        if (card.knewIt != KnewItUi.OFFERED || knewItJob?.isActive == true) return
        knewItJob = viewModelScope.launch { repository.knewIt(card.recordId) }
    }

    companion object {
        /** TODAY-011: "once a minute while shown". */
        const val REFRESH_MILLIS = 60_000L

        fun factory(app: VocabularyApp): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                TodayViewModel(app.repository, cancelReminder = { ReminderNotifications.cancel(app) })
            }
        }
    }
}

/**
 * HOME-003, TODAY-001 to TODAY-007: the Today tab, stateless, so the store shots can draw it from
 * the showcase fixture. [voteRow] is the revealed card's thumbs up and down (TAG-001).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayContent(
    state: WordUiState,
    onAnswer: (Int?) -> Unit,
    onWhy: (Long) -> Unit,
    onPractice: () -> Unit,
    voteRow: @Composable (WordCardUi) -> Unit = {},
    onKnewIt: () -> Unit = {},
) {
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.app_name)) }) }) { padding ->
        val modifier = Modifier.padding(padding)
        when (state) {
            WordUiState.Loading -> WordLoading(modifier)
            WordUiState.Unavailable -> WordUnavailable(modifier)
            is WordUiState.Quiz -> WordPage(modifier) {
                WordQuiz(state.quiz, stringResource(R.string.today_quiz_header, state.quiz.level), onAnswer)
            }
            is WordUiState.Revealed -> WordPage(modifier) {
                WordCard(
                    card = state.card,
                    onWhy = onWhy,
                    onKnewIt = onKnewIt,
                    voteRow = { voteRow(state.card) },
                    actions = {
                        // TODAY-012
                        OutlinedButton(onClick = onPractice, modifier = Modifier.fillMaxWidth().testTag(WordTags.PRACTICE)) {
                            Text(stringResource(R.string.card_practice))
                        }
                    },
                )
            }
        }
    }
}

/** The Today tab around [viewModel]. */
@Composable
fun TodayScreen(viewModel: TodayViewModel, onPractice: () -> Unit, onWhy: (Long) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // TODAY-011: re-read the date on resume and once a minute while shown.
    LifecycleResumeEffect(viewModel) {
        viewModel.onResume()
        onPauseOrDispose { viewModel.onPause() }
    }
    TodayContent(
        state,
        onAnswer = viewModel::answer,
        onWhy = onWhy,
        onPractice = onPractice,
        voteRow = { card -> WordVoteRow(card.snapshot, viewModel.votes) },
        onKnewIt = viewModel::knewIt,
    )
}

/** The Today tab in the app, its ViewModel kept by the tab's navigation entry. */
@Composable
fun TodayRoute(onPractice: () -> Unit, onWhy: (Long) -> Unit) {
    val app = LocalContext.current.applicationContext as VocabularyApp
    val viewModel: TodayViewModel = viewModel(factory = TodayViewModel.factory(app))
    TodayScreen(viewModel, onPractice, onWhy)
}
