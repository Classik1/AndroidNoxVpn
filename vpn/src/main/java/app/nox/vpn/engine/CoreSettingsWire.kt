package app.nox.vpn.engine

import android.content.Intent
import app.nox.vpn.domain.*
import org.json.JSONObject

/** One immutable snapshot is used for the entire attempt/fallback chain. */
internal object CoreSettingsWire {
    private const val EXTRA = "app.nox.vpn.CORE_SETTINGS"
    fun write(intent: Intent, value: CoreSettings): Intent = intent.putExtra(EXTRA, JSONObject()
        .put("fallback", value.automaticFallback).put("timeout", value.attemptTimeoutSeconds)
        .put("mtu", value.mtu).put("dns", value.dns.name)
        .put("xrayMux", value.xray.muxEnabled).put("concurrency", value.xray.concurrency)
        .put("xudp", value.xray.xudpConcurrency).put("udp443", value.xray.xudp443.name)
        .put("hiddifyMux", value.hiddify.muxEnabled).put("multiplex", value.hiddify.protocol.name)
        .put("connections", value.hiddify.maxConnections).put("padding", value.hiddify.padding)
        .put("stack", value.hiddify.tunStack.name).toString())

    fun read(intent: Intent): CoreSettings = runCatching {
        val json = JSONObject(intent.getStringExtra(EXTRA) ?: "{}")
        CoreSettings(
            automaticFallback = json.optBoolean("fallback", true),
            attemptTimeoutSeconds = json.optInt("timeout", 20),
            mtu = json.optInt("mtu", 1500),
            dns = readEnum(json.optString("dns"), TunnelDns.Google),
            xray = XraySettings(json.optBoolean("xrayMux"), json.optInt("concurrency", 8),
                json.optInt("xudp", 8), readEnum(json.optString("udp443"), Xudp443.Reject)),
            hiddify = HiddifySettings(json.optBoolean("hiddifyMux"),
                readEnum(json.optString("multiplex"), MultiplexProtocol.H2mux),
                json.optInt("connections", 4), json.optBoolean("padding"),
                readEnum(json.optString("stack"), TunStack.Mixed)),
        ).normalized()
    }.getOrDefault(CoreSettings())

    private inline fun <reified T : Enum<T>> readEnum(value: String, fallback: T) =
        runCatching { enumValueOf<T>(value) }.getOrDefault(fallback)
}
