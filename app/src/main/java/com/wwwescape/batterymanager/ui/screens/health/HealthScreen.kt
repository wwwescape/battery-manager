package com.wwwescape.batterymanager.ui.screens.health

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wwwescape.batterymanager.R
import com.wwwescape.batterymanager.data.health.CapacitySource
import com.wwwescape.batterymanager.data.health.ChargingHabits
import com.wwwescape.batterymanager.data.health.HealthReport
import com.wwwescape.batterymanager.ui.MainViewModel
import com.wwwescape.batterymanager.ui.components.ContentCard
import com.wwwescape.batterymanager.ui.components.FactRow
import com.wwwescape.batterymanager.ui.components.ReadableWidth
import com.wwwescape.batterymanager.ui.components.RingGauge
import com.wwwescape.batterymanager.ui.components.SectionLabel
import com.wwwescape.batterymanager.ui.components.Tip
import com.wwwescape.batterymanager.ui.components.TipsCard
import com.wwwescape.batterymanager.ui.theme.chartColors
import com.wwwescape.batterymanager.util.Access
import java.util.Locale
import kotlin.math.roundToInt

/** How much the battery still holds, how it's being treated, and how to make it last. */
@Composable
fun HealthScreen(viewModel: MainViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val battery by viewModel.battery.collectAsStateWithLifecycle()
    val health = snapshot?.health ?: return
    val tips = remember(context) {
        listOf(
            Tip(R.string.tip_limit_title, R.string.tip_limit_body, R.string.tip_battery_action) { Access.openBattery(context) },
            Tip(R.string.tip_heat_title, R.string.tip_heat_body),
            Tip(R.string.tip_top_up_title, R.string.tip_top_up_body),
            Tip(R.string.tip_overnight_title, R.string.tip_overnight_body, R.string.tip_battery_action) { Access.openBattery(context) },
            Tip(R.string.tip_replace_title, R.string.tip_replace_body),
        )
    }

    ReadableWidth(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CapacityCard(health)
            ContentCard(title = stringResource(R.string.health_facts_title)) {
                health.fullMah?.let { FactRow(stringResource(R.string.health_full), stringResource(R.string.mah, it)) }
                health.designMah?.let { FactRow(stringResource(R.string.health_design), stringResource(R.string.mah, it)) }
                FactRow(
                    stringResource(R.string.health_cycles),
                    health.cycles?.toString() ?: stringResource(R.string.not_reported),
                    stringResource(if (health.cycles != null) R.string.health_cycles_note else R.string.health_cycles_missing),
                )
                battery?.let {
                    FactRow(stringResource(R.string.health_temperature), celsius(it.temperatureC))
                    FactRow(stringResource(R.string.health_voltage), volts(it.voltageMv))
                }
                FactRow(
                    stringResource(R.string.health_status),
                    stringResource(if (health.statusGood) R.string.health_status_good else R.string.health_status_bad),
                )
            }
            SectionLabel(stringResource(R.string.section_habits))
            HabitsCard(health.habits)
            SectionLabel(stringResource(R.string.section_longevity))
            TipsCard(tips)
        }
    }
}

@Composable
private fun CapacityCard(health: HealthReport) {
    val colors = chartColors
    val title = when (health.grade) {
        HealthReport.Grade.GOOD -> R.string.grade_good
        HealthReport.Grade.WORN -> R.string.grade_worn
        HealthReport.Grade.REPLACE -> R.string.grade_replace
        HealthReport.Grade.UNKNOWN -> R.string.grade_unknown
    }
    val body = when (health.grade) {
        HealthReport.Grade.GOOD -> R.string.grade_good_body
        HealthReport.Grade.WORN -> R.string.grade_worn_body
        HealthReport.Grade.REPLACE -> if (health.statusGood) R.string.grade_replace_body else R.string.grade_fault_body
        // Without the maker's figure there's nothing to compare with, however long it's measured.
        HealthReport.Grade.UNKNOWN -> if (health.designMah == null) R.string.grade_unknown_design else R.string.grade_unknown_body
    }
    val color = when (health.grade) {
        HealthReport.Grade.GOOD -> colors.good
        HealthReport.Grade.WORN -> colors.warning
        HealthReport.Grade.REPLACE -> colors.critical
        HealthReport.Grade.UNKNOWN -> colors.other
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            RingGauge(fraction = (health.capacityPct ?: 0) / 100f, color = color) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(health.capacityPct?.let { "$it%" } ?: "—", style = MaterialTheme.typography.displayMedium)
                    Text(
                        stringResource(R.string.health_of_new),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(stringResource(title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text(
                stringResource(body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            health.source?.let {
                Text(
                    stringResource(
                        when (it) {
                            CapacitySource.ANDROID -> R.string.source_android
                            CapacitySource.LEARNED -> R.string.source_learned
                            CapacitySource.MEASURED -> R.string.source_measured
                        },
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun HabitsCard(habits: ChargingHabits?) {
    ContentCard {
        if (habits == null || !habits.enough) {
            Text(
                stringResource(R.string.habits_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Habit(
                bad = habits.tooHot,
                title = stringResource(if (habits.tooHot) R.string.habit_heat_bad else R.string.habit_heat_good),
                body = stringResource(
                    R.string.habit_heat_body,
                    celsius(habits.averageTemperatureC),
                    celsius(habits.highestTemperatureC),
                ),
            )
            Habit(
                bad = habits.tooFull,
                title = stringResource(if (habits.tooFull) R.string.habit_full_bad else R.string.habit_full_good),
                body = stringResource(
                    R.string.habit_full_body,
                    oneDecimal(habits.fullHoursPerDay),
                    (habits.above80Share * 100).roundToInt(),
                ),
            )
            Habit(
                bad = habits.tooEmpty,
                title = stringResource(if (habits.tooEmpty) R.string.habit_empty_bad else R.string.habit_empty_good),
                body = stringResource(R.string.habit_empty_body, oneDecimal(habits.deepPerWeek)),
            )
        }
    }
}

/** Good or bad by icon and words; the color only backs them up. */
@Composable
private fun Habit(bad: Boolean, title: String, body: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (bad) Icons.Rounded.Warning else Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = if (bad) chartColors.warning else chartColors.good,
        )
        Column(modifier = Modifier.padding(start = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun oneDecimal(value: Double): String = String.format(Locale.getDefault(), "%.1f", value)
private fun volts(millivolts: Int): String = String.format(Locale.getDefault(), "%.2f V", millivolts / 1000f)
private fun celsius(value: Float): String = String.format(Locale.getDefault(), "%.1f °C", value)
