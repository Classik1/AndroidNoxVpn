package app.nox.vpn.feature.main

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import app.nox.vpn.domain.*
import app.nox.vpn.uikit.*
import kotlinx.coroutines.delay
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.abs

private enum class Destination { Connection, Servers, Settings, CoreSettings, Profile, Loading }
private class SelectionHandoff(val profileId: String, val previousRevision: Long?)
private class StartHandoff(val profileId: String, val connection: Connection, val message: NoxMessage?)
private class DirectoryOpenRequest(val previous: DirectoryState) { var sawLoading = false }
private data class PageFrame(
    val state: NoxUiState, val selectedTarget: String?, val preparing: Boolean, val elapsed: Long,
)
private class PageFrameCache(var value: PageFrame)

/** Navigation and transient UI effects only. Content screens are independently previewable. */
@Composable
fun NoxScreen(
    state: NoxUiState,
    onImport: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onSelect: (String) -> Unit,
    onRemove: (String) -> Unit,
    onDismissMessage: () -> Unit,
    onTheme: (AppTheme) -> Unit,
    onCoreSettingsChange: (CoreSettings) -> Unit = {},
    onResetCoreSettings: () -> Unit = {},
    onOpenProfile: (String, String) -> Unit = { _, _ -> },
    onRefreshServers: () -> Unit = {},
    onLogoutProfile: () -> Unit = {},
    onUseLocalMode: () -> Unit = {},
    onOpenTools: () -> Unit = {},
) {
    var hasPresentedContent by remember { mutableStateOf(false) }
    SideEffect { if (!state.loading) hasPresentedContent = true }
    NoxTheme(state.theme.toUiTheme(), animateChanges = hasPresentedContent && !state.loading) {
        val colors = LocalNoxColors.current
        val snackbar = remember { SnackbarHostState() }
        // Always open on the connection screen after a fresh app launch.
        var destination by remember { mutableStateOf(Destination.Connection) }
        val pageTransition = updateTransition(if (state.loading) Destination.Loading else destination, label = "destination")
        val scrollPositions = remember { Destination.entries.associateWith { ScrollState(0) } }
        val pageStates = rememberSaveableStateHolder()
        var profilesOpen by rememberSaveable { mutableStateOf(false) }
        var profilesClosing by remember { mutableStateOf(false) }
        var about by rememberSaveable { mutableStateOf(false) }
        var deleteId by rememberSaveable { mutableStateOf<String?>(null) }
        var elapsedSeconds by remember(state.connection.since) { mutableLongStateOf(
            if (state.connection.phase == VpnPhase.Connected)
                (SystemClock.elapsedRealtime() - state.connection.since).coerceAtLeast(0) / 1000 else 0
        ) }
        var selectionHandoff by remember { mutableStateOf<SelectionHandoff?>(null) }
        var startHandoff by remember { mutableStateOf<StartHandoff?>(null) }
        var directoryRequest by remember { mutableStateOf<DirectoryOpenRequest?>(null) }
        val scope = rememberCoroutineScope()
        val timing = remember(scope) { UiActionTiming(scope) }
        val pending by timing.pending.collectAsState()
        val latestState by rememberUpdatedState(state)
        val latestConnect by rememberUpdatedState(onConnect)
        val latestSelect by rememberUpdatedState(onSelect)
        val selectionTarget = selectionHandoff?.profileId ?: (pending as? PendingUiAction.Select)?.profileId
        val preparing = !state.busy && (pending is PendingUiAction.Connect || startHandoff != null)
        fun cancelInteraction() {
            timing.cancel()
            selectionHandoff = null
            startHandoff = null
            directoryRequest = null
        }
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        DisposableEffect(timing, lifecycle) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP) cancelInteraction()
            }
            lifecycle.addObserver(observer)
            onDispose { lifecycle.removeObserver(observer); cancelInteraction() }
        }
        LaunchedEffect(destination) { timing.cancel() }
        LaunchedEffect(state.selectedId, state.connection, state.message, state.directory.nickname) {
            val queued = timing.pending.value
            if (state.busy || queued is PendingUiAction.Connect && queued.profileId != state.selectedId) timing.cancel()
            startHandoff?.let { handoff ->
                if (state.busy || state.selectedId != handoff.profileId ||
                    state.connection.phase == VpnPhase.Error && state.connection != handoff.connection ||
                    state.message != handoff.message && state.message in listOf(NoxMessage.LaunchDenied, NoxMessage.PermissionDenied)) {
                    startHandoff = null
                }
            }
        }
        LaunchedEffect(startHandoff) {
            val handoff = startHandoff ?: return@LaunchedEffect
            delay(5_000) // Safety bound for a callback that never reports a result; not an animation delay.
            if (startHandoff === handoff) startHandoff = null
        }
        LaunchedEffect(selectionHandoff, state.selectedId, state.selecting, state.selectionResult, state.profiles) {
            val handoff = selectionHandoff ?: return@LaunchedEffect
            val result = state.selectionResult
            when {
                state.profiles.none { it.id == handoff.profileId } -> selectionHandoff = null
                result?.profileId == handoff.profileId && result.revision != handoff.previousRevision && !result.succeeded ->
                    selectionHandoff = null
                state.selectedId == handoff.profileId && !state.selecting -> {
                    if (profilesOpen) profilesClosing = true
                    destination = Destination.Connection
                }
            }
        }
        LaunchedEffect(selectionHandoff) {
            val handoff = selectionHandoff ?: return@LaunchedEffect
            delay(5_000)
            if (selectionHandoff === handoff && !latestState.selecting && latestState.selectedId != handoff.profileId) {
                selectionHandoff = null
            }
        }
        LaunchedEffect(selectionHandoff, pageTransition.currentState, pageTransition.targetState,
            pageTransition.isRunning, state.selectedId, state.selecting) {
            val handoff = selectionHandoff ?: return@LaunchedEffect
            if (state.selectedId == handoff.profileId && !state.selecting &&
                pageTransition.currentState == Destination.Connection &&
                pageTransition.targetState == Destination.Connection && !pageTransition.isRunning) {
                selectionHandoff = null
            }
        }
        fun queueConnect() {
            val model = latestState
            val id = model.selectedId ?: return
            val selecting = selectionTarget != null && (model.selectedId != selectionTarget || model.selecting)
            if (destination != Destination.Connection || profilesOpen || selecting || startHandoff != null ||
                model.busy || model.loading || model.selecting || model.importing) return
            timing.submit(PendingUiAction.Connect(id)) {
                val current = latestState
                if (current.selectedId == id && !current.busy && !current.loading && !current.selecting && !current.importing) {
                    startHandoff = StartHandoff(id, current.connection, current.message)
                    latestConnect()
                }
            }
        }
        fun queueSelection(id: String) {
            if (destination != Destination.Servers && !profilesOpen) return
            if (selectionHandoff != null || latestState.busy || latestState.loading || latestState.selecting || latestState.importing) return
            timing.submit(PendingUiAction.Select(id)) {
                val current = latestState
                if (!current.busy && !current.loading && !current.selecting && !current.importing && current.profiles.any { it.id == id }) {
                    selectionHandoff = SelectionHandoff(id, current.selectionResult?.revision)
                    latestSelect(id)
                }
            }
        }
        fun openDirectory(endpoint: String, nickname: String) {
            cancelInteraction()
            directoryRequest = DirectoryOpenRequest(latestState.directory)
            onOpenProfile(endpoint, nickname)
        }
        LaunchedEffect(directoryRequest, state.loading, state.directory) {
            val nickname = state.directory.nickname
            directoryRequest?.let { request ->
                if (state.directory.loading) request.sawLoading = true
                val changed = nickname != request.previous.nickname || state.directory.syncedAt != request.previous.syncedAt
                if (!state.directory.loading && (request.sawLoading || changed || state.directory.problem != request.previous.problem)) {
                    directoryRequest = null
                    if (nickname != null && state.directory.problem == null) destination = Destination.Servers
                }
            }
            // Restoring a saved account is not a request to change tabs on startup.
            if (!state.loading && nickname == null && destination == Destination.Servers) destination = Destination.Connection
        }
        val message = state.message?.text()
        LaunchedEffect(message) {
            message?.let { snackbar.showSnackbar(it); onDismissMessage() }
        }
        LaunchedEffect(state.connection.phase, state.connection.since, destination, lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (destination == Destination.Connection && state.connection.phase == VpnPhase.Connected) {
                    elapsedSeconds = (SystemClock.elapsedRealtime() - state.connection.since).coerceAtLeast(0) / 1000
                    delay(1000)
                }
            }
        }
        BackHandler(enabled = destination != Destination.Connection && !about && !profilesOpen) {
            cancelInteraction()
            destination = when (destination) {
                Destination.CoreSettings, Destination.Profile -> Destination.Settings
                else -> Destination.Connection
            }
        }
        BackHandler(enabled = (pending != null || startHandoff != null || selectionHandoff != null) && !profilesOpen && !about) {
            cancelInteraction()
        }
        Scaffold(
            containerColor = colors.background,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                Box(Modifier.fillMaxWidth().background(colors.background)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
                    contentAlignment = Alignment.Center) {
                    NoxBrandHeader(Modifier.widthIn(max = 600.dp).padding(horizontal = 22.dp))
                }
            },
            bottomBar = {
                if (state.loading) {
                    Spacer(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).height(76.5.dp))
                } else {
                Column(Modifier.fillMaxWidth().background(colors.background)
                    .windowInsetsPadding(WindowInsets.navigationBars)) {
                    HorizontalDivider(color = colors.line, thickness = .5.dp)
                    Surface(shape = RoundedCornerShape(0.dp), color = colors.background,
                        modifier = Modifier.widthIn(max = 560.dp).align(Alignment.CenterHorizontally)
                            .fillMaxWidth().padding(horizontal = 12.dp)) {
                    BoxWithConstraints {
                    val tabs = if (state.directory.nickname == null) 2 else 3
                    val active = when (destination) {
                        Destination.Connection -> 0
                        Destination.Servers -> 1
                        else -> tabs - 1
                    }
                    val slot = maxWidth / tabs
                    val offset by animateDpAsState(slot * active, spring(dampingRatio = .8f, stiffness = 400f),
                        label = "navigation-carriage")
                    fun coverage(index: Int) = (1f - abs(offset.value / slot.value.coerceAtLeast(1f) - index)).coerceIn(0f, 1f)
                    Box(Modifier.align(Alignment.CenterStart).width(slot).height(58.dp)
                        .graphicsLayer { translationX = offset.toPx() }
                        .padding(horizontal = 3.dp).background(colors.text,
                            CutCornerShape(topEnd = 12.dp, bottomStart = 12.dp)))
                    Row(Modifier.fillMaxWidth().heightIn(min = 76.dp)
                        .selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
                        NoxNavigationItem(stringResource(R.string.nav_vpn), Icons.Rounded.Shield,
                             destination == Destination.Connection, Modifier.weight(1f), indicatorProgress = coverage(0)) {
                              cancelInteraction()
                             destination = Destination.Connection
                        }
                        if (state.directory.nickname != null) {
                            NoxNavigationItem(stringResource(R.string.nav_servers), Icons.Rounded.Dns,
                                 destination == Destination.Servers, Modifier.weight(1f), indicatorProgress = coverage(1)) {
                                  cancelInteraction()
                                 destination = Destination.Servers
                            }
                        }
                        NoxNavigationItem(stringResource(R.string.nav_settings), Icons.Rounded.Tune,
                             destination in listOf(Destination.Settings, Destination.CoreSettings, Destination.Profile), Modifier.weight(1f),
                             indicatorProgress = coverage(tabs - 1)) {
                              cancelInteraction()
                             destination = Destination.Settings
                        }
                    }
                    }
                    }
                }
                }
            },
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize()) {
            NoxAtmosphere(Modifier.fillMaxWidth().height(360.dp),
                signal = destination.ordinal * 1.3f + state.connection.phase.ordinal * .65f)
            pageTransition.AnimatedContent(
                transitionSpec = {
                    val direction = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                    (fadeIn(tween(230)) + slideInHorizontally(tween(420, easing = FastOutSlowInEasing)) {
                        direction * it / 8
                    }).togetherWith(fadeOut(tween(120)))
                },
                modifier = Modifier.fillMaxSize(),
            ) { screen ->
                val liveFrame = PageFrame(state, selectionTarget, preparing, elapsedSeconds)
                val cache = remember(screen) { PageFrameCache(liveFrame) }
                val active = screen == pageTransition.targetState
                SideEffect { if (active) cache.value = liveFrame }
                // Exiting pages keep their last committed presentation, including selected row and scroll.
                val frame = if (active) liveFrame else cache.value
                val model = frame.state
                val inactive = if (active) Modifier else Modifier.clearAndSetSemantics { }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                        }
                    }
                pageStates.SaveableStateProvider(screen.name) {
                Box(Modifier.fillMaxSize().then(inactive), contentAlignment = Alignment.TopCenter) {
                     Column(Modifier.widthIn(max = 600.dp).fillMaxWidth().fillMaxHeight()
                         .verticalScroll(scrollPositions.getValue(screen)).padding(horizontal = 22.dp)) {
                         when (screen) {
                             Destination.Loading -> LoadingPanel()
                             Destination.Connection -> if (model.directory.nickname == null && !model.directory.localMode) {
                                 NicknameScreen(model, ::openDirectory,
                                    onUseLocal = { onUseLocalMode(); destination = Destination.Connection },
                                    onLogout = onLogoutProfile)
                             } else ConnectionScreen(
                                  if (frame.selectedTarget != null && model.selectedId != frame.selectedTarget)
                                      model.copy(selecting = true) else model,
                                  frame.elapsed,
                                  onImport = { cancelInteraction(); onImport() },
                                 onConnect = ::queueConnect,
                                  onDisconnect = {
                                      val dispatched = startHandoff != null
                                      cancelInteraction()
                                      if (latestState.busy || dispatched) onDisconnect()
                                 },
                                  onProfiles = { cancelInteraction(); profilesClosing = false; profilesOpen = true },
                                  onServers = { cancelInteraction(); destination = Destination.Servers },
                                  preparing = frame.preparing)
                              Destination.Servers -> ServerListScreen(model,
                                 onSelect = ::queueSelection,
                                  onRefresh = { cancelInteraction(); onRefreshServers() },
                                  onProfile = { cancelInteraction(); destination = Destination.Profile },
                                  pendingSelectionId = frame.selectedTarget)
                             Destination.Settings -> SettingsScreen(model.theme, onTheme, onAbout = { about = true },
                                onOpenCores = { destination = Destination.CoreSettings },
                                  directory = model.directory, onOpenProfile = { destination = Destination.Profile },
                                  onOpenTools = onOpenTools)
                            Destination.CoreSettings -> CoreSettingsScreen(
                                 model.coreSettings, onCoreSettingsChange, onResetCoreSettings,
                                 onBack = { destination = Destination.Settings }, connected = model.busy)
                             Destination.Profile -> NicknameScreen(model, ::openDirectory,
                                onUseLocal = { onUseLocalMode(); destination = Destination.Connection },
                                onLogout = onLogoutProfile)
                        }
                        Spacer(Modifier.height(24.dp))
                 }
                }
             }
            }
            }
        }
        if (profilesOpen) ProfilesSheet(state, onDismiss = { cancelInteraction(); profilesClosing = false; profilesOpen = false },
            onImport = { cancelInteraction(); profilesClosing = false; profilesOpen = false; onImport() },
            onSelect = ::queueSelection, onDelete = { cancelInteraction(); deleteId = it },
            pendingSelectionId = selectionTarget, closing = profilesClosing)
        deleteId?.let { id ->
            AlertDialog(onDismissRequest = { deleteId = null },
                title = { Text(stringResource(R.string.profile_delete_title)) },
                text = { Text(state.profiles.firstOrNull { it.id == id }?.displayName().orEmpty()) },
                dismissButton = { TextButton(onClick = { deleteId = null }) { Text(stringResource(R.string.action_cancel)) } },
                confirmButton = { TextButton(onClick = { onRemove(id); deleteId = null }) {
                    Text(stringResource(R.string.action_delete))
                } })
        }
        if (about) AlertDialog(onDismissRequest = { about = false },
            title = { Text(stringResource(R.string.about_title)) },
            text = { Text(stringResource(R.string.about_body, stringResource(R.string.app_version))) },
            confirmButton = { TextButton(onClick = { about = false }) { Text(stringResource(R.string.action_close)) } })
    }
}

@Composable
private fun LoadingPanel() {
    val colors = LocalNoxColors.current
    Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        LinearProgressIndicator(Modifier.width(72.dp).height(2.dp), color = colors.accent, trackColor = colors.line)
        Text(stringResource(R.string.loading_profiles), fontSize = 11.sp, fontFamily = FontFamily.Monospace,
            color = colors.muted, modifier = Modifier.padding(top = 20.dp))
    }
}
