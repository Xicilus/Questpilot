package com.xicilus.questmate.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xicilus.questmate.DesktopViewModel
import com.xicilus.questmate.data.QuestRecord
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private fun relativeTime(at: Long): String {
    val diff = System.currentTimeMillis() - at
    val minutes = diff / 60_000
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "${minutes}m ago"
        minutes < 60 * 24 -> "${(minutes / 60)}h ago"
        minutes < 60 * 24 * 7 -> "${(minutes / (60 * 24))}d ago"
        else -> DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
            .withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(at))
    }
}

@Composable
fun ActivityScreen(vm: DesktopViewModel) {
    val history by vm.history.collectAsState()
    val profile by vm.profile.collectAsState()
    val running by vm.running.collectAsState()
    val runs by vm.runs.collectAsState()
    val log by vm.log.collectAsState()
    var showTech by rememberSaveable { mutableStateOf(false) }
    // Records carry the account they ran for; legacy records without one show for every account.
    val visibleHistory = history.filter { it.accountId == null || it.accountId == profile?.id }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 16.dp, bottom = 24.dp)
    ) {
        item {
            Column {
                Text("Activity", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(
                    "What the app did for you",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        runs.values.forEach { run -> item(key = "live-${run.accountId}") { LiveCard(run) } }

        if (visibleHistory.isEmpty() && !running) item { EmptyState() }

        items(visibleHistory) { record -> RecordCard(record) }

        if (visibleHistory.isNotEmpty()) {
            item { TextButton(onClick = vm::clearHistory, modifier = Modifier.fillMaxWidth()) { Text("Clear history") } }
        }

        item { TechnicalCard(showTech, onToggle = { showTech = !showTech }, log = log, onClear = vm::clearLog) }
    }
}

@Composable
private fun LiveCard(run: com.xicilus.questmate.core.RunState) {
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
            HSpace(14)
            Column(Modifier.weight(1f)) {
                Text("${run.label} — quests are running", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    run.status.ifEmpty { "Working…" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        }
    }
}

@Composable
private fun EmptyState() {
    AppCard {
        Text("Nothing yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        VSpace(4)
        Text(
            "Completed quests will show up here, with the reward and when it happened.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun RecordCard(r: QuestRecord) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Default.CheckCircle, extra.success)
            HSpace(12)
            Column(Modifier.weight(1f)) {
                Text(r.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    r.reward ?: "Completed",
                    style = MaterialTheme.typography.bodyMedium,
                    color = extra.success
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(r.user, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                VSpace(4)
                Text(
                    relativeTime(r.at),
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TechnicalCard(expanded: Boolean, onToggle: () -> Unit, log: List<String>, onClear: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current

    AppCard {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onToggle),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Technical details", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("Raw log (${log.size} lines), for troubleshooting", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            Text(if (expanded) "Hide" else "Show", style = MaterialTheme.typography.labelLarge, color = cs.primary)
        }
        if (expanded) {
            VSpace(8)
            if (log.isEmpty()) {
                Text("No log yet.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            } else {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(cs.surfaceVariant)
                        .padding(12.dp)
                ) {
                    // One Text for the whole tail: hundreds of separate Texts would make this card slow to draw.
                    Text(
                        log.takeLast(400).joinToString("\n"),
                        color = cs.onSurface,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
                Row {
                    TextButton(onClick = { clipboard.setText(AnnotatedString(log.joinToString("\n"))) }) { Text("Copy log") }
                    TextButton(onClick = onClear) { Text("Clear log") }
                }
            }
        }
    }
}
