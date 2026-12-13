package com.wwwescape.batterymanager.ui.screens.fixes

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wwwescape.batterymanager.R
import com.wwwescape.batterymanager.data.fixes.Fix
import com.wwwescape.batterymanager.data.fixes.FixKind
import com.wwwescape.batterymanager.data.fixes.Impact
import com.wwwescape.batterymanager.data.fixes.Profile
import com.wwwescape.batterymanager.ui.DoneFix
import com.wwwescape.batterymanager.ui.FixesState
import com.wwwescape.batterymanager.ui.MainViewModel
import com.wwwescape.batterymanager.ui.components.AppIcon
import com.wwwescape.batterymanager.ui.components.ContentCard
import com.wwwescape.batterymanager.ui.components.EmptyStateNotice
import com.wwwescape.batterymanager.ui.components.MetaPill
import com.wwwescape.batterymanager.ui.components.RowIcon
import com.wwwescape.batterymanager.ui.components.SectionLabel
import com.wwwescape.batterymanager.ui.components.Tip
import com.wwwescape.batterymanager.ui.components.TipsCard
import com.wwwescape.batterymanager.ui.theme.PillShape
import com.wwwescape.batterymanager.ui.theme.chartColors
import com.wwwescape.batterymanager.util.Access
import com.wwwescape.batterymanager.util.Format
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun FixesScreen(
    viewModel: MainViewModel,
    onOpenApp: (String) -> Unit,
    onOpenApps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val state by viewModel.fixes.collectAsStateWithLifecycle()
    val s = snapshot ?: return
    val tips = remember(context) {
        listOf(
            Tip(R.string.tip_switches_title, R.string.tip_switches_body),
            Tip(R.string.tip_recents_title, R.string.tip_recents_body),
            Tip(R.string.tip_saver_title, R.string.tip_saver_body, R.string.tip_saver_action) { Access.openBatterySaver(context) },
            Tip(R.string.tip_dark_title, R.string.tip_dark_body, R.string.tip_display_action) { Access.openDisplay(context) },
            Tip(R.string.tip_wifi_title, R.string.tip_wifi_body),
            Tip(R.string.tip_signal_title, R.string.tip_signal_body, R.string.tip_signal_action) { Access.openNetwork(context) },
            Tip(R.string.tip_boosters_title, R.string.tip_boosters_body),
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "total") { TotalCard(state) }
            if (state.fixes.isEmpty()) {
                item(key = "empty") {
                    EmptyStateNotice(
                        title = stringResource(R.string.fixes_empty_title),
                        body = stringResource(if (s.hasAccess) R.string.fixes_empty_body else R.string.fixes_empty_no_access),
                        icon = Icons.Rounded.CheckCircle,
                    )
                }
            }
            items(state.fixes, key = { it.key }) { fix ->
                FixCard(
                    fix = fix,
                    profile = s.profile,
                    viewModel = viewModel,
                    onOpenApps = onOpenApps,
                    onOpenApp = onOpenApp,
                )
            }
            if (state.done.isNotEmpty()) {
                item(key = "done-label") { SectionLabel(stringResource(R.string.section_done)) }
                item(key = "done") { DoneCard(state.done, onRemove = viewModel::removeDone) }
            }
            if (state.dismissed > 0) {
                item(key = "dismissed") {
                    TextButton(onClick = viewModel::restoreDismissed) {
                        Text(pluralStringResource(R.plurals.fixes_restore, state.dismissed, state.dismissed))
                    }
                }
            }
            item(key = "tips-label") { SectionLabel(stringResource(R.string.section_tips)) }
            item(key = "tips") { TipsCard(tips) }
        }
    }
}

@Composable
private fun TotalCard(state: FixesState) {
    val context = LocalContext.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(R.string.total_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                stringResource(R.string.total_value, Format.pct(state.totalPctPerDay)),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                state.totalExtraMillis?.takeIf { it >= 5 * 60_000 }
                    ?.let { stringResource(R.string.total_extra, Format.duration(context, it)) }
                    ?: stringResource(R.string.total_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

/** One piece of advice: the saving, the evidence, the button that does it, and what it costs. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FixCard(
    fix: Fix,
    profile: Profile,
    viewModel: MainViewModel,
    onOpenApps: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenApp: (String) -> Unit = {},
    showApp: Boolean = true,
) {
    val context = LocalContext.current
    var open by rememberSaveable(fix.key) { mutableStateOf(false) }
    val direct = viewModel.canApply(fix.kind)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showApp) {
                    if (fix.packageName != null) AppIcon(fix.packageName) else RowIcon(Icons.Rounded.PhoneAndroid)
                }
                Text(
                    FixText.title(context, fix.kind, fix.label),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = if (showApp) 14.dp else 0.dp),
                )
                ImpactPill(fix.impact)
            }
            Text(
                FixText.saving(context, fix.saving, profile),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(FixText.why(context, fix), style = MaterialTheme.typography.bodyMedium)
            if (open) {
                Explained(stringResource(R.string.fix_how_label), FixText.how(context, fix.kind))
                Explained(stringResource(R.string.fix_cost_label), FixText.tradeOff(context, fix.kind))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(
                    onClick = {
                        when {
                            direct -> viewModel.apply(fix)
                            fix.kind == FixKind.IDLE_DRAIN -> onOpenApps()
                            else -> {
                                viewModel.onFixOpened(fix)
                                FixText.open(context, fix)
                            }
                        }
                    },
                    shape = PillShape,
                ) {
                    Text(if (direct) stringResource(R.string.fix_now) else FixText.openLabel(context, fix.kind))
                }
                // Switches are noticed by themselves; the rest the user has to tell.
                if (!fix.kind.setting && fix.kind != FixKind.IDLE_DRAIN) {
                    TextButton(onClick = { viewModel.markDone(fix) }) { Text(stringResource(R.string.fix_done)) }
                }
                TextButton(onClick = { open = !open }) {
                    Text(stringResource(if (open) R.string.fix_less else R.string.fix_more))
                }
                if (open) {
                    TextButton(onClick = { viewModel.dismiss(fix) }) { Text(stringResource(R.string.fix_dismiss)) }
                }
            }
            if (fix.more > 0 && fix.packageName != null) {
                TextButton(onClick = { onOpenApp(fix.packageName) }) {
                    Text(pluralStringResource(R.plurals.fix_more_for_app, fix.more, fix.more, fix.label.orEmpty()))
                }
            }
        }
    }
}

@Composable
private fun Explained(label: String, text: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ImpactPill(impact: Impact) {
    MetaPill(
        stringResource(
            when (impact) {
                Impact.HIGH -> R.string.impact_high
                Impact.MEDIUM -> R.string.impact_medium
                Impact.LOW -> R.string.impact_low
            },
        ),
        color = if (impact == Impact.HIGH) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        textColor = if (impact == Impact.HIGH) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Did it help? Measured drain from before and after each change, not a promise. */
@Composable
private fun DoneCard(done: List<DoneFix>, onRemove: (String) -> Unit) {
    val context = LocalContext.current
    val colors = chartColors
    ContentCard {
        done.forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(FixText.title(context, item.kind, item.label), style = MaterialTheme.typography.bodyLarge)
                    val c = item.comparison
                    if (c == null) {
                        Text(
                            stringResource(R.string.done_measuring, Format.dayTime(context, item.at)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        val change = c.changePct.roundToInt()
                        Text(
                            stringResource(
                                if (c.screenOff) R.string.done_screen_off else R.string.done_screen_on,
                                Format.pct(c.before),
                                Format.pct(c.after),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            when {
                                change <= -5 -> stringResource(R.string.done_better, abs(change))
                                change >= 5 -> stringResource(R.string.done_worse, change)
                                else -> stringResource(R.string.done_same)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (change <= -5) colors.good else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = { onRemove(item.key) }) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.done_remove))
                }
            }
        }
        Text(
            stringResource(R.string.done_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
