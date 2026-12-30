package com.xicilus.questmate.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xicilus.questmate.core.QuestProgress
import com.xicilus.questmate.data.Profile
import com.xicilus.questmate.data.QuestRecord

@Composable
fun AccountsCard(
    modifier: Modifier,
    profile: Profile?,
    accounts: List<Profile>,
    runs: Map<String, com.xicilus.questmate.core.RunState>,
    selected: Set<String>,
    onManage: () -> Unit,
    onLogin: () -> Unit,
    onToggle: (Profile) -> Unit,
    onToggleAll: (Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    val list = remember(accounts, profile) {
        val base = if (accounts.isEmpty() && profile != null) listOf(profile) else accounts
        base.sortedWith(compareByDescending<Profile> { it.id == profile?.id })
    }
    val allSelected = list.isNotEmpty() && list.all { it.id in selected }

    AppCard(modifier, padding = 20.dp, stretch = true) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SelectionBox(checked = allSelected, onClick = { onToggleAll(!allSelected) })
            Spacer(Modifier.width(9.dp))
            Icon(AppIcons.Users, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(9.dp))
            Text(
                "Accounts",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            LinkButton("Manage", onClick = onManage)
        }
        Spacer(Modifier.height(10.dp))

        if (list.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                IconBadge(AppIcons.Users, BrandPurple, size = 42.dp, shapeRadius = 14.dp)
                Spacer(Modifier.height(8.dp))
                Text(
                    "No accounts connected",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = cs.onSurface
                )
                Spacer(Modifier.height(8.dp))
                GradientButton(
                    text = "Connect Discord",
                    onClick = onLogin,
                    height = 36.dp,
                    icon = AppIcons.ArrowRight,
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    fontSize = 12.sp
                )
            }
        } else {
            Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                list.take(3).forEach { account ->
                    val active = account.id == profile?.id
                    val run = runs[account.id]
                    val isSelected = account.id in selected
                    val statusText = when {
                        run != null -> run.status.ifBlank { "Quest run in progress" }
                        active -> "Active account"
                        else -> "Saved account"
                    }
                    val statusColor = when {
                        run != null -> extra.success
                        active -> BrandPurple
                        else -> cs.onSurfaceVariant.copy(alpha = 0.65f)
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            // Shares the space when the card is full, but never grows into a giant pill.
                            .weight(1f, fill = false)
                            .height(60.dp)
                            .liquid(PillShape)
                            .clip(PillShape)
                            .background(if (isSelected) BrandPurple.copy(alpha = 0.10f) else Color.Transparent)
                            .clickable { onToggle(account) }
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SelectionBox(checked = isSelected, onClick = { onToggle(account) })
                        Spacer(Modifier.width(10.dp))
                        AccountAvatar(account.username, size = 38.dp, highlighted = active, avatarUrl = account.avatarUrl())
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                account.username,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(1.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Dot(color = statusColor, size = 6)
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    statusText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
            if (list.size > 3) {
                Spacer(Modifier.height(2.dp))
                Text(
                    "+${list.size - 3} more account${if (list.size - 3 == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = BrandPurple,
                    modifier = Modifier
                        .liquid(PillShape)
                        .clip(PillShape)
                        .clickable(onClick = onManage)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

/** A square checkbox: filled with brand purple + a check when selected. */
@Composable
private fun SelectionBox(checked: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(22.dp)
            .liquid(PillShape)
            .clip(PillShape)
            .background(if (checked) BrandPurple else Color.Transparent)
            .border(
                1.5.dp,
                if (checked) BrandPurple else cs.outlineVariant,
                PillShape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (checked) {
            Icon(
                AppIcons.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
fun ActivityCard(
    modifier: Modifier,
    history: List<QuestRecord>,
    running: Boolean,
    status: String,
    onViewAll: () -> Unit
) {
    val cs = MaterialTheme.colorScheme

    AppCard(modifier, padding = 20.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Clock, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(9.dp))
            Text(
                "Activity",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface,
                modifier = Modifier.weight(1f)
            )
            LinkButton("View All", onClick = onViewAll)
        }
        Spacer(Modifier.height(10.dp))

        if (history.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                if (running) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LiveDot(color = BrandPurple, pulsing = true, modifier = Modifier.size(11.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Quests are running",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(
                        status.ifBlank { "Working…" },
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        "No activity yet",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Completed quests will show up here, with their rewards and time.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            val records = history.take(3)
            Column(Modifier.fillMaxWidth().weight(1f)) {
                records.forEachIndexed { index, record ->
                    Row(
                        Modifier.fillMaxWidth().weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Canvas(Modifier.width(14.dp).fillMaxHeight()) {
                            drawCircle(cs.primary, radius = 3.dp.toPx(), center = Offset(size.width / 2f, size.height / 2f))
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                record.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                record.reward ?: "Completed",
                                style = MaterialTheme.typography.labelSmall,
                                color = LocalExtra.current.gold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            relativeTime(record.at),
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsQuickCard(
    modifier: Modifier,
    onOpenSettings: () -> Unit,
    settings: com.xicilus.questmate.data.Settings
) {
    val cs = MaterialTheme.colorScheme
    val shape = glassShape(RoundedCornerShape(14.dp))

    Box(
        modifier
            .liquid(shape)
            .clip(shape)
            .background(cs.surface)
            .border(1.dp, if (LocalGlass.current != null) Color.Transparent else cs.outlineVariant, shape)
    ) {
        GlassBackdrop(Modifier.matchParentSize(), GlassCorner)
        Column(Modifier.fillMaxSize().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(AppIcons.Settings, BrandPurple, size = 34.dp, shapeRadius = 11.dp, iconSize = 17.dp)
                Spacer(Modifier.width(9.dp))
                Text(
                    "Settings",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface
                )
            }
            Spacer(Modifier.height(8.dp))
            // The current values, so the card says something useful.
            listOf(
                "Auto run" to if (settings.autoRun) "Every ${com.xicilus.questmate.data.RunInterval.short(settings.intervalHours)}" else "Off",
                "Orb quests only" to if (settings.orbsOnly) "On" else "Off",
                "Notifications" to if (settings.notify) "On" else "Off"
            ).forEach { (label, value) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                    Text(label, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, modifier = Modifier.weight(1f))
                    Text(value, style = MaterialTheme.typography.labelMedium, color = cs.onSurface, maxLines = 1)
                }
            }
            Spacer(Modifier.weight(1f))
            GradientButton(
                text = "Open Settings",
                onClick = onOpenSettings,
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = AppIcons.ArrowRight,
                height = 44.dp
            )
        }
    }
}

@Composable
fun LiveQueueCard(quests: List<QuestProgress>) {
    val cs = MaterialTheme.colorScheme
    AppCard(Modifier.fillMaxWidth(), padding = 20.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Activity, contentDescription = null, tint = BrandPurple, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(9.dp))
            Text(
                "This Run",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface,
                modifier = Modifier.weight(1f)
            )
            Pill("${quests.size} quests", BrandPurple, icon = AppIcons.Bolt)
        }
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            quests.forEach { quest -> QueueQuestRow(quest) }
        }
    }
}

@Composable
private fun QueueQuestRow(quest: QuestProgress) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    val statusColor = when (quest.status) {
        "COMPLETED" -> extra.success
        "FAILED" -> cs.error
        "WATCHING", "PLAYING", "STARTING" -> BrandPurple
        else -> cs.onSurfaceVariant
    }
    val accent = when (quest.status) {
        "COMPLETED" -> BrandGreen
        "FAILED" -> cs.error
        "WATCHING", "PLAYING", "STARTING" -> BrandViolet
        else -> cs.onSurfaceVariant
    }
    val shown = rememberQuestShown(quest)
    val fraction = if (quest.target <= 0.0) 0f else (shown / quest.target).coerceIn(0.0, 1.0).toFloat()

    Column(
        Modifier
            .fillMaxWidth()
            .liquid(RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .background(cs.surfaceVariant.copy(alpha = if (extra.isDark) 0.55f else 0.75f))
            .border(1.dp, cs.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    quest.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (quest.reward != null) {
                    Spacer(Modifier.height(1.dp))
                    Text(
                        quest.reward,
                        style = MaterialTheme.typography.labelSmall,
                        color = extra.gold,
                        maxLines = 1
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Pill(questStatusLabel(quest.status), statusColor)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            QuestLinearProgress(
                progress = fraction,
                modifier = Modifier.weight(1f),
                height = 6.dp,
                color = statusColor,
                accentColor = accent,
                trackColor = cs.surface
            )
            Spacer(Modifier.width(10.dp))
            Text(
                if (quest.target > 0.0) "${formatClock(shown)} / ${formatClock(quest.target)}" else questStatusLabel(quest.status),
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
