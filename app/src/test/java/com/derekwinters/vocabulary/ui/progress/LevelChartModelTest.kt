package com.derekwinters.vocabulary.ui.progress

import com.derekwinters.vocabulary.progress.LevelPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Requirement IDs refer to docs/spec/progress.md. The level chart's pure model. */
class LevelChartModelTest {

    private val today: LocalDate = LocalDate.of(2026, 12, 4)

    private val placement = LevelPoint(today.minusDays(120), 4, marked = true)
    private val up = LevelPoint(today.minusDays(50), 5, marked = false)
    private val retake = LevelPoint(today.minusDays(10), 7, marked = true)
    private val now = LevelPoint(today, 7, marked = false)
    private val all = listOf(placement, up, retake, now)

    // PROG-003: 90 days is the default range.
    @Test
    fun defaultRangeIs90Days() {
        assertEquals(ChartRange.DAYS_90, ChartRange.DEFAULT)
    }

    // PROG-007: the range keeps its points and carries in the level in force at its first date,
    // unmarked. PROG-007 invariant: every drawn level is a point's.
    @Test
    fun rangeCarriesInTheLevelAtItsStart() {
        val s90 = LevelChartModel.series(all, ChartRange.DAYS_90, today)
        assertEquals(today.minusDays(90), s90.start)
        assertEquals(today, s90.end)
        assertEquals(listOf(LevelPoint(today.minusDays(90), 4, marked = false), up, retake, now), s90.points)

        val s30 = LevelChartModel.series(all, ChartRange.DAYS_30, today)
        assertEquals(listOf(LevelPoint(today.minusDays(30), 5, marked = false), retake, now), s30.points)
        assertTrue(s30.points.all { p -> all.any { it.level == p.level } })
    }

    // PROG-007: All runs from the first point to today, with every point.
    @Test
    fun allShowsEveryPoint() {
        val s = LevelChartModel.series(all, ChartRange.ALL, today)
        assertEquals(placement.date, s.start)
        assertEquals(all, s.points)
        assertEquals(0f, s.x(placement.date), 0f)
        assertEquals(1f, s.x(today), 0f)
    }

    // PROG-007: All starts yesterday when every point is today, so the axis has a width.
    @Test
    fun allOnOneDayStartsYesterday() {
        val points = listOf(LevelPoint(today, 4, marked = true), LevelPoint(today, 4, marked = false))
        val s = LevelChartModel.series(points, ChartRange.ALL, today)
        assertEquals(today.minusDays(1), s.start)
        assertEquals(1L, s.spanDays)
    }

    // PROG-007: nothing is carried in when a point falls on the range's first date or none is before it.
    @Test
    fun noCarryInWhenNotNeeded() {
        val onStart = listOf(LevelPoint(today.minusDays(30), 3, marked = true), now)
        assertEquals(onStart, LevelChartModel.series(onStart, ChartRange.DAYS_30, today).points)
        val recent = listOf(retake, now)
        assertEquals(recent, LevelChartModel.series(recent, ChartRange.DAYS_30, today).points)
    }

    // PROG-003: "Your level history starts here." with only the first point and today at one level.
    @Test
    fun startOfHistory() {
        assertTrue(LevelChartModel.isStart(listOf(LevelPoint(today, 4, marked = true), LevelPoint(today, 4, marked = false))))
        assertTrue(LevelChartModel.isStart(listOf(LevelPoint(today, 4, marked = false))))
        assertFalse(LevelChartModel.isStart(listOf(LevelPoint(today, 4, marked = true), LevelPoint(today, 5, marked = false))))
        assertFalse(LevelChartModel.isStart(all))
    }
}
