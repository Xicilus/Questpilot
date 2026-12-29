package com.xicilus.questmate.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xicilus.questmate.DesktopViewModel
import com.xicilus.questmate.data.Profile

@Composable
fun AccountsScreen(vm: DesktopViewModel, onLogin: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    val profile by vm.profile.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val running by vm.running.collectAsState()
    val status by vm.status.collectAsState()
    val runs by vm.runs.collectAsState()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val hPad = if (maxWidth < 760.dp) 20.dp else 28.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = hPad),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(top = 26.dp, bottom = 28.dp)
        ) {
            item {
                PageHeader(
                    title = "Accounts",
                    subtitle = "Manage the Discord accounts QuestPilot can switch between.",
                    trailing = {
                        GradientButton(
                            text = if (profile != null) "Add account" else "Connect Discord",
                            onClick = onLogin,
                            icon = AppIcons.Plus,
                            height = 44.dp
                        )
                    }
                )
            }

            if (accounts.isEmpty()) {
                item {
                    AppCard(Modifier.fillMaxWidth(), padding = 30.dp) {
                        Column(
                            Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            IconBadge(AppIcons.Users, BrandPurple, size = 68.dp, shapeRadius = 22.dp, iconSize = 32.dp)
                            Spacer(Modifier.height(16.dp))
                            Text(
                                if (profile == null) "No Discord account connected" else "No saved accounts yet",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Connect your Discord account once and QuestPilot can run quests for it automatically. " +
                                    "You can add more accounts later and switch between them at any time.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.widthIn(max = 520.dp)
                            )
                            Spacer(Modifier.height(18.dp))
                            GradientButton(
                                text = "Connect Discord",
                                onClick = onLogin,
                                icon = AppIcons.ArrowRight,
                                height = 46.dp
                            )
                        }
                    }
                }
            } else {
                if (accounts.size > 1) {
                    item {
                        AppCard(Modifier.fillMaxWidth(), padding = 14.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconBadge(
                                    if (running) AppIcons.Bolt else AppIcons.Shield,
                                    if (running) extra.warning else BrandPurple,
                                    size = 38.dp,
                                    shapeRadius = 12.dp,
                                    iconSize = 18.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        if (running) "Quest run in progress" else "Switching is instant",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = cs.onSurface
                                    )
                                    Spacer(Modifier.height(1.dp))
                                    Text(
                                        if (running) {
                                            "${accounts.size} account run${if (accounts.size == 1) "" else "s"} can go at once — each account keeps its own progress."
                                        } else {
                                            "Pick another saved account below to make it active. Every account can also run quests on its own."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                items(accounts, key = { it.id }) { account ->
                    val active = account.id == profile?.id
                    SavedAccountCard(
                        account = account,
                        active = active,
                        running = running,
                        runState = runs[account.id],
                        onSwitch = { vm.switchAccount(account) },
                        onRemove = { vm.removeAccount(account) },
                        onRun = { vm.runNow(account) },
                        onStop = { vm.stop(account) }
                    )
                }

                item {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            AppIcons.Shield,
                            contentDescription = null,
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Tokens are stored encrypted on this device and are only ever sent to Discord.",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedAccountCard(
    account: Profile,
    active: Boolean,
    running: Boolean,
    runState: com.xicilus.questmate.core.RunState?,
    onSwitch: () -> Unit,
    onRemove: () -> Unit,
    onRun: () -> Unit,
    onStop: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val extra = LocalExtra.current

    AppCard(
        modifier = Modifier.fillMaxWidth(),
        padding = 16.dp,
        borderColor = if (active) BrandPurple.copy(alpha = 0.38f) else null,
        stretch = true
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AccountAvatar(account.username, size = 48.dp, highlighted = active, avatarUrl = account.avatarUrl())
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        account.username,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (active) {
                        Spacer(Modifier.width(8.dp))
                        Pill(
                            text = if (runState != null) "Running" else "Active",
                            color = if (runState != null) extra.success else BrandPurple,
                            icon = if (runState != null) AppIcons.Bolt else AppIcons.Check
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    when {
                        runState != null -> runState.status.ifBlank { "Quest run in progress" }
                        active -> "Currently used for quest runs"
                        else -> "Saved account • ready to switch"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(12.dp))
            SoftButton(
                text = if (runState != null) "Stop" else "Run",
                onClick = if (runState != null) onStop else onRun,
                height = 38.dp,
                contentPadding = PaddingValues(horizontal = 14.dp),
                fontSize = 13.sp,
                tint = if (runState != null) cs.error else extra.success,
                containerColor = if (runState != null) cs.error.copy(alpha = 0.08f) else extra.success.copy(alpha = 0.10f),
                borderColor = if (runState != null) cs.error.copy(alpha = 0.22f) else extra.success.copy(alpha = 0.26f)
            )
            if (!active) {
                Spacer(Modifier.width(8.dp))
                SoftButton(
                    text = "Switch",
                    onClick = onSwitch,
                    height = 38.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    fontSize = 13.sp,
                    tint = BrandPurple,
                    containerColor = BrandPurple.copy(alpha = 0.12f),
                    borderColor = BrandPurple.copy(alpha = 0.26f)
                )
                Spacer(Modifier.width(8.dp))
                SoftButton(
                    text = "Remove",
                    onClick = onRemove,
                    height = 38.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    fontSize = 13.sp,
                    tint = cs.error,
                    containerColor = cs.error.copy(alpha = 0.08f),
                    borderColor = cs.error.copy(alpha = 0.22f)
                )
            }
        }
    }
}
