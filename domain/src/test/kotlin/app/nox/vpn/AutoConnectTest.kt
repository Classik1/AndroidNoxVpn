package app.nox.vpn

import app.nox.vpn.domain.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class AutoConnectTest {
    private val both = VpnCore.defaultOrder

    @Test fun `healthy first core does not start second`() = runTest {
        val starts = mutableListOf<VpnCore>()
        val core = AutoConnect().connect(both, { _, _ -> }, { starts += it }, { fail("Closed a healthy core") })
        assertEquals(VpnCore.Xray, core)
        assertEquals(listOf(VpnCore.Xray), starts)
    }

    @Test fun `failed first core is closed before fallback succeeds`() = runTest {
        val events = mutableListOf<String>()
        val core = AutoConnect().connect(both, { c, _ -> events += "attempt:$c" }, {
            events += "start:$it"
            if (it == VpnCore.Xray) error("HTTPS probe failed")
        }, { events += "close" })
        assertEquals(VpnCore.Hiddify, core)
        assertEquals(listOf("attempt:Xray", "start:Xray", "close",
            "attempt:Hiddify", "start:Hiddify"), events)
    }

    @Test fun `per core timeout triggers fallback`() = runTest {
        var closed = 0
        val core = AutoConnect(100).connect(both, { _, _ -> }, {
            if (it == VpnCore.Xray) delay(1000)
        }, { closed++ })
        assertEquals(VpnCore.Hiddify, core)
        assertEquals(1, closed)
    }

    @Test fun `cancellation closes resources without trying another core`() = runTest {
        val starts = mutableListOf<VpnCore>()
        var closed = 0
        try {
            AutoConnect().connect(both, { _, _ -> }, {
                starts += it
                throw CancellationException("User stopped VPN")
            }, { closed++ })
            fail("Cancellation swallowed")
        } catch (_: CancellationException) { }
        assertEquals(listOf(VpnCore.Xray), starts)
        assertEquals(1, closed)
    }

    @Test fun `both failures are terminal and attempts are not looped`() = runTest {
        var closed = 0
        val starts = mutableListOf<VpnCore>()
        try {
            AutoConnect().connect(both, { _, _ -> }, { starts += it; error("offline") }, { closed++ })
            fail("Connected without working Internet")
        } catch (error: CoresUnavailable) { assertEquals(both, error.attempted) }
        assertEquals(both, starts)
        assertEquals(2, closed)
    }

    @Test fun `cleanup failure prevents overlapping cores`() = runTest {
        val starts = mutableListOf<VpnCore>()
        try {
            AutoConnect().connect(both, { _, _ -> }, { starts += it; error("offline") },
                { throw IllegalStateException("Could not release TUN") })
            fail("Unsafe fallback")
        } catch (_: IllegalStateException) { }
        assertEquals(listOf(VpnCore.Xray), starts)
    }

    @Test fun `outer timeout cancels chain instead of starting second core`() = runTest {
        val starts = mutableListOf<VpnCore>()
        var closed = 0
        try {
            withTimeout(50) {
                AutoConnect(100).connect(both, { _, _ -> },
                    { starts += it; delay(1000) }, { closed++ })
            }
            fail("Outer timeout swallowed")
        } catch (_: TimeoutCancellationException) { }
        assertEquals(listOf(VpnCore.Xray), starts)
        assertEquals(1, closed)
    }
}
