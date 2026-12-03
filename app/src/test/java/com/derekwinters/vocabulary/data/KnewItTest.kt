package com.derekwinters.vocabulary.data

import android.app.Application
import com.derekwinters.vocabulary.rules.Rules
import com.derekwinters.vocabulary.today.LevelUpdate
import com.derekwinters.vocabulary.words.WordFixtures
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * "I already knew this" on an in-memory Room database (Robolectric) with a fixed clock
 * (CORE-CLOCK-001). Requirement IDs refer to the spec page each test names.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class KnewItTest {

    private val db = RepositoryTestSupport.database()
    private val clock = RepositoryTestSupport.clock()
    private val repo = RepositoryTestSupport.repository(db, clock)
    private val today = LocalDate.of(2026, 12, 4)

    @After
    fun close() = db.close()

    private fun tick() {
        clock.current = clock.current.plusSeconds(60)
    }

    // today.md TODAY-008: the answer's p is stored with the record.
    @Test
    fun answerStoresItsP() = runBlocking<Unit> {
        val record = repo.todayWord()!!
        val result = checkNotNull(repo.answerWord(record.id, record.correctOption))
        assertEquals(result.levelUpdate!!.expected, result.record.expected!!, 0.0)
        assertTrue(result.record.knewItOffered)
    }

    // today.md TODAY-014, TODAY-015 and its invariant: the top-up is applied once with the stored
    // p; a second tap changes nothing. review.md REVIEW-008: the word leaves review.
    @Test
    fun knewItIsAppliedOnce() = runBlocking<Unit> {
        val record = repo.todayWord()!!
        val answer = checkNotNull(repo.answerWord(record.id, record.correctOption))
        val p = answer.record.expected!!
        val afterAnswer = repo.currentProfile().levelScore
        assertNotNull(db.reviewDao().state(record.wordId))
        tick()
        val top = checkNotNull(repo.knewIt(record.id))
        val step = Rules.KNEW_IT_LEARNING_RATE - Rules.LEVEL_LEARNING_RATE
        assertEquals(afterAnswer + step * (1 - p), top.scoreAfter, 1e-9)
        assertEquals(top.scoreAfter, repo.currentProfile().levelScore, 0.0)
        tick()
        assertNull(repo.knewIt(record.id))
        assertEquals(top.scoreAfter, repo.currentProfile().levelScore, 0.0)
        val events = db.levelEventDao().all()
        assertEquals(1, events.count { it.knewIt })
        val event = events.last()
        assertTrue(event.knewIt)
        assertEquals(1, event.outcome)
        assertEquals(p, event.expected!!, 0.0)
        assertEquals(record.wordId, event.wordId)
        val marked = db.wordRecordDao().byId(record.id)!!
        assertTrue(marked.knewIt)
        assertFalse(marked.knewItOffered)
        // REVIEW-008: never due, never counted.
        assertNull(db.reviewDao().state(record.wordId))
        clock.plusDays(1)
        assertTrue(repo.dueReviews().isEmpty())
        assertEquals(0, repo.observeReviewSummary(today.plusDays(1)).first().dueCount)
    }

    // today.md TODAY-014: never offered after a wrong answer or "I don't know"; a tap changes nothing.
    @Test
    fun knewItAfterAWrongAnswerChangesNothing() = runBlocking<Unit> {
        val record = repo.todayWord()!!
        val wrong = (record.correctOption + 1) % record.options.size
        repo.answerWord(record.id, wrong)
        val profile = repo.currentProfile()
        val events = db.levelEventDao().all()
        assertFalse(db.wordRecordDao().byId(record.id)!!.knewItOffered)
        assertNull(repo.knewIt(record.id))
        assertEquals(profile, repo.currentProfile())
        assertEquals(events, db.levelEventDao().all())
        assertNotNull(db.reviewDao().state(record.wordId))
        val practice = repo.nextPracticeWord()!!
        repo.answerWord(practice.id, null)
        assertNull(repo.knewIt(practice.id))
        // A record that no longer exists (TODAY-013).
        assertNull(repo.knewIt(practice.id + 1000))
    }

    // today.md TODAY-014: a record without a stored p (answered before the button) is not offered.
    @Test
    fun recordWithoutPIsNotOffered() = runBlocking<Unit> {
        val record = repo.todayWord()!!
        repo.answerWord(record.id, record.correctOption)
        val old = db.wordRecordDao().byId(record.id)!!.copy(id = 0, date = today.minusDays(1), expected = null)
        db.wordRecordDao().insertAll(listOf(old))
        val stored = db.wordRecordDao().byDateAndPurpose(today.minusDays(1), Rules.PURPOSE_DAILY)!!
        assertFalse(stored.knewItOffered)
        assertNull(repo.knewIt(stored.id))
    }

    // review.md REVIEW-008 invariant: a word with review answers from an earlier meeting keeps them,
    // in the last box, due its interval after the mark.
    @Test
    fun earlierReviewAnswersAreKept() = runBlocking<Unit> {
        val record = repo.todayWord()!!
        repo.answerWord(record.id, record.correctOption)
        val state = db.reviewDao().state(record.wordId)!!
        db.reviewDao().insertAnswer(
            ReviewAnswerEntity(
                wordId = record.wordId, date = today, answeredAt = clock.instant(), options = record.options,
                correctOption = record.correctOption, chosenOption = record.correctOption, correct = true,
                boxBefore = state.box, boxAfter = state.box + 1, dueAfter = today.plusDays(3),
            ),
        )
        tick()
        repo.knewIt(record.id)
        val kept = db.reviewDao().state(record.wordId)!!
        assertEquals(Rules.LEITNER_LAST_BOX, kept.box)
        assertEquals(today.plusDays(Rules.LEITNER_INTERVAL_DAYS.last().toLong()), kept.dueDate)
        assertEquals(1, db.reviewDao().answers().size)
    }

    /** Answers a new practice word correctly and marks it known; returns the top-up. */
    private suspend fun knownPracticeWord(beforeAnswer: suspend () -> Unit = {}): LevelUpdate {
        val p = repo.nextPracticeWord()!!
        beforeAnswer()
        tick()
        repo.answerWord(p.id, p.correctOption)
        tick()
        return checkNotNull(repo.knewIt(p.id))
    }

    // today.md TODAY-016: three knew-it answers in a row lift the weekly limit for one move, then
    // the streak starts again.
    @Test
    fun streakLiftsTheWeeklyLimitOnce() = runBlocking<Unit> {
        knownPracticeWord()
        knownPracticeWord()
        val setUp: suspend () -> Unit = {
            val profile = repo.currentProfile()
            db.profileDao().update(profile.copy(level = 6, levelScore = 6.6, lastLevelChangeDate = today))
        }
        val third = knownPracticeWord(setUp)
        assertTrue(third.weeklyLimitLifted)
        assertFalse(third.heldByWeeklyLimit)
        assertEquals(6, third.levelBefore)
        assertEquals(7, third.levelAfter)
        assertEquals(today, repo.currentProfile().lastLevelChangeDate)
        val lifted = db.levelEventDao().all().last()
        assertTrue(lifted.knewIt)
        assertTrue(lifted.weeklyLimitLifted)

        // The streak restarted: one more known word would move L again, but is held.
        val fourth = knownPracticeWord {
            val profile = repo.currentProfile()
            db.profileDao().update(profile.copy(levelScore = 7.6))
        }
        assertFalse(fourth.weeklyLimitLifted)
        assertTrue(fourth.heldByWeeklyLimit)
        assertEquals(7, fourth.levelAfter)
    }

    // today.md TODAY-016: a plain right answer between knew-it answers breaks the streak.
    @Test
    fun aPlainAnswerBreaksTheStreak() = runBlocking<Unit> {
        knownPracticeWord()
        knownPracticeWord()
        val plain = repo.nextPracticeWord()!!
        tick()
        repo.answerWord(plain.id, plain.correctOption)
        val third = knownPracticeWord {
            val profile = repo.currentProfile()
            db.profileDao().update(profile.copy(level = 6, levelScore = 6.6, lastLevelChangeDate = today))
        }
        assertFalse(third.weeklyLimitLifted)
        assertTrue(third.heldByWeeklyLimit)
    }

    // selection.md SELECT-011, SELECT-012: five known formal words make formal familiar; the trace
    // records it and every formal candidate's offset.
    @Test
    fun familiarRegisterIsTracedAndUsed() = runBlocking<Unit> {
        repo.prepare()
        val formal = listOf("accessible", "adequate", "adjacent", "adoption", "advisory").map { WordFixtures.word(it) }
        val yesterday = today.minusDays(1)
        val at = clock.instant().minusSeconds(86_400)
        db.wordRecordDao().insertAll(
            formal.mapIndexed { i, w ->
                WordRecordEntity(
                    date = yesterday, kind = WordRecordKind.PRACTICE, purpose = Rules.practicePurpose(i + 1),
                    wordId = w.id, word = w.word, pos = w.pos, wordLevel = w.level, definition = w.definition,
                    options = listOf(w.snapshot()), correctOption = 0, chosenAt = at, traceId = null,
                    answeredAt = at, chosenOption = 0, correct = true, expected = 0.5, knewItAt = at,
                )
            },
        )
        val record = repo.todayWord()!!
        val trace = db.traceDao().trace(record.traceId!!)!!
        val byTag = trace.registers.associateBy { it.tag }
        assertEquals(setOf("casual", "formal", "slang", "written"), byTag.keys)
        assertEquals(5, byTag.getValue("formal").answered)
        assertEquals(5, byTag.getValue("formal").known)
        assertEquals(Rules.REGISTER_OFFSET, byTag.getValue("formal").offset)
        assertEquals(0, byTag.getValue("casual").offset)
        assertEquals(Rules.SELECTION_ALGORITHM_VERSION, trace.algorithmVersion)
        for (c in db.traceDao().candidates(trace.id)) {
            val isFormal = "formal" in WordFixtures.word(c.wordId).tags
            assertEquals(c.word, if (isFormal) Rules.REGISTER_OFFSET else 0, c.registerOffset)
        }
    }
}
