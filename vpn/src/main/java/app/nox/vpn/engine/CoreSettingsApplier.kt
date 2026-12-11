package app.nox.vpn.engine

import app.nox.vpn.domain.*
import org.json.JSONObject

/** Call only for generated URI configs. Imported JSON keeps its outbound/DNS settings. */
internal object CoreSettingsApplier {
    fun xray(root: JSONObject, settings: XraySettings) {
        val outbounds = root.optJSONArray("outbounds") ?: return
        for (index in 0 until outbounds.length()) {
            val outbound = outbounds.optJSONObject(index) ?: continue
            val protocol = outbound.optString("protocol")
            if (protocol !in listOf("vless", "trojan")) continue
            val network = outbound.optJSONObject("streamSettings")?.optString("network", "tcp") ?: "tcp"
            val users = outbound.optJSONObject("settings")?.optJSONArray("vnext")
                ?.optJSONObject(0)?.optJSONArray("users")
            val vision = (0 until (users?.length() ?: 0)).any {
                users?.optJSONObject(it)?.optString("flow")?.startsWith("xtls-rprx-vision") == true
            }
            val enabled = settings.muxEnabled && !vision && network in listOf("tcp", "raw", "ws", "httpupgrade")
            val mux = JSONObject().put("enabled", enabled)
                .put("concurrency", if (enabled) settings.concurrency else -1)
            if (protocol == "vless") {
                mux.put("xudpConcurrency", settings.xudpConcurrency)
                    .put("xudpProxyUDP443", settings.xudp443.wireValue)
            }
            outbound.put("mux", mux)
        }
    }

    fun hiddify(root: JSONObject, settings: CoreSettings) {
        val servers = root.optJSONObject("dns")?.optJSONArray("servers")
        for (index in 0 until (servers?.length() ?: 0)) {
            val server = servers?.optJSONObject(index) ?: continue
            if (server.optString("type") in listOf("udp", "https", "tls", "tcp")) {
                server.put("server", if (server.optString("tag") == "dns-backup")
                    settings.dns.secondary else settings.dns.address)
                // Never inject TLS objects: bundled cores may reject them and fail the tunnel.
                server.remove("tls")
            }
        }
        val outbounds = root.optJSONArray("outbounds") ?: return
        for (index in 0 until outbounds.length()) {
            val outbound = outbounds.optJSONObject(index) ?: continue
            if (outbound.optString("type") !in listOf("vless", "trojan", "shadowsocks")) continue
            val vision = outbound.optString("flow").startsWith("xtls-rprx-vision")
            val grpc = outbound.optJSONObject("transport")?.optString("type") == "grpc"
            if (settings.hiddify.muxEnabled && !vision && !grpc) {
                outbound.put("multiplex", JSONObject().put("enabled", true)
                    .put("protocol", settings.hiddify.protocol.wireValue)
                    .put("max_connections", settings.hiddify.maxConnections)
                    .put("padding", settings.hiddify.padding))
            } else outbound.remove("multiplex")
        }
    }
}
