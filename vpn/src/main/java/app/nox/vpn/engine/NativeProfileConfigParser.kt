package app.nox.vpn.engine

import android.net.Uri
import app.nox.vpn.domain.*
import org.json.JSONObject

class NativeProfileConfigParser : ProfileConfigParser {
    override fun parse(input: String): ParsedProfile {
        val raw = input.trim()
        val json = raw.startsWith("{")
        val uri = if (json) null else Uri.parse(raw)
        if (!json && uri?.scheme !in listOf("vless", "trojan", "ss", "mieru", "mierus")) {
            throw ProfileImportException(ImportProblem.Unsupported)
        }
        if (!json && (uri?.host.isNullOrBlank() || uri!!.port !in 1..65535 || uri.userInfo.isNullOrBlank())) {
            throw ProfileImportException(ImportProblem.Invalid)
        }
        val candidates = runCatching { CoreRouting.candidates(raw) }.getOrElse {
            throw ProfileImportException(ImportProblem.Invalid)
        }
        val readable = candidates.any { core ->
            runCatching {
                if (core == VpnCore.Xray) {
                    XrayConfigGenerator.generate(raw, 1080, "validation", "validation")
                } else {
                    val config = JSONObject(HiddifyConfigGenerator.generateConfig(raw))
                    require(!config.has("error") && config.optJSONArray("outbounds")?.length()?.let { it > 0 } == true)
                }
            }.isSuccess
        }
        if (!readable) throw ProfileImportException(ImportProblem.Invalid)
        return ParsedProfile(
            name = uri?.fragment?.takeIf(String::isNotBlank) ?: uri?.host.orEmpty(),
            protocol = if (json) "JSON" else uri?.scheme.orEmpty().uppercase(),
            cores = candidates,
        )
    }
}
