package com.derekwinters.vocabulary.ui.progress

import android.app.Application
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.derekwinters.vocabulary.progress.LevelPoint
import com.derekwinters.vocabulary.store.ShowcaseComposeTest
import com.derekwinters.vocabulary.store.ShowcaseFixture
import com.derekwinters.vocabulary.store.StoreShotDevice
import com.derekwinters.vocabulary.ui.theme.VocabularyTheme
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Requirement IDs refer to docs/spec/progress.md. The Progress tab's stateless content, composed
 * on Robolectric from [ShowcaseFixture] with no database.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [StoreShotDevice.SDK], qualifiers = StoreShotDevice.QUALIFIERS, application = Application::class)
class ProgressTabTest : ShowcaseComposeTest() {

    private fun show(state: ProgressTabState, range: ChartRange = ChartRange.DEFAULT, onRange: (ChartRange) -> Unit = {}) {
        composeRule.setContent {
            VocabularyTheme(darkTheme = false, dynamicColor = false) {
                ProgressContent(state, range, onRange)
            }
        }
        composeRule.waitForIdle()
    }

    // PROG-001, PROG-002: the level card shows the WORD-012 label and the score to one decimal.
    @Test
    fun levelCard() {
        show(ShowcaseFixture.progress)
        composeRule.onNodeWithTag(LEVEL_CARD_TAG)
            .assert(hasAnyDescendant(hasText("Level 5 · B2 · Expressive")))
            .assert(hasAnyDescendant(hasText("score 5.3")))
    }

    // PROG-002: "Level can change from date" while the weekly limit holds.
    @Test
    fun nextChangeWhileHeld() {
        val held = ShowcaseFixture.progress.let { it.copy(stats = it.stats.copy(nextChangeDate = ShowcaseFixture.today.plusDays(3))) }
        show(held)
        composeRule.onNodeWithText("Level can change from Dec 7, 2026").assertIsDisplayed()
    }

    // PROG-003, PROG-007: the chart draws the level points only (the event that left the level
    // unchanged is not one), placement marked, with the level carried in at the range's start.
    @Test
    fun chartListsTheLevelPoints() {
        show(ShowcaseFixture.progress)
        composeRule.onNodeWithTag(LEVEL_CHART_TAG).assert(
            hasContentDescription(
                "Level chart: level 4 on Oct 5, 2026, placement test; level 5 on Nov 11, 2026; level 5 on Dec 4, 2026",
            ),
        )
        composeRule.onNodeWithTag(rangeTag(ChartRange.DAYS_90)).assertIsSelected()
    }

    @Test
    fun chartRange30CarriesTheLevelIn() {
        show(ShowcaseFixture.progress, range = ChartRange.DAYS_30)
        composeRule.onNodeWithTag(LEVEL_CHART_TAG).assert(
            hasContentDescription("Level chart: level 4 on Nov 4, 2026; level 5 on Nov 11, 2026; level 5 on Dec 4, 2026"),
        )
    }

    // PROG-003: tapping a range asks for it.
    @Test
    fun rangeChips() {
        var picked: ChartRange? = null
        show(ShowcaseFixture.progress, onRange = { picked = it })
        composeRule.onNodeWithTag(rangeTag(ChartRange.ALL)).performClick()
        assertEquals(ChartRange.ALL, picked)
    }

    // PROG-003: with one point, the single level and "Your level history starts here."
    @Test
    fun startOfHistory() {
        val today = ShowcaseFixture.today
        val start = ShowcaseFixture.progress.let {
            it.copy(stats = it.stats.copy(level = 3, levelPoints = listOf(LevelPoint(today, 3, true), LevelPoint(today, 3, false))))
        }
        show(start)
        composeRule.onNodeWithTag(CHART_CARD_TAG)
            .assert(hasAnyDescendant(hasText("Your level history starts here.")))
            .assert(hasAnyDescendant(hasText("Level 3 · B2 · Confident")))
    }

    // PROG-004, PROG-005, PROG-008: streak, longest streak and the counts.
    @Test
    fun streakAndCounts() {
        show(ShowcaseFixture.progress)
        composeRule.onNodeWithTag(STREAK_CARD_TAG).performScrollTo()
            .assert(hasAnyDescendant(hasText("12 days")))
            .assert(hasAnyDescendant(hasText("Longest: 21 days")))
        composeRule.onNodeWithTag(COUNTS_CARD_TAG).performScrollTo()
        composeRule.onNodeWithText("Words learned").assert(hasText("48"))
        composeRule.onNodeWithText("Mastered").assert(hasText("9"))
        composeRule.onNodeWithText("Due for review").assert(hasText("3"))
    }

    // PROG-008: one day is singular.
    @Test
    fun oneDayStreak() {
        val one = ShowcaseFixture.progress.let { it.copy(stats = it.stats.copy(currentStreak = 1, longestStreak = 1)) }
        show(one)
        composeRule.onNodeWithTag(STREAK_CARD_TAG).performScrollTo()
            .assert(hasAnyDescendant(hasText("1 day")))
            .assert(hasAnyDescendant(hasText("Longest: 1 day")))
    }

    // PROG-006, PROG-008: a row per level with answers: "correct of answered · %".
    @Test
    fun accuracyRows() {
        show(ShowcaseFixture.progress)
        composeRule.onNodeWithTag(accuracyRowTag(4)).performScrollTo()
            .assert(hasText("Level 4 · B2 · Articulate"))
            .assert(hasText("13 of 14 · 93%"))
        composeRule.onNodeWithTag(accuracyRowTag(6)).performScrollTo().assert(hasText("5 of 9 · 56%"))
    }

    @Test
    fun noAnswersYet() {
        val empty = ShowcaseFixture.progress.let { it.copy(stats = it.stats.copy(accuracy = emptyList())) }
        show(empty)
        composeRule.onNodeWithTag(ACCURACY_CARD_TAG).performScrollTo()
            .assert(hasAnyDescendant(hasText("Answer words to see your accuracy.")))
    }
}
