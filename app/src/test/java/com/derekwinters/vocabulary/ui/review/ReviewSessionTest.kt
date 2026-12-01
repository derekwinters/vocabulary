package com.derekwinters.vocabulary.ui.review

import android.app.Application
import com.derekwinters.vocabulary.data.RepositoryTestSupport
import com.derekwinters.vocabulary.data.VoteSource
import com.derekwinters.vocabulary.data.snapshot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * Requirement IDs refer to docs/spec/review.md. The due list and a whole review session on an
 * in-memory database with a fixed, movable clock (CORE-CLOCK-001).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ReviewSessionTest {

    private val db = RepositoryTestSupport.database()
    private val clock = RepositoryTestSupport.clock()
    private val repo = RepositoryTestSupport.repository(db, clock)
    private val dec4 = LocalDate.of(2026, 12, 4)

    @After
    fun close() = db.close()

    /** Dec 4: the word of the day and two practice words; Dec 5: the word of the day; Dec 7: one practice word. */
    private suspend fun answerWords() {
        val first = repo.todayWord()!!
        repo.answerWord(first.id, first.correctOption)
        repeat(2) {
            val practice = repo.nextPracticeWord()!!
            repo.answerWord(practice.id, null)
        }
        clock.plusDays(1)
        val second = repo.todayWord()!!
        repo.answerWord(second.id, second.correctOption)
        clock.plusDays(2)
        val late = repo.nextPracticeWord()!!
        repo.answerWord(late.id, late.correctOption)
    }

    // REVIEW-004: every due word (due ≤ today), oldest due date first, ties by word.
    // REVIEW-005: the summary's due count is the same words.
    @Test
    fun dueListOrderAndCount() = runBlocking<Unit> {
        answerWords()
        val today = dec4.plusDays(3)
        assertEquals(today, repo.today())
        val states = db.reviewDao().states()
        assertEquals(5, states.size)
        val expected = states
            .filter { !it.dueDate.isAfter(today) }
            .sortedWith(compareBy({ it.dueDate }, { it.word.lowercase() }, { it.wordId }))
            .map { it.wordId }
        assertEquals(4, expected.size)
        val due = repo.dueReviews()
        assertEquals(expected, due.map { it.state.wordId })
        assertEquals(listOf(dec4.plusDays(1), dec4.plusDays(1), dec4.plusDays(1), dec4.plusDays(2)), due.map { it.state.dueDate })
        assertEquals(4, repo.observeReviewSummary(today).first().dueCount)
        // The day before, only the three Dec 4 words were due.
        assertEquals(3, repo.observeReviewSummary(today.minusDays(2)).first().dueCount)
        assertEquals(ReviewButton.Due(4), ReviewModels.button(repo.observeReviewSummary(today).first()))
    }

    // REVIEW-004: a session asks the due words in order, one at a time; right moves up a box and
    // wrong or "I don't know" back to box 1; it ends with "n of m right".
    // REVIEW-004 invariant: the level, level score, level events and tag weights are unchanged.
    @Test
    fun sessionAnswersEveryDueWordAndChangesOnlyReview() = runBlocking<Unit> {
        answerWords()
        val voted = db.wordRecordDao().all().first()
        repo.vote(voted.snapshot, up = false, notRelevantTags = emptyList(), source = VoteSource.HISTORY)
        val profileBefore = repo.currentProfile()
        val eventsBefore = db.levelEventDao().all()
        val weightsBefore = repo.observeTagWeights().first()
        val votesBefore = db.voteDao().all()

        val controller = ReviewSessionController(repo)
        var state = controller.start()
        val order = state.questions.map { it.state.wordId }
        assertEquals(4, order.size)
        val asked = mutableListOf<String>()
        var i = 0
        while (!state.finished) {
            val question = checkNotNull(state.current)
            asked += question.state.wordId
            // Alternate right and "I don't know".
            val choice = if (i % 2 == 0) question.quiz.correctIndex else null
            state = controller.answer(state, choice)
            val feedback = state.feedback!!
            assertEquals(i % 2 == 0, feedback.outcome.correct)
            assertEquals(if (i % 2 == 0) 2 else 1, feedback.outcome.boxAfter)
            // A shown answer is never answered twice.
            assertEquals(state, controller.answer(state, choice))
            state = state.next()
            i++
        }
        assertEquals(order, asked)
        assertEquals(4, state.asked)
        assertEquals(2, state.right)

        assertEquals(profileBefore, repo.currentProfile())
        assertEquals(eventsBefore, db.levelEventDao().all())
        assertEquals(weightsBefore, repo.observeTagWeights().first())
        assertEquals(votesBefore, db.voteDao().all())
        assertEquals(4, db.reviewDao().answers().size)
        assertTrue(repo.dueReviews().isEmpty())
        assertEquals(0, repo.observeReviewSummary(repo.today()).first().dueCount)
    }

    // REVIEW-004: stopping part-way keeps the answered word's new state; the rest stay due.
    @Test
    fun stoppingKeepsTheRestDue() = runBlocking<Unit> {
        answerWords()
        val controller = ReviewSessionController(repo)
        val state = controller.start()
        val first = state.current!!
        controller.answer(state, first.quiz.correctIndex)
        val stillDue = repo.dueReviews().map { it.state.wordId }
        assertEquals(state.questions.drop(1).map { it.state.wordId }, stillDue)
        assertFalse(first.state.wordId in stillDue)
    }
}
