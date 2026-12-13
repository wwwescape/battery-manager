package com.wwwescape.batterymanager.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.wwwescape.batterymanager.R
import com.wwwescape.batterymanager.data.history.Drain
import com.wwwescape.batterymanager.data.history.Sample
import com.wwwescape.batterymanager.data.usage.Span
import com.wwwescape.batterymanager.data.usage.Timeline
import com.wwwescape.batterymanager.data.usage.merged
import com.wwwescape.batterymanager.ui.theme.chartColors
import com.wwwescape.batterymanager.util.Format
import kotlin.math.abs

/**
 * The battery level over time, with two lanes under it: when the screen was on, and when it was
 * charging. Touch and slide to read any moment, including which app was in front.
 */
@Composable
fun HistoryChart(
    samples: List<Sample>,
    timeline: Timeline?,
    start: Long,
    end: Long,
    label: (String) -> String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = chartColors
    val line = colors.series[0]
    val screenColor = colors.series[1]
    val chargeColor = colors.series[2]
    val grid = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val surface = MaterialTheme.colorScheme.surfaceContainerLow
    val axisStyle = MaterialTheme.typography.labelSmall.copy(color = ink)
    val measurer = rememberTextMeasurer()

    val shown = remember(samples, start, end) { samples.filter { it.at in start..end } }
    val charging = remember(shown) {
        shown.zipWithNext().filter { (a, b) -> a.charging && b.charging && b.at - a.at <= Drain.MAX_GAP }
            .map { (a, b) -> Span(a.at, b.at) }.merged()
    }
    var picked by remember(start, end) { mutableStateOf<Long?>(null) }

    val pickedText = picked?.let { at ->
        val nearest = shown.minByOrNull { abs(it.at - at) }?.takeIf { abs(it.at - at) < Drain.MAX_GAP / 2 }
        val app = timeline?.foreground?.entries?.firstOrNull { (_, spans) -> spans.any { at in it.start until it.end } }?.key
        listOfNotNull(
            Format.dayTime(context, at),
            nearest?.let { "${it.level}%" },
            when {
                app != null -> label(app)
                timeline?.screenOn?.any { at in it.start until it.end } == true -> stringResource(R.string.chart_screen_on)
                timeline != null -> stringResource(R.string.chart_screen_off)
                else -> null
            },
        ).joinToString(" · ")
    }
    val description = stringResource(
        R.string.chart_description,
        shown.firstOrNull()?.level ?: 0,
        shown.lastOrNull()?.level ?: 0,
        shown.minOfOrNull { it.level } ?: 0,
    )

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = pickedText ?: stringResource(R.string.chart_hint),
            style = if (pickedText != null) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            color = if (pickedText != null) MaterialTheme.colorScheme.onSurface else ink,
            maxLines = 1,
            modifier = Modifier.heightIn(min = 20.dp),
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .semantics { contentDescription = description }
                .pointerInput(start, end) {
                    detectTapGestures { offset ->
                        val at = start + ((end - start) * (offset.x / size.width).coerceIn(0f, 1f)).toLong()
                        // Tapping the same spot again puts the cursor away.
                        picked = if (picked?.let { abs(it - at) < (end - start) / 50 } == true) null else at
                    }
                }
                .pointerInput(start, end) {
                    detectHorizontalDragGestures { change, _ ->
                        picked = start + ((end - start) * (change.position.x / size.width).coerceIn(0f, 1f)).toLong()
                    }
                },
        ) {
            val lane = 8.dp.toPx()
            val laneGap = 6.dp.toPx()
            val plotTop = 8.dp.toPx()
            val plotBottom = size.height - 2 * (lane + laneGap) - 4.dp.toPx()
            val plotHeight = plotBottom - plotTop
            val span = (end - start).coerceAtLeast(1).toFloat()
            fun x(at: Long) = (at - start) / span * size.width
            fun y(level: Int) = plotBottom - level / 100f * plotHeight

            for (level in listOf(0, 50, 100)) {
                drawLine(grid, Offset(0f, y(level)), Offset(size.width, y(level)), 1.dp.toPx())
                val text = measurer.measure("$level%", axisStyle)
                if (level > 0) drawText(text, topLeft = Offset(size.width - text.size.width, y(level) + 2.dp.toPx()))
            }

            // The line breaks where readings are missing rather than guessing across the gap.
            val path = Path()
            var previous: Sample? = null
            for (s in shown) {
                val last = previous
                if (last == null || s.at - last.at > Drain.MAX_GAP) path.moveTo(x(s.at), y(s.level)) else path.lineTo(x(s.at), y(s.level))
                previous = s
            }
            drawPath(path, line, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            shown.lastOrNull()?.let {
                drawCircle(surface, 6.dp.toPx(), Offset(x(it.at), y(it.level)))
                drawCircle(line, 4.dp.toPx(), Offset(x(it.at), y(it.level)))
            }

            fun drawLane(spans: List<Span>, top: Float, color: Color) {
                drawRoundRect(grid.copy(alpha = 0.25f), Offset(0f, top), Size(size.width, lane), CornerRadius(lane / 2))
                spans.forEach { s ->
                    val left = x(s.start.coerceIn(start, end))
                    val right = x(s.end.coerceIn(start, end))
                    drawRect(color, Offset(left, top), Size((right - left).coerceAtLeast(1f), lane))
                }
            }
            val firstLane = plotBottom + laneGap
            drawLane(timeline?.screenOn.orEmpty(), firstLane, screenColor)
            drawLane(charging, firstLane + lane + laneGap, chargeColor)

            picked?.let { at ->
                drawLine(ink, Offset(x(at), plotTop), Offset(x(at), size.height), 1.dp.toPx())
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            val long = end - start > 36L * 60 * 60 * 1000
            listOf(start, start + (end - start) / 2).forEach {
                Text(if (long) Format.dayTime(context, it) else Format.time(context, it), style = MaterialTheme.typography.labelSmall, color = ink)
            }
            Text(stringResource(R.string.chart_now), style = MaterialTheme.typography.labelSmall, color = ink)
        }
        Legend(
            listOf(
                stringResource(R.string.chart_level) to line,
                stringResource(R.string.chart_screen_on) to screenColor,
                stringResource(R.string.chart_charging) to chargeColor,
            ),
        )
    }
}
