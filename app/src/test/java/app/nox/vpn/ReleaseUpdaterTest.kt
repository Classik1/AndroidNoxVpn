package app.nox.vpn

import org.junit.Assert.*
import org.junit.Test

class ReleaseUpdaterTest {
    private val tagUrl = "https://github.com/Classik1/AndroidNoxVpn/releases/tag/v0.9.0"
    private val digest = "0123456789abcdef".repeat(4)

    private fun page(asset: String = "nox-universal.apk", hash: String = digest) = """
        <a href="/Classik1/AndroidNoxVpn/releases/download/v0.9.0/$asset">
          <span class="text-bold">$asset</span>
        </a>
        <span>sha256:$hash</span>
    """.trimIndent()

    @Test fun readsDigestFromPublicReleasePage() {
        val release = ReleaseUpdater.parseRelease(tagUrl, page(), "0.8.1")
        assertNotNull(release)
        assertEquals("0.9.0", release!!.version)
        assertEquals(digest, release.sha256)
        assertEquals("https://github.com/Classik1/AndroidNoxVpn/releases/download/v0.9.0/nox-universal.apk", release.url)
    }

    @Test fun ignoresCurrentOrOlderRelease() {
        assertNull(ReleaseUpdater.parseRelease(tagUrl, page(), "0.9.0"))
        assertNull(ReleaseUpdater.parseRelease(tagUrl, page(), "1.0.0"))
    }

    @Test fun requiresExactAssetAndDigest() {
        try {
            ReleaseUpdater.parseRelease(tagUrl, page(asset = "other.apk"), "0.8.1")
            fail("Expected missing universal APK digest to fail")
        } catch (_: IllegalStateException) { /* expected */ }
    }
}
