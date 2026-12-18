package app.nox.vpn.feature.main

import app.nox.vpn.domain.*

data class ProfileSelectionResult(val revision: Long, val profileId: String, val succeeded: Boolean)

data class NoxUiState(
    val profiles: List<Profile> = emptyList(),
    val selectedId: String? = null,
    val connection: Connection = Connection(),
    val message: NoxMessage? = null,
    val loading: Boolean = true,
    val importing: Boolean = false,
    val selecting: Boolean = false,
    val theme: AppTheme = AppTheme.System,
    val coreSettings: CoreSettings = CoreSettings(),
    val directory: DirectoryState = DirectoryState(),
    val selectionResult: ProfileSelectionResult? = null,
) {
    val selected get() = profiles.firstOrNull { it.id == selectedId }
    val busy get() = connection.phase in listOf(VpnPhase.Connecting, VpnPhase.Connected, VpnPhase.Stopping)
    val remoteServers get() = profiles.filter { it.source == ProfileSource.Api }
}
