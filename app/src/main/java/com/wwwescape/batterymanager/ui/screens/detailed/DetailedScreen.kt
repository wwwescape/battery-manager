package com.wwwescape.batterymanager.ui.screens.detailed

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wwwescape.batterymanager.R
import com.wwwescape.batterymanager.data.detailed.DetailedResult
import com.wwwescape.batterymanager.data.detailed.DetailedSource
import com.wwwescape.batterymanager.data.fixes.FixApplier
import com.wwwescape.batterymanager.ui.MainViewModel
import com.wwwescape.batterymanager.ui.Snapshot
import com.wwwescape.batterymanager.ui.components.ContentCard
import com.wwwescape.batterymanager.ui.components.EmptyStateNotice
import com.wwwescape.batterymanager.ui.components.ReadableWidth
import com.wwwescape.batterymanager.ui.theme.PillShape
import com.wwwescape.batterymanager.util.Format

private val Steps = listOf(
    R.string.detailed_step_1,
    R.string.detailed_step_2,
    R.string.detailed_step_3,
    R.string.detailed_step_4,
)

/** What Detailed mode adds, and the commands that allow it. */
@Composable
fun DetailedScreen(viewModel: MainViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val loading by viewModel.loading.collectAsStateWithLifecycle()
    val commands = remember(context) { DetailedSource.grantCommands(context.packageName).joinToString("\n") }
    // Read again with each snapshot, so "Check again" also notices the optional last command.
    val oneTap = remember(snapshot) { FixApplier.canWriteSecure(context) }
    val status = snapshot?.let { statusOf(it, oneTap) }
    var checked by remember { mutableStateOf(false) }

    ReadableWidth(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            status?.let { EmptyStateNotice(title = it.title, body = it.body, icon = it.icon) }
            ContentCard(title = stringResource(R.string.detailed_what_title)) {
                Text(stringResource(R.string.detailed_what_body), style = MaterialTheme.typography.bodyMedium)
            }
            ContentCard(title = stringResource(R.string.detailed_steps_title)) {
                Steps.forEachIndexed { index, step ->
                    Row {
                        Text(
                            "${index + 1}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = 14.dp),
                        )
                        Text(stringResource(step), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                ) {
                    SelectionContainer {
                        Text(
                            commands,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
                Row(modifier = Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { share(context, commands) }) { Text(stringResource(R.string.action_share)) }
                    FilledTonalButton(onClick = { copy(context, commands) }, shape = PillShape) {
                        Text(stringResource(R.string.action_copy))
                    }
                }
                FilledTonalButton(
                    onClick = {
                        checked = true
                        viewModel.refresh()
                    },
                    enabled = !loading,
                    shape = PillShape,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(if (loading) R.string.detailed_checking else R.string.detailed_check))
                }
                // The card at the top is out of sight from here.
                if (checked && !loading && status != null) {
                    Text(status.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        status.body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            ContentCard(title = stringResource(R.string.detailed_safe_title)) {
                Text(stringResource(R.string.detailed_safe_body), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private class Status(val title: String, val body: String, val icon: ImageVector)

@Composable
private fun statusOf(snapshot: Snapshot, oneTap: Boolean): Status = when (val result = snapshot.detailedResult) {
    DetailedResult.Off -> Status(
        stringResource(R.string.detailed_off_title),
        stringResource(R.string.detailed_off_body),
        Icons.Rounded.Info,
    )
    is DetailedResult.Failed -> Status(
        stringResource(R.string.detailed_unreadable_title),
        when {
            !snapshot.hasAccess -> stringResource(R.string.detailed_needs_usage)
            result.message.isBlank() -> stringResource(R.string.detailed_unreadable_body)
            else -> stringResource(R.string.detailed_unreadable_message, result.message)
        },
        Icons.Rounded.Info,
    )
    is DetailedResult.Ready -> if (result.stats.enough) {
        Status(
            stringResource(R.string.detailed_on_title),
            stringResource(if (oneTap) R.string.detailed_on_body_fixes else R.string.detailed_on_body),
            Icons.Rounded.CheckCircle,
        )
    } else {
        Status(
            stringResource(R.string.detailed_on_title),
            stringResource(R.string.detailed_early_body, Format.duration(LocalContext.current, result.stats.onBatteryMillis)),
            Icons.Rounded.CheckCircle,
        )
    }
}

private fun copy(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("adb", text))
}

private fun share(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, null))
}
