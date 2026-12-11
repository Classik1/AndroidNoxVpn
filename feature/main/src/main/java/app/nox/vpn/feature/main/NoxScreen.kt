package app.nox.vpn.feature.main

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.nox.vpn.domain.*
import app.nox.vpn.uikit.*
import kotlinx.coroutines.delay

private enum class Destination { Connection, Servers, Settings, CoreSettings, Profile }

/** Navigation and transient UI effects only. Content screens are independently previewable. */
@Composable
fun NoxScreen(
    state: NoxUiState,
    onImport: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onSelect: (String) -> Unit,
    onRemove: (String) -> Unit,
    onDismissMessage: () -> Unit,
    onTheme: (AppTheme) -> Unit,
    onCoreSettingsChange: (CoreSettings) -> Unit = {},
    onResetCoreSettings: () -> Unit = {},
    onOpenProfile: (String, String) -> Unit = { _, _ -> },
    onRefreshServers: () -> Unit = {},
    onLogoutProfile: () -> Unit = {},
    onUseLocalMode: () -> Unit = {},
) {
    NoxTheme(state.theme.toUiTheme()) {
        val colors = LocalNoxColors.current
        val snackbar = remember { SnackbarHostState() }
        // Always open on the connection screen after a fresh app launch.
        var destination by remember { mutableStateOf(Destination.Connection) }
        var profilesOpen by rememberSaveable { mutableStateOf(false) }
        var about by rememberSaveable { mutableStateOf(false) }
        var deleteId by rememberSaveable { mutableStateOf<String?>(null) }
        var elapsedSeconds by remember(state.connection.since) { mutableLongStateOf(0) }
        var previousNickname by rememberSaveable { mutableStateOf(state.directory.nickname) }
        LaunchedEffect(state.directory.nickname, state.directory.syncedAt) {
            val nickname = state.directory.nickname
            if (nickname != null && (previousNickname != nickname || destination == Destination.Profile)) {
                destination = Destination.Servers
            }
            if (nickname == null && destination == Destination.Servers) destination = Destination.Connection
            previousNickname = nickname
        }
        val message = state.message?.text()
        LaunchedEffect(message) {
            message?.let { snackbar.showSnackbar(it); onDismissMessage() }
        }
        LaunchedEffect(state.connection.phase, state.connection.since) {
            while (state.connection.phase == VpnPhase.Connected) {
                elapsedSeconds = (SystemClock.elapsedRealtime() - state.connection.since).coerceAtLeast(0) / 1000
                delay(1000)
            }
        }
        BackHandler(enabled = destination != Destination.Connection && !about && !profilesOpen) {
            destination = when (destination) {
                Destination.CoreSettings, Destination.Profile -> Destination.Settings
                else -> Destination.Connection
            }
        }
        Scaffold(
            containerColor = colors.background,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                Column(Modifier.fillMaxWidth().background(colors.background)
                    .windowInsetsPadding(WindowInsets.navigationBars)) {
                    HorizontalDivider(color = colors.line, thickness = .5.dp)
                    Row(Modifier.widthIn(max = 600.dp).align(Alignment.CenterHorizontally)
                        .fillMaxWidth().height(64.dp).padding(horizontal = 24.dp)) {
                        NoxNavigationItem(stringResource(R.string.nav_vpn), Icons.Rounded.Shield,
                            destination == Destination.Connection, Modifier.weight(1f)) {
                            destination = Destination.Connection
                        }
                        if (state.directory.nickname != null) {
                            NoxNavigationItem(stringResource(R.string.nav_servers), Icons.Rounded.Dns,
                                destination == Destination.Servers, Modifier.weight(1f)) {
                                destination = Destination.Servers
                            }
                        }
                        NoxNavigationItem(stringResource(R.string.nav_settings), Icons.Rounded.Tune,
                            destination in listOf(Destination.Settings, Destination.CoreSettings, Destination.Profile), Modifier.weight(1f)) {
                            destination = Destination.Settings
                        }
                    }
                }
            },
        ) { padding ->
            AnimatedContent(destination,
                transitionSpec = {
                    (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 14 })
                        .togetherWith(fadeOut(tween(100)))
                },
                label = "destination",
                modifier = Modifier.padding(padding).fillMaxSize(),
            ) { screen ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Column(Modifier.widthIn(max = 600.dp).fillMaxWidth().fillMaxHeight()
                        .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
                        NoxBrandHeader()
                        when (screen) {
                            Destination.Connection -> if (state.directory.nickname == null && !state.directory.localMode) {
                                NicknameScreen(state, onOpenProfile,
                                    onUseLocal = { onUseLocalMode(); destination = Destination.Connection },
                                    onLogout = onLogoutProfile)
                            } else ConnectionScreen(state, elapsedSeconds,
                                onImport, onConnect, onDisconnect, onProfiles = { profilesOpen = true },
                                onServers = { destination = Destination.Servers })
                            Destination.Servers -> ServerListScreen(state,
                                onSelect = { onSelect(it); destination = Destination.Connection },
                                onRefresh = onRefreshServers, onProfile = { destination = Destination.Profile })
                            Destination.Settings -> SettingsScreen(state.theme, onTheme, onAbout = { about = true },
                                onOpenCores = { destination = Destination.CoreSettings },
                                directory = state.directory, onOpenProfile = { destination = Destination.Profile })
                            Destination.CoreSettings -> CoreSettingsScreen(
                                state.coreSettings, onCoreSettingsChange, onResetCoreSettings,
                                onBack = { destination = Destination.Settings }, connected = state.busy)
                            Destination.Profile -> NicknameScreen(state, onOpenProfile,
                                onUseLocal = { onUseLocalMode(); destination = Destination.Connection },
                                onLogout = onLogoutProfile)
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }
        if (profilesOpen) ProfilesSheet(state, onDismiss = { profilesOpen = false },
            onImport = { profilesOpen = false; onImport() },
            onSelect = { onSelect(it); profilesOpen = false }, onDelete = { deleteId = it })
        deleteId?.let { id ->
            AlertDialog(onDismissRequest = { deleteId = null },
                title = { Text(stringResource(R.string.profile_delete_title)) },
                text = { Text(state.profiles.firstOrNull { it.id == id }?.displayName().orEmpty()) },
                dismissButton = { TextButton(onClick = { deleteId = null }) { Text(stringResource(R.string.action_cancel)) } },
                confirmButton = { TextButton(onClick = { onRemove(id); deleteId = null }) {
                    Text(stringResource(R.string.action_delete))
                } })
        }
        if (about) AlertDialog(onDismissRequest = { about = false },
            title = { Text(stringResource(R.string.about_title)) },
            text = { Text(stringResource(R.string.about_body, stringResource(R.string.app_version))) },
            confirmButton = { TextButton(onClick = { about = false }) { Text(stringResource(R.string.action_close)) } })
    }
}
