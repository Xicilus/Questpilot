package com.xicilus.questmate.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xicilus.questmate.DesktopViewModel
import com.xicilus.questmate.data.QuestRecord

@Composable
fun ActivityScreen(vm: DesktopViewModel) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    val history by vm.history.collectAsState()
    val running by vm.running.collectAsState()
    val status by vm.status.collectAsState()
    val log by vm.log.collectAsState()
    var showTech by rememberSaveable { mutableStateOf(false) }
    val orbs = remember(history) { history.sumOf { parseOrbs(it.reward) } }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val hPad = if (maxWidth < 760.dp) 20.dp else 28.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = hPad),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(top = 26.dp, bottom = 28.dp)
        ) {
            item {
                PageHeader(
                    title = "Activity",
                    subtitle = "Everything QuestPilot has done for you.",
                    trailing = if (history.isNotEmpty()) {
                        {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Pill("${history.size} quests", BrandPurple, icon = AppIcons.CheckCircle)
                                if (orbs > 0) Pill("$orbs Orbs", extra.gold, icon = AppIcons.Orb)
                            }
                        }
                    } else null
                )
            }

            if (running) item { LiveCard(status) }

            if (history.isEmpty() && !running) item { EmptyState() }

            if (history.isNotEmpty()) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Recent Activity",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        SoftButton(
                            text = "Clear history",
                            onClick = vm::clearHistory,
                            icon = AppIcons.Trash,
                            height = 34.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            fontSize = 12.sp,
                            tint = cs.onSurfaceVariant,
                            containerColor = Color.Transparent,
                            borderColor = cs.outlineVariant
                        )
                    }
                }
                items(history) { record -> RecordCard(record) }
            }

            item {
                TechnicalCard(
                    expanded = showTech,
                    onToggle = { showTech = !showTech },
                    log = log,
                    onClear = vm::clearLog
                )
            }
        }
    }
}

@Composable
private fun LiveCard(status: String) {
    val cs = MaterialTheme.colorScheme
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        padding = 18.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(42.dp)
                    .liquid(PillShape)
                    .clip(PillShape)
                    .background(cs.surfaceVariant.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.4.dp,
                    color = BrandPurple,
                    trackColor = cs.outlineVariant
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Quests are running",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    status.ifEmpty { "Working…" },
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(10.dp))
            Pill("LIVE", LocalExtra.current.success, icon = AppIcons.Bolt)
        }
    }
}

@Composable
private fun EmptyState() {
    val cs = MaterialTheme.colorScheme
    AppCard(Modifier.fillMaxWidth(), padding = 30.dp) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            IconBadge(AppIcons.Activity, BrandPurple, size = 58.dp, shapeRadius = 19.dp, iconSize = 27.dp)
            Spacer(Modifier.height(14.dp))
            Text(
                "Nothing here yet",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Completed quests will show up here, with the reward and when it happened.",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 420.dp)
            )
        }
    }
}

@Composable
private fun RecordCard(r: QuestRecord) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    AppCard(Modifier.fillMaxWidth(), padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(AppIcons.CheckCircle, extra.success, size = 44.dp, iconSize = 21.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    r.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    r.reward ?: "Completed",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = extra.success,
                    maxLines = 1
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AccountAvatar(r.user.ifBlank { "?" }, size = 22.dp, highlighted = false)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        r.user.ifBlank { "Unknown" },
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 150.dp)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    relativeTime(r.at),
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant.copy(alpha = 0.85f),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun TechnicalCard(expanded: Boolean, onToggle: () -> Unit, log: List<String>, onClear: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    val clipboard = LocalClipboardManager.current
    val consoleBg = if (extra.isDark) Color(0xFF0B0C0F) else cs.surfaceVariant
    val consoleFg = cs.onSurfaceVariant

    AppCard(Modifier.fillMaxWidth(), padding = 16.dp) {
        Row(
            Modifier
                .fillMaxWidth()
                .liquid(PillShape)
                .clip(PillShape)
                .clickable(onClick = onToggle)
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBadge(AppIcons.Terminal, extra.violet, size = 38.dp, shapeRadius = 12.dp, iconSize = 18.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Technical details",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface
                )
                Text(
                    "Raw log (${log.size} lines), for troubleshooting",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Pill(
                text = if (expanded) "Hide" else "Show",
                color = BrandPurple,
                icon = if (expanded) AppIcons.ChevronDown else AppIcons.ChevronRight
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(180)) + expandVertically(tween(220)),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(180))
        ) {
            Column(Modifier.padding(top = 14.dp)) {
                if (log.isEmpty()) {
                    Text(
                        "No log yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                } else {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(consoleBg)
                            .border(1.dp, cs.outlineVariant, RoundedCornerShape(14.dp))
                            .padding(14.dp)
                    ) {
                        // One Text for the whole tail: hundreds of separate Texts would make this card slow to draw.
                        Text(
                            log.takeLast(400).joinToString("\n"),
                            color = consoleFg,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SoftButton(
                            text = "Copy log",
                            onClick = { clipboard.setText(AnnotatedString(log.joinToString("\n"))) },
                            icon = AppIcons.Copy,
                            height = 36.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            fontSize = 12.sp,
                            tint = BrandPurple,
                            containerColor = BrandPurple.copy(alpha = 0.10f),
                            borderColor = BrandPurple.copy(alpha = 0.24f)
                        )
                        SoftButton(
                            text = "Clear log",
                            onClick = onClear,
                            icon = AppIcons.Trash,
                            height = 36.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            fontSize = 12.sp,
                            tint = cs.error,
                            containerColor = cs.error.copy(alpha = 0.08f),
                            borderColor = cs.error.copy(alpha = 0.22f)
                        )
                    }
                }
            }
        }
    }
}
