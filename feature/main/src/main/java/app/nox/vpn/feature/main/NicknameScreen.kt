package app.nox.vpn.feature.main

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nox.vpn.uikit.*

@Composable
fun NicknameScreen(
    state: NoxUiState,
    onSubmit: (String, String) -> Unit,
    onUseLocal: () -> Unit,
    onLogout: () -> Unit,
) {
    val colors = LocalNoxColors.current
    val remote = state.directory
    var nickname by rememberSaveable(remote.nickname) { mutableStateOf(remote.nickname.orEmpty()) }
    var endpoint by rememberSaveable(remote.endpoint) { mutableStateOf(remote.endpoint) }
    var editEndpoint by rememberSaveable { mutableStateOf(remote.endpoint.isBlank()) }
    var forget by rememberSaveable { mutableStateOf(false) }
    val enabled = !state.loading && !remote.loading && !state.busy
    val submit = { if (enabled && nickname.isNotBlank()) onSubmit(endpoint.trim(), nickname) }

    Column {
        Text(stringResource(R.string.directory_profile_title), fontSize = 34.sp,
            fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.5).sp)
        Text(stringResource(R.string.directory_intro), fontSize = 14.sp, lineHeight = 21.sp,
            color = colors.muted, modifier = Modifier.padding(top = 12.dp, bottom = 24.dp))
        Surface(color = colors.surface, shape = CutCornerShape(topEnd = 28.dp, bottomStart = 16.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.line)) {
            Column(Modifier.fillMaxWidth().padding(22.dp)) {
                Row(Modifier.fillMaxWidth().padding(bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.directory_profile_title), fontWeight = FontWeight.Bold, fontSize = 19.sp)
                        Text(stringResource(R.string.nox_profile_pass), fontFamily = FontFamily.Monospace,
                            color = colors.muted, letterSpacing = 1.sp, fontSize = 8.sp,
                            modifier = Modifier.padding(top = 6.dp))
                    }
                    NoxSlashes(Modifier.size(44.dp))
                }
                HorizontalDivider(color = colors.line, modifier = Modifier.padding(bottom = 18.dp))
                OutlinedTextField(
                    value = nickname, onValueChange = { nickname = it.take(32) }, enabled = enabled,
                    label = { Text(stringResource(R.string.directory_nickname)) },
                    prefix = { Text(stringResource(R.string.directory_prefix)) },
                    singleLine = true, shape = RoundedCornerShape(4.dp), modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None,
                        keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                )
                Text(stringResource(R.string.directory_nickname_hint), color = colors.muted,
                    fontSize = 11.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 9.dp))
                if (editEndpoint || endpoint.isBlank()) {
                    OutlinedTextField(value = endpoint, onValueChange = { endpoint = it.take(512) },
                        enabled = enabled, label = { Text(stringResource(R.string.directory_endpoint)) },
                        placeholder = { Text(stringResource(R.string.directory_endpoint_hint)) },
                        singleLine = true, shape = RoundedCornerShape(4.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp))
                } else {
                    TextButton(onClick = { editEndpoint = true }, enabled = enabled,
                        contentPadding = PaddingValues(start = 0.dp, top = 12.dp, bottom = 12.dp, end = 0.dp)) {
                        Text(stringResource(R.string.directory_endpoint_change), fontSize = 12.sp)
                    }
                }
                Button(onClick = submit, enabled = enabled && nickname.isNotBlank(),
                    shape = CutCornerShape(topEnd = 14.dp, bottomStart = 14.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 54.dp)) {
                    if (remote.loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text(stringResource(R.string.directory_open), fontSize = 15.sp)
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(19.dp))
                }
            }
        }
        if (state.busy) Text(stringResource(R.string.directory_locked), color = colors.muted,
            fontSize = 12.sp, modifier = Modifier.padding(top = 14.dp))
        remote.problem?.let {
            Text(it.text(), color = MaterialTheme.colorScheme.error, fontSize = 13.sp,
                lineHeight = 19.sp, modifier = Modifier.padding(top = 16.dp))
        }
        Surface(color = colors.soft.copy(alpha = .7f), shape = RoundedCornerShape(4.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 18.dp)) {
            Text(stringResource(R.string.directory_privacy), color = colors.muted, fontSize = 11.sp,
                lineHeight = 18.sp, modifier = Modifier.padding(16.dp))
        }
        if (remote.nickname == null) {
            TextButton(onClick = onUseLocal, enabled = enabled,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Text(stringResource(R.string.directory_local), fontSize = 13.sp)
            }
        } else {
            TextButton(onClick = { forget = true }, enabled = enabled,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Text(stringResource(R.string.directory_forget), fontSize = 13.sp)
            }
        }
    }
    if (forget) AlertDialog(onDismissRequest = { forget = false },
        title = { Text(stringResource(R.string.directory_forget_title)) },
        text = { Text(stringResource(R.string.directory_forget_body)) },
        dismissButton = { TextButton(onClick = { forget = false }) { Text(stringResource(R.string.action_cancel)) } },
        confirmButton = { TextButton(onClick = { forget = false; onLogout() }) { Text(stringResource(R.string.action_delete)) } })
}
