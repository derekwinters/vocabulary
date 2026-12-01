package com.derekwinters.vocabulary.ui.onboarding

import com.derekwinters.vocabulary.data.DatasetState
import com.derekwinters.vocabulary.data.OnboardingStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Requirement IDs refer to docs/spec/screens.md (HOME-006) and docs/spec/placement.md (PLACE-001). */
class StartRoutingTest {

    private val ready = DatasetState.Ready("v1", emptyList())
    private val steps = listOf(
        OnboardingStep.WELCOME,
        OnboardingStep.CONTEXTS,
        OnboardingStep.PLACEMENT,
        OnboardingStep.RESULT,
        OnboardingStep.REMINDER,
    )

    // HOME-006: every step before DONE opens onboarding; DONE opens the tabs.
    @Test
    fun routesByOnboardingStep() {
        steps.forEach { step ->
            assertEquals("step $step", AppStartState.ONBOARDING, StartRouting.start(ready, step, mainShown = false))
        }
        assertEquals(AppStartState.MAIN, StartRouting.start(ready, OnboardingStep.DONE, mainShown = false))
    }

    // HOME-006: nothing is shown until the profile is read, so no tab flashes before onboarding.
    @Test
    fun waitsForTheProfile() {
        assertEquals(AppStartState.LOADING, StartRouting.start(DatasetState.Loading, null, mainShown = false))
        assertEquals(AppStartState.LOADING, StartRouting.start(ready, null, mainShown = false))
    }

    // HOME-006: a stored, completed onboarding opens the tabs even while the word list is still
    // loading; a failed list with no profile shows the failure, never a tab.
    @Test
    fun datasetStateOnlyMattersBeforeCompletion() {
        assertEquals(AppStartState.MAIN, StartRouting.start(DatasetState.Loading, OnboardingStep.DONE, mainShown = false))
        assertEquals(AppStartState.FAILED, StartRouting.start(DatasetState.Failed(emptyList()), null, mainShown = false))
        assertEquals(
            AppStartState.FAILED,
            StartRouting.start(DatasetState.Failed(emptyList()), OnboardingStep.CONTEXTS, mainShown = false),
        )
    }

    // HOME-006 invariant: once the tabs are shown, they stay while the step is done, and neither
    // a profile not read nor the word list's state takes them away.
    @Test
    fun theTabsStayWhileOnboardingIsDone() {
        assertEquals(AppStartState.MAIN, StartRouting.start(ready, OnboardingStep.DONE, mainShown = true))
        assertEquals(AppStartState.MAIN, StartRouting.start(ready, null, mainShown = true))
        assertEquals(AppStartState.MAIN, StartRouting.start(DatasetState.Loading, null, mainShown = true))
        assertEquals(AppStartState.MAIN, StartRouting.start(DatasetState.Failed(emptyList()), null, mainShown = true))
    }

    // backup.md BACKUP-008, HOME-006: a restore of a backup whose onboarding is not done stores
    // the first step; onboarding then opens at once, with no cold start.
    @Test
    fun aRestoredUnfinishedOnboardingReopensIt() {
        assertEquals(AppStartState.ONBOARDING, StartRouting.start(ready, OnboardingStep.WELCOME, mainShown = true))
        assertEquals(OnboardingScreen.WELCOME, StartRouting.resumeScreen(OnboardingStep.WELCOME))
    }

    // PLACE-001: reopening resumes at the step reached; an unfinished test is stored as the
    // placement intro's step, so it restarts there.
    @Test
    fun resumesAtTheStepReached() {
        assertEquals(OnboardingScreen.WELCOME, StartRouting.resumeScreen(OnboardingStep.WELCOME))
        assertEquals(OnboardingScreen.CONTEXTS, StartRouting.resumeScreen(OnboardingStep.CONTEXTS))
        assertEquals(OnboardingScreen.PLACEMENT_INTRO, StartRouting.resumeScreen(OnboardingStep.PLACEMENT))
        assertEquals(OnboardingScreen.PLACEMENT_RESULT, StartRouting.resumeScreen(OnboardingStep.RESULT))
        assertEquals(OnboardingScreen.REMINDER, StartRouting.resumeScreen(OnboardingStep.REMINDER))
        assertEquals(OnboardingStep.PLACEMENT, StartRouting.storedStep(OnboardingScreen.PLACEMENT_TEST))
        OnboardingScreen.entries.filter { it != OnboardingScreen.PLACEMENT_TEST }.forEach { screen ->
            assertEquals(screen, StartRouting.resumeScreen(StartRouting.storedStep(screen)))
        }
    }

    // PLACE-001: Back moves to the previous step; on Welcome it leaves the app (null).
    @Test
    fun backMovesToThePreviousStep() {
        assertNull(StartRouting.previous(OnboardingScreen.WELCOME, testTaken = false))
        assertEquals(OnboardingScreen.WELCOME, StartRouting.previous(OnboardingScreen.CONTEXTS, testTaken = false))
        assertEquals(OnboardingScreen.CONTEXTS, StartRouting.previous(OnboardingScreen.PLACEMENT_INTRO, testTaken = false))
        assertEquals(OnboardingScreen.PLACEMENT_INTRO, StartRouting.previous(OnboardingScreen.PLACEMENT_RESULT, testTaken = true))
        assertEquals(OnboardingScreen.PLACEMENT_RESULT, StartRouting.previous(OnboardingScreen.REMINDER, testTaken = true))
        assertEquals(OnboardingScreen.PLACEMENT_INTRO, StartRouting.previous(OnboardingScreen.REMINDER, testTaken = false))
    }
}
