package app.nox.vpn.feature.main

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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
) {
    val colors = LocalNoxColors.current
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.nav_servers), fontSize = 30.sp,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), letterSpacing = (-.8).sp)
            IconButton(onClick = onRefresh, enabled = !state.busy && !state.directory.loading) {
                Icon(Icons.Rounded.Refresh, stringResource(R.string.directory_refresh))
            }
        }
        if (state.directory.displayName.isNotBlank()) Text(state.directory.displayName,
            fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 8.dp))
        TextButton(onClick = onProfile, contentPadding = PaddingValues(0.dp)) {
            Text(stringResource(R.string.directory_account_name, state.directory.nickname.orEmpty()))
            Icon(Icons.Rounded.ChevronRight, null, Modifier.size(17.dp))
        }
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
        NoxSectionLabel(stringResource(R.string.directory_server_count, state.remoteServers.size))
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
        state.remoteServers.forEach { server ->
            val selected = state.selectedId == server.id
            NoxActionCard(onClick = { onSelect(server.id) },
                enabled = !state.busy && !state.selecting,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (selected) colors.accent else colors.line),
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).background(colors.soft, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center) {
                        if (server.countryCode.isNotBlank()) Text(server.countryCode,
                            fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        else Icon(Icons.Rounded.Public, null, tint = colors.muted, modifier = Modifier.size(20.dp))
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
                        Text(server.displayName(), fontSize = 15.sp, fontWeight = FontWeight.Medium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (server.location.isBlank()) server.protocol else stringResource(
                            R.string.directory_server_details, server.location, server.protocol),
                            color = colors.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 5.dp))
                    }
                    Icon(if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.ChevronRight,
                        null, tint = if (selected) colors.accent else colors.muted, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}
