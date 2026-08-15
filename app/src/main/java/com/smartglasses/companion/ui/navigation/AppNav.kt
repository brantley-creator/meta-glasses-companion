package com.smartglasses.companion.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.smartglasses.companion.data.SessionState
import com.smartglasses.companion.session.SessionViewModel
import com.smartglasses.companion.ui.history.HistoryScreen
import com.smartglasses.companion.ui.settings.SettingsScreen
import com.smartglasses.companion.ui.theme.Accent
import com.smartglasses.companion.ui.theme.Background
import com.smartglasses.companion.ui.theme.Border
import com.smartglasses.companion.ui.theme.TextMuted
import com.smartglasses.companion.ui.voice.VoiceScreen

@Composable
fun AppNav(
    viewModel: SessionViewModel,
    onRequestWearableCamera: () -> Unit,
) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route ?: "voice"
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = Background,
        bottomBar = {
            NavigationBar(containerColor = Background, contentColor = Accent) {
                NavigationBarItem(
                    selected = current == "voice",
                    onClick = { nav.navigate("voice") { launchSingleTop = true } },
                    icon = { Icon(Icons.Outlined.Mic, contentDescription = "Voice") },
                    label = { Text("Voice") },
                    colors = navColors(),
                )
                NavigationBarItem(
                    selected = current == "history",
                    onClick = { nav.navigate("history") { launchSingleTop = true } },
                    icon = { Icon(Icons.Outlined.History, contentDescription = "History") },
                    label = { Text("History") },
                    colors = navColors(),
                )
                NavigationBarItem(
                    selected = current == "settings",
                    onClick = { nav.navigate("settings") { launchSingleTop = true } },
                    icon = { Icon(Icons.Outlined.Settings, contentDescription = "Settings") },
                    label = { Text("Settings") },
                    colors = navColors(),
                )
            }
        },
    ) { padding ->
        NavHost(navController = nav, startDestination = "voice", modifier = Modifier.padding(padding)) {
            composable("voice") {
                VoiceScreen(
                    state = ui,
                    onToggle = {
                        if (
                            ui.sessionState == SessionState.Active ||
                                ui.sessionState == SessionState.Connecting ||
                                ui.sessionState == SessionState.Loopback
                        ) {
                            viewModel.stopSession()
                        } else {
                            viewModel.startSession()
                        }
                    },
                    onLoopback = viewModel::startLoopback,
                    onRefreshMic = viewModel::refreshMicStatus,
                )
            }
            composable("history") {
                HistoryScreen(
                    conversations = conversations,
                    onDelete = viewModel::deleteConversation,
                    onClearAll = viewModel::clearHistory,
                )
            }
            composable("settings") {
                SettingsScreen(
                    settings = ui.settings,
                    onUpdate = viewModel::updateSettings,
                    onRegisterMetaAi = viewModel::startRegistration,
                    onRequestWearableCamera = onRequestWearableCamera,
                )
            }
        }
    }
}

@Composable
private fun navColors() =
    NavigationBarItemDefaults.colors(
        selectedIconColor = Accent,
        selectedTextColor = Accent,
        unselectedIconColor = TextMuted,
        unselectedTextColor = TextMuted,
        indicatorColor = Border,
    )
