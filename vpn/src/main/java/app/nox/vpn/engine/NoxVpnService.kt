package app.nox.vpn.engine

import android.app.*
import android.app.Notification
import android.content.Intent
import android.net.VpnService
import android.os.SystemClock
import app.nox.vpn.domain.*
import app.nox.vpn.domain.Connection
import com.hiddify.core.libbox.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicInteger

class NoxVpnService : VpnService() {
    companion object {
        const val STOP = "app.nox.vpn.STOP"
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var startJob: Job? = null
    private var server: CommandServer? = null
    private var platform: HiddifyPlatform? = null
    private var xray: XrayRuntime? = null
    private val generation = AtomicInteger()
    @Volatile
    private var stopping = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        android.util.Log.i("NoxVpn", "onStartCommand action=${intent?.action} stopping=$stopping phase=${TunnelState.mutable.value.phase}")
        if (intent?.action == STOP) {
            shutdown()
            return START_NOT_STICKY
        }
        if (intent == null) return START_NOT_STICKY
        // A duplicate start must not replace handles of a running native core/TUN.
        if (TunnelState.mutable.value.phase == VpnPhase.Connected) return START_NOT_STICKY
        if (stopping || startJob?.isActive == true) {
            android.util.Log.i("NoxVpn", "Start ignored: stopping=$stopping jobActive=${startJob?.isActive}")
            return START_NOT_STICKY
        }
        // A previous attempt may have left a stale global phase after a silent service death.
        if (TunnelState.mutable.value.phase != VpnPhase.Idle) TunnelState.mutable.value = Connection()
        val raw = intent.getStringExtra("config") ?: run { stopSelf(); return START_NOT_STICKY }
        android.util.Log.i("NoxVpn", "Start request configLength=${raw.length} prefix=${raw.take(8)}")
        val settings = CoreSettingsWire.read(intent)
        val excludedPackages = SplitTunnel.excluded(this)
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("tunnel", getString(R.string.vpn_channel_name), NotificationManager.IMPORTANCE_LOW))
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName) ?: Intent()
        val open = PendingIntent.getActivity(this, 0, launchIntent, PendingIntent.FLAG_IMMUTABLE)
        val profileName = intent.getStringExtra("name")?.takeIf(String::isNotBlank) ?: getString(R.string.vpn_profile_default)
        val stop = PendingIntent.getService(this, 1, Intent(this, javaClass).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        try {
            startForeground(1, Notification.Builder(this, "tunnel").setSmallIcon(R.drawable.ic_vpn_status)
                .setContentTitle(getString(R.string.vpn_app_name))
                .setContentText(getString(R.string.vpn_notification_connecting, profileName))
                .setContentIntent(open).setOngoing(true)
                .addAction(Notification.Action.Builder(null, getString(R.string.vpn_disconnect), stop).build()).build())
        } catch (error: Throwable) {
            android.util.Log.e("NoxVpn", "startForeground failed", error)
            TunnelState.mutable.value = Connection(VpnPhase.Error, error = ConnectionError.InvalidConfig)
            stopSelf()
            return START_NOT_STICKY
        }
        TunnelState.mutable.value = Connection(VpnPhase.Connecting)
        startJob = scope.launch {
            try {
                mutex.withLock {
                    val compatible = CoreRouting.candidates(raw)
                    android.util.Log.i("NoxVpn", "Cores=$compatible fallback=${settings.automaticFallback} mtu=${settings.mtu} dns=${settings.dns}")
                    val candidates = if (settings.automaticFallback) compatible else compatible.take(1)
                    val activeCore = AutoConnect(settings.attemptTimeoutSeconds * 1000L).connect(
                        candidates = candidates,
                        onAttempt = { core, attempted ->
                            TunnelState.mutable.value = Connection(VpnPhase.Connecting,
                                core = core, attemptedCores = attempted)
                            manager.notify(1, Notification.Builder(this@NoxVpnService, "tunnel")
                                .setSmallIcon(R.drawable.ic_vpn_status)
                                .setContentTitle(getString(R.string.vpn_notification_core, coreName(core)))
                                .setContentText(if (attempted.size > 1) getString(R.string.vpn_notification_fallback, coreName(core))
                                    else getString(R.string.vpn_notification_checking))
                                .setContentIntent(open).setOngoing(true)
                                .addAction(Notification.Action.Builder(null, getString(R.string.vpn_disconnect), stop).build()).build())
                        },
                        start = { core ->
                            val attempt = generation.incrementAndGet()
                            android.util.Log.i("NoxVpn", "Attempt $core #$attempt")
                            when (core) {
                                VpnCore.Hiddify -> startHiddify(raw, attempt, settings, excludedPackages)
                                VpnCore.Xray -> {
                                    val runtime = XrayRuntime(this@NoxVpnService)
                                    xray = runtime
                                    runtime.start(raw, scope, settings, excludedPackages) { onCoreStopped(attempt, VpnCore.Xray) }
                                }
                            }
                        },
                        close = ::cleanup,
                    )
                    ensureActive()
                    android.util.Log.i("NoxVpn", "Connected via $activeCore")
                    TunnelState.mutable.value = TunnelState.mutable.value.copy(
                        phase = VpnPhase.Connected, since = SystemClock.elapsedRealtime(), core = activeCore)
                    manager.notify(1, Notification.Builder(this@NoxVpnService, "tunnel")
                        .setSmallIcon(R.drawable.ic_vpn_status).setContentTitle(getString(R.string.vpn_notification_connected))
                        .setContentText(getString(R.string.vpn_notification_details, coreName(activeCore), profileName))
                        .setContentIntent(open).setOngoing(true)
                        .addAction(Notification.Action.Builder(null, getString(R.string.vpn_disconnect), stop).build()).build())
                }
            } catch (e: CancellationException) {
                android.util.Log.i("NoxVpn", "Start cancelled")
                throw e
            } catch (e: CoresUnavailable) {
                android.util.Log.e("NoxVpn", "All cores failed: ${e.attempted}")
                shutdown(ConnectionError.Unreachable)
            } catch (e: Exception) {
                android.util.Log.e("NoxVpn", "Start failed: ${e.javaClass.simpleName}: ${e.message}", e)
                shutdown(ConnectionError.InvalidConfig)
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun startHiddify(raw: String, attempt: Int, settings: CoreSettings, excludedPackages: Set<String>) {
        android.util.Log.i("NoxVpn", "Hiddify: prepare")
        CoreEnvironment.prepare(this)
        platform = HiddifyPlatform(this, excludedPackages)
        server = Libbox.newCommandServer(Handler(attempt), platform)
        server!!.start()
        val readiness = ProxyReadiness()
        val config = JSONObject(HiddifyConfigGenerator.generateConfig(raw))
        check(!config.has("error"))
        if (!raw.trimStart().startsWith("{")) CoreSettingsApplier.hiddify(config, settings)
        config.remove("experimental")
        config.put("log", JSONObject().put("disabled", true))
        config.put("inbounds", JSONArray()
            .put(JSONObject().put("type", "tun").put("tag", "tun-in")
                .put("address", JSONArray().put("172.19.0.1/30"))
                .put("auto_route", true).put("strict_route", true)
                .put("mtu", settings.mtu).put("stack", settings.hiddify.tunStack.wireValue))
            .put(JSONObject().put("type", "socks").put("tag", "nox-readiness")
                .put("listen", "127.0.0.1").put("listen_port", readiness.port)
                .put("users", JSONArray().put(JSONObject()
                    .put("username", readiness.username).put("password", readiness.password)))))
        Libbox.checkConfig(config.toString())
        android.util.Log.i("NoxVpn", "Hiddify: config ok, starting")
        currentCoroutineContext().ensureActive()
        server!!.startOrReloadService(config.toString(), OverrideOptions())
        android.util.Log.i("NoxVpn", "Hiddify: service started, probing")
        readiness.awaitInternet()
        android.util.Log.i("NoxVpn", "Hiddify: internet probe ok")
        currentCoroutineContext().ensureActive()
    }

    private fun onCoreStopped(attempt: Int, core: VpnCore) {
        android.os.Handler(mainLooper).post {
            val state = TunnelState.mutable.value
            // Ignore intentional closes and callbacks from an already replaced engine.
            if (!stopping && generation.get() == attempt &&
                state.phase == VpnPhase.Connected && state.core == core) {
                shutdown(ConnectionError.CoreStopped)
            }
        }
    }

    private fun shutdown(error: ConnectionError? = null) {
        if (stopping) return
        stopping = true
        startJob?.cancel()
        val previous = TunnelState.mutable.value
        TunnelState.mutable.value = previous.copy(phase = VpnPhase.Stopping)
        scope.launch {
            mutex.withLock { cleanup() }
            TunnelState.mutable.value = if (error == null) Connection()
                else previous.copy(phase = VpnPhase.Error, since = 0, error = error)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }
    private fun coreName(core: VpnCore) = getString(when (core) {
        VpnCore.Hiddify -> R.string.vpn_core_hiddify
        VpnCore.Xray -> R.string.vpn_core_xray
    })
    private fun cleanup() {
        android.util.Log.i("NoxVpn", "cleanup")
        generation.incrementAndGet()
        xray?.close()
        xray = null
        runCatching { server?.closeService() }
        runCatching { server?.close() }
        server = null
        platform?.closeTun("NOX")
        platform = null
    }
    override fun onRevoke() { shutdown(); super.onRevoke() }
    override fun onCreate() {
        android.util.Log.i("NoxVpn", "Service onCreate")
        TunnelState.serviceAlive = true
        super.onCreate()
    }

    override fun onDestroy() {
        android.util.Log.i("NoxVpn", "onDestroy")
        TunnelState.serviceAlive = false
        startJob?.cancel()
        // The serialized shutdown normally already released the native core.
        runBlocking(Dispatchers.IO) { mutex.withLock { cleanup() } }
        scope.cancel()
        if (TunnelState.mutable.value.phase != VpnPhase.Error) TunnelState.mutable.value = Connection()
        super.onDestroy()
    }
    private inner class Handler(private val attempt: Int) : CommandServerHandler {
        override fun connectSSHAgent(): Int = error("Not supported")
        override fun getSystemProxyStatus() = SystemProxyStatus().apply { available = false; enabled = false }
        override fun serviceReload() = Unit
        override fun serviceStop() { onCoreStopped(attempt, VpnCore.Hiddify) }
        override fun setSystemProxyEnabled(enabled: Boolean) = Unit
        override fun triggerNativeCrash() = Unit
        override fun writeDebugMessage(message: String?) = Unit
    }
}
