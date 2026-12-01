package com.derekwinters.vocabulary.ui.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.derekwinters.vocabulary.R
import com.derekwinters.vocabulary.rules.Rules
import com.derekwinters.vocabulary.ui.review.ReviewModels

/**
 * PROG-003, PROG-007: the level as a step line over [series], drawn with Compose Canvas: y from
 * level 1 (bottom) to 10 (top), x from the series' first date to today, placement and retake
 * points circled. Its content description lists every point.
 */
@Composable
fun LevelChart(series: ChartSeries, modifier: Modifier = Modifier) {
    val pointTexts = series.points.map { point ->
        val date = ReviewModels.mediumDate(point.date)
        if (point.marked) {
            stringResource(R.string.progress_chart_point_marked, point.level, date)
        } else {
            stringResource(R.string.progress_chart_point, point.level, date)
        }
    }
    val description = stringResource(R.string.progress_chart_description, pointTexts.joinToString("; "))
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val surface = MaterialTheme.colorScheme.surface
    val startLabel = ReviewModels.mediumDate(series.start)
    val endLabel = ReviewModels.mediumDate(series.end)

    Canvas(
        modifier
            .fillMaxWidth()
            .height(220.dp)
            .testTag(LEVEL_CHART_TAG)
            .semantics { contentDescription = description },
    ) {
        val left = 28.dp.toPx()
        val right = size.width - 8.dp.toPx()
        val top = 8.dp.toPx()
        val bottom = size.height - 24.dp.toPx()
        val levels = (Rules.MAX_LEVEL - Rules.MIN_LEVEL).toFloat()
        fun y(level: Int): Float = bottom - (level - Rules.MIN_LEVEL) / levels * (bottom - top)
        fun x(fraction: Float): Float = left + fraction.coerceIn(0f, 1f) * (right - left)

        // Grid and y labels, one per level.
        for (level in Rules.MIN_LEVEL..Rules.MAX_LEVEL) {
            val yy = y(level)
            drawLine(gridColor, Offset(left, yy), Offset(right, yy), strokeWidth = 1.dp.toPx())
            val label = measurer.measure(level.toString(), labelStyle)
            drawText(label, topLeft = Offset(left - label.size.width - 6.dp.toPx(), yy - label.size.height / 2f))
        }

        // x labels: the first date and today.
        val start = measurer.measure(startLabel, labelStyle)
        drawText(start, topLeft = Offset(left, bottom + 4.dp.toPx()))
        val end = measurer.measure(endLabel, labelStyle)
        drawText(end, topLeft = Offset(right - end.size.width, bottom + 4.dp.toPx()))

        // The step line: level i holds until point i + 1's date, then steps.
        val points = series.points
        if (points.isNotEmpty()) {
            val path = Path()
            points.forEachIndexed { i, p ->
                val px = x(series.x(p.date))
                val py = y(p.level)
                if (i == 0) {
                    path.moveTo(px, py)
                } else {
                    path.lineTo(px, y(points[i - 1].level))
                    path.lineTo(px, py)
                }
            }
            drawPath(path, lineColor, style = Stroke(width = 3.dp.toPx()))
            points.forEach { p ->
                val center = Offset(x(series.x(p.date)), y(p.level))
                if (p.marked) {
                    drawCircle(surface, radius = 6.dp.toPx(), center = center)
                    drawCircle(lineColor, radius = 6.dp.toPx(), center = center, style = Stroke(width = 2.5.dp.toPx()))
                } else {
                    drawCircle(lineColor, radius = 3.dp.toPx(), center = center)
                }
            }
        }
    }
}

const val LEVEL_CHART_TAG = "progress-level-chart"
