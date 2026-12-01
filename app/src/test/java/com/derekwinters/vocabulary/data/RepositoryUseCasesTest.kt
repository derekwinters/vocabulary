package com.derekwinters.vocabulary.data

import android.app.Application
import com.derekwinters.vocabulary.rules.Rules
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * The repository's use cases on an in-memory Room database (Robolectric) with a fixed clock
 * (CORE-CLOCK-001). Requirement IDs refer to the spec page each test names.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RepositoryUseCasesTest {

    private val db = RepositoryTestSupport.database()
    private val clock = RepositoryTestSupport.clock()
    private val repo = RepositoryTestSupport.repository(db, clock)
    private val today = LocalDate.of(2026, 12, 4)

    @After
    fun close() = db.close()

    // selection.md SELECT-008 invariant: the date's row is insert-if-absent; two selections for
    // one date keep one row, and a later vote leaves it unchanged.
    @Test
    fun wordOfTheDayIsChosenOnce() = runBlocking<Unit> {
        val (a, b) = coroutineScope {
            val first = async { repo.todayWord() }
            val second = async { repo.todayWord() }
            first.await() to second.await()
        }
        assertNotNull(a)
        assertEquals(a, b)
        assertEquals(1, db.wordRecordDao().all().size)
        assertEquals(1, db.traceDao().all().size)
        val record = a!!
        assertEquals(today, record.date)
        assertEquals(Rules.PURPOSE_DAILY, record.purpose)
        assertEquals(4, record.options.size)
        assertEquals(record.wordId, record.options[record.correctOption].id)
        val trace = db.traceDao().trace(record.traceId!!)!!
        assertEquals(record.wordId, trace.chosenWordId)
        assertTrue(db.traceDao().candidates(trace.id).any { it.chosen && it.wordId == record.wordId })

        repo.vote(record.snapshot, up = false, notRelevantTags = listOf("work"), source = VoteSource.TODAY)
        repo.skipPlacement()
        assertEquals(record, repo.todayWord())
        assertEquals(record, repo.observeWordOfTheDay(today).first())
    }

    // today.md TODAY-002: the answer is written once. TODAY-008/010: one level update and event.
    // review.md REVIEW-003: the word enters box 1, due tomorrow.
    @Test
    fun answerIsStoredOnce() = runBlocking<Unit> {
        val record = repo.todayWord()!!
        val first = checkNotNull(repo.answerWord(record.id, record.correctOption))
        assertNotNull(first.levelUpdate)
        assertEquals(true, first.record.correct)
        assertEquals(record.correctOption, first.record.chosenOption)
        val second = checkNotNull(repo.answerWord(record.id, null))
        assertNull(second.levelUpdate)
        assertEquals(first.record, second.record)
        assertEquals(1, db.levelEventDao().all().size)
        val event = db.levelEventDao().all().single()
        assertEquals(LevelEventSource.DAILY, event.source)
        assertEquals(1, event.outcome)
        assertEquals(first.levelUpdate!!.scoreAfter, repo.currentProfile().levelScore, 0.0)
        val state = db.reviewDao().state(record.wordId)!!
        assertEquals(1, state.box)
        assertEquals(today.plusDays(1), state.dueDate)
    }

    // today.md TODAY-013: answering a record that no longer exists (a restore replaced every
    // record, backup.md BACKUP-007) changes nothing and returns null instead of throwing.
    @Test
    fun answeringAMissingRecordChangesNothing() = runBlocking<Unit> {
        val record = repo.todayWord()!!
        val profile = repo.currentProfile()
        assertNull(repo.answerWord(record.id + 1000, record.correctOption))
        assertEquals(listOf(record), db.wordRecordDao().all())
        assertTrue(db.levelEventDao().all().isEmpty())
        assertNull(db.reviewDao().state(record.wordId))
        assertEquals(profile, repo.currentProfile())
    }

    // today.md TODAY-012: practice words take purposes practice-1, practice-2, … and never change
    // the word of the day; selection.md SELECT-002: none repeats a shown word.
    @Test
    fun practiceWords() = runBlocking<Unit> {
        val daily = repo.todayWord()!!
        val p1 = repo.nextPracticeWord()!!
        val p2 = repo.nextPracticeWord()!!
        assertEquals("practice-1", p1.purpose)
        assertEquals("practice-2", p2.purpose)
        assertEquals(WordRecordKind.PRACTICE, p1.kind)
        assertEquals(3, setOf(daily.wordId, p1.wordId, p2.wordId).size)
        assertEquals(daily, repo.todayWord())
        val answered = checkNotNull(repo.answerWord(p1.id, null))
        assertEquals(LevelEventSource.PRACTICE, db.levelEventDao().all().single().source)
        assertEquals(false, answered.record.correct)
    }

    // placement.md PLACE-011 invariant: a finished placement writes no history, review or vote
    // rows; it sets L and s = L, unsets the last change date and records the test (PLACE-013).
    @Test
    fun placementTouchesNoHistory() = runBlocking<Unit> {
        repo.setOnboardingStep(OnboardingStep.PLACEMENT)
        val session = repo.startPlacement()
        while (!session.isFinished) session.answer(session.current!!.quiz.correctIndex)
        val placement = repo.finishPlacement(session)
        assertTrue(db.wordRecordDao().all().isEmpty())
        assertTrue(db.reviewDao().states().isEmpty())
        assertTrue(db.voteDao().all().isEmpty())
        assertEquals(20, db.placementDao().questions(placement.id).size)
        assertEquals(PlacementSource.PLACEMENT, placement.source)
        assertEquals(Rules.PLACEMENT_ALGORITHM_VERSION, placement.algorithmVersion)
        val profile = repo.currentProfile()
        assertEquals(placement.placedLevel, profile.level)
        assertEquals(placement.placedLevel.toDouble(), profile.levelScore, 0.0)
        assertNull(profile.lastLevelChangeDate)
        assertEquals(OnboardingStep.RESULT, profile.onboardingStep)
        val event = db.levelEventDao().all().single()
        assertEquals(LevelEventSource.PLACEMENT, event.source)
        assertEquals(4, event.levelBefore)
        assertEquals(placement.placedLevel, event.levelAfter)
    }

    // placement.md PLACE-010: skipping places at level 4 with no questions.
    @Test
    fun skip() = runBlocking<Unit> {
        val placement = repo.skipPlacement()
        assertEquals(PlacementSource.SKIPPED, placement.source)
        assertEquals(PlacementRule.SKIPPED, placement.rule)
        assertEquals(4, placement.placedLevel)
        assertTrue(db.placementDao().questions(placement.id).isEmpty())
        assertEquals(OnboardingStep.REMINDER, repo.currentProfile().onboardingStep)
        assertEquals(LevelEventSource.SKIPPED, db.levelEventDao().all().single().source)
    }

    // review.md REVIEW-004 invariant: a review answer changes only the review state and log, never
    // the level, level score or tag weights.
    @Test
    fun reviewNeverChangesLevelOrWeights() = runBlocking<Unit> {
        val record = repo.todayWord()!!
        repo.answerWord(record.id, record.correctOption)
        repo.vote(record.snapshot, up = true, notRelevantTags = emptyList(), source = VoteSource.TODAY)
        assertTrue(repo.dueReviews().isEmpty())
        clock.plusDays(1)
        val due = repo.dueReviews()
        assertEquals(listOf(record.wordId), due.map { it.state.wordId })
        assertEquals(1, repo.observeReviewSummary(today.plusDays(1)).first().dueCount)
        val profileBefore = repo.currentProfile()
        val weightsBefore = repo.observeTagWeights().first()
        val eventsBefore = db.levelEventDao().all()
        val outcome = repo.answerReview(due.single(), null)
        assertEquals(false, outcome.correct)
        assertEquals(1, outcome.boxAfter)
        assertEquals(today.plusDays(2), outcome.dueAfter)
        assertEquals(profileBefore, repo.currentProfile())
        assertEquals(weightsBefore, repo.observeTagWeights().first())
        assertEquals(eventsBefore, db.levelEventDao().all())
        assertEquals(1, db.reviewDao().answers().size)
        assertTrue(repo.dueReviews().isEmpty())
    }

    // steering.md TAG-003, TAG-005: weights come from the votes; clearing restores them; a reset
    // stops old votes counting.
    @Test
    fun votesSteerTagWeights() = runBlocking<Unit> {
        val record = repo.todayWord()!!
        val tag = repo.currentWord(record.snapshot)!!.tags.first()
        repo.vote(record.snapshot, up = false, notRelevantTags = listOf(tag), source = VoteSource.TODAY)
        assertEquals(0.85, weightOf(tag), 1e-12)
        repo.clearVote(record.wordId)
        assertEquals(1.0, weightOf(tag), 0.0)
        repo.vote(record.snapshot, up = false, notRelevantTags = listOf(tag), source = VoteSource.TODAY)
        clock.plusDays(1)
        repo.resetTagPreferences()
        assertEquals(1.0, weightOf(tag), 0.0)
        assertEquals(1, repo.votes.first().size)
        clock.plusDays(1)
        repo.vote(record.snapshot, up = false, notRelevantTags = listOf(tag), source = VoteSource.HISTORY)
        assertEquals(0.85, weightOf(tag), 1e-12)
        assertEquals(VoteSource.TODAY, db.voteDao().get(record.wordId)!!.source)
    }

    private suspend fun weightOf(tag: String): Double = repo.observeTagWeights().first().first { it.tag.id == tag }.weight

    // progress.md PROG-004, PROG-005, PROG-006: derived from the stored answers.
    @Test
    fun progress() = runBlocking<Unit> {
        val record = repo.todayWord()!!
        repo.answerWord(record.id, record.correctOption)
        val stats = repo.progressStats()
        assertEquals(1, stats.currentStreak)
        assertEquals(1, stats.longestStreak)
        assertEquals(1, stats.wordsLearned)
        assertEquals(listOf(record.wordLevel), stats.accuracy.map { it.level })
        assertEquals(stats, repo.observeProgress().first())
        clock.plusDays(2)
        assertEquals(0, repo.progressStats().currentStreak)
        assertEquals(1, repo.progressStats().dueForReview)
    }
}
