package app.nox.vpn

import app.nox.vpn.domain.*
import app.nox.vpn.engine.CoreSettingsApplier
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class CoreSettingsApplierTest {
    @Test fun `vision disables TCP mux but retains XUDP settings`() {
        val root = JSONObject("""{"outbounds":[{"protocol":"vless","settings":{"vnext":[{"users":[{"flow":"xtls-rprx-vision"}]}]},"streamSettings":{"network":"tcp"}}]}""")
        CoreSettingsApplier.xray(root, XraySettings(muxEnabled = true, xudpConcurrency = 4))
        val mux = root.getJSONArray("outbounds").getJSONObject(0).getJSONObject("mux")
        assertFalse(mux.getBoolean("enabled"))
        assertEquals(-1, mux.getInt("concurrency"))
        assertEquals(4, mux.getInt("xudpConcurrency"))
    }
    @Test fun `ordinary TCP uses configured mux concurrency`() {
        val root = JSONObject("""{"outbounds":[{"protocol":"trojan","streamSettings":{"network":"tcp"}}]}""")
        CoreSettingsApplier.xray(root, XraySettings(muxEnabled = true, concurrency = 4))
        val mux = root.getJSONArray("outbounds").getJSONObject(0).getJSONObject("mux")
        assertTrue(mux.getBoolean("enabled"))
        assertEquals(4, mux.getInt("concurrency"))
    }
    @Test fun `grpc and xhttp do not receive TCP mux`() {
        for (network in listOf("grpc", "xhttp")) {
            val root = JSONObject("""{"outbounds":[{"protocol":"vless","streamSettings":{"network":"$network"}}]}""")
            CoreSettingsApplier.xray(root, XraySettings(muxEnabled = true))
            assertFalse(root.getJSONArray("outbounds").getJSONObject(0).getJSONObject("mux").getBoolean("enabled"))
        }
    }
    @Test fun `hiddify multiplex requires an eligible outbound`() {
        val root = JSONObject("""{"outbounds":[{"type":"vless"},{"type":"mieru"},{"type":"trojan","transport":{"type":"grpc"}}]}""")
        CoreSettingsApplier.hiddify(root, CoreSettings(hiddify = HiddifySettings(
            muxEnabled = true, protocol = MultiplexProtocol.Smux, maxConnections = 2, padding = true)))
        val outbounds = root.getJSONArray("outbounds")
        val mux = outbounds.getJSONObject(0).getJSONObject("multiplex")
        assertEquals("smux", mux.getString("protocol"))
        assertEquals(2, mux.getInt("max_connections"))
        assertTrue(mux.getBoolean("padding"))
        assertFalse(outbounds.getJSONObject(1).has("multiplex"))
        assertFalse(outbounds.getJSONObject(2).has("multiplex"))
    }
}
