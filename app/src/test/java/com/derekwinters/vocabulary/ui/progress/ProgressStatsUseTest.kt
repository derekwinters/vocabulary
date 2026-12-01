package com.derekwinters.vocabulary.ui.progress

import android.app.Application
import com.derekwinters.vocabulary.data.LevelEventSource
import com.derekwinters.vocabulary.data.RepositoryTestSupport
import com.derekwinters.vocabulary.progress.LevelPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * Requirement IDs refer to docs/spec/progress.md. What the Progress tab shows, from the
 * repository's stats on an in-memory database with a movable clock (CORE-CLOCK-001).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ProgressStatsUseTest {

    private val db = RepositoryTestSupport.database()
    private val clock = RepositoryTestSupport.clock()
    private val repo = RepositoryTestSupport.repository(db, clock)
    private val dec4 = LocalDate.of(2026, 12, 4)

    @After
    fun close() = db.close()

    private suspend fun answerToday() {
        val record = repo.todayWord()!!
        repo.answerWord(record.id, record.correctOption)
    }

    private suspend fun state(): ProgressTabState =
        ProgressTabState(repo.observeProgress().first(), repo.levels.first().associateBy { it.level })

    // PROG-004 invariant: the streak shown follows the stored answers and the clock; a practice
    // word does not count, and a missed day breaks it while the longest streak stays.
    @Test
    fun streakFollowsAnswersAndClock() = runBlocking<Unit> {
        repo.skipPlacement()
        answerToday() // Dec 4
        clock.plusDays(1)
        answerToday() // Dec 5
        assertEquals(2, state().stats.currentStreak)
        clock.plusDays(1) // Dec 6, not yet answered: the streak still ends yesterday.
        assertEquals(2, state().stats.currentStreak)
        clock.plusDays(1) // Dec 7: Dec 6 was missed.
        repo.answerWord(repo.nextPracticeWord()!!.id, null)
        val s = state().stats
        assertEquals(0, s.currentStreak)
        assertEquals(2, s.longestStreak)
        answerToday()
        assertEquals(1, state().stats.currentStreak)
        assertEquals(dec4.plusDays(3), state().today)
    }

    // PROG-003: the chart's points are the level events that changed the level or set it
    // (placement, retake, skip, restore), plus today; no other record makes a point.
    @Test
    fun chartPointsComeFromLevelEventsOnly() = runBlocking<Unit> {
        repo.skipPlacement()
        repeat(3) {
            answerToday()
            clock.plusDays(1)
        }
        val events = db.levelEventDao().all()
        assertEquals(4, events.size)
        val setters = setOf(LevelEventSource.PLACEMENT, LevelEventSource.RETAKE, LevelEventSource.SKIPPED, LevelEventSource.RESTORE)
        val expected = events
            .filter { it.levelAfter != it.levelBefore || it.source in setters }
            .map { LevelPoint(it.date, it.levelAfter, marked = false) } +
            LevelPoint(repo.today(), repo.currentProfile().level, marked = false)
        val state = state()
        assertEquals(expected, state.stats.levelPoints)
        // The skip is unmarked (only placement and retake are), and every drawn level is a point's.
        assertTrue(state.stats.levelPoints.none { it.marked })
        val drawn = LevelChartModel.series(state.stats.levelPoints, ChartRange.ALL, state.today).points
        assertEquals(state.stats.levelPoints, drawn)
    }
}
