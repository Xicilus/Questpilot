package com.xicilus.questmate.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javafx.application.Platform
import javafx.concurrent.Worker
import javafx.embed.swing.JFXPanel
import javafx.scene.web.WebEngine
import javafx.scene.web.WebView

/**
 * The sign-in browser: Discord's own login page inside an embedded JavaFX WebView (WebKit), shown in the
 * window through a Swing panel. The token is read from the page with [TOKEN_JS] once the user is past
 * the login screen; it goes straight to the store and nowhere else.
 */
class DiscordWebView {
    val panel = JFXPanel()

    @Volatile private var engine: WebEngine? = null

    var url by mutableStateOf("")
        private set
    var progress by mutableIntStateOf(0)
        private set
    var failed by mutableStateOf<String?>(null)
        private set
    var ready by mutableStateOf(false)
        private set

    init {
        Platform.runLater {
            val wv = WebView()
            panel.scene = javafx.scene.Scene(javafx.scene.layout.BorderPane().apply { center = wv })
            val e = wv.engine
            engine = e

            e.locationProperty().addListener { _, _, v -> url = v.orEmpty(); log("loc=$v") }
            e.loadWorker.stateProperty().addListener { _, _, st ->
                when (st) {
                    Worker.State.SUCCEEDED -> progress = 100
                    Worker.State.FAILED -> {
                        progress = 0
                        failed = "The site answered an error"
                    }
                    else -> progress = (e.loadWorker.progress * 100).toInt().coerceIn(0, 99)
                }
                log("load=$st progress=${e.loadWorker.progress} ex=${e.loadWorker.exception}")
            }
            e.loadWorker.exceptionProperty().addListener { _, _, t ->
                if (t != null) { failed = "Couldn't load the page"; log("ex=$t") }
            }
            ready = true
            e.load(LOGIN_URL)
        }
    }

    /** Runs [block] on the JavaFX thread and returns its result (bounded wait). */
    private fun <T> onFx(block: () -> T): T? {
        if (Platform.isFxApplicationThread()) return block()
        val latch = CountDownLatch(1)
        var result: T? = null
        var error: Throwable? = null
        Platform.runLater {
            try {
                result = block()
            } catch (t: Throwable) {
                error = t
            } finally {
                latch.countDown()
            }
        }
        return if (latch.await(10, TimeUnit.SECONDS)) {
            error?.let { throw it }
            result
        } else {
            null
        }
    }

    /** The session token the web app is holding, or "" when not signed in yet. */
    fun readToken(): String =
        onFx { engine?.executeScript(TOKEN_JS)?.toString()?.trim()?.trim('"').orEmpty() } ?: ""

    /**
     * Installs the gateway-WebSocket block in the page. Discord is a single-page app, so a script injected
     * while still on /login survives the post-login navigation and keeps the web client from ever opening
     * its own gateway session (which would fight our quest connection for the same token).
     */
    fun injectGatewayBlock() {
        onFx {
            val host = runCatching { java.net.URI(url).host }.getOrNull()
            if (host == "discord.com" || host?.endsWith(".discord.com") == true) {
                engine?.executeScript(GATEWAY_BLOCK_JS)
            }
        }
    }

    /** Tears the page down (about:blank) so its gateway socket and session end with it. */
    fun destroy() {
        onFx { engine?.load("about:blank") }
    }

    fun reload() {
        failed = null
        onFx { engine?.reload() }
    }

    fun history(action: Int): Boolean = // -1 back, +1 forward
        onFx {
            val h = engine?.history ?: return@onFx false
            runCatching {
                when {
                    action < 0 && h.currentIndex > 0 -> { h.go(-1); true }
                    action > 0 -> { h.go(1); true }
                    else -> false
                }
            }.getOrDefault(false)
        } ?: false

    fun canGoBack(): Boolean = onFx { (engine?.history?.currentIndex ?: 0) > 0 } ?: false
    fun canGoForward(): Boolean = onFx { engine?.history != null } ?: false

    companion object {
        const val LOGIN_URL = "https://discord.com/login"

        private fun log(msg: String) {
            runCatching {
                val f = java.io.File(System.getenv("APPDATA") ?: ".", "QuestMate/webview.log")
                f.parentFile?.mkdirs()
                f.appendText("${java.time.LocalTime.now()} $msg\n")
            }
        }

        /**
         * Same trick as the Android app's WebHeaders.gatewayScript: sockets to Discord's main gateway get a
         * stub that never touches the network, so the signed-in web page can't hold a gateway session that
         * would collide with the quest runner's own connection. Remote-auth (QR) and voice sockets pass
         * through untouched.
         */
        const val GATEWAY_BLOCK_JS = """
(function () {
  if (window.__qmWs) return; window.__qmWs = 1;
  var W = window.WebSocket;
  var RE = /^gateway(-[a-z0-9-]+)?\.discord\.gg$/i;
  function blocked(u) { try { return RE.test(new URL(String(u), location.href).hostname); } catch (e) { return false; } }
  function stub(url) {
    var t = new EventTarget();
    t.url = String(url); t.readyState = 0; t.bufferedAmount = 0; t.extensions = ''; t.protocol = ''; t.binaryType = 'blob';
    t.CONNECTING = 0; t.OPEN = 1; t.CLOSING = 2; t.CLOSED = 3;
    ['open', 'message', 'error', 'close'].forEach(function (n) {
      t['on' + n] = null;
      t.addEventListener(n, function (e) { var h = t['on' + n]; if (typeof h === 'function') h.call(t, e); });
    });
    t.send = function () { throw new DOMException('Still in CONNECTING state', 'InvalidStateError'); };
    t.close = function (code, reason) {
      if (t.readyState >= 2) return;
      t.readyState = 3;
      setTimeout(function () {
        var e = new Event('close'); e.code = code || 1000; e.reason = reason || ''; e.wasClean = true; t.dispatchEvent(e);
      }, 0);
    };
    return t;
  }
  try {
    window.WebSocket = new Proxy(W, {
      construct: function (target, args, newTarget) {
        if (blocked(args[0])) return stub(args[0]);
        return Reflect.construct(target, args, newTarget);
      }
    });
  } catch (e) {}
})();
"""

        /**
         * Reads the signed-in session's token from Discord's own web app, inside the WebView. The page is only
         * asked once the user is past the login screen. The token goes straight to the encrypted store.
         */
        const val TOKEN_JS = """
(function () {
  try {
    var found = '';
    var chunk = window.webpackChunkdiscord_app;
    if (!chunk) return '';
    chunk.push([[Symbol()], {}, function (req) {
      for (var id in req.c) {
        var e = req.c[id] && req.c[id].exports;
        if (!e) continue;
        var cands = [e, e.default, e.Z, e.ZP];
        for (var i = 0; i < cands.length; i++) {
          var c = cands[i];
          if (c && typeof c.getToken === 'function') {
            try { var t = c.getToken(); if (typeof t === 'string' && t.length > 20) { found = t; return; } } catch (x) {}
          }
        }
      }
    }]);
    return found;
  } catch (e) { return ''; }
})()
"""
    }
}
