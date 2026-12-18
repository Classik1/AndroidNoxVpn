package app.nox.vpn

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.activity.ComponentActivity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.nox.vpn.domain.*
import app.nox.vpn.feature.main.*
import app.nox.vpn.uikit.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Host-only design renders: no emulator, VPN permission, network, repositories or native VPN cores. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DesignRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun state(phase: VpnPhase = VpnPhase.Idle): NoxUiState {
        val servers = listOf(
            Profile("api:one", "Германия", "VLESS", "", source = ProfileSource.Api,
                countryCode = "DE", location = "Frankfurt"),
            Profile("api:two", "Нидерланды", "TROJAN", "", source = ProfileSource.Api,
                countryCode = "NL", location = "Amsterdam"),
        )
        return NoxUiState(
            profiles = servers, selectedId = servers.first().id, loading = false,
            directory = DirectoryState(nickname = "nox_demo", displayName = "Личный профиль"),
            connection = Connection(phase = phase, core = if (phase == VpnPhase.Idle) null else VpnCore.Xray,
                attemptedCores = if (phase == VpnPhase.Idle) emptyList() else listOf(VpnCore.Xray)),
        )
    }

    private fun render(name: String, theme: NoxThemeMode = NoxThemeMode.Light,
                       fontScale: Float = 1f, width: Int = 390, inspection: Boolean = true,
                       chrome: Boolean = false,
                       content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides inspection,
                LocalDensity provides Density(1f, fontScale)) {
                NoxTheme(theme) {
                    Surface(color = LocalNoxColors.current.background) {
                        Box(Modifier.width(width.dp).height(844.dp)) {
                            if (chrome) content() else {
                            NoxAtmosphere(Modifier.fillMaxWidth().height(360.dp))
                            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
                                NoxBrandHeader()
                                content()
                                Spacer(Modifier.height(24.dp))
                            }
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        save(name)
    }

    private fun save(name: String) {
        val image = compose.runOnIdle {
            val view = compose.activity.window.decorView
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                view.draw(android.graphics.Canvas(it))
            }
        }
        val file = File("build/design-renders/$name.png").apply { parentFile?.mkdirs() }
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        check(file.length() > 5_000) { "Empty design render" }
    }

    @Test fun connectionLight() = render("connection-light") {
        ConnectionScreen(state(), 0, {}, {}, {}, {})
    }

    @Test fun connectionDarkConnected() = render("connection-dark-connected", NoxThemeMode.Dark) {
        ConnectionScreen(state(VpnPhase.Connected), 3782, {}, {}, {}, {})
    }

    @Test fun connectionSmallLargeText() = render("connection-320-large-text", fontScale = 1.5f, width = 320) {
        ConnectionScreen(state(), 0, {}, {}, {}, {})
    }

    @Test fun connectionMidnightConnecting() = render("connection-midnight-connecting", NoxThemeMode.Midnight) {
        ConnectionScreen(state(VpnPhase.Connecting), 0, {}, {}, {}, {})
    }

    @Test fun settingsLight() = render("settings-light") { SettingsScreen(AppTheme.Light, {}, {}) }
    @Test fun settingsDark() = render("settings-dark", NoxThemeMode.Dark) { SettingsScreen(AppTheme.Dark, {}, {}) }
    @Test fun settingsLargeText() = render("settings-large-text", fontScale = 1.5f, width = 320) {
        SettingsScreen(AppTheme.Light, {}, {})
    }
    @Test fun coreSettings() = render("core-settings", NoxThemeMode.Dark) {
        CoreSettingsScreen(CoreSettings(), {}, {}, {})
    }
    @Test fun servers() = render("servers") { ServerListScreen(state(), {}, {}, {}) }
    @Test fun nickname() = render("nickname") {
        NicknameScreen(NoxUiState(loading = false), { _, _ -> }, {}, {})
    }

    @Test fun shaderDoesNotCrash() = render("connection-shader", inspection = false) {
        ConnectionScreen(state(), 0, {}, {}, {}, {})
    }

    @Test fun fullNavigation() {
        render("full-connection", chrome = true) {
            NoxScreen(state(), {}, {}, {}, {}, {}, {}, {})
        }
        compose.onNodeWithText("Серверы").performClick()
        compose.onNodeWithText("Найти страну или сервер").assertIsDisplayed()
        save("full-servers")
        compose.onNodeWithText("Настройки").performClick()
        compose.onNodeWithText("Оформление", substring = true, ignoreCase = true).assertExists()
        save("full-settings")
    }

    @Test fun connectAndDisconnectActionsRemainIntact() {
        var starts = 0
        var stops = 0
        val model = mutableStateOf(state())
        render("connection-actions") {
            ConnectionScreen(model.value, 0, {}, { starts++ }, { stops++ }, {})
        }
        compose.onNodeWithText("Подключить").performClick()
        compose.runOnIdle { check(starts == 1); model.value = state(VpnPhase.Connected) }
        compose.onNodeWithText("Отключить").performClick()
        compose.runOnIdle { check(stops == 1) }
        compose.runOnIdle { model.value = state(VpnPhase.Connecting) }
        compose.onNodeWithText("Отменить").performClick()
        compose.runOnIdle { check(stops == 2) }
    }

    @Test fun serverSearchFiltersWithoutSelectingOrNetworking() {
        var selected = ""
        render("servers-search") { ServerListScreen(state(), { selected = it }, {}, {}) }
        compose.onNode(hasSetTextAction()).performTextInput("Amsterdam")
        compose.onNodeWithText("Германия").assertDoesNotExist()
        compose.onNodeWithText("Нидерланды").assertIsDisplayed()
        compose.runOnIdle { check(selected.isEmpty()) }
    }

    @Test fun emptyConnectionImportsInsteadOfStartingVpn() {
        var imports = 0
        var starts = 0
        render("connection-empty") {
            ConnectionScreen(NoxUiState(loading = false), 0, { imports++ }, { starts++ }, {}, {})
        }
        compose.onNodeWithText("Добавить конфиг").performClick()
        compose.runOnIdle { check(imports == 1 && starts == 0) }
    }

    @Test fun stoppingDisablesTheMainControl() {
        render("connection-stopping") {
            ConnectionScreen(state(VpnPhase.Stopping), 0, {}, {}, {}, {})
        }
        compose.onNodeWithText("Отключение…").assertIsNotEnabled()
    }

    @Test fun themeRevealPreservesTheCurrentPage() {
        val model = mutableStateOf(state().copy(theme = AppTheme.Light))
        var changes = 0
        render("theme-before", inspection = false, chrome = true) {
            NoxScreen(model.value, {}, {}, {}, {}, {}, {}, {
                changes++
                model.value = model.value.copy(theme = it)
            })
        }
        compose.onNodeWithText("Настройки").performClick()
        compose.onNodeWithText("Оформление", ignoreCase = true).assertExists()
        compose.mainClock.autoAdvance = false
        compose.onNode(hasText("Тёмная") and hasClickAction()).performClick()
        repeat(8) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        compose.waitUntil(4_000) { model.value.theme == AppTheme.Dark }
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        save("theme-reveal-midpoint")
        compose.mainClock.advanceTimeBy(1_000)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNode(hasText("Тёмная") and hasClickAction()).assertIsSelected()
        compose.runOnIdle { check(changes == 1) }
        save("theme-after")
    }

    @Test fun queuedStartCanBeCancelledBeforeAnyVpnCall() {
        var starts = 0
        render("queued-start", chrome = true) {
            NoxScreen(state(), {}, { starts++ }, {}, {}, {}, {}, {})
        }
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Подключить").performClick()
        compose.mainClock.advanceTimeBy(64)
        compose.onNodeWithText("Отменить").performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.runOnIdle { check(starts == 0) }
        compose.onNodeWithText("Подключено").assertDoesNotExist()
        compose.mainClock.autoAdvance = true
    }

    @Test fun leavingThePageCancelsAQueuedStart() {
        var starts = 0
        render("queued-navigation", chrome = true) {
            NoxScreen(state(), {}, { starts++ }, {}, {}, {}, {}, {})
        }
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Подключить").performClick()
        compose.mainClock.advanceTimeBy(48)
        compose.onNodeWithText("Настройки").performClick()
        compose.mainClock.advanceTimeBy(800)
        compose.runOnIdle { check(starts == 0) }
        compose.mainClock.autoAdvance = true
    }

    @Test fun serverSelectionWaitsThenReturnsToConnection() {
        val model = mutableStateOf(state())
        var calls = 0
        render("queued-selection", chrome = true) {
            NoxScreen(model.value, {}, {}, {}, {
                calls++
                model.value = model.value.copy(selectedId = it)
            }, {}, {}, {})
        }
        compose.onNodeWithText("Серверы").performClick()
        compose.onNodeWithText("Нидерланды").assertExists()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Нидерланды").performClick()
        compose.mainClock.advanceTimeBy(80)
        compose.runOnIdle { check(calls == 0) }
        compose.mainClock.advanceTimeBy(800)
        compose.runOnIdle { check(calls == 1 && model.value.selectedId == "api:two") }
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("Подключить").assertExists()
    }

    @Test fun selectionDoesNotReboundWhileTheRepositoryIsStillSaving() {
        val extra = (3..12).map { Profile("api:$it", "Сервер $it", "VLESS", "",
            source = ProfileSource.Api, countryCode = "NL", location = "Amsterdam") }
        val model = mutableStateOf(state().copy(profiles = state().profiles + extra))
        var target = ""
        render("selection-slow-before", chrome = true) {
            NoxScreen(model.value, {}, {}, {}, {
                target = it
                model.value = model.value.copy(selecting = true)
            }, {}, {}, {})
        }
        compose.onNodeWithText("Серверы").performClick()
        compose.onNodeWithText("Сервер 12").performScrollTo()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Сервер 12").performClick()
        compose.mainClock.advanceTimeBy(260)
        compose.runOnIdle { check(target == "api:12") }
        repeat(12) {
            compose.mainClock.advanceTimeBy(16)
            compose.onNode(hasText("Сервер 12") and hasClickAction()).assertIsSelected()
            compose.onNode(hasText("Германия") and hasClickAction()).assertIsNotSelected()
            compose.onNodeWithText("Подключить").assertDoesNotExist()
        }
        save("selection-slow-saving")
        compose.runOnIdle {
            model.value = model.value.copy(selectedId = target, selecting = false,
                selectionResult = ProfileSelectionResult(1, target, true))
        }
        compose.mainClock.advanceTimeBy(48)
        save("selection-exit-frame")
        compose.mainClock.advanceTimeBy(600)
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("Сервер 12").assertExists()
        compose.onNodeWithText("Подключить").assertIsEnabled()
    }

    @Test fun failedSelectionStaysOnTheListAndRestoresTheActualSelection() {
        val model = mutableStateOf(state())
        var target = ""
        render("selection-failure", chrome = true) {
            NoxScreen(model.value, {}, {}, {}, {
                target = it
                model.value = model.value.copy(selecting = true)
            }, {}, {}, {})
        }
        compose.onNodeWithText("Серверы").performClick()
        compose.onNodeWithText("Нидерланды").assertExists()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Нидерланды").performClick()
        compose.mainClock.advanceTimeBy(260)
        compose.runOnIdle {
            model.value = model.value.copy(selecting = false,
                selectionResult = ProfileSelectionResult(1, target, false))
        }
        compose.mainClock.advanceTimeBy(400)
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("Найти страну или сервер").assertExists()
        compose.onNode(hasText("Германия") and hasClickAction()).assertIsSelected()
        compose.onNodeWithText("Подключить").assertDoesNotExist()
    }

    @Test fun preparationDoesNotFlashIdleBetweenDispatchAndCoreAcknowledgement() {
        val model = mutableStateOf(state())
        var calls = 0
        render("start-handoff", chrome = true) {
            NoxScreen(model.value, {}, { calls++ }, {}, {}, {}, {}, {})
        }
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Подключить").performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.runOnIdle { check(calls == 1) }
        repeat(10) {
            compose.mainClock.advanceTimeBy(16)
            compose.onNodeWithText("Отключено").assertDoesNotExist()
            compose.onNodeWithText("Подключить").assertDoesNotExist()
            compose.onNodeWithText("Подготовка").assertExists()
        }
        compose.runOnIdle { model.value = state(VpnPhase.Connecting) }
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("Отключено").assertDoesNotExist()
        compose.onNodeWithText("Подключение").assertExists()
        compose.mainClock.autoAdvance = true
    }

    @Test fun restoringAnAccountDoesNotShowTheLoginOrRedirectToServers() {
        val model = mutableStateOf(NoxUiState())
        render("startup-loading", chrome = true) {
            NoxScreen(model.value, {}, {}, {}, {}, {}, {}, {})
        }
        compose.onNodeWithText("Загрузка профилей…").assertExists()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        compose.runOnIdle { model.value = state() }
        compose.onNodeWithText("Подключить").assertExists()
        compose.onNode(hasText("VPN") and hasClickAction()).assertIsSelected()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        save("startup-restored")
    }

    @Test fun tabRoundTripKeepsTheServerFilter() {
        render("tabs-stable", chrome = true) { NoxScreen(state(), {}, {}, {}, {}, {}, {}, {}) }
        compose.onNodeWithText("Серверы").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Amsterdam")
        compose.onNodeWithText("Германия").assertDoesNotExist()
        compose.onNodeWithText("Настройки").performClick()
        compose.onNodeWithText("Оформление", ignoreCase = true).assertExists()
        compose.onNode(hasText("Серверы") and hasClickAction()).performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("Amsterdam")
        compose.onNodeWithText("Германия").assertDoesNotExist()
    }
}
