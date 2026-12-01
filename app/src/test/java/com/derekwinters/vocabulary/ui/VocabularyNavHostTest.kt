package com.derekwinters.vocabulary.ui

import android.app.Application
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.DpRect
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import com.derekwinters.vocabulary.R
import com.derekwinters.vocabulary.store.ShowcaseComposeTest
import com.derekwinters.vocabulary.store.ShowcaseFixture
import com.derekwinters.vocabulary.store.StoreShotDevice
import com.derekwinters.vocabulary.today.TodayContent
import com.derekwinters.vocabulary.today.WordUiState
import com.derekwinters.vocabulary.today.navigateIfPresent
import com.derekwinters.vocabulary.ui.review.ReviewButton
import com.derekwinters.vocabulary.ui.review.ReviewContent
import com.derekwinters.vocabulary.ui.review.ReviewTabState
import com.derekwinters.vocabulary.ui.progress.ChartRange
import com.derekwinters.vocabulary.ui.progress.ProgressContent
import com.derekwinters.vocabulary.ui.settings.SettingsContent
import com.derekwinters.vocabulary.ui.theme.VocabularyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Requirement IDs refer to docs/spec/screens.md (HOME-). Drives the real [VocabularyNavHost] and
 * bottom bar with the app's own tab screens ([AppScreens]; a tab that reads the database through
 * its stateless content), each wrapped in a full-size box tagged
 * [screenTag], so the motion tests (HOME-005) can follow where each screen is while the clock is
 * paused. No database or VocabularyApp is involved.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [StoreShotDevice.SDK], qualifiers = StoreShotDevice.QUALIFIERS, application = Application::class)
class VocabularyNavHostTest : ShowcaseComposeTest() {

    private lateinit var nav: NavHostController

    private object TaggedScreens : VocabularyScreens {
        // The real Today screen needs the database (VocabularyApp), so its stateless content is
        // shown here while the word is being chosen: the same top bar and title (HOME-003).
        @Composable
        override fun Today(onPractice: () -> Unit, onWhy: (traceId: Long) -> Unit) = Screen(TopTab.TODAY.route) {
            TodayContent(WordUiState.Loading, onAnswer = {}, onWhy = onWhy, onPractice = onPractice)
        }

        // The Review tab reads the database, so it is drawn here from an empty state (REVIEW-001).
        @Composable
        override fun Review(navigate: (route: String) -> Unit) =
            Screen(TopTab.REVIEW.route) { ReviewContent(EMPTY_REVIEW, onStartReview = {}, onOpenWord = {}) }

        @Composable
        override fun reviewDueCount(): Int = 0

        // The Progress tab reads the database, so it is drawn here while loading (PROG-001).
        @Composable
        override fun Progress() =
            Screen(TopTab.PROGRESS.route) { ProgressContent(null, ChartRange.DEFAULT, onRange = {}) }

        @Composable
        // The real Settings tab needs VocabularyApp's database; its stateless content, on the
        // showcase fixture, has the same title (HOME-003).
        override fun Settings(onOpen: (route: String) -> Unit) =
            Screen(TopTab.SETTINGS.route) { SettingsContent(ShowcaseFixture.settings) }

        @Composable
        private fun Screen(route: String, content: @Composable () -> Unit) =
            Box(Modifier.fillMaxSize().testTag(screenTag(route))) { content() }
    }

    /**
     * HOME-005: these tests time the navigation motion, so animations run at their own speed
     * here, not at the store shots' duration scale of 0 (STORE-SHOT-006).
     */
    @Before
    fun animationsAtNormalSpeed() {
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }

    private fun show(pendingRoute: () -> String? = { null }, onHandled: () -> Unit = {}) {
        composeRule.setContent {
            nav = rememberNavController()
            VocabularyTheme(darkTheme = false, dynamicColor = false) {
                VocabularyNavHost(
                    pendingRoute = pendingRoute(),
                    onPendingRouteHandled = onHandled,
                    navController = nav,
                    screens = TaggedScreens,
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun route(): String? = nav.currentDestination?.route

    private fun tap(tab: TopTab) {
        composeRule.onNodeWithTag(TopTab.testTag(tab)).performClick()
        composeRule.waitForIdle()
    }

    private fun pressBack() {
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
    }

    private fun bounds(tag: String): DpRect = composeRule.onNodeWithTag(tag).getUnclippedBoundsInRoot()

    private fun screen(route: String): DpRect = bounds(screenTag(route))

    /** Where the bar is, followed through its Today item. */
    private fun bar(): DpRect = bounds(TopTab.testTag(TopTab.TODAY))

    // HOME-001: every item shows its label, and the label stays shown when not selected (HOME-001
    // invariant: every bar item is labelled). Today is selected at start.
    @Test
    fun everyTabIsLabelled() {
        show()
        TopTab.entries.forEach { tab ->
            composeRule.onNodeWithTag(TopTab.testTag(tab)).assert(hasText(tab.label)).assertIsDisplayed()
        }
        assertEquals(Routes.TODAY, route())
        composeRule.onNodeWithTag(TopTab.testTag(TopTab.TODAY)).assertIsSelected()
        composeRule.onNodeWithTag(TopTab.testTag(TopTab.REVIEW)).assertIsNotSelected()
    }

    // HOME-001 / HOME-002: each top-level screen is one tap from every other, and tabs never
    // stack. HOME-003: each shows its title, Today the app's name.
    @Test
    fun everyTabIsOneTapFromEveryOther() {
        show()
        for (from in TopTab.entries) {
            for (to in TopTab.entries) {
                tap(from)
                assertEquals(from.route, route())
                tap(to)
                assertEquals("$from -> $to", to.route, route())
                composeRule.onNodeWithTag(TopTab.testTag(to)).assertIsSelected()
                // The top bar's title, inside the tab's own screen (the bar has the label too).
                val title = if (to == TopTab.TODAY) context.getString(R.string.app_name) else to.label
                composeRule.onNode(hasText(title) and hasAnyAncestor(hasTestTag(screenTag(to.route))))
                    .assertIsDisplayed()
            }
        }
    }

    // HOME-002: Back on any other tab returns to Today, never to the tab before it.
    @Test
    fun backOnAnotherTabReturnsToToday() {
        show()
        for (tab in TopTab.entries - TopTab.TODAY) {
            tap(TopTab.REVIEW)
            tap(tab)
            pressBack()
            assertEquals("Back from $tab", Routes.TODAY, route())
        }
    }

    // HOME-002: on Today the navigation host holds no Back callback, so Back goes to the system
    // and leaves the app; on another tab it does.
    @Test
    fun backOnTodayLeavesTheApp() {
        show()
        assertFalse(composeRule.activity.onBackPressedDispatcher.hasEnabledCallbacks())
        tap(TopTab.PROGRESS)
        assertTrue(composeRule.activity.onBackPressedDispatcher.hasEnabledCallbacks())
        pressBack()
        assertEquals(Routes.TODAY, route())
        assertFalse(composeRule.activity.onBackPressedDispatcher.hasEnabledCallbacks())
    }

    // HOME-004 / HOME-002: a tab requested from outside the UI opens as its bar item would, with Today
    // underneath, and the request is reported handled.
    @Test
    fun pendingTabRouteOpensThatTab() {
        var pending by mutableStateOf<String?>(null)
        var handled = 0
        show(pendingRoute = { pending }, onHandled = {
            handled++
            pending = null
        })
        tap(TopTab.PROGRESS)
        pending = Routes.REVIEW
        composeRule.waitForIdle()
        assertEquals(Routes.REVIEW, route())
        composeRule.onNodeWithTag(TopTab.testTag(TopTab.REVIEW)).assertIsSelected()
        assertEquals(1, handled)
        pressBack()
        assertEquals(Routes.TODAY, route())
    }

    // HOME-004, WHY-002: a full-window route the graph does not have (yet) is ignored, never a
    // crash; Today stays shown.
    @Test
    fun anUnregisteredRouteIsIgnored() {
        show()
        composeRule.runOnIdle { assertFalse(nav.navigateIfPresent("nowhere/1")) }
        composeRule.waitForIdle()
        assertEquals(Routes.TODAY, route())
    }

    // HOME-005 (first invariant): a tab switch is a fade through, over in 300 ms, not the
    // library's 700 ms cross-fade; the outgoing tab neither moves nor changes size. HOME-005
    // (second invariant): the bar holds still throughout.
    @Test
    fun tabSwitchFadesThroughWithTheBarStill() {
        show()
        val barBefore = bar()
        val todayBefore = screen(Routes.TODAY)
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag(TopTab.testTag(TopTab.PROGRESS)).performClick()
        composeRule.mainClock.advanceTimeBy(PART_WAY)
        assertEquals(barBefore, bar())
        assertEquals(todayBefore, screen(Routes.TODAY))
        composeRule.mainClock.advanceTimeBy(DONE)
        composeRule.onAllNodesWithTag(screenTag(Routes.TODAY)).assertCountEquals(0)
        assertEquals(todayBefore, screen(Routes.PROGRESS))
        assertEquals(barBefore, bar())
    }

    private companion object {
        /** Part-way through a 300 ms navigation motion (HOME-005). */
        const val PART_WAY = 100L

        /** Long past HOME-005's 300 ms, yet short of the library's 700 ms cross-fade. */
        const val DONE = 400L

        fun screenTag(route: String) = "screen-$route"

        val EMPTY_REVIEW = ReviewTabState(ReviewButton.NothingYet, days = emptyList(), levels = emptyMap())
    }
}
