package app.nox.vpn

import app.nox.vpn.domain.*
import app.nox.vpn.feature.main.NoxUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class NoxStateTest {
    private val first = Profile("1", "Personal", "VLESS", "private-config")
    @Test fun `empty state has no selected server`() {
        assertNull(NoxUiState().selected)
        assertFalse(NoxUiState().busy)
    }
    @Test fun `selected profile comes from repository id`() {
        assertEquals(first, NoxUiState(listOf(first), "1").selected)
        assertNull(NoxUiState(listOf(first), "missing").selected)
    }
    @Test fun `changes are locked throughout tunnel lifetime`() {
        for (phase in listOf(VpnPhase.Connecting, VpnPhase.Connected, VpnPhase.Stopping)) {
            assertTrue(NoxUiState(connection = Connection(phase)).busy)
        }
        for (phase in listOf(VpnPhase.Idle, VpnPhase.Error)) {
            assertFalse(NoxUiState(connection = Connection(phase)).busy)
        }
    }
    @Test fun `import use case delegates to replaceable source`() = runBlocking {
        var received = ""
        val source = object : ProfileRepository {
            override val profiles = MutableStateFlow(emptyList<Profile>())
            override val selectedId = MutableStateFlow<String?>(null)
            override suspend fun load() = Unit
            override suspend fun import(text: String): Profile { received = text; return first }
            override suspend fun select(id: String) = Unit
            override suspend fun remove(id: String) = Unit
        }
        assertEquals(first, ImportProfile(source)("clipboard"))
        assertEquals("clipboard", received)
    }
}
