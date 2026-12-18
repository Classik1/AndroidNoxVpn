package app.nox.vpn.feature.main

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal sealed interface PendingUiAction {
    val profileId: String
    data class Connect(override val profileId: String) : PendingUiAction
    data class Select(override val profileId: String) : PendingUiAction
}

/** Brief, cancellable UI lead-in. Never delays disconnect or changes the VPN state. */
internal class UiActionTiming(private val scope: CoroutineScope) {
    private val current = MutableStateFlow<PendingUiAction?>(null)
    val pending = current.asStateFlow()
    private var job: Job? = null
    private var generation = 0L

    fun submit(action: PendingUiAction, execute: () -> Unit): Boolean {
        if (current.value != null) return false
        val version = ++generation
        current.value = action // Synchronous guard against two taps in the same frame.
        job = scope.launch {
            try {
                delay(if (action is PendingUiAction.Connect) 180L else 220L)
                execute()
            } finally { if (version == generation) current.value = null }
        }
        return true
    }

    fun cancel() {
        generation++
        job?.cancel()
        job = null
        current.value = null
    }
}
