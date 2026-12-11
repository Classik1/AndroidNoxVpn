package app.nox.vpn.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/** Probes the selected outbound, never the app's excluded/direct Internet connection. */
class ProxyReadiness {
    companion object {
        private val deadlines = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "vpn-probe-deadline").apply { isDaemon = true }
        }
    }
    val port = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }
    val username = UUID.randomUUID().toString()
    val password = UUID.randomUUID().toString()

    suspend fun awaitInternet() = withContext(Dispatchers.IO) {
        for (host in listOf("www.gstatic.com", "cp.cloudflare.com")) {
            ensureActive()
            val started = System.nanoTime()
            val result = runCatching { probe(host) }
            if (result.isSuccess) {
                android.util.Log.i("NoxVpnProbe", "OK $host in ${(System.nanoTime() - started) / 1_000_000}ms")
                return@withContext
            }
            val error = result.exceptionOrNull()
            android.util.Log.e("NoxVpnProbe", "FAIL $host: ${error?.javaClass?.simpleName}: ${error?.message}")
            HiddifyDiagnostics.event("ProxyReadiness",
                "HTTPS probe failed: ${error?.javaClass?.simpleName}")
        }
        error("VPN запущен, но HTTPS через выбранный сервер не работает. Проверьте сервер или смените сеть.")
    }

    private fun probe(host: String) {
        Socket().use { socket ->
            val deadline = deadlines.schedule({ runCatching { socket.close() } }, 4, TimeUnit.SECONDS)
            try {
            socket.soTimeout = 3_000
            socket.connect(InetSocketAddress("127.0.0.1", port), 1_000)
            val input = DataInputStream(socket.getInputStream())
            val output = socket.getOutputStream()
            output.write(byteArrayOf(5, 1, 2))
            check(input.readUnsignedByte() == 5 && input.readUnsignedByte() == 2) { "SOCKS authentication method" }
            output.write(byteArrayOf(1, username.length.toByte()) + username.toByteArray() +
                byteArrayOf(password.length.toByte()) + password.toByteArray())
            check(input.readUnsignedByte() == 1 && input.readUnsignedByte() == 0) { "SOCKS authentication" }
            val address = host.toByteArray(Charsets.US_ASCII)
            output.write(byteArrayOf(5, 1, 0, 3, address.size.toByte()) + address +
                byteArrayOf(1, 0xbb.toByte()))
            check(input.readUnsignedByte() == 5 && input.readUnsignedByte() == 0) { "SOCKS connect" }
            input.readUnsignedByte()
            val length = when (input.readUnsignedByte()) {
                1 -> 4
                4 -> 16
                3 -> input.readUnsignedByte()
                else -> error("Invalid SOCKS response")
            }
            input.readFully(ByteArray(length + 2))
            (SSLSocketFactory.getDefault() as SSLSocketFactory)
                .createSocket(socket, host, 443, true).use { tlsSocket ->
                    val tls = tlsSocket as SSLSocket
                    tls.soTimeout = 3_000
                    tls.sslParameters = tls.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
                    tls.startHandshake()
                    tls.outputStream.write(
                        "GET /generate_204 HTTP/1.1\r\nHost: $host\r\nConnection: close\r\n\r\n"
                            .toByteArray(Charsets.US_ASCII))
                    val response = tls.inputStream.bufferedReader().readLine().orEmpty()
                    check(response.startsWith("HTTP/1.1 204") || response.startsWith("HTTP/1.0 204"))
                }
            } finally {
                deadline.cancel(false)
            }
        }
    }
}
