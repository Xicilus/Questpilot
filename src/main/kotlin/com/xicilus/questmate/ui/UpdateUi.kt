package com.xicilus.questmate.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xicilus.questmate.core.UpdateInfo
import com.xicilus.questmate.core.UpdateState

/** Status line and button for the Settings "Updates" card. */
@Composable
fun UpdateControls(state: UpdateState, onCheck: () -> Unit, onUpdate: (UpdateInfo) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val line = when (state) {
        is UpdateState.UpToDate -> "Up to date"
        is UpdateState.Available -> "Version ${state.info.version} available"
        is UpdateState.Error -> state.message
        else -> null
    }
    if (line != null) {
        Text(
            line,
            style = MaterialTheme.typography.bodyMedium,
            color = if (state is UpdateState.Error) cs.error else cs.onSurfaceVariant
        )
        VSpace(8)
    }
    if (state is UpdateState.Available) {
        Button(
            onClick = { onUpdate(state.info) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(14.dp)
        ) { Text("Download", fontWeight = FontWeight.SemiBold) }
    } else {
        OutlinedButton(
            onClick = onCheck,
            enabled = state !is UpdateState.Checking,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(if (state is UpdateState.Checking) "Checking…" else "Check for updates")
        }
    }
}

/** Slim banner on the Home screen, shown only when an update is waiting. */
@Composable
fun UpdateBanner(state: UpdateState, onUpdate: (UpdateInfo) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val info = (state as? UpdateState.Available)?.info ?: return
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(cs.secondaryContainer)
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(Modifier.weight(1f)) {
            Text("Update ${info.version}", fontWeight = FontWeight.SemiBold, color = cs.onSecondaryContainer)
            Text("A new version is available", style = MaterialTheme.typography.bodySmall, color = cs.onSecondaryContainer)
        }
        Button(onClick = { onUpdate(info) }, shape = RoundedCornerShape(14.dp)) { Text("Get it") }
    }
}
