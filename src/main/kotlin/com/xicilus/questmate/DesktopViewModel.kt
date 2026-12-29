package com.xicilus.questmate

import com.xicilus.questmate.core.ApiException
import com.xicilus.questmate.core.DiscordApi
import com.xicilus.questmate.core.DiscordConfig
import com.xicilus.questmate.core.GatewayPool
import com.xicilus.questmate.core.InstallationId
import com.xicilus.questmate.core.RunBus
import com.xicilus.questmate.core.UpdateInfo
import com.xicilus.questmate.core.Updater
import com.xicilus.questmate.core.Webhook
import com.xicilus.questmate.data.Profile
import com.xicilus.questmate.data.Settings
import com.xicilus.questmate.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Plain view model for the desktop window: exposes the store's flows and runs blocking calls off the UI thread. */
class DesktopViewModel(val store: Store) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settings = store.settings
    val profile = store.profile
    val accounts = store.accounts
    val history = store.history
    val hasWebhook = store.hasWebhook
    val disclaimerAccepted = store.disclaimerAccepted
    val updateState = Updater.state

    val running = RunBus.running
    val runs = RunBus.runs
    val log = RunBus.log

    init {
        Updater.restore(store)
        if (store.settings.value.checkUpdates) checkUpdates(manual = false)
    }

    fun clearLog() {
        RunBus.clear()
        store.saveLog(emptyList())
    }

    fun runNow(account: Profile) {
        RunBus.log("runNow(${account.username}) — active runs: ${RunBus.runs.value.keys.joinToString()}")
        DesktopScheduler.runNow(store, "manual", account)
    }

    fun stop(account: Profile) {
        RunBus.log("stop(${account.username})")
        DesktopScheduler.stop(store, account)
    }

    // ── Sign-in ─────────────────────────────────────────────────────────────
    /**
     * Checks the token with Discord and keeps it only if it is valid. [identity] is the client type
     * the session was minted with — it decides which fingerprint all later calls use.
     * [done] gets null, or what went wrong.
     */
    fun signIn(rawToken: String, identity: DiscordConfig.Identity = DiscordConfig.Identity.DESKTOP, done: (String?) -> Unit) {
        val token = rawToken.trim().trim('"', '\'')
        if (token.length < 20) {
            done("That doesn't look like a Discord token.")
            return
        }
        scope.launch {
            try {
                val me = DiscordApi(token, InstallationId.get(store, token, identity), identity).me()
                if (me == null) {
                    done("Discord didn't answer.")
                } else {
                    store.saveAccount(token, me, identity)
                    done(null)
                }
            } catch (e: ApiException) {
                done(if (e.isAuth) "Discord refused this token." else "Discord answered ${e.code}.")
            } catch (e: Exception) {
                done(e.message ?: "Couldn't reach Discord.")
            }
        }
    }

    fun signOut() {
        store.clearToken()
        // Don't kill gateways mid-run — each run finishes on its own token and releases it after.
        if (RunBus.runs.value.isEmpty()) GatewayPool.shutdown()
    }

    /** How the account signed in — "Discord app" (desktop session) or "Web"/"Token" (web session). */
    fun signInMethod(account: Profile): String = when (store.identityOf(account.id)) {
        DiscordConfig.Identity.DESKTOP -> "Discord app"
        DiscordConfig.Identity.WEB -> "Web"
    }

    // ── Multiple accounts ───────────────────────────────────────────────────
    /** Switching is safe mid-run: the run keeps its own token and finishes; the switch applies to the next run. */
    fun switchAccount(account: Profile) {
        if (store.switchAccount(account) && RunBus.runs.value.isEmpty()) GatewayPool.shutdown()
    }

    fun removeAccount(account: Profile) {
        store.removeAccount(account)
        if (RunBus.runs.value.isEmpty()) GatewayPool.shutdown()
    }

    fun acceptDisclaimer() = store.acceptDisclaimer()

    // ── Settings ────────────────────────────────────────────────────────────
    fun updateSettings(transform: (Settings) -> Settings) {
        store.saveSettings(transform(store.settings.value))
    }

    fun clearHistory() = store.clearHistory()

    // ── Webhook ─────────────────────────────────────────────────────────────
    /** Sends a test message and keeps the URL only if Discord accepts it. [done] gets null or the problem. */
    fun saveWebhook(raw: String, done: (String?) -> Unit) {
        val url = Webhook.clean(raw)
        if (!Webhook.isWebhookUrl(url)) {
            done("That isn't a Discord webhook URL.")
            return
        }
        scope.launch {
            val problem = Webhook.sayHello(url)
            if (problem == null) store.setWebhook(url)
            done(problem)
        }
    }

    fun removeWebhook() = store.removeWebhook()

    // ── Updates ─────────────────────────────────────────────────────────────
    fun checkUpdates(manual: Boolean = true) {
        scope.launch { Updater.check(store, manual) }
    }

    fun startUpdate(info: UpdateInfo) = Updater.download(info)
}
