package com.derekwinters.vocabulary.ui.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.derekwinters.vocabulary.data.ProgressStats
import com.derekwinters.vocabulary.data.VocabularyRepository
import com.derekwinters.vocabulary.words.LevelInfo
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** PROG-001: the Progress tab's state: the repository's stats and the level names (WORD-012). */
data class ProgressTabState(
    val stats: ProgressStats,
    val levels: Map<Int, LevelInfo>,
) {
    /** The date the stats were computed for: ProgressMath ends the level points with today (PROG-003). */
    val today: LocalDate get() = stats.levelPoints.last().date
}

/**
 * PROG-001 to PROG-006: the Progress tab's state holder. The stats are derived by the repository
 * from stored answers and level events with the app clock (PROG-004 invariant); they are
 * recomputed on every change and each time the tab is shown again (PROG-008).
 */
class ProgressViewModel(repository: VocabularyRepository) : ViewModel() {

    init {
        // The profile exists only once the word list is prepared.
        viewModelScope.launch { repository.prepare() }
    }

    /** Null while loading. */
    val state: StateFlow<ProgressTabState?> =
        combine(repository.observeProgress(), repository.levels) { stats, levels ->
            ProgressTabState(stats, levels.associateBy { it.level })
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)
}
