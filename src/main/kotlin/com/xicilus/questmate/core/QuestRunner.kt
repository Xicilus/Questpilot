package com.xicilus.questmate.core

import com.xicilus.questmate.data.Profile
import com.xicilus.questmate.data.QuestRecord
import com.xicilus.questmate.data.Store
import com.xicilus.questmate.data.userDisplayName
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * Runs the quests of the signed-in account: connect, find the active quests, enroll, and send the progress.
 */
class QuestRunner(private val store: Store) {
    private var completed = 0
    private var runToken: String? = null
    private var runIdentity = DiscordConfig.Identity.DESKTOP
    private var runAccountId = ""
    private var runProfile: Profile? = null

    /** Returns how many quests were completed. Runs entirely on [account]'s own saved token. */
    suspend fun run(trigger: String, account: Profile): Int {
        var token = store.tokenFor(account.id)
        if (token == null) {
            RunBus.log("[${account.username}] Not signed in")
            return 0
        }
        runToken = token
        runAccountId = account.id
        runProfile = account
        runIdentity = store.identityOf(account.id)
        RunBus.begin(trigger, account.id, account.username)
        try {
            RunBus.step(runAccountId, "Connecting to Discord…")
            ClientConfig.refresh(store) // newer client values, if the repo has any
            DiscordLocale.refreshCountry(store) // cached for a week; fills in a missing region of the phone's locale
            var api = DiscordApi(token, InstallationId.get(store, token, runIdentity), runIdentity)
            // The gateway is only needed for live "now playing" presence — every quest call is REST.
            // If Discord refuses the identify (4004), run without it instead of dying.
            var gateway: Gateway? = null
            var username = "account"
            if (runIdentity == DiscordConfig.Identity.DESKTOP) {
                try {
                    // Reuses the connection from a recent run if it is still open.
                    val (g, user) = GatewayPool.acquire(store, token, runAccountId, runIdentity)
                    gateway = g
                    username = user.userDisplayName()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    RunBus.log("Gateway unavailable (${e.message?.take(100)}), running quests without live presence")
                    username = runCatching { api.me()?.username }.getOrNull() ?: username
                }
            } else {
                // Web sessions stay off the gateway: a mismatched identify gets the token killed,
                // and presence is cosmetic — every quest call is REST anyway.
                username = runCatching { api.me()?.username }.getOrNull() ?: username
            }
            RunBus.setUser(runAccountId, username)
            val settings = store.settings.value
            val feed = api.fetchQuests()
            val now = System.currentTimeMillis()
            RunBus.log("Discord lists ${feed.quests.size} quest(s) for this account")
            feed.quests.forEach { q ->
                val t = q.task
                RunBus.debug(
                    "Quest \"${q.name}\": " + (t?.kind?.name ?: "unsupported") + ", " +
                        (if (q.isEnrolled) "enrolled" else "not enrolled") +
                        (if (t != null) ", ${t.current.toInt()}/${t.target.toInt()} s" else "") +
                        (if (q.isComplete) ", complete" else "") + (if (q.isExpired) ", expired" else "")
                )
            }
            feed.accessSuspendedUntilMs?.takeIf { it > now }?.let {
                RunBus.step(runAccountId, "Quests are suspended for this account until ${formatTime(it)}")
                return 0
            }
            // Quests this app can't do (activity achievements, console only) are set aside up front in one line,
            // so they don't take a slot or a pause between quests.
            val cannot = Quest.unsupported(feed.quests, settings.orbsOnly)
            if (cannot.isNotEmpty()) {
                RunBus.log("Can't be done from the app: " + cannot.joinToString("; ") { "${it.name} (${it.unsupportedReason})" })
            }
            val doable = Quest.active(feed.quests, settings.orbsOnly)
            val enrollBlockedUntil = feed.enrollmentBlockedUntilMs?.takeIf { it > now }
            val active = if (enrollBlockedUntil == null) doable else doable.filter { it.isEnrolled }
            if (enrollBlockedUntil != null && active.size < doable.size) {
                RunBus.log("Enrolling is blocked until ${formatTime(enrollBlockedUntil)}, skipping ${doable.size - active.size} new quest(s)")
            }
            if (active.isEmpty()) {
                RunBus.step(runAccountId, "No active quests")
                return 0
            }
            // Play-a-game quests reject web-minted sessions outright. If this account also has a
            // session in the installed Discord desktop app, borrow that token for the whole run —
            // no second sign-in, the desktop app is usually already logged in anyway. With no
            // desktop session the game quests are skipped instead of failing every run.
            var questsToRun = active
            if (runIdentity == DiscordConfig.Identity.WEB && active.any { it.task?.kind == TaskKind.GAME }) {
                val borrowed = borrowDesktopSession(runAccountId)
                if (borrowed != null) {
                    RunBus.log("Play-a-game quest found — using this account's Discord desktop session")
                    token = borrowed
                    runToken = borrowed
                    runIdentity = DiscordConfig.Identity.DESKTOP
                    api = DiscordApi(token, InstallationId.get(store, token, runIdentity), runIdentity)
                    gateway?.close()
                    gateway = try {
                        GatewayPool.acquire(store, token, runAccountId, runIdentity).first
                    } catch (e: Exception) {
                        RunBus.log("Desktop gateway unavailable (${e.message?.take(80)}), running without live presence")
                        null
                    }
                } else {
                    val skipped = questsToRun.count { it.task?.kind == TaskKind.GAME }
                    questsToRun = questsToRun.filter { it.task?.kind != TaskKind.GAME }
                    RunBus.log("Skipped $skipped play-a-game quest(s) — web sign-in can't run them (use “Discord app” sign-in)")
                }
            }
            if (questsToRun.isEmpty()) {
                RunBus.step(runAccountId, "No quests this sign-in can do")
                return 0
            }

            RunBus.step(runAccountId, "${questsToRun.size} quest${if (questsToRun.size == 1) "" else "s"} to do")
            RunBus.setQuests(runAccountId,
                questsToRun.map {
                    QuestProgress(it.id, it.name, it.rewardText, "WAITING", it.task?.current ?: 0.0, it.task?.target ?: 0.0)
                }
            )

            gateway?.keepAlive(true)
            for ((i, quest) in questsToRun.withIndex()) {
                try {
                    processQuest(quest, api, gateway, username)
                } catch (e: ApiException) {
                    if (e.isAuth) throw e
                    RunBus.log("[${quest.name}] ${e.message?.take(160)}")
                    RunBus.update(runAccountId, quest.id) { it.copy(status = "FAILED") }
                }
                if (i < questsToRun.lastIndex) {
                    val wait = 10 + (Math.random() * 11).toInt() // 10–20 s between quests
                    RunBus.log("Waiting ${wait}s before the next quest")
                    delay(wait * 1000L)
                }
            }
            RunBus.step(runAccountId, "Finished")
            return completed
        } catch (e: CancellationException) {
            RunBus.log("Stopped")
            throw e
        } catch (e: ApiException) {
            if (e.isAuth) {
                // Any endpoint can answer 401 mid-run (edge quirks, quest-scoped auth). Only sign
                // out when Discord still rejects the token itself — confirm with /users/@me first.
                if (tokenAlive(token)) {
                    RunBus.log("Discord returned a sign-in error, but the saved login still works — will retry next run")
                } else {
                    runProfile?.let { store.clearTokenFor(it) }
                    RunBus.log("Discord no longer accepts the saved sign-in")
                    if (store.settings.value.notify) Notifier.alert("Sign in again", "Discord rejected the saved login.")
                }
            } else {
                RunBus.log("Failed: ${e.message}")
            }
            return completed
        } catch (e: Exception) {
            RunBus.log("Failed: ${e.message}")
            if (e.message?.contains("4004") == true) {
                // Same rule as REST 401s: only sign out when Discord really rejects the token.
                if (tokenAlive(token)) {
                    RunBus.log("Gateway refused the sign-in, but the saved login still works — will retry next run")
                } else {
                    runProfile?.let { store.clearTokenFor(it) }
                    RunBus.log("Discord no longer accepts the saved sign-in")
                    if (store.settings.value.notify) Notifier.alert("Sign in again", "Discord rejected the saved login.")
                }
            }
            return completed
        } finally {
            runToken = null
            // Stays open for a couple of minutes so back-to-back runs reuse it, unless we were signed out.
            GatewayPool.release(token)
            store.saveLog(RunBus.log.value)
            RunBus.end(runAccountId)
        }
    }

    /**
     * True unless Discord definitively rejects the token. Only a real 401 from /users/@me counts —
     * Cloudflare blocks, rate limits and network errors prove nothing, so the login is kept.
     */
    /**
     * A 401 from a quest action endpoint (heartbeat, video progress) can be scoped to that call —
     * Discord rejects the request, not the token (e.g. 40001 on heartbeats from a non-desktop
     * session). Only abort the whole run when /users/@me confirms the token itself is dead.
     */
    private suspend fun fatalAuth(e: ApiException): Boolean =
        e.isAuth && runToken?.let { !tokenAlive(it) } == true

    /**
     * Finds a desktop-app session token for [accountId] in the installed Discord app's local storage.
     * Returns null when Discord desktop isn't installed, isn't signed in as that account, or its
     * saved sessions are all stale.
     */
    private suspend fun borrowDesktopSession(accountId: String?): String? {
        if (accountId == null) return null
        val candidates = DiscordBridge.tokens()
        for (t in candidates) {
            val me = runCatching {
                DiscordApi(t, null, DiscordConfig.Identity.DESKTOP).me()
            }.getOrNull()
            if (me?.id == accountId) return t
        }
        return null
    }

    private suspend fun tokenAlive(token: String): Boolean = try {
        DiscordApi(token, InstallationId.get(store, token, runIdentity), runIdentity).me() != null
    } catch (e: ApiException) {
        !e.isAuth
    } catch (e: Exception) {
        true
    }

    private fun formatTime(ms: Long): String =
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(ms))

    private suspend fun processQuest(quest: Quest, api: DiscordApi, gateway: Gateway?, username: String) {
        val info = quest.task
        if (info == null) {
            RunBus.log("Skipping ${quest.name}: unsupported task")
            RunBus.update(runAccountId, quest.id) { it.copy(status = "SKIPPED") }
            return
        }
        if (!quest.isEnrolled) {
            RunBus.step(runAccountId, "Enrolling in ${quest.name}" + (quest.rewardText?.let { " · $it" } ?: ""))
            // The enroll call answers with the new user_status (it carries enrolled_at); keep it on the quest.
            api.enroll(quest)?.let { quest.json.put("user_status", it) }
            RunBus.debug("[${quest.name}] enrolled")
        }
        val ok = when (info.kind) {
            TaskKind.VIDEO -> runVideo(quest, info, api)
            TaskKind.GAME -> runGame(quest, info, api, gateway)
        }
        RunBus.log("[${quest.name}] " + if (ok) "completed" else "not completed")
        if (ok) {
            completed++
            RunBus.update(runAccountId, quest.id) { it.copy(status = "COMPLETED", current = it.target) }
            store.addRecord(QuestRecord(System.currentTimeMillis(), username, quest.name, quest.rewardText, runAccountId))
            if (store.settings.value.notify) Notifier.questDone(quest.name, quest.rewardText)
            store.webhook()?.let { Webhook.questDone(it, username, quest.name, quest.rewardText) }
        } else {
            RunBus.update(runAccountId, quest.id) { it.copy(status = "FAILED") }
        }
    }

    /** Video quests: while the progress is sent, the video itself is fetched like the client's player would (see [VideoWatcher]). */
    private suspend fun runVideo(quest: Quest, info: TaskInfo, api: DiscordApi): Boolean {
        val watcher = VideoWatcher.start(quest, info)
        try {
            return sendVideoProgress(quest, info, api)
        } finally {
            watcher?.stop()
        }
    }

    /**
     * Video quests: Discord only accepts a timestamp that is at most ~10 s ahead of the real time since
     * enrollment, so progress is sent in small steps at a human-looking pace.
     */
    private suspend fun sendVideoProgress(quest: Quest, info: TaskInfo, api: DiscordApi): Boolean {
        val maxFuture = 10
        val step = 7
        val enrolledAt = quest.enrolledAtMs ?: System.currentTimeMillis()
        var reported = info.current
        var lastSend = 0L
        var nextGap = 7000 + Math.random() * 2500
        var errors = 0
        var flatServer = 0 // sends in a row where Discord's own progress value did not move
        var bestServer = info.current

        RunBus.log("[${quest.name}] Watching")
        RunBus.update(runAccountId, quest.id) { it.copy(status = "STARTING") }

        while (reported < info.target) {
            val now = System.currentTimeMillis()
            val realElapsed = ((now - enrolledAt) / 1000).toInt()
            val next = minOf(info.target, reported + step)
            val timeGateOk = realElapsed + maxFuture >= next
            val intervalOk = now - lastSend >= nextGap

            if (timeGateOk && intervalOk) {
                val send = minOf(info.target, next + Math.random())
                try {
                    val result = api.videoProgress(quest.id, Math.round(send * 1_000_000) / 1_000_000.0)
                    errors = 0
                    val server = result?.optJSONObject("progress")?.optJSONObject(info.key)?.optDouble("value", Double.NaN) ?: Double.NaN
                    if (server.isNaN()) {
                        flatServer = 0
                    } else if (server > bestServer) {
                        bestServer = server
                        flatServer = 0
                    } else {
                        // Discord answered but its progress value is not moving — the timestamps
                        // are being ignored, so climbing further would be fake progress.
                        flatServer++
                        if (flatServer >= 8) {
                            RunBus.log("[${quest.name}] Discord is not crediting video progress — stopping this quest")
                            return false
                        }
                    }
                    reported = if (!server.isNaN() && server > reported) minOf(info.target, server) else minOf(info.target, send)
                    lastSend = now
                    nextGap = 7000 + Math.random() * 2500
                    RunBus.update(runAccountId, quest.id) { it.copy(status = "WATCHING", current = reported) }
                    RunBus.debug("[${quest.name}] progress ${reported.toInt()}/${info.target.toInt()} s")
                    if (result != null && !result.isNull("completed_at")) return true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    errors++
                    RunBus.log("[${quest.name}] Update failed ($errors/5): ${e.message?.take(120)}")
                    if (e is ApiException && fatalAuth(e)) throw e
                    if (errors >= 5) return false
                    val wait = (e as? ApiException)?.retryAfter?.let { Math.ceil(it * 1000).toLong() + 200 } ?: (2000L * errors)
                    delay(wait)
                    lastSend = now
                }
            }
            delay(1000)
        }

        // Final ping at the target.
        return try {
            api.videoProgress(quest.id, Math.round(info.target * 1_000_000) / 1_000_000.0)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            RunBus.log("[${quest.name}] Final update failed: ${e.message?.take(120)}")
            false
        }
    }

    /** Game quests: show the game as "playing" and send a heartbeat every 30 s until the target is reached. */
    private suspend fun runGame(quest: Quest, info: TaskInfo, api: DiscordApi, gateway: Gateway?): Boolean {
        val interval = 30_000L
        var lastBeat = 0L
        var elapsed = info.current
        var errors = 0

        RunBus.log("[${quest.name}] Playing ${quest.appName}")
        RunBus.update(runAccountId, quest.id) { it.copy(status = "PLAYING") }
        gateway?.addActivity(quest.appName, quest.appId)
        try {
            while (elapsed < info.target) {
                val now = System.currentTimeMillis()
                if (now - lastBeat >= interval) {
                    try {
                        val result = api.heartbeat(quest.id, quest.appId, false)
                        errors = 0
                        val server = result?.optJSONObject("progress")?.optJSONObject(info.key)?.optDouble("value", 0.0) ?: 0.0
                        elapsed = if (server > 0) server else elapsed + interval / 1000.0
                        lastBeat = now
                        RunBus.update(runAccountId, quest.id) { it.copy(current = minOf(elapsed, it.target)) }
                        RunBus.debug("[${quest.name}] progress ${minOf(elapsed, info.target).toInt()}/${info.target.toInt()} s")
                        if (result != null && !result.isNull("completed_at")) return true
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        errors++
                        RunBus.log("[${quest.name}] Heartbeat failed ($errors/5): ${e.message?.take(120)}")
                        if (e is ApiException && fatalAuth(e)) throw e
                        if (errors >= 5) return false
                        delay(2000L * errors)
                        lastBeat = now - interval + 5000
                    }
                }
                delay(1000)
            }
            runCatching { api.heartbeat(quest.id, quest.appId, true) }
            return true
        } finally {
            gateway?.removeActivity(quest.appId)
        }
    }
}
