package app.nox.vpn.engine

import android.net.IpPrefix
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.Process
import androidx.annotation.RequiresApi
import com.hiddify.core.libbox.*
import kotlinx.coroutines.runBlocking
import timber.log.Timber
import java.net.InetAddress
import java.net.InetSocketAddress

class HiddifyPlatform(
    private val service: VpnService,
    private val excludedPackages: Set<String> = SplitTunnel.excluded(service),
) : PlatformInterface {
    private val connectivity = service.getSystemService(ConnectivityManager::class.java)
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private fun updateInterface(listener: InterfaceUpdateListener) {
        // activeNetwork can be our VPN. Only report physical Internet networks.
        val networks = connectivity.allNetworks.filter {
            val caps = connectivity.getNetworkCapabilities(it)
            caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        }
        val network = networks.firstOrNull { it == connectivity.activeNetwork }
            ?: networks.firstOrNull {
                connectivity.getNetworkCapabilities(it)
                    ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
            } ?: networks.firstOrNull()
        val name = network?.let { connectivity.getLinkProperties(it)?.interfaceName }
        val index = name?.let { runCatching { java.net.NetworkInterface.getByName(it)?.index }.getOrNull() }
        val caps = network?.let { connectivity.getNetworkCapabilities(it) }
        listener.updateDefaultInterface(name.orEmpty(), index ?: -1,
            caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == false, false)
        service.setUnderlyingNetworks(network?.let { arrayOf(it) })
    }

    private class StringArrayIterator(private val items: List<String>) : StringIterator {
        private var index = 0
        override fun hasNext(): Boolean = index < items.size
        override fun len(): Int = items.size
        override fun next(): String = items[index++]
    }

    override fun openTun(options: TunOptions): Int = HiddifyDiagnostics.trace(
        source = "HiddifyPlatform",
        operation = "openTun",
    ) {
        HiddifyDiagnostics.event(
            source = "HiddifyPlatform",
            message = "параметры TUN: mtu=${options.mtu}, autoRoute=${options.autoRoute}, SDK=${Build.VERSION.SDK_INT}",
        )
        var builder = service.Builder()

        builder.setSession(service.getString(R.string.vpn_app_name))
        SplitTunnel.apply(builder, excludedPackages)
        builder.setMtu(if (options.mtu > 0) options.mtu else 1500)

        val inet4Address = options.inet4Address
        while (inet4Address.hasNext()) {
            val address = inet4Address.next()
            builder.addAddress(address.address(), address.prefix())
        }

        val inet6Address = options.inet6Address
        while (inet6Address.hasNext()) {
            val address = inet6Address.next()
            builder.addAddress(address.address(), address.prefix())
        }

        val rawDns = try {
            val dnsIter = options.dnsServerAddress
            if (dnsIter != null && dnsIter.hasNext()) dnsIter.next() else null
        } catch (e: Exception) {
            HiddifyDiagnostics.failure(
                source = "HiddifyPlatform",
                operation = "получение DNS; будет использован резервный DNS",
                error = e,
            )
            null
        }
        val dnsAddress = rawDns
            ?.replace("tcp://", "")
            ?.replace("udp://", "")
            ?.replace("https://", "")
            ?.replace("http://", "")
            ?.substringBefore("/")
            ?.substringBefore(":")
            ?.takeIf { it.matches(Regex("""^\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3}$""")) }
            ?: "8.8.8.8"
        builder.addDnsServer(dnsAddress)

        if (options.autoRoute) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val inet4RouteAddress = options.inet4RouteAddress
                if (inet4RouteAddress.hasNext()) {
                    while (inet4RouteAddress.hasNext()) {
                        builder.addRoute(inet4RouteAddress.next().toIpPrefix())
                    }
                } else {
                    builder.addRoute("0.0.0.0", 0)
                }

                val inet6RouteAddress = options.inet6RouteAddress
                if (inet6RouteAddress.hasNext()) {
                    while (inet6RouteAddress.hasNext()) {
                        builder.addRoute(inet6RouteAddress.next().toIpPrefix())
                    }
                } else {
                    builder.addRoute("::", 0)
                }

                val inet4RouteExcludeAddress = options.inet4RouteExcludeAddress
                while (inet4RouteExcludeAddress.hasNext()) {
                    builder.excludeRoute(inet4RouteExcludeAddress.next().toIpPrefix())
                }

                val inet6RouteExcludeAddress = options.inet6RouteExcludeAddress
                while (inet6RouteExcludeAddress.hasNext()) {
                    builder.excludeRoute(inet6RouteExcludeAddress.next().toIpPrefix())
                }
            } else {
                val inet4RouteAddress = options.inet4RouteRange
                if (inet4RouteAddress.hasNext()) {
                    while (inet4RouteAddress.hasNext()) {
                        val address = inet4RouteAddress.next()
                        builder.addRoute(address.address(), address.prefix())
                    }
                }

                val inet6RouteAddress = options.inet6RouteRange
                if (inet6RouteAddress.hasNext()) {
                    while (inet6RouteAddress.hasNext()) {
                        val address = inet6RouteAddress.next()
                        builder.addRoute(address.address(), address.prefix())
                    }
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(false)
        }

        if (options.isHTTPProxyEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            systemProxyAvailable = true
        } else {
            systemProxyAvailable = false
            systemProxyEnabled = false
        }

        val pfd = HiddifyDiagnostics.trace(
            source = "HiddifyPlatform",
            operation = "VpnService.Builder.establish",
        ) {
            builder.establish() ?: error("android: the application is not prepared or is revoked")
        }
        tunDescriptor = pfd
        HiddifyDiagnostics.event(
            source = "HiddifyPlatform",
            message = "TUN создан: fd=${pfd.fd}, proxyAvailable=$systemProxyAvailable",
        )
        pfd.fd
    }

    private var tunDescriptor: ParcelFileDescriptor? = null

    // Закрываем TUN до onDestroy: прошивка может заморозить фоновый процесс.
    @Synchronized
    fun closeTun(source: String) {
        closeDefaultInterfaceMonitor(null)
        val descriptor = tunDescriptor
        tunDescriptor = null
        if (descriptor == null) {
            HiddifyDiagnostics.event(
                source = source,
                message = "TUN уже закрыт",
            )
            return
        }
        try {
            descriptor.close()
            HiddifyDiagnostics.event(
                source = source,
                message = "TUN закрыт явно",
            )
        } catch (e: Exception) {
            HiddifyDiagnostics.failure(
                source = source,
                operation = "явное закрытие TUN",
                error = e,
            )
        }
    }

    var systemProxyAvailable = false
    var systemProxyEnabled = false

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun RoutePrefix.toIpPrefix() = IpPrefix(InetAddress.getByName(address()), prefix())

    @RequiresApi(Build.VERSION_CODES.Q)
    override fun findConnectionOwner(
        ipProtocol: Int,
        sourceAddress: String,
        sourcePort: Int,
        destinationAddress: String,
        destinationPort: Int
    ): ConnectionOwner {
        try {
            val uid =
                connectivity.getConnectionOwnerUid(
                    ipProtocol,
                    InetSocketAddress(sourceAddress, sourcePort),
                    InetSocketAddress(destinationAddress, destinationPort),
                )

            val owner = ConnectionOwner()
            owner.userId = uid
            if (uid != Process.INVALID_UID) {
                val packages = service.packageManager.getPackagesForUid(uid)?.toList().orEmpty()
                owner.userName = packages.firstOrNull() ?: ""
                owner.setAndroidPackageNames(StringArrayIterator(packages))
            }
            return owner
        } catch (e: Exception) {
            HiddifyDiagnostics.failure(
                source = "HiddifyPlatform",
                operation = "getConnectionOwnerUid; protocol=$ipProtocol",
                error = e,
            )
            throw e
        }
    }

    override fun readWIFIState(): WIFIState = WIFIState("", "")

    override fun clearDNSCache() {}

    override fun getInterfaces(): NetworkInterfaceIterator {
        val interfaces = connectivity.allNetworks.mapNotNull { network ->
            val caps = connectivity.getNetworkCapabilities(network) ?: return@mapNotNull null
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) return@mapNotNull null
            val properties = connectivity.getLinkProperties(network) ?: return@mapNotNull null
            val name = properties.interfaceName ?: return@mapNotNull null
            val javaInterface = runCatching { java.net.NetworkInterface.getByName(name) }.getOrNull()
                ?: return@mapNotNull null
            NetworkInterface().apply {
                this.name = name
                index = javaInterface.index
                mtu = if (Build.VERSION.SDK_INT >= 29) properties.mtu.takeIf { it > 0 } ?: 1500 else 1500
                flags = android.system.OsConstants.IFF_UP or android.system.OsConstants.IFF_RUNNING
                type = when {
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> Libbox.InterfaceTypeWIFI
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Libbox.InterfaceTypeCellular
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> Libbox.InterfaceTypeEthernet
                    else -> Libbox.InterfaceTypeOther
                }
                addresses = StringArrayIterator(properties.linkAddresses.map { it.toString() })
                dnsServer = StringArrayIterator(properties.dnsServers.mapNotNull { it.hostAddress })
                metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            }
        }.iterator()
        return object : NetworkInterfaceIterator {
            override fun hasNext() = interfaces.hasNext()
            override fun next() = interfaces.next()
        }
    }

    override fun includeAllNetworks(): Boolean = true

    override fun localDNSTransport(): LocalDNSTransport? = null

    override fun sendNotification(notification: Notification) {
        HiddifyDiagnostics.event(
            source = "HiddifyPlatform",
            message = "ядро вызвало sendNotification",
        )
    }

    override fun cancelNotification(identifier: String?, typeID: Int) {}

    override fun startDefaultInterfaceMonitor(listener: InterfaceUpdateListener?) {
        closeDefaultInterfaceMonitor(null)
        if (listener == null) return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = updateInterface(listener)
            override fun onLost(network: Network) = updateInterface(listener)
            override fun onLinkPropertiesChanged(network: Network, properties: LinkProperties) =
                updateInterface(listener)
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) =
                updateInterface(listener)
        }
        connectivity.registerNetworkCallback(NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build(), callback)
        networkCallback = callback
        updateInterface(listener)
    }

    override fun closeDefaultInterfaceMonitor(listener: InterfaceUpdateListener?) {
        networkCallback?.let { runCatching { connectivity.unregisterNetworkCallback(it) } }
        networkCallback = null
    }

    override fun startNeighborMonitor(listener: NeighborUpdateListener?) {}

    override fun closeNeighborMonitor(listener: NeighborUpdateListener?) {}

    override fun systemCertificates(): StringIterator? = null

    override fun underNetworkExtension(): Boolean = false

    override fun usePlatformAutoDetectInterfaceControl(): Boolean = true

    override fun autoDetectInterfaceControl(fd: Int) {
        val protected = service.protect(fd)
        if (!protected) {
            HiddifyDiagnostics.event(
                source = "HiddifyPlatform",
                message = "protect(fd=$fd) вернул false",
            )
            Timber.tag("HiddifyPlatform").e("Failed to protect socket fd: $fd")
            error("Android refused to protect a VPN transport socket")
        }
    }

    override fun checkPlatformShell() {}

    override fun createAutoRedirect(options: ByteArray?, handler: AutoRedirectHandler?): AutoRedirectSession {
        throw Exception("AutoRedirect is not supported")
    }

    override fun createBridge(options: BridgeOptions?): BridgeSession {
        throw Exception("Bridge is not supported")
    }

    override fun lookupSFTPServer(): String {
        throw Exception("SFTP server is not supported")
    }

    override fun lookupUser(username: String?): PlatformUser {
        throw Exception("lookupUser is not supported")
    }

    override fun openShellSession(
        user: PlatformUser?,
        command: String?,
        environ: StringIterator?,
        term: String?,
        rows: Int,
        cols: Int
    ): ShellSession {
        throw Exception("ShellSession is not supported")
    }

    override fun readSystemSSHHostKey(): String {
        throw Exception("SSH host key is not supported")
    }

    override fun registerMyInterface(name: String?) {}

    override fun tailscaleHostname(): String = "Android"

    override fun usePlatformAutoRedirect(): Boolean = false

    override fun usePlatformBridge(): Boolean = false

    override fun usePlatformShell(): Boolean = false
}
