package com.wwwescape.batterymanager.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.wwwescape.batterymanager.R
import com.wwwescape.batterymanager.ui.components.tvFocusable

private val FAQ = listOf(
    R.string.faq_q_accuracy to R.string.faq_a_accuracy,
    R.string.faq_q_switches to R.string.faq_a_switches,
    R.string.faq_q_measure to R.string.faq_a_measure,
    R.string.faq_q_limits to R.string.faq_a_limits,
    R.string.faq_q_detailed to R.string.faq_a_detailed,
    R.string.faq_q_cost to R.string.faq_a_cost,
    R.string.faq_q_health to R.string.faq_a_health,
    R.string.faq_q_boosters to R.string.faq_a_boosters,
)

/** Straight answers on where the numbers come from, and their limits. */
@Composable
fun FaqDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.setting_faq)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                FAQ.forEach { (q, a) ->
                    // Each answer takes focus, so a keyboard can scroll through them all.
                    Column(modifier = Modifier.tvFocusable(MaterialTheme.shapes.small)) {
                        Text(stringResource(q), style = MaterialTheme.typography.titleSmall)
                        Text(
                            stringResource(a),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } },
    )
}
