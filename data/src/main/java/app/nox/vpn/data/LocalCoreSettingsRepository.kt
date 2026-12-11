package app.nox.vpn.data

import android.content.Context
import app.nox.vpn.domain.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class LocalCoreSettingsRepository(context: Context) : CoreSettingsRepository {
    private val preferences = context.getSharedPreferences("core_settings", Context.MODE_PRIVATE)
    private inline fun <reified T : Enum<T>> readEnum(key: String, fallback: T): T =
        runCatching { enumValueOf<T>(preferences.getString(key, null).orEmpty()) }.getOrDefault(fallback)
    private val mutable = MutableStateFlow(CoreSettings(
        automaticFallback = preferences.getBoolean("fallback", true),
        attemptTimeoutSeconds = preferences.getInt("timeout", 20),
        mtu = preferences.getInt("mtu", 1500),
        dns = readEnum("dns", TunnelDns.Google),
        xray = XraySettings(
            muxEnabled = preferences.getBoolean("xray.mux", false),
            concurrency = preferences.getInt("xray.concurrency", 8),
            xudpConcurrency = preferences.getInt("xray.xudp", 8),
            xudp443 = readEnum("xray.udp443", Xudp443.Reject),
        ),
        hiddify = HiddifySettings(
            muxEnabled = preferences.getBoolean("hiddify.mux", false),
            protocol = readEnum("hiddify.protocol", MultiplexProtocol.H2mux),
            maxConnections = preferences.getInt("hiddify.connections", 4),
            padding = preferences.getBoolean("hiddify.padding", false),
            tunStack = readEnum("hiddify.stack", TunStack.Mixed),
        ),
    ).normalized())
    override val settings = mutable.asStateFlow()
    override fun update(settings: CoreSettings) {
        val value = settings.normalized()
        preferences.edit()
            .putBoolean("fallback", value.automaticFallback)
            .putInt("timeout", value.attemptTimeoutSeconds)
            .putInt("mtu", value.mtu)
            .putString("dns", value.dns.name)
            .putBoolean("xray.mux", value.xray.muxEnabled)
            .putInt("xray.concurrency", value.xray.concurrency)
            .putInt("xray.xudp", value.xray.xudpConcurrency)
            .putString("xray.udp443", value.xray.xudp443.name)
            .putBoolean("hiddify.mux", value.hiddify.muxEnabled)
            .putString("hiddify.protocol", value.hiddify.protocol.name)
            .putInt("hiddify.connections", value.hiddify.maxConnections)
            .putBoolean("hiddify.padding", value.hiddify.padding)
            .putString("hiddify.stack", value.hiddify.tunStack.name)
            .apply()
        mutable.value = value
    }
}
