package app.nox.vpn.data

import app.nox.vpn.domain.DirectoryException
import app.nox.vpn.domain.DirectoryProblem
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URI
import javax.net.ssl.HttpsURLConnection

internal class DirectoryHttpClient {
    fun endpoint(value: String): String {
        if (value.isBlank()) throw DirectoryException(DirectoryProblem.EndpointMissing)
        val uri = runCatching { URI(value.trim()) }.getOrNull()
            ?: throw DirectoryException(DirectoryProblem.EndpointInvalid)
        if (uri.scheme != "https" || uri.host.isNullOrBlank() || uri.userInfo != null ||
            uri.query != null || uri.fragment != null || uri.port !in -1..65535 || uri.port == 0) {
            throw DirectoryException(DirectoryProblem.EndpointInvalid)
        }
        return uri.toASCIIString().trimEnd('/')
    }

    fun request(endpoint: String, path: String, method: String = "GET",
        token: String? = null, body: JSONObject? = null, timeout: Int = 12_000): JSONObject {
        val connection = URI(endpoint + path).toURL().openConnection() as HttpsURLConnection
        try {
            connection.requestMethod = method
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 8_000.coerceAtMost(timeout)
            connection.readTimeout = timeout
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/json")
            token?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
            body?.let {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                val bytes = it.toString().toByteArray(Charsets.UTF_8)
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { stream -> stream.write(bytes) }
            }
            val status = connection.responseCode
            if (status !in 200..299) throw DirectoryException(when (status) {
                401, 403 -> DirectoryProblem.Unauthorized
                404 -> DirectoryProblem.ProfileNotFound
                429 -> DirectoryProblem.RateLimited
                in 500..599 -> DirectoryProblem.Network
                else -> DirectoryProblem.InvalidResponse
            })
            if (status == 204) return JSONObject()
            val output = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val chunk = ByteArray(8192)
                while (true) {
                    val size = input.read(chunk)
                    if (size < 0) break
                    if (output.size() + size > 4 * 1024 * 1024)
                        throw DirectoryException(DirectoryProblem.InvalidResponse)
                    output.write(chunk, 0, size)
                }
            }
            return try { JSONObject(output.toString(Charsets.UTF_8.name())) }
                catch (_: Exception) { throw DirectoryException(DirectoryProblem.InvalidResponse) }
        } finally { connection.disconnect() }
    }
}
