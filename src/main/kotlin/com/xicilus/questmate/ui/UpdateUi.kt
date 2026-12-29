package com.xicilus.questmate.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xicilus.questmate.core.UpdateInfo
import com.xicilus.questmate.core.UpdateState

/** Status line and button for the Settings "Updates" card and the sidebar update dialog. */
@Composable
fun UpdateControls(state: UpdateState, onCheck: () -> Unit, onUpdate: (UpdateInfo) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    val line = when (state) {
        is UpdateState.UpToDate -> "Up to date"
        is UpdateState.Available -> "Version ${state.info.version} available"
        is UpdateState.Error -> state.message
        else -> null
    }
    val statusColor = when (state) {
        is UpdateState.Error -> cs.error
        is UpdateState.Available -> BrandPurple
        is UpdateState.UpToDate -> extra.success
        else -> cs.onSurfaceVariant
    }
    if (line != null) {
        Row(
            Modifier
                .fillMaxWidth()
                .liquid(PillShape)
                .clip(PillShape)
                .background(statusColor.copy(alpha = 0.10f))
                .border(1.dp, statusColor.copy(alpha = 0.20f), PillShape)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                if (state is UpdateState.Error) AppIcons.Alert else if (state is UpdateState.UpToDate) AppIcons.CheckCircle else AppIcons.Download,
                contentDescription = null,
                tint = statusColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                line,
                style = MaterialTheme.typography.bodySmall,
                color = statusColor,
                fontWeight = FontWeight.Medium
            )
        }
        Spacer(Modifier.height(10.dp))
    }
    if (state is UpdateState.Available) {
        GradientButton(
            text = "Download",
            onClick = { onUpdate(state.info) },
            modifier = Modifier.fillMaxWidth(),
            height = 46.dp,
            icon = AppIcons.Download
        )
    } else {
        SoftButton(
            text = if (state is UpdateState.Checking) "Checking…" else "Check for updates",
            onClick = onCheck,
            modifier = Modifier.fillMaxWidth(),
            enabled = state !is UpdateState.Checking,
            height = 46.dp,
            icon = AppIcons.Refresh,
            tint = BrandPurple,
            containerColor = BrandPurple.copy(alpha = 0.10f),
            borderColor = BrandPurple.copy(alpha = 0.26f)
        )
    }
}

/** Bold banner on the Home screen, shown only when an update is waiting. */
@Composable
fun UpdateBanner(state: UpdateState, onUpdate: (UpdateInfo) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val info = (state as? UpdateState.Available)?.info ?: return
    val shape = RoundedCornerShape(14.dp)
    val titleColor = cs.onSurface
    val subColor = cs.onSurfaceVariant
    val accent = BrandPurple

    Row(
        Modifier
            .fillMaxWidth()
            .liquid(shape)
            .clip(shape)
            .background(cs.surface)
            .border(1.dp, BrandPurple.copy(alpha = 0.35f), shape)
            .padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(AppIcons.Rocket, accent, size = 44.dp, shapeRadius = 14.dp, iconSize = 21.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "A new update is available! (v${info.version})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = titleColor,
                maxLines = 1
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "Get the latest features and improvements.",
                style = MaterialTheme.typography.bodySmall,
                color = subColor,
                maxLines = 1
            )
        }
        Spacer(Modifier.width(12.dp))
        GradientButton(
            text = "Update Now",
            onClick = { onUpdate(info) },
            height = 40.dp,
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 18.dp),
            fontSize = 13.sp
        )
    }
}
