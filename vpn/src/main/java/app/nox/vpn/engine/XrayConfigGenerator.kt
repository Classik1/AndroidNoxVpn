package app.nox.vpn.engine

import android.net.Uri
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import app.nox.vpn.domain.CoreSettings

object XrayConfigGenerator {
    fun generate(input: String, port: Int, username: String, password: String,
        settings: CoreSettings = CoreSettings()): String {
        val text = input.trim()
        val root = if (text.startsWith("{")) {
            JSONObject(text).also {
                val outbounds = it.optJSONArray("outbounds")
                require(outbounds != null && outbounds.length() > 0 &&
                    outbounds.getJSONObject(0).has("protocol")) {
                    "Xray requires Xray JSON, not Hiddify/sing-box or Mieru JSON"
                }
            }
        } else {
            JSONObject().put("outbounds", JSONArray().put(outbound(text)))
        }
        // Импортированные inbounds заменяем закрытым локальным listener.
        root.put("inbounds", JSONArray().put(JSONObject()
            .put("tag", "nox-tun").put("listen", "127.0.0.1").put("port", port)
            .put("protocol", "socks").put("settings", JSONObject()
                .put("udp", true).put("auth", "password").put("accounts", JSONArray()
                    .put(JSONObject().put("user", username).put("pass", password))))))
        root.remove("api")
        root.remove("stats")
        root.remove("metrics")
        root.put("log", JSONObject().put("loglevel", "none").put("access", "none"))
        if (!text.startsWith("{")) CoreSettingsApplier.xray(root, settings.normalized().xray)
        return root.toString()
    }

    private fun decode(value: String): String = String(
        runCatching { Base64.decode(value, Base64.URL_SAFE or Base64.NO_WRAP) }
            .getOrElse { Base64.decode(value, Base64.DEFAULT) }, Charsets.UTF_8)

    private fun outbound(text: String): JSONObject {
        val uri = Uri.parse(text)
        val protocol = uri.scheme
        require(protocol in listOf("vless", "trojan", "ss")) {
            "Xray supports VLESS, Trojan, Shadowsocks and Xray JSON; use Hiddify for ${uri.scheme}"
        }
        // SIP002 plus legacy base64(method:password@host:port).
        if (protocol == "ss" && '@' !in text.substringBefore('#').substringBefore('?')) {
            return outbound("ss://${decode(text.substringAfter("ss://").substringBefore('#'))}")
        }
        val host = requireNotNull(uri.host) { "Missing server address" }
        require(uri.port in 1..65535) { "Missing or invalid server port" }
        val server = JSONObject().put("address", host).put("port", uri.port)
        val settings = JSONObject()
        val result = JSONObject().put("tag", "proxy")
            .put("protocol", if (protocol == "ss") "shadowsocks" else protocol)
        val userInfo = uri.userInfo.orEmpty()
        when (protocol) {
            "vless" -> {
                val user = JSONObject().put("id", userInfo).put("encryption",
                    uri.getQueryParameter("encryption") ?: "none")
                uri.getQueryParameter("flow")?.takeIf { it.isNotBlank() }?.let { user.put("flow", it) }
                settings.put("vnext", JSONArray().put(server.put("users", JSONArray().put(user))))
                // Mux/XUDP are applied centrally after generating the outbound.
            }
            "trojan" -> settings.put("servers", JSONArray().put(server.put("password", userInfo)))
            "ss" -> {
                require(uri.getQueryParameter("plugin").isNullOrBlank()) {
                    "Shadowsocks plugins are not supported by this Xray adapter"
                }
                val credentials = if (':' in userInfo) userInfo else decode(userInfo)
                require(':' in credentials) { "Invalid Shadowsocks credentials" }
                settings.put("servers", JSONArray().put(server
                    .put("method", credentials.substringBefore(':'))
                    .put("password", credentials.substringAfter(':'))))
            }
        }
        result.put("settings", settings)
        if (protocol == "ss") return result
        val network = uri.getQueryParameter("type") ?: "tcp"
        require(network in listOf("tcp", "raw", "ws", "grpc", "httpupgrade", "xhttp")) {
            "Unsupported Xray transport: $network"
        }
        val security = uri.getQueryParameter("security") ?: if (protocol == "trojan") "tls" else "none"
        require(security in listOf("none", "tls", "reality")) { "Unsupported security: $security" }
        val stream = JSONObject().put("network", network).put("security", security)
        if (security != "none") {
            val tls = JSONObject().put("serverName", uri.getQueryParameter("sni") ?: host)
            uri.getQueryParameter("fp")?.let { tls.put("fingerprint", it) }
            if (security == "reality") {
                if (!tls.has("fingerprint")) tls.put("fingerprint", "chrome")
                tls.put("publicKey", uri.getQueryParameter("pbk") ?: "")
                tls.put("shortId", uri.getQueryParameter("sid") ?: "")
                uri.getQueryParameter("spx")?.let { tls.put("spiderX", it) }
            } else {
                uri.getQueryParameter("alpn")?.let { tls.put("alpn", JSONArray(it.split(','))) }
                tls.put("allowInsecure", uri.getQueryParameter("allowInsecure") == "1")
            }
            stream.put("${security}Settings", tls)
        }
        when (network) {
            "ws", "httpupgrade", "xhttp" -> {
                val transport = JSONObject().put("path", uri.getQueryParameter("path") ?: "/")
                uri.getQueryParameter("host")?.let {
                    if (network == "ws") transport.put("headers", JSONObject().put("Host", it))
                    else transport.put("host", it)
                }
                if (network == "xhttp") {
                    transport.put("mode", uri.getQueryParameter("mode") ?: "auto")
                    uri.getQueryParameter("extra")?.takeIf { it.isNotBlank() }?.let {
                        transport.put("extra", JSONObject(it))
                    }
                    uri.getQueryParameter("x_padding_bytes")?.let {
                        val extra = transport.optJSONObject("extra") ?: JSONObject()
                        if (!extra.has("xPaddingBytes")) extra.put("xPaddingBytes", it)
                        transport.put("extra", extra)
                    }
                }
                stream.put("${network}Settings", transport)
            }
            "grpc" -> stream.put("grpcSettings", JSONObject()
                .put("serviceName", uri.getQueryParameter("serviceName") ?: "")
                .put("multiMode", uri.getQueryParameter("mode") == "multi"))
        }
        return result.put("streamSettings", stream)
    }
}
