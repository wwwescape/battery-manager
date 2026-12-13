package com.wwwescape.batterymanager.ui.screens.overview

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wwwescape.batterymanager.R
import com.wwwescape.batterymanager.data.history.BatteryNow
import com.wwwescape.batterymanager.data.report.AppReport
import com.wwwescape.batterymanager.data.report.RangeReport
import com.wwwescape.batterymanager.data.report.ReportBuilder
import com.wwwescape.batterymanager.ui.FixesState
import com.wwwescape.batterymanager.ui.MainViewModel
import com.wwwescape.batterymanager.ui.Snapshot
import com.wwwescape.batterymanager.ui.components.ContentCard
import com.wwwescape.batterymanager.ui.components.EmptyStateNotice
import com.wwwescape.batterymanager.ui.components.HistoryChart
import com.wwwescape.batterymanager.ui.components.PermissionCard
import com.wwwescape.batterymanager.ui.components.RangeChips
import com.wwwescape.batterymanager.ui.components.RingGauge
import com.wwwescape.batterymanager.ui.components.RowIcon
import com.wwwescape.batterymanager.ui.components.Segment
import com.wwwescape.batterymanager.ui.components.SegmentRows
import com.wwwescape.batterymanager.ui.components.SegmentedBar
import com.wwwescape.batterymanager.ui.components.label
import com.wwwescape.batterymanager.ui.screens.apps.AppRow
import com.wwwescape.batterymanager.ui.screens.apps.AppSort
import com.wwwescape.batterymanager.ui.screens.apps.sortedFor
import com.wwwescape.batterymanager.ui.screens.fixes.FixText
import com.wwwescape.batterymanager.ui.theme.ChartColors
import com.wwwescape.batterymanager.ui.theme.chartColors
import com.wwwescape.batterymanager.util.Access
import com.wwwescape.batterymanager.util.Format
import kotlin.math.abs

private const val MIN_SAMPLES_FOR_CHART = 3

@Composable
fun OverviewScreen(
    viewModel: MainViewModel,
    onOpenApps: () -> Unit,
    onOpenApp: (String) -> Unit,
    onOpenFixes: () -> Unit,
    onOpenDetailed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val battery by viewModel.battery.collectAsStateWithLifecycle()
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val fixes by viewModel.fixes.collectAsStateWithLifecycle()
    val s = snapshot

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "hero") { BatteryHero(battery, s) }
            if (s == null) return@LazyColumn
            if (!s.hasAccess) {
                item(key = "access") {
                    PermissionCard(
                        icon = Icons.Rounded.QueryStats,
                        title = stringResource(R.string.access_card_title),
                        body = stringResource(R.string.access_card_body),
                        action = stringResource(R.string.access_card_action),
                        onClick = { Access.openUsageAccess(context) },
                    )
                }
            }
            if (fixes.fixes.isNotEmpty()) {
                item(key = "fixes") { SavingsCard(s, fixes, onOpenFixes) }
            }
            item(key = "range") { RangeChips(s.shown.range, s.detailed != null, viewModel::setRange) }
            item(key = "history") { HistoryCard(s) }
            item(key = "where") { WhereCard(s.shown, s.detailed == null, onOpenDetailed) }
            if (s.hasAccess) {
                item(key = "apps") { TopAppsCard(s.shown, onOpenApps, onOpenApp) }
            }
            item(key = "always") { AlwaysOnCard(s, onOpenApps) }
        }
    }
}

@Composable
private fun BatteryHero(battery: BatteryNow?, s: Snapshot?) {
    val context = LocalContext.current
    val colors = chartColors
    val level = battery?.level ?: 0
    val charging = battery?.charging == true
    val color = when {
        charging -> colors.good
        level <= 15 -> colors.critical
        level <= 30 -> colors.warning
        else -> MaterialTheme.colorScheme.primary
    }
    // The phone's own pace over the last days; Android's forecast is better when it has one.
    val perHour = s?.profile?.perHour
    val remaining = battery?.forecastMillis
        ?: perHour?.takeIf { !charging && it > 0 }?.let { (level / it * AppReport.HOUR).toLong() }
    val headline = when {
        battery == null -> ""
        battery.full -> stringResource(R.string.hero_full)
        charging && remaining != null -> stringResource(R.string.hero_until_full, Format.duration(context, remaining))
        charging -> stringResource(R.string.hero_charging)
        remaining != null -> stringResource(R.string.hero_left, Format.duration(context, remaining))
        else -> stringResource(R.string.hero_learning)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            RingGauge(fraction = level / 100f, color = color) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$level%", style = MaterialTheme.typography.displayMedium)
                    battery?.currentMa?.let {
                        Text(
                            stringResource(if (charging) R.string.hero_charging_at else R.string.hero_drawing, abs(it)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Text(headline, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            val off = s?.profile?.offPerHour
            val on = s?.profile?.onPerHour
            val detail = listOfNotNull(
                on?.let { stringResource(R.string.hero_on_rate, Format.pct(it)) },
                off?.let { stringResource(R.string.hero_off_rate, Format.pct(it)) },
            )
            if (detail.isNotEmpty()) {
                Text(
                    detail.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** The app's main answer, right under the gauge: what there is to gain, and the best first steps. */
@Composable
private fun SavingsCard(s: Snapshot, fixes: FixesState, onOpen: () -> Unit) {
    val context = LocalContext.current
    ContentCard(
        title = if (fixes.totalPctPerDay >= 0.5) {
            stringResource(R.string.savings_title, Format.pct(fixes.totalPctPerDay))
        } else {
            pluralStringResource(R.plurals.savings_title_small, fixes.fixes.size, fixes.fixes.size)
        },
        subtitle = fixes.totalExtraMillis?.takeIf { it >= 10 * 60_000 }
            ?.let { stringResource(R.string.savings_extra, Format.duration(context, it)) },
        action = stringResource(R.string.action_see_all),
        onAction = onOpen,
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.clickable(onClick = onOpen),
    ) {
        fixes.fixes.take(3).forEach { fix ->
            Column {
                Text(FixText.title(context, fix.kind, fix.label), style = MaterialTheme.typography.bodyLarge)
                Text(
                    FixText.saving(context, fix.saving, s.profile),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

@Composable
private fun HistoryCard(s: Snapshot) {
    val report = s.shown
    val labels = remember(s.installed) { s.installed.associate { it.packageName to it.label } }
    ContentCard(title = stringResource(R.string.history_title), subtitle = report.range.label()) {
        if (s.samples.count { it.at >= report.start } < MIN_SAMPLES_FOR_CHART) {
            EmptyStateNotice(
                title = stringResource(R.string.history_empty_title),
                body = stringResource(R.string.history_empty_body),
                icon = Icons.Rounded.Timeline,
            )
        } else {
            HistoryChart(
                samples = s.samples,
                timeline = report.timeline,
                start = report.start,
                end = report.end,
                label = { labels[it] ?: it },
            )
        }
    }
}

/** "Where it went": by hardware part in Detailed mode, by screen on and off otherwise. */
@Composable
private fun WhereCard(report: RangeReport, offerDetailed: Boolean, onOpenDetailed: () -> Unit) {
    val context = LocalContext.current
    val colors = chartColors
    val segments = when {
        report.sinceCharge -> partSegments(report, colors)
        report.drain != null && report.drain.totalPct > 0 -> {
            val d = report.drain
            listOf(
                Segment(
                    stringResource(R.string.where_screen_on), d.onPct, colors.series[0], Format.pct(d.onPct),
                    stringResource(R.string.where_for, Format.duration(context, d.onMillis)),
                ),
                Segment(
                    stringResource(R.string.where_screen_off), d.offPct, colors.series[1], Format.pct(d.offPct),
                    stringResource(R.string.where_for, Format.duration(context, d.offMillis)),
                ),
            )
        }
        else -> emptyList()
    }
    ContentCard(
        title = stringResource(R.string.where_title),
        subtitle = stringResource(if (report.sinceCharge) R.string.where_subtitle_parts else R.string.where_subtitle_screen),
        action = if (offerDetailed) stringResource(R.string.where_more) else null,
        onAction = onOpenDetailed,
    ) {
        if (segments.isEmpty()) {
            Text(
                stringResource(R.string.where_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            SegmentedBar(segments)
            SegmentRows(segments)
        }
    }
}

@Composable
private fun partSegments(report: RangeReport, colors: ChartColors): List<Segment> {
    val stats = report.detailed ?: return emptyList()
    val parts = stats.components
    fun sum(vararg keys: String) = keys.sumOf { parts[it] ?: 0.0 }
    val known = listOf(
        stringResource(R.string.part_screen) to sum("scrn", "ambi"),
        stringResource(R.string.part_mobile) to sum("cell", "phone"),
        stringResource(R.string.part_wifi) to sum("wifi"),
        stringResource(R.string.part_location) to sum("gnss", "sensors"),
        stringResource(R.string.part_bluetooth) to sum("blue"),
        stringResource(R.string.part_processor) to sum("cpu", "memory"),
    )
    val rest = (parts.values.sum() - known.sumOf { it.second }).coerceAtLeast(0.0)
    // Each part keeps its color whatever its size, and whichever others are shown.
    val segments = known.mapIndexed { i, (label, mah) ->
        val pct = ReportBuilder.pctOf(mah, stats)
        Segment(label, mah, colors.series[i], Format.pct(pct))
    } + Segment(stringResource(R.string.part_other), rest, colors.other, Format.pct(ReportBuilder.pctOf(rest, stats)))
    return segments.filter { it.value > 0 }
}

@Composable
private fun TopAppsCard(report: RangeReport, onOpenApps: () -> Unit, onOpenApp: (String) -> Unit) {
    val top = remember(report) { report.apps.sortedFor(AppSort.BATTERY, report.days).take(5) }
    if (top.isEmpty()) return
    val max = top.maxOf { AppSort.BATTERY.value(it, report.days) }
    ContentCard(
        title = stringResource(R.string.top_apps_title),
        subtitle = stringResource(if (report.sinceCharge) R.string.top_apps_measured else R.string.top_apps_estimated),
        action = stringResource(R.string.action_see_all),
        onAction = onOpenApps,
    ) {
        top.forEach { app ->
            AppRow(app = app, sort = AppSort.BATTERY, max = max, days = report.days, onClick = { onOpenApp(app.packageName) })
        }
    }
}

/**
 * The switches people worry about most. Being on costs little; which apps use them is what
 * matters, so each row says that and leads there.
 */
@Composable
private fun AlwaysOnCard(s: Snapshot, onOpenApps: () -> Unit) {
    val context = LocalContext.current
    val always = s.base.apps.count { it.locationAlways && !it.system }
    val background = s.base.apps.filter { it.launchable && it.data.mobileBackground > AppReport.MB }
    val mobile = background.sumOf { it.data.mobileBackground }
    val scanners = s.base.apps.count { (it.detail?.bleScanBackgroundMillis ?: 0) > 10 * 60_000 }
    ContentCard(title = stringResource(R.string.always_title), subtitle = stringResource(R.string.always_subtitle)) {
        AlwaysOnRow(
            icon = Icons.Rounded.LocationOn,
            title = stringResource(R.string.always_location, onOff(s.device.location)),
            body = if (always > 0) {
                pluralStringResource(R.plurals.always_location_apps, always, always)
            } else {
                stringResource(R.string.always_location_none)
            },
            onClick = onOpenApps,
        )
        AlwaysOnRow(
            icon = Icons.Rounded.Bluetooth,
            title = stringResource(R.string.always_bluetooth, onOff(s.device.bluetooth)),
            body = when {
                s.detailed == null -> stringResource(R.string.always_bluetooth_unknown)
                s.detailed?.enough != true -> stringResource(R.string.always_bluetooth_early)
                scanners > 0 -> pluralStringResource(R.plurals.always_bluetooth_apps, scanners, scanners)
                else -> stringResource(R.string.always_bluetooth_none)
            },
            onClick = { Access.openBluetooth(context) },
        )
        AlwaysOnRow(
            icon = Icons.Rounded.SignalCellularAlt,
            title = stringResource(R.string.always_mobile, onOff(s.device.mobileData)),
            body = if (s.hasAccess) {
                pluralStringResource(
                    R.plurals.always_mobile_apps,
                    background.size,
                    Format.bytes((mobile / s.base.days).toLong()),
                    background.size,
                )
            } else {
                stringResource(R.string.always_mobile_unknown)
            },
            onClick = onOpenApps,
        )
    }
}

@Composable
private fun onOff(on: Boolean?): String = stringResource(
    when (on) {
        true -> R.string.state_on
        false -> R.string.state_off
        null -> R.string.state_unknown
    },
)

@Composable
private fun AlwaysOnRow(icon: ImageVector, title: String, body: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon)
        Column(modifier = Modifier.padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
