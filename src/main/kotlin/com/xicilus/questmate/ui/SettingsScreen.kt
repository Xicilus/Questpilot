package com.xicilus.questmate.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xicilus.questmate.AppInfo
import com.xicilus.questmate.DesktopViewModel
import com.xicilus.questmate.core.Updater
import com.xicilus.questmate.data.Profile
import com.xicilus.questmate.data.RunInterval
import com.xicilus.questmate.data.Settings
import com.xicilus.questmate.data.ThemeMode
import java.io.File

@Composable
fun SettingsScreen(
    vm: DesktopViewModel,
    onLogin: () -> Unit,
    onLicense: () -> Unit
) {
    val pickWallpaper = {
        // The native Windows file window (File Explorer), not Swing's chooser.
        val dialog = java.awt.FileDialog(null as java.awt.Frame?, "Choose a background image or video", java.awt.FileDialog.LOAD)
        dialog.file = "*.jpg;*.jpeg;*.jfif;*.png;*.webp;*.bmp;*.gif;*.mp4;*.webm;*.mkv;*.mov;*.avi;*.m4v"
        dialog.isVisible = true
        val name = dialog.file
        if (name != null) {
            vm.updateSettings { it.copy(backgroundImage = File(dialog.directory, name).absolutePath) }
        }
        dialog.dispose()
    }
    val clearWallpaper = { vm.updateSettings { it.copy(backgroundImage = null) } }

    val s by vm.settings.collectAsState()
    val profile by vm.profile.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val running by vm.running.collectAsState()
    val hasWebhook by vm.hasWebhook.collectAsState()
    val update by vm.updateState.collectAsState()
    val uriHandler = LocalUriHandler.current
    val cs = MaterialTheme.colorScheme
    var confirmLogout by remember { mutableStateOf(false) }
    var webhookDialog by remember { mutableStateOf(false) }
    var adjustDialog by remember { mutableStateOf(false) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val hPad = if (maxWidth < 760.dp) 20.dp else 28.dp
        val twoColumn = maxWidth >= 900.dp

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = hPad)
                .padding(top = 26.dp, bottom = 28.dp)
        ) {
            PageHeader(
                title = "Settings",
                subtitle = "Customize your run, notifications, appearance and more."
            )
            Spacer(Modifier.height(10.dp))
            TokenNote()
            Spacer(Modifier.height(18.dp))

            if (twoColumn) {
                // Both columns take the taller one's height, so their last cards end level.
                Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Column(
                        Modifier.weight(1.08f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        QuestsCard(
                            settings = s,
                            onAutoRun = { on -> vm.updateSettings { it.copy(autoRun = on) } },
                            onAdjust = { adjustDialog = true },
                            onOrbsOnly = { on -> vm.updateSettings { it.copy(orbsOnly = on) } },
                            onNotify = { on -> vm.updateSettings { it.copy(notify = on) } },
                            onVerboseLog = { on -> vm.updateSettings { it.copy(verboseLog = on) } }
                        )
                        WebhookCard(hasWebhook = hasWebhook, onOpen = { webhookDialog = true })
                        UpdatesCard(
                            settings = s,
                            update = update,
                            onCheckToggle = { on -> vm.updateSettings { it.copy(checkUpdates = on) } },
                            onCheckNow = { vm.checkUpdates() },
                            onUpdate = { info -> vm.startUpdate(info) }
                        )
                        OpenSourceCard(onOpenRepository = { uriHandler.openUri(AppInfo.REPO_URL) }, onLicense = onLicense, modifier = Modifier.weight(1f))
                    }
                    Column(
                        Modifier.weight(0.92f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        AppearanceCard(
                            theme = s.theme,
                            backgroundImage = s.backgroundImage,
                            gradient = s.gradient,
                            accent = s.accent,
                            onAccent = { a -> vm.updateSettings { it.copy(accent = a) } },
                            frosted = s.frosted,
                            liquid = s.liquidGlass,
                            onLiquid = { l -> vm.updateSettings { it.copy(liquidGlass = l) } },
                            glassOutline = s.glassOutline,
                            onGlassOutline = { o -> vm.updateSettings { it.copy(glassOutline = o) } },
                            onFrosted = { f -> vm.updateSettings { it.copy(frosted = f) } },
                            onGradient = { g -> vm.updateSettings { it.copy(gradient = g) } },
                            onTheme = { mode -> vm.updateSettings { it.copy(theme = mode) } },
                            onPickWallpaper = pickWallpaper,
                            onClearWallpaper = clearWallpaper,
                            glassBlurOnly = s.glassBlurOnly,
                            glassTint = s.glassTint,
                            onGlassTint = { t -> vm.updateSettings { it.copy(glassTint = t) } },
                            videoHeight = s.videoHeight,
                            onVideoHeight = { h -> vm.updateSettings { it.copy(videoHeight = h) } },
                            glassNoBlur = s.glassNoBlur,
                            onGlassNoBlur = { n -> vm.updateSettings { it.copy(glassNoBlur = n) } },
                            optimize = s.optimizeWallpaper,
                            onOptimize = { v -> vm.updateSettings { it.copy(optimizeWallpaper = v) } },
                            onGlassBlurOnly = { b -> vm.updateSettings { it.copy(glassBlurOnly = b) } }
                        )
                        AccountCard(
                            profile = profile,
                            onLogin = onLogin,
                            onSignOut = { confirmLogout = true },
                            modifier = if (accounts.isEmpty()) Modifier.weight(1f) else Modifier
                        )
                        if (accounts.isNotEmpty()) {
                            SavedAccountsCard(
                                modifier = Modifier.weight(1f),
                                accounts = accounts,
                                profile = profile,
                                running = running,
                                onSwitch = { a -> vm.switchAccount(a) },
                                onRemove = { a -> vm.removeAccount(a) }
                            )
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    AppearanceCard(
                        theme = s.theme,
                        backgroundImage = s.backgroundImage,
                        gradient = s.gradient,
                        accent = s.accent,
                        onAccent = { a -> vm.updateSettings { it.copy(accent = a) } },
                        frosted = s.frosted,
                        liquid = s.liquidGlass,
                        onLiquid = { l -> vm.updateSettings { it.copy(liquidGlass = l) } },
                        glassOutline = s.glassOutline,
                        onGlassOutline = { o -> vm.updateSettings { it.copy(glassOutline = o) } },
                        onFrosted = { f -> vm.updateSettings { it.copy(frosted = f) } },
                        onGradient = { g -> vm.updateSettings { it.copy(gradient = g) } },
                        onTheme = { mode -> vm.updateSettings { it.copy(theme = mode) } },
                        onPickWallpaper = pickWallpaper,
                        onClearWallpaper = clearWallpaper,
                        glassBlurOnly = s.glassBlurOnly,
                        glassTint = s.glassTint,
                        onGlassTint = { t -> vm.updateSettings { it.copy(glassTint = t) } },
                        videoHeight = s.videoHeight,
                        onVideoHeight = { h -> vm.updateSettings { it.copy(videoHeight = h) } },
                        glassNoBlur = s.glassNoBlur,
                        onGlassNoBlur = { n -> vm.updateSettings { it.copy(glassNoBlur = n) } },
                        optimize = s.optimizeWallpaper,
                        onOptimize = { v -> vm.updateSettings { it.copy(optimizeWallpaper = v) } },
                        onGlassBlurOnly = { b -> vm.updateSettings { it.copy(glassBlurOnly = b) } }
                    )
                    QuestsCard(
                        settings = s,
                        onAutoRun = { on -> vm.updateSettings { it.copy(autoRun = on) } },
                        onAdjust = { adjustDialog = true },
                        onOrbsOnly = { on -> vm.updateSettings { it.copy(orbsOnly = on) } },
                        onNotify = { on -> vm.updateSettings { it.copy(notify = on) } },
                        onVerboseLog = { on -> vm.updateSettings { it.copy(verboseLog = on) } }
                    )
                    WebhookCard(hasWebhook = hasWebhook, onOpen = { webhookDialog = true })
                    UpdatesCard(
                        settings = s,
                        update = update,
                        onCheckToggle = { on -> vm.updateSettings { it.copy(checkUpdates = on) } },
                        onCheckNow = { vm.checkUpdates() },
                        onUpdate = { info -> vm.startUpdate(info) }
                    )
                    OpenSourceCard(onOpenRepository = { uriHandler.openUri(AppInfo.REPO_URL) }, onLicense = onLicense)
                    AccountCard(profile = profile, onLogin = onLogin, onSignOut = { confirmLogout = true })
                    if (accounts.isNotEmpty()) {
                        SavedAccountsCard(
                            accounts = accounts,
                            profile = profile,
                            running = running,
                            onSwitch = { a -> vm.switchAccount(a) },
                            onRemove = { a -> vm.removeAccount(a) }
                        )
                    }
                }
            }
        }
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            shape = RoundedCornerShape(16.dp),
            containerColor = cs.surfaceContainerHigh,
            titleContentColor = cs.onSurface,
            textContentColor = cs.onSurfaceVariant,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(AppIcons.Power, cs.error, size = 38.dp, shapeRadius = 12.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Sign out?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                }
            },
            text = {
                Text(
                    "Your saved token will be deleted. Automatic runs stop until you sign in again.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                GradientButton(
                    text = "Sign out",
                    onClick = {
                        vm.signOut()
                        confirmLogout = false
                    },
                    height = 40.dp,
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    shape = RoundedCornerShape(12.dp)
                )
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) {
                    Text("Cancel", color = cs.onSurfaceVariant)
                }
            }
        )
    }

    if (adjustDialog) {
        IntervalDialog(
            current = s.intervalHours,
            onSave = { hours ->
                vm.updateSettings { it.copy(intervalHours = hours) }
                adjustDialog = false
            },
            onCancel = { adjustDialog = false }
        )
    }

    if (webhookDialog) {
        WebhookDialog(vm, hasWebhook, onClose = { webhookDialog = false })
    }
}

@Composable
private fun AppearanceCard(
    theme: ThemeMode,
    backgroundImage: String?,
    gradient: String?,
    accent: String?,
    onAccent: (String?) -> Unit,
    frosted: Boolean,
    liquid: Boolean,
    onLiquid: (Boolean) -> Unit,
    glassOutline: Boolean,
    onGlassOutline: (Boolean) -> Unit,
    onFrosted: (Boolean) -> Unit,
    onGradient: (String?) -> Unit,
    onTheme: (ThemeMode) -> Unit,
    onPickWallpaper: () -> Unit,
    onClearWallpaper: () -> Unit,
    glassBlurOnly: Boolean,
    glassTint: Int,
    onGlassTint: (Int) -> Unit,
    videoHeight: Int,
    onVideoHeight: (Int) -> Unit,
    glassNoBlur: Boolean,
    onGlassNoBlur: (Boolean) -> Unit,
    optimize: Boolean,
    onOptimize: (Boolean) -> Unit,
    onGlassBlurOnly: (Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    AppCard(Modifier.fillMaxWidth()) {
        CardHeader(
            icon = AppIcons.Sun,
            title = "Appearance",
            subtitle = "Theme and background for the dashboard."
        )
        Spacer(Modifier.height(14.dp))
        SegmentedControl(
            options = listOf(
                ThemeMode.DARK to "Dark",
                ThemeMode.LIGHT to "Light",
                ThemeMode.SYSTEM to "System"
            ),
            selected = theme,
            onSelect = onTheme,
            modifier = Modifier.fillMaxWidth(),
            icons = mapOf(
                ThemeMode.DARK to AppIcons.Moon,
                ThemeMode.LIGHT to AppIcons.Sun,
                ThemeMode.SYSTEM to AppIcons.Monitor
            )
        )
        Spacer(Modifier.height(16.dp))
        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.8f))
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Background image or video",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = cs.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    backgroundImage?.let { File(it).name } ?: "None — solid background",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (backgroundImage != null) {
                SoftButton(
                    text = "Remove",
                    onClick = onClearWallpaper,
                    height = 34.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    fontSize = 12.sp,
                    tint = cs.onSurfaceVariant,
                    containerColor = Color.Transparent,
                    borderColor = cs.outlineVariant
                )
                Spacer(Modifier.width(8.dp))
            }
            SoftButton(
                text = if (backgroundImage != null) "Change" else "Choose…",
                onClick = onPickWallpaper,
                icon = AppIcons.Download,
                height = 34.dp,
                contentPadding = PaddingValues(horizontal = 12.dp),
                fontSize = 12.sp,
                tint = BrandPurple,
                containerColor = BrandPurple.copy(alpha = 0.10f),
                borderColor = BrandPurple.copy(alpha = 0.24f)
            )
        }
        if (backgroundImage != null && isVideoWallpaper(backgroundImage)) {
            ToggleRow(
                title = "Optimize video scaling to improve performance",
                subtitle = "Loads videos at your screen size or the resolution below",
                checked = optimize,
                onChange = onOptimize
            )
            if (optimize) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "Video resolution",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurface
                )
                Spacer(Modifier.height(6.dp))
                SegmentedControl(
                    options = listOf(480 to "480p", 720 to "720p", 1080 to "1080p", 2160 to "4K"),
                    selected = videoHeight,
                    onSelect = onVideoHeight,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
            }
        }
        if (!liquid) {
            ToggleRow(
                title = "Frosted glass",
                subtitle = "Soft blur behind cards and the sidebar",
                checked = frosted,
                onChange = onFrosted
            )
        }
        ToggleRow(
            title = "Liquid glass",
            subtitle = "Panels bend and blur the background; replaces frosted glass",
            checked = liquid,
            onChange = onLiquid
        )
        if (liquid) {
            ToggleRow(
                title = "Remove tint",
                subtitle = "Choose how much tint the glass keeps",
                checked = glassBlurOnly,
                onChange = onGlassBlurOnly
            )
            if (glassBlurOnly) {
                ToggleRow(
                    title = "Remove blur",
                    subtitle = "Clear glass that only bends the background",
                    checked = glassNoBlur,
                    onChange = onGlassNoBlur
                )
                TintSlider(glassTint, onGlassTint)
            }
            ToggleRow(
                title = "Glass outline",
                subtitle = "Lit rim around the glass panels",
                checked = glassOutline,
                onChange = onGlassOutline
            )
        }
        Spacer(Modifier.height(8.dp))
        AccentPicker(accent, onAccent)
        Spacer(Modifier.height(8.dp))
        GradientPicker(gradient, onGradient)
    }
}

/** How much shade clear glass keeps. The range matches what the settings store accepts. */
@Composable
private fun TintSlider(percent: Int, onChange: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Tint strength",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurface
            )
            Text(
                "$percent%",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = BrandPurple
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TintMark(filled = false, color = cs.onSurfaceVariant)
            Spacer(Modifier.width(14.dp))
            QuestSlider(percent, onChange, 0..80, Modifier.weight(1f))
            Spacer(Modifier.width(14.dp))
            TintMark(filled = true, color = cs.onSurfaceVariant)
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun QuestsCard(
    settings: Settings,
    onAutoRun: (Boolean) -> Unit,
    onAdjust: () -> Unit,
    onOrbsOnly: (Boolean) -> Unit,
    onNotify: (Boolean) -> Unit,
    onVerboseLog: (Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    AppCard(Modifier.fillMaxWidth()) {
        CardHeader(
            icon = AppIcons.Bolt,
            title = "Quests",
            subtitle = "How quests are picked and run.",
            tint = extra.gold
        )
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.7f))
        Spacer(Modifier.height(4.dp))
        // Laid out like the switch rows, so icons, text and controls line up.
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 9.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBadge(AppIcons.Clock, BrandPurple, size = 36.dp, iconSize = 17.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Run interval",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = cs.onSurface
                )
                Text(
                    "Every ${RunInterval.label(settings.intervalHours)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(12.dp))
            SoftButton(
                text = "Adjust",
                onClick = onAdjust,
                modifier = Modifier.width(64.dp),
                enabled = settings.autoRun,
                height = 30.dp,
                contentPadding = PaddingValues(0.dp),
                fontSize = 12.sp,
                shape = RoundedCornerShape(10.dp),
                tint = BrandPurple,
                containerColor = BrandPurple.copy(alpha = 0.10f),
                borderColor = BrandPurple.copy(alpha = 0.24f)
            )
        }
        HorizontalDivider(Modifier.padding(vertical = 2.dp), color = cs.outlineVariant.copy(alpha = 0.7f))
        ToggleRow(
            title = "Run automatically",
            subtitle = "Runs quests on a schedule while the app is open",
            checked = settings.autoRun,
            icon = AppIcons.Refresh,
            onChange = onAutoRun
        )
        HorizontalDivider(Modifier.padding(vertical = 2.dp), color = cs.outlineVariant.copy(alpha = 0.7f))
        ToggleRow(
            title = "Orb quests only",
            subtitle = "Skip quests that don't pay Orbs",
            checked = settings.orbsOnly,
            icon = AppIcons.Orb,
            iconTint = BrandPurple,
            onChange = onOrbsOnly
        )
        HorizontalDivider(Modifier.padding(vertical = 2.dp), color = cs.outlineVariant.copy(alpha = 0.7f))
        ToggleRow(
            title = "Notifications",
            subtitle = "When a quest is completed and for sign-in alerts",
            checked = settings.notify,
            icon = AppIcons.Bell,
            iconTint = extra.cyan,
            onChange = onNotify
        )
        HorizontalDivider(Modifier.padding(vertical = 2.dp), color = cs.outlineVariant.copy(alpha = 0.7f))
        ToggleRow(
            title = "Detailed log",
            subtitle = "Record requests, connection steps and progress. Tokens are never logged",
            checked = settings.verboseLog,
            icon = AppIcons.Terminal,
            iconTint = extra.violet,
            onChange = onVerboseLog
        )
    }
}

@Composable
private fun WebhookCard(hasWebhook: Boolean, onOpen: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    AppCard(Modifier.fillMaxWidth()) {
        CardHeader(
            icon = AppIcons.Message,
            title = "Discord webhook",
            subtitle = if (hasWebhook) {
                "A webhook is saved. Finished quests are posted to it."
            } else {
                "Optional: post finished quests to a channel of your server."
            },
            tint = extra.violet,
            trailing = {
                Pill(
                    text = if (hasWebhook) "Connected" else "Not set",
                    color = if (hasWebhook) extra.success else cs.onSurfaceVariant
                )
            }
        )
        Spacer(Modifier.height(14.dp))
        SoftButton(
            text = if (hasWebhook) "Replace or remove" else "Add webhook",
            onClick = onOpen,
            modifier = Modifier.fillMaxWidth(),
            height = 44.dp,
            icon = if (hasWebhook) AppIcons.Settings else AppIcons.Plus,
            tint = BrandPurple,
            containerColor = BrandPurple.copy(alpha = 0.09f),
            borderColor = BrandPurple.copy(alpha = 0.24f)
        )
    }
}

@Composable
private fun UpdatesCard(
    settings: Settings,
    update: com.xicilus.questmate.core.UpdateState,
    onCheckToggle: (Boolean) -> Unit,
    onCheckNow: () -> Unit,
    onUpdate: (com.xicilus.questmate.core.UpdateInfo) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    AppCard(Modifier.fillMaxWidth()) {
        CardHeader(
            icon = AppIcons.Refresh,
            title = "Updates",
            subtitle = "Keep QuestPilot up to date.",
            tint = extra.cyan,
            trailing = { Pill("v${Updater.currentVersion()}", BrandPurple) }
        )
        Spacer(Modifier.height(8.dp))
        ToggleRow(
            title = "Check for updates",
            subtitle = "Installed: ${Updater.currentVersion()}",
            checked = settings.checkUpdates,
            icon = AppIcons.Download,
            iconTint = extra.cyan,
            onChange = onCheckToggle
        )
        Spacer(Modifier.height(8.dp))
        UpdateControls(state = update, onCheck = onCheckNow, onUpdate = onUpdate)
    }
}

@Composable
private fun OpenSourceCard(onOpenRepository: () -> Unit, onLicense: () -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    AppCard(modifier.fillMaxWidth()) {
        CardHeader(
            icon = AppIcons.Code,
            title = "Open source",
            subtitle = "Free and open source under the GPL.",
            tint = extra.violet
        )
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "QuestPilot on GitHub",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = cs.onSurface
                )
                Text(
                    "Source code, issues and releases",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.8f))
        Row(
            Modifier
                .fillMaxWidth()
                .liquid(PillShape)
                .clip(PillShape)
                .clickable(onClick = onLicense)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "License",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = cs.onSurface
                )
                Text(
                    AppInfo.LICENSE_NAME,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
            Icon(
                AppIcons.ChevronRight,
                contentDescription = null,
                tint = cs.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.8f))
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.Top) {
            Icon(
                AppIcons.Shield,
                contentDescription = null,
                tint = extra.warning,
                modifier = Modifier.padding(top = 2.dp).size(18.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Third-party client: use at your own risk",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = cs.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "QuestPilot is not made or endorsed by Discord. Automating your account is against " +
                        "Discord's Terms of Service and can get it limited or banned.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
        }
        // Takes up any spare height, so the button sits at the bottom of the card.
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.height(14.dp))
        SoftButton(
            text = "Open repository",
            onClick = onOpenRepository,
            modifier = Modifier.fillMaxWidth(),
            height = 44.dp,
            icon = AppIcons.ExternalLink,
            tint = BrandPurple,
            containerColor = BrandPurple.copy(alpha = 0.08f),
            borderColor = BrandPurple.copy(alpha = 0.22f)
        )
    }
}

@Composable
private fun AccountCard(profile: Profile?, onLogin: () -> Unit, onSignOut: () -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    AppCard(modifier.fillMaxWidth(), stretch = true) {
        CardHeader(
            icon = AppIcons.Users,
            title = "Account",
            subtitle = "The Discord account QuestPilot is using.",
            tint = BrandPurple
        )
        Spacer(Modifier.height(14.dp))
        if (profile != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AccountAvatar(profile.username, size = 42.dp, highlighted = true, avatarUrl = profile.avatarUrl())
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "Signed in as ${profile.username}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Dot(extra.success, 6)
                        Spacer(Modifier.width(5.dp))
                        Text(
                            "Active account",
                            style = MaterialTheme.typography.labelSmall,
                            color = extra.success
                        )
                    }
                }
            }
        } else {
            Text(
                "Not signed in",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(14.dp))
        SoftButton(
            text = if (profile != null) "Add account" else "Connect Discord",
            onClick = onLogin,
            modifier = Modifier.fillMaxWidth(),
            height = 44.dp,
            icon = AppIcons.Plus,
            tint = BrandPurple,
            containerColor = BrandPurple.copy(alpha = 0.10f),
            borderColor = BrandPurple.copy(alpha = 0.25f)
        )
        if (profile != null) {
            Spacer(Modifier.height(8.dp))
            SoftButton(
                text = "Sign out & delete token",
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth(),
                height = 42.dp,
                icon = AppIcons.Power,
                tint = cs.error,
                containerColor = cs.error.copy(alpha = 0.07f),
                borderColor = cs.error.copy(alpha = 0.20f)
            )
        }
    }
}

@Composable
private fun SavedAccountsCard(
    accounts: List<Profile>,
    profile: Profile?,
    running: Boolean,
    onSwitch: (Profile) -> Unit,
    onRemove: (Profile) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    AppCard(modifier.fillMaxWidth(), stretch = true) {
        CardHeader(
            icon = AppIcons.Users,
            title = "Saved accounts",
            subtitle = "${accounts.size} saved on this device",
            tint = extra.violet
        )
        Spacer(Modifier.height(8.dp))
        accounts.forEachIndexed { index, account ->
            val active = account.id == profile?.id
            if (index > 0) {
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.6f))
            }
            Row(
                // Even space all round the avatar, so it sits neatly inside the pill's rounded end.
                Modifier.fillMaxWidth().padding(vertical = 4.dp).liquid(PillShape).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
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
                        Dot(if (active) extra.success else cs.onSurfaceVariant, 5)
                        Spacer(Modifier.width(5.dp))
                        Text(
                            if (active) "Active" else "Saved",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) extra.success else cs.onSurfaceVariant
                        )
                    }
                }
                if (!active) {
                    Spacer(Modifier.width(6.dp))
                    SoftButton(
                        text = "Switch",
                        onClick = { onSwitch(account) },
                        enabled = !running,
                        height = 32.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        fontSize = 12.sp,
                        shape = RoundedCornerShape(10.dp),
                        tint = BrandPurple,
                        containerColor = BrandPurple.copy(alpha = 0.11f),
                        borderColor = BrandPurple.copy(alpha = 0.24f)
                    )
                    Spacer(Modifier.width(4.dp))
                    SoftButton(
                        text = "Remove",
                        onClick = { onRemove(account) },
                        enabled = !running,
                        height = 32.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        fontSize = 12.sp,
                        shape = RoundedCornerShape(10.dp),
                        tint = cs.error,
                        containerColor = cs.error.copy(alpha = 0.08f),
                        borderColor = cs.error.copy(alpha = 0.22f)
                    )
                }
            }
        }
        if (running) {
            Spacer(Modifier.height(4.dp))
            Text(
                "Stop the run before switching accounts.",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TokenNote() {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            AppIcons.Shield,
            contentDescription = null,
            tint = cs.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp).size(15.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            "Your token is stored encrypted on this PC and is only sent to Discord.",
            style = MaterialTheme.typography.labelSmall,
            lineHeight = 17.sp,
            color = cs.onSurfaceVariant
        )
    }
}
