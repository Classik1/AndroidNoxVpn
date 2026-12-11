package app.nox.vpn.feature.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nox.vpn.uikit.LocalNoxColors
import app.nox.vpn.domain.ProfileSource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfilesSheet(
    state: NoxUiState,
    onDismiss: () -> Unit,
    onImport: () -> Unit,
    onSelect: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    val colors = LocalNoxColors.current
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.background, tonalElevation = 0.dp) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Text(stringResource(R.string.profiles_title), fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold, letterSpacing = (-.6).sp)
            Text(stringResource(if (state.busy) R.string.profiles_locked else R.string.profiles_local),
                color = colors.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp, bottom = 20.dp))
            if (state.profiles.isEmpty()) Text(stringResource(R.string.profiles_empty), color = colors.muted,
                modifier = Modifier.padding(vertical = 20.dp))
            state.profiles.forEach { profile ->
                Surface(shape = RoundedCornerShape(18.dp), color = colors.surface,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    Row(Modifier.clickable(enabled = !state.busy) { onSelect(profile.id) }
                        .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (profile.id == state.selectedId) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            null, tint = if (profile.id == state.selectedId) colors.accent else colors.muted,
                            modifier = Modifier.size(22.dp))
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(profile.displayName(), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (profile.source == ProfileSource.Api) stringResource(R.string.directory_source_api)
                                else profile.protocol, fontSize = 11.sp, color = colors.muted)
                        }
                        if (profile.source == ProfileSource.Clipboard) IconButton(
                            onClick = { onDelete(profile.id) }, enabled = !state.busy) {
                            Icon(Icons.Rounded.DeleteOutline,
                                stringResource(R.string.profile_delete_description, profile.displayName()),
                                tint = colors.muted, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            Button(onClick = onImport, enabled = !state.busy && !state.importing && !state.loading,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp).height(52.dp)) {
                Text(stringResource(R.string.import_clipboard))
            }
            Spacer(Modifier.navigationBarsPadding().height(12.dp))
        }
    }
}
