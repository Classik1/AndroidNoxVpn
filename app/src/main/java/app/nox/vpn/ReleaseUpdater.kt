package app.nox.vpn

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest

internal data class AppRelease(val version: String, val url: String, val sha256: String)

/** GitHub release assets only; Android's installer remains the final authority. */
internal class ReleaseUpdater(private val context: Context) {
    companion object {
        const val REPOSITORY = "Classik1/AndroidNoxVpn"
        private const val MAX_APK = 300L * 1024 * 1024

        internal fun parseRelease(finalUrl: String, assetsHtml: String, currentVersion: String): AppRelease? {
            val tag = URI(finalUrl).path?.substringAfter("/releases/tag/", "").orEmpty()
            if (tag.isEmpty() || tag.contains('/')) return null
            val version = tag.removePrefix("v")
            if (!ReleaseVersion.isNewer(version, currentVersion)) return null
            val pattern = Regex(
                "href=\"/${Regex.escape(REPOSITORY)}/releases/download/${Regex.escape(tag)}/nox-universal\\.apk\"" +
                    "[\\s\\S]{0,2048}?sha256:([a-fA-F0-9]{64})"
            )
            val digest = pattern.find(assetsHtml)?.groupValues?.get(1)?.lowercase()
                ?: error("Missing universal APK digest")
            val url = "https://github.com/$REPOSITORY/releases/download/$tag/nox-universal.apk"
            return AppRelease(version, url, digest)
        }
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
        // Read the public release pages instead of api.github.com: shared mobile
        // carrier IPs regularly hit the unauthenticated API's hourly limit.
        val latest = connection("https://github.com/$REPOSITORY/releases/latest", true)
        try {
            if (latest.responseCode == 404) return@withContext null
            check(latest.responseCode == 200)
            val finalUrl = latest.url.toString()
            val tag = URI(finalUrl).path?.substringAfter("/releases/tag/", "").orEmpty()
            if (tag.isEmpty() || tag.contains('/')) return@withContext null
            val assets = connection("https://github.com/$REPOSITORY/releases/expanded_assets/$tag", true)
            val html = try {
                if (assets.responseCode == 404) return@withContext null
                check(assets.responseCode == 200)
                readBody(assets, 2 * 1024 * 1024)
            } finally { assets.disconnect() }
            return@withContext parseRelease(finalUrl, html, BuildConfig.VERSION_NAME)
        } finally { latest.disconnect() }
    }

    private fun readBody(http: HttpURLConnection, limit: Int): String {
        val bytes = http.inputStream.use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                check(output.size() + n <= limit)
                output.write(buffer, 0, n)
            }
            output.toByteArray()
        }
        return bytes.toString(Charsets.UTF_8)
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
                            check(count <= MAX_APK)
                            digest.update(buffer, 0, n)
                            output.write(buffer, 0, n)
                        }
                    }
                }
                check(count > 0L)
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
            check(uri.host in setOf("github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com"))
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
