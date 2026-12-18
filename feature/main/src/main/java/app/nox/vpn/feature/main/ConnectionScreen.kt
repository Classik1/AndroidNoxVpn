package app.nox.vpn.feature.main

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.platform.LocalDensity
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
    preparing: Boolean = false,
) {
    val colors = LocalNoxColors.current
    val phase = state.connection.phase
    val connected = phase == VpnPhase.Connected
    val connecting = phase == VpnPhase.Connecting
    val currentCore = coreLabel(state.connection.core ?: state.selected?.cores?.firstOrNull() ?: VpnCore.Xray)
    val title = if (preparing) R.string.connection_preparing else when (phase) {
        VpnPhase.Idle -> R.string.status_idle
        VpnPhase.Connecting -> R.string.status_connecting
        VpnPhase.Connected -> R.string.status_connected
        VpnPhase.Stopping -> R.string.status_stopping
        VpnPhase.Error -> R.string.status_error
    }
    val density = LocalDensity.current
    val titleHeight = with(density) { 32.sp.toDp() } * if (density.fontScale > 1.2f) 2 else 1
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(bottom = 16.dp).heightIn(min = titleHeight), verticalAlignment = Alignment.CenterVertically) {
            AnimatedContent(title, label = "connection-title", modifier = Modifier.weight(1f),
                transitionSpec = { fadeIn(tween(180)).togetherWith(fadeOut(tween(100))) },
                contentAlignment = Alignment.CenterStart) { text ->
            Text(stringResource(text), fontSize = 27.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                letterSpacing = (-1).sp, color = colors.text)
            }
            Box(Modifier.padding(start = 12.dp).size(9.dp).background(
                if (connected) colors.positive else if (phase == VpnPhase.Error) MaterialTheme.colorScheme.error
                else colors.muted.copy(alpha = .5f), RoundedCornerShape(2.dp)))
        }
        ConnectionTrace(if (preparing) VpnPhase.Connecting else phase, currentCore, state.selected?.countryCode?.takeIf(String::isNotBlank)
            ?: stringResource(R.string.trace_server))
        Spacer(Modifier.height(5.dp))
        NoxConnectControl(
             state = when (if (preparing) VpnPhase.Connecting else phase) {
                VpnPhase.Connecting -> ConnectControlState.Connecting
                VpnPhase.Connected -> ConnectControlState.Connected
                VpnPhase.Stopping -> ConnectControlState.Stopping
                else -> ConnectControlState.Idle
            },
             label = stringResource(when {
                 preparing -> R.string.control_cancel
                phase == VpnPhase.Stopping -> R.string.control_stopping
                connecting -> R.string.control_cancel
                connected -> R.string.control_disconnect
                state.selected == null -> R.string.control_add
                else -> R.string.control_connect
            }),
            enabled = !state.loading && !state.importing && !state.selecting && phase != VpnPhase.Stopping,
            onClick = {
                when {
                     connected || connecting || preparing -> onDisconnect()
                    state.selected == null -> onImport()
                    else -> onConnect()
                }
            },
        )
        NoxSectionLabel(stringResource(R.string.nav_servers),
            state.directory.nickname?.let { stringResource(R.string.directory_account_name, it) })
        ServerCard(state, onClick = {
            when {
                state.selected?.source == ProfileSource.Api -> onServers()
                state.selected == null && !state.busy -> onImport()
                else -> onProfiles()
            }
        })
        val timer = stringResource(R.string.session_timer, elapsedSeconds / 3600, elapsedSeconds / 60 % 60, elapsedSeconds % 60)
        FlowRow(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            itemVerticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.widthIn(min = 170.dp)) {
                Text(stringResource(R.string.design_session), color = colors.muted,
                    fontSize = 8.sp, fontFamily = FontFamily.Monospace, letterSpacing = 1.sp)
                Text(if (connected) timer else stringResource(R.string.design_session_empty),
                    fontSize = 26.sp, lineHeight = 34.sp, fontFamily = FontFamily.Monospace,
                    letterSpacing = (-1).sp, color = if (connected) colors.text else colors.muted,
                    maxLines = 1, softWrap = false,
                    modifier = Modifier.padding(top = 5.dp))
            }
            Column(Modifier.widthIn(min = 72.dp)) {
                Text(stringResource(R.string.design_core_index), color = colors.muted, fontSize = 8.sp,
                    fontFamily = FontFamily.Monospace, letterSpacing = .7.sp)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 7.dp)) {
                    Box(Modifier.size(5.dp).background(if (connected) colors.positive else colors.muted, CircleShape))
                    Text(currentCore, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 7.dp))
                }
            }
        }
        val detail = when (phase) {
            VpnPhase.Connecting -> stringResource(
                if (state.connection.attemptedCores.size > 1) R.string.connection_fallback else R.string.connection_checking, currentCore)
            VpnPhase.Stopping -> stringResource(R.string.connection_stopping)
            VpnPhase.Error -> stringResource(R.string.connection_retry)
            else -> null
        }
        AnimatedContent(detail, label = "connection-detail", transitionSpec = {
            fadeIn(tween(180)).togetherWith(fadeOut(tween(90)))
                .using(SizeTransform(clip = false, sizeAnimationSpec = { _, _ -> tween(220) }))
        }) { text ->
        if (text != null) {
        Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.Start, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(4.dp).background(colors.muted, CircleShape))
            Text(text, color = colors.muted, fontSize = 12.sp, lineHeight = 18.sp,
                 modifier = Modifier.padding(start = 8.dp))
        }
        }
        }
        val errorText = if (phase == VpnPhase.Error) stringResource(when (state.connection.error) {
                 ConnectionError.CoreStopped -> R.string.error_core_stopped
                 ConnectionError.InvalidConfig -> R.string.error_invalid_config
                 else -> if (state.connection.attemptedCores.size > 1) R.string.error_unreachable else R.string.error_single_core
            }) else null
        AnimatedContent(errorText, label = "connection-error", transitionSpec = {
            fadeIn(tween(180)).togetherWith(fadeOut(tween(90)))
                .using(SizeTransform(clip = false, sizeAnimationSpec = { _, _ -> tween(220) }))
        }) { text ->
            if (text != null) Text(text, color = MaterialTheme.colorScheme.error, fontSize = 12.sp,
                modifier = Modifier.padding(top = 12.dp))
        }
        TextButton(onClick = onImport, enabled = !state.busy && !state.loading && !state.importing,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 14.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Icon(Icons.Rounded.ContentPaste, null, Modifier.size(17.dp))
            Spacer(Modifier.width(9.dp))
            Text(stringResource(if (state.importing) R.string.import_loading else R.string.import_clipboard),
                 fontSize = 12.sp, fontWeight = FontWeight.Medium)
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
        shape = CutCornerShape(topEnd = 16.dp, bottomStart = 16.dp),
        border = BorderStroke(1.dp, colors.line), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).background(colors.text, RoundedCornerShape(4.dp)), contentAlignment = Alignment.Center) {
                if (!state.selected?.countryCode.isNullOrBlank()) Text(state.selected?.countryCode.orEmpty(),
                    color = colors.background, fontFamily = FontFamily.Monospace, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                else Icon(Icons.Rounded.Dns, null, Modifier.size(24.dp), tint = colors.background)
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(state.selected?.displayName() ?: stringResource(R.string.profile_none),
                    fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(state.selected?.let { listOf(it.location, it.protocol).filter(String::isNotBlank).joinToString(" / ") }
                    ?: stringResource(R.string.profile_import_hint),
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
    Surface(shape = RoundedCornerShape(6.dp), color = colors.surface,
        border = BorderStroke(1.dp, colors.line), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            candidates.forEachIndexed { index, core ->
                val active = state.connection.core == core
                val working = active && state.connection.phase == VpnPhase.Connected
                val pending = active && state.connection.phase == VpnPhase.Connecting
                val failed = core in state.connection.attemptedCores && (!active || state.connection.phase == VpnPhase.Error)
                Surface(color = if (working || pending) colors.soft else colors.surface,
                    modifier = Modifier.weight(1f)) {
                    Column(Modifier.padding(18.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.design_core_engine, index + 1), color = colors.muted,
                                fontFamily = FontFamily.Monospace, fontSize = 8.sp, letterSpacing = .5.sp)
                            Spacer(Modifier.weight(1f))
                            if (pending) CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp)
                            else Icon(if (working) Icons.Rounded.CheckCircle else if (failed) Icons.Rounded.Close else Icons.Rounded.Remove,
                                null, tint = if (working) colors.positive else colors.muted, modifier = Modifier.size(13.dp))
                        }
                         Text(coreLabel(core), fontSize = 21.sp, fontWeight = FontWeight.Bold,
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
