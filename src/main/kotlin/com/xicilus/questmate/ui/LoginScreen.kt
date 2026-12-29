package com.xicilus.questmate.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.xicilus.questmate.DesktopViewModel
import com.xicilus.questmate.core.DiscordBridge
import com.xicilus.questmate.core.DiscordConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun isLoggedInUrl(url: String): Boolean {
    val path = runCatching { java.net.URI(url).path }.getOrNull().orEmpty()
    return path.startsWith("/channels") || path.startsWith("/app") || path.startsWith("/library")
}

@Composable
fun LoginScreen(vm: DesktopViewModel, onClose: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val accepted by vm.disclaimerAccepted.collectAsState()
    var paste by remember { mutableStateOf(false) }
    var app by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var web by remember { mutableStateOf<DiscordWebView?>(null) }
    var checking by remember { mutableStateOf(false) }
    var signedIn by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var pageReady by remember { mutableStateOf(false) }

    // Once the user is past the login page, ask it for the token. The heavy /app boot can keep the
    // load worker busy long after the session (and its token) already exists, so don't wait for 100%.
    LaunchedEffect(accepted, paste, app) {
        if (!accepted || paste || app) return@LaunchedEffect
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
                vm.signIn(token, DiscordConfig.Identity.WEB) { problem ->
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

    Surface(Modifier.fillMaxSize(), color = cs.background, contentColor = cs.onBackground) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Close") }
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(DiscordMark, contentDescription = null, tint = DiscordBlurple, modifier = Modifier.size(18.dp))
                        HSpace(6)
                        Text("Connect Discord", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        when {
                            paste -> "Paste a token"
                            app -> "Sign in through the Discord app"
                            else -> "Sign in on Discord's own page"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
                if (!paste && !app) {
                    Box {
                        IconButton(onClick = { menuOpen = true }, enabled = accepted) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Back") },
                                enabled = web?.canGoBack() == true,
                                onClick = { menuOpen = false; web?.history(-1) }
                            )
                            DropdownMenuItem(
                                text = { Text("Forward") },
                                enabled = web?.canGoForward() == true,
                                onClick = { menuOpen = false; web?.history(1) }
                            )
                            DropdownMenuItem(
                                text = { Text("Reload") },
                                enabled = web != null,
                                onClick = { menuOpen = false; error = null; web?.reload() }
                            )
                        }
                    }
                }
            }
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = app, onClick = { app = true; paste = false }, label = { Text("Discord app") })
                FilterChip(selected = !paste && !app, onClick = { paste = false; app = false }, label = { Text("Web") })
                FilterChip(selected = paste, onClick = { paste = true; app = false }, label = { Text("Paste token") })
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Warning,
                    contentDescription = null,
                    tint = cs.error,
                    modifier = Modifier.size(14.dp)
                )
                HSpace(6)
                Text(
                    "Unofficial tool — quest automation may violate Discord's Terms of Service and " +
                        "could lead to account suspension or ban. Use at your own risk.",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.error
                )
            }

            if (paste) {
                PasteToken(vm, enabled = accepted, onDone = onClose)
            } else if (app) {
                DiscordAppSignIn(vm, enabled = accepted, onDone = onClose)
            } else {
                val w = remember { DiscordWebView.obtain().also { web = it } }
                UrlBar(w.url)
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = null,
                        tint = LocalExtra.current.success,
                        modifier = Modifier.size(12.dp)
                    )
                    HSpace(6)
                    Text(
                        "Discord's official page — your password goes only to Discord, never to QuestPilot",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Warning,
                        contentDescription = null,
                        tint = Color(0xFFFFC107),
                        modifier = Modifier.size(14.dp)
                    )
                    HSpace(6)
                    Text(
                        "Play-a-game quests need a Discord desktop session — they're skipped on web " +
                            "sign-in unless the Discord app on this PC is logged into the same account.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFFFC107)
                    )
                }
                Box(Modifier.fillMaxWidth().height(3.dp).padding(horizontal = 16.dp)) {
                    if (w.progress in 1..99) {
                        LinearProgressIndicator(progress = { w.progress / 100f }, modifier = Modifier.fillMaxWidth())
                    }
                }
                Box(Modifier.weight(1f).fillMaxSize()) {
                    val comp = w.component
                    if (accepted && comp != null) {
                        SwingPanel(factory = { comp }, modifier = Modifier.fillMaxSize())
                    }
                    if (!pageReady && w.failed == null) {
                        DiscordLoading(w.progress)
                    }
                    w.failed?.let { msg ->
                        Column(
                            Modifier.fillMaxSize().background(cs.background).padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("Page didn't load", style = MaterialTheme.typography.titleMedium)
                            Text(msg, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            Button(
                                onClick = { w.reload() },
                                modifier = Modifier.padding(top = 16.dp)
                            ) { Text("Retry") }
                        }
                    }
                }
                Text(
                    error ?: when {
                        checking -> "Checking your sign-in…"
                        signedIn -> "Signed in. Finishing up, this closes by itself. Please wait."
                        else -> "Log in as usual. This closes by itself when it's done."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (error != null) cs.error else cs.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
    }

    if (!accepted) {
        DisclaimerDialog(onProceed = { vm.acceptDisclaimer() }, onExit = onClose)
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

    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(cs.surfaceVariant)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            if (secure || url.isEmpty()) Icons.Default.Lock else Icons.Default.Warning,
            contentDescription = if (secure) "Secure connection" else "Not secure",
            tint = if (secure || url.isEmpty()) extra.success else extra.warning,
            modifier = Modifier.size(16.dp)
        )
        HSpace(8)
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
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Branded wait screen shown over the WebView while Discord's page is still loading. */
@Composable
private fun DiscordLoading(progress: Int) {
    val cs = MaterialTheme.colorScheme
    val transition = rememberInfiniteTransition(label = "discordLoading")
    val pulse by transition.animateFloat(
        initialValue = 0.82f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    val glow by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
        label = "glow"
    )
    Box(Modifier.fillMaxSize().background(cs.background)) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(DiscordBlurple.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(size.width / 2f, size.height * 0.3f),
                    radius = size.minDimension * 0.95f
                )
            )
        }
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                DiscordGradientMark,
                contentDescription = null,
                tint = Color.Unspecified,
                modifier = Modifier.size(88.dp).graphicsLayer {
                    scaleX = pulse
                    scaleY = pulse
                    alpha = glow
                }
            )
            VSpace(20)
            Text(
                "Discord login is loading",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            VSpace(6)
            Text(
                if (progress > 0) "First load can take a moment · $progress%" else "First load can take a moment",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PasteToken(vm: DesktopViewModel, enabled: Boolean, onDone: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var token by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            "Paste the token of the account you want to use. It is checked with Discord, then stored encrypted on this device. " +
                "It is only ever sent to Discord's servers — nowhere else.",
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant
        )
        VSpace(12)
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
            modifier = Modifier.fillMaxWidth()
        )
        VSpace(12)
        Button(
            onClick = {
                busy = true
                vm.signIn(token, DiscordConfig.Identity.WEB) { problem ->
                    busy = false
                    if (problem == null) onDone() else error = problem
                }
            },
            enabled = enabled && token.isNotBlank() && !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(14.dp)
        ) { Text(if (busy) "Checking…" else "Connect") }
    }
}

/**
 * Sign-in via the real Discord desktop app: reads the session token straight out of the Discord
 * app's own local storage on this PC — a genuine desktop session, so every quest type works.
 */
@Composable
private fun DiscordAppSignIn(vm: DesktopViewModel, enabled: Boolean, onDone: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            "Recommended — the most reliable, hassle-free sign-in. Reads the session token from the " +
                "Discord desktop app already installed on this PC — the real desktop client's own " +
                "sign-in, so every quest type works. Sign in to Discord first if you haven't.\n\n" +
                "Your account is safe: QuestPilot only reads the token locally on this device — it is " +
                "never sent anywhere except Discord's own servers, and QuestPilot cannot see your " +
                "password or take any action in your account.",
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant
        )
        VSpace(12)
        Button(
            onClick = {
                busy = true
                error = null
                status = "Reading Discord's saved session…"
                scope.launch {
                    val candidates = withContext(Dispatchers.IO) { DiscordBridge.tokens { status = it } }
                    if (candidates.isEmpty()) {
                        busy = false
                        error = status ?: "No Discord session found"
                        return@launch
                    }
                    status = "Found ${candidates.size} session(s) — checking with Discord…"
                    // Try each saved token newest-first until Discord accepts one.
                    fun tryNext(i: Int) {
                        if (i >= candidates.size) {
                            busy = false
                            error = "Discord rejected every saved session — sign in to the Discord app again"
                            return
                        }
                        vm.signIn(candidates[i], DiscordConfig.Identity.DESKTOP) { problem ->
                            if (problem == null) onDone() else tryNext(i + 1)
                        }
                    }
                    tryNext(0)
                }
            },
            enabled = enabled && !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(14.dp)
        ) { Text(if (busy) "Checking…" else "Use my Discord app sign-in") }
        status?.let {
            VSpace(10)
            Text(it, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        error?.let {
            VSpace(10)
            Text(it, style = MaterialTheme.typography.bodySmall, color = cs.error)
        }
    }
}

@Composable
private fun DisclaimerDialog(onProceed: () -> Unit, onExit: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val points = listOf(
        "Unofficial app" to "QuestPilot is an independent, open-source project. It is not affiliated with, " +
            "endorsed by or sponsored by Discord Inc.",
        "Use at your own risk" to "Automating quests may go against Discord's Terms of Service. Discord can " +
            "restrict or ban accounts at its discretion, and you are solely responsible for what happens to yours.",
        "Your sign-in" to "You sign in on Discord's own page, paste a token, or let QuestPilot read the " +
            "session already saved by the Discord desktop app on this PC. The token is kept encrypted " +
            "on this device and sent only to Discord's servers. It is never sent anywhere else, and " +
            "QuestPilot cannot see your password. Never share your token with anyone.",
        "No warranty" to "Provided “as is” under the GNU GPL v3, without any warranty. It can stop working at " +
            "any time if Discord changes."
    )
    AlertDialog(
        onDismissRequest = onExit,
        title = { Text("Before you continue") },
        text = {
            Column(
                Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                points.forEach { (head, body) ->
                    Column {
                        Text(head, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(body, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onProceed) { Text("I understand, continue") } },
        dismissButton = { TextButton(onClick = onExit) { Text("Exit") } }
    )
}
