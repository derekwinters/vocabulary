package com.derekwinters.vocabulary.ui.onboarding

import android.app.Application
import com.derekwinters.vocabulary.data.OnboardingStep
import com.derekwinters.vocabulary.data.PlacementSource
import com.derekwinters.vocabulary.data.RepositoryTestSupport
import com.derekwinters.vocabulary.data.onboardingComplete
import com.derekwinters.vocabulary.rules.Rules
import com.derekwinters.vocabulary.words.TagGroup
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Onboarding's steps over an in-memory Room database (Robolectric) with a fixed clock
 * (CORE-CLOCK-001). Requirement IDs refer to docs/spec/placement.md (PLACE-) and
 * docs/spec/notifications.md (NOTIF-).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OnboardingControllerTest {

    private val db = RepositoryTestSupport.database()
    private val repo = RepositoryTestSupport.repository(db)

    @After
    fun close() = db.close()

    /** A controller as a reopened app would make it. */
    private suspend fun reopen(): OnboardingController = OnboardingController(repo).also { it.load() }

    private suspend fun storedStep(): Int = repo.currentProfile().onboardingStep

    // PLACE-001: a first run opens on Welcome; each Next moves on and is stored, and reopening
    // resumes at the step reached.
    @Test
    fun resumesAtTheStepReached() = runBlocking<Unit> {
        val first = reopen()
        assertEquals(OnboardingScreen.WELCOME, first.state.value.screen)
        first.next()
        assertEquals(OnboardingScreen.CONTEXTS, first.state.value.screen)
        assertEquals(OnboardingStep.CONTEXTS, storedStep())
        assertEquals(OnboardingScreen.CONTEXTS, reopen().state.value.screen)

        first.next()
        assertEquals(OnboardingScreen.PLACEMENT_INTRO, first.state.value.screen)
        assertEquals(OnboardingScreen.PLACEMENT_INTRO, reopen().state.value.screen)
    }

    // PLACE-001: an unfinished test is never stored; reopening restarts at the placement intro
    // and nothing of the test is kept (PLACE-008).
    @Test
    fun unfinishedTestRestartsAtTheIntro() = runBlocking<Unit> {
        val first = reopen()
        first.next()
        first.next()
        first.startTest()
        repeat(5) { first.answer(0) }
        assertEquals(OnboardingScreen.PLACEMENT_TEST, first.state.value.screen)
        assertEquals(6, first.state.value.question?.number)

        assertEquals(OnboardingScreen.PLACEMENT_INTRO, reopen().state.value.screen)
        assertTrue(db.placementDao().placements().isEmpty())
    }

    // PLACE-010, PLACE-011: Skip places the user at level 4, records a skipped placement, and moves
    // to the reminder step, which is stored.
    @Test
    fun skipGivesLevelFour() = runBlocking<Unit> {
        val c = reopen()
        c.next()
        c.next()
        c.skip()
        assertEquals(OnboardingScreen.REMINDER, c.state.value.screen)
        val profile = repo.currentProfile()
        assertEquals(Rules.SKIP_LEVEL, profile.level)
        assertEquals(4, profile.level)
        assertEquals(4.0, profile.levelScore, 0.0)
        assertEquals(OnboardingStep.REMINDER, profile.onboardingStep)
        val placements = db.placementDao().placements()
        assertEquals(1, placements.size)
        assertEquals(PlacementSource.SKIPPED, placements.single().source)
        assertEquals(OnboardingScreen.REMINDER, reopen().state.value.screen)
        // PLACE-001: after a skip, Back from the reminder returns to the intro.
        c.back()
        assertEquals(OnboardingScreen.PLACEMENT_INTRO, c.state.value.screen)
    }

    // PLACE-005, PLACE-009, PLACE-011, PLACE-013: twenty answers complete the test, store it with
    // every question, set the level, and show the result, which a reopened app shows again.
    @Test
    fun twentyAnswersStoreThePlacementAndShowTheResult() = runBlocking<Unit> {
        val c = reopen()
        c.next()
        c.next()
        c.startTest()
        for (n in 1..Rules.PLACEMENT_QUESTIONS) {
            val question = checkNotNull(c.state.value.question) { "no question $n" }
            assertEquals(n, question.number)
            assertEquals(Rules.PLACEMENT_QUESTIONS, question.total)
            assertEquals(4, question.options.size)
            c.answer(if (n % 3 == 0) null else 0)
        }
        val ui = c.state.value
        assertEquals(OnboardingScreen.PLACEMENT_RESULT, ui.screen)
        val result = checkNotNull(ui.result)
        val placement = db.placementDao().placements().single()
        assertEquals(PlacementSource.PLACEMENT, placement.source)
        assertEquals(placement.id, result.placementId)
        assertEquals(placement.placedLevel, result.level)
        assertEquals(Rules.PLACEMENT_QUESTIONS, db.placementDao().questions(placement.id).size)
        assertEquals(Rules.PLACEMENT_QUESTIONS, result.tallies.sumOf { it.asked })
        assertNotNull(result.levelDescription)
        val profile = repo.currentProfile()
        assertEquals(placement.placedLevel, profile.level)
        assertEquals(OnboardingStep.RESULT, profile.onboardingStep)

        val reopened = reopen()
        assertEquals(OnboardingScreen.PLACEMENT_RESULT, reopened.state.value.screen)
        assertEquals(result, reopened.state.value.result)

        // PLACE-001: Continue moves to the reminder; Back from there returns to the result.
        c.continueFromResult()
        assertEquals(OnboardingScreen.REMINDER, c.state.value.screen)
        assertEquals(OnboardingStep.REMINDER, storedStep())
        c.back()
        assertEquals(OnboardingScreen.PLACEMENT_RESULT, c.state.value.screen)
        assertEquals(OnboardingStep.RESULT, storedStep())
    }

    // PLACE-008: Back during the test asks first; confirming discards it and shows the intro.
    @Test
    fun stoppingTheTestDiscardsIt() = runBlocking<Unit> {
        val c = reopen()
        c.next()
        c.next()
        c.startTest()
        c.answer(1)
        assertTrue(c.back())
        assertTrue(c.state.value.confirmingStop)
        // No answer is taken while the dialog is up.
        c.answer(0)
        assertEquals(2, c.state.value.question?.number)
        c.cancelStop()
        assertFalse(c.state.value.confirmingStop)
        c.requestStop()
        c.confirmStop()
        assertEquals(OnboardingScreen.PLACEMENT_INTRO, c.state.value.screen)
        assertNull(c.state.value.question)
        assertTrue(db.placementDao().placements().isEmpty())
        assertTrue(db.levelEventDao().all().isEmpty())
    }

    // PLACE-001: Back moves to the previous step and is stored; on Welcome it is not handled, so
    // the system leaves the app.
    @Test
    fun backMovesToThePreviousStep() = runBlocking<Unit> {
        val c = reopen()
        assertFalse(c.back())
        c.next()
        c.next()
        assertTrue(c.back())
        assertEquals(OnboardingScreen.CONTEXTS, c.state.value.screen)
        assertEquals(OnboardingStep.CONTEXTS, storedStep())
        assertTrue(c.back())
        assertEquals(OnboardingScreen.WELCOME, c.state.value.screen)
        assertEquals(OnboardingStep.WELCOME, storedStep())
    }

    // PLACE-002: every topic tag, in label order, none chosen at first; a tap saves at once.
    @Test
    fun contextsListTopicsAndSaveOnEachTap() = runBlocking<Unit> {
        val c = reopen()
        val topics = c.state.value.topics
        val expected = repo.tagInfos().filter { it.group == TagGroup.TOPIC }
        assertEquals(expected.map { it.id }.toSet(), topics.map { it.id }.toSet())
        assertEquals(topics.map { it.label.lowercase() }.sorted(), topics.map { it.label.lowercase() })
        assertTrue(c.state.value.contexts.isEmpty())

        c.next()
        c.toggleContext("work")
        c.toggleContext("food")
        assertEquals(setOf("work", "food"), repo.currentProfile().contexts.toSet())
        c.toggleContext("work")
        assertEquals(listOf("food"), repo.currentProfile().contexts)
        assertEquals(setOf("food"), reopen().state.value.contexts)
    }

    // NOTIF-002, NOTIF-008: "Turn on" saves the time, enables the reminder and re-arms it; finishing completes
    // onboarding (HOME-006), which is then never shown again.
    @Test
    fun turnOnSavesTheReminderAndFinishes() = runBlocking<Unit> {
        var reschedules = 0
        val c = OnboardingController(repo) { reschedules++ }.also { it.load() }
        c.next()
        c.next()
        c.skip()
        assertEquals(Rules.DEFAULT_REMINDER_MINUTE_OF_DAY, c.state.value.reminderMinuteOfDay)
        c.setReminderTime(7 * 60 + 30)
        c.turnOnReminder()
        // NOTIF-008: turning the reminder on re-arms the alarm, after the setting is saved.
        assertEquals(1, reschedules)
        assertTrue(repo.currentProfile().reminderEnabled)
        c.finish()
        val profile = repo.currentProfile()
        assertTrue(profile.reminderEnabled)
        assertEquals(7 * 60 + 30, profile.reminderMinuteOfDay)
        assertTrue(profile.onboardingComplete)
        assertTrue(c.state.value.done)
    }

    // NOTIF-002: "Not now" leaves the reminder disabled and completes onboarding.
    @Test
    fun notNowLeavesTheReminderOff() = runBlocking<Unit> {
        val c = reopen()
        c.next()
        c.next()
        c.skip()
        c.setReminderTime(8 * 60)
        c.finish()
        val profile = repo.currentProfile()
        assertFalse(profile.reminderEnabled)
        assertEquals(Rules.DEFAULT_REMINDER_MINUTE_OF_DAY, profile.reminderMinuteOfDay)
        assertEquals(OnboardingStep.DONE, profile.onboardingStep)
    }
}
