package com.derekwinters.vocabulary.today

import android.app.Application
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.derekwinters.vocabulary.R
import com.derekwinters.vocabulary.data.LevelEventSource
import com.derekwinters.vocabulary.data.RepositoryTestSupport
import com.derekwinters.vocabulary.data.VoteSource
import com.derekwinters.vocabulary.data.WordRecordEntity
import com.derekwinters.vocabulary.data.WordRecordKind
import com.derekwinters.vocabulary.data.answered
import com.derekwinters.vocabulary.rules.Rules
import com.derekwinters.vocabulary.steering.VoteTags
import com.derekwinters.vocabulary.store.ShowcaseComposeTest
import com.derekwinters.vocabulary.store.StoreShotDevice
import com.derekwinters.vocabulary.ui.theme.VocabularyTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Requirement IDs refer to docs/spec/today.md (TODAY-). The practice screen and its ViewModel on
 * an in-memory database with a test clock (CORE-CLOCK-001).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [StoreShotDevice.SDK], qualifiers = StoreShotDevice.QUALIFIERS, application = Application::class)
class PracticeScreenTest : ShowcaseComposeTest() {

    private val db = RepositoryTestSupport.database()
    private val clock = RepositoryTestSupport.clock()
    private val repo = RepositoryTestSupport.repository(db, clock)
    private val store = ViewModelStore()
    private var done = 0
    private val whyOpened = mutableListOf<Long>()

    @After
    fun close() {
        store.clear()
        db.close()
    }

    private fun show() {
        val factory = viewModelFactory { initializer { PracticeViewModel(repo) } }
        val vm = ViewModelProvider(store, factory)[PracticeViewModel::class.java]
        composeRule.setContent {
            VocabularyTheme(darkTheme = false, dynamicColor = false) {
                PracticeScreen(vm, onDone = { done++ }, onWhy = { whyOpened += it })
            }
        }
        composeRule.waitForIdle()
    }

    private fun waitFor(matcher: SemanticsMatcher) {
        composeRule.waitUntil(10_000) { composeRule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun tap(tag: String) {
        composeRule.onNodeWithTag(tag).performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    private fun practiceRecords(): List<WordRecordEntity> = runBlocking {
        db.wordRecordDao().all().filter { it.kind == WordRecordKind.PRACTICE }.sortedBy { it.id }
    }

    // TODAY-012: a practice word is a quiz, then the TODAY-004 card without "Practice another
    // word", with "Another word" and "Done". Each word is stored with purpose practice-<n>, counts
    // for level adaptation (TODAY-008), and never changes the word of the day.
    @Test
    fun practiceIsAQuizThenACardThenAnother() {
        val daily = runBlocking { checkNotNull(repo.todayWord()) }
        show()
        waitFor(hasTestTag(WordTags.QUIZ))
        val first = practiceRecords().single()
        assertEquals(Rules.practicePurpose(1), first.purpose)
        composeRule.onNodeWithText(context.getString(R.string.practice_quiz_header, first.wordLevel)).assertIsDisplayed()

        tap(WordTags.option(first.correctOption))
        waitFor(hasTestTag(WordTags.CARD))
        composeRule.onNodeWithText(context.getString(R.string.answer_correct)).assertIsDisplayed()
        composeRule.onAllNodesWithTag(WordTags.PRACTICE).assertCountEquals(0)
        composeRule.onAllNodesWithText(context.getString(R.string.card_practice)).assertCountEquals(0)
        composeRule.onNodeWithTag(WordTags.ANOTHER).assertExists()
        composeRule.onNodeWithTag(WordTags.DONE).assertExists()
        assertTrue(practiceRecords().single().answered)
        assertEquals(LevelEventSource.PRACTICE, runBlocking { db.levelEventDao().all() }.single().source)

        tap(WordTags.WHY)
        assertEquals(listOf(checkNotNull(first.traceId)), whyOpened)

        tap(WordTags.ANOTHER)
        waitFor(hasTestTag(WordTags.QUIZ))
        val records = practiceRecords()
        assertEquals(listOf(Rules.practicePurpose(1), Rules.practicePurpose(2)), records.map { it.purpose })
        assertFalse(records[1].answered)
        assertEquals(daily, runBlocking { repo.todayWord() })

        tap(WordTags.DONT_KNOW)
        waitFor(hasTestTag(WordTags.CARD))
        tap(WordTags.DONE)
        assertEquals(1, done)
        assertEquals(daily, runBlocking { repo.todayWord() })
    }

    // TODAY-012, steering.md TAG-001, TAG-004: a practice word's card has the thumbs; a vote on it
    // is cast from "practice".
    @Test
    fun practiceCardsThumbsVoteFromPractice() {
        show()
        waitFor(hasTestTag(WordTags.QUIZ))
        tap(WordTags.DONT_KNOW)
        waitFor(hasTestTag(WordTags.CARD))
        val word = practiceRecords().single()

        tap(VoteTags.UP)
        composeRule.waitUntil(10_000) { runBlocking { db.voteDao().get(word.wordId) } != null }
        val vote = checkNotNull(runBlocking { db.voteDao().get(word.wordId) })
        assertTrue(vote.up)
        assertEquals(VoteSource.PRACTICE, vote.source)
    }
}
