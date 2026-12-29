package com.xicilus.questmate.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import kotlin.concurrent.thread
import me.friwi.jcefmaven.CefAppBuilder
import me.friwi.jcefmaven.EnumProgress
import com.xicilus.questmate.core.DiscordConfig
import org.cef.CefApp
import org.cef.CefClient
import org.cef.browser.CefBrowser
import org.cef.browser.CefFrame
import org.cef.browser.CefRequestContext
import org.cef.handler.CefDisplayHandlerAdapter
import org.cef.handler.CefLoadHandler
import org.cef.handler.CefLoadHandlerAdapter
import org.cef.handler.CefRequestContextHandlerAdapter
import org.cef.network.CefRequest

/**
 * The sign-in browser: Discord's own login page inside an embedded Chromium (JCEF), shown in the
 * window through a Swing panel. Real Chrome engine — Discord's page loads fast. The token is read
 * from the page once the user is past the login screen; it goes straight to the store and nowhere else.
 *
 * The underlying CefApp/CefClient are shared for the whole app run — CEF can only be initialized
 * once per process, so every DiscordWebView opens a new browser on the same client.
 */
class DiscordWebView {
    /** The Chromium component to embed; null until the browser is up (shows the loading screen meanwhile). */
    var component by mutableStateOf<java.awt.Component?>(null)
        private set

    @Volatile private var browser: CefBrowser? = null
    @Volatile private var closed = false
    @Volatile private var pageTitle = ""
    /**
     * This sign-in's private session: an in-memory CefRequestContext, so cookies and storage are
     * completely isolated from every other sign-in (and from the global context). Disposed on close.
     */
    @Volatile private var requestContext: CefRequestContext? = null

    var url by mutableStateOf("")
        private set
    var progress by mutableIntStateOf(0)
        private set
    var failed by mutableStateOf<String?>(null)
        private set
    var ready by mutableStateOf(false)
        private set

    init {
        // CEF init is heavy — never on the UI thread.
        thread(name = "cef-init", isDaemon = true) {
            try {
                // One CefClient per sign-in browser — browsers on separate clients coexist, while
                // creating a browser after closing another on the SAME client is what broke reopens.
                val client = sharedApp().createClient()
                client.addDisplayHandler(object : CefDisplayHandlerAdapter() {
                    override fun onAddressChange(browser: CefBrowser, frame: CefFrame, url: String) {
                        if (frame.isMain && browser === this@DiscordWebView.browser) this@DiscordWebView.url = url
                    }

                    override fun onTitleChange(browser: CefBrowser, title: String) {
                        if (browser === this@DiscordWebView.browser) pageTitle = title
                    }
                })
                client.addLoadHandler(object : CefLoadHandlerAdapter() {
                    override fun onLoadStart(browser: CefBrowser, frame: CefFrame, transitionType: CefRequest.TransitionType) {
                        if (frame.isMain && browser === this@DiscordWebView.browser) {
                            this@DiscordWebView.progress = 40
                            this@DiscordWebView.failed = null
                            injectDesktopShim(browser)
                        }
                    }

                    override fun onLoadEnd(browser: CefBrowser, frame: CefFrame, httpStatusCode: Int) {
                        if (frame.isMain && browser === this@DiscordWebView.browser) {
                            this@DiscordWebView.progress = 100
                        }
                    }

                    override fun onLoadingStateChange(browser: CefBrowser, isLoading: Boolean, canGoBack: Boolean, canGoForward: Boolean) {
                        if (!isLoading && browser === this@DiscordWebView.browser &&
                            runCatching { browser.mainFrame.isMain }.getOrDefault(false)
                        ) {
                            this@DiscordWebView.progress = 100
                        }
                    }

                    override fun onLoadError(
                        browser: CefBrowser,
                        frame: CefFrame,
                        errorCode: CefLoadHandler.ErrorCode,
                        errorText: String,
                        failedUrl: String
                    ) {
                        if (frame.isMain && browser === this@DiscordWebView.browser) {
                            this@DiscordWebView.progress = 0
                            log("load error $errorCode $errorText for $failedUrl")
                            this@DiscordWebView.failed = "The site answered an error ($errorText)"
                        }
                    }
                })

                val ctx = CefRequestContext.createContext(object : CefRequestContextHandlerAdapter() {})
                requestContext = ctx
                val b = client.createBrowser(LOGIN_URL, false, false, ctx)
                browser = b
                component = b.uiComponent
                ready = true
            } catch (t: Throwable) {
                log("init failed: $t")
                t.stackTrace.take(8).forEach { log("  at $it") }
                failed = "Couldn't start the browser: ${t.message}"
            }
        }
    }

    /** Runs [block] on the browser and returns its result. */
    private fun <T> onBrowser(block: (CefBrowser) -> T): T? {
        val b = browser ?: return null
        return try {
            block(b)
        } catch (t: Throwable) {
            null
        }
    }

    /**
     * The session token the web app is holding, or "" when not signed in yet. The page can't return
     * values to Java directly, so the script parks the token in document.title and we read it back.
     */
    fun readToken(): String {
        val title = pageTitle
        return if (title.startsWith(TITLE_PREFIX)) title.removePrefix(TITLE_PREFIX) else ""
    }

    /** Asks the page to stash its token into the title (once per call — cheap). */
    fun requestToken() {
        onBrowser { it.executeJavaScript(TOKEN_JS, it.url, 0) }
    }

    /**
     * Discord's web app reports desktop identity (browser "Discord Client", Electron UA, desktop
     * super-properties) only when `window.DiscordNative` exists — normally injected by the desktop
     * client's Electron preload, which JCEF doesn't have. Without it the session is classified as
     * plain web, and Discord refuses desktop-only quest calls (game heartbeats → 401/40001) and
     * eventually revokes the token. We fake the preload object; unknown members resolve to a
     * callable proxy so the app's feature probes don't crash.
     */
    private fun injectDesktopShim(b: CefBrowser) {
        thread(name = "cef-shim", isDaemon = true) {
            // The app reads DiscordNative while its bundle evaluates, so keep injecting for ~3s —
            // the script is idempotent and executeJavaScript throws until the context exists.
            repeat(30) {
                runCatching { b.executeJavaScript(DESKTOP_SHIM_JS, "https://discord.com/", 0) }
                Thread.sleep(100)
            }
        }
    }

    /** Navigates to about:blank — ends the Discord page/session without killing the browser. */
    fun unload() {
        onBrowser { it.loadURL("about:blank") }
    }

    /** Self-heal: if the page was unloaded, send it back to the login URL. */
    fun ensureLoginPage() {
        if (url.isBlank() || url.startsWith("about:")) {
            onBrowser { it.loadURL(LOGIN_URL) }
        }
    }

    /** Closes just this browser — the shared CEF app stays alive for the next sign-in attempt. */
    fun destroy() {
        if (closed) return
        closed = true
        onBrowser { it.close(true) }
        runCatching { requestContext?.dispose() }
        requestContext = null
    }

    fun reload() {
        failed = null
        onBrowser { it.reload() }
    }

    fun history(action: Int) { // -1 back, +1 forward
        onBrowser { if (action < 0) it.goBack() else it.goForward() }
    }

    fun canGoBack(): Boolean = onBrowser { it.canGoBack() } ?: false
    fun canGoForward(): Boolean = onBrowser { it.canGoForward() } ?: false

    companion object {
        const val LOGIN_URL = "https://discord.com/login"
        private const val TITLE_PREFIX = "QM_TOKEN:"

        @Volatile private var sharedApp: CefApp? = null
        private val appLock = Any()

        @Volatile private var instance: DiscordWebView? = null

        /**
         * Every sign-in gets a fresh CefClient + in-memory request context + browser: a fully isolated
         * session that always starts logged out, and never a create-after-close on a shared client.
         * The previous browser is only unloaded to about:blank — its client stays alive.
         */
        fun obtain(): DiscordWebView {
            instance?.unload()
            return DiscordWebView().also { instance = it }
        }

        /** CEF initializes once per process — every sign-in gets its own client on this app. */
        private fun sharedApp(): CefApp = synchronized(appLock) {
            sharedApp ?: run {
                val installDir = runCatching {
                    File(System.getenv("LOCALAPPDATA") ?: System.getProperty("java.io.tmpdir"), "QuestPilot/jcef-bundle")
                }.getOrElse { File(System.getProperty("java.io.tmpdir"), "questpilot-jcef") }
                val appBuilder = CefAppBuilder()
                appBuilder.setInstallDir(installDir)
                // Present as the Discord desktop client (Electron) so discord.com mints a desktop
                // session — the same identity our REST/gateway calls already claim.
                appBuilder.addJcefArgs("--user-agent=" + DiscordConfig.agent)
                // First run downloads the ~160 MB Chromium natives — log the stages so a slow
                // first sign-in doesn't look frozen.
                appBuilder.setProgressHandler { stage, pct ->
                    if (stage != EnumProgress.DOWNLOADING || (pct * 100).toInt() % 20 == 0) {
                        log("jcef $stage${if (pct >= 0) " ${(pct * 100).toInt()}%" else ""}")
                    }
                }
                appBuilder.cefSettings.windowless_rendering_enabled = false // real OS windowed component
                appBuilder.build().also { sharedApp = it }
            }
        }

        private fun log(msg: String) {
            runCatching {
                val f = java.io.File(System.getenv("APPDATA") ?: ".", "QuestMate/webview.log")
                f.parentFile?.mkdirs()
                f.appendText("${java.time.LocalTime.now()} $msg\n")
            }
        }

        /**
         * Minimal stand-in for the Electron preload's `window.DiscordNative`. The web app only needs
         * `DiscordNative.process.platform` ("win32") to classify itself as the desktop client; every
         * other member resolves through a proxy that answers any property/call with another proxy, so
         * feature probes (`typeof x === 'function'`, chained calls) keep working instead of throwing.
         */
        const val DESKTOP_SHIM_JS = """
(function () {
  if (window.DiscordNative && window.__qmShimOk) return;
  function any() {
    var p = new Proxy(function () { return p; }, {
      get: function (t, k) {
        if (k === Symbol.toPrimitive) return function () { return ''; };
        if (k === 'then') return undefined;
        return p;
      },
      apply: function () { return p; },
      construct: function () { return p; }
    });
    return p;
  }
  var proc = {
    platform: 'win32', arch: 'x64', type: 'renderer',
    versions: { electron: '44.11.4', chrome: '152.0.7977.169', node: '20.18.1' },
    env: {}, pid: 1,
    release: function () { return '10.0.26100'; },
    version: function () { return []; },
    cpus: function () { return []; }, freemem: function () { return 0; },
    loadavg: function () { return []; }, networkInterfaces: function () { return {}; },
    totalmem: function () { return 0; }, uptime: function () { return 0; },
    userInfo: function () { return { username: '', homedir: '', shell: '' }; },
    hostname: function () { return ''; }, EOL: '\n', devNull: 'nul',
    tmpdir: function () { return ''; }, machine: function () { return ''; },
    homedir: function () { return ''; }, endianness: function () { return 'LE'; }
  };
  var app = {
    getVersion: function () { return '1.0.9270'; },
    getName: function () { return 'Discord'; },
    getPath: function () { return ''; },
    getLocale: function () { return 'en-US'; },
    getOS: function () { return 'Windows'; },
    getAppPath: function () { return ''; },
    isPackaged: function () { return true; },
    getSystemVersion: function () { return '10.0.26100'; },
    whenReady: function () { return Promise.resolve(); },
    on: function () {}, once: function () {}, off: function () {},
    removeListener: function () {}, removeAllListeners: function () {},
    commandLine: { hasSwitch: function () { return false; }, getSwitchValue: function () { return ''; }, appendSwitch: function () {}, appendArgument: function () {} },
    nativeTheme: { shouldUseDarkColors: function () { return true; }, themeSource: 'dark', on: function () {}, off: function () {}, once: function () {} },
    getLoginItemSettings: function () { return {}; },
    setLoginItemSettings: function () {}, relaunch: function () {}, quit: function () {},
    exit: function () {}, focus: function () {}, hide: function () {}, show: function () {}
  };
  window.DiscordNative = new Proxy({
    process: proc, app: app,
    nativeModules: any(), ipc: any(), window: any(), clipboard: any(),
    screen: any(), powerMonitor: any(), powerSaveBlocker: any(),
    safeStorage: any(), accessibility: any(), os: any(), upstream: any(),
    remotePowerMonitor: any(), webUtils: any(), crashReporter: any(),
    desktopCapturer: any(), session: any(), shell: any(), systemPreferences: any(),
    tray: any(), menu: any(), dialog: any(), globalShortcut: any(),
    protocol: any(), pushNotifications: any(), webContents: any(),
    webFrameMain: any(), autoUpdater: any(), net: any()
  }, {
    get: function (t, k) {
      if (k === Symbol.toPrimitive) return function () { return ''; };
      if (k in t) return t[k];
      return any();
    }
  });
  window.__qmShimOk = 1;
})();
"""

        /**
         * Reads the signed-in session's token from Discord's web app, then parks it in document.title so
         * Java can pick it up via [CefDisplayHandlerAdapter.onTitleChange]. Only meaningful past login.
         */
        const val TOKEN_JS = """
(function () {
  try {
    if (document.title.indexOf('QM_TOKEN:') === 0) return '';
    var found = '';
    var chunk = window.webpackChunkdiscord_app;
    if (chunk) {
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
    }
    if (found) document.title = 'QM_TOKEN:' + found;
    return found;
  } catch (e) { return ''; }
})()
"""
    }
}
