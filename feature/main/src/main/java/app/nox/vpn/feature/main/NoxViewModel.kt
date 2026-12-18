package app.nox.vpn.feature.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.nox.vpn.domain.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

class NoxViewModel(
    private val profiles: ProfileRepository,
    private val vpn: VpnRepository,
    private val themes: ThemeRepository,
    private val coreSettings: CoreSettingsRepository,
    private val directory: ServerDirectoryRepository,
) : ViewModel() {
    private val message = MutableStateFlow<NoxMessage?>(null)
    private val loading = MutableStateFlow(true)
    private val importing = MutableStateFlow(false)
    private val selecting = MutableStateFlow(false)
    private val selectionResult = MutableStateFlow<ProfileSelectionResult?>(null)
    private var selectionRevision = 0L
    private val directoryBusy = MutableStateFlow(false)
    private val tunnelBusy get() = vpn.isActive() && vpn.connection.value.phase in
        listOf(VpnPhase.Connecting, VpnPhase.Connected, VpnPhase.Stopping)
    val state = combine(
        combine(profiles.profiles, profiles.selectedId, vpn.connection) { p, id, c -> NoxUiState(p, id, c) },
        message, loading, importing, themes.theme
    ) { s, m, l, i, t -> s.copy(message = m, loading = l, importing = i, theme = t) }
        .combine(coreSettings.settings) { state, settings -> state.copy(coreSettings = settings) }
        .combine(directory.state) { state, remote -> state.copy(directory = remote) }
        .combine(selecting) { state, pending -> state.copy(selecting = pending) }
        .combine(selectionResult) { state, result -> state.copy(selectionResult = result) }
        .combine(directoryBusy) { state, pending ->
            state.copy(directory = state.directory.copy(loading = state.directory.loading || pending))
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, NoxUiState())
    init {
        viewModelScope.launch {
            val loaded = runCatching { profiles.load(); directory.load() }
                .onFailure { message.value = NoxMessage.StorageReadFailed }.isSuccess
            loading.value = false
            if (loaded && directory.state.value.nickname != null) {
                directoryAction { directory.refresh() }
            }
        }
    }
    fun import(text: String) {
        if (tunnelBusy || importing.value || loading.value) return
        importing.value = true
        viewModelScope.launch {
            try {
                ImportProfile(profiles)(text)
                message.value = NoxMessage.ProfileImported
            } catch (e: ProfileImportException) { message.value = NoxMessage.ImportFailed(e.problem) }
            catch (e: Exception) { message.value = NoxMessage.ImportFailed(ImportProblem.Invalid) }
            finally { importing.value = false }
        }
    }
    fun select(id: String) {
        if (!tunnelBusy && !selecting.value) {
            selecting.value = true
            val revision = ++selectionRevision
            viewModelScope.launch {
                try {
                    profiles.select(id)
                    selectionResult.value = ProfileSelectionResult(revision, id, true)
                }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) {
                    selectionResult.value = ProfileSelectionResult(revision, id, false)
                    message.value = NoxMessage.SelectFailed
                }
                finally { selecting.value = false }
            }
        }
    }
    fun remove(id: String) {
        if (!tunnelBusy) viewModelScope.launch {
            runCatching { profiles.remove(id) }.onFailure { message.value = NoxMessage.DeleteFailed }
        }
    }
    fun connect() {
        // Directory/API availability must never block starting the VPN.
        if (loading.value || tunnelBusy || selecting.value) {
            android.util.Log.i("NoxVpn", "VM connect ignored loading=${loading.value} busy=$tunnelBusy selecting=${selecting.value}")
            return
        }
        val profile = profiles.profiles.value.firstOrNull { it.id == profiles.selectedId.value }
        if (profile == null) {
            android.util.Log.i("NoxVpn", "VM connect ignored: no selected profile")
            return
        }
        if (profile.source == ProfileSource.Api && directory.state.value.nickname == null) return
        runCatching { vpn.connect(profile, coreSettings.settings.value) }.onFailure { message.value = NoxMessage.LaunchDenied }
    }
    fun disconnect() {
        runCatching { vpn.disconnect() }.onFailure { message.value = NoxMessage.LaunchDenied }
    }
    fun permissionDenied() { message.value = NoxMessage.PermissionDenied }
    fun dismissMessage() { message.value = null }
    fun selectTheme(theme: AppTheme) { themes.select(theme) }
    fun updateCoreSettings(settings: CoreSettings) { coreSettings.update(settings) }
    fun resetCoreSettings() { coreSettings.reset() }
    fun openProfile(endpoint: String, nickname: String) {
        directoryAction { directory.open(endpoint, nickname) }
    }
    fun refreshServers() {
        directoryAction { directory.refresh() }
    }
    fun logoutProfile() {
        directoryAction { directory.logout() }
    }
    fun useLocalMode() {
        directoryAction { directory.useLocalMode() }
    }

    private fun directoryAction(action: suspend () -> Unit) {
        if (tunnelBusy || directoryBusy.value || loading.value || importing.value || selecting.value) return
        directoryBusy.value = true
        viewModelScope.launch {
            try { action() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { message.value = NoxMessage.StorageReadFailed }
            finally { directoryBusy.value = false }
        }
    }
}
