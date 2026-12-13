package com.wwwescape.batterymanager.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wwwescape.batterymanager.ui.theme.PillShape

/** A 270° gauge with [content] in the middle. Fills once when it first appears. */
@Composable
fun RingGauge(
    fraction: Float,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 196.dp,
    stroke: Dp = 14.dp,
    track: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    content: @Composable () -> Unit,
) {
    val shown by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(900, easing = FastOutSlowInEasing),
        label = "gauge",
    )
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = stroke.toPx()
            val box = Size(this.size.width - width, this.size.height - width)
            val corner = Offset(width / 2, width / 2)
            val style = Stroke(width, cap = StrokeCap.Round)
            drawArc(track, 135f, 270f, useCenter = false, topLeft = corner, size = box, style = style)
            if (shown > 0.005f) {
                drawArc(color, 135f, 270f * shown, useCenter = false, topLeft = corner, size = box, style = style)
            }
        }
        content()
    }
}

data class Segment(val label: String, val value: Double, val color: Color, val valueText: String, val note: String? = null)

/** One horizontal bar split by share, with a gap between parts. Its legend is [SegmentRows]. */
@Composable
fun SegmentedBar(segments: List<Segment>, modifier: Modifier = Modifier, height: Dp = 20.dp) {
    val total = segments.sumOf { it.value }
    if (total <= 0) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(MaterialTheme.shapes.small),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        segments.filter { it.value > 0 }.forEach { segment ->
            Box(
                modifier = Modifier
                    // A sliver stays visible, so every row below has something to point at.
                    .weight((segment.value / total).toFloat().coerceAtLeast(0.01f))
                    .fillMaxSize()
                    .background(segment.color),
            )
        }
    }
}

/** The legend and the exact numbers of a [SegmentedBar] in one: dot, name, note, value. */
@Composable
fun SegmentRows(segments: List<Segment>, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        segments.forEach { segment ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                LegendDot(segment.color)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                ) {
                    Text(segment.label, style = MaterialTheme.typography.bodyLarge)
                    if (segment.note != null) {
                        Text(
                            segment.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(segment.valueText, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
fun LegendDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(10.dp).background(color, CircleShape))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Legend(items: List<Pair<String, Color>>, modifier: Modifier = Modifier) {
    FlowRow(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items.forEach { (label, color) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                LegendDot(color)
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}

/** A thin bar for comparing values down a list. */
@Composable
fun ShareBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest, PillShape),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0.01f, 1f))
                .height(6.dp)
                .background(color, PillShape),
        )
    }
}
