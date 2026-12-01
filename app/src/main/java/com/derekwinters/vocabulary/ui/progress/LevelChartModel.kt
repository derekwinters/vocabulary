package com.derekwinters.vocabulary.ui.progress

import com.derekwinters.vocabulary.progress.LevelPoint
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** PROG-003: the chart's ranges, 90 days by default. */
enum class ChartRange(val days: Long?) {
    DAYS_30(30),
    DAYS_90(90),
    ALL(null),
    ;

    companion object {
        val DEFAULT = DAYS_90
    }
}

/** PROG-007: what the chart draws: the x axis from [start] to [end] and the [points] on it, oldest first. */
data class ChartSeries(
    val start: LocalDate,
    val end: LocalDate,
    val points: List<LevelPoint>,
) {
    /** Days from [start] to [end], at least 1. */
    val spanDays: Long get() = maxOf(1L, ChronoUnit.DAYS.between(start, end))

    /** Where [date] falls on the x axis, 0 at [start] and 1 at [end]. */
    fun x(date: LocalDate): Float = ChronoUnit.DAYS.between(start, date).toFloat() / spanDays.toFloat()
}

/** PROG-003, PROG-007: the level chart's pure model. */
object LevelChartModel {

    /**
     * PROG-007: the points [range] shows on [today]. [points] are ProgressMath's level points
     * (level events plus today, oldest first). The last point before the range's first date is
     * carried in at that date, unmarked.
     *
     * PROG-007 invariant: every drawn level is a level point's; nothing is interpolated.
     */
    fun series(points: List<LevelPoint>, range: ChartRange, today: LocalDate): ChartSeries {
        val days = range.days
        if (days == null) {
            val first = points.firstOrNull()?.date ?: today
            val start = if (first.isBefore(today)) first else today.minusDays(1)
            return ChartSeries(start, today, points)
        }
        val start = today.minusDays(days)
        val inside = points.filter { !it.date.isBefore(start) }
        val before = points.lastOrNull { it.date.isBefore(start) }
        val carried = if (before != null && inside.firstOrNull()?.date != start) {
            listOf(LevelPoint(start, before.level, marked = false))
        } else {
            emptyList()
        }
        return ChartSeries(start, today, carried + inside)
    }

    /**
     * PROG-003, PROG-007: the history has only its start: at most one level event point plus
     * today, at the same level.
     */
    fun isStart(points: List<LevelPoint>): Boolean = points.size <= 2 && points.map { it.level }.distinct().size <= 1
}
