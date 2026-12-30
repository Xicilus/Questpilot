package com.xicilus.questmate.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.xicilus.questmate.DesktopViewModel
import com.xicilus.questmate.data.RunInterval
import kotlin.math.roundToInt

/** Styled dialog for choosing how often automatic runs happen. */
@Composable
fun IntervalDialog(current: Int, onSave: (Int) -> Unit, onCancel: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    val options = RunInterval.OPTIONS
    var index by remember { mutableStateOf(options.indexOf(current).coerceAtLeast(0).toFloat()) }
    val hours = options[index.roundToInt().coerceIn(0, options.lastIndex)]

    AlertDialog(
        onDismissRequest = onCancel,
        shape = RoundedCornerShape(24.dp),
        containerColor = cs.surfaceContainerHigh,
        titleContentColor = cs.onSurface,
        textContentColor = cs.onSurfaceVariant,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(AppIcons.Clock, BrandPurple, size = 38.dp, shapeRadius = 12.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        "Run every…",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface
                    )
                    Text(
                        "Choose how often quests are checked",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        RunInterval.label(hours),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface
                    )
                    if (hours == RunInterval.RECOMMENDED) {
                        Pill("RECOMMENDED", extra.success)
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (GLASS_PILL) QuestSlider(
                    index.roundToInt(),
                    { index = it.toFloat() },
                    0..options.lastIndex,
                    Modifier.fillMaxWidth()
                ) else Slider(
                    value = index,
                    onValueChange = { index = it.roundToInt().toFloat() },
                    valueRange = 0f..options.lastIndex.toFloat(),
                    steps = options.size - 2,
                    colors = SliderDefaults.colors(
                        thumbColor = BrandPurple,
                        activeTrackColor = BrandPurple,
                        inactiveTrackColor = cs.surfaceVariant,
                        activeTickColor = Color.Transparent,
                        inactiveTickColor = cs.onSurfaceVariant.copy(alpha = 0.45f)
                    )
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    options.forEach { h ->
                        Text(
                            RunInterval.short(h),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (h == RunInterval.RECOMMENDED) FontWeight.Bold else FontWeight.Normal,
                            color = if (h == hours) BrandPurple else cs.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    "3 days is recommended: quests last about a week, so this catches each one without checking more than needed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            GradientButton(
                text = "Save",
                onClick = { onSave(hours) },
                height = 40.dp,
                contentPadding = PaddingValues(horizontal = 22.dp),
                shape = RoundedCornerShape(12.dp)
            )
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (hours != RunInterval.RECOMMENDED) {
                    TextButton(onClick = { index = options.indexOf(RunInterval.RECOMMENDED).toFloat() }) {
                        Text("Use recommended", color = BrandPurple, fontWeight = FontWeight.Medium)
                    }
                }
                TextButton(onClick = onCancel) {
                    Text("Cancel", color = cs.onSurfaceVariant)
                }
            }
        }
    )
}

/** Styled dialog for adding, replacing or removing the Discord webhook. */
@Composable
fun WebhookDialog(vm: DesktopViewModel, hasWebhook: Boolean, onClose: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    var url by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        shape = RoundedCornerShape(24.dp),
        containerColor = cs.surfaceContainerHigh,
        titleContentColor = cs.onSurface,
        textContentColor = cs.onSurfaceVariant,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(AppIcons.Message, extra.violet, size = 38.dp, shapeRadius = 12.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        "Discord webhook",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface
                    )
                    Text(
                        if (hasWebhook) "Replace or remove the saved webhook" else "Post finished quests to a channel",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    "Server Settings → Integrations → Webhooks. The URL is stored encrypted and is never shown again.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        error = null
                    },
                    singleLine = true,
                    label = { Text(if (hasWebhook) "New webhook URL" else "Webhook URL") },
                    visualTransformation = PasswordVisualTransformation(),
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    shape = PillShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandPurple,
                        focusedLabelColor = BrandPurple,
                        cursorColor = BrandPurple,
                        unfocusedBorderColor = cs.outlineVariant,
                        focusedContainerColor = cs.surfaceContainerLow,
                        unfocusedContainerColor = cs.surfaceContainerLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            GradientButton(
                text = if (busy) "Testing…" else "Save",
                onClick = {
                    busy = true
                    vm.saveWebhook(url) { problem ->
                        busy = false
                        if (problem == null) onClose() else error = problem
                    }
                },
                enabled = url.isNotBlank() && !busy,
                height = 40.dp,
                contentPadding = PaddingValues(horizontal = 22.dp),
                shape = RoundedCornerShape(12.dp)
            )
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (hasWebhook) {
                    TextButton(
                        onClick = {
                            vm.removeWebhook()
                            onClose()
                        },
                        enabled = !busy
                    ) {
                        Text("Remove", color = cs.error, fontWeight = FontWeight.Medium)
                    }
                }
                TextButton(onClick = onClose, enabled = !busy) {
                    Text("Cancel", color = cs.onSurfaceVariant)
                }
            }
        }
    )
}
