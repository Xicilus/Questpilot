package com.xicilus.questmate.core

import com.xicilus.questmate.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

/**
 * Keeps the Discord gateway connection open between runs. A run borrows it with [acquire] and hands it back
 * with [release]; it is only closed after [LINGER_MS] without being used again, so starting runs back to
 * back reuses one connection instead of connecting and disconnecting each time.
 */
object GatewayPool {
    /** How long an unused connection is kept open. */
    const val LINGER_MS = 120_000L

    /** How long to stop trying gateway sign-in for an account after Discord refuses it twice in a row. */
    const val GATEWAY_BLOCK_MS = 7L * 24 * 60 * 60 * 1000

    // The connection outlives any single run, so it gets a scope of its own.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()

    @Volatile private var current: Gateway? = null

    @Volatile private var currentToken: String? = null

    @Volatile private var currentUser: JSONObject? = null

    @Volatile private var idle: Job? = null

    private val openState = MutableStateFlow(false)

    /** True while a connection is open (in use, or waiting for the next run). */
    val isOpen: Boolean get() = openState.value

    /** Suspends until the connection has been closed. */
    suspend fun awaitClosed() {
        openState.first { !it }
    }

    /** The open connection for [token] (reused if it is still active, otherwise a new one) and its user. */
    suspend fun acquire(store: Store, token: String): Pair<Gateway, JSONObject> = mutex.withLock {
        val pid = store.profile.value?.id
        if (pid != null && store.gatewayBlockedUntil(pid) > System.currentTimeMillis()) {
            throw java.io.IOException("Gateway sign-in is paused for this account — Discord refused it recently")
        }
        idle?.cancel()
        idle = null
        val gateway = current
        val user = currentUser
        if (gateway != null && user != null && currentToken == token && gateway.isAlive()) {
            RunBus.log("Reusing the open Discord connection")
            return@withLock gateway to user
        }
        drop()
        var fresh = newGateway(store, token, store.qosToken)
        val me = try {
            fresh.login() // closes itself if it fails
        } catch (e: Exception) {
            // A refused IDENTIFY (4004) can be a stale stored qos_token rather than a dead token —
            // retry once on a clean session before giving up.
            if (e !is java.io.IOException || e.message?.contains("4004") != true) throw e
            RunBus.log("Discord refused the gateway sign-in — retrying once without the stored session token")
            fresh.close()
            store.qosToken = null
            fresh = newGateway(store, token, null)
            try {
                fresh.login()
            } catch (e2: Exception) {
                if (e2 is java.io.IOException && e2.message?.contains("4004") == true) {
                    // Discord is refusing this account's identify — each attempt can get the token
                    // killed, so stop touching the gateway for it. Quests still run over REST.
                    store.setGatewayBlockedUntil(store.profile.value?.id, System.currentTimeMillis() + GATEWAY_BLOCK_MS)
                    RunBus.log("Gateway auth refused twice — pausing gateway sign-in for 24h")
                }
                throw e2
            }
        }
        current = fresh
        currentToken = token
        currentUser = me
        openState.value = true
        fresh to me
    }

    /** Hands the connection back: quest games are cleared and it stays open for [LINGER_MS]. */
    fun release() {
        val gateway = current ?: return
        gateway.clearActivities()
        idle?.cancel()
        idle = scope.launch {
            delay(LINGER_MS)
            mutex.withLock { if (current === gateway) drop() }
        }
    }

    /** Closes the connection now (signed out, or the token was rejected). */
    fun shutdown() {
        idle?.cancel()
        idle = null
        scope.launch { mutex.withLock { drop() } }
    }

    private suspend fun newGateway(store: Store, token: String, qos: String?) = Gateway(
        token,
        scope,
        InstallationId.get(store, token),
        qos,
        onInstallation = {
            store.installationId = it
            RunBus.log("Discord issued a new installation ID in READY")
        }
    ) { store.qosToken = it }

    private fun drop() {
        current?.close()
        current = null
        currentToken = null
        currentUser = null
        openState.value = false
    }
}
