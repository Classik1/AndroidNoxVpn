package app.nox.vpn.domain

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException

class CoresUnavailable(val attempted: List<VpnCore>) : Exception("No VPN core passed the connectivity check")

/** One bounded attempt per compatible core. Cancellation never starts a fallback. */
class AutoConnect(private val attemptTimeoutMillis: Long = 20_000) {
    suspend fun connect(
        candidates: List<VpnCore>,
        onAttempt: (VpnCore, List<VpnCore>) -> Unit,
        start: suspend (VpnCore) -> Unit,
        close: () -> Unit,
    ): VpnCore {
        val attempted = mutableListOf<VpnCore>()
        for (core in candidates.distinct()) {
            currentCoroutineContext().ensureActive()
            attempted += core
            onAttempt(core, attempted.toList())
            var ready = false
            try {
                withTimeout(attemptTimeoutMillis) { start(core) }
                currentCoroutineContext().ensureActive()
                ready = true
                return core
            } catch (timeout: TimeoutCancellationException) {
                // A per-attempt timeout permits fallback; external cancellation does not.
                currentCoroutineContext().ensureActive()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                currentCoroutineContext().ensureActive()
            } finally {
                // Release the old TUN and native processes BEFORE the next attempt.
                if (!ready) close()
            }
        }
        throw CoresUnavailable(attempted.toList())
    }
}
