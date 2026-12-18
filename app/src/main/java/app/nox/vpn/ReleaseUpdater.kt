package app.nox.vpn

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest

internal data class AppRelease(val version: String, val url: String, val sha256: String, val size: Long)

/** GitHub release assets only; Android's installer remains the final authority. */
internal class ReleaseUpdater(private val context: Context) {
    companion object {
        const val REPOSITORY = "Classik1/AndroidNoxVpn"
        private const val MAX_APK = 300L * 1024 * 1024
    }

    suspend fun checkAutomatic(): AppRelease? {
        val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("automatic", true)) return null
        val now = System.currentTimeMillis()
        if (now - prefs.getLong("checked", 0) in 0 until 86_400_000L) return null
        val release = check()
        prefs.edit().putLong("checked", now).apply()
        return release
    }

    suspend fun check(): AppRelease? = withContext(Dispatchers.IO) {
        val json = connection("https://api.github.com/repos/$REPOSITORY/releases/latest", false)
        val release = try {
            if (json.responseCode == 404) return@withContext null
            check(json.responseCode == 200)
            val bytes = json.inputStream.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    check(output.size() + n <= 2 * 1024 * 1024)
                    output.write(buffer, 0, n)
                }
                output.toByteArray()
            }
            JSONObject(bytes.toString(Charsets.UTF_8))
        } finally { json.disconnect() }
        check(!release.optBoolean("draft") && !release.optBoolean("prerelease"))
        val tag = release.getString("tag_name").removePrefix("v")
        if (!ReleaseVersion.isNewer(tag, BuildConfig.VERSION_NAME)) return@withContext null
        val assets = release.getJSONArray("assets")
        val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
            .singleOrNull { it.getString("name") == "nox-universal.apk" }
            ?: error("Missing universal APK")
        val digest = apk.getString("digest")
        check(digest.matches(Regex("sha256:[a-fA-F0-9]{64}")))
        val url = apk.getString("browser_download_url")
        check(url.startsWith("https://github.com/$REPOSITORY/releases/download/"))
        val size = apk.getLong("size")
        check(size in 1..MAX_APK)
        AppRelease(tag, url, digest.substringAfter(':').lowercase(), size)
    }

    suspend fun download(release: AppRelease): File = withContext(Dispatchers.IO) {
        val directory = File(context.cacheDir, "updates").apply { mkdirs() }
        val partial = File(directory, "update.part")
        val target = File(directory, "nox.apk")
        target.delete()
        try {
            val http = connection(release.url, true)
            try {
                check(http.responseCode == 200)
                val digest = MessageDigest.getInstance("SHA-256")
                var count = 0L
                http.inputStream.use { input ->
                    partial.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            count += n
                            check(count <= release.size && count <= MAX_APK)
                            digest.update(buffer, 0, n)
                            output.write(buffer, 0, n)
                        }
                    }
                }
                check(count == release.size)
                check(digest.digest().joinToString("") { "%02x".format(it) } == release.sha256)
            } finally { http.disconnect() }
            verifyArchive(partial)
            check(partial.renameTo(target))
            target
        } finally { partial.delete() }
    }

    @Suppress("DEPRECATION")
    private fun verifyArchive(file: File) {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val archive = pm.getPackageArchiveInfo(file.absolutePath, flags) ?: error("Invalid APK")
        val installed = pm.getPackageInfo(context.packageName, flags)
        check(archive.packageName == context.packageName)
        val incomingVersion = if (Build.VERSION.SDK_INT >= 28) archive.longVersionCode else archive.versionCode.toLong()
        check(incomingVersion > BuildConfig.VERSION_CODE)
        fun signatures(info: android.content.pm.PackageInfo) =
            (if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures)
                .orEmpty().map { it.toCharsString() }.toSet()
        val current = signatures(installed)
        check(current.isNotEmpty() && signatures(archive) == current) { "Signing certificate mismatch" }
    }

    private fun connection(url: String, redirects: Boolean): HttpURLConnection {
        var next = url
        repeat(6) {
            val uri = URI(next)
            check(uri.scheme == "https" && uri.userInfo == null && (uri.port == -1 || uri.port == 443))
            check(uri.host in setOf("api.github.com", "github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com"))
            val http = uri.toURL().openConnection() as HttpURLConnection
            http.connectTimeout = 15_000
            http.readTimeout = 30_000
            http.instanceFollowRedirects = false
            http.setRequestProperty("User-Agent", "NOX-VPN/${BuildConfig.VERSION_NAME}")
            if (http.responseCode in listOf(301, 302, 303, 307, 308)) {
                val location = http.getHeaderField("Location")
                http.disconnect()
                check(redirects && location != null)
                next = uri.resolve(location).toString()
            } else return http
        }
        error("Too many redirects")
    }

}
