package app.nox.vpn.engine

import org.json.JSONArray
import org.json.JSONObject

// Маскирование выполняется до записи на диск и отправки через IPC.
class XrayLogSanitizer(config: String) {
    private val secrets = mutableSetOf<String>()
    init {
        runCatching { collect(JSONObject(config)) }
    }

    private fun collect(value: Any?) {
        when (value) {
            is JSONObject -> value.keys().forEach { key ->
                val child = value.opt(key)
                if (key.lowercase() in SECRET_FIELDS && child is String && child.isNotEmpty()) {
                    secrets += child
                }
                collect(child)
            }
            is JSONArray -> (0 until value.length()).forEach { collect(value.opt(it)) }
        }
    }

    fun sanitize(raw: String): String {
        if (raw.length > 8192) return "[oversized native log omitted]"
        var text = raw.replace(Regex("[\\p{Cntrl}&&[^\\t]]"), " ")
        secrets.sortedByDescending { it.length }.forEach {
            text = if (it.length >= 4) text.replace(it, "<redacted>")
            else Regex("(?<![\\p{L}\\p{N}_])${Regex.escape(it)}(?![\\p{L}\\p{N}_])")
                .replace(text, "<redacted>")
        }
        text = URI.replace(text, "<uri>")
        text = EMAIL.replace(text, "<email>")
        text = UUID.replace(text, "<id>")
        text = NAMED_SECRET.replace(text) { "${it.groupValues[1]}=<redacted>" }
        text = LONG_TOKEN.replace(text, "<token>")
        text = IPV4.replace(text, "<ip>")
        text = IPV6.replace(text, "<ip>")
        text = HOST.replace(text, "<host>")
        return text.take(1600)
    }

    companion object {
        private val SECRET_FIELDS = setOf("id", "uuid", "user", "username", "pass", "password",
            "privatekey", "private_key", "publickey", "public_key", "shortid", "short_id",
            "token", "secretkey", "secret_key", "address", "server", "servername", "server_name", "host")
        private val URI = Regex("(?i)\\b[a-z][a-z0-9+.-]*://\\S+")
        private val EMAIL = Regex("[\\w.+-]+@[\\w.-]+")
        private val UUID = Regex("(?i)\\b[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}\\b")
        private val NAMED_SECRET = Regex(
            "(?i)[\"']?(password|private_?key|public_?key|short_?id|token|uuid|secret_?key)[\"']?\\s*[:=]\\s*[\"']?[^\\s,\"'}]+")
        private val LONG_TOKEN = Regex("(?<![\\w])[A-Za-z0-9_+/=-]{32,}")
        private val IPV4 = Regex("(?<![\\w])(?:\\d{1,3}\\.){3}\\d{1,3}(?![\\w])")
        private val IPV6 = Regex("(?i)\\[?[0-9a-f]{0,4}(?::[0-9a-f]{0,4}){2,}(?:%\\w+)?]?")
        private val HOST = Regex("(?i)(?<![\\w])(?:[a-z0-9-]+\\.)+[a-z]{2,63}(?![\\w])")
    }
}
