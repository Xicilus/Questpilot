package com.xicilus.questmate.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xicilus.questmate.DesktopViewModel
import com.xicilus.questmate.core.QuestProgress
import com.xicilus.questmate.core.RunState
import com.xicilus.questmate.data.Profile
import com.xicilus.questmate.data.ThemeMode

@Composable
fun HomeScreen(vm: DesktopViewModel, onLogin: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val profile by vm.profile.collectAsState()
    val running by vm.running.collectAsState()
    val runs by vm.runs.collectAsState()
    val update by vm.updateState.collectAsState()
    val history by vm.history.collectAsState()
    val s by vm.settings.collectAsState()
    val accounts by vm.accounts.collectAsState()
    var showSwitch by remember { mutableStateOf(false) }
    val effectiveDark = when (s.theme) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 16.dp, bottom = 24.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("QuestPilot", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Surface(
                    onClick = {
                        vm.updateSettings { it.copy(theme = if (effectiveDark) ThemeMode.LIGHT else ThemeMode.DARK) }
                    },
                    shape = RoundedCornerShape(50),
                    color = cs.surfaceVariant
                ) {
                    Text(
                        if (effectiveDark) "Dark" else "Light",
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        item { UpdateBanner(update, onUpdate = vm::startUpdate) }

        // ── Accounts: each can run its own quests at the same time ──
        item {
            AppCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Discord accounts",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (accounts.size > 1) {
                        TextButton(onClick = { showSwitch = true }) { Text("Switch") }
                    }
                }
                VSpace(10)
                if (profile == null) {
                    Text(
                        "Sign in once and QuestPilot does your quests on its own.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant
                    )
                    VSpace(12)
                    Button(
                        onClick = onLogin,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("Connect Discord") }
                } else {
                    val list = accounts.ifEmpty { listOfNotNull(profile) }
                    list.forEachIndexed { i, a ->
                        if (i > 0) VSpace(14)
                        AccountRunRow(a, runs[a.id], a.id == profile?.id, vm)
                    }
                }
            }
        }

        // ── Live quests, grouped by account ──
        runs.values.filter { it.quests.isNotEmpty() }.forEach { run ->
            item(key = "hdr-${run.accountId}") { SectionTitle(run.label) }
            items(run.quests, key = { "${run.accountId}-${it.id}" }) { QuestCard(it) }
        }

        if (runs.isEmpty() && profile != null) {
            item {
                AppCard {
                    SectionTitle("Last completed")
                    if (history.none { it.accountId == null || it.accountId == profile?.id }) {
                        Text("Nothing yet.", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    } else {
                        history.filter { it.accountId == null || it.accountId == profile?.id }
                            .take(3).forEach { r ->
                            Text(r.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                listOfNotNull(r.reward, r.user).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                            VSpace(8)
                        }
                    }
                }
            }
        }
    }

    if (showSwitch) {
        AlertDialog(
            onDismissRequest = { showSwitch = false },
            title = { Text("Switch account") },
            text = {
                Column {
                    accounts.forEach { a ->
                        val active = a.id == profile?.id
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(a.username, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    (if (active) "Active" else "Saved") + " · via " + vm.signInMethod(a),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) cs.primary else cs.onSurfaceVariant
                                )
                            }
                            if (!active) {
                                TextButton(onClick = {
                                    vm.switchAccount(a)
                                    showSwitch = false
                                }) { Text("Switch") }
                            }
                        }
                    }
                    if (running) {
                        VSpace(6)
                        Text(
                            "The current run keeps going on its own account — the switch applies to the next run.",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                    VSpace(10)
                    OutlinedButton(
                        onClick = {
                            showSwitch = false
                            onLogin()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Add account") }
                }
            },
            confirmButton = { TextButton(onClick = { showSwitch = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun AccountRunRow(a: Profile, run: RunState?, active: Boolean, vm: DesktopViewModel) {
    val cs = MaterialTheme.colorScheme
    val running = run != null
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    a.username + if (active) "  · active" else "",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "via ${vm.signInMethod(a)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant
                )
                Text(
                    run?.status?.ifBlank { "Working…" } ?: "Ready",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
            Pill(if (running) "RUNNING" else "IDLE", if (running) LocalExtra.current.success else cs.onSurfaceVariant)
        }
        VSpace(10)
        if (running) {
            OutlinedButton(
                onClick = { vm.stop(a) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = cs.error)
            ) { Text("Stop") }
        } else {
            Button(
                onClick = { vm.runNow(a) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                shape = RoundedCornerShape(14.dp)
            ) { Text("Run quests now", fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun QuestCard(q: QuestProgress) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    val color: Color = when (q.status) {
        "COMPLETED" -> extra.success
        "FAILED" -> cs.error
        "WATCHING", "PLAYING", "STARTING" -> cs.primary
        else -> cs.onSurfaceVariant
    }

    // Discord only confirms progress every few seconds (every 30 s for games). In between, the timer keeps running
    // by itself, and each confirmed value gently pulls it back on track, so the bar never jumps.
    val running = q.status == "WATCHING" || q.status == "PLAYING"
    var shown by remember(q.id) { mutableDoubleStateOf(q.current) }
    LaunchedEffect(q.id, q.current, q.at, q.status, q.target) {
        if (!running) {
            shown = if (q.status == "COMPLETED") q.target else q.current
            return@LaunchedEffect
        }
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = (now - last) / 1_000_000_000.0
            last = now
            val confirmed = q.current + (System.currentTimeMillis() - q.at) / 1000.0
            shown += dt // time keeps moving
            shown += (confirmed - shown) * minOf(1.0, dt * 3) // and drifts toward what Discord confirmed
            shown = shown.coerceIn(0.0, if (q.target > 0) q.target else shown)
        }
    }
    val fraction = if (q.target <= 0.0) 0f else (shown / q.target).coerceIn(0.0, 1.0).toFloat()

    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(q.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                if (q.reward != null) Text(q.reward, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            Pill(q.status, color)
        }
        VSpace(10)
        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth(), color = color)
        VSpace(6)
        Text(
            "${duration(shown)} / ${duration(q.target)}",
            style = MaterialTheme.typography.labelMedium,
            color = cs.onSurfaceVariant
        )
    }
}

private fun duration(seconds: Double): String {
    val s = seconds.toInt().coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}
