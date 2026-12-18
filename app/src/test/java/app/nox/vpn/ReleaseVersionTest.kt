package app.nox.vpn

import org.junit.Assert.*
import org.junit.Test

class ReleaseVersionTest {
    @Test fun comparesNumerically() {
        assertTrue(ReleaseVersion.isNewer("v0.10.0", "0.9.9"))
        assertTrue(ReleaseVersion.isNewer("1.0.0", "0.99.99"))
        assertFalse(ReleaseVersion.isNewer("0.5.0", "0.5.0"))
        assertFalse(ReleaseVersion.isNewer("0.4.99", "0.5.0"))
    }

    @Test fun rejectsNonStableOrMalformedTags() {
        listOf("0.6.0-beta", "main", "0.6", "0.6.0.1", "999999999999.0.0", "").forEach {
            assertFalse(ReleaseVersion.isNewer(it, "0.5.0"))
        }
    }
}
