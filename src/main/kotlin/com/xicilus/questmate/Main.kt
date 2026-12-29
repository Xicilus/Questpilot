package com.xicilus.questmate

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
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
    Connectivity.start()
    RunBus.restore(store.savedLog)
    DesktopScheduler.start(store)
    Notifier.init()
    // Start the Chromium download in the background now, so the first sign-in doesn't stall on it.
    com.xicilus.questmate.ui.DiscordWebView.warmup()

    application {
        val vm = remember { DesktopViewModel(store) }
        val settings by vm.settings.collectAsState()
        val windowState = rememberWindowState(size = DpSize(480.dp, 760.dp))

        Window(
            onCloseRequest = ::exitApplication,
            title = "QuestPilot",
            state = windowState,
            icon = painterResource("icon.png")
        ) {
            LaunchedEffect(Unit) {
                // Keep the saved log on disk in step with what the run produced (every 30 s).
                while (true) {
                    kotlinx.coroutines.delay(30_000)
                    store.saveLog(RunBus.log.value)
                }
            }
            QuestTheme(settings.theme) {
                AppRoot(vm)
            }
        }
    }
}
