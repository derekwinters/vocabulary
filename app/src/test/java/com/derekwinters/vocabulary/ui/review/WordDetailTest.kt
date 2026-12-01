package com.derekwinters.vocabulary.ui.review

import android.app.Application
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.derekwinters.vocabulary.data.RepositoryTestSupport
import com.derekwinters.vocabulary.data.VoteEntity
import com.derekwinters.vocabulary.data.VoteSource
import com.derekwinters.vocabulary.data.WordRecordEntity
import com.derekwinters.vocabulary.data.snapshot
import com.derekwinters.vocabulary.steering.SteeringViewModel
import com.derekwinters.vocabulary.steering.VoteRows
import com.derekwinters.vocabulary.steering.VoteTags
import com.derekwinters.vocabulary.steering.WordVoteRow
import com.derekwinters.vocabulary.store.ShowcaseComposeTest
import com.derekwinters.vocabulary.store.StoreShotDevice
import com.derekwinters.vocabulary.today.WordTags
import com.derekwinters.vocabulary.ui.theme.VocabularyTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Requirement IDs refer to docs/spec/review.md (REVIEW-) and docs/spec/steering.md (TAG-). The
 * word detail of an answered word of the day on an in-memory database with a test clock
 * (CORE-CLOCK-001), with the vote row the detail screen uses.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [StoreShotDevice.SDK], qualifiers = StoreShotDevice.QUALIFIERS, application = Application::class)
class WordDetailTest : ShowcaseComposeTest() {

    private val db = RepositoryTestSupport.database()
    private val clock = RepositoryTestSupport.clock()
    private val repo = RepositoryTestSupport.repository(db, clock)
    private val store = ViewModelStore()
    private lateinit var record: WordRecordEntity

    @Before
    fun answerAWord() {
        record = runBlocking {
            val chosen = repo.todayWord()!!
            checkNotNull(repo.answerWord(chosen.id, chosen.correctOption)).record
        }
    }

    @After
    fun close() {
        store.clear()
        db.close()
    }

    private fun show(onWhy: (Long) -> Unit = {}) {
        val factory = viewModelFactory {
            initializer { WordDetailViewModel(repo, record.id) }
            initializer { SteeringViewModel(repo) }
        }
        val provider = ViewModelProvider(store, factory)
        val detail = provider[WordDetailViewModel::class.java]
        val steering = provider[SteeringViewModel::class.java]
        composeRule.setContent {
            VocabularyTheme(darkTheme = false, dynamicColor = false) {
                val state by detail.state.collectAsState()
                WordDetailContent(
                    state,
                    onBack = {},
                    onWhy = onWhy,
                    voteRow = { snapshot -> WordVoteRow(snapshot, steering.votes(DETAIL_VOTE_SOURCE)) },
                )
            }
        }
        waitFor(hasTestTag(VoteTags.UP))
    }

    private fun waitFor(matcher: SemanticsMatcher) {
        composeRule.waitUntil(TIMEOUT) { composeRule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun stored(): VoteEntity? = runBlocking { db.voteDao().get(record.wordId) }

    private fun tap(tag: String) {
        composeRule.onNodeWithTag(tag).performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    // REVIEW-002: the shared revealed card (TODAY-004) with its vote row (TAG-001), the date, the
    // Leitner box and next due date, "Not reviewed yet", and "Why this word?" for its trace.
    @Test
    fun detailShowsTheCardVoteRowAndReviewState() {
        var opened: Long? = null
        show(onWhy = { opened = it })
        composeRule.onNodeWithTag(WordTags.CARD).assertIsDisplayed()
        composeRule.onNodeWithTag(VoteTags.ROW).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Answered Dec 4, 2026").assertIsDisplayed()
        composeRule.onNodeWithText("Box 1 of 5 · next review Dec 5, 2026").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Not reviewed yet").performScrollTo().assertIsDisplayed()
        tap(WordTags.WHY)
        assertEquals(record.traceId, opened)
    }

    // REVIEW-002, TAG-002, TAG-004: a thumbs down on the detail opens the "not relevant" sheet;
    // Done stores the down vote with the tapped tag, recorded as cast from history.
    @Test
    fun thumbsDownFromHistoryIsStoredAsHistory() {
        assertEquals(VoteSource.HISTORY, DETAIL_VOTE_SOURCE)
        val tag = runBlocking {
            val word = checkNotNull(repo.currentWord(record.snapshot))
            VoteRows.sheetTags(word.tags, repo.tagInfos()).first().id
        }
        show()
        tap(VoteTags.DOWN)
        waitFor(hasTestTag(VoteTags.SHEET))
        composeRule.onNodeWithTag(VoteTags.chip(tag)).performClick()
        composeRule.onNodeWithTag(VoteTags.SHEET_DONE).performClick()
        composeRule.waitUntil(TIMEOUT) { stored()?.notRelevantTags == listOf(tag) }
        val vote = checkNotNull(stored())
        assertFalse(vote.up)
        assertEquals(VoteSource.HISTORY, vote.source)
    }

    private companion object {
        const val TIMEOUT = 10_000L
    }
}
