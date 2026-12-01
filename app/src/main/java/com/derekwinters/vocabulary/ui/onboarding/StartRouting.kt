package com.derekwinters.vocabulary.ui.onboarding

import com.derekwinters.vocabulary.data.DatasetState
import com.derekwinters.vocabulary.data.OnboardingStep

/** HOME-006: what the app shows at start. */
enum class AppStartState {
    /** The profile is not read yet: an empty window, for a moment. */
    LOADING,

    /** The word list could not be loaded, so there is nothing to teach. */
    FAILED,

    /** Onboarding, at the step reached (PLACE-001), with no bar. */
    ONBOARDING,

    /** The tabs, Today first. */
    MAIN,
}

/** PLACE-001: onboarding's screens, in order. The test and its result are step 4. */
enum class OnboardingScreen {
    WELCOME,
    CONTEXTS,
    PLACEMENT_INTRO,
    PLACEMENT_TEST,
    PLACEMENT_RESULT,
    REMINDER,
}

/**
 * HOME-006, PLACE-001: start routing and onboarding's step order, as pure functions of the
 * stored onboarding step ([OnboardingStep]).
 */
object StartRouting {

    /**
     * HOME-006: what to show for the dataset state and the stored onboarding step (null while the
     * profile is not read yet). [mainShown] is whether the tabs are shown now.
     *
     * HOME-006 invariant: onboarding is shown only while the step is before
     * [OnboardingStep.DONE]; the tabs are shown only once it is done. Once the tabs are shown,
     * nothing but a step below done brings onboarding back, and only a restore of a backup whose
     * onboarding is not done stores one (BACKUP-008): a retake keeps the step (PLACE-012).
     */
    fun start(dataset: DatasetState, onboardingStep: Int?, mainShown: Boolean): AppStartState = when {
        onboardingStep != null && onboardingStep >= OnboardingStep.DONE -> AppStartState.MAIN
        mainShown && onboardingStep != null -> AppStartState.ONBOARDING
        mainShown -> AppStartState.MAIN
        dataset is DatasetState.Failed -> AppStartState.FAILED
        onboardingStep == null -> AppStartState.LOADING
        else -> AppStartState.ONBOARDING
    }

    /**
     * PLACE-001: the screen onboarding reopens on for a stored step. An unfinished test is never
     * stored, so it restarts at the placement intro.
     */
    fun resumeScreen(onboardingStep: Int): OnboardingScreen = when {
        onboardingStep <= OnboardingStep.WELCOME -> OnboardingScreen.WELCOME
        onboardingStep == OnboardingStep.CONTEXTS -> OnboardingScreen.CONTEXTS
        onboardingStep == OnboardingStep.PLACEMENT -> OnboardingScreen.PLACEMENT_INTRO
        onboardingStep == OnboardingStep.RESULT -> OnboardingScreen.PLACEMENT_RESULT
        else -> OnboardingScreen.REMINDER
    }

    /** PLACE-001: the step stored while [screen] is shown; the test stores the intro's. */
    fun storedStep(screen: OnboardingScreen): Int = when (screen) {
        OnboardingScreen.WELCOME -> OnboardingStep.WELCOME
        OnboardingScreen.CONTEXTS -> OnboardingStep.CONTEXTS
        OnboardingScreen.PLACEMENT_INTRO, OnboardingScreen.PLACEMENT_TEST -> OnboardingStep.PLACEMENT
        OnboardingScreen.PLACEMENT_RESULT -> OnboardingStep.RESULT
        OnboardingScreen.REMINDER -> OnboardingStep.REMINDER
    }

    /**
     * PLACE-001: where Back goes from [screen]; null on Welcome, where Back leaves the app. The
     * test's Back asks to stop it instead (PLACE-008) and is not covered here. From the reminder,
     * Back returns to the result when a test was taken ([testTaken]) and to the intro after a skip.
     */
    fun previous(screen: OnboardingScreen, testTaken: Boolean): OnboardingScreen? = when (screen) {
        OnboardingScreen.WELCOME -> null
        OnboardingScreen.CONTEXTS -> OnboardingScreen.WELCOME
        OnboardingScreen.PLACEMENT_INTRO -> OnboardingScreen.CONTEXTS
        OnboardingScreen.PLACEMENT_TEST -> OnboardingScreen.PLACEMENT_INTRO
        OnboardingScreen.PLACEMENT_RESULT -> OnboardingScreen.PLACEMENT_INTRO
        OnboardingScreen.REMINDER ->
            if (testTaken) OnboardingScreen.PLACEMENT_RESULT else OnboardingScreen.PLACEMENT_INTRO
    }
}
