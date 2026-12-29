package com.xicilus.questmate.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xicilus.questmate.DesktopViewModel
import com.xicilus.questmate.core.DiscordApi
import com.xicilus.questmate.core.DiscordBridge
import com.xicilus.questmate.data.Profile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SignInMode(val label: String, val icon: ImageVector) {
    WEB("Sign in", AppIcons.Shield),
    PASTE("Paste token", AppIcons.Lock),
    APP("Discord app", AppIcons.Monitor)
}

private fun isLoggedInUrl(url: String): Boolean {
    val path = runCatching { java.net.URI(url).path }.getOrNull().orEmpty()
    return path.startsWith("/channels") || path.startsWith("/app") || path.startsWith("/library")
}

@Composable
fun LoginScreen(vm: DesktopViewModel, onClose: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    val accepted by vm.disclaimerAccepted.collectAsState()
    var mode by remember { mutableStateOf(SignInMode.WEB) }
    var error by remember { mutableStateOf<String?>(null) }
    var web by remember { mutableStateOf<DiscordWebView?>(null) }
    var checking by remember { mutableStateOf(false) }
    var signedIn by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var pageReady by remember { mutableStateOf(false) }

    // Once the user is past the login page, ask it for the token. The heavy /app boot can keep the
    // load worker busy long after the session (and its token) already exists, so don't wait for 100%.
    LaunchedEffect(accepted, mode) {
        if (!accepted || mode != SignInMode.WEB) return@LaunchedEffect
        var lastTried = ""
        while (true) {
            delay(1000)
            val w = web ?: continue
            if (!w.ready) continue // CEF not up yet — don't block the UI on it
            w.ensureLoginPage()
            // Keep the page alive as a real Discord session — Discord now revokes tokens whose
            // issuing web session goes away, so the page must NOT be unloaded or gateway-blocked.
            // Reveal the page as soon as Chromium shows anything real — Discord's SPA keeps the load
            // worker busy long after it's already interactive, so don't wait for 100%.
            if (w.progress >= 100 || (w.component != null && w.url.startsWith("http"))) pageReady = true
            if (!isLoggedInUrl(w.url) || w.failed != null) {
                signedIn = false
                continue
            }
            signedIn = true
            if (checking) continue
            w.requestToken() // asks the page to park its token in the title; read back below
            val token = w.readToken()
            if (token.length > 20 && token != lastTried) {
                lastTried = token
                checking = true
                // No unload(): the token stays bound to this live Discord session.
                vm.signIn(token) { problem ->
                    checking = false
                    if (problem == null) {
                        onClose()
                    } else {
                        error = problem
                    }
                }
            }
        }
    }

    Box(Modifier.fillMaxSize().background(cs.background)) {
        QuestBackdrop(modifier = Modifier.matchParentSize())
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp)
                .padding(top = 20.dp, bottom = 22.dp)
        ) {
            // ── Header ─────────────────────────────────────────────────────────────
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                QuestPilotMark(44.dp, RoundedCornerShape(14.dp))
                Spacer(Modifier.width(13.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Connect Discord",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface
                        )
                        Spacer(Modifier.width(10.dp))
                        Pill(
                            text = when (mode) {
                                SignInMode.WEB -> "Official Discord page"
                                SignInMode.PASTE -> "Paste token"
                                SignInMode.APP -> "Discord app"
                            },
                            color = if (mode == SignInMode.WEB) Color(0xFF8B93FF) else BrandPurple
                        )
                    }
                    Text(
                        when (mode) {
                            SignInMode.PASTE -> "Paste a token from the account you want to use"
                            SignInMode.APP -> "Import the account(s) saved in the Discord app"
                            SignInMode.WEB -> "Sign in on Discord's own page"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant
                    )
                }
                if (mode == SignInMode.WEB) {
                    Box {
                        SoftIconButton(
                            icon = AppIcons.More,
                            contentDescription = "More options",
                            onClick = { menuOpen = true },
                            enabled = accepted,
                            size = 42.dp,
                            iconSize = 20.dp,
                            shape = RoundedCornerShape(12.dp),
                            containerColor = cs.surfaceContainerHigh
                        )
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Back") },
                                leadingIcon = {
                                    Icon(Icons.Default.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                enabled = web?.canGoBack() == true,
                                onClick = { menuOpen = false; web?.history(-1) }
                            )
                            DropdownMenuItem(
                                text = { Text("Forward") },
                                leadingIcon = {
                                    Icon(Icons.Default.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                enabled = web?.canGoForward() == true,
                                onClick = { menuOpen = false; web?.history(1) }
                            )
                            DropdownMenuItem(
                                text = { Text("Reload") },
                                leadingIcon = {
                                    Icon(AppIcons.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                enabled = web != null,
                                onClick = { menuOpen = false; error = null; web?.reload() }
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                }
                SoftButton(
                    text = "Close",
                    onClick = onClose,
                    icon = Icons.Default.Close,
                    height = 42.dp,
                    shape = RoundedCornerShape(12.dp),
                    tint = cs.onSurface,
                    containerColor = cs.surfaceContainerHigh,
                    borderColor = cs.outlineVariant
                )
            }
            Spacer(Modifier.height(16.dp))

            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val wide = maxWidth >= 980.dp
                Row(
                    Modifier
                        .align(Alignment.Center)
                        .widthIn(max = 1320.dp)
                        .fillMaxWidth()
                        .fillMaxHeight(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    if (wide) {
                        SignInRail(
                            mode = mode,
                            onModeChange = { mode = it },
                            modifier = Modifier.width(330.dp).fillMaxHeight()
                        )
                    }

                    // Main panel: webview or token paste.
                    val panelShape = RoundedCornerShape(14.dp)
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(panelShape)
                            .background(cs.surface)
                            .border(1.dp, cs.outlineVariant, panelShape)
                            .padding(16.dp)
                    ) {
                        Column(Modifier.fillMaxSize()) {
                            if (!wide) {
                                SegmentedControl(
                                    options = SignInMode.entries.map { it to it.label },
                                    selected = mode,
                                    onSelect = { mode = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    icons = SignInMode.entries.associateWith { it.icon }
                                )
                                Spacer(Modifier.height(12.dp))
                            }
                            when (mode) {
                                SignInMode.PASTE -> PasteToken(vm, enabled = accepted, onDone = onClose, modifier = Modifier.weight(1f))
                                SignInMode.APP -> DiscordAppPanel(vm, enabled = accepted, modifier = Modifier.weight(1f))
                                SignInMode.WEB -> {
                                val w = remember { DiscordWebView.obtain().also { web = it } }
                                // Free the CEF browser when the sign-in page leaves the screen —
                                // request context (session cookies) stays alive for the token.
                                DisposableEffect(w) { onDispose { w.closeBrowser() } }
                                Column(Modifier.fillMaxSize()) {
                                    UrlBar(w.url)
                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            AppIcons.Lock,
                                            contentDescription = null,
                                            tint = extra.success,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            "Discord's official page — your password goes only to Discord, never to QuestPilot",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cs.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Box(Modifier.fillMaxWidth().height(3.dp)) {
                                        if (w.progress in 1..99) {
                                            LinearProgressIndicator(
                                                progress = { w.progress / 100f },
                                                modifier = Modifier.fillMaxWidth(),
                                                color = BrandPurple,
                                                trackColor = cs.surfaceVariant
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))

                                    val pageShape = RoundedCornerShape(16.dp)
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                            .clip(pageShape)
                                            .background(cs.surfaceContainerLowest)
                                            .border(1.dp, cs.outlineVariant.copy(alpha = 0.7f), pageShape)
                                    ) {
                                        val comp = w.component
                                        if (accepted && comp != null) {
                                            SwingPanel(factory = { comp }, modifier = Modifier.fillMaxSize())
                                        }
                                        if (!pageReady && w.failed == null) {
                                            DiscordLoading(w.progress)
                                        }
                                        w.failed?.let { msg ->
                                            Column(
                                                Modifier
                                                    .fillMaxSize()
                                                    .background(cs.background)
                                                    .padding(24.dp),
                                                verticalArrangement = Arrangement.Center,
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                IconBadge(AppIcons.Alert, cs.error, size = 54.dp, shapeRadius = 17.dp, iconSize = 25.dp)
                                                Spacer(Modifier.height(16.dp))
                                                Text(
                                                    "Page didn't load",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = cs.onSurface
                                                )
                                                Spacer(Modifier.height(6.dp))
                                                Text(
                                                    msg,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = cs.onSurfaceVariant,
                                                    textAlign = TextAlign.Center
                                                )
                                                Spacer(Modifier.height(16.dp))
                                                GradientButton(
                                                    text = "Retry",
                                                    onClick = { w.reload() },
                                                    icon = AppIcons.Refresh,
                                                    height = 42.dp,
                                                    shape = RoundedCornerShape(12.dp),
                                                    contentPadding = PaddingValues(horizontal = 22.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))

                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        LiveDot(
                                            color = when {
                                                error != null -> cs.error
                                                checking -> extra.warning
                                                signedIn -> extra.success
                                                else -> BrandPurple
                                            },
                                            pulsing = error == null && (checking || signedIn),
                                            modifier = Modifier.size(10.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            error ?: when {
                                                checking -> "Checking your sign-in…"
                                                signedIn -> "Signed in. Finishing up, this closes by itself. Please wait."
                                                else -> "Log in as usual. This closes by itself when it's done."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (error != null) cs.error else cs.onSurfaceVariant
                                        )
                                    }
                                }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (!accepted) {
        DisclaimerDialog(onProceed = { vm.acceptDisclaimer() }, onExit = onClose)
    }
}

@Composable
private fun SignInRail(
    mode: SignInMode,
    onModeChange: (SignInMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .liquid(shape)
            .clip(shape)
            .background(cs.surface)
            .border(1.dp, cs.outlineVariant, shape)
            .padding(22.dp)
    ) {
        SegmentedControl(
            options = SignInMode.entries.map { it to it.label },
            selected = mode,
            onSelect = onModeChange,
            modifier = Modifier.fillMaxWidth(),
            icons = SignInMode.entries.associateWith { it.icon }
        )
        Spacer(Modifier.height(26.dp))
        Box(
            Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(DiscordBlurple),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                DiscordLogoMark,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(36.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "Link your Discord account",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = cs.onSurface
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Sign in on Discord's own page, paste a token, or import the Discord app. QuestPilot connects, runs your quests and finishes the login by itself.",
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        RailPoint(
            icon = AppIcons.Shield,
            tint = extra.success,
            title = "Official Discord page",
            body = "Your password goes only to Discord, never to QuestPilot."
        )
        Spacer(Modifier.height(16.dp))
        RailPoint(
            icon = AppIcons.Lock,
            tint = BrandPurpleBright,
            title = "Encrypted on this device",
            body = "The session token is stored encrypted and only sent to Discord's servers."
        )
        Spacer(Modifier.height(16.dp))
        RailPoint(
            icon = AppIcons.Sparkles,
            tint = extra.cyan,
            title = "Hands-free finish",
            body = "Once you're signed in, QuestPilot connects and returns to the dashboard."
        )
        Spacer(Modifier.weight(1f))
        Row(
            Modifier
                .fillMaxWidth()
                .liquid(PillShape)
                .clip(PillShape)
                .background(cs.surfaceVariant)
                .border(1.dp, cs.outlineVariant, PillShape)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                AppIcons.Info,
                contentDescription = null,
                tint = cs.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "Never share your token with anyone.",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RailPoint(icon: ImageVector, tint: Color, title: String, body: String) {
    val cs = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.Top) {
        IconBadge(icon, tint, size = 36.dp, shapeRadius = 11.dp, iconSize = 17.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface
            )
            Spacer(Modifier.height(2.dp))
            Text(
                body,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
        }
    }
}

/** Read-only address bar: lock + host (bold) + path. Query strings are hidden. */
@Composable
private fun UrlBar(url: String) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    val uri = remember(url) { runCatching { java.net.URI(url) }.getOrNull() }
    val host = uri?.host.orEmpty()
    val secure = uri?.scheme == "https"
    val path = uri?.path.orEmpty().let { if (it == "/") "" else it }
    val barShape = PillShape

    Row(
        Modifier
            .fillMaxWidth()
            .liquid(barShape)
            .clip(barShape)
            .background(cs.surfaceVariant)
            .border(1.dp, cs.outlineVariant.copy(alpha = 0.7f), barShape)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            if (secure || url.isEmpty()) AppIcons.Lock else AppIcons.Alert,
            contentDescription = if (secure) "Secure connection" else "Not secure",
            tint = if (secure || url.isEmpty()) extra.success else extra.warning,
            modifier = Modifier.size(15.dp)
        )
        Spacer(Modifier.width(9.dp))
        Text(
            if (host.isEmpty()) {
                buildAnnotatedString { withStyle(SpanStyle(color = cs.onSurfaceVariant)) { append("Loading…") } }
            } else {
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = cs.onSurface)) { append(host) }
                    withStyle(SpanStyle(color = cs.onSurfaceVariant)) { append(path) }
                }
            },
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (host.isNotEmpty()) {
            Spacer(Modifier.width(10.dp))
            if (secure) {
                Pill("HTTPS", extra.success)
            } else {
                Pill("Not secure", extra.warning, icon = AppIcons.Alert)
            }
        }
    }
}

/** Branded wait screen shown over the WebView while Discord's page is still loading. */
@Composable
private fun DiscordLoading(progress: Int) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    val transition = rememberInfiniteTransition(label = "discordLoading")
    val pulse by transition.animateFloat(
        initialValue = 0.86f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    val glow by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
        label = "glow"
    )
    Box(Modifier.fillMaxSize().background(cs.background)) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier
                    .size(104.dp)
                    .clip(CircleShape)
                    .background(DiscordBlurple.copy(alpha = 0.10f))
                    .border(1.dp, DiscordBlurple.copy(alpha = 0.24f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    DiscordLogoMark,
                    contentDescription = null,
                    tint = Color.Unspecified,
                    modifier = Modifier
                        .size(58.dp)
                        .graphicsLayer {
                            scaleX = pulse
                            scaleY = pulse
                            alpha = glow
                        }
                )
            }
            Spacer(Modifier.height(22.dp))
            Text(
                "Discord login is loading",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface
            )
            Spacer(Modifier.height(8.dp))
            Pill(
                text = if (progress > 0) "First load can take a moment · $progress%" else "First load can take a moment",
                color = if (progress > 0) BrandPurple else extra.violet
            )
        }
    }
}

@Composable
private fun PasteToken(vm: DesktopViewModel, enabled: Boolean, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    var token by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 540.dp).fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
            IconBadge(AppIcons.Lock, BrandPurple, size = 52.dp, shapeRadius = 16.dp, iconSize = 24.dp)
            Spacer(Modifier.height(16.dp))
            Text(
                "Paste a token",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Paste the token of the account you want to use. It is checked with Discord, then stored encrypted on this device. " +
                    "It is only ever sent to Discord's servers — nowhere else.",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = token,
                onValueChange = {
                    token = it
                    error = null
                },
                label = { Text("Token") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                shape = PillShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = BrandPurple,
                    focusedLabelColor = BrandPurple,
                    cursorColor = BrandPurple,
                    unfocusedBorderColor = cs.outlineVariant,
                    focusedContainerColor = cs.surfaceVariant.copy(alpha = 0.55f),
                    unfocusedContainerColor = cs.surfaceVariant.copy(alpha = 0.55f)
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            GradientButton(
                text = if (busy) "Checking…" else "Connect",
                onClick = {
                    busy = true
                    vm.signIn(token) { problem ->
                        busy = false
                        if (problem == null) onDone() else error = problem
                    }
                },
                enabled = enabled && token.isNotBlank() && !busy,
                modifier = Modifier.fillMaxWidth(),
                height = 48.dp,
                shape = RoundedCornerShape(14.dp),
                icon = if (busy) AppIcons.Refresh else AppIcons.Lock
            )
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    AppIcons.Shield,
                    contentDescription = null,
                    tint = extra.success,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    "Stored encrypted on this device and only sent to Discord",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant
                )
            }
        }
    }
}

private data class FoundSession(val token: String, val profile: Profile?, val problem: String?)

/**
 * "Discord app" sign-in: reads the session tokens the real Discord desktop app keeps in its local
 * storage (see [DiscordBridge]), asks Discord who each belongs to, and imports the ones picked.
 * The token never leaves this device except to Discord's own servers.
 */
@Composable
private fun DiscordAppPanel(vm: DesktopViewModel, enabled: Boolean, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    val accounts by vm.accounts.collectAsState()
    val savedIds = remember(accounts) { accounts.mapTo(HashSet()) { it.id } }

    var scanning by remember { mutableStateOf(true) }
    var sessions by remember { mutableStateOf<List<FoundSession>>(emptyList()) }
    var scanNote by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(-1) }
    var queue by remember { mutableStateOf<List<Int>>(emptyList()) }
    var importErrors by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }

    LaunchedEffect(Unit) {
        val tokens = withContext(Dispatchers.IO) {
            DiscordBridge.tokens { msg -> scanNote = msg }
        }
        val probed = withContext(Dispatchers.IO) {
            tokens.map { t ->
                val me = runCatching { DiscordApi(t, null).me() }.getOrNull()
                FoundSession(t, me, if (me == null) "Discord didn't accept this session" else null)
            }
        }
        // Several stored sessions can belong to the same account — keep one per user id.
        val seen = HashSet<String>()
        sessions = probed.filter { s ->
            val id = s.profile?.id
            id == null || seen.add(id)
        }
        scanning = false
    }

    fun importIndex(i: Int) {
        val s = sessions.getOrNull(i) ?: return
        val p = s.profile ?: return
        if (savedIds.contains(p.id)) return
        if (importing >= 0) {
            if (i !in queue) queue = queue + i
            return
        }
        importing = i
        importErrors = importErrors - i
        vm.signIn(s.token) { problem ->
            importing = -1
            if (problem != null) importErrors = importErrors + (i to problem)
            val next = queue.firstOrNull()
            queue = queue.drop(1)
            if (next != null) importIndex(next)
        }
    }

    val eligible = sessions.indices.filter { i ->
        val p = sessions[i].profile
        p != null && !savedIds.contains(p.id)
    }

    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 540.dp).fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
            IconBadge(AppIcons.Monitor, BrandPurple, size = 52.dp, shapeRadius = 16.dp, iconSize = 24.dp)
            Spacer(Modifier.height(16.dp))
            Text(
                "Import from the Discord app",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Reads the accounts already signed in to the Discord desktop app on this PC. " +
                    "Each session is checked with Discord, then stored encrypted — it is only ever sent to Discord's servers.",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))

            if (scanning) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        AppIcons.Refresh,
                        contentDescription = null,
                        tint = BrandPurple,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        scanNote ?: "Reading Discord's local storage…",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            } else if (sessions.isEmpty()) {
                Text(
                    scanNote ?: "No saved Discord session found — sign in to the Discord app first.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
            } else {
                val listShape = RoundedCornerShape(14.dp)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(listShape)
                        .background(cs.surfaceVariant.copy(alpha = 0.55f))
                        .border(1.dp, cs.outlineVariant.copy(alpha = 0.7f), listShape)
                ) {
                    sessions.forEachIndexed { i, s ->
                        val p = s.profile
                        val added = p != null && savedIds.contains(p.id)
                        val busy = importing == i || i in queue
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconBadge(
                                AppIcons.Monitor,
                                if (added) extra.success else BrandPurple,
                                size = 34.dp,
                                shapeRadius = 10.dp,
                                iconSize = 16.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    p?.username ?: "Unreadable session",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = cs.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    when {
                                        added -> "Already added"
                                        p == null -> s.problem ?: "Discord didn't accept this session"
                                        else -> "Saved in the Discord app"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (p == null) cs.error else cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                importErrors[i]?.let {
                                    Text(it, style = MaterialTheme.typography.labelSmall, color = cs.error, maxLines = 2)
                                }
                            }
                            if (added) {
                                Pill("Added", extra.success)
                            } else if (p != null) {
                                TextButton(
                                    onClick = { importIndex(i) },
                                    enabled = enabled && !busy
                                ) {
                                    Text(if (busy) "…" else "Import")
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                GradientButton(
                    text = if (eligible.isEmpty()) "All accounts added" else "Import all (${eligible.size})",
                    onClick = { eligible.forEach { importIndex(it) } },
                    enabled = enabled && !scanning && eligible.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                    height = 46.dp,
                    shape = RoundedCornerShape(14.dp),
                    icon = AppIcons.Download
                )
            }

            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    AppIcons.Shield,
                    contentDescription = null,
                    tint = extra.success,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    "Discord app must be installed and signed in on this PC",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun DisclaimerDialog(onProceed: () -> Unit, onExit: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val points = listOf(
        "Unofficial app" to "QuestPilot is an independent, open-source project. It is not affiliated with, " +
            "endorsed by or sponsored by Discord Inc.",
        "Use at your own risk" to "Automating quests may go against Discord's Terms of Service. Discord can " +
            "restrict or ban accounts at its discretion, and you are solely responsible for what happens to yours.",
        "Your sign-in" to "You sign in on Discord's own page, or paste a token. The session token is kept " +
            "encrypted on this device and sent only to Discord's servers. Never share it with anyone.",
        "No warranty" to "Provided “as is” under the GNU GPL v3, without any warranty. It can stop working at " +
            "any time if Discord changes."
    )
    AlertDialog(
        onDismissRequest = onExit,
        shape = RoundedCornerShape(24.dp),
        containerColor = cs.surfaceContainerHigh,
        titleContentColor = cs.onSurface,
        textContentColor = cs.onSurfaceVariant,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(AppIcons.Shield, BrandPurple, size = 40.dp, shapeRadius = 12.dp, iconSize = 20.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        "Before you continue",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface
                    )
                    Text(
                        "A quick notice about using QuestPilot",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                Modifier
                    .widthIn(max = 500.dp)
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                points.forEach { (head, body) ->
                    val cardShape = RoundedCornerShape(14.dp)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(cs.surfaceContainerLow)
                            .border(1.dp, cs.outlineVariant.copy(alpha = 0.7f), cardShape)
                            .padding(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            Modifier
                                .padding(top = 6.dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(BrandPurple)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                head,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurface
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(body, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {
            GradientButton(
                text = "I understand, continue",
                onClick = onProceed,
                height = 42.dp,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 20.dp),
                fontSize = 13.sp
            )
        },
        dismissButton = {
            TextButton(onClick = onExit) {
                Text("Exit", color = cs.onSurfaceVariant)
            }
        }
    )
}
