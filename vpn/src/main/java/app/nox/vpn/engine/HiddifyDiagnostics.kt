package app.nox.vpn.engine

import android.util.Log
import java.util.UUID

/** Logcat-only diagnostics. Never persist: a config may contain credentials. */
internal object HiddifyDiagnostics {
    private const val TAG = "NoxVpnHiddify"
    private val cleaner = XrayLogSanitizer("{}")

    fun event(source: String, message: String) {
        runCatching { Log.d(TAG, "$source: ${cleaner.sanitize(message)}") }
    }

    fun failure(source: String, operation: String, error: Throwable) {
        runCatching {
            Log.e(TAG, "$source/$operation: ${error.javaClass.simpleName}: " +
                cleaner.sanitize(error.message ?: ""), error)
        }
    }

    inline fun <T> trace(source: String, operation: String, block: () -> T): T {
        val started = System.nanoTime()
        return try {
            block().also {
                runCatching { Log.d(TAG, "$source/$operation ok ${(System.nanoTime() - started) / 1_000_000}ms") }
            }
        } catch (error: Throwable) {
            failure(source, operation, error)
            throw error
        }
    }
}
