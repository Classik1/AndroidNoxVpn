package app.nox.vpn.engine

import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.Os
import app.nox.vpn.domain.CoreSettings
import app.nox.vpn.domain.TunnelDns
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket

// Отдельные процессы исключают конфликт Go/JNI с Hiddify.
class XrayRuntime(private val service: VpnService) {
    private val resourceLock = Any()
    @Volatile
    private var closed = false
    private var core: Process? = null
    private var tun2socks: Process? = null
    private var tun: ParcelFileDescriptor? = null
    private val directory = File(service.noBackupFilesDir, "xray").apply { mkdirs() }
    private var watcher: Job? = null
    private var networkCallback: android.net.ConnectivityManager.NetworkCallback? = null
    private var sanitizer = XrayLogSanitizer("{}")

    suspend fun start(config: String, scope: CoroutineScope,
        settings: CoreSettings = CoreSettings(),
        excludedPackages: Set<String> = SplitTunnel.excluded(service), onExit: () -> Unit) {
        check(listOf("libxray.so", "libtun2socks.so").all {
            File(service.applicationInfo.nativeLibraryDir, it).canExecute()
        }) { "Xray binaries are unavailable for this APK ABI" }
        val readiness = ProxyReadiness()
        val port = readiness.port
        val username = readiness.username
        val password = readiness.password
        val configFile = File(directory, "config.json")
        try {
            Os.chmod(directory.absolutePath, 448) // 0700
            val generated = XrayConfigGenerator.generate(config, port, username, password, settings)
            sanitizer = XrayLogSanitizer(generated)
            log("lifecycle", "Starting Xray; ABI=${Build.SUPPORTED_ABIS.firstOrNull()}")
            configFile.writeText(generated)
            Os.chmod(configFile.absolutePath, 384) // 0600
            val passwordFile = File(directory, "socks_pass")
            passwordFile.writeText(password)
            Os.chmod(passwordFile.absolutePath, 384)
            synchronized(resourceLock) {
                check(!closed) { "Xray startup was cancelled" }
                core = launch("libxray.so", listOf("run", "-config", configFile.absolutePath))
            }
            var listenerReady = false
            withTimeoutOrNull(8_000) {
                while (true) {
                    check(core?.isAlive == true) { "Xray exited during startup" }
                    if (runCatching {
                        Socket().use { it.connect(InetSocketAddress("127.0.0.1", port), 150) }
                    }.isSuccess) {
                        listenerReady = true
                        return@withTimeoutOrNull
                    }
                    delay(100)
                }
            }
            check(listenerReady) { "Xray SOCKS listener did not start in time" }
            log("lifecycle", "Local authenticated SOCKS listener is ready")
            val builder = service.Builder().setSession(service.getString(R.string.vpn_session_xray))
                .setMtu(settings.mtu).addAddress("26.26.26.1", 30)
                .addRoute("0.0.0.0", 0).addDnsServer(
                    if (config.trimStart().startsWith("{")) TunnelDns.Google.address else settings.dns.address)
            // IPv4-only tunnel: the server network has IPv6 disabled and hybrid tun2socks
            // IPv6 routes made apps hang while the SOCKS probe still succeeded.
            SplitTunnel.apply(builder, excludedPackages + service.packageName)
            if (Build.VERSION.SDK_INT >= 29) builder.setMetered(false)
            currentCoroutineContext().ensureActive()
            synchronized(resourceLock) {
                check(!closed) { "Xray startup was cancelled" }
                tun = builder.establish() ?: error("VPN permission is missing or revoked")
            }
            setUnderlyingNetwork()
            monitorNetworks()
            log("lifecycle", "Android TUN created; IPv4-only capture enabled")
            val socketFile = File(directory, "sock_path")
            socketFile.delete()
            synchronized(resourceLock) {
                check(!closed) { "Xray startup was cancelled" }
                tun2socks = launch(
                    "libtun2socks.so",
                    listOf(
                        "--netif-ipaddr", "26.26.26.2",
                        "--netif-netmask", "255.255.255.252",
                        "--socks-server-addr", "127.0.0.1:$port",
                        "--username", username,
                        "--password-file", "socks_pass",
                        "--tunmtu", settings.mtu.toString(),
                        "--sock-path", "sock_path",
                        "--socks5-udp",
                        "--loglevel", "error",
                    ),
                )
            }
            var adapterReady = false
            withTimeoutOrNull(5_000) {
                while (true) {
                    check(tun2socks?.isAlive == true) { "tun2socks exited during startup" }
                    val sent = runCatching {
                        LocalSocket().use { socket ->
                            socket.connect(
                                LocalSocketAddress(
                                    socketFile.absolutePath,
                                    LocalSocketAddress.Namespace.FILESYSTEM,
                                ),
                            )
                            socket.setFileDescriptorsForSend(arrayOf(tun!!.fileDescriptor))
                            socket.outputStream.write(42)
                        }
                    }.isSuccess
                    if (sent) {
                        adapterReady = true
                        return@withTimeoutOrNull
                    }
                    delay(100)
                }
            }
            check(adapterReady) { "tun2socks adapter did not start in time" }
            log("lifecycle", "tun2socks adapter ready; probing outbound")
            delay(100)
            check(core?.isAlive == true && tun2socks?.isAlive == true) { "Xray adapter failed to start" }
            readiness.awaitInternet()
            currentCoroutineContext().ensureActive()
            check(core?.isAlive == true && tun2socks?.isAlive == true) {
                "Xray adapter exited while checking connectivity"
            }
            check(!closed) { "Xray startup was cancelled" }
            log("lifecycle", "Outbound HTTPS probe passed; tunnel is ready")
            synchronized(resourceLock) {
                check(!closed) { "Xray startup was cancelled" }
                watcher = scope.launch {
                    while (isActive) {
                        delay(500)
                        if (!closed && (core?.isAlive != true || tun2socks?.isAlive != true)) {
                            log("watchdog", "Native child exited; closing VPN (xray=${exitCode(core)}, tun2socks=${exitCode(tun2socks)})")
                            onExit()
                            break
                        }
                    }
                }
            }
        } catch (error: Throwable) {
            log("lifecycle", "Startup failed: ${error.javaClass.simpleName}: ${error.message}; " +
                "xray=${exitCode(core)} tun2socks=${exitCode(tun2socks)}")
            close()
            throw error
        } finally {
            // socks_pass нужен до close(): чтение пароля tun2socks не подтверждает.
            configFile.delete()
        }
    }

    private fun setUnderlyingNetwork() {
        runCatching {
            val manager = service.getSystemService(android.net.ConnectivityManager::class.java)
            val physical = manager.allNetworks.filter { network ->
                val caps = manager.getNetworkCapabilities(network) ?: return@filter false
                caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            }.sortedByDescending {
                manager.getNetworkCapabilities(it)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
            }.firstOrNull()
            service.setUnderlyingNetworks(physical?.let { arrayOf(it) })
            log("lifecycle", "Underlying network attached: ${physical != null}")
        }.onFailure { log("lifecycle", "Underlying network lookup failed: ${it.javaClass.simpleName}") }
    }

    private fun monitorNetworks() = synchronized(resourceLock) {
        check(!closed)
        val manager = service.getSystemService(android.net.ConnectivityManager::class.java)
        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) { if (!closed) setUnderlyingNetwork() }
            override fun onLost(network: android.net.Network) { if (!closed) setUnderlyingNetwork() }
            override fun onCapabilitiesChanged(network: android.net.Network, caps: android.net.NetworkCapabilities) {
                if (!closed) setUnderlyingNetwork()
            }
        }
        manager.registerNetworkCallback(android.net.NetworkRequest.Builder()
            .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build(), callback)
        networkCallback = callback
    }

    private fun launch(binary: String, arguments: List<String>): Process {
        val executable = File(service.applicationInfo.nativeLibraryDir, binary)
        val process = ProcessBuilder(listOf(executable.absolutePath) + arguments)
            .directory(directory)
            .redirectErrorStream(true)
            .start()
        val source = if (binary == "libxray.so") "xray" else "tun2socks"
        Thread({
            try {
                process.inputStream.bufferedReader().use { reader ->
                    val buffer = CharArray(1024)
                    val line = StringBuilder()
                    var oversized = false
                    var window = System.nanoTime()
                    var count = 0
                    fun emit() {
                        if (System.nanoTime() - window > 1_000_000_000L) {
                            window = System.nanoTime()
                            count = 0
                        }
                        if (count++ < 25 && (line.isNotEmpty() || oversized)) {
                            log(source, if (oversized) "[oversized native log omitted]" else line.toString())
                        } else if (count == 26) {
                            log(source, "[native log rate limited]")
                        }
                        line.setLength(0)
                        oversized = false
                    }
                    while (true) {
                        val length = reader.read(buffer)
                        if (length < 0) break
                        for (index in 0 until length) {
                            val char = buffer[index]
                            if (char == '\n') emit()
                            else if (line.length < 8192) line.append(char)
                            else oversized = true
                        }
                    }
                    if (line.isNotEmpty() || oversized) emit()
                }
            } catch (error: Exception) {
                if (!closed) log(source, "Native log stream closed: ${error.javaClass.simpleName}")
            }
        }, "vpn-$source-log").apply { isDaemon = true; start() }
        return process
    }

    private fun log(source: String, message: String) {
        runCatching {
            android.util.Log.d("NoxVpnXray", "$source: ${sanitizer.sanitize(message)}")
        }
    }

    private fun exitCode(process: Process?): String =
        runCatching { process?.exitValue()?.toString() ?: "none" }.getOrDefault("running")

    fun close(): Unit = synchronized(resourceLock) {
        val hadResources = core != null || tun2socks != null || tun != null
        closed = true
        networkCallback?.let { callback ->
            runCatching { service.getSystemService(android.net.ConnectivityManager::class.java).unregisterNetworkCallback(callback) }
        }
        networkCallback = null
        watcher?.cancel()
        watcher = null
        terminate(tun2socks)
        tun2socks = null
        terminate(core)
        core = null
        runCatching { tun?.close() }
        tun = null
        File(directory, "config.json").delete()
        File(directory, "socks_pass").delete()
        File(directory, "sock_path").delete()
        if (hadResources && android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) {
            log("lifecycle", "Stopped; native children terminated; TUN and temporary credentials released")
        }
        Unit
    }

    private fun terminate(process: Process?) {
        if (process == null) return
        runCatching {
            process.destroyForcibly()
            process.waitFor(2, java.util.concurrent.TimeUnit.SECONDS)
        }
    }
}
