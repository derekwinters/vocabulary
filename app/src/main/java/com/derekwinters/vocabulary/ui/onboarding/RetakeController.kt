package com.derekwinters.vocabulary.ui.onboarding

import com.derekwinters.vocabulary.data.PlacementSource
import com.derekwinters.vocabulary.data.VocabularyRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** PLACE-012: the retake's three screens. */
enum class RetakeScreen { INTRO, TEST, RESULT }

/** What the retake shows. [closed] means it should return to Settings. */
data class RetakeUi(
    val screen: RetakeScreen = RetakeScreen.INTRO,
    val question: PlacementQuestionUi? = null,
    val confirmingStop: Boolean = false,
    val result: PlacementResultUi? = null,
    val busy: Boolean = false,
    val closed: Boolean = false,
)

/**
 * PLACE-012: the placement intro, test and result, opened from Settings. Nothing is stored until
 * the twentieth answer; stopping changes nothing. Finishing stores the test with source "retake",
 * which replaces *L* and *s* and resets the weekly guard (the repository's job, PLACE-011), and
 * leaves onboarding's progress as it is.
 */
class RetakeController(repository: VocabularyRepository) {
    private val mutex = Mutex()
    private val runner = PlacementRunner(repository)
    private val _state = MutableStateFlow(RetakeUi())
    val state: StateFlow<RetakeUi> = _state.asStateFlow()

    /** PLACE-005: "Start test". */
    suspend fun startTest() = act {
        if (_state.value.screen != RetakeScreen.INTRO || _state.value.closed) return@act
        val first = runner.start()
        _state.update { it.copy(screen = RetakeScreen.TEST, question = first, confirmingStop = false) }
    }

    /** PLACE-005, PLACE-007, PLACE-008: as in onboarding; the last answer stores the test. */
    suspend fun answer(chosenOption: Int?) = act {
        val ui = _state.value
        if (ui.screen != RetakeScreen.TEST || ui.confirmingStop || !runner.isRunning) return@act
        val next = runner.answer(chosenOption)
        if (next != null) {
            _state.update { it.copy(question = next) }
        } else {
            val result = runner.finish(PlacementSource.RETAKE)
            _state.update { it.copy(screen = RetakeScreen.RESULT, question = null, result = result) }
        }
    }

    /** PLACE-008: Back during the test asks first. */
    fun requestStop() {
        if (_state.value.screen == RetakeScreen.TEST) _state.update { it.copy(confirmingStop = true) }
    }

    fun cancelStop() = _state.update { it.copy(confirmingStop = false) }

    /** PLACE-012: stopping a retake changes nothing; the intro is shown again. */
    suspend fun confirmStop() = act {
        if (_state.value.screen != RetakeScreen.TEST) return@act
        runner.discard()
        _state.update { it.copy(screen = RetakeScreen.INTRO, question = null, confirmingStop = false) }
    }

    /** Back: from the test it asks to stop; from the intro or the result it returns to Settings. */
    fun back() {
        when (_state.value.screen) {
            RetakeScreen.TEST -> requestStop()
            RetakeScreen.INTRO, RetakeScreen.RESULT -> close()
        }
    }

    /** PLACE-012: Continue on the result returns to Settings. */
    fun close() {
        if (_state.value.screen != RetakeScreen.TEST) _state.update { it.copy(closed = true) }
    }

    private suspend fun act(block: suspend () -> Unit) = mutex.withLock {
        _state.update { it.copy(busy = true) }
        try {
            block()
        } finally {
            _state.update { it.copy(busy = false) }
        }
    }
}
