package com.xicilus.questmate.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.roundToInt
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInVertically
import androidx.compose.ui.graphics.lerp
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xicilus.questmate.AppInfo
import com.xicilus.questmate.DesktopViewModel
import com.xicilus.questmate.core.UpdateInfo
import com.xicilus.questmate.core.UpdateState
import com.xicilus.questmate.data.ThemeMode

private enum class Tab(val label: String, val icon: ImageVector) {
    Home("Dashboard", AppIcons.Dashboard),
    Accounts("Accounts", AppIcons.Users),
    Activity("Activity", AppIcons.Activity),
    Settings("Settings", AppIcons.Settings)
}

@Composable
fun AppRoot(vm: DesktopViewModel) {
    var tab by remember { mutableStateOf(Tab.Home) }
    var showLogin by remember { mutableStateOf(false) }
    var showLicense by remember { mutableStateOf(false) }

    val screen = when {
        showLicense -> 2
        showLogin -> 1
        else -> 0
    }

    AnimatedContent(
        targetState = screen,
        transitionSpec = {
            fadeIn(tween(260)) togetherWith fadeOut(tween(180))
        },
        label = "screen"
    ) { s ->
        when (s) {
            2 -> LicenseScreen(onClose = { showLicense = false })
            1 -> LoginScreen(vm, onClose = { showLogin = false })
            else -> MainShell(
                vm = vm,
                tab = tab,
                onTab = { tab = it },
                onLogin = { showLogin = true },
                onLicense = { showLicense = true }
            )
        }
    }
}

@Composable
private fun MainShell(
    vm: DesktopViewModel,
    tab: Tab,
    onTab: (Tab) -> Unit,
    onLogin: () -> Unit,
    onLicense: () -> Unit
) {
    val update by vm.updateState.collectAsState()
    val settings by vm.settings.collectAsState()
    var showUpdates by remember { mutableStateOf(false) }
    var planeRuns by remember { mutableStateOf(0) }

    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    val frames = rememberBackground(settings.backgroundImage, settings.optimizeWallpaper, settings.videoHeight)
    // Glass needs something behind it: without a background of the user's own, use a soft accent gradient.
    val backdrop = gradientColors(settings.gradient)
        ?: if ((settings.liquidGlass || settings.frosted) && settings.backgroundImage == null) {
            listOf(BrandViolet, BrandPurple, Color(0xFFEC4899))
        } else null
    val glass = if (settings.liquidGlass) {
        val dark = LocalExtra.current.isDark
        GlassSource(frames, backdrop, MaterialTheme.colorScheme.background, if (dark) 0.22f else 0f, rootSize, dark, settings.glassOutline, settings.glassBlurOnly, settings.glassTint / 100f, settings.glassBlurOnly && settings.glassNoBlur)
    } else null

    // Light glass lets much more of the wallpaper through, so text is darker and fills are see-through.
    val plain = MaterialTheme.colorScheme
    val shellColors = if (glass != null && !glass.dark) {
        plain.copy(
            onSurface = Color(0xFF07090E),
            onSurfaceVariant = Color(0xFF1F2430),
            surfaceVariant = Color.White.copy(alpha = 0.40f),
            // Opaque on purpose: dividers set their own alpha.
            outlineVariant = Color(0xFFAEB4C2)
        )
    } else plain

    MaterialTheme(colorScheme = shellColors) {
    CompositionLocalProvider(LocalGlass provides glass, LocalLiquidOn provides settings.liquidGlass) {
    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { rootSize = it }
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Liquid glass needs the background behind it sharp, so it replaces the frosted blur.
        val frosted = settings.frosted && glass == null
        QuestBackdrop(
            imagePath = settings.backgroundImage,
            // The blur behind the see-through cards and sidebar is what gives the frosted look.
            modifier = if (frosted) Modifier.matchParentSize().blur(22.dp) else Modifier.matchParentSize(),
            gradient = backdrop,
            glass = glass != null,
            frames = frames
        )
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val expanded = maxWidth >= 1180.dp
            Row(Modifier.fillMaxSize()) {
                Sidebar(
                    vm = vm,
                    tab = tab,
                    expanded = expanded,
                    updateAvailable = update is UpdateState.Available,
                    onTab = onTab,
                    onAbout = onLicense,
                    onEasterEgg = { planeRuns++ },
                    onCheckUpdates = {
                        vm.checkUpdates()
                        showUpdates = true
                    }
                )
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    val gradient = backdrop
                    // Cards turn slightly see-through when there is a background to show.
                    val base = MaterialTheme.colorScheme
                    val colors = if (settings.backgroundImage != null || gradient != null) {
                        base.copy(
                            surface = base.surface.copy(alpha = if (frosted) 0.52f else 0.78f),
                            // Must be opaque: dividers set their own alpha, which would replace a faint one.
                            outlineVariant = if (frosted) lerp(base.surface, base.onSurface, 0.10f) else base.outlineVariant
                        )
                    } else base
                    MaterialTheme(colorScheme = colors) {
                    AnimatedContent(
                        modifier = Modifier.fillMaxSize(),
                        targetState = tab,
                        transitionSpec = {
                            // Slide only: glass panels track their position, which scaling would throw off.
                            (fadeIn(tween(160)) + slideInVertically(spring(dampingRatio = 0.55f, stiffness = 320f)) { it / 12 }) togetherWith
                                fadeOut(tween(90))
                        },
                        label = "tab"
                    ) { t ->
                        when (t) {
                            Tab.Home -> HomeScreen(
                                vm = vm,
                                onLogin = onLogin,
                                onOpenAccounts = { onTab(Tab.Accounts) },
                                onOpenActivity = { onTab(Tab.Activity) },
                                onOpenSettings = { onTab(Tab.Settings) }
                            )
                            Tab.Accounts -> AccountsScreen(vm, onLogin = onLogin)
                            Tab.Activity -> ActivityScreen(vm)
                            Tab.Settings -> SettingsScreen(vm, onLogin = onLogin, onLicense = onLicense)
                        }
                    }
                    }
                }
            }
        }
        // Easter egg: drawn last, so the plane flies over everything.
        PlaneFlight(planeRuns)
    }
    }
    }

    if (showUpdates) {
        UpdatesDialog(
            state = update,
            onCheck = { vm.checkUpdates() },
            onUpdate = { info -> vm.startUpdate(info) },
            onClose = { showUpdates = false }
        )
    }
}

@Composable
private fun Sidebar(
    vm: DesktopViewModel,
    tab: Tab,
    expanded: Boolean,
    updateAvailable: Boolean,
    onTab: (Tab) -> Unit,
    onAbout: () -> Unit,
    onEasterEgg: () -> Unit,
    onCheckUpdates: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    val s by vm.settings.collectAsState()

    val sidebarBase = if (extra.isDark) Color(0xFF100E18) else Color(0xFFEBEDF1)
    val sidebarColor = when {
        s.backgroundImage != null -> sidebarBase.copy(alpha = if (s.frosted) 0.55f else 0.85f)
        s.frosted && !s.liquidGlass -> sidebarBase.copy(alpha = 0.55f)
        s.gradient != null || s.liquidGlass -> sidebarBase.copy(alpha = 0.85f)
        else -> sidebarBase
    }

    // With liquid glass the sidebar floats as its own rounded pane.
    val glass = LocalGlass.current != null
    val pane = RoundedCornerShape(26.dp)

    Box(
        Modifier
            .then(
                if (glass) Modifier.padding(start = 10.dp, top = 10.dp, bottom = 10.dp).shadow(14.dp, pane, clip = false).clip(pane)
                else Modifier
            )
            .width(if (expanded) 242.dp else 82.dp)
            .fillMaxHeight()
            .background(sidebarColor)
    ) {
        GlassBackdrop(Modifier.matchParentSize(), 26.dp)
        // Subtle edge separating the sidebar from the dashboard canvas.
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(1.dp)
                .background(if (glass) Color.Transparent else cs.outlineVariant.copy(alpha = if (extra.isDark) 0.85f else 1f))
        )
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = if (expanded) 14.dp else 11.dp)
                .padding(top = 22.dp, bottom = 16.dp),
            horizontalAlignment = if (expanded) Alignment.Start else Alignment.CenterHorizontally
        ) {
            BrandHeader(expanded, onEasterEgg)
            Spacer(Modifier.height(if (expanded) 30.dp else 26.dp))

            // The outlined pill marking the current tab. Hold and drag to move it; it bounces into place.
            val slider = rememberSlidingPill(tab.ordinal, Size(1.06f, 1.18f))
            val lit by remember(slider) { derivedStateOf { slider.over } }
            val step = with(LocalDensity.current) { 52.dp.toPx() }
            val half = with(LocalDensity.current) { 23.dp.toPx() }
            fun indexAt(y: Float) = ((y - half) / step).coerceIn(0f, (Tab.entries.size - 1).toFloat())
            val dark = LocalExtra.current.isDark

            Column(
                Modifier
                    .fillMaxWidth()
                    .holdToSlide(
                        onDrag = { at, _ -> slider.hold(indexAt(at.y)) },
                        onDrop = { at, _ ->
                            val on = indexAt(at.y).roundToInt()
                            slider.release(on)
                            onTab(Tab.entries[on])
                        },
                        onCancel = { slider.held = null }
                    )
                    .drawBehind {
                        val row = 46.dp.toPx()
                        val centre = Offset(size.width / 2f, slider.at * step + row / 2f)
                        if (GLASS_PILL) drawGlassPill(slider, centre, Size(size.width, row), dark, vertical = true)
                        // Filled solid with the accent colour chosen in Settings.
                        else with(slider) { drawPill(centre, Size(size.width, row), BrandPurple, vertical = true) }
                    }
                    .pillLens(
                        slider,
                        vertical = true,
                        centreOf = { Offset(it.width / 2f, slider.at * step + 23.dp.toPx()) },
                        baseOf = { Size(it.width, 46.dp.toPx()) }
                    ),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Tab.entries.forEach { t ->
                    SidebarItem(
                        label = t.label,
                        icon = t.icon,
                        selected = lit == t.ordinal,
                        expanded = expanded,
                        onClick = { onTab(t) }
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = if (expanded) 6.dp else 8.dp),
                color = cs.outlineVariant.copy(alpha = 0.9f)
            )
            Spacer(Modifier.height(14.dp))

            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SidebarItem(
                    label = "About",
                    icon = AppIcons.Info,
                    selected = false,
                    expanded = expanded,
                    height = 40.dp,
                    utility = true,
                    onClick = onAbout
                )
                SidebarItem(
                    label = "Check for updates",
                    icon = AppIcons.Refresh,
                    selected = false,
                    expanded = expanded,
                    height = 40.dp,
                    utility = true,
                    badge = updateAvailable,
                    onClick = onCheckUpdates
                )
            }

            Spacer(Modifier.weight(1f))

            ThemeMenuButton(
                theme = s.theme,
                expanded = expanded,
                onSelect = { mode -> vm.updateSettings { it.copy(theme = mode) } }
            )
            if (expanded) {
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun BrandHeader(expanded: Boolean, onTripleClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    // Three clicks in a row, each within 0.6 s of the last.
    var clicks by remember { mutableStateOf(0) }
    var lastClick by remember { mutableStateOf(0L) }
    Row(
        modifier = Modifier
            .clickable(interactionSource = null, indication = null) {
                val now = System.currentTimeMillis()
                clicks = if (now - lastClick < 600) clicks + 1 else 1
                lastClick = now
                if (clicks == 3) {
                    clicks = 0
                    onTripleClick()
                }
            }
            .padding(horizontal = if (expanded) 6.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // The easter egg plane starts from here.
        Box(Modifier.onGloballyPositioned { logoCentre = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f) }) {
            QuestPilotMark(42.dp, RoundedCornerShape(13.dp))
        }
        if (expanded) {
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    "QuestPilot",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface,
                    maxLines = 1
                )
                Text(
                    "v${AppInfo.VERSION}",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SidebarItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    expanded: Boolean,
    height: Dp = 46.dp,
    utility: Boolean = false,
    badge: Boolean = false,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val shape = PillShape
    // The selected tab is marked by the sliding pill behind the column, not by its own fill.
    val bg by animateColorAsState(
        targetValue = when {
            selected -> Color.Transparent
            hovered -> cs.onSurface.copy(alpha = 0.05f)
            else -> Color.Transparent
        },
        animationSpec = tween(150),
        label = "navBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) (if (GLASS_PILL) pillInk() else Color.White) else if (hovered) cs.onSurface else cs.onSurfaceVariant,
        animationSpec = tween(150),
        label = "navColor"
    )

    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            // Tabs stay still so they never slide off the pill behind them.
            .then(if (utility) Modifier.liquid(shape) else Modifier)
            .clip(shape)
            .background(bg)
            .hoverable(interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .padding(horizontal = if (expanded) 13.dp else 0.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                icon,
                contentDescription = if (expanded) null else label,
                tint = contentColor,
                modifier = Modifier.size(if (utility) 18.dp else 20.dp)
            )
            if (expanded) {
                Spacer(Modifier.width(12.dp))
                Text(
                    label,
                    color = contentColor,
                    style = if (utility) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1
                )
                if (badge) {
                    Box(
                        Modifier
                            .padding(start = 8.dp)
                            .size(7.dp)
                            .clip(RoundedCornerShape(50))
                            .background(BrandPurpleBright)
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeMenuButton(
    theme: ThemeMode,
    expanded: Boolean,
    onSelect: (ThemeMode) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val dark = LocalExtra.current.isDark
    var open by remember { mutableStateOf(false) }
    val label = themeLabel(theme)
    val icon = themeIcon(theme)
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    // White in light theme, dark in dark theme. On glass it is a shade laid over its own lens.
    val onGlass = LocalGlass.current != null
    val bg by animateColorAsState(
        targetValue = when {
            onGlass && dark -> Color.Black.copy(alpha = if (hovered) 0.15f else 0.28f)
            onGlass -> Color.White.copy(alpha = if (hovered) 0.65f else 0.50f)
            dark -> if (hovered) Color(0xFF23252D) else Color(0xFF16171D)
            else -> if (hovered) Color(0xFFF1F2F5) else Color.White
        },
        animationSpec = tween(160),
        label = "themeBg"
    )
    val shape = PillShape
    var anchorPosition by remember { mutableStateOf(Offset.Zero) }
    var anchorSize by remember { mutableStateOf(IntSize.Zero) }

    Box(Modifier.onGloballyPositioned { anchorPosition = it.positionInRoot(); anchorSize = it.size }) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .liquid(shape)
                .clip(shape)
                .border(1.dp, if (onGlass) Color.Transparent else cs.outlineVariant, shape)
        ) {
        GlassBackdrop(Modifier.matchParentSize(), 100.dp)
        Row(
            Modifier
                .fillMaxSize()
                .background(bg)
                .hoverable(interaction)
                .clickable(role = Role.Button) { open = true }
                .padding(horizontal = if (expanded) 12.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                icon,
                contentDescription = if (expanded) null else "Theme: $label",
                tint = cs.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            if (expanded) {
                Spacer(Modifier.width(9.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.onSurface,
                    maxLines = 1
                )
                Spacer(Modifier.width(8.dp))
                Icon(
                    AppIcons.ChevronDown,
                    contentDescription = null,
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
        }
        ThemeMenu(
            open = open,
            selected = theme,
            anchorPosition = anchorPosition,
            anchorSize = anchorSize,
            onDismiss = { open = false },
            onSelect = { mode ->
                open = false
                onSelect(mode)
            }
        )
    }
}

private fun themeLabel(theme: ThemeMode): String = when (theme) {
    ThemeMode.DARK -> "Dark Theme"
    ThemeMode.LIGHT -> "Light Theme"
    ThemeMode.SYSTEM -> "System Theme"
}

private fun themeIcon(theme: ThemeMode): ImageVector = when (theme) {
    ThemeMode.DARK -> AppIcons.Moon
    ThemeMode.LIGHT -> AppIcons.Sun
    ThemeMode.SYSTEM -> AppIcons.Monitor
}

@Composable
private fun UpdatesDialog(
    state: UpdateState,
    onCheck: () -> Unit,
    onUpdate: (UpdateInfo) -> Unit,
    onClose: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onClose,
        shape = RoundedCornerShape(16.dp),
        containerColor = cs.surfaceContainerHigh,
        titleContentColor = cs.onSurface,
        textContentColor = cs.onSurfaceVariant,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(AppIcons.Refresh, BrandPurple, size = 38.dp, shapeRadius = 12.dp)
                Spacer(Modifier.width(12.dp))
                Text("Updates", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            }
        },
        text = {
            Column {
                Text(
                    "QuestPilot ${com.xicilus.questmate.core.Updater.currentVersion()} (desktop)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
                Spacer(Modifier.height(14.dp))
                UpdateControls(state = state, onCheck = onCheck, onUpdate = onUpdate)
            }
        },
        confirmButton = {
            TextButton(onClick = onClose) {
                Text("Close", color = BrandPurple, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}
