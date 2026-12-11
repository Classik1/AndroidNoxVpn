package app.nox.vpn

import app.nox.vpn.engine.CoreRouting
import app.nox.vpn.domain.VpnCore
import org.junit.Assert.*
import org.junit.Test

class CoreRoutingTest {
    @Test fun `shared link protocols try both cores in order`() {
        for (scheme in listOf("vless", "trojan", "ss")) {
            assertEquals(listOf(VpnCore.Xray, VpnCore.Hiddify), CoreRouting.candidates("$scheme://test"))
        }
    }
    @Test fun `mieru is not sent to an incompatible xray core`() {
        assertEquals(listOf(VpnCore.Hiddify), CoreRouting.candidates("mieru://test"))
    }
    @Test fun `xray json is sent to xray`() {
        assertEquals(listOf(VpnCore.Xray),
            CoreRouting.candidates("""{"outbounds":[{"protocol":"vless"}]}"""))
    }
    @Test fun `sing box json is sent to hiddify`() {
        assertEquals(listOf(VpnCore.Hiddify),
            CoreRouting.candidates("""{"outbounds":[{"type":"vless"}]}"""))
    }
}
