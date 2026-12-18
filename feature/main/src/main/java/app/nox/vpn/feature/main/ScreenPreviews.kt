package app.nox.vpn.feature.main

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.nox.vpn.domain.*
import app.nox.vpn.uikit.*

/** Preview fixtures never instantiate repositories, native cores or a ViewModel. */
@Composable
private fun previewState(phase: VpnPhase = VpnPhase.Idle, theme: AppTheme = AppTheme.Light): NoxUiState {
    val profile = Profile("preview", stringResource(R.string.preview_profile_name), "VLESS", "")
    return NoxUiState(
        profiles = listOf(profile), selectedId = profile.id, loading = false, theme = theme,
        connection = Connection(
            phase = phase,
            core = when (phase) {
                VpnPhase.Connected -> VpnCore.Xray
                VpnPhase.Connecting -> VpnCore.Xray
                else -> null
            },
            attemptedCores = when (phase) {
                VpnPhase.Connecting -> listOf(VpnCore.Xray)
                VpnPhase.Connected -> listOf(VpnCore.Xray)
                else -> emptyList()
            },
        ),
    )
}

@Composable
private fun PreviewFrame(theme: AppTheme, content: @Composable () -> Unit) {
    NoxTheme(theme.toUiTheme()) {
        Surface(color = LocalNoxColors.current.background) {
            Box {
            NoxAtmosphere(Modifier.fillMaxWidth().height(360.dp))
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
                NoxBrandHeader()
                content()
            }
            }
        }
    }
}

@Preview(name = "Connection / Idle", group = "Connection", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun ConnectionIdlePreview() {
    PreviewFrame(AppTheme.Light) {
        ConnectionScreen(previewState(), 0, {}, {}, {}, {})
    }
}

@Preview(name = "Connection / Onyx", group = "Connection", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun ConnectionOnyxPreview() {
    PreviewFrame(AppTheme.Dark) {
        ConnectionScreen(previewState(theme = AppTheme.Dark), 0, {}, {}, {}, {})
    }
}

@Preview(name = "Connection / No config", group = "Connection", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun ConnectionEmptyPreview() {
    PreviewFrame(AppTheme.Light) {
        ConnectionScreen(NoxUiState(loading = false), 0, {}, {}, {}, {})
    }
}

@Preview(name = "Connection / Connected", group = "Connection", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun ConnectionConnectedPreview() {
    PreviewFrame(AppTheme.Dark) {
        ConnectionScreen(previewState(VpnPhase.Connected, AppTheme.Dark), 3782, {}, {}, {}, {})
    }
}

@Preview(name = "Connection / Hiddify fallback", group = "Connection", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun ConnectionFallbackPreview() {
    PreviewFrame(AppTheme.Midnight) {
        val state = previewState(VpnPhase.Connecting, AppTheme.Midnight)
        ConnectionScreen(state.copy(connection = state.connection.copy(core = VpnCore.Hiddify,
            attemptedCores = VpnCore.defaultOrder)), 0, {}, {}, {}, {})
    }
}

@Preview(name = "Connection / Error", group = "Connection", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun ConnectionErrorPreview() {
    PreviewFrame(AppTheme.Light) {
        val state = previewState().copy(connection = Connection(VpnPhase.Error,
            error = ConnectionError.Unreachable, core = VpnCore.Xray,
            attemptedCores = VpnCore.defaultOrder))
        ConnectionScreen(state, 0, {}, {}, {}, {})
    }
}

@Preview(name = "Settings / Light", group = "Settings", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun SettingsLightPreview() {
    PreviewFrame(AppTheme.Light) { SettingsScreen(AppTheme.Light, {}, {}) }
}

@Preview(name = "Settings / Dark", group = "Settings", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun SettingsDarkPreview() {
    PreviewFrame(AppTheme.Dark) { SettingsScreen(AppTheme.Dark, {}, {}) }
}

@Preview(name = "Settings / Midnight", group = "Settings", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun SettingsMidnightPreview() {
    PreviewFrame(AppTheme.Midnight) { SettingsScreen(AppTheme.Midnight, {}, {}) }
}

@Preview(name = "Settings / System", group = "Settings", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun SettingsSystemPreview() {
    PreviewFrame(AppTheme.System) { SettingsScreen(AppTheme.System, {}, {}) }
}

@Preview(name = "Main / Full screen", group = "Navigation", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun MainScreenPreview() {
    NoxScreen(previewState().copy(directory = DirectoryState(localMode = true)), {}, {}, {}, {}, {}, {}, {})
}

@Preview(name = "Cores / Defaults", group = "Core settings", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun CoreSettingsPreview() {
    var settings by remember { mutableStateOf(CoreSettings()) }
    PreviewFrame(AppTheme.Light) {
        CoreSettingsScreen(settings, { settings = it }, { settings = CoreSettings() }, {})
    }
}

@Preview(name = "Cores / Mux enabled", group = "Core settings", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun CoreSettingsMuxPreview() {
    var settings by remember {
        mutableStateOf(CoreSettings(xray = XraySettings(muxEnabled = true),
            hiddify = HiddifySettings(muxEnabled = true)))
    }
    PreviewFrame(AppTheme.Dark) {
        CoreSettingsScreen(settings, { settings = it }, { settings = CoreSettings() }, {}, connected = true)
    }
}

@Composable
private fun directoryPreviewState(): NoxUiState {
    val servers = listOf(
        Profile("api:preview-one", stringResource(R.string.preview_server_one), "VLESS", "",
            source = ProfileSource.Api, countryCode = "DE", location = stringResource(R.string.preview_location_one)),
        Profile("api:preview-two", stringResource(R.string.preview_server_two), "TROJAN", "",
            source = ProfileSource.Api, countryCode = "NL", location = stringResource(R.string.preview_location_two)),
    )
    return NoxUiState(profiles = servers, selectedId = servers.first().id, loading = false,
        directory = DirectoryState(endpoint = "https://api.example.com",
            nickname = "nox_demo", displayName = "NOX Demo", syncedAt = 1))
}

@Preview(name = "Profile / Nickname", group = "Directory", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun NicknamePreview() {
    PreviewFrame(AppTheme.Light) {
        NicknameScreen(NoxUiState(loading = false,
            directory = DirectoryState(endpoint = "https://api.example.com")), { _, _ -> }, {}, {})
    }
}

@Preview(name = "Servers / API", group = "Directory", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun ServersPreview() {
    PreviewFrame(AppTheme.Light) { ServerListScreen(directoryPreviewState(), {}, {}, {}) }
}

@Preview(name = "Servers / Offline cache", group = "Directory", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun OfflineServersPreview() {
    PreviewFrame(AppTheme.Dark) {
        val state = directoryPreviewState()
        ServerListScreen(state.copy(directory = state.directory.copy(problem = DirectoryProblem.Network)), {}, {}, {})
    }
}

@Preview(name = "Main / API profile", group = "Directory", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun ApiMainPreview() {
    NoxScreen(directoryPreviewState(), {}, {}, {}, {}, {}, {}, {})
}

@Preview(name = "Connection / 320dp / Large text", group = "Accessibility",
    widthDp = 320, heightDp = 760, fontScale = 1.5f, showBackground = true)
@Composable
private fun ConnectionAccessiblePreview() {
    PreviewFrame(AppTheme.Light) {
        ConnectionScreen(previewState(), 0, {}, {}, {}, {})
    }
}

@Preview(name = "Settings / Large text", group = "Accessibility",
    widthDp = 360, heightDp = 800, fontScale = 1.5f, showBackground = true)
@Composable
private fun SettingsAccessiblePreview() {
    PreviewFrame(AppTheme.Dark) { SettingsScreen(AppTheme.Dark, {}, {}) }
}
