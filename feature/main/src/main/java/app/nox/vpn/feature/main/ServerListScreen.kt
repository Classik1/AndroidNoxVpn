package app.nox.vpn.feature.main

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nox.vpn.uikit.*

@Composable
fun ServerListScreen(
    state: NoxUiState,
    onSelect: (String) -> Unit,
    onRefresh: () -> Unit,
    onProfile: () -> Unit,
    pendingSelectionId: String? = null,
) {
    val colors = LocalNoxColors.current
    var query by rememberSaveable { mutableStateOf("") }
    val defaultName = stringResource(R.string.profile_default)
    val needle = query.trim()
    val visible = remember(state.remoteServers, needle, defaultName) {
        if (needle.isEmpty()) state.remoteServers else state.remoteServers.filter {
            "${it.name.ifBlank { defaultName }} ${it.countryCode} ${it.location} ${it.protocol}".contains(needle, ignoreCase = true)
        }
    }
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.nav_servers), fontSize = 34.sp, fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-1.5).sp)
                TextButton(onClick = onProfile, contentPadding = PaddingValues(0.dp)) {
                    Text(stringResource(R.string.directory_account_name, state.directory.nickname.orEmpty()),
                        color = colors.muted, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                    Icon(Icons.Rounded.NorthEast, null, Modifier.padding(start = 7.dp).size(13.dp), tint = colors.muted)
                }
            }
            Text(state.remoteServers.size.toString().padStart(2, '0'), fontSize = 64.sp,
                fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Light,
                letterSpacing = (-5).sp, color = colors.muted.copy(alpha = .6f))
        }
        if (state.remoteServers.isNotEmpty()) TextField(
            value = query, onValueChange = { query = it.take(80) }, singleLine = true,
            placeholder = { Text(stringResource(R.string.design_search_servers), fontSize = 12.sp) },
            leadingIcon = { Icon(Icons.Rounded.Search, null, Modifier.size(19.dp)) },
            trailingIcon = if (query.isNotEmpty()) ({ IconButton(onClick = { query = "" }) {
                Icon(Icons.Rounded.Close, stringResource(R.string.action_close), Modifier.size(18.dp))
            } }) else null,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = colors.text, unfocusedIndicatorColor = colors.line),
            shape = RoundedCornerShape(0.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        if (state.directory.loading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
        }
        state.directory.problem?.let {
            Text(it.text(), color = MaterialTheme.colorScheme.error, fontSize = 12.sp,
                lineHeight = 18.sp, modifier = Modifier.padding(bottom = 12.dp))
            if (state.remoteServers.isNotEmpty()) Text(stringResource(R.string.directory_cached),
                color = colors.muted, fontSize = 11.sp, modifier = Modifier.padding(bottom = 14.dp))
        }
        if (state.busy) Text(stringResource(R.string.directory_locked), color = colors.muted,
            fontSize = 12.sp, modifier = Modifier.padding(bottom = 12.dp))
        Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.section_connection).uppercase(), fontFamily = FontFamily.Monospace,
                fontSize = 9.sp, letterSpacing = 1.sp, color = colors.muted, modifier = Modifier.weight(1f))
            IconButton(onClick = onRefresh, enabled = !state.busy && !state.directory.loading,
                modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.Refresh, stringResource(R.string.directory_refresh), Modifier.size(21.dp))
            }
        }
        if (state.remoteServers.isEmpty() && !state.directory.loading) {
            Surface(shape = RoundedCornerShape(12.dp), color = colors.surface) {
                Column(Modifier.fillMaxWidth().padding(24.dp)) {
                    Icon(Icons.Rounded.Dns, null, tint = colors.accent, modifier = Modifier.size(32.dp))
                    Text(stringResource(R.string.directory_empty), fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(top = 16.dp))
                    Text(stringResource(R.string.directory_empty_hint), color = colors.muted, fontSize = 12.sp,
                        lineHeight = 18.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
        if (visible.isEmpty() && state.remoteServers.isNotEmpty()) Text(
            stringResource(R.string.design_no_search_results), color = colors.muted, fontSize = 13.sp,
            modifier = Modifier.padding(vertical = 20.dp))
        visible.forEachIndexed { index, server ->
            key(server.id) {
            val queued = pendingSelectionId == server.id
            val selected = if (pendingSelectionId != null) queued else state.selectedId == server.id
            val emphasized = selected
            val border by animateColorAsState(if (selected) colors.accent else colors.line, label = "server-selection")
            val container by animateColorAsState(if (selected) colors.text else colors.surface, tween(180), label = "server-fill")
            val ink by animateColorAsState(if (selected) colors.background else colors.text, tween(180), label = "server-ink")
            val countrySize by animateFloatAsState(if (selected) 46f else 25f, tween(220), label = "country-size")
            val countryWidth by animateDpAsState(if (selected) 78.dp else 55.dp, tween(220), label = "country-width")
            val corner by animateDpAsState(if (selected) 28.dp else 12.dp, tween(220), label = "server-corner")
            NoxActionCard(onClick = { onSelect(server.id) },
                enabled = !state.busy && !state.selecting && pendingSelectionId == null,
                shape = CutCornerShape(topEnd = corner, bottomStart = 12.dp),
                containerColor = container,
                border = BorderStroke(1.dp, if (selected) colors.text else border),
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).animateContentSize(tween(220))
                    .semantics { this.selected = emphasized }) {
                val secondary = ink.copy(alpha = .62f)
                Box {
                if (selected) Canvas(Modifier.matchParentSize()) {
                    repeat(16) { i ->
                        val x = size.width * .68f + i * 7.dp.toPx()
                        drawLine(ink.copy(alpha = .07f), Offset(x, 0f),
                            Offset(x - size.height * .6f, size.height), .8.dp.toPx())
                    }
                }
                Column {
                if (selected) Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 30.dp, top = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(if (queued) R.string.selection_pending else R.string.design_selected), color = secondary,
                        fontFamily = FontFamily.Monospace, fontSize = 8.sp, letterSpacing = 1.sp)
                    if (queued) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 1.5.dp, color = ink)
                    else Icon(Icons.Rounded.Check, null, Modifier.size(14.dp), tint = ink)
                }
                Row(Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(server.countryCode.ifBlank { "—" },
                        color = ink, fontFamily = FontFamily.Monospace,
                        fontSize = countrySize.sp, lineHeight = 48.sp,
                        letterSpacing = (-2).sp, modifier = Modifier.widthIn(min = countryWidth))
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(server.displayName(), fontSize = 17.sp, fontWeight = FontWeight.Bold,
                            color = ink,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (server.location.isBlank()) server.protocol else stringResource(
                            R.string.directory_server_details, server.location, server.protocol),
                            color = secondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 5.dp))
                    }
                    if (!selected) Icon(Icons.Rounded.NorthEast,
                        null, tint = colors.muted, modifier = Modifier.padding(start = 8.dp).size(18.dp))
                }
                if (selected) {
                    HorizontalDivider(color = ink.copy(alpha = .2f),
                        modifier = Modifier.padding(horizontal = 18.dp))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(server.location.ifBlank { server.name }, color = secondary, fontSize = 8.sp,
                            fontFamily = FontFamily.Monospace, letterSpacing = 1.sp)
                        Text(server.protocol, color = secondary, fontSize = 8.sp,
                            fontFamily = FontFamily.Monospace)
                    }
                }
                }
                }
            }
            }
        }
    }
}
