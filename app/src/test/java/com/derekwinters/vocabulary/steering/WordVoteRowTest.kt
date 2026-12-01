package com.derekwinters.vocabulary.steering

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOff
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.derekwinters.vocabulary.R
import com.derekwinters.vocabulary.data.RepositoryTestSupport
import com.derekwinters.vocabulary.data.VoteEntity
import com.derekwinters.vocabulary.data.VoteSource
import com.derekwinters.vocabulary.store.ShowcaseComposeTest
import com.derekwinters.vocabulary.store.StoreShotDevice
import com.derekwinters.vocabulary.ui.theme.VocabularyTheme
import com.derekwinters.vocabulary.words.WordFixtures
import com.derekwinters.vocabulary.words.WordSnapshot
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Requirement IDs refer to docs/spec/steering.md (TAG-). The vote row and its "not relevant"
 * sheet on an in-memory database with a test clock (CORE-CLOCK-001). The word is the fixture's
 * "acceptable", tagged work, everyday and formal, so the sheet's order (Everyday, Work, Formal)
 * differs from the dataset's.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [StoreShotDevice.SDK], qualifiers = StoreShotDevice.QUALIFIERS, application = Application::class)
class WordVoteRowTest : ShowcaseComposeTest() {

    private val db = RepositoryTestSupport.database()
    private val clock = RepositoryTestSupport.clock()
    private val repo = RepositoryTestSupport.repository(db, clock)
    private val store = ViewModelStore()
    private val word = WordFixtures.word("acceptable")
    private val snapshot = WordSnapshot(word.id, word.word, word.pos, word.level, word.definition)

    @Before
    fun prepare() {
        runBlocking { repo.prepare() }
    }

    @After
    fun close() {
        store.clear()
        db.close()
    }

    private fun show(source: String = VoteSource.HISTORY) {
        val factory = viewModelFactory { initializer { SteeringViewModel(repo) } }
        val steering = ViewModelProvider(store, factory)[SteeringViewModel::class.java]
        composeRule.setContent {
            VocabularyTheme(darkTheme = false, dynamicColor = false) {
                WordVoteRow(snapshot, steering.votes(source))
            }
        }
        waitFor(hasTestTag(VoteTags.UP))
    }

    private fun waitFor(matcher: SemanticsMatcher) {
        composeRule.waitUntil(TIMEOUT) { composeRule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitGone(tag: String) {
        composeRule.waitUntil(TIMEOUT) { composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty() }
    }

    /** Waits until the thumbs show [up] and [down] as on or off. */
    private fun waitShown(up: Boolean, down: Boolean) {
        waitFor(hasTestTag(VoteTags.UP) and (if (up) isOn() else isOff()))
        waitFor(hasTestTag(VoteTags.DOWN) and (if (down) isOn() else isOff()))
    }

    private fun stored(): VoteEntity? = runBlocking { db.voteDao().get(word.id) }

    private fun waitStored(check: (VoteEntity?) -> Boolean) {
        composeRule.waitUntil(TIMEOUT) { check(stored()) }
    }

    private fun tap(tag: String) {
        composeRule.onNodeWithTag(tag).performClick()
        composeRule.waitForIdle()
    }

    // TAG-002: thumbs down opens "Which of these aren't relevant to you?" with each of the word's
    // tags as a chip, topic tags first, then register tags, each by label. TAG-004: the down vote
    // is stored at once with no tags (what dismissing the sheet keeps) and where it was cast.
    @Test
    fun thumbsDownOpensTheSheetWithTheWordsTagsInOrder() {
        show()
        tap(VoteTags.DOWN)
        waitFor(hasTestTag(VoteTags.SHEET))
        composeRule.onNodeWithText(context.getString(R.string.vote_sheet_title)).assertIsDisplayed()

        val expected = listOf("everyday", "work", "formal")
        val positions = expected.map { id ->
            val node = composeRule.onNodeWithTag(VoteTags.chip(id)).fetchSemanticsNode()
            node.positionInRoot
        }
        val reading = expected.indices.sortedWith(compareBy({ positions[it].y }, { positions[it].x }))
        assertEquals(expected, reading.map { expected[it] })
        composeRule.onAllNodesWithTag(VoteTags.chip("casual")).assertCountEquals(0)

        waitStored { it != null }
        val vote = checkNotNull(stored())
        assertFalse(vote.up)
        assertEquals(emptyList<String>(), vote.notRelevantTags)
        assertEquals(VoteSource.HISTORY, vote.source)
    }

    // TAG-002: Done saves the down vote with the tapped tags; the row then reads "Not for me:
    // work, formal", which reopens the sheet with them selected: Done again keeps them.
    @Test
    fun doneSavesTheChosenTagsAndTheirLineReopensTheSheet() {
        show(VoteSource.TODAY)
        tap(VoteTags.DOWN)
        waitFor(hasTestTag(VoteTags.SHEET))
        tap(VoteTags.chip("formal"))
        tap(VoteTags.chip("work"))
        tap(VoteTags.chip("everyday"))
        tap(VoteTags.chip("everyday"))
        tap(VoteTags.SHEET_DONE)
        waitGone(VoteTags.SHEET)

        waitStored { it?.notRelevantTags?.size == 2 }
        val vote = checkNotNull(stored())
        assertFalse(vote.up)
        assertEquals(setOf("work", "formal"), vote.notRelevantTags.toSet())
        assertEquals(VoteSource.TODAY, vote.source)
        val line = context.getString(R.string.vote_not_for_me, "work, formal")
        waitFor(hasTestTag(VoteTags.NOT_FOR_ME) and hasText(line))

        tap(VoteTags.NOT_FOR_ME)
        waitFor(hasTestTag(VoteTags.SHEET))
        tap(VoteTags.SHEET_DONE)
        waitGone(VoteTags.SHEET)
        assertEquals(setOf("work", "formal"), checkNotNull(stored()).notRelevantTags.toSet())

        // Reopened again: un-tap one tag and Done saves the change.
        tap(VoteTags.NOT_FOR_ME)
        waitFor(hasTestTag(VoteTags.SHEET))
        tap(VoteTags.chip("formal"))
        tap(VoteTags.SHEET_DONE)
        waitStored { it?.notRelevantTags == listOf("work") }
    }

    // TAG-001: tapping the selected thumb clears the vote (the row is deleted, TAG-004); tapping
    // the other one replaces it, and an up vote keeps no tags.
    @Test
    fun tappingTheSelectedThumbClearsAndTheOtherReplaces() {
        show(VoteSource.PRACTICE)
        tap(VoteTags.UP)
        waitStored { it?.up == true }
        waitShown(up = true, down = false)
        assertEquals(VoteSource.PRACTICE, checkNotNull(stored()).source)

        tap(VoteTags.UP)
        waitStored { it == null }
        waitShown(up = false, down = false)

        tap(VoteTags.DOWN)
        waitFor(hasTestTag(VoteTags.SHEET))
        tap(VoteTags.chip("work"))
        tap(VoteTags.SHEET_DONE)
        waitGone(VoteTags.SHEET)
        waitStored { it?.notRelevantTags == listOf("work") }
        waitShown(up = false, down = true)

        tap(VoteTags.UP)
        waitStored { it?.up == true }
        assertTrue(checkNotNull(stored()).notRelevantTags.isEmpty())
        waitShown(up = true, down = false)
        waitGone(VoteTags.NOT_FOR_ME)

        tap(VoteTags.DOWN)
        waitStored { it?.up == false }
        waitFor(hasTestTag(VoteTags.SHEET))
        tap(VoteTags.SHEET_DONE)
        waitGone(VoteTags.SHEET)
        waitShown(up = false, down = true)
        tap(VoteTags.DOWN)
        waitStored { it == null }
        waitShown(up = false, down = false)
        assertNull(stored())
    }

    // TAG-002: a down vote with no tags chosen reads "Not for me: no tags chosen".
    @Test
    fun aDownVoteWithNoTagsSaysSo() {
        show()
        tap(VoteTags.DOWN)
        waitFor(hasTestTag(VoteTags.SHEET))
        tap(VoteTags.SHEET_DONE)
        waitGone(VoteTags.SHEET)
        waitStored { it?.up == false }
        assertEquals(emptyList<String>(), checkNotNull(stored()).notRelevantTags)
        waitFor(hasText(context.getString(R.string.vote_not_for_me_none)))
    }

    // TAG-005, SETTINGS-004: the reset confirms first with the spec's text; Cancel changes
    // nothing; Reset stores the reset time and keeps the votes.
    @Test
    fun resetConfirmsFirstAndStoresTheResetTime() {
        val factory = viewModelFactory { initializer { SteeringViewModel(repo) } }
        val steering = ViewModelProvider(store, factory)[SteeringViewModel::class.java]
        runBlocking { repo.vote(snapshot, up = false, notRelevantTags = listOf("work"), source = VoteSource.TODAY) }
        var open by mutableStateOf(true)
        var dismissed = 0
        composeRule.setContent {
            VocabularyTheme(darkTheme = false, dynamicColor = false) {
                if (open) {
                    ResetTagPreferencesDialog(
                        onConfirm = { steering.resetTagPreferences() },
                        onDismiss = {
                            dismissed++
                            open = false
                        },
                    )
                }
            }
        }
        composeRule.onNodeWithText(context.getString(R.string.reset_tags_text)).assertIsDisplayed()
        tap(ResetTagPreferencesTags.CANCEL)
        assertEquals(1, dismissed)
        assertNull(runBlocking { repo.currentProfile() }.tagResetAt)

        composeRule.runOnIdle { open = true }
        composeRule.waitForIdle()
        tap(ResetTagPreferencesTags.CONFIRM)
        assertEquals(2, dismissed)
        composeRule.waitUntil(TIMEOUT) { runBlocking { repo.currentProfile() }.tagResetAt != null }
        assertEquals(clock.instant(), runBlocking { repo.currentProfile() }.tagResetAt)
        assertEquals(1, runBlocking { db.voteDao().all() }.size)
    }

    private companion object {
        const val TIMEOUT = 10_000L
    }
}
