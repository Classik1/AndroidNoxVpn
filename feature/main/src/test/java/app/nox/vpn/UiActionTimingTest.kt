package app.nox.vpn

import app.nox.vpn.feature.main.PendingUiAction
import app.nox.vpn.feature.main.UiActionTiming
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UiActionTimingTest {
    @Test fun startWaitsForPressAnimationAndOnlyRunsOnce() = runTest {
        val timing = UiActionTiming(this)
        var calls = 0
        assertTrue(timing.submit(PendingUiAction.Connect("one")) { calls++ })
        assertFalse(timing.submit(PendingUiAction.Connect("one")) { calls++ })
        advanceTimeBy(179)
        assertEquals(0, calls)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(1, calls)
        assertNull(timing.pending.value)
    }

    @Test fun serverSelectionHasAShortIndependentLeadIn() = runTest {
        val timing = UiActionTiming(this)
        var selected = ""
        timing.submit(PendingUiAction.Select("two")) { selected = "two" }
        advanceTimeBy(219)
        assertEquals("", selected)
        advanceTimeBy(1)
        runCurrent()
        assertEquals("two", selected)
    }

    @Test fun cancellationNeverExecutesTheQueuedAction() = runTest {
        val timing = UiActionTiming(this)
        var calls = 0
        timing.submit(PendingUiAction.Connect("one")) { calls++ }
        advanceTimeBy(100)
        timing.cancel()
        advanceUntilIdle()
        assertEquals(0, calls)
        assertNull(timing.pending.value)
    }

    @Test fun cancelledJobsCannotClearANewerPendingAction() = runTest {
        val timing = UiActionTiming(this)
        var calls = 0
        timing.submit(PendingUiAction.Connect("one")) { fail("Cancelled action ran") }
        runCurrent()
        timing.cancel()
        timing.submit(PendingUiAction.Select("two")) { calls++ }
        runCurrent()
        assertEquals(PendingUiAction.Select("two"), timing.pending.value)
        advanceUntilIdle()
        assertEquals(1, calls)
        assertNull(timing.pending.value)
    }
}
