package com.xicilus.questmate

import com.xicilus.questmate.core.Connectivity
import com.xicilus.questmate.core.GatewayPool
import com.xicilus.questmate.core.Notifier
import com.xicilus.questmate.core.QuestRunner
import com.xicilus.questmate.core.RunBus
import com.xicilus.questmate.data.Settings
import com.xicilus.questmate.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * In-app scheduler. The desktop app only exists while its window is open, so "automatic" runs happen
 * on [intervalHours]' schedule while the app is running (the timer survives restarts via lastRunAt).
 */
object DesktopScheduler {
    private const val TICK_MS = 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var runJob: Job? = null

    fun start(store: Store) {
        if (job != null) return
        job = scope.launch {
            while (true) {
                delay(TICK_MS)
                val s = store.settings.value
                if (!s.autoRun || store.token == null || RunBus.running.value) continue
                if (store.lastRunAt == 0L) {
                    // Never ran: let the first scheduled run happen one interval after install,
                    // unless the app just started and a run already finished this session.
                    store.lastRunAt = System.currentTimeMillis()
                    continue
                }
                // ±15% jitter: a run that fires at the exact same minute every interval looks automated.
                val interval = (s.intervalHours * 3_600_000L * (0.85 + Math.random() * 0.3)).toLong()
                if (System.currentTimeMillis() - store.lastRunAt >= interval) {
                    runNow(store, "scheduled")
                }
            }
        }
    }

    /** Starts a run now. A run already going is left alone. */
    fun runNow(store: Store, trigger: String) {
        if (RunBus.running.value) return
        runJob = scope.launch {
            if (!Connectivity.awaitOnline(90_000)) return@launch
            val done = QuestRunner(store).run(trigger)
            store.lastRunAt = System.currentTimeMillis()
            if (done > 0 && store.settings.value.notify && trigger == "scheduled") Notifier.runFinished(done)
            // The connection stays open for a couple of minutes so the next run can reuse it.
            if (GatewayPool.isOpen) GatewayPool.awaitClosed()
        }.also { it.invokeOnCompletion { runJob = null } }
    }

    fun stop(store: Store) {
        runJob?.cancel()
        store.lastRunAt = System.currentTimeMillis()
    }
}
