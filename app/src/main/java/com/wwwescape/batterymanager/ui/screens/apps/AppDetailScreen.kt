package com.wwwescape.batterymanager.ui.screens.apps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wwwescape.batterymanager.R
import com.wwwescape.batterymanager.data.report.AppReport
import com.wwwescape.batterymanager.data.report.RangeReport
import com.wwwescape.batterymanager.ui.MainViewModel
import com.wwwescape.batterymanager.ui.components.AppIcon
import com.wwwescape.batterymanager.ui.components.ContentCard
import com.wwwescape.batterymanager.ui.components.EmptyStateNotice
import com.wwwescape.batterymanager.ui.components.FactRow
import com.wwwescape.batterymanager.ui.components.NavigationRow
import com.wwwescape.batterymanager.ui.components.RangeChips
import com.wwwescape.batterymanager.ui.components.ReadableWidth
import com.wwwescape.batterymanager.ui.components.RowDivider
import com.wwwescape.batterymanager.ui.components.SectionLabel
import com.wwwescape.batterymanager.ui.components.SettingsGroupCard
import com.wwwescape.batterymanager.ui.components.ToggleRow
import com.wwwescape.batterymanager.ui.components.label
import com.wwwescape.batterymanager.ui.screens.fixes.FixCard
import com.wwwescape.batterymanager.util.Access
import com.wwwescape.batterymanager.util.Format

/** One app: what it used, why, and what to do about it. */
@Composable
fun AppDetailScreen(
    packageName: String,
    viewModel: MainViewModel,
    onOpenApps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val s = snapshot ?: return
    val app = s.shown.apps.find { it.packageName == packageName } ?: s.base.apps.find { it.packageName == packageName }
    val needed = packageName in settings.fixes.needed
    val fixes = remember(s, needed) {
        viewModel.fixesFor(packageName, s).filter { !needed || !it.kind.screenOff }
    }

    ReadableWidth(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (app == null) {
                EmptyStateNotice(
                    title = stringResource(R.string.app_gone_title),
                    body = stringResource(R.string.app_gone_body),
                    icon = Icons.Rounded.Info,
                )
                return@Column
            }
            Header(app, s.shown)
            RangeChips(s.shown.range, s.detailed != null, viewModel::setRange)
            FactsCard(app, s.shown)

            SectionLabel(stringResource(R.string.app_section_fixes))
            if (fixes.isEmpty()) {
                EmptyStateNotice(
                    title = stringResource(if (needed) R.string.app_needed_title else R.string.app_fine_title),
                    body = stringResource(if (needed) R.string.app_needed_body else R.string.app_fine_body),
                    icon = Icons.Rounded.CheckCircle,
                )
            }
            fixes.forEach { fix ->
                FixCard(fix = fix, profile = s.profile, viewModel = viewModel, onOpenApps = onOpenApps, showApp = false)
            }

            SettingsGroupCard {
                ToggleRow(
                    icon = Icons.Rounded.PushPin,
                    title = stringResource(R.string.app_needed),
                    subtitle = stringResource(R.string.app_needed_subtitle),
                    checked = needed,
                    onCheckedChange = { viewModel.setNeeded(packageName, it) },
                )
                RowDivider()
                OpenRow(Icons.Rounded.BatteryStd, R.string.app_open_battery) { Access.openAppBattery(context, packageName) }
                RowDivider()
                OpenRow(Icons.Rounded.DataUsage, R.string.app_open_data) { Access.openAppData(context, packageName) }
                RowDivider()
                OpenRow(Icons.Rounded.Info, R.string.app_open_info) { Access.openAppInfo(context, packageName) }
            }
        }
    }
}

@Composable
private fun OpenRow(icon: ImageVector, title: Int, onClick: () -> Unit) {
    NavigationRow(
        icon = icon,
        title = stringResource(title),
        subtitle = null,
        onClick = onClick,
        trailingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
    )
}

@Composable
private fun Header(app: AppReport, report: RangeReport) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(app.packageName, size = 64.dp)
        Column(modifier = Modifier.weight(1f).padding(start = 16.dp)) {
            Text(app.label, style = MaterialTheme.typography.titleLarge)
            Text(
                verdict(app, report),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** One plain sentence: is this app a problem, and which kind? */
@Composable
private fun verdict(app: AppReport, report: RangeReport): String {
    val background = app.backgroundScore(report.days)
    val perDay = (app.batteryPct ?: 0.0) / report.days.coerceAtLeast(0.25)
    return stringResource(
        when {
            background >= 1.5 && app.foregroundMillis < 5 * 60_000 -> R.string.verdict_hidden
            background >= 1.5 -> R.string.verdict_background
            perDay >= 10 -> R.string.verdict_use
            background >= 0.4 -> R.string.verdict_some
            else -> R.string.verdict_light
        },
    )
}

@Composable
private fun FactsCard(app: AppReport, report: RangeReport) {
    val context = LocalContext.current
    ContentCard(title = stringResource(R.string.facts_title), subtitle = report.range.label()) {
        app.batteryPct?.let {
            FactRow(
                stringResource(R.string.fact_battery),
                Format.pct(it),
                stringResource(if (report.sinceCharge) R.string.fact_battery_measured else R.string.fact_battery_estimated),
            )
        }
        FactRow(stringResource(R.string.fact_front), Format.duration(context, app.foregroundMillis))
        FactRow(
            stringResource(R.string.fact_service),
            Format.duration(context, app.serviceMillis),
            stringResource(R.string.fact_service_note),
        )
        FactRow(
            stringResource(R.string.fact_data_background),
            Format.bytes(app.data.background),
            stringResource(
                R.string.fact_data_note,
                Format.bytes(app.data.mobileBackground),
                Format.bytes(app.data.wifiBackground),
                Format.bytes(app.data.total),
            ),
        )
        FactRow(
            stringResource(R.string.fact_location),
            stringResource(if (app.locationAlways) R.string.fact_location_always else R.string.fact_location_not),
        )
        FactRow(
            stringResource(R.string.fact_restriction),
            stringResource(if (app.unrestricted) R.string.fact_unrestricted else R.string.fact_managed),
        )
        app.lastUsed?.let { FactRow(stringResource(R.string.fact_last_used), ago(it, report.end)) }
    }
    val detail = app.detail ?: return
    ContentCard(title = stringResource(R.string.detail_title), subtitle = stringResource(R.string.detail_subtitle)) {
        FactRow(
            stringResource(R.string.detail_awake),
            Format.duration(context, detail.backgroundWakeMillis),
            detail.topWakeLock?.let { stringResource(R.string.detail_awake_note, it) },
        )
        FactRow(stringResource(R.string.detail_wakeups), detail.wakeups.toString())
        FactRow(stringResource(R.string.detail_gps), Format.duration(context, detail.gpsMillis),
            stringResource(R.string.detail_of_background, Format.duration(context, detail.gpsBackgroundMillis)))
        FactRow(stringResource(R.string.detail_ble), Format.duration(context, detail.bleScanMillis),
            stringResource(R.string.detail_of_background, Format.duration(context, detail.bleScanBackgroundMillis)))
        FactRow(stringResource(R.string.detail_radio), Format.duration(context, detail.mobileRadioMillis))
        FactRow(stringResource(R.string.detail_cpu), Format.duration(context, detail.cpuMillis))
    }
}

@Composable
private fun ago(at: Long, now: Long): String {
    val context = LocalContext.current
    return if (now - at < 60 * 60_000) stringResource(R.string.ago_now) else stringResource(R.string.ago, Format.duration(context, now - at))
}
