package app.nox.vpn.engine

import app.nox.vpn.domain.VpnCore
import org.json.JSONObject

object CoreRouting {
    fun candidates(input: String): List<VpnCore> {
        val raw = input.trim()
        if (raw.startsWith("{")) {
            val root = JSONObject(raw)
            if (root.has("profiles") || root.has("activeProfile")) return listOf(VpnCore.Hiddify)
            val outbound = root.optJSONArray("outbounds")?.optJSONObject(0)
                ?: error("No outbounds")
            return when {
                outbound.has("protocol") -> listOf(VpnCore.Xray)
                outbound.has("type") -> listOf(VpnCore.Hiddify)
                else -> error("Unknown JSON configuration format")
            }
        }
        return when (raw.substringBefore("://").lowercase()) {
            "vless", "trojan", "ss" -> VpnCore.defaultOrder
            "mieru", "mierus" -> listOf(VpnCore.Hiddify)
            else -> error("Unsupported VPN protocol")
        }
    }
}
