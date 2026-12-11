package app.nox.vpn.domain

import kotlinx.coroutines.flow.StateFlow

enum class ProfileSource { Clipboard, Api }

data class Profile(
    val id: String,
    val name: String,
    val protocol: String,
    val config: String,
    val cores: List<VpnCore> = VpnCore.defaultOrder,
    val source: ProfileSource = ProfileSource.Clipboard,
    val countryCode: String = "",
    val location: String = "",
)
enum class VpnPhase { Idle, Connecting, Connected, Stopping, Error }
enum class ConnectionError { Unreachable, CoreStopped, InvalidConfig }
enum class VpnCore {
    Xray, Hiddify;

    companion object {
        /** Shared URI protocols start with the CLI Xray core; Hiddify is the fallback. */
        val defaultOrder: List<VpnCore> = listOf(Xray, Hiddify)
    }
}
data class Connection(
    val phase: VpnPhase = VpnPhase.Idle,
    val since: Long = 0,
    val error: ConnectionError? = null,
    val core: VpnCore? = null,
    val attemptedCores: List<VpnCore> = emptyList(),
)

interface ProfileRepository {
    val profiles: StateFlow<List<Profile>>
    val selectedId: StateFlow<String?>
    suspend fun load()
    suspend fun import(text: String): Profile
    suspend fun select(id: String)
    suspend fun remove(id: String)
}

interface VpnRepository {
    val connection: StateFlow<Connection>
    fun connect(profile: Profile, settings: CoreSettings = CoreSettings())
    fun disconnect()
    /** False when a previous attempt left a stale phase but no live VpnService remains. */
    fun isActive(): Boolean = true
}

class ImportProfile(private val repository: ProfileRepository) {
    suspend operator fun invoke(text: String) = repository.import(text)
}
