package com.wwwescape.batterymanager.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.wwwescape.batterymanager.R
import com.wwwescape.batterymanager.data.report.Range
import com.wwwescape.batterymanager.ui.theme.PillShape

/** The app's standard content card: an optional title, with an optional action beside it. */
@Composable
fun ContentCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    action: String? = null,
    onAction: () -> Unit = {},
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = containerColor),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (title != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleMedium)
                        if (subtitle != null) {
                            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (action != null) TextButton(onClick = onAction) { Text(action) }
                }
            }
            content()
        }
    }
}

/** The time range for everything below it. "Since charge" exists only in Detailed mode. */
@Composable
fun RangeChips(selected: Range, detailed: Boolean, onSelect: (Range) -> Unit, modifier: Modifier = Modifier) {
    ChipRow(
        options = Range.entries.filter { it != Range.SINCE_CHARGE || detailed },
        selected = selected,
        label = { it.label() },
        onSelect = onSelect,
        modifier = modifier,
    )
}

@Composable
fun <T> ChipRow(options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = { Text(label(option)) },
                shape = PillShape,
            )
        }
    }
}

@Composable
fun Range.label(): String = stringResource(
    when (this) {
        Range.SINCE_CHARGE -> R.string.range_since_charge
        Range.DAY -> R.string.range_day
        Range.THREE_DAYS -> R.string.range_three_days
        Range.WEEK -> R.string.range_week
    },
)

/** A label and its value on one line. */
@Composable
fun FactRow(label: String, value: String, note: String? = null) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (note != null) {
                Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}
