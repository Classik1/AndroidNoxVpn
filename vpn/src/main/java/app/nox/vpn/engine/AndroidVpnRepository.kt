package app.nox.vpn.engine

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import app.nox.vpn.domain.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Service and activity share this process; UI does not own the tunnel lifetime. */
object TunnelState {
    val mutable = MutableStateFlow(Connection())
    val state = mutable.asStateFlow()
    @Volatile var serviceAlive = false
}

class AndroidVpnRepository(private val context: Context) : VpnRepository {
    override val connection = TunnelState.state
    override fun isActive() = TunnelState.serviceAlive
    override fun connect(profile: Profile, settings: CoreSettings) {
        android.util.Log.i("NoxVpn", "Repository connect profile=${profile.name} source=${profile.source}")
        // Clear a stale phase left by an interrupted service before a new start.
        if (TunnelState.mutable.value.phase != VpnPhase.Idle) TunnelState.mutable.value = Connection()
        val intent = Intent(context, NoxVpnService::class.java)
            .putExtra("config", profile.config).putExtra("name", profile.name)
        runCatching {
            ContextCompat.startForegroundService(context, CoreSettingsWire.write(intent, settings.normalized()))
        }.onFailure { android.util.Log.e("NoxVpn", "startForegroundService failed", it); throw it }
    }
    override fun disconnect() {
        context.startService(Intent(context, NoxVpnService::class.java).setAction(NoxVpnService.STOP))
    }
}
