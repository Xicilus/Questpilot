package com.xicilus.questmate.core

import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** One quest on the Home screen while it runs. */
data class QuestProgress(
    val id: String,
    val name: String,
    val reward: String?,
    val status: String, // WAITING, STARTING, WATCHING, PLAYING, COMPLETED, FAILED, SKIPPED
    val current: Double,
    val target: Double,
    /** When [current] was last reported by Discord (epoch ms), so the screen can run the timer smoothly from there. */
    val at: Long = System.currentTimeMillis()
) {
    val fraction: Float get() = if (target <= 0.0) 0f else (current / target).coerceIn(0.0, 1.0).toFloat()
}

/** Live state of one account's run. */
data class RunState(
    val accountId: String,
    val label: String,
    val status: String = "",
    val user: String? = null,
    val quests: List<QuestProgress> = emptyList()
)

/** Live state of all current runs, shared between the workers and the UI. */
object RunBus {
    /** Lines kept in memory and on disk. */
    const val MAX_LINES = 3000
    private const val MAX_LINE_CHARS = 600

    /** Detailed logging: [debug] lines are recorded only while this is on (Settings → Detailed log). */
    @Volatile var verbose = true

    private val _running = MutableStateFlow(false)
    private val _runs = MutableStateFlow<Map<String, RunState>>(emptyMap())
    private val _log = MutableStateFlow<List<String>>(emptyList())
    private val fmt = DateTimeFormatter.ofPattern("HH:mm:ss")

    /** True while at least one account has a run going. */
    val running: StateFlow<Boolean> = _running.asStateFlow()

    /** Every account's live run, keyed by account id. */
    val runs: StateFlow<Map<String, RunState>> = _runs.asStateFlow()
    val log: StateFlow<List<String>> = _log.asStateFlow()

    fun isRunning(accountId: String): Boolean = _runs.value.containsKey(accountId)

    fun begin(trigger: String, accountId: String, label: String) {
        _runs.update { it + (accountId to RunState(accountId, label, "Starting…")) }
        _running.value = true
        _log.update { (it + "──── Quest run · $label · $trigger · ${LocalTime.now().format(fmt)} ────").takeLast(MAX_LINES) }
    }

    fun end(accountId: String) {
        _runs.update { it - accountId }
        _running.value = _runs.value.isNotEmpty()
    }

    fun restore(lines: List<String>) {
        if (_log.value.isEmpty()) _log.value = lines.map(Redactor::scrub).takeLast(MAX_LINES)
    }

    fun clear() {
        _log.value = emptyList()
    }

    /** Every message is scrubbed of tokens and other secrets before it is stored. */
    fun log(msg: String) {
        val line = "${LocalTime.now().format(fmt)}  ${Redactor.scrub(msg).take(MAX_LINE_CHARS)}"
        _log.update { (it + line).takeLast(MAX_LINES) }
    }

    /** A detail line ("· ..."), kept only when detailed logging is on. */
    fun debug(msg: String) {
        if (verbose) log("· $msg")
    }

    /** Sets the one-line status shown on the Home screen and logs it. */
    fun step(accountId: String, msg: String) {
        _runs.update { it[accountId]?.let { r -> it + (accountId to r.copy(status = msg)) } ?: it }
        log(msg)
    }

    fun setUser(accountId: String, name: String?) {
        _runs.update { it[accountId]?.let { r -> it + (accountId to r.copy(user = name)) } ?: it }
    }

    fun setQuests(accountId: String, list: List<QuestProgress>) {
        _runs.update { it[accountId]?.let { r -> it + (accountId to r.copy(quests = list)) } ?: it }
    }

    fun update(accountId: String, id: String, change: (QuestProgress) -> QuestProgress) =
        _runs.update { runs ->
            runs[accountId]?.let { r ->
                runs + (accountId to r.copy(
                    quests = r.quests.map {
                        if (it.id != id) {
                            it
                        } else {
                            val n = change(it)
                            if (n.current != it.current) n.copy(at = System.currentTimeMillis()) else n
                        }
                    }
                ))
            } ?: runs
        }
}
