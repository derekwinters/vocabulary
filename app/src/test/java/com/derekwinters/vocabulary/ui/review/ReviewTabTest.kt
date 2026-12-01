package com.derekwinters.vocabulary.ui.review

import android.app.Application
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import com.derekwinters.vocabulary.R
import com.derekwinters.vocabulary.data.HistoryItem
import com.derekwinters.vocabulary.store.ShowcaseComposeTest
import com.derekwinters.vocabulary.store.ShowcaseFixture
import com.derekwinters.vocabulary.store.StoreShotDevice
import com.derekwinters.vocabulary.ui.TopTab
import com.derekwinters.vocabulary.ui.VocabularyBottomBar
import com.derekwinters.vocabulary.ui.theme.VocabularyTheme
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Requirement IDs refer to docs/spec/review.md. The Review tab's stateless content and the bar's
 * badge, composed on Robolectric from [ShowcaseFixture] with no database.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [StoreShotDevice.SDK], qualifiers = StoreShotDevice.QUALIFIERS, application = Application::class)
class ReviewTabTest : ShowcaseComposeTest() {

    private fun showReview(state: ReviewTabState?, onOpen: (Long) -> Unit = {}, onStart: () -> Unit = {}) {
        composeRule.setContent {
            VocabularyTheme(darkTheme = false, dynamicColor = false) {
                ReviewContent(state, onStartReview = onStart, onOpenWord = onOpen)
            }
        }
        composeRule.waitForIdle()
    }

    private fun showBar(count: Int) {
        composeRule.setContent {
            VocabularyTheme(darkTheme = false, dynamicColor = false) {
                VocabularyBottomBar(TopTab.TODAY, onSelect = {}, reviewDueCount = count)
            }
        }
        composeRule.waitForIdle()
    }

    private fun item(word: String): HistoryItem =
        ShowcaseFixture.review.days.flatMap { it.items }.first { it.record.word == word }

    private fun row(item: HistoryItem) = composeRule.onNodeWithTag(historyRowTag(item.record.id))

    private fun scrollTo(item: HistoryItem) {
        composeRule.onNodeWithTag(HISTORY_LIST_TAG).performScrollToNode(hasTestTag(historyRowTag(item.record.id)))
    }

    // REVIEW-001: each row shows the word, its level, "Practice" for a practice word, the result
    // and the current vote; dates are headings, newest first.
    @Test
    fun historyRowsShowResultAndVote() {
        showReview(ShowcaseFixture.review)
        val right = context.getString(R.string.review_result_right)
        val wrong = context.getString(R.string.review_result_wrong)
        val dontKnow = context.getString(R.string.review_result_dont_know)
        val up = context.getString(R.string.review_vote_up)
        val down = context.getString(R.string.review_vote_down)

        val exuberant = item("exuberant")
        row(exuberant).assert(hasText("exuberant"))
            .assert(hasText("Level 7 · C1 · Eloquent"))
            .assert(hasContentDescription(right))
            .assert(hasContentDescription(up))

        val lackluster = item("lackluster")
        row(lackluster).assert(hasText("Level 7 · C1 · Eloquent · Practice"))
            .assert(hasContentDescription(wrong))
            .assert(hasContentDescription(down))

        val inquisitive = item("inquisitive")
        scrollTo(inquisitive)
        row(inquisitive).assert(hasContentDescription(dontKnow))
            .assert(!hasContentDescription(up) and !hasContentDescription(down))

        composeRule.onNodeWithText("Friday, December 4, 2026").assertIsDisplayed()
    }

    // REVIEW-002: tapping a row opens that record's detail.
    @Test
    fun tappingARowOpensIt() {
        var opened: Long? = null
        showReview(ShowcaseFixture.review, onOpen = { opened = it })
        val exuberant = item("exuberant")
        row(exuberant).performClick()
        assertEquals(exuberant.record.id, opened)
    }

    // REVIEW-001: "Review n due words" enabled; "Nothing due — next review date" and "Nothing to
    // review yet" disabled; an empty history says so.
    @Test
    fun reviewButtonStates() {
        var started = 0
        showReview(ShowcaseFixture.review, onStart = { started++ })
        composeRule.onNodeWithTag(REVIEW_BUTTON_TAG).assert(hasText("Review 3 due words")).assertIsEnabled().performClick()
        assertEquals(1, started)
    }

    @Test
    fun nothingYet() {
        showReview(ReviewTabState(ReviewButton.NothingYet, emptyList(), emptyMap()))
        composeRule.onNodeWithTag(REVIEW_BUTTON_TAG)
            .assert(hasText(context.getString(R.string.review_nothing_yet))).assertIsNotEnabled()
        composeRule.onNodeWithText(context.getString(R.string.review_history_empty)).assertIsDisplayed()
    }

    @Test
    fun nothingDue() {
        val state = ShowcaseFixture.review.copy(button = ReviewButton.NothingDue(ShowcaseFixture.today.plusDays(3)))
        showReview(state)
        composeRule.onNodeWithTag(REVIEW_BUTTON_TAG)
            .assert(hasText("Nothing due — next review Dec 7, 2026")).assertIsNotEnabled()
    }

    // REVIEW-005: the Review item's badge shows the due count.
    @Test
    fun badgeShowsTheDueCount() {
        showBar(3)
        // The bar item clears its icon's semantics, so the badge is read through the item's description.
        composeRule.onNodeWithTag(TopTab.testTag(TopTab.REVIEW))
            .assert(hasContentDescription("Review, 3 words due for review"))
            .assert(hasText(TopTab.REVIEW.label))
        composeRule.onNodeWithTag(TopTab.testTag(TopTab.TODAY)).assert(!hasContentDescription("due", substring = true))
    }

    // REVIEW-005: capped at "99+".
    @Test
    fun badgeIsCapped() {
        showBar(150)
        composeRule.onNodeWithTag(TopTab.testTag(TopTab.REVIEW))
            .assert(hasContentDescription("Review, 99+ words due for review"))
    }

    // REVIEW-005: no badge at 0; the item keeps only its label (HOME-001).
    @Test
    fun noBadgeAtZero() {
        showBar(0)
        composeRule.onNodeWithTag(TopTab.testTag(TopTab.REVIEW))
            .assert(hasText(TopTab.REVIEW.label))
            .assert(!hasContentDescription("due", substring = true))
    }
}
