package com.xicilus.questmate.core

import java.net.InetSocketAddress
import java.net.Socket
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Thrown inside a run when the connection is gone and did not come back in time. The run is resumed later. */
class OfflineException : Exception("No internet connection")

/**
 * Internet state for the whole app. "Online" is a real TCP connect to Discord's edge; it is re-checked
 * every few seconds so [online] stays live for the UI. Real request failures are still handled by the
 * runner, so a captive portal or dead link is not missed either.
 */
object Connectivity {
    private const val PROBE_HOST = "discord.com"
    private const val PROBE_PORT = 443
    private const val PROBE_MS = 4_000

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _online = MutableStateFlow(true)
    val online: StateFlow<Boolean> = _online.asStateFlow()

    private var started = false

    /** Safe to call as often as you like; starts the background probe once per process. */
    @Synchronized
    fun start() {
        if (started) return
        started = true
        scope.launch {
            while (isActive) {
                _online.value = probe()
                delay(PROBE_MS.toLong())
            }
        }
    }

    private fun probe(): Boolean = runCatching {
        Socket().use { s ->
            s.connect(InetSocketAddress(PROBE_HOST, PROBE_PORT), 3_000)
        }
        true
    }.getOrDefault(false)

    fun isOnline(): Boolean = probe()

    /**
     * Waits until the machine is online, at most [timeoutMs] (0 = just check). Returns whether it is online.
     * After a reconnect it waits a moment so DNS and the network settle before the first request.
     */
    suspend fun awaitOnline(timeoutMs: Long): Boolean {
        if (isOnline()) return true
        if (timeoutMs <= 0L) return false
        val end = System.nanoTime() + timeoutMs * 1_000_000L
        while (System.nanoTime() < end) {
            delay(1_000)
            if (isOnline()) {
                delay(2_000)
                return isOnline()
            }
        }
        return false
    }
}
