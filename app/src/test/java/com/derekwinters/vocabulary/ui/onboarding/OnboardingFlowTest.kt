package com.derekwinters.vocabulary.ui.onboarding

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.derekwinters.vocabulary.R
import com.derekwinters.vocabulary.data.OnboardingStep
import com.derekwinters.vocabulary.data.RepositoryTestSupport
import com.derekwinters.vocabulary.store.ShowcaseComposeTest
import com.derekwinters.vocabulary.store.StoreShotDevice
import com.derekwinters.vocabulary.ui.theme.VocabularyTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Drives the real onboarding screens over an in-memory Room database. Requirement IDs refer to
 * docs/spec/placement.md (PLACE-) and docs/spec/screens.md (HOME-).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [StoreShotDevice.SDK], qualifiers = StoreShotDevice.QUALIFIERS, application = Application::class)
class OnboardingFlowTest : ShowcaseComposeTest() {

    private val db = RepositoryTestSupport.database()
    private val repo = RepositoryTestSupport.repository(db)

    @After
    fun closeDb() = db.close()

    private fun show(): OnboardingViewModel {
        // The word list is seeded here, off the main thread, not by the view model mid-test.
        runBlocking { repo.prepare() }
        val vm = OnboardingViewModel(repo)
        composeRule.setContent {
            VocabularyTheme(darkTheme = false, dynamicColor = false) {
                OnboardingFlow(onSeeEveryQuestion = null, viewModel = vm)
            }
        }
        return vm
    }

    /**
     * Waits for [condition], idling the main looper while polling: on Robolectric's paused looper
     * the compose rule only advances its own clock, so the view model's coroutines, which resume
     * on the main thread after each Room call, would otherwise never run.
     */
    private fun waitUntilIdle(condition: () -> Boolean) {
        composeRule.waitUntil(WAIT) {
            shadowOf(Looper.getMainLooper()).idle()
            condition()
        }
        composeRule.waitForIdle()
    }

    private fun OnboardingViewModel.waitFor(screen: OnboardingScreen) =
        waitUntilIdle { state.value.screen == screen && !state.value.busy }

    private fun pressBack() {
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
    }

    // PLACE-001, PLACE-002, PLACE-010: Welcome, Daily contexts and the placement intro in order;
    // a chip tap saves the context; Skip places at level 4 and shows the reminder step; Back from
    // there returns to the intro.
    @Test
    fun walksToTheReminderBySkipping() {
        val vm = show()
        vm.waitFor(OnboardingScreen.WELCOME)
        composeRule.onNodeWithText(context.getString(R.string.onboarding_welcome_privacy)).assertIsDisplayed()

        composeRule.onNodeWithTag(PlacementTags.NEXT).performClick()
        vm.waitFor(OnboardingScreen.CONTEXTS)
        composeRule.onNodeWithText(context.getString(R.string.onboarding_contexts_body)).assertIsDisplayed()
        composeRule.onNodeWithTag(PlacementTags.context("work")).performClick()
        waitUntilIdle { "work" in vm.state.value.contexts && !vm.state.value.busy }
        assertEquals(listOf("work"), runBlocking { repo.currentProfile().contexts })

        composeRule.onNodeWithTag(PlacementTags.NEXT).performClick()
        vm.waitFor(OnboardingScreen.PLACEMENT_INTRO)
        composeRule.onNodeWithTag(PlacementTags.START_TEST).assertIsDisplayed()
        composeRule.onNodeWithTag(PlacementTags.SKIP).performClick()
        vm.waitFor(OnboardingScreen.REMINDER)
        composeRule.onNodeWithText(context.getString(R.string.reminder_title)).assertIsDisplayed()
        val profile = runBlocking { repo.currentProfile() }
        assertEquals(4, profile.level)
        assertEquals(OnboardingStep.REMINDER, profile.onboardingStep)

        pressBack()
        vm.waitFor(OnboardingScreen.PLACEMENT_INTRO)
    }

    // PLACE-003, PLACE-008: the test shows "Question n of 20", the four definitions and
    // "I don't know"; an answer moves straight to the next question; Back asks before stopping.
    @Test
    fun theTestAsksBeforeStopping() {
        runBlocking { repo.setOnboardingStep(OnboardingStep.PLACEMENT) }
        val vm = show()
        vm.waitFor(OnboardingScreen.PLACEMENT_INTRO)
        composeRule.onNodeWithTag(PlacementTags.START_TEST).performClick()
        vm.waitFor(OnboardingScreen.PLACEMENT_TEST)
        composeRule.onNodeWithText(context.getString(R.string.placement_question_header, 1, 20)).assertIsDisplayed()
        (0 until 4).forEach { composeRule.onNodeWithTag(PlacementTags.option(it)).assertIsDisplayed() }
        composeRule.onNodeWithTag(PlacementTags.DONT_KNOW).performClick()
        waitUntilIdle { vm.state.value.question?.number == 2 && !vm.state.value.busy }
        composeRule.onNodeWithText(context.getString(R.string.placement_question_header, 2, 20)).assertIsDisplayed()

        pressBack()
        waitUntilIdle { vm.state.value.confirmingStop }
        composeRule.onNodeWithText(context.getString(R.string.placement_stop_text)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.placement_stop_confirm)).performClick()
        vm.waitFor(OnboardingScreen.PLACEMENT_INTRO)
        assertEquals(0, runBlocking { db.placementDao().placements() }.size)
    }

    private companion object {
        const val WAIT = 10_000L
    }
}
