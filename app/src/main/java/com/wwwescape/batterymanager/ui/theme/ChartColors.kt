package com.wwwescape.batterymanager.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * Colors for data, which stay the same whatever the app theme or wallpaper: a chart whose "screen"
 * color changed with the wallpaper couldn't be learned. The order was checked for color-blind
 * readers on light and dark backgrounds, so use the slots in order and never cycle them.
 */
data class ChartColors(
    val series: List<Color>,
    val other: Color,
    val good: Color,
    val warning: Color,
    val critical: Color,
)

private val Light = ChartColors(
    series = listOf(Color(0xFF257DE0), Color(0xFFF47230), Color(0xFF00B894), Color(0xFFF2A600), Color(0xFFEE7FAC), Color(0xFF008A17)),
    other = Color(0xFF9A9A9A),
    good = Color(0xFF008A17),
    warning = Color(0xFFB26A00),
    critical = Color(0xFFC62828),
)

private val Dark = ChartColors(
    series = listOf(Color(0xFF338CED), Color(0xFFE76624), Color(0xFF00A888), Color(0xFFD28E05), Color(0xFFE24D8B), Color(0xFF0AAC23)),
    other = Color(0xFF7A7A7A),
    good = Color(0xFF0AAC23),
    warning = Color(0xFFE0A030),
    critical = Color(0xFFEB6263),
)

val chartColors: ChartColors
    @Composable
    @ReadOnlyComposable
    get() = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Dark else Light
