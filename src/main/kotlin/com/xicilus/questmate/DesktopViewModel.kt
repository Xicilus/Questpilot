package com.xicilus.questmate

import com.xicilus.questmate.core.ApiException
import com.xicilus.questmate.core.DiscordApi
import com.xicilus.questmate.core.GatewayPool
import com.xicilus.questmate.core.InstallationId
import com.xicilus.questmate.core.QuestProgress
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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.joinAll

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

    // The dashboard cards show one run at a time: the active account's, or whichever run is going.
    private val focusedRun = combine(runs, store.profile) { r, p -> r[p?.id] ?: r.values.firstOrNull() }
        .stateIn(scope, SharingStarted.Eagerly, null)
    val status = focusedRun.map { it?.status.orEmpty() }.stateIn(scope, SharingStarted.Eagerly, "")
    val quests = focusedRun.map { it?.quests ?: emptyList() }.stateIn(scope, SharingStarted.Eagerly, emptyList<QuestProgress>())
    val runUser = focusedRun.map { it?.user }.stateIn(scope, SharingStarted.Eagerly, null)

    init {
        Updater.restore(store)
        if (store.settings.value.checkUpdates) checkUpdates(manual = false)
        // Refresh each account's Discord profile (avatar/name) in the background — accounts saved
        // before avatars existed pick theirs up here without needing a fresh sign-in.
        scope.launch {
            store.accounts.value.map { account ->
                launch {
                    val token = store.tokenFor(account.id) ?: return@launch
                    runCatching {
                        val me = DiscordApi(token, InstallationId.get(store, token)).me()
                        if (me != null) store.refreshAccount(account.id, me.username, me.avatar)
                    }
                }
            }.joinAll()
        }
    }

    fun clearLog() {
        RunBus.clear()
        store.saveLog(emptyList())
    }

    /** Starts a quest run for [account]. Accounts run independently — several can go at once. */
    fun runNow(account: Profile) {
        RunBus.log("runNow(${account.username}) — active runs: ${RunBus.runs.value.keys.joinToString()}")
        DesktopScheduler.runNow(store, "manual", account)
    }

    fun stop(account: Profile) {
        RunBus.log("stop(${account.username})")
        DesktopScheduler.stop(store, account)
    }

    // ── Sign-in ─────────────────────────────────────────────────────────────
    /** Checks the token with Discord and keeps it only if it is valid. [done] gets null, or what went wrong. */
    fun signIn(rawToken: String, done: (String?) -> Unit) {
        val token = rawToken.trim().trim('"', '\'')
        if (token.length < 20) {
            done("That doesn't look like a Discord token.")
            return
        }
        scope.launch {
            try {
                val me = DiscordApi(token, InstallationId.get(store, token)).me()
                if (me == null) {
                    done("Discord didn't answer.")
                } else {
                    store.saveAccount(token, me)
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
        GatewayPool.shutdown()
    }

    // ── Multiple accounts ───────────────────────────────────────────────────
    fun switchAccount(account: Profile) {
        if (store.switchAccount(account)) GatewayPool.shutdown()
    }

    fun removeAccount(account: Profile) {
        val token = store.tokenFor(account.id)
        DesktopScheduler.stop(store, account)
        store.removeAccount(account)
        token?.let { GatewayPool.shutdown(it) }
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
