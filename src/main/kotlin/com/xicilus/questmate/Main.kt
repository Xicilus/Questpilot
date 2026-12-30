package com.xicilus.questmate

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.isTraySupported
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.awt.Dimension
import com.xicilus.questmate.core.ClientConfig
import com.xicilus.questmate.core.Connectivity
import com.xicilus.questmate.core.DeviceProfile
import com.xicilus.questmate.core.DiscordLocale
import com.xicilus.questmate.core.Notifier
import com.xicilus.questmate.core.RunBus
import com.xicilus.questmate.data.Store
import com.xicilus.questmate.ui.AppRoot
import com.xicilus.questmate.ui.QuestTheme

fun main() {
    // Skiko's default Direct3D backend renders blurry text on Windows; OpenGL is sharper there.
    // Still overridable via -Dskiko.renderApi=... or SKIKO_RENDER_API=...
    if (System.getProperty("os.name").lowercase().contains("win") &&
        System.getProperty("skiko.renderApi") == null &&
        System.getenv("SKIKO_RENDER_API") == null
    ) {
        System.setProperty("skiko.renderApi", "OPENGL")
    }
    val store = Store()
    // Client values must be loaded before anything builds Discord headers.
    ClientConfig.init(store)
    DeviceProfile.init(store)
    DiscordLocale.ipCountry = store.ipCountry
    RunBus.restore(store.savedLog)
    Notifier.init()

    application {
        val vm = remember { DesktopViewModel(store) }
        val settings by vm.settings.collectAsState()
        // Size the dashboard to the available work area so it never opens larger than the screen.
        val workArea = remember {
            runCatching {
                java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
            }.getOrNull()
        }
        val boundsW = workArea?.width ?: 1920
        val boundsH = workArea?.height ?: 1080
        val minW = minOf(1040, (boundsW - 40).coerceAtLeast(720))
        val minH = minOf(700, (boundsH - 40).coerceAtLeast(560))
        val windowState = rememberWindowState(
            size = remember {
                DpSize(
                    minOf(1360, boundsW - 40).coerceAtLeast(minW).dp,
                    minOf(860, boundsH - 40).coerceAtLeast(minH).dp
                )
            },
            position = WindowPosition(Alignment.Center)
        )

        var visible by remember { mutableStateOf(true) }
        val toTray = settings.runInBackground && isTraySupported
        if (toTray || !visible) {
            Tray(
                icon = painterResource("icon.png"),
                tooltip = "QuestPilot",
                onAction = { visible = true },
                menu = {
                    Item("Open QuestPilot", onClick = { visible = true })
                    Item("Quit", onClick = { store.saveLog(RunBus.log.value); exitApplication() })
                }
            )
        }

        Window(
            onCloseRequest = { if (toTray) visible = false else exitApplication() },
            visible = visible,
            title = "QuestPilot",
            state = windowState,
            icon = painterResource("icon.png")
        ) {
            // Moving backgrounds stop while there is no window to see them.
            LaunchedEffect(visible, windowState.isMinimized) {
                com.xicilus.questmate.ui.BackgroundPlayback.paused = !visible || windowState.isMinimized
            }
            // Minimizing also goes to the tray.
            LaunchedEffect(windowState.isMinimized) {
                if (windowState.isMinimized && toTray) {
                    visible = false
                    windowState.isMinimized = false
                }
            }
            LaunchedEffect(Unit) {
                // Deferred until the first frame is up: neither blocks the window appearing.
                Connectivity.start()
                DesktopScheduler.start(store)
                // Keep the window from being shrunk below the sidebar + dashboard layout minimum.
                runCatching { window.minimumSize = Dimension(minW, minH) }
                // Keep the saved log on disk in step with what the run produced (every 30 s).
                while (true) {
                    kotlinx.coroutines.delay(30_000)
                    store.saveLog(RunBus.log.value)
                }
            }
            QuestTheme(settings.theme, settings.accent) {
                AppRoot(vm)
            }
        }
    }
}
