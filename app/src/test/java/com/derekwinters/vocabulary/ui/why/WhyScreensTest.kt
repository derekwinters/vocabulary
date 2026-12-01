package com.derekwinters.vocabulary.ui.why

import android.app.Application
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.derekwinters.vocabulary.data.RepositoryTestSupport
import com.derekwinters.vocabulary.store.ShowcaseComposeTest
import com.derekwinters.vocabulary.store.StoreShotDevice
import com.derekwinters.vocabulary.ui.theme.VocabularyTheme
import com.derekwinters.vocabulary.why.TraceLock
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Requirement IDs refer to docs/spec/transparency.md (WHY-). The real screens on an in-memory
 * repository with a fixed clock (CORE-CLOCK-001).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [StoreShotDevice.SDK], qualifiers = StoreShotDevice.QUALIFIERS, application = Application::class)
class WhyScreensTest : ShowcaseComposeTest() {

    private val db = RepositoryTestSupport.database()
    private val clock = RepositoryTestSupport.clock()
    private val repo = RepositoryTestSupport.repository(db, clock)

    /** Closes the database after the compose rule has torn the activity and its ViewModels down. */
    @get:Rule(order = RepositoryTestSupport.OUTSIDE_COMPOSE_RULE)
    val closeDatabase = RepositoryTestSupport.closeAfterTest(db)

    private fun waitForText(text: String) = composeRule.waitUntil(TIMEOUT) {
        composeRule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun countText(text: String, substring: Boolean = true) =
        composeRule.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().size

    // WHY-002 invariant: today's unanswered word's trace is listed as locked, without its word,
    // and cannot be opened; once the word is answered, the row shows the word and opens.
    @Test
    fun anUnansweredDaysTraceCannotBeOpened() {
        val record = runBlocking { repo.todayWord()!! }
        val traceId = record.traceId!!
        var openedTrace: Long? = null
        composeRule.setContent {
            VocabularyTheme(darkTheme = false, dynamicColor = false) {
                WordChoicesScreen(repo, onOpenTrace = { openedTrace = it }, onBack = {})
            }
        }
        composeRule.waitUntil(TIMEOUT) { composeRule.onAllNodesWithTag(traceRowTag(traceId)).fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag(traceRowTag(traceId)).assertTextContains(TraceLock.MESSAGE)
        assertEquals(0, countText(record.word, substring = false))
        composeRule.onNodeWithTag(traceRowTag(traceId)).performClick()
        composeRule.waitForIdle()
        assertNull(openedTrace)

        runBlocking { repo.answerWord(record.id, record.correctOption) }
        composeRule.waitUntil(TIMEOUT) { countText(record.word, substring = false) > 0 }
        assertEquals(0, countText(TraceLock.MESSAGE))
        composeRule.onNodeWithTag(traceRowTag(traceId)).performClick()
        composeRule.waitForIdle()
        assertEquals(traceId, openedTrace)
    }

    // WHY-002 invariant: the trace screen itself refuses an unanswered word's trace, so no route
    // to it spoils the word; after answering it shows the trace and its sentence (WHY-003).
    @Test
    fun theTraceScreenIsLockedUntilTheWordIsAnswered() {
        val record = runBlocking { repo.todayWord()!! }
        composeRule.setContent {
            VocabularyTheme(darkTheme = false, dynamicColor = false) {
                TraceScreen(repo, record.traceId!!, onBack = {})
            }
        }
        composeRule.waitUntil(TIMEOUT) { composeRule.onAllNodesWithTag(TRACE_LOCKED_TAG).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(0, countText(record.word, substring = false))

        runBlocking { repo.answerWord(record.id, null) }
        waitForText("${record.word} was drawn with a")
        assertEquals(0, composeRule.onAllNodesWithTag(TRACE_LOCKED_TAG).fetchSemanticsNodes().size)
        assertTrue(countText("Target level (T)") > 0)
    }

    private companion object {
        const val TIMEOUT = 5_000L
    }
}
