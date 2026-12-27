package com.xicilus.questmate.core

import java.awt.SystemTray
import java.awt.TrayIcon
import javax.swing.SwingUtilities

/**
 * Desktop notifications through the OS tray icon (Windows/macOS/Linux applets). When the tray is not
 * available the message still lands in the run log.
 */
object Notifier {
    @Volatile
    private var tray: TrayIcon? = null

    /** Called once at startup; safe to call again. */
    fun init() {
        if (tray != null || !SystemTray.isSupported()) return
        runCatching {
            val stream = Notifier::class.java.getResourceAsStream("/icon.png") ?: return
            val icon = javax.imageio.ImageIO.read(stream) ?: return
            val ti = TrayIcon(icon, "QuestPilot")
            ti.isImageAutoSize = true
            SystemTray.getSystemTray().add(ti)
            tray = ti
        }
    }

    fun questDone(name: String, reward: String?) =
        notify("Quest completed", listOfNotNull(name, reward).joinToString(" · "))

    fun runFinished(done: Int) =
        notify("Quest run finished", if (done == 0) "Nothing to do right now." else "$done quest${if (done == 1) "" else "s"} completed.")

    fun alert(title: String, text: String) = notify(title, text)

    private fun notify(title: String, text: String) {
        RunBus.log("🔔 $title — ${text.lineSequence().first()}")
        val ti = tray ?: return
        SwingUtilities.invokeLater {
            runCatching { ti.displayMessage(title, text, TrayIcon.MessageType.INFO) }
        }
    }
}
