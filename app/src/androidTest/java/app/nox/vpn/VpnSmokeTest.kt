package app.nox.vpn

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.nox.vpn.engine.HiddifyConfigGenerator
import app.nox.vpn.engine.CoreEnvironment
import app.nox.vpn.engine.NoxVpnService
import app.nox.vpn.engine.XrayConfigGenerator
import app.nox.vpn.engine.TunnelState
import app.nox.vpn.engine.NativeProfileConfigParser
import app.nox.vpn.domain.VpnPhase
import app.nox.vpn.domain.VpnCore
import android.content.Intent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.first
import app.nox.vpn.data.LocalProfileRepository
import app.nox.vpn.data.LocalThemeRepository
import app.nox.vpn.domain.AppTheme
import com.hiddify.core.libbox.Libbox
import com.hiddify.core.libbox.SetupOptions
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class VpnSmokeTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun encryptedProfilesSurviveReloadAndDeduplicate() = runBlocking {
        val source = LocalProfileRepository(context, NativeProfileConfigParser())
        source.load()
        val raw = "vless://11111111-1111-4111-8111-111111111111@vpn.example.org:443?security=tls&sni=vpn.example.org#Smoke"
        val profile = source.import(raw)
        assertEquals("Smoke", profile.name)
        assertEquals(profile.id, source.import(raw).id)
        val encrypted = File(context.noBackupFilesDir, "profiles.enc").readText()
        assertFalse(encrypted.contains("vpn.example.org"))
        assertFalse(encrypted.contains("11111111"))
        val restored = LocalProfileRepository(context, NativeProfileConfigParser())
        restored.load()
        assertEquals(profile.id, restored.selectedId.value)
        assertEquals(raw, restored.profiles.value.first { it.id == profile.id }.config)
        restored.remove(profile.id)
        assertFalse(restored.profiles.value.any { it.id == profile.id })
    }

    @Test fun malformedClipboardIsRejected() = runBlocking {
        val source = LocalProfileRepository(context, NativeProfileConfigParser())
        for (text in listOf("", "hello", "https://example.org/sub", "vless://missing", "{\"outbounds\":[]}")) {
            try { source.import(text); fail("Accepted invalid input") }
            catch (_: IllegalArgumentException) { }
        }
    }

    @Test fun bundledCoreAcceptsGeneratedConfigs() {
        CoreEnvironment.prepare(context)
        val configs = listOf(
            "vless://11111111-1111-4111-8111-111111111111@vpn.example.org:443?security=tls&sni=vpn.example.org",
            "trojan://test-password@vpn.example.org:443?sni=vpn.example.org",
            "ss://YWVzLTEyOC1nY206dGVzdC1wYXNzd29yZA@vpn.example.org:8388"
        )
        configs.forEach { Libbox.checkConfig(HiddifyConfigGenerator.generateConfig(it)) }
    }

    @Test fun unreachableServerNeverReportsConnectedAndReleasesTunnel() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.uiAutomation.executeShellCommand("appops set app.nox.vpn ACTIVATE_VPN allow")
            .use { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes() }
        assertNull(android.net.VpnService.prepare(context))
        val raw = "vless://11111111-1111-4111-8111-111111111111@127.0.0.1:1?security=none"
        ContextCompat.startForegroundService(context, Intent(context, NoxVpnService::class.java)
            .putExtra("config", raw).putExtra("name", "Unreachable test"))
        withTimeout(50_000) {
            TunnelState.state.first { it.phase == VpnPhase.Connecting }
            val terminal = TunnelState.state.first { it.phase in listOf(VpnPhase.Connected, VpnPhase.Error) }
            assertEquals(VpnPhase.Error, terminal.phase)
            assertEquals(listOf(VpnCore.Xray, VpnCore.Hiddify), terminal.attemptedCores)
            val directory = File(context.noBackupFilesDir, "xray")
            assertFalse(File(directory, "config.json").exists())
            assertFalse(File(directory, "socks_pass").exists())
            assertFalse(File(directory, "sock_path").exists())
        }
    }

    @Test fun xrayExecutableAndTunAdapterArePackagedAndRunnable() {
        val directory = File(context.applicationInfo.nativeLibraryDir)
        val xray = File(directory, "libxray.so")
        val adapter = File(directory, "libtun2socks.so")
        assertTrue(xray.canExecute())
        assertTrue(adapter.canExecute())
        val version = ProcessBuilder(xray.absolutePath, "version").redirectErrorStream(true).start()
        try {
            assertTrue(version.waitFor(10, TimeUnit.SECONDS))
            assertEquals(0, version.exitValue())
            assertTrue(version.inputStream.bufferedReader().readText().contains("26.11.9"))
        } finally { version.destroyForcibly() }
        val adapterHelp = ProcessBuilder(adapter.absolutePath, "--help").redirectErrorStream(true).start()
        try {
            assertTrue(adapterHelp.waitFor(10, TimeUnit.SECONDS))
            assertTrue(adapterHelp.inputStream.bufferedReader().readText().contains("socks"))
        } finally { adapterHelp.destroyForcibly() }
    }

    @Test fun xrayCoreValidatesGeneratedConfig() {
        val raw = "vless://11111111-1111-4111-8111-111111111111@vpn.example.org:443?security=tls&sni=vpn.example.org"
        val file = File(context.cacheDir, "xray-test.json")
        file.writeText(XrayConfigGenerator.generate(raw, 10888, "test", "test"))
        try {
            val binary = File(context.applicationInfo.nativeLibraryDir, "libxray.so")
            val process = ProcessBuilder(binary.absolutePath, "run", "-test", "-config", file.absolutePath)
                .redirectErrorStream(true).start()
            try {
                assertTrue(process.waitFor(10, TimeUnit.SECONDS))
                assertEquals(process.inputStream.bufferedReader().readText(), 0, process.exitValue())
            } finally { process.destroyForcibly() }
        } finally { file.delete() }
    }

    @Test fun themeSelectionSurvivesRepositoryRecreation() {
        val source = LocalThemeRepository(context)
        val previous = source.theme.value
        try {
            AppTheme.entries.forEach { theme ->
                source.select(theme)
                assertEquals(theme, LocalThemeRepository(context).theme.value)
            }
        } finally { source.select(previous) }
    }

    @Test fun xrayOnlyTransportAndJsonCanBeImported() = runBlocking {
        val source = LocalProfileRepository(context, NativeProfileConfigParser())
        source.load()
        val link = source.import("vless://11111111-1111-4111-8111-111111111111@vpn.example.org:443?security=tls&type=xhttp&path=%2Ftest")
        val json = source.import("""{"outbounds":[{"protocol":"vless","settings":{"vnext":[{"address":"vpn.example.org","port":443,"users":[{"id":"11111111-1111-4111-8111-111111111111","encryption":"none"}]}]}}]}""")
        try {
            assertEquals(listOf(VpnCore.Xray, VpnCore.Hiddify), link.cores)
            assertEquals(listOf(VpnCore.Xray), json.cores)
        } finally { source.remove(link.id); source.remove(json.id) }
    }
}
