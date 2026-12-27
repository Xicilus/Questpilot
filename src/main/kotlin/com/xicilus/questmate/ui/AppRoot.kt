package com.xicilus.questmate.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.xicilus.questmate.DesktopViewModel

private enum class Tab(val label: String, val icon: ImageVector) {
    Home("Home", Icons.Default.Home),
    Activity("Activity", Icons.Default.Info),
    Settings("Settings", Icons.Default.Settings)
}

@Composable
fun AppRoot(vm: DesktopViewModel) {
    var tab by remember { mutableStateOf(Tab.Home) }
    var showLogin by remember { mutableStateOf(false) }
    var showLicense by remember { mutableStateOf(false) }

    val screen = when {
        showLicense -> 2
        showLogin -> 1
        else -> 0
    }

    AnimatedContent(
        targetState = screen,
        transitionSpec = {
            fadeIn(tween(240)) togetherWith fadeOut(tween(160))
        },
        label = "screen"
    ) { s ->
        when (s) {
            2 -> LicenseScreen(onClose = { showLicense = false })
            1 -> LoginScreen(vm, onClose = { showLogin = false })
            else -> Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background
            ) { pad ->
                Row(Modifier.fillMaxSize()) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.padding(top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding())
                    ) {
                        Tab.entries.forEach { t ->
                            NavigationRailItem(
                                selected = tab == t,
                                onClick = { tab = t },
                                icon = { Icon(t.icon, contentDescription = t.label) },
                                label = { Text(t.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                    }
                    AnimatedContent(
                        targetState = tab,
                        transitionSpec = {
                            (fadeIn(tween(200)) + slideInHorizontally(tween(200)) { it / 14 }) togetherWith
                                (fadeOut(tween(140)) + slideOutHorizontally(tween(140)) { -it / 14 })
                        },
                        label = "tab"
                    ) { t ->
                        when (t) {
                            Tab.Home -> HomeScreen(vm, onLogin = { showLogin = true })
                            Tab.Activity -> ActivityScreen(vm)
                            Tab.Settings -> SettingsScreen(vm, onLogin = { showLogin = true }, onLicense = { showLicense = true })
                        }
                    }
                }
            }
        }
    }
}
