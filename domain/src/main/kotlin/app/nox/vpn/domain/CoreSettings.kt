package app.nox.vpn.domain

import kotlinx.coroutines.flow.StateFlow

enum class TunnelDns(val address: String, val secondary: String, val tlsServerName: String) {
    Google("8.8.8.8", "8.8.4.4", "dns.google"),
    Cloudflare("1.1.1.1", "1.0.0.1", "cloudflare-dns.com"),
    Quad9("9.9.9.9", "149.112.112.112", "dns.quad9.net"),
}
enum class Xudp443(val wireValue: String) { Reject("reject"), Allow("allow"), Skip("skip") }
enum class MultiplexProtocol(val wireValue: String) { H2mux("h2mux"), Smux("smux"), Yamux("yamux") }
enum class TunStack(val wireValue: String) { Mixed("mixed"), System("system"), Gvisor("gvisor") }

data class XraySettings(
    val muxEnabled: Boolean = false,
    val concurrency: Int = 8,
    val xudpConcurrency: Int = 8,
    val xudp443: Xudp443 = Xudp443.Reject,
)
data class HiddifySettings(
    val muxEnabled: Boolean = false,
    val protocol: MultiplexProtocol = MultiplexProtocol.H2mux,
    val maxConnections: Int = 4,
    val padding: Boolean = false,
    val tunStack: TunStack = TunStack.Mixed,
)
data class CoreSettings(
    val automaticFallback: Boolean = true,
    val attemptTimeoutSeconds: Int = 20,
    val mtu: Int = 1500,
    val dns: TunnelDns = TunnelDns.Google,
    val xray: XraySettings = XraySettings(),
    val hiddify: HiddifySettings = HiddifySettings(),
) {
    fun normalized() = copy(
        attemptTimeoutSeconds = attemptTimeoutSeconds.takeIf { it in timeoutOptions } ?: 20,
        mtu = mtu.takeIf { it in mtuOptions } ?: 1500,
        xray = xray.copy(
            concurrency = xray.concurrency.takeIf { it in concurrencyOptions } ?: 8,
            xudpConcurrency = xray.xudpConcurrency.takeIf { it in xudpOptions } ?: 8,
        ),
        hiddify = hiddify.copy(maxConnections = hiddify.maxConnections.takeIf { it in connectionOptions } ?: 4),
    )

    companion object {
        val timeoutOptions = listOf(10, 20, 30, 45)
        val mtuOptions = listOf(1280, 1400, 1500)
        val concurrencyOptions = listOf(1, 4, 8, 16)
        val xudpOptions = listOf(0, 4, 8, 16)
        val connectionOptions = listOf(1, 2, 4, 8)
    }
}

interface CoreSettingsRepository {
    val settings: StateFlow<CoreSettings>
    fun update(settings: CoreSettings)
    fun reset() = update(CoreSettings())
}
