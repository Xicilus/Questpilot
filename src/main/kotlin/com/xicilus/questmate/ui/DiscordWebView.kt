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
import org.cef.handler.CefRequestHandlerAdapter
import org.cef.handler.CefResourceRequestHandler
import org.cef.handler.CefResourceRequestHandlerAdapter
import org.cef.misc.BoolRef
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
    @Volatile private var lastXspLogged = ""
    @Volatile private var lastPageXsp = ""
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
                // Forcing our own XSP here was poisoning sessions: the page already sends a
                // consistent desktop XSP via the DiscordNative shim, and overwriting it made the
                // wire identity contradict the page's own — Discord revoked the session ~10s in.
                // We only *observe* the page's header for debugging now.
                client.addRequestHandler(object : CefRequestHandlerAdapter() {
                    override fun getResourceRequestHandler(
                        browser: CefBrowser,
                        frame: CefFrame,
                        request: CefRequest,
                        isNavigation: Boolean,
                        isDownload: Boolean,
                        requestInitiator: String,
                        disableDefaultHandling: BoolRef
                    ): CefResourceRequestHandler {
                        return object : CefResourceRequestHandlerAdapter() {
                            override fun onBeforeResourceLoad(
                                b: CefBrowser,
                                f: CefFrame,
                                r: CefRequest
                            ): Boolean {
                                try {
                                    if (r.url.startsWith("https://discord.com/api/")) {
                                        val orig = r.getHeaderByName("X-Super-Properties")
                                        if (orig != null && orig != lastPageXsp) {
                                            lastPageXsp = orig
                                            runCatching {
                                                val j = org.json.JSONObject(String(java.util.Base64.getDecoder().decode(orig)))
                                                log(
                                                    "page XSP: browser=${j.optString("browser")} " +
                                                        "client=${j.optString("client_version")} ua=${j.optString("browser_user_agent").take(80)}"
                                                )
                                            }
                                        }
                                    }
                                } catch (t: Throwable) {}
                                return false
                            }
                        }
                    }
                })
                client.addDisplayHandler(object : CefDisplayHandlerAdapter() {
                    override fun onAddressChange(browser: CefBrowser, frame: CefFrame, url: String) {
                        if (frame.isMain && browser === this@DiscordWebView.browser) {
                            this@DiscordWebView.url = url
                            log("nav -> $url")
                        }
                    }

                    override fun onTitleChange(browser: CefBrowser, title: String) {
                        if (browser === this@DiscordWebView.browser) pageTitle = title
                    }

                    override fun onConsoleMessage(
                        browser: CefBrowser,
                        level: org.cef.CefSettings.LogSeverity,
                        message: String,
                        source: String,
                        line: Int
                    ): Boolean {
                        if (browser === this@DiscordWebView.browser &&
                            (level == org.cef.CefSettings.LogSeverity.LOGSEVERITY_ERROR ||
                                message.contains("DiscordNative", ignoreCase = true))
                        ) {
                            log("console[$level] ${message.take(300)} @${source.take(60)}:$line")
                        }
                        return false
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

                val ctx = if (System.getenv("QP_GLOBAL_CTX") != null) {
                    CefRequestContext.getGlobalContext()
                } else {
                    CefRequestContext.createContext(object : CefRequestContextHandlerAdapter() {})
                }
                requestContext = ctx
                val startUrl = System.getenv("QP_URL") ?: LOGIN_URL
                val b = client.createBrowser(startUrl, false, false, ctx)
                browser = b
                component = b.uiComponent
                ready = true
                log("browser created for $startUrl")
            } catch (t: Throwable) {
                log("init failed: $t")
                t.stackTrace.take(8).forEach { log("  at $it") }
                failed = "Couldn't start the browser: ${t.message}"
            }
        }
    }

    /** Runs arbitrary JS in the page (probe/debug). */
    fun evalJs(code: String) {
        onBrowser { it.executeJavaScript(code, it.url, 0) }
    }

    /** Raw page title — probe/debug only. */
    fun debugTitle(): String = pageTitle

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
     * values to Java directly, so the script parks the token (plus the captured X-Super-Properties
     * for debugging) in document.title and we read it back.
     */
    fun readToken(): String {
        val title = pageTitle
        when {
            title.startsWith("QM_XSP:") -> {
                // Pre-login debug: the page's own API calls already reveal the session's client type.
                if (title != lastXspLogged) {
                    lastXspLogged = title
                    runCatching {
                        val j = org.json.JSONObject(String(java.util.Base64.getDecoder().decode(title.removePrefix("QM_XSP:"))))
                        log(
                            "session XSP: browser=${j.optString("browser")} client=${j.optString("client_version")} " +
                                "build=${j.optString("client_build_number")} os=${j.optString("os")} " +
                                "ua=${j.optString("browser_user_agent").take(90)}"
                        )
                    }
                }
                return ""
            }
            !title.startsWith(TITLE_PREFIX) -> return ""
        }
        val body = title.removePrefix(TITLE_PREFIX)
        val xsp = body.substringAfter("|XSP:", "")
        if (xsp.isNotEmpty() && title != lastXspLogged) {
            lastXspLogged = title
            runCatching {
                val j = org.json.JSONObject(String(java.util.Base64.getDecoder().decode(xsp)))
                log(
                    "session XSP: browser=${j.optString("browser")} client=${j.optString("client_version")} " +
                        "build=${j.optString("client_build_number")} os=${j.optString("os")} " +
                        "ua=${j.optString("browser_user_agent").take(90)}"
                )
            }
        }
        return body.substringBefore("|XSP:")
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
            // The app reads DiscordNative while its bundle evaluates, so keep injecting for ~5s —
            // the script is idempotent and executeJavaScript throws until the context exists.
            repeat(50) {
                // QP_SHIM=0 none, 1 discord-native only, 2 +xsp hook, 3 all, 4 chrome-only (web mode).
                // Default 4: pure web client + window.chrome shim — Discord's web app crashes when
                // DiscordNative is faked, and game quests go through the Discord-app sign-in anyway.
                val mode = System.getenv("QP_SHIM")?.toIntOrNull() ?: 4
                val js = when (mode) {
                    0 -> ""
                    1 -> DESKTOP_SHIM_JS
                    2 -> DESKTOP_SHIM_JS + XSP_HOOK_JS
                    4 -> CHROME_SHIM_JS
                    else -> DESKTOP_SHIM_JS + CHROME_SHIM_JS + XSP_HOOK_JS + GATEWAY_BLOCK_JS
                }
                if (js.isNotEmpty()) runCatching { b.executeJavaScript(js, "https://discord.com/", 0) }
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
         * The previous browser is fully destroyed — about:blank already ended its Discord session, and
         * keeping the renderer alive just leaks a browser process per sign-in attempt.
         */
        fun obtain(): DiscordWebView {
            instance?.destroy()
            return DiscordWebView().also { instance = it }
        }

        /** CEF engine state for the UI: -1 = not started, 0-99 = locating/downloading/extracting, 100 = ready. */
        val cefProgress = mutableIntStateOf(-1)

        /** Starts CEF init (including the one-time ~160 MB natives download) in the background. */
        fun warmup() {
            thread(name = "cef-warmup", isDaemon = true) { runCatching { sharedApp() } }
        }

        /** CEF initializes once per process — every sign-in gets its own client on this app. */
        private fun sharedApp(): CefApp = synchronized(appLock) {
            sharedApp ?: run {
                val installDir = runCatching {
                    File(System.getenv("LOCALAPPDATA") ?: System.getProperty("java.io.tmpdir"), "QuestPilot/jcef-bundle")
                }.getOrElse { File(System.getProperty("java.io.tmpdir"), "questpilot-jcef") }
                val appBuilder = CefAppBuilder()
                appBuilder.setInstallDir(installDir)
                // Present as a normal Chrome tab so discord.com mints a web session — the same
                // identity our REST/gateway calls now claim.
                // The embedded page is discord.com's web client — give it a plain Chrome UA, not the
                // desktop Electron agent our API calls use.
                appBuilder.addJcefArgs(
                    "--user-agent=Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                        "(KHTML, like Gecko) Chrome/${DiscordConfig.chromeVersion} Safari/537.36"
                )
                // GPU process crashes leave a loaded-but-blank page; software compositing always paints.
                // QP_SOFTWARE_GPU=1 opts back into the old --disable-gpu workaround.
                if (System.getenv("QP_SOFTWARE_GPU") != null) {
                    appBuilder.addJcefArgs("--disable-gpu", "--disable-gpu-compositing")
                }
                // First run downloads the ~160 MB Chromium natives — log the stages so a slow
                // first sign-in doesn't look frozen.
                appBuilder.setProgressHandler { stage, pct ->
                    cefProgress.intValue = when (stage) {
                        EnumProgress.LOCATING -> 1
                        EnumProgress.DOWNLOADING -> if (pct >= 0) pct.toInt() else 5
                        EnumProgress.EXTRACTING, EnumProgress.INSTALL -> 97
                        else -> 100
                    }.coerceIn(0, 100)
                    if (stage != EnumProgress.DOWNLOADING || pct.toInt() % 20 == 0) {
                        log("jcef $stage${if (pct >= 0) " ${pct.toInt()}%" else ""}")
                    }
                }
                appBuilder.cefSettings.windowless_rendering_enabled = false // real OS windowed component
                // Without this CEF falls back to a shared default profile — two app instances (or a
                // stale one) then fight over the singleton lock and browsers come up blank.
                appBuilder.cefSettings.root_cache_path =
                    File(System.getenv("LOCALAPPDATA") ?: System.getProperty("java.io.tmpdir"), "QuestPilot/cef-cache").absolutePath
                appBuilder.cefSettings.cache_path = appBuilder.cefSettings.root_cache_path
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
        // Thenable: Discord calls .then() on native-module/app results directly, and awaits them.
        // Resolving with the proxy itself keeps the whole chain inside the fake-native world.
        if (k === 'then') return function (f) { try { return f ? f(p) : p; } catch (e) { return p; } };
        return p;
      },
      apply: function () { return p; },
      construct: function () { return p; }
    });
    return p;
  }
  // Any object the app probes gets real known members plus a callable proxy for everything else —
  // a plain object returns undefined for missing methods and Discord's boot code crashes on them.
  function proxied(real) {
    return new Proxy(real, {
      get: function (t, k) {
        if (k === Symbol.toPrimitive) return function () { return ''; };
        if (k in t) return t[k];
        return any();
      }
    });
  }
  var proc = proxied({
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
  });
  var app = proxied({
    getVersion: function () { return '1.0.9270'; },
    getName: function () { return 'Discord'; },
    getPath: function () { return ''; },
    getLocale: function () { return 'en-US'; },
    getOS: function () { return 'Windows'; },
    getAppPath: function () { return ''; },
    isPackaged: function () { return true; },
    getSystemVersion: function () { return '10.0.26100'; },
    getReleaseChannel: function () { return 'stable'; },
    whenReady: function () { return Promise.resolve(); },
    on: function () {}, once: function () {}, off: function () {},
    removeListener: function () {}, removeAllListeners: function () {},
    commandLine: { hasSwitch: function () { return false; }, getSwitchValue: function () { return ''; }, appendSwitch: function () {}, appendArgument: function () {} },
    nativeTheme: { shouldUseDarkColors: function () { return true; }, themeSource: 'dark', on: function () {}, off: function () {}, once: function () {} },
    getLoginItemSettings: function () { return {}; },
    setLoginItemSettings: function () {}, relaunch: function () {}, quit: function () {},
    exit: function () {}, focus: function () {}, hide: function () {}, show: function () {}
  });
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
         * Real Chrome exposes `window.chrome` — Discord's risk checks kill sessions from embedded
         * Chromium that lack it. Injected on its own for pure-web mode (no DiscordNative).
         */
        const val CHROME_SHIM_JS = """
(function () {
  if (window.chrome) return;
  window.chrome = {
    app: { isInstalled: false, InstallState: { DISABLED: 'disabled', INSTALLED: 'installed', NOT_INSTALLED: 'not_installed' }, RunningState: { CANNOT_RUN: 'cannot_run', READY_TO_RUN: 'ready_to_run', RUNNING: 'running' }, getDetails: function () { return null; }, getIsInstalled: function () { return false; }, installState: function (cb) { if (cb) cb('not_installed'); }, runningState: function () { return 'cannot_run'; } },
    runtime: { OnInstalledReason: {}, OnRestartRequiredReason: {}, PlatformArch: {}, PlatformNaclArch: {}, PlatformOs: {}, RequestUpdateCheckStatus: {}, connect: function () { return { onMessage: { addListener: function () {} }, onDisconnect: { addListener: function () {} }, disconnect: function () {}, postMessage: function () {}, name: '' }; }, sendMessage: function () {}, id: undefined },
    csi: function () { return { onloadT: Date.now(), pageT: 0, startE: Date.now(), tran: 15 }; },
    loadTimes: function () { return { commitLoadTime: Date.now() / 1000, connectionInfo: 'h2', finishDocumentLoadTime: Date.now() / 1000, finishLoadTime: Date.now() / 1000, firstPaintAfterLoadTime: 0, firstPaintTime: Date.now() / 1000, navigationType: 'Other', npnNegotiatedProtocol: 'h2', requestTime: Date.now() / 1000, startLoadTime: Date.now() / 1000, wasAlternateProtocolAvailable: false, wasFetchedViaSpdy: true, wasNpnNegotiated: true }; }
  };
})();
"""

        /**
         * Reads the signed-in session's token from Discord's web app, then parks it in document.title so
         * Java can pick it up via [CefDisplayHandlerAdapter.onTitleChange]. Only meaningful past login.
         */
        const val TOKEN_JS = """
(function () {
  try {
    var found = window.__qmTok || '';
    if (!found) {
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
                try { var t = c.getToken(); if (typeof t === 'string' && t.length > 20) { found = t; window.__qmTok = t; return; } } catch (x) {}
              }
            }
          }
        }]);
      }
    }
    if (found) {
      var x = '';
      try { x = window.__qmXsp ? '|XSP:' + window.__qmXsp : ''; } catch (e) {}
      var nt = 'QM_TOKEN:' + found + x;
      if (document.title !== nt) document.title = nt;
    }
    return found;
  } catch (e) { return ''; }
})()
"""

        /**
         * Captures the X-Super-Properties header the page sends on its API calls into window.__qmXsp,
         * so [readToken] can log which client identity Discord classified this session as.
         */
        const val XSP_HOOK_JS = """
(function () {
  if (window.__qmXspHook) return; window.__qmXspHook = 1;
  function grab(h) {
    try {
      var v = null;
      if (h instanceof Headers) v = h.get('X-Super-Properties');
      else if (Array.isArray(h)) { for (var i = 0; i < h.length; i++) { if (String(h[i][0]).toLowerCase() === 'x-super-properties') v = h[i][1]; } }
      else { for (var k in h) { if (k && k.toLowerCase && k.toLowerCase() === 'x-super-properties') v = h[k]; } }
      if (v && !window.__qmXsp) {
        window.__qmXsp = v;
        // Discord rewrites document.title constantly, so keep re-parking the XSP until a token
        // title takes over — Java polls the title once a second.
        setInterval(function () {
          try {
            if (window.__qmXsp && !window.__qmTok && document.title.indexOf('QM_XSP:') !== 0) {
              document.title = 'QM_XSP:' + window.__qmXsp;
            }
          } catch (e) {}
        }, 250);
      }
    } catch (e) {}
  }
  var of = window.fetch;
  if (of) window.fetch = function () {
    try { var a = arguments[1]; if (a && a.headers) grab(a.headers); } catch (e) {}
    return of.apply(this, arguments);
  };
  var oo = XMLHttpRequest.prototype.open;
  var os = XMLHttpRequest.prototype.setRequestHeader;
  XMLHttpRequest.prototype.open = function () { this.__qmXhr = 1; return oo.apply(this, arguments); };
  XMLHttpRequest.prototype.setRequestHeader = function (n, v) {
    try { if (String(n).toLowerCase() === 'x-super-properties' && !window.__qmXsp) window.__qmXsp = v; } catch (e) {}
    return os.apply(this, arguments);
  };
})();
"""

        /**
         * Sockets to Discord's main gateway get a stub that never touches the network, so the signed-in
         * web page can't hold a gateway session that would identify as the WEB client and poison the
         * desktop session we're minting. Remote-auth (QR) and voice sockets pass through untouched.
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
    }
}
