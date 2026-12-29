package com.xicilus.questmate.core

import com.xicilus.questmate.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

/**
 * Keeps Discord gateway connections open between runs — one per account token, so several accounts
 * can run quests at the same time. A run borrows its account's connection with [acquire] and hands it
 * back with [release]; each is only closed after [LINGER_MS] without being used again.
 */
object GatewayPool {
    /** How long an unused connection is kept open. */
    const val LINGER_MS = 120_000L

    /** How long to stop trying gateway sign-in for an account after Discord refuses it twice in a row. */
    const val GATEWAY_BLOCK_MS = 7L * 24 * 60 * 60 * 1000

    // The connections outlive any single run, so they get a scope of their own.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()

    private class Conn(val gateway: Gateway, val user: JSONObject)

    private val connections = LinkedHashMap<String, Conn>()
    private val idle = LinkedHashMap<String, Job>()
    // Logins happen outside the mutex (they are network round-trips), so concurrent runs for
    // different accounts don't queue behind each other. This map dedupes simultaneous logins
    // for the *same* token.
    private val pending = LinkedHashMap<String, kotlinx.coroutines.Deferred<Pair<Gateway, JSONObject>>>()

    private val openState = MutableStateFlow(false)

    /** True while at least one connection is open (in use, or waiting for the next run). */
    val isOpen: Boolean get() = openState.value

    /** Suspends until every connection has been closed. */
    suspend fun awaitClosed() {
        openState.first { !it }
    }

    /** The open connection for [token] (reused if it is still active, otherwise a new one) and its user. */
    suspend fun acquire(store: Store, token: String, accountId: String? = null): Pair<Gateway, JSONObject> {
        val pid = accountId ?: store.profile.value?.id
        if (pid != null && store.gatewayBlockedUntil(pid) > System.currentTimeMillis()) {
            throw java.io.IOException("Gateway sign-in is paused for this account — Discord refused it recently")
        }
        val login = mutex.withLock {
            idle.remove(token)?.cancel()
            connections[token]?.let { conn ->
                if (conn.gateway.isAlive()) {
                    RunBus.log("Reusing the open Discord connection")
                    return conn.gateway to conn.user
                }
                drop(token)
            }
            pending[token] ?: scope.async {
                loginFresh(store, token, pid)
            }.also { pending[token] = it }
        }
        val result = try {
            login.await()
        } finally {
            mutex.withLock { if (pending[token] === login) pending.remove(token) }
        }
        mutex.withLock {
            if (connections[token] == null) {
                connections[token] = Conn(result.first, result.second)
                openState.value = true
            }
        }
        return result
    }

    /** Performs the gateway handshake for [token]. Runs outside [mutex] so other accounts aren't blocked. */
    private suspend fun loginFresh(store: Store, token: String, pid: String?): Pair<Gateway, JSONObject> {
        var fresh = newGateway(store, token, store.qosToken(pid), pid)
        val me = try {
            fresh.login() // closes itself if it fails
        } catch (e: Exception) {
            // A refused IDENTIFY (4004) can be a stale stored qos_token rather than a dead token —
            // retry once on a clean session before giving up.
            if (e !is java.io.IOException || e.message?.contains("4004") != true) throw e
            RunBus.log("Discord refused the gateway sign-in — retrying once without the stored session token")
            fresh.close()
            store.setQosToken(pid, null)
            fresh = newGateway(store, token, null, pid)
            try {
                fresh.login()
            } catch (e2: Exception) {
                if (e2 is java.io.IOException && e2.message?.contains("4004") == true) {
                    // Discord is refusing this account's identify — each attempt can get the token
                    // killed, so stop touching the gateway for it. Quests still run over REST.
                    store.setGatewayBlockedUntil(pid, System.currentTimeMillis() + GATEWAY_BLOCK_MS)
                    RunBus.log("Gateway auth refused twice — pausing gateway sign-in for 24h")
                }
                throw e2
            }
        }
        return fresh to me
    }

    /** Hands the connection back: quest games are cleared and it stays open for [LINGER_MS]. */
    fun release(token: String) {
        val conn = connections[token] ?: return
        conn.gateway.clearActivities()
        idle.remove(token)?.cancel()
        idle[token] = scope.launch {
            delay(LINGER_MS)
            mutex.withLock { if (connections[token] === conn) drop(token) }
        }
    }

    /** Closes one account's connection now. */
    fun shutdown(token: String) {
        idle.remove(token)?.cancel()
        scope.launch { mutex.withLock { drop(token) } }
    }

    /** Closes every connection now (signed out, or tokens were rejected). */
    fun shutdown() {
        idle.values.forEach { it.cancel() }
        idle.clear()
        scope.launch { mutex.withLock { connections.keys.toList().forEach { drop(it) } } }
    }

    private suspend fun newGateway(store: Store, token: String, qos: String?, accountId: String?) = Gateway(
        token,
        scope,
        InstallationId.get(store, token),
        qos,
        onInstallation = {
            store.installationId = it
            RunBus.log("Discord issued a new installation ID in READY")
        },
        onQos = { store.setQosToken(accountId, it) }
    )

    private fun drop(token: String) {
        connections.remove(token)?.gateway?.close()
        openState.value = connections.isNotEmpty()
    }
}
