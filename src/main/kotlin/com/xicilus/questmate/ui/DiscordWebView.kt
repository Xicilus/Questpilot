package com.xicilus.questmate.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import kotlin.concurrent.thread
import me.friwi.jcefmaven.CefAppBuilder
import me.friwi.jcefmaven.EnumProgress
import com.xicilus.questmate.core.ClientConfig
import com.xicilus.questmate.core.DeviceProfile
import com.xicilus.questmate.core.DiscordConfig
import org.cef.CefApp
import org.cef.CefClient
import org.cef.browser.CefBrowser
import org.cef.browser.CefFrame
import org.cef.browser.CefRequestContext
import org.cef.handler.CefDisplayHandlerAdapter
import org.cef.handler.CefLifeSpanHandlerAdapter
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
    /** When the login page was last asked for, so a slow load is not restarted over and over. */
    @Volatile private var askedAt = 0L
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
                // Discord's login uses window.open for OAuth/captcha/verify flows. Without a
                // handler JCEF hands those to the OS browser; load them in this browser instead.
                client.addLifeSpanHandler(object : CefLifeSpanHandlerAdapter() {
                    override fun onBeforePopup(
                        browser: CefBrowser,
                        frame: CefFrame,
                        targetUrl: String,
                        targetFrameName: String
                    ): Boolean {
                        if (targetUrl.startsWith("http") && frame.isMain) {
                            browser.loadURL(targetUrl)
                        }
                        return true // cancel the separate popup window
                    }
                })
                client.addLoadHandler(object : CefLoadHandlerAdapter() {
                    override fun onLoadStart(browser: CefBrowser, frame: CefFrame, transitionType: CefRequest.TransitionType) {
                        if (frame.isMain && browser === this@DiscordWebView.browser) {
                            this@DiscordWebView.progress = 40
                            this@DiscordWebView.failed = null
                            // The app reads DiscordNative while its bundle evaluates, so inject the
                            // preload shim as soon as the document exists (the script is idempotent).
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
                        // ERR_ABORTED only means one navigation replaced another.
                        if (errorCode == CefLoadHandler.ErrorCode.ERR_ABORTED) return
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
                askedAt = System.currentTimeMillis()
                component = b.uiComponent
                ready = true
            } catch (t: Throwable) {
                log("init failed: $t")
                t.stackTrace.take(8).forEach { log("  at $it") }
                if (isCefInitFailure(t)) {
                    // CefAppState is JVM-global: once native init fails every retry throws
                    // INITIALIZATION_FAILED. Wipe the (possibly corrupt) bundle once and relaunch
                    // so the next start downloads clean natives.
                    failed = "The browser engine failed to start — repairing and restarting…"
                    healAndRelaunch()
                } else {
                    failed = "Couldn't start the browser: ${t.message}"
                }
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
     * eventually revokes the token. We provide a preload-object stand-in covering everything the
     * web bundle touches during its desktop bootstrap, so the login page renders normally.
     */
    private fun injectDesktopShim(b: CefBrowser) {
        val js = desktopShim()
        thread(name = "cef-shim", isDaemon = true) {
            // The app reads DiscordNative while its bundle evaluates, so keep injecting for ~10s -
            // the script is idempotent and executeJavaScript throws until the context exists.
            repeat(100) {
                runCatching { b.executeJavaScript(js, "https://discord.com/", 0) }
                Thread.sleep(100)
            }
        }
    }

    /**
     * Fills the preload stand-in with the same client/OS identity the REST and gateway layers claim
     * ([ClientConfig] + [DeviceProfile]), so the session minted by the login page matches every later
     * API call instead of reporting a different client build or Windows version.
     */
    private fun desktopShim(): String {
        val client = runCatching { ClientConfig.current.discord }.getOrNull()
        val device = runCatching { DeviceProfile.current }.getOrNull()
        return DESKTOP_SHIM_JS
            .replace("__QP_CLIENT_VERSION__", client?.clientVersion ?: "1.0.9270")
            .replace("__QP_NATIVE_BUILD__", (client?.nativeBuild ?: 99581).toString())
            .replace("__QP_ELECTRON__", client?.electronVersion ?: "44.11.4")
            .replace("__QP_CHROME__", client?.chromeVersion ?: "152.0.7977.169")
            .replace("__QP_OS_VERSION__", device?.osVersion ?: "10.0.26100")
            .replace("__QP_OS_BUILD_REV__", device?.osBuildRevision ?: "9974")
    }

    /** Navigates to about:blank — ends the Discord page/session without killing the browser. */
    fun unload() {
        onBrowser { it.loadURL("about:blank") }
    }

    /**
     * Self-heal: if the page was unloaded or never started, send it back to the login URL.
     * This is called every second, so it waits before asking again: a new load cancels the one
     * still on its way, and the page would never arrive.
     */
    fun ensureLoginPage() {
        if (url.isNotBlank() && !url.startsWith("about:")) return
        val now = System.currentTimeMillis()
        if (now - askedAt < 20_000) return
        askedAt = now
        log("no page yet, asking for the login page again")
        onBrowser { it.loadURL(LOGIN_URL) }
    }

    /** Closes just this browser — the shared CEF app stays alive for the next sign-in attempt. */
    fun destroy() {
        closeBrowser()
        runCatching { requestContext?.dispose() }
        requestContext = null
    }

    /**
     * Frees the renderer/browser but keeps the request context (and its session cookies) alive —
     * safe to call whenever the sign-in page leaves the screen. Without this every open/close
     * leaked a live browser until CEF stopped creating new ones (stuck loading screen).
     */
    fun closeBrowser() {
        if (closed) return
        closed = true
        onBrowser { it.close(true) }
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
        @Volatile private var appFailed = false
        private val appLock = Any()

        @Volatile private var instance: DiscordWebView? = null

        /**
         * Every sign-in gets a fresh CefClient + in-memory request context + browser: a fully isolated
         * session that always starts logged out, and never a create-after-close on a shared client.
         * The previous browser is only unloaded to about:blank — its client stays alive.
         */
        fun obtain(): DiscordWebView {
            // Fully close the previous browser — unload() alone left every sign-in's renderer
            // alive forever, and leaked browsers are what made reopens hang on the loading screen.
            instance?.closeBrowser()
            return DiscordWebView().also { instance = it }
        }

        /** CEF initializes once per process — every sign-in gets its own client on this app. */
        private fun sharedApp(): CefApp = synchronized(appLock) {
            // A failed CefAppBuilder.build() leaves the native side half-initialized; calling it
            // again can only dig the hole deeper, so the failure is cached for the session.
            if (appFailed) throw IllegalStateException("The browser engine failed earlier in this session")
            sharedApp ?: run {
                val installDir = installDir()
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
                // Give CEF its own cache/root dirs — the defaults trigger "process singleton"
                // warnings and can leave pages stuck loading, and a real cache makes Discord's
                // heavy login page load much faster on repeat sign-ins.
                appBuilder.cefSettings.root_cache_path = installDir.absolutePath
                appBuilder.cefSettings.cache_path = File(installDir, "cache").absolutePath
                try {
                    appBuilder.build().also { sharedApp = it }
                } catch (t: Throwable) {
                    appFailed = true
                    throw t
                }
            }
        }

        private fun installDir(): File = runCatching {
            File(System.getenv("LOCALAPPDATA") ?: System.getProperty("java.io.tmpdir"), "QuestPilot/jcef-bundle")
        }.getOrElse { File(System.getProperty("java.io.tmpdir"), "questpilot-jcef") }

        /** True when the failure is CEF's own init (native CefInitialize), not a page problem. */
        private fun isCefInitFailure(t: Throwable): Boolean {
            if (runCatching { CefApp.getState() }.getOrNull() == CefApp.CefAppState.INITIALIZATION_FAILED) return true
            var c: Throwable? = t
            while (c != null) {
                if (c is me.friwi.jcefmaven.CefInitializationException) return true
                if (c.message?.contains("INITIALIZATION_FAILED") == true) return true
                c = c.cause
            }
            return false
        }

        /**
         * Wipes the JCEF bundle once (a marker prevents loops) and relaunches the app, so a
         * corrupt native download gets a clean reinstall on the next start.
         */
        private fun healAndRelaunch() {
            thread(name = "cef-heal", isDaemon = true) {
                try {
                    val dir = installDir()
                    val marker = File(dir.parentFile, ".jcef-reset")
                    if (!marker.exists()) {
                        marker.writeText("reset ${System.currentTimeMillis()}")
                        log("wiping jcef bundle for a clean reinstall")
                        dir.deleteRecursively()
                    }
                    relaunch()
                } catch (t: Throwable) {
                    log("heal failed: $t")
                }
            }
        }

        /** Starts a fresh copy of the app, then exits this one. No-op outside a packaged build. */
        private fun relaunch() {
            val exe = runCatching { File(System.getProperty("jpackage.app-path")) }
                .getOrNull()?.takeIf { it.isFile }
                ?: run {
                    // jpackage layout: <AppDir>/<Name>.exe beside the runtime\ folder.
                    File(System.getProperty("java.home") ?: return).parentFile
                        ?.let { File(it, "QuestPilot.exe") }?.takeIf { it.isFile }
                }
            if (exe != null) {
                runCatching {
                    ProcessBuilder(exe.absolutePath).start()
                    log("relaunched ${exe.name} after CEF repair")
                }
                kotlin.system.exitProcess(0)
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
         * Stand-in for the Electron preload's `window.DiscordNative`. Discord's web app takes its
         * desktop-client bootstrap path whenever this object exists (device properties "Discord
         * Client", Electron super-properties, desktop-minted session). Every member below matches
         * what the bundle actually touches during bootstrap/login; the earlier minimal proxy missed
         * methods like getReleaseChannel/getModuleVersions, threw during module init, and left the
         * page blank.
         */
        const val DESKTOP_SHIM_JS = """
(function () {
  if (window.DiscordNative && window.__qmShimOk) return;

  function noop() {}
  function resolved(v) { return function () { return Promise.resolve(v); }; }
  function joinPath() {
    var out = '';
    for (var i = 0; i < arguments.length; i++) {
      var part = arguments[i];
      if (part == null || part === '') continue;
      part = String(part);
      if (out === '') { out = part; continue; }
      var a = out.charAt(out.length - 1), b = part.charAt(0);
      if (a === '\\' || a === '/') { if (b === '\\' || b === '/') part = part.slice(1); out += part; }
      else if (b === '\\' || b === '/') out += part;
      else out += '\\' + part;
    }
    return out;
  }
  function baseName(p) {
    p = String(p == null ? '' : p);
    var end = p.length;
    while (end > 0 && (p.charAt(end - 1) === '\\' || p.charAt(end - 1) === '/')) end--;
    if (end === 0) return '';
    var s = p.slice(0, end);
    var i = Math.max(s.lastIndexOf('\\'), s.lastIndexOf('/'));
    return i < 0 ? s : s.slice(i + 1);
  }
  function dirName(p) {
    p = String(p == null ? '' : p);
    var end = p.length;
    while (end > 1 && (p.charAt(end - 1) === '\\' || p.charAt(end - 1) === '/')) end--;
    var s = p.slice(0, end);
    var i = Math.max(s.lastIndexOf('\\'), s.lastIndexOf('/'));
    if (i < 0) return '.';
    if (i === 0) return s.slice(0, 1);
    return s.slice(0, i);
  }

  var env = {
    LOCALAPPDATA: 'C:\\Users\\User\\AppData\\Local',
    APPDATA: 'C:\\Users\\User\\AppData\\Roaming',
    USERPROFILE: 'C:\\Users\\User',
    TEMP: 'C:\\Users\\User\\AppData\\Local\\Temp',
    TMP: 'C:\\Users\\User\\AppData\\Local\\Temp',
    SystemRoot: 'C:\\Windows',
    windir: 'C:\\Windows',
    ProgramData: 'C:\\ProgramData',
    ProgramFiles: 'C:\\Program Files',
    'ProgramFiles(x86)': 'C:\\Program Files (x86)',
    HOMEDRIVE: 'C:',
    HOMEPATH: '\\Users\\User',
    USERNAME: 'User',
    COMPUTERNAME: 'DESKTOP',
    PATH: 'C:\\Windows\\system32;C:\\Windows',
    PROCESSOR_ARCHITECTURE: 'AMD64',
    NUMBER_OF_PROCESSORS: '8',
    LIBVA_DRIVER_NAME: ''
  };

  var discordUtilsStub = {
    isSystemDarkMode: function () { return false; },
    getDiscordIsElevated: function () { return false; },
    getGPUDriverVersions: resolved({}),
    shouldDisplayNotifications: function () { return false; },
    inputEventRegister: noop, inputEventUnregister: noop, inputWatchAll: noop, inputSetFocused: noop,
    getWindowHandleFromPid: function () { return null; },
    getPidFromWindowHandle: function () { return 0; },
    generateSessionFromPid: function () { return null; },
    getAudioPid: function () { return null; },
    setForegroundProcess: noop,
    setGameCandidateOverrides: noop,
    setCandidateGamesCallback: noop,
    clearCandidateGamesCallback: noop,
    setObservedGamesCallback2: noop,
    setProcessObserverUserId: noop,
    setProcessObserverSteamSkuDetection: noop,
    setProcessObserverCollectExecutableFingerprint: noop,
    setGameDetectionErrorCallback: noop,
    setRobloxSubgameDetectionConfig: noop,
    checkForRobloxSubgameUpdate: noop,
    setObserverDebugCallback: noop,
    setProcessPriority: noop,
    notifyGameLaunched: noop,
    submitLiveCrashReport: noop,
    crash: noop,
    isWaylandGlobalShortcutsAvailable: function () { return false; },
    canOpenWaylandPortalShortcutSettings: function () { return false; },
    openWaylandPortalShortcutSettings: noop,
    reofferWaylandPortalShortcut: noop,
    setWaylandPortalShortcutsCallback: noop
  };

  var localSettings = {};
  var localFiles = {
    join: joinPath,
    dirname: dirName,
    basename: baseName,
    createDirectoryIfNotExists: resolved(true),
    saveWithDialog: resolved(null),
    saveWithDialog2: resolved(null),
    openFiles: resolved([]),
    showOpenDialog: resolved(null),
    readLogFiles: resolved([]),
    getClipsDataDirSync: function () { return joinPath(env.APPDATA, 'discord', 'clips'); },
    getClipsSentryDirSync: function () { return joinPath(env.APPDATA, 'discord', 'sentry'); },
    getOpenH264LibraryPathSync: function () { return joinPath(env.LOCALAPPDATA, 'Discord', 'openH264.dll'); },
    checkClipsFilesExist: resolved(false),
    checkMLModelFilesExist: resolved(false),
    cleanupUnusedClipsFiles: noop,
    cleanupUnusedMLModelFiles: noop,
    cleanupUnusedOpenH264Files: noop,
    stopMLModelDownloads: noop,
    uploadDiscordHookCrashes: noop,
    deleteVoiceMessageRecording: noop,
    readVoiceMessageRecording: resolved(null)
  };

  var processUtilsImpl = {
    getSystemInfo: resolved({ electronGPUInfo: { gpuDevice: [], auxAttributes: {} }, cpu: { brand: '', model: '' } }),
    getSystemAnalyticsBlob: resolved(null),
    setCrashReason: noop,
    setCrashInformation: noop,
    getLastCrash: resolved(null),
    getMainArgvSync: function () { return []; },
    getCPUCoreCount: function () { return 8; },
    getCurrentCPUUsagePercent: function () { return 0; },
    getCumulativeCPUUsage: function () { return 0; },
    getProcessUptime: function () { return 0; },
    getUsedHeapSize: function () { return 0; },
    getHeapStats: function () { return {}; },
    getSystemMetrics: function () { return {}; },
    getBlinkMemoryInfo: function () { return {}; },
    getPartitionAllocatorStats: function () { return {}; },
    getPerfAttributedPAMemory: function () { return {}; },
    getPerfAttributedPAMemoryCallstacks: function () { return {}; },
    getCpuUsageElectronProcessTypeDetails: function () { return {}; },
    getProfilerV8MemoryCallstacks: function () { return {}; },
    flushCookies: resolved(undefined),
    flushDNSCache: resolved(undefined),
    flushStorageData: resolved(undefined),
    purgeMemory: noop,
    enableProfilingV8Heap: noop,
    disableProfilingV8Heap: noop,
    enablePAMemoryProfiler: noop,
    disablePAMemoryProfiler: noop,
    setMemoryInformation: noop,
    getGpuProcessId: function () { return 0; }
  };

  var appImpl = {
    getVersion: function () { return '__QP_CLIENT_VERSION__'; },
    getReleaseChannel: function () { return 'stable'; },
    getBuildNumber: function () { return __QP_NATIVE_BUILD__; },
    getModuleVersions: function () { return {}; },
    getName: function () { return 'Discord'; },
    getLocale: function () { return 'en-US'; },
    getOS: function () { return 'Windows'; },
    isPackaged: true,
    getSystemVersion: function () { return '__QP_OS_VERSION__'; },
    getDefaultDoubleClickAction: function () { return 'maximize'; },
    getPhoenixVersion: function () { return '0.0.0'; },
    isPhoenixInstalled: function () { return false; },
    getPreferredSystemLanguages: resolved(['en-US']),
    whenReady: resolved(undefined),
    getLoginItemSettings: function () { return {}; },
    setLoginItemSettings: noop,
    getPath: function (name) {
      var base = env.USERPROFILE;
      if (name === 'videos') return Promise.resolve(base + '\\Videos');
      if (name === 'temp') return Promise.resolve(env.TEMP);
      if (name === 'userData') return Promise.resolve(env.APPDATA + '\\discord');
      if (name === 'appData') return Promise.resolve(env.APPDATA);
      if (name === 'sessionData') return Promise.resolve(env.APPDATA + '\\discord');
      if (name === 'logs') return Promise.resolve(env.APPDATA + '\\discord\\logs');
      if (name === 'downloads') return Promise.resolve(base + '\\Downloads');
      if (name === 'home') return Promise.resolve(base);
      if (name === 'crashDumps') return Promise.resolve(env.APPDATA + '\\discord\\crashDumps');
      return Promise.resolve(base + '\\Documents');
    },
    getAppPath: function () { return 'C:\\Program Files\\Discord'; },
    getOpenOnStart: resolved(false),
    getSystemUIDirection: resolved('ltr'),
    pauseFrameEvictor: noop, unpauseFrameEvictor: noop,
    setBadgeCount: resolved(undefined),
    relaunch: noop,
    beginDistributionSwitch: resolved(undefined),
    finishDistributionSwitch: resolved(undefined),
    selectLauncherDistribution: resolved(undefined),
    updatePhoenix: resolved(undefined),
    dock: { setBadge: noop, bounce: noop },
    commandLine: { hasSwitch: function () { return false; }, getSwitchValue: function () { return ''; }, appendSwitch: noop, appendArgument: noop },
    nativeTheme: { shouldUseDarkColors: true, themeSource: 'dark', on: noop, off: noop, once: noop },
    on: noop, once: noop, off: noop, removeListener: noop, removeAllListeners: noop
  };

  var windowImpl = {
    setProgressBar: noop, flashFrame: noop, focus: noop, blur: noop, minimize: noop,
    maximize: noop, restore: noop, close: noop, showInactive: noop, setAlwaysOnTop: noop,
    isAlwaysOnTop: function () { return false; }, setBackgroundThrottling: noop,
    setFocusable: noop, setZoomFactor: noop, fullscreen: noop, setMinimumSize: noop,
    getNativeHandle: function () { return 0; }, getMediaSourceId: function () { return ''; },
    setFrameRate: noop, setContentProtection: noop, setWindowContentProtection: noop,
    USE_OSX_NATIVE_TRAFFIC_LIGHTS: false,
    webContents: {
      setBackgroundThrottling: noop, on: noop, once: noop, off: noop,
      removeListener: noop, removeAllListeners: noop, send: noop,
      executeJavaScript: resolved(undefined), openDevTools: noop, closeDevTools: noop,
      isDevToolsOpened: function () { return false; }
    }
  };

  var crashReporterImpl = {
    getMetadata: function () { return {}; },
    triggerJSException: noop,
    updateCrashReporter: noop,
    getLastCrash: function () { return null; }
  };

  window.DiscordNative = {
    process: {
      platform: 'win32', arch: 'x64', type: 'renderer', env: env,
      versions: { electron: '__QP_ELECTRON__', chrome: '__QP_CHROME__', node: '20.18.1', v8: '15.2' }
    },
    app: appImpl,
    os: { release: '__QP_OS_VERSION__', arch: 'x64', appArch: 'x64', systemVersion: '__QP_OS_VERSION__', buildRevision: __QP_OS_BUILD_REV__ },
    safeStorage: {
      isEncryptionAvailable: function () { return false; },
      decryptString: function (s) { return s; },
      encryptString: function (s) { return s; }
    },
    nativeModules: {
      requireModule: function (name) {
        if (name === 'discord_utils') return discordUtilsStub;
        throw new Error("Cannot find module '" + name + "'");
      },
      ensureModule: resolved(undefined),
      hasUpdater: false
    },
    ipc: {
      send: noop,
      sendSync: function () { return undefined; },
      invoke: resolved(undefined),
      on: noop, once: noop, off: noop, removeListener: noop, removeAllListeners: noop,
      setOnInputEventCallback: noop, sendToAll: noop
    },
    settings: {
      get: function (key, def) {
        return Promise.resolve(Object.prototype.hasOwnProperty.call(localSettings, key) ? localSettings[key] : def);
      },
      set: function (key, value) { localSettings[key] = value; return Promise.resolve(); }
    },
    fileManager: localFiles,
    processUtils: processUtilsImpl,
    crashReporter: crashReporterImpl,
    window: windowImpl,
    powerMonitor: {
      on: noop, once: noop, off: noop, removeListener: noop, removeAllListeners: noop,
      getSystemIdleTimeMs: function () { return 0; }
    },
    powerSaveBlocker: {
      blockDisplaySleep: function () { return 1; },
      unblockDisplaySleep: noop,
      cleanupDisplaySleep: noop
    },
    gpuSettings: {
      setChromiumSwitches: noop,
      getEnableHardwareAcceleration: function () { return true; },
      setEnableHardwareAcceleration: noop
    },
    hardware: {
      getDisplayCount: resolved(1),
      getDeviceInfo: resolved({ computerName: 'DESKTOP', model: '', type: 'DESKTOP' })
    },
    features: {
      supports: function () { return false; },
      supportsFeature: function () { return false; }
    },
    userDataCache: {
      getCached: resolved(null),
      cacheUserData: resolved(undefined),
      deleteCache: noop
    },
    clipboard: {
      copy: noop, cut: noop, paste: function () { return ''; }, read: function () { return ''; },
      copyImage: noop, hasMixedContent: function () { return false; }
    },
    spellCheck: {
      on: noop, off: noop, once: noop, removeListener: noop,
      getAvailableLanguages: function (cb) { if (typeof cb === 'function') cb(['en-US']); return Promise.resolve(['en-US']); },
      getEnabledLanguages: function (cb) { if (typeof cb === 'function') cb(['en-US']); return Promise.resolve(['en-US']); },
      setEnabledLanguages: noop, setLearnedWords: noop, addWordToDictionary: noop
    },
    http: {
      makeChunkedRequest: resolved(null),
      getURL: resolved(null)
    },
    thumbar: { setThumbarButtons: noop },
    webAuthn: undefined,
    activityCapture: undefined,
    clips: undefined,
    desktopCapture: undefined
  };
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
