package com.xicilus.questmate

import com.xicilus.questmate.core.Connectivity
import com.xicilus.questmate.core.Notifier
import com.xicilus.questmate.core.QuestRunner
import com.xicilus.questmate.core.RunBus
import com.xicilus.questmate.core.Updater
import com.xicilus.questmate.data.Profile
import com.xicilus.questmate.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * In-app scheduler. The desktop app only exists while its window is open, so "automatic" runs happen
 * on each account's own interval schedule while the app is running (the timers survive restarts via
 * per-account lastRunAt). Every signed-in account can run at the same time.
 */
object DesktopScheduler {
    private const val TICK_MS = 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private val runJobs = mutableMapOf<String, Job>()

    fun start(store: Store) {
        if (job != null) return
        job = scope.launch {
            while (true) {
                delay(TICK_MS)
                val s = store.settings.value
                // Re-check GitHub for a new release; Updater.check throttles itself to every 6 h.
                if (s.checkUpdates) Updater.check(store, manual = false)
                if (!s.autoRun) continue
                for (account in store.accounts.value) {
                    if (store.tokenFor(account.id) == null || RunBus.isRunning(account.id)) continue
                    if (store.lastRunAt(account.id) == 0L) {
                        // Never ran: let the first scheduled run happen one interval after install,
                        // unless the app just started and a run already finished this session.
                        store.setLastRunAt(account.id, System.currentTimeMillis())
                        continue
                    }
                    // ±15% jitter: a run that fires at the exact same minute every interval looks automated.
                    val interval = (s.intervalHours * 3_600_000L * (0.85 + Math.random() * 0.3)).toLong()
                    if (System.currentTimeMillis() - store.lastRunAt(account.id) >= interval) {
                        runNow(store, "scheduled", account)
                    }
                }
            }
        }
    }

    /** Starts a run for [account] now. A run already going for that account is left alone. */
    fun runNow(store: Store, trigger: String, account: Profile) {
        if (RunBus.isRunning(account.id)) {
            RunBus.log("[${account.username}] run already in progress — ignored")
            return
        }
        val job = scope.launch {
            if (!Connectivity.awaitOnline(90_000)) {
                RunBus.log("[${account.username}] still offline — run skipped")
                return@launch
            }
            try {
                val done = QuestRunner(store).run(trigger, account)
                store.setLastRunAt(account.id, System.currentTimeMillis())
                if (done > 0 && store.settings.value.notify && trigger == "scheduled") Notifier.runFinished(done)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                RunBus.log("[${account.username}] run crashed: ${e.message?.take(150)}")
            }
        }
        runJobs[account.id] = job
        job.invokeOnCompletion { runJobs.remove(account.id) }
    }

    fun stop(store: Store, account: Profile) {
        runJobs[account.id]?.cancel()
        store.setLastRunAt(account.id, System.currentTimeMillis())
    }
}
