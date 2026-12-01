package com.derekwinters.vocabulary.ui.onboarding

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.derekwinters.vocabulary.VocabularyApp
import com.derekwinters.vocabulary.data.VocabularyRepository
import com.derekwinters.vocabulary.notifications.ReminderScheduler
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The app's repository, from [VocabularyApp]. */
internal val Context.vocabularyRepository: VocabularyRepository
    get() = (applicationContext as VocabularyApp).repository

/** HOME-006: what the app shows at start, from the stored onboarding step ([StartRouting.start]). */
class AppStartViewModel(repository: VocabularyRepository) : ViewModel() {
    val state: StateFlow<AppStartState> =
        combine(repository.datasetState, repository.profile) { dataset, profile -> dataset to profile?.onboardingStep }
            .scan(AppStartState.LOADING) { previous, (dataset, step) ->
                StartRouting.start(dataset, step, mainShown = previous == AppStartState.MAIN)
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, AppStartState.LOADING)

    init {
        viewModelScope.launch { repository.prepare() }
    }

    companion object {
        fun factory(repository: VocabularyRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { AppStartViewModel(repository) }
        }
    }
}

/**
 * PLACE-001: holds [OnboardingController], and with it the test in progress, across rotation.
 * Process death loses the test, which then restarts at the placement intro, as PLACE-001 allows.
 */
class OnboardingViewModel(repository: VocabularyRepository, rescheduleReminder: () -> Unit = {}) : ViewModel() {
    val controller = OnboardingController(repository, rescheduleReminder)
    val state: StateFlow<OnboardingUi> = controller.state

    init {
        act { load() }
    }

    fun act(action: suspend OnboardingController.() -> Unit) {
        viewModelScope.launch { controller.action() }
    }

    companion object {
        /** The app's onboarding: [context]'s repository, re-arming the alarm with [ReminderScheduler]. */
        fun factory(context: Context): ViewModelProvider.Factory {
            val app = context.applicationContext
            return viewModelFactory {
                initializer { OnboardingViewModel(app.vocabularyRepository) { ReminderScheduler.reschedule(app) } }
            }
        }
    }
}

/** PLACE-012: holds [RetakeController], and the retake in progress, across rotation. */
class RetakeViewModel(repository: VocabularyRepository) : ViewModel() {
    val controller = RetakeController(repository)
    val state: StateFlow<RetakeUi> = controller.state

    fun act(action: suspend RetakeController.() -> Unit) {
        viewModelScope.launch { controller.action() }
    }

    companion object {
        fun factory(repository: VocabularyRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { RetakeViewModel(repository) }
        }
    }
}
