package app.nox.vpn.feature.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nox.vpn.domain.*
import app.nox.vpn.uikit.*

@Composable
fun ConnectionScreen(
    state: NoxUiState,
    elapsedSeconds: Long,
    onImport: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onProfiles: () -> Unit,
    modifier: Modifier = Modifier,
    onServers: () -> Unit = {},
) {
    val colors = LocalNoxColors.current
    val phase = state.connection.phase
    val connected = phase == VpnPhase.Connected
    val connecting = phase == VpnPhase.Connecting
    val currentCore = coreLabel(state.connection.core ?: state.selected?.cores?.firstOrNull() ?: VpnCore.Xray)
    Column(modifier) {
        if (state.directory.nickname != null) {
            Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.directory_account_name, state.directory.nickname.orEmpty()),
                    color = colors.muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = onServers, contentPadding = PaddingValues(0.dp)) {
                    Text(stringResource(R.string.directory_server_count, state.remoteServers.size), fontSize = 12.sp)
                    Icon(Icons.Rounded.ChevronRight, null, Modifier.size(16.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            AnimatedContent(phase, label = "connection-title", modifier = Modifier.weight(1f)) { status ->
                Text(stringResource(when (status) {
                    VpnPhase.Idle -> R.string.status_idle
                    VpnPhase.Connecting -> R.string.status_connecting
                    VpnPhase.Connected -> R.string.status_connected
                    VpnPhase.Stopping -> R.string.status_stopping
                    VpnPhase.Error -> R.string.status_error
                }), fontSize = 29.sp, lineHeight = 35.sp, fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-.7).sp, maxLines = 2)
            }
            Surface(shape = CutCornerShape(topEnd = 10.dp, bottomStart = 10.dp),
                color = colors.soft, modifier = Modifier.padding(top = 3.dp, start = 10.dp)) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(5.dp).background(if (connected) colors.positive else colors.muted, CircleShape))
                    Text(currentCore, fontSize = 11.sp, fontFamily = FontFamily.Monospace,
                        color = colors.muted,
                        modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        NoxConnectControl(
            state = when (phase) {
                VpnPhase.Connecting -> ConnectControlState.Connecting
                VpnPhase.Connected -> ConnectControlState.Connected
                VpnPhase.Stopping -> ConnectControlState.Stopping
                else -> ConnectControlState.Idle
            },
            label = stringResource(when {
                phase == VpnPhase.Stopping -> R.string.control_stopping
                connecting -> R.string.control_cancel
                connected -> R.string.control_disconnect
                state.selected == null -> R.string.control_add
                else -> R.string.control_connect
            }),
            enabled = !state.loading && !state.importing && !state.selecting && phase != VpnPhase.Stopping,
            onClick = {
                when {
                    connected || connecting -> onDisconnect()
                    state.selected == null -> onImport()
                    else -> onConnect()
                }
            },
        )
        val timer = stringResource(R.string.session_timer, elapsedSeconds / 3600, elapsedSeconds / 60 % 60, elapsedSeconds % 60)
        Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.Start, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(4.dp).background(if (connected) colors.positive else colors.muted, CircleShape))
            Text(when {
                connected -> stringResource(R.string.connection_duration, currentCore, timer)
                connecting -> stringResource(
                    if (state.connection.attemptedCores.size > 1) R.string.connection_fallback else R.string.connection_checking,
                    currentCore)
                phase == VpnPhase.Stopping -> stringResource(R.string.connection_stopping)
                phase == VpnPhase.Error -> stringResource(R.string.connection_retry)
                state.selected != null -> stringResource(R.string.connection_ready, state.selected?.protocol.orEmpty())
                else -> stringResource(R.string.profile_import_hint)
            }, color = colors.muted, fontSize = 12.sp, lineHeight = 18.sp,
                modifier = Modifier.padding(start = 8.dp))
        }
        if (phase == VpnPhase.Error) {
            Text(stringResource(when (state.connection.error) {
                ConnectionError.CoreStopped -> R.string.error_core_stopped
                ConnectionError.InvalidConfig -> R.string.error_invalid_config
                else -> if (state.connection.attemptedCores.size > 1) R.string.error_unreachable else R.string.error_single_core
            }), color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp))
        }
        NoxSectionLabel(stringResource(R.string.section_profile))
        ServerCard(state, onClick = {
            when {
                state.selected?.source == ProfileSource.Api -> onServers()
                state.selected == null && !state.busy -> onImport()
                else -> onProfiles()
            }
        })
        TextButton(onClick = onImport, enabled = !state.busy && !state.loading && !state.importing,
            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 12.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Icon(Icons.Rounded.ContentPaste, null, Modifier.size(17.dp))
            Spacer(Modifier.width(9.dp))
            Text(stringResource(if (state.importing) R.string.import_loading else R.string.import_clipboard),
                fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
        }
        CorePlan(state)
    }
}

@Composable
private fun ServerCard(state: NoxUiState, onClick: () -> Unit) {
    val colors = LocalNoxColors.current
    NoxActionCard(onClick = onClick, enabled = !state.loading && !state.importing,
        shape = CutCornerShape(topEnd = 22.dp, bottomStart = 22.dp),
        border = BorderStroke(1.dp, colors.line), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).background(colors.soft, RoundedCornerShape(4.dp)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Dns, null, tint = colors.text, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(state.selected?.displayName() ?: stringResource(R.string.profile_none),
                    fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(state.selected?.protocol ?: stringResource(R.string.profile_import_hint),
                    color = colors.muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(top = 4.dp))
            }
            Icon(Icons.Rounded.ChevronRight, stringResource(R.string.profile_open),
                tint = colors.muted, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun CorePlan(state: NoxUiState) {
    val colors = LocalNoxColors.current
    val compatible = state.selected?.cores ?: VpnCore.defaultOrder
    val candidates = if (state.coreSettings.automaticFallback) compatible else compatible.take(1)
    NoxSectionLabel(stringResource(R.string.section_core), stringResource(when {
        compatible.size == 1 -> R.string.core_format
        !state.coreSettings.automaticFallback -> R.string.core_no_fallback
        else -> R.string.core_auto
    }))
    Surface(shape = RoundedCornerShape(4.dp), color = colors.surface,
        border = BorderStroke(1.dp, colors.line), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            candidates.forEachIndexed { index, core ->
                val active = state.connection.core == core
                val working = active && state.connection.phase == VpnPhase.Connected
                val pending = active && state.connection.phase == VpnPhase.Connecting
                val failed = core in state.connection.attemptedCores && (!active || state.connection.phase == VpnPhase.Error)
                Surface(color = if (working || pending) colors.accent.copy(alpha = .1f) else colors.surface,
                    modifier = Modifier.weight(1f)) {
                    Column(Modifier.padding(14.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.core_priority, index + 1), color = colors.muted,
                                fontFamily = FontFamily.Monospace, fontSize = 9.sp)
                            Spacer(Modifier.weight(1f))
                            if (pending) CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp)
                            else Icon(if (working) Icons.Rounded.CheckCircle else if (failed) Icons.Rounded.Close else Icons.Rounded.Remove,
                                null, tint = if (working) colors.positive else colors.muted, modifier = Modifier.size(13.dp))
                        }
                        Text(coreLabel(core), fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 5.dp))
                        Text(stringResource(when {
                            working -> R.string.core_active
                            pending -> R.string.core_checking
                            failed -> R.string.core_failed
                            index == 0 -> R.string.core_primary
                            else -> R.string.core_fallback
                        }), color = if (working) colors.positive else colors.muted,
                            fontSize = 11.sp, lineHeight = 16.sp,
                            modifier = Modifier.padding(top = 4.dp))
                    }
                }
                if (index < candidates.lastIndex) Box(Modifier.width(1.dp).height(90.dp).background(colors.line))
            }
        }
    }
}
