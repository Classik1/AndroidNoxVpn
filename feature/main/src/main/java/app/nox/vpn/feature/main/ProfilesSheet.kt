package app.nox.vpn.feature.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nox.vpn.uikit.*
import app.nox.vpn.domain.ProfileSource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfilesSheet(
    state: NoxUiState,
    onDismiss: () -> Unit,
    onImport: () -> Unit,
    onSelect: (String) -> Unit,
    onDelete: (String) -> Unit,
    pendingSelectionId: String? = null,
    closing: Boolean = false,
) {
    val colors = LocalNoxColors.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var importingFromSheet by remember { mutableStateOf(false) }
    val finishing = closing || importingFromSheet
    LaunchedEffect(closing) {
        if (closing) { sheet.hide(); onDismiss() }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.background, tonalElevation = 0.dp,
        sheetState = sheet,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).selectableGroup().padding(horizontal = 24.dp)) {
            NoxScreenHeading(stringResource(R.string.design_route), stringResource(R.string.profiles_title))
            Text(stringResource(if (state.busy) R.string.profiles_locked else R.string.profiles_local),
                color = colors.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp, bottom = 20.dp))
            if (state.profiles.isEmpty()) Text(stringResource(R.string.profiles_empty), color = colors.muted,
                modifier = Modifier.padding(vertical = 20.dp))
            state.profiles.forEach { profile ->
                key(profile.id) {
                val queued = pendingSelectionId == profile.id
                val selected = if (pendingSelectionId != null) queued else profile.id == state.selectedId
                Surface(shape = RoundedCornerShape(24.dp), color = colors.surface,
                    border = BorderStroke(1.dp, if (selected) colors.accent else colors.line),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                    Row(Modifier.selectable(selected = selected, enabled = !finishing && !state.busy && !state.selecting && pendingSelectionId == null,
                        role = Role.RadioButton, onClick = { onSelect(profile.id) })
                        .padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).background(if (selected) colors.accent else colors.soft,
                            RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                            if (queued) CircularProgressIndicator(Modifier.size(20.dp), color = colors.onAccent, strokeWidth = 2.dp)
                            else Icon(if (selected) Icons.Rounded.Check else Icons.Rounded.Dns,
                                null, tint = if (selected) colors.onAccent else colors.muted,
                                modifier = Modifier.size(20.dp))
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(profile.displayName(), fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (profile.source == ProfileSource.Api) stringResource(R.string.directory_source_api)
                                else profile.protocol, fontSize = 10.sp, color = colors.muted,
                                modifier = Modifier.padding(top = 5.dp))
                        }
                        if (profile.source == ProfileSource.Clipboard) IconButton(
                            onClick = { onDelete(profile.id) }, enabled = !finishing && !state.busy) {
                            Icon(Icons.Rounded.DeleteOutline,
                                stringResource(R.string.profile_delete_description, profile.displayName()),
                                tint = colors.muted, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                }
            }
            Button(onClick = {
                if (!importingFromSheet) {
                    importingFromSheet = true
                    scope.launch { sheet.hide(); onImport() }
                }
            }, enabled = !finishing && !state.busy && !state.importing && !state.loading,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp).heightIn(min = 56.dp)) {
                Text(stringResource(R.string.import_clipboard))
            }
            Spacer(Modifier.navigationBarsPadding().height(12.dp))
        }
    }
}
