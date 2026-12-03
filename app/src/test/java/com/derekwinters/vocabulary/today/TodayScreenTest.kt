package com.derekwinters.vocabulary.today

import android.app.Application
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.SemanticsMatcher
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.derekwinters.vocabulary.R
import com.derekwinters.vocabulary.backup.BackupCodec
import com.derekwinters.vocabulary.backup.BackupDecode
import com.derekwinters.vocabulary.backup.BackupService
import com.derekwinters.vocabulary.data.RepositoryTestSupport
import com.derekwinters.vocabulary.data.VocabularyRepository
import com.derekwinters.vocabulary.data.VoteSource
import com.derekwinters.vocabulary.data.WordRecordEntity
import com.derekwinters.vocabulary.data.answered
import com.derekwinters.vocabulary.steering.VoteTags
import com.derekwinters.vocabulary.store.ShowcaseComposeTest
import com.derekwinters.vocabulary.store.StoreShotDevice
import com.derekwinters.vocabulary.ui.theme.VocabularyTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Requirement IDs refer to docs/spec/today.md (TODAY-). The real Today screen and its ViewModel
 * on an in-memory database, with a test clock standing in for the app clock (CORE-CLOCK-001):
 * Friday 4 December 2026, 9:40 AM in New York.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [StoreShotDevice.SDK], qualifiers = StoreShotDevice.QUALIFIERS, application = Application::class)
class TodayScreenTest : ShowcaseComposeTest() {

    private val db = RepositoryTestSupport.database()
    private val clock = RepositoryTestSupport.clock()
    private val today = LocalDate.of(2026, 12, 4)
    private val tomorrow = today.plusDays(1)
    private val stores = mutableListOf<ViewModelStore>()
    private var reminderCancels = 0
    private val whyOpened = mutableListOf<Long>()
    private var practiceOpened = 0
    private var shown by mutableStateOf<TodayViewModel?>(null)

    @After
    fun close() {
        stores.forEach { it.clear() }
        db.close()
    }

    /** A new ViewModel, as a fresh start of the app would make. */
    private fun newViewModel(repo: VocabularyRepository = RepositoryTestSupport.repository(db, clock)): TodayViewModel {
        val store = ViewModelStore().also { stores += it }
        val factory = viewModelFactory { initializer { TodayViewModel(repo, cancelReminder = { reminderCancels++ }) } }
        return ViewModelProvider(store, factory)[TodayViewModel::class.java]
    }

    /** Shows [vm]; the first call sets the content, later ones swap the screen to a new ViewModel. */
    private fun show(vm: TodayViewModel) {
        val first = shown == null
        shown = vm
        if (first) {
            composeRule.setContent {
                VocabularyTheme(darkTheme = false, dynamicColor = false) {
                    val current = shown
                    if (current != null) {
                        key(current) {
                            TodayScreen(current, onPractice = { practiceOpened++ }, onWhy = { whyOpened += it })
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun waitFor(matcher: SemanticsMatcher) {
        composeRule.waitUntil(TIMEOUT) { composeRule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitForQuiz() = waitFor(hasTestTag(WordTags.QUIZ))

    private fun waitForCard() = waitFor(hasTestTag(WordTags.CARD))

    private fun record(date: LocalDate): WordRecordEntity? = runBlocking {
        RepositoryTestSupport.repository(db, clock).observeWordOfTheDay(date).first()
    }

    private fun tap(tag: String) {
        composeRule.onNodeWithTag(tag).performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    // TODAY-001, TODAY-002, TODAY-003, TODAY-006: today's quiz, answered at once by one tap; the
    // answer is stored for today, the card replaces the quiz, and the day's reminder is cancelled.
    // TODAY-001: re-opening the app shows the revealed card, never the quiz again.
    @Test
    fun answeringRevealsAndReopeningShowsTheCard() {
        show(newViewModel())
        waitForQuiz()
        val chosen = checkNotNull(record(today))
        composeRule.onNodeWithText(context.getString(R.string.today_quiz_header, chosen.wordLevel)).assertIsDisplayed()
        composeRule.onAllNodesWithTag(WordTags.CARD).assertCountEquals(0)

        tap(WordTags.option(chosen.correctOption))
        waitForCard()
        composeRule.onNodeWithText(context.getString(R.string.answer_correct)).assertIsDisplayed()
        composeRule.onAllNodesWithTag(WordTags.QUIZ).assertCountEquals(0)
        val stored = checkNotNull(record(today))
        assertTrue(stored.answered)
        assertEquals(chosen.correctOption, stored.chosenOption)
        assertEquals(true, stored.correct)
        assertEquals(1, reminderCancels)

        show(newViewModel())
        waitForCard()
        composeRule.onAllNodesWithTag(WordTags.QUIZ).assertCountEquals(0)
        composeRule.onNodeWithText(context.getString(R.string.answer_correct)).assertIsDisplayed()
        assertEquals(1, reminderCancels)
    }

    // TODAY-014: "I already knew this" shows only under a correct answer; tapping it marks the word
    // known once and the card says "You already knew this".
    @Test
    fun knewItShowsAfterACorrectAnswerOnly() {
        show(newViewModel())
        waitForQuiz()
        val chosen = checkNotNull(record(today))
        tap(WordTags.option(chosen.correctOption))
        waitForCard()
        waitFor(hasTestTag(WordTags.KNEW_IT))
        composeRule.onAllNodesWithTag(WordTags.KNEW_IT_DONE).assertCountEquals(0)

        tap(WordTags.KNEW_IT)
        waitFor(hasTestTag(WordTags.KNEW_IT_DONE))
        composeRule.onNodeWithText(context.getString(R.string.card_knew_it_done)).assertIsDisplayed()
        composeRule.onAllNodesWithTag(WordTags.KNEW_IT).assertCountEquals(0)
        assertTrue(checkNotNull(record(today)).knewItAt != null)

        // Tomorrow's word answered wrong offers nothing.
        clock.set(LocalDateTime.of(2026, 12, 5, 9, 0))
        val vm = newViewModel()
        show(vm)
        waitForQuiz()
        val next = checkNotNull(record(tomorrow))
        tap(WordTags.option((next.correctOption + 1) % next.options.size))
        waitForCard()
        composeRule.onAllNodesWithTag(WordTags.KNEW_IT).assertCountEquals(0)
        composeRule.onAllNodesWithTag(WordTags.KNEW_IT_DONE).assertCountEquals(0)
    }

    // TODAY-003: "I don't know" answers at once and says so; nothing counts as chosen.
    @Test
    fun dontKnowAnswersAtOnce() {
        show(newViewModel())
        waitForQuiz()
        tap(WordTags.DONT_KNOW)
        waitForCard()
        composeRule.onNodeWithText(context.getString(R.string.answer_dont_know)).assertIsDisplayed()
        val stored = checkNotNull(record(today))
        assertTrue(stored.answered)
        assertNull(stored.chosenOption)
        assertEquals(false, stored.correct)
    }

    // TODAY-011: after the reveal, the next re-read of the date past midnight shows the new day's
    // quiz; until then the card stays.
    @Test
    fun pastMidnightTheNextReadShowsANewQuiz() {
        val vm = newViewModel()
        show(vm)
        waitForQuiz()
        tap(WordTags.option(0))
        waitForCard()

        clock.set(LocalDateTime.of(2026, 12, 5, 0, 1))
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag(WordTags.QUIZ).assertCountEquals(0)

        composeRule.runOnIdle { vm.refreshDate() }
        waitForQuiz()
        val next = checkNotNull(record(tomorrow))
        assertEquals(tomorrow, next.date)
        composeRule.onNodeWithText(context.getString(R.string.today_quiz_header, next.wordLevel)).assertIsDisplayed()
        assertTrue(checkNotNull(record(today)).answered)
    }

    // TODAY-011: a quiz still unanswered when the date changes stays on screen and its answer is
    // recorded for its own date; after its reveal, the next re-read shows the new day's quiz.
    // TODAY-006: answering yesterday's word leaves today's reminder alone.
    @Test
    fun anUnansweredQuizStaysAcrossMidnight() {
        val vm = newViewModel()
        show(vm)
        waitForQuiz()
        val yesterdays = checkNotNull(record(today))

        clock.set(LocalDateTime.of(2026, 12, 5, 0, 1))
        composeRule.runOnIdle { vm.refreshDate() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(WordTags.QUIZ).assertExists()
        assertNull(record(tomorrow))

        tap(WordTags.option(yesterdays.correctOption))
        waitForCard()
        val answered = checkNotNull(record(today))
        assertTrue(answered.answered)
        assertEquals(today, answered.date)
        assertNull(record(tomorrow))
        assertEquals(0, reminderCancels)

        composeRule.runOnIdle { vm.refreshDate() }
        waitForQuiz()
        assertNotEquals(null, record(tomorrow))
    }

    // TODAY-004, WHY-002: "Why this word?" opens the word's trace; "Practice another word" opens
    // practice (TODAY-012).
    @Test
    fun cardActionsOpenTheTraceAndPractice() {
        show(newViewModel())
        waitForQuiz()
        tap(WordTags.DONT_KNOW)
        waitForCard()
        val traceId = checkNotNull(checkNotNull(record(today)).traceId)

        tap(WordTags.WHY)
        assertEquals(listOf(traceId), whyOpened)
        tap(WordTags.PRACTICE)
        assertEquals(1, practiceOpened)
    }

    // TODAY-004, steering.md TAG-001, TAG-004: the revealed card carries thumbs up and down; a
    // vote is stored for the word of the day, cast from "today", and leaves the record alone.
    @Test
    fun theCardsThumbsVoteFromToday() {
        show(newViewModel())
        waitForQuiz()
        tap(WordTags.DONT_KNOW)
        waitForCard()
        val answered = checkNotNull(record(today))

        tap(VoteTags.UP)
        composeRule.waitUntil(TIMEOUT) { runBlocking { db.voteDao().get(answered.wordId) } != null }
        val vote = checkNotNull(runBlocking { db.voteDao().get(answered.wordId) })
        assertTrue(vote.up)
        assertEquals(VoteSource.TODAY, vote.source)
        waitFor(hasTestTag(VoteTags.UP) and isOn())
        assertEquals(answered, record(today))
    }

    /** backup.md BACKUP-001: a backup made on 3 December, with no word for today. */
    private fun restoreYesterdaysBackup() = runBlocking {
        val text = checkNotNull(javaClass.getResource("/backup/backup-v2.json")).readText(Charsets.UTF_8)
        val file = (BackupCodec.decode(text) as BackupDecode.Valid).file
        assertTrue(file.days.none { it.date == today.toString() })
        val repo = RepositoryTestSupport.repository(db, clock)
        BackupService(db, repo, clock, appVersion = "0.1.0").restore(file)
    }

    /**
     * Waits for [condition], idling the main looper while polling (as OnboardingFlowTest does): on
     * Robolectric's paused looper the compose rule only advances its own clock, so the view
     * model's coroutines, which resume on the main thread after each Room call, would otherwise
     * never run, and a condition that reads only the database never sees their writes.
     */
    private fun waitUntilIdle(condition: () -> Boolean) {
        composeRule.waitUntil(TIMEOUT) {
            shadowOf(Looper.getMainLooper()).idle()
            condition()
        }
        composeRule.waitForIdle()
    }

    private fun waitForQuizOf(vm: TodayViewModel, record: WordRecordEntity) =
        waitUntilIdle { (vm.state.value as? WordUiState.Quiz)?.quiz?.recordId == record.id }

    // TODAY-013 invariant, backup.md BACKUP-008: a restore replaces today's word record with a
    // file that has none for today, while Today's quiz is shown. Today re-reads the day from the
    // database: today's word is chosen again as a new record, and answering it is stored, with
    // no crash on the record the restore removed.
    @Test
    fun aRestoreRemovingTodaysWordChoosesAgainAndAnswers() {
        val vm = newViewModel()
        show(vm)
        waitForQuiz()
        val before = checkNotNull(record(today))

        restoreYesterdaysBackup()
        waitUntilIdle { record(today) != null }
        val chosen = checkNotNull(record(today))
        assertNotEquals(before.id, chosen.id)
        waitForQuizOf(vm, chosen)

        tap(WordTags.option(chosen.correctOption))
        waitForCard()
        composeRule.onNodeWithText(context.getString(R.string.answer_correct)).assertIsDisplayed()
        val stored = checkNotNull(record(today))
        assertEquals(chosen.id, stored.id)
        assertTrue(stored.answered)
        assertEquals(1, reminderCancels)
    }

    // TODAY-013, TODAY-011: an unanswered quiz kept past midnight whose record a restore removed
    // moves on to the new day's quiz; no word is chosen for the day gone by.
    @Test
    fun aRestoreRemovingAKeptQuizMovesToTheNewDay() {
        val vm = newViewModel()
        show(vm)
        waitForQuiz()
        clock.set(LocalDateTime.of(2026, 12, 5, 0, 1))
        composeRule.runOnIdle { vm.refreshDate() }
        composeRule.onNodeWithTag(WordTags.QUIZ).assertExists()

        restoreYesterdaysBackup()
        waitUntilIdle { record(tomorrow) != null }
        val next = checkNotNull(record(tomorrow))
        waitForQuizOf(vm, next)
        assertNull(record(today))
    }

    // TODAY-007: when the word list failed to load, Today shows that message and nothing else.
    @Test
    fun aFailedWordListShowsOnlyTheMessage() {
        show(newViewModel(RepositoryTestSupport.repository(db, clock, json = "{}", strict = false)))
        waitFor(hasText(context.getString(R.string.word_list_unavailable)))
        composeRule.onAllNodesWithTag(WordTags.QUIZ).assertCountEquals(0)
        composeRule.onAllNodesWithTag(WordTags.CARD).assertCountEquals(0)
        composeRule.onAllNodesWithText(context.getString(R.string.card_practice)).assertCountEquals(0)
    }

    private companion object {
        const val TIMEOUT = 10_000L
    }
}
