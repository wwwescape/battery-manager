package com.wwwescape.batterymanager.ui.screens.apps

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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wwwescape.batterymanager.R
import com.wwwescape.batterymanager.data.report.AppReport
import com.wwwescape.batterymanager.ui.MainViewModel
import com.wwwescape.batterymanager.ui.components.AppIcon
import com.wwwescape.batterymanager.ui.components.ChipRow
import com.wwwescape.batterymanager.ui.components.EmptyStateNotice
import com.wwwescape.batterymanager.ui.components.PermissionCard
import com.wwwescape.batterymanager.ui.components.RangeChips
import com.wwwescape.batterymanager.ui.components.ShareBar
import com.wwwescape.batterymanager.ui.theme.chartColors
import com.wwwescape.batterymanager.util.Access
import com.wwwescape.batterymanager.util.Format

/** What the list is ordered by. Each order only lists the apps it says something about. */
enum class AppSort {
    BATTERY,
    BACKGROUND,
    DATA,
    LOCATION,
    ;

    fun value(app: AppReport, days: Double): Double = when (this) {
        // Before there's any battery history, time in front is the best stand-in.
        BATTERY -> app.batteryPct ?: (app.foregroundMillis / AppReport.HOUR / 1_000)
        BACKGROUND -> app.backgroundScore(days)
        DATA -> app.data.total.toDouble()
        LOCATION -> if (app.locationAlways) 1.0 + (app.detail?.gpsBackgroundMillis ?: 0) / AppReport.HOUR else 0.0
    }
}

fun List<AppReport>.sortedFor(sort: AppSort, days: Double): List<AppReport> =
    map { it to sort.value(it, days) }
        .filter { it.second > 0 }
        .sortedByDescending { it.second }
        .map { it.first }

@Composable
fun AppsScreen(viewModel: MainViewModel, onOpenApp: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val s = snapshot ?: return
    var sort by rememberSaveable { mutableStateOf(AppSort.BATTERY) }
    val report = s.shown
    val apps = remember(report, sort) { report.apps.sortedFor(sort, report.days) }
    val max = remember(apps) { apps.maxOfOrNull { sort.value(it, report.days) } ?: 1.0 }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "range") { RangeChips(report.range, s.detailed != null, viewModel::setRange) }
            item(key = "sort") { ChipRow(AppSort.entries, sort, { it.label() }, { sort = it }) }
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
            item(key = "note") {
                Text(
                    text = stringResource(
                        when (sort) {
                            AppSort.BATTERY -> if (report.sinceCharge) R.string.sort_note_measured else R.string.sort_note_estimated
                            AppSort.BACKGROUND -> R.string.sort_note_background
                            AppSort.DATA -> R.string.sort_note_data
                            AppSort.LOCATION -> R.string.sort_note_location
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            if (apps.isEmpty()) {
                item(key = "empty") {
                    EmptyStateNotice(
                        title = stringResource(R.string.apps_empty_title),
                        body = stringResource(R.string.apps_empty_body),
                        icon = Icons.Rounded.CheckCircle,
                    )
                }
            }
            items(apps, key = { it.packageName }) { app ->
                AppRow(
                    app = app,
                    sort = sort,
                    max = max,
                    days = report.days,
                    needed = app.packageName in settings.fixes.needed,
                    onClick = { onOpenApp(app.packageName) },
                )
            }
        }
    }
}

@Composable
private fun AppSort.label(): String = stringResource(
    when (this) {
        AppSort.BATTERY -> R.string.sort_battery
        AppSort.BACKGROUND -> R.string.sort_background
        AppSort.DATA -> R.string.sort_data
        AppSort.LOCATION -> R.string.sort_location
    },
)

/** Icon, name, the value being compared with a bar, and one line on why it's there. */
@Composable
fun AppRow(
    app: AppReport,
    sort: AppSort,
    max: Double,
    days: Double,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    needed: Boolean = false,
) {
    val context = LocalContext.current
    val value = when (sort) {
        AppSort.BATTERY -> app.batteryPct?.let(Format::pct) ?: Format.duration(context, app.foregroundMillis)
        AppSort.BACKGROUND -> stringResource(
            when {
                app.backgroundScore(days) >= 1.5 -> R.string.level_high
                app.backgroundScore(days) >= 0.4 -> R.string.level_medium
                else -> R.string.level_low
            },
        )
        AppSort.DATA -> Format.bytes(app.data.total)
        AppSort.LOCATION -> app.detail?.gpsBackgroundMillis?.takeIf { it > 0 }?.let { Format.duration(context, it) }
            ?: stringResource(R.string.location_always_short)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app.packageName)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    app.label,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                Text(value, style = MaterialTheme.typography.titleMedium)
            }
            ShareBar(fraction = (sort.value(app, days) / max).toFloat(), color = chartColors.series[0])
            val reasons = reasons(app, needed)
            if (reasons.isNotEmpty()) {
                Text(
                    reasons,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The facts behind the number, the most telling first. */
@Composable
private fun reasons(app: AppReport, needed: Boolean): String {
    val context = LocalContext.current
    return listOfNotNull(
        if (needed) stringResource(R.string.reason_needed) else null,
        app.foregroundMillis.takeIf { it >= 60_000 }?.let { stringResource(R.string.reason_front, Format.duration(context, it)) },
        app.serviceMillis.takeIf { it >= 30 * 60_000 }?.let { stringResource(R.string.reason_service, Format.duration(context, it)) },
        app.data.background.takeIf { it >= 5 * AppReport.MB }?.let { stringResource(R.string.reason_data, Format.bytes(it)) },
        if (app.locationAlways) stringResource(R.string.reason_location) else null,
        if (app.unrestricted && !app.system) stringResource(R.string.reason_unrestricted) else null,
    ).take(3).joinToString(" · ")
}
