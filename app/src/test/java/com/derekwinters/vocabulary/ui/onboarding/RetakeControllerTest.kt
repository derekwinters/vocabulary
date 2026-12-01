package com.derekwinters.vocabulary.ui.onboarding

import android.app.Application
import com.derekwinters.vocabulary.data.OnboardingStep
import com.derekwinters.vocabulary.data.PlacementSource
import com.derekwinters.vocabulary.data.RepositoryTestSupport
import com.derekwinters.vocabulary.rules.Rules
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The retake (PLACE-012) over an in-memory Room database (Robolectric) with a fixed clock
 * (CORE-CLOCK-001). Requirement IDs refer to docs/spec/placement.md.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RetakeControllerTest {

    private val db = RepositoryTestSupport.database()
    private val repo = RepositoryTestSupport.repository(db)

    @After
    fun close() = db.close()

    /** An onboarded user: skipped to level 4, onboarding done. */
    @Before
    fun onboard() = runBlocking<Unit> {
        repo.skipPlacement()
        repo.setOnboardingStep(OnboardingStep.DONE)
    }

    // PLACE-012: stopping a retake changes nothing: no placement record, level event or profile
    // change; the intro is shown again.
    @Test
    fun stoppingARetakeChangesNothing() = runBlocking<Unit> {
        val profileBefore = repo.currentProfile()
        val placementsBefore = db.placementDao().placements()
        val eventsBefore = db.levelEventDao().all()

        val c = RetakeController(repo)
        c.startTest()
        repeat(7) { c.answer(0) }
        c.back()
        assertTrue(c.state.value.confirmingStop)
        c.confirmStop()

        assertEquals(RetakeScreen.INTRO, c.state.value.screen)
        assertFalse(c.state.value.closed)
        assertEquals(profileBefore, repo.currentProfile())
        assertEquals(placementsBefore, db.placementDao().placements())
        assertEquals(eventsBefore, db.levelEventDao().all())

        // Back on the intro returns to Settings, still changing nothing.
        c.back()
        assertTrue(c.state.value.closed)
        assertEquals(profileBefore, repo.currentProfile())
    }

    // PLACE-012, PLACE-013: a finished retake is stored with source "retake", replaces L and s,
    // and leaves onboarding complete; Continue returns to Settings.
    @Test
    fun finishedRetakeReplacesTheLevel() = runBlocking<Unit> {
        val c = RetakeController(repo)
        c.startTest()
        repeat(Rules.PLACEMENT_QUESTIONS) { c.answer(null) }
        assertEquals(RetakeScreen.RESULT, c.state.value.screen)
        val result = checkNotNull(c.state.value.result)

        val latest = db.placementDao().placements().last()
        assertEquals(PlacementSource.RETAKE, latest.source)
        assertEquals(latest.id, result.placementId)
        assertEquals(Rules.PLACEMENT_QUESTIONS, db.placementDao().questions(latest.id).size)
        val profile = repo.currentProfile()
        assertEquals(latest.placedLevel, profile.level)
        assertEquals(latest.placedLevel.toDouble(), profile.levelScore, 0.0)
        assertEquals(OnboardingStep.DONE, profile.onboardingStep)
        // Every answer "I don't know": no level passes, so the fallback places low (PLACE-009).
        assertTrue(result.level <= Rules.PLACEMENT_START_LEVEL)

        c.close()
        assertTrue(c.state.value.closed)
    }
}
