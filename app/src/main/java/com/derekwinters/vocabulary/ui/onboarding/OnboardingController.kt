package com.derekwinters.vocabulary.ui.onboarding

import com.derekwinters.vocabulary.data.OnboardingStep
import com.derekwinters.vocabulary.data.PlacementSource
import com.derekwinters.vocabulary.data.VocabularyRepository
import com.derekwinters.vocabulary.words.TagGroup
import com.derekwinters.vocabulary.words.TagInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What onboarding shows (PLACE-001). [screen] is null until [OnboardingController.load] has run. */
data class OnboardingUi(
    val screen: OnboardingScreen? = null,
    /** PLACE-002: every topic tag, in label order. */
    val topics: List<TagInfo> = emptyList(),
    /** PLACE-002: the chosen contexts (topic tag ids). */
    val contexts: Set<String> = emptySet(),
    /** PLACE-003: the question on screen during the test. */
    val question: PlacementQuestionUi? = null,
    /** PLACE-008: the stop-the-test dialog is up. */
    val confirmingStop: Boolean = false,
    /** PLACE-009: the result of the test taken; null before one, or after a skip. */
    val result: PlacementResultUi? = null,
    /** NOTIF-002: the reminder time on the reminder step, minutes after local midnight. */
    val reminderMinuteOfDay: Int = 0,
    /** A step is being saved; the buttons wait. */
    val busy: Boolean = false,
    /** Onboarding is complete (the reminder step answered). */
    val done: Boolean = false,
)

/**
 * PLACE-001, PLACE-002, PLACE-010, PLACE-011, NOTIF-002: onboarding's steps as a state machine
 * over the repository. Every action runs one at a time, so a double tap never skips twice or
 * stores two tests. The step shown is stored as it changes (via [StartRouting.storedStep]), so
 * reopening the app resumes there; the test itself is never stored, so an unfinished one restarts
 * at the placement intro.
 */
class OnboardingController(
    private val repository: VocabularyRepository,
    /** NOTIF-008: re-arms the reminder alarm after it is turned on (`ReminderScheduler.reschedule`). */
    private val rescheduleReminder: () -> Unit = {},
) {
    private val mutex = Mutex()
    private val runner = PlacementRunner(repository)
    private val _state = MutableStateFlow(OnboardingUi())
    val state: StateFlow<OnboardingUi> = _state.asStateFlow()

    /** PLACE-001: reads the stored step and everything the screens need. */
    suspend fun load() = act {
        val profile = repository.currentProfile()
        val topics = repository.tagInfos().filter { it.group == TagGroup.TOPIC }.sortedBy { it.label.lowercase() }
        var screen = StartRouting.resumeScreen(profile.onboardingStep)
        val result = PlacementResults.latestTest(repository)
        // A stored result step always has its test; should the record be missing, retake from the intro.
        if (screen == OnboardingScreen.PLACEMENT_RESULT && result == null) screen = OnboardingScreen.PLACEMENT_INTRO
        _state.value = OnboardingUi(
            screen = screen,
            topics = topics,
            contexts = profile.contexts.toSet(),
            result = result,
            reminderMinuteOfDay = profile.reminderMinuteOfDay,
            done = profile.onboardingStep >= OnboardingStep.DONE,
        )
    }

    /** PLACE-001: Next on Welcome and on Daily contexts. */
    suspend fun next() = act {
        when (_state.value.screen) {
            OnboardingScreen.WELCOME -> show(OnboardingScreen.CONTEXTS)
            OnboardingScreen.CONTEXTS -> show(OnboardingScreen.PLACEMENT_INTRO)
            else -> Unit
        }
    }

    /** PLACE-002: selects or clears one context; saved at once. */
    suspend fun toggleContext(tagId: String) = act {
        if (_state.value.screen != OnboardingScreen.CONTEXTS) return@act
        val current = _state.value.contexts
        val next = if (tagId in current) current - tagId else current + tagId
        // Saved in the label order the chips are shown in.
        repository.setContexts(_state.value.topics.map { it.id }.filter { it in next })
        _state.update { it.copy(contexts = next) }
    }

    /** PLACE-005: "Start test". */
    suspend fun startTest() = act {
        if (_state.value.screen != OnboardingScreen.PLACEMENT_INTRO) return@act
        val first = runner.start()
        _state.update { it.copy(screen = OnboardingScreen.PLACEMENT_TEST, question = first, confirmingStop = false) }
    }

    /** PLACE-010, PLACE-011: "Skip — start at level 4"; the reminder step follows. */
    suspend fun skip() = act {
        if (_state.value.screen != OnboardingScreen.PLACEMENT_INTRO) return@act
        repository.skipPlacement()
        _state.update { it.copy(screen = OnboardingScreen.REMINDER, result = null) }
    }

    /**
     * PLACE-005, PLACE-007, PLACE-008: answers the question on screen ([chosenOption] null is
     * "I don't know"); the next follows at once, and after the last the test is stored and its
     * result shown (PLACE-009, PLACE-011).
     */
    suspend fun answer(chosenOption: Int?) = act {
        val ui = _state.value
        if (ui.screen != OnboardingScreen.PLACEMENT_TEST || ui.confirmingStop || !runner.isRunning) return@act
        val next = runner.answer(chosenOption)
        if (next != null) {
            _state.update { it.copy(question = next) }
        } else {
            val result = runner.finish(PlacementSource.PLACEMENT)
            _state.update { it.copy(screen = OnboardingScreen.PLACEMENT_RESULT, question = null, result = result) }
        }
    }

    /** PLACE-008: Back during the test asks first. */
    fun requestStop() {
        if (_state.value.screen == OnboardingScreen.PLACEMENT_TEST) _state.update { it.copy(confirmingStop = true) }
    }

    fun cancelStop() = _state.update { it.copy(confirmingStop = false) }

    /** PLACE-008: the test is discarded and the placement intro shown again. */
    suspend fun confirmStop() = act {
        if (_state.value.screen != OnboardingScreen.PLACEMENT_TEST) return@act
        runner.discard()
        _state.update { it.copy(screen = OnboardingScreen.PLACEMENT_INTRO, question = null, confirmingStop = false) }
    }

    /** PLACE-009: Continue on the result. */
    suspend fun continueFromResult() = act {
        if (_state.value.screen == OnboardingScreen.PLACEMENT_RESULT) show(OnboardingScreen.REMINDER)
    }

    /**
     * PLACE-001: Back. Returns false on Welcome, where Back leaves the app; during the test it
     * asks to stop (PLACE-008).
     */
    suspend fun back(): Boolean {
        val screen = _state.value.screen ?: return false
        if (screen == OnboardingScreen.WELCOME) return false
        if (screen == OnboardingScreen.PLACEMENT_TEST) {
            requestStop()
            return true
        }
        act {
            val current = _state.value
            val target = current.screen?.let { StartRouting.previous(it, testTaken = current.result != null) }
            if (target != null) show(target)
        }
        return true
    }

    /** NOTIF-002: the time picked on the reminder step (not saved until "Turn on"). */
    fun setReminderTime(minuteOfDay: Int) {
        require(minuteOfDay in 0 until 24 * 60) { "minuteOfDay out of range: $minuteOfDay" }
        _state.update { it.copy(reminderMinuteOfDay = minuteOfDay) }
    }

    /**
     * NOTIF-002: "Turn on" saves the time and enables the reminder. The screen then asks for
     * POST_NOTIFICATIONS where needed and calls [finish] whatever the answer.
     */
    suspend fun turnOnReminder() = act {
        if (_state.value.screen != OnboardingScreen.REMINDER) return@act
        repository.setReminderTime(_state.value.reminderMinuteOfDay)
        repository.setReminderEnabled(true)
        rescheduleReminder()
    }

    /** NOTIF-002, HOME-006: "Not now", or after "Turn on": onboarding is complete. */
    suspend fun finish() = act {
        if (_state.value.screen != OnboardingScreen.REMINDER || _state.value.done) return@act
        repository.setOnboardingStep(OnboardingStep.DONE)
        _state.update { it.copy(done = true) }
    }

    /** Shows [screen] and stores its step (PLACE-001). */
    private suspend fun show(screen: OnboardingScreen) {
        repository.setOnboardingStep(StartRouting.storedStep(screen))
        _state.update { it.copy(screen = screen, confirmingStop = false) }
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
