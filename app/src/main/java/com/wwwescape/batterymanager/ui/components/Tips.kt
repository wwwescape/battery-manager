package com.wwwescape.batterymanager.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** Something worth knowing, with a page to open when there's something to do about it. */
data class Tip(val title: Int, val body: Int, val action: Int? = null, val onAction: () -> Unit = {})

/** Tips folded to their titles; one tap opens the explanation. */
@Composable
fun TipsCard(tips: List<Tip>, modifier: Modifier = Modifier) {
    SettingsGroupCard(modifier = modifier) {
        tips.forEachIndexed { index, tip ->
            if (index > 0) RowDivider()
            TipRow(tip)
        }
    }
}

@Composable
private fun TipRow(tip: Tip) {
    var open by rememberSaveable(tip.title) { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { open = !open }
            .animateContentSize()
            .padding(vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 32.dp)) {
            Text(stringResource(tip.title), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Icon(
                if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (open) {
            Text(
                stringResource(tip.body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, end = 24.dp),
            )
            if (tip.action != null) {
                TextButton(onClick = tip.onAction, modifier = Modifier.align(Alignment.End)) { Text(stringResource(tip.action)) }
            }
        }
    }
}
