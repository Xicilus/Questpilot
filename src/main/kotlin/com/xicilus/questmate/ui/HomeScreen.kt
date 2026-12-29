package com.xicilus.questmate.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xicilus.questmate.DesktopViewModel
import com.xicilus.questmate.core.QuestProgress
import com.xicilus.questmate.data.Profile
import com.xicilus.questmate.data.QuestRecord
import com.xicilus.questmate.data.RunInterval
import com.xicilus.questmate.data.Settings
import kotlin.math.ceil
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    vm: DesktopViewModel,
    onLogin: () -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenActivity: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val profile by vm.profile.collectAsState()
    val running by vm.running.collectAsState()
    val status by vm.status.collectAsState()
    val quests by vm.quests.collectAsState()
    val update by vm.updateState.collectAsState()
    val history by vm.history.collectAsState()
    val settings by vm.settings.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val runs by vm.runs.collectAsState()

    var selOverride by remember { mutableStateOf<Set<String>?>(null) }
    val selectedIds = selOverride ?: accounts.map { it.id }.toSet()
    val selectedAccounts = accounts.filter { it.id in selectedIds }
    val runSelected = {
        selectedAccounts.forEach { a -> if (runs[a.id] == null) vm.runNow(a) }
    }
    val stopSelected = {
        selectedAccounts.forEach { a -> runs[a.id]?.let { vm.stop(a) } }
    }
    val toggleAccount: (Profile) -> Unit = { acc ->
        selOverride = if (acc.id in selectedIds) selectedIds - acc.id else selectedIds + acc.id
    }
    val toggleAll: (Boolean) -> Unit = { all ->
        selOverride = if (all) accounts.map { it.id }.toSet() else emptySet()
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val hPad = if (maxWidth < 760.dp) 20.dp else 28.dp
        val twoColumn = maxWidth >= 820.dp
        val threeColumn = maxWidth >= 860.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = hPad),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(top = 22.dp, bottom = 22.dp)
        ) {
            item {
                HomeHeader(
                    profile = profile,
                    accounts = accounts,
                    running = running,
                    onRun = runSelected,
                    onStop = stopSelected,
                    onLogin = onLogin
                )
            }
            item {
                AppCard(Modifier.fillMaxWidth(), padding = 10.dp) {
                    Box(Modifier.padding(horizontal = 10.dp)) {
                        ToggleRow(
                            title = "Run in background",
                            subtitle = "Closing or minimizing sends QuestPilot to the system tray",
                            checked = settings.runInBackground,
                            onChange = { on -> vm.updateSettings { it.copy(runInBackground = on) } }
                        )
                    }
                }
            }
            item {
                if (twoColumn) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        QuestProgressCard(
                            modifier = Modifier.weight(1.55f).height(220.dp),
                            profile = profile,
                            running = running,
                            status = status,
                            quests = quests,
                            history = history,
                            onLogin = onLogin,
                            onRun = runSelected,
                            onOpenActivity = onOpenActivity
                        )
                        StatisticsCard(
                            modifier = Modifier.weight(1f).height(220.dp),
                            history = history,
                            accountCount = accounts.size.coerceAtLeast(if (profile != null) 1 else 0),
                            settings = settings
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        QuestProgressCard(
                            modifier = Modifier.fillMaxWidth().height(220.dp),
                            profile = profile,
                            running = running,
                            status = status,
                            quests = quests,
                            history = history,
                            onLogin = onLogin,
                            onRun = runSelected,
                            onOpenActivity = onOpenActivity
                        )
                        StatisticsCard(
                            modifier = Modifier.fillMaxWidth().height(220.dp),
                            history = history,
                            accountCount = accounts.size.coerceAtLeast(if (profile != null) 1 else 0),
                            settings = settings
                        )
                    }
                }
            }
            item {
                val cards: @Composable (Modifier, Modifier, Modifier) -> Unit = { m1, m2, m3 ->
                    AccountsCard(
                        modifier = m1,
                        profile = profile,
                        accounts = accounts,
                        runs = runs,
                        selected = selectedIds,
                        onManage = onOpenAccounts,
                        onLogin = onLogin,
                        onToggle = toggleAccount,
                        onToggleAll = toggleAll
                    )
                    ActivityCard(
                        modifier = m2,
                        history = history,
                        running = running,
                        status = status,
                        onViewAll = onOpenActivity
                    )
                    SettingsQuickCard(
                        modifier = m3,
                        onOpenSettings = onOpenSettings,
                        settings = settings
                    )
                }
                if (threeColumn) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        cards(
                            Modifier.weight(1.15f).height(256.dp),
                            Modifier.weight(1.10f).height(256.dp),
                            Modifier.weight(0.84f).height(256.dp)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        cards(
                            Modifier.fillMaxWidth().height(256.dp),
                            Modifier.fillMaxWidth().height(256.dp),
                            Modifier.fillMaxWidth().height(256.dp)
                        )
                    }
                }
            }
            if (quests.size > 1) {
                item { LiveQueueCard(quests) }
            }
            if (update is com.xicilus.questmate.core.UpdateState.Available) {
                item { UpdateBanner(update, onUpdate = vm::startUpdate) }
            }
        }
    }
}

@Composable
private fun HomeHeader(
    profile: Profile?,
    accounts: List<Profile>,
    running: Boolean,
    onRun: () -> Unit,
    onStop: () -> Unit,
    onLogin: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        QuestPilotMark(44.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                if (profile != null) "Welcome back!" else "Welcome to QuestPilot!",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Let's complete some Discord quests today.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        RunStatusControl(
            profile = profile,
            accounts = accounts,
            running = running,
            onRun = onRun,
            onStop = onStop,
            onLogin = onLogin
        )
    }
}

@Composable
private fun RunStatusControl(
    profile: Profile?,
    accounts: List<Profile>,
    running: Boolean,
    onRun: () -> Unit,
    onStop: () -> Unit,
    onLogin: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    val shape = PillShape
    val accountCount = accounts.size.coerceAtLeast(if (profile != null) 1 else 0)
    val title: String
    val subtitle: String
    val dotColor: Color
    when {
        running -> {
            title = "Running"
            subtitle = if (accountCount > 0) "$accountCount account${if (accountCount == 1) "" else "s"} active" else "Quest run in progress"
            dotColor = extra.success
        }
        profile != null -> {
            title = "Ready"
            subtitle = "$accountCount account${if (accountCount == 1) "" else "s"} connected"
            dotColor = extra.success
        }
        else -> {
            title = "Not connected"
            subtitle = "Sign in to get started"
            dotColor = cs.onSurfaceVariant
        }
    }
    val action = when {
        running -> onStop
        profile != null -> onRun
        else -> onLogin
    }
    val actionDescription = when {
        running -> "Stop quest run"
        profile != null -> "Run quests now"
        else -> "Connect Discord"
    }

    Box(
        Modifier
            .liquid(shape)
            .clip(shape)
            .background(cs.surface)
            .border(1.dp, if (LocalGlass.current != null) Color.Transparent else cs.outlineVariant, shape)
    ) {
    GlassBackdrop(Modifier.matchParentSize(), 100.dp)
    Row(
        Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LiveDot(color = dotColor, pulsing = running, modifier = Modifier.size(12.dp))
        Spacer(Modifier.width(9.dp))
        Column(Modifier.widthIn(max = 190.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (running) extra.success else cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(12.dp))
        RunControlButton(
            description = actionDescription,
            running = running,
            signedIn = profile != null,
            onClick = action
        )
    }
    }
}

@Composable
private fun RunControlButton(
    description: String,
    running: Boolean,
    signedIn: Boolean,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val icon = when {
        running -> AppIcons.Stop
        signedIn -> AppIcons.Play
        else -> AppIcons.ArrowRight
    }
    Box(
        Modifier
            .size(42.dp)
            .liquid(CircleShape)
            .clip(CircleShape)
            .background(BrandPurple)
            .hoverable(interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = Color.White,
            modifier = Modifier.size(if (running) 15.dp else 18.dp)
        )
    }
}

@Composable
private fun HeroBanner() {
    val cs = MaterialTheme.colorScheme
    val shape = glassShape(RoundedCornerShape(14.dp))
    Box(
        Modifier
            .fillMaxWidth()
            .height(104.dp)
            .liquid(shape, stretch = false)
            .clip(shape)
            .background(cs.surface)
            .border(1.dp, if (LocalGlass.current != null) Color.Transparent else cs.outlineVariant, shape)
    ) {
    GlassBackdrop(Modifier.matchParentSize(), GlassCorner)
    Row(
        Modifier.fillMaxSize().padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(DiscordBlurple),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                DiscordLogoMark,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(Modifier.width(18.dp))
        Column {
            Text(
                "QuestPilot",
                color = cs.onSurface,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.2).sp,
                maxLines = 1
            )
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Automate Discord quests",
                    color = cs.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.width(8.dp))
                Dot(cs.outline, 4)
                Spacer(Modifier.width(8.dp))
                Text(
                    "Earn orbs on schedule",
                    color = cs.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
    }
}

@Composable
private fun QuestProgressCard(
    modifier: Modifier,
    profile: Profile?,
    running: Boolean,
    status: String,
    quests: List<QuestProgress>,
    history: List<QuestRecord>,
    onLogin: () -> Unit,
    onRun: () -> Unit,
    onOpenActivity: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    val current = remember(quests) {
        quests.firstOrNull { it.status == "WATCHING" || it.status == "PLAYING" || it.status == "STARTING" }
            ?: quests.firstOrNull { it.status == "WAITING" }
            ?: quests.firstOrNull()
    }
    val shown = if (current != null) rememberQuestShown(current) else 0.0
    val fraction = when {
        current != null && current.target > 0.0 -> (shown / current.target).coerceIn(0.0, 1.0).toFloat()
        current != null && current.status == "COMPLETED" -> 1f
        current == null && !running && history.isNotEmpty() -> 1f
        else -> 0f
    }
    val percent = (fraction * 100).roundToInt()

    AppCard(modifier, padding = 20.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.BarChart, contentDescription = null, tint = BrandPurple, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(9.dp))
            Text(
                "Quest Progress",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface,
                modifier = Modifier.weight(1f)
            )
            LinkButton("View Details", onClick = onOpenActivity)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ProgressRing(
                fraction = fraction,
                label = "$percent%",
                track = cs.surfaceVariant,
                color = BrandPurple,
                accentColor = BrandViolet,
                modifier = Modifier.size(128.dp),
                strokeWidth = 10.dp
            )
            Spacer(Modifier.width(24.dp))
            Column(Modifier.weight(1f)) {
                when {
                    current != null -> {
                        val completed = current.status == "COMPLETED"
                        val failed = current.status == "FAILED"
                        val eyebrow = when (current.status) {
                            "COMPLETED" -> "Completed Quest"
                            "FAILED" -> "Quest Failed"
                            "WAITING", "STARTING", "WATCHING", "PLAYING" -> "Current Quest"
                            else -> "Quest"
                        }
                        val eyebrowColor = when {
                            completed -> BrandPurple
                            failed -> cs.error
                            else -> BrandPurple
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                eyebrow,
                                style = MaterialTheme.typography.labelSmall,
                                color = eyebrowColor,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.4.sp
                            )
                            if (current.reward != null) {
                                Spacer(Modifier.width(8.dp))
                                Pill(current.reward, extra.gold, icon = AppIcons.Orb)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            current.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            QuestLinearProgress(
                                progress = fraction,
                                modifier = Modifier.weight(1f),
                                height = 8.dp,
                                color = BrandPurple,
                                accentColor = BrandViolet,
                                trackColor = cs.surfaceVariant
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                if (current.target > 0.0) {
                                    "${formatClock(shown)} / ${formatClock(current.target)}"
                                } else {
                                    questStatusLabel(current.status)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = cs.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (completed) AppIcons.CheckCircle else if (failed) AppIcons.Alert else AppIcons.Clock,
                                contentDescription = null,
                                tint = if (completed) extra.success else if (failed) cs.error else cs.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                progressFootnote(current, shown),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (completed) extra.success else if (failed) cs.error else cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (quests.size > 1) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "Quest 1 of ${quests.size} in this run",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant.copy(alpha = 0.85f),
                                maxLines = 1
                            )
                        }
                    }
                    running -> {
                        Text(
                            "Current Quest",
                            style = MaterialTheme.typography.labelSmall,
                            color = BrandPurple,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.4.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Preparing your quests…",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(8.dp))
                        QuestLinearProgress(
                            progress = 0f,
                            modifier = Modifier.fillMaxWidth(),
                            height = 8.dp,
                            trackColor = cs.surfaceVariant
                        )
                        Spacer(Modifier.height(9.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LiveDot(color = BrandPurple, pulsing = true, modifier = Modifier.size(11.dp))
                            Spacer(Modifier.width(7.dp))
                            Text(
                                status.ifBlank { "Connecting to Discord…" },
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    profile == null -> {
                        Text(
                            "Not connected",
                            style = MaterialTheme.typography.labelSmall,
                            color = BrandPurple,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.4.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Connect Discord to begin",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Sign in once and QuestPilot completes eligible quests for you.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(10.dp))
                        GradientButton(
                            text = "Connect Discord",
                            onClick = onLogin,
                            height = 40.dp,
                            icon = AppIcons.ArrowRight,
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            fontSize = 13.sp
                        )
                    }
                    history.isNotEmpty() -> {
                        val latest = history.first()
                        Text(
                            "Last completed",
                            style = MaterialTheme.typography.labelSmall,
                            color = BrandPurple,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.4.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            latest.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(10.dp))
                        QuestLinearProgress(
                            progress = 1f,
                            modifier = Modifier.fillMaxWidth(),
                            height = 8.dp,
                            color = BrandPurple,
                            accentColor = BrandViolet,
                            trackColor = cs.surfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                AppIcons.CheckCircle,
                                contentDescription = null,
                                tint = BrandPurple,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                listOfNotNull(
                                    latest.reward,
                                    latest.user.takeIf { it.isNotBlank() },
                                    relativeTime(latest.at)
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    else -> {
                        Text(
                            "All caught up",
                            style = MaterialTheme.typography.labelSmall,
                            color = BrandPurple,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.4.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Ready for your first quest",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Start a run and your progress will appear right here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(10.dp))
                        GradientButton(
                            text = "Run quests now",
                            onClick = onRun,
                            height = 40.dp,
                            icon = AppIcons.Play,
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatisticsCard(
    modifier: Modifier,
    history: List<QuestRecord>,
    accountCount: Int,
    settings: Settings
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    val orbs = remember(history) { history.sumOf { parseOrbs(it.reward) } }
    val autoRun = if (settings.autoRun) "Every ${RunInterval.short(settings.intervalHours)}" else "Off"

    AppCard(modifier, padding = 20.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.BarChart, contentDescription = null, tint = BrandPurple, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(9.dp))
            Text(
                "Statistics",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(14.dp))
        Column(
            Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatTile(
                    value = orbs.toString(),
                    label = "Total Orbs",
                    color = BrandPurple,
                    icon = AppIcons.Orb,
                    modifier = Modifier.weight(1f).fillMaxSize()
                )
                StatTile(
                    value = history.size.toString(),
                    label = "Quests Done",
                    color = extra.cyan,
                    icon = AppIcons.Play,
                    modifier = Modifier.weight(1f).fillMaxSize()
                )
            }
            Row(
                Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatTile(
                    value = accountCount.toString(),
                    label = "Accounts",
                    color = extra.success,
                    icon = AppIcons.CheckCircle,
                    modifier = Modifier.weight(1f).fillMaxSize()
                )
                StatTile(
                    value = autoRun,
                    label = "Auto Run",
                    color = extra.warning,
                    icon = AppIcons.Clock,
                    modifier = Modifier.weight(1f).fillMaxSize()
                )
            }
        }
    }
}

/** Runs the timer smoothly between Discord's progress updates, just like the original quest card. */
@Composable
internal fun rememberQuestShown(q: QuestProgress): Double {
    val running = q.status == "WATCHING" || q.status == "PLAYING"
    var shown by remember(q.id) { mutableDoubleStateOf(q.current) }
    LaunchedEffect(q.id, q.current, q.at, q.status, q.target) {
        if (!running) {
            shown = if (q.status == "COMPLETED") q.target else q.current
            return@LaunchedEffect
        }
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = (now - last) / 1_000_000_000.0
            last = now
            val confirmed = q.current + (System.currentTimeMillis() - q.at) / 1000.0
            shown += dt
            shown += (confirmed - shown) * minOf(1.0, dt * 3)
            shown = shown.coerceIn(0.0, if (q.target > 0) q.target else shown)
        }
    }
    return shown
}

private fun progressFootnote(q: QuestProgress, shown: Double): String = when (q.status) {
    "COMPLETED" -> "Completed" + (q.reward?.let { " • $it" } ?: "")
    "FAILED" -> "Could not complete this quest"
    "SKIPPED" -> "Skipped this quest"
    "WAITING" -> "Waiting to start"
    "STARTING" -> "Starting now…"
    "WATCHING", "PLAYING" -> {
        if (q.target <= 0.0) {
            "In progress"
        } else {
            val remaining = (q.target - shown).coerceAtLeast(0.0)
            when {
                remaining < 1.0 -> "Almost done"
                remaining < 60.0 -> "~ ${ceil(remaining).toInt()} sec remaining"
                else -> "~ ${ceil(remaining / 60.0).toInt()} min remaining"
            }
        }
    }
    else -> questStatusLabel(q.status)
}
