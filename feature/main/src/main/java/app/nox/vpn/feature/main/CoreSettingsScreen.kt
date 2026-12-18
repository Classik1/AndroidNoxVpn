package app.nox.vpn.feature.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nox.vpn.domain.*
import app.nox.vpn.uikit.*

private enum class CoreChoice { Timeout, Mtu, Dns, Concurrency, Xudp, Udp443, Protocol, Connections, Stack }
private data class CoreOption(val label: String, val selected: Boolean, val select: () -> Unit)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoreSettingsScreen(
    settings: CoreSettings,
    onChange: (CoreSettings) -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit,
    connected: Boolean = false,
) {
    val colors = LocalNoxColors.current
    var choice by rememberSaveable { mutableStateOf<CoreChoice?>(null) }
    var reset by rememberSaveable { mutableStateOf(false) }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back))
            }
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text(stringResource(R.string.design_core_index), fontFamily = FontFamily.Monospace,
                    color = colors.muted, fontSize = 8.sp, letterSpacing = 1.5.sp)
                Text(stringResource(R.string.core_settings_title), fontSize = 25.sp,
                    lineHeight = 31.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.7).sp,
                    modifier = Modifier.padding(top = 5.dp))
            }
        }
        Text(stringResource(if (connected) R.string.core_settings_active else R.string.core_settings_next),
            color = colors.muted, fontSize = 12.sp, lineHeight = 18.sp,
            modifier = Modifier.padding(vertical = 12.dp))
        NoxSectionLabel(stringResource(R.string.core_settings_common))
        SettingsGroup {
            ToggleRow(stringResource(R.string.setting_fallback), settings.automaticFallback,
                stringResource(R.string.setting_fallback_hint)) {
                onChange(settings.copy(automaticFallback = it))
            }
            SettingDivider()
            ChoiceRow(stringResource(R.string.setting_timeout),
                stringResource(R.string.setting_seconds, settings.attemptTimeoutSeconds)) { choice = CoreChoice.Timeout }
            SettingDivider()
            ChoiceRow(stringResource(R.string.setting_mtu), settings.mtu.toString()) { choice = CoreChoice.Mtu }
            SettingDivider()
            ChoiceRow(stringResource(R.string.setting_dns), dnsLabel(settings.dns)) { choice = CoreChoice.Dns }
        }
        NoxSectionLabel(stringResource(R.string.core_xray))
        SettingsGroup {
            ToggleRow(stringResource(R.string.setting_mux), settings.xray.muxEnabled,
                stringResource(R.string.setting_mux_hint)) {
                onChange(settings.copy(xray = settings.xray.copy(muxEnabled = it)))
            }
            AnimatedVisibility(settings.xray.muxEnabled) {
                Column {
                    SettingDivider()
                    ChoiceRow(stringResource(R.string.setting_xray_concurrency), settings.xray.concurrency.toString()) {
                        choice = CoreChoice.Concurrency
                    }
                }
            }
            SettingDivider()
            ChoiceRow(stringResource(R.string.setting_xudp), settings.xray.xudpConcurrency.toString()) { choice = CoreChoice.Xudp }
            Text(stringResource(R.string.setting_xudp_hint), color = colors.muted, fontSize = 11.sp,
                lineHeight = 16.sp, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
            SettingDivider()
            ChoiceRow(stringResource(R.string.setting_udp443), udpLabel(settings.xray.xudp443)) { choice = CoreChoice.Udp443 }
        }
        SafetyNote(stringResource(R.string.setting_xray_safety))
        NoxSectionLabel(stringResource(R.string.core_hiddify))
        SettingsGroup {
            ToggleRow(stringResource(R.string.setting_mux), settings.hiddify.muxEnabled,
                stringResource(R.string.setting_mux_hint)) {
                onChange(settings.copy(hiddify = settings.hiddify.copy(muxEnabled = it)))
            }
            AnimatedVisibility(settings.hiddify.muxEnabled) {
                Column {
                    SettingDivider()
                    ChoiceRow(stringResource(R.string.setting_multiplex_protocol), muxLabel(settings.hiddify.protocol)) {
                        choice = CoreChoice.Protocol
                    }
                    SettingDivider()
                    ChoiceRow(stringResource(R.string.setting_max_connections), settings.hiddify.maxConnections.toString()) {
                        choice = CoreChoice.Connections
                    }
                    SettingDivider()
                    ToggleRow(stringResource(R.string.setting_padding), settings.hiddify.padding,
                        stringResource(R.string.setting_padding_hint)) {
                        onChange(settings.copy(hiddify = settings.hiddify.copy(padding = it)))
                    }
                }
            }
            SettingDivider()
            ChoiceRow(stringResource(R.string.setting_tun_stack), stackLabel(settings.hiddify.tunStack)) {
                choice = CoreChoice.Stack
            }
        }
        SafetyNote(stringResource(R.string.setting_hiddify_safety))
        SafetyNote(stringResource(R.string.core_settings_json))
        TextButton(onClick = { reset = true }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
            Text(stringResource(R.string.action_reset))
        }
    }

    choice?.let { active ->
        val options: List<CoreOption> = when (active) {
            CoreChoice.Timeout -> CoreSettings.timeoutOptions.map { value ->
                CoreOption(stringResource(R.string.setting_seconds, value), settings.attemptTimeoutSeconds == value) {
                    onChange(settings.copy(attemptTimeoutSeconds = value))
                }
            }
            CoreChoice.Mtu -> CoreSettings.mtuOptions.map { value ->
                CoreOption(value.toString(), settings.mtu == value) { onChange(settings.copy(mtu = value)) }
            }
            CoreChoice.Dns -> TunnelDns.entries.map { value ->
                CoreOption(dnsLabel(value), settings.dns == value) { onChange(settings.copy(dns = value)) }
            }
            CoreChoice.Concurrency -> CoreSettings.concurrencyOptions.map { value ->
                CoreOption(value.toString(), settings.xray.concurrency == value) {
                    onChange(settings.copy(xray = settings.xray.copy(concurrency = value)))
                }
            }
            CoreChoice.Xudp -> CoreSettings.xudpOptions.map { value ->
                CoreOption(value.toString(), settings.xray.xudpConcurrency == value) {
                    onChange(settings.copy(xray = settings.xray.copy(xudpConcurrency = value)))
                }
            }
            CoreChoice.Udp443 -> Xudp443.entries.map { value ->
                CoreOption(udpLabel(value), settings.xray.xudp443 == value) {
                    onChange(settings.copy(xray = settings.xray.copy(xudp443 = value)))
                }
            }
            CoreChoice.Protocol -> MultiplexProtocol.entries.map { value ->
                CoreOption(muxLabel(value), settings.hiddify.protocol == value) {
                    onChange(settings.copy(hiddify = settings.hiddify.copy(protocol = value)))
                }
            }
            CoreChoice.Connections -> CoreSettings.connectionOptions.map { value ->
                CoreOption(value.toString(), settings.hiddify.maxConnections == value) {
                    onChange(settings.copy(hiddify = settings.hiddify.copy(maxConnections = value)))
                }
            }
            CoreChoice.Stack -> TunStack.entries.map { value ->
                CoreOption(stackLabel(value), settings.hiddify.tunStack == value) {
                    onChange(settings.copy(hiddify = settings.hiddify.copy(tunStack = value)))
                }
            }
        }
        val title = stringResource(when (active) {
            CoreChoice.Timeout -> R.string.setting_timeout
            CoreChoice.Mtu -> R.string.setting_mtu
            CoreChoice.Dns -> R.string.setting_dns
            CoreChoice.Concurrency -> R.string.setting_xray_concurrency
            CoreChoice.Xudp -> R.string.setting_xudp
            CoreChoice.Udp443 -> R.string.setting_udp443
            CoreChoice.Protocol -> R.string.setting_multiplex_protocol
            CoreChoice.Connections -> R.string.setting_max_connections
            CoreChoice.Stack -> R.string.setting_tun_stack
        })
        ModalBottomSheet(onDismissRequest = { choice = null }, containerColor = colors.background,
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).selectableGroup()
                .padding(bottom = 24.dp).navigationBarsPadding()) {
                Text(title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp))
                options.forEach { option ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(option.selected, role = Role.RadioButton,
                        onClick = { option.select(); choice = null }).padding(horizontal = 24.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = option.selected, onClick = null)
                        Text(option.label, modifier = Modifier.padding(start = 12.dp), fontSize = 16.sp)
                    }
                }
            }
        }
    }
    if (reset) AlertDialog(onDismissRequest = { reset = false },
        title = { Text(stringResource(R.string.reset_core_title)) },
        text = { Text(stringResource(R.string.reset_core_body)) },
        dismissButton = { TextButton(onClick = { reset = false }) { Text(stringResource(R.string.action_cancel)) } },
        confirmButton = { TextButton(onClick = { onReset(); reset = false }) { Text(stringResource(R.string.action_reset_short)) } })
}

@Composable
private fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Surface(color = LocalNoxColors.current.surface, shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, LocalNoxColors.current.line)) {
        Column(Modifier.fillMaxWidth().animateContentSize(), content = content)
    }
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, description: String, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange)
        .padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(description, color = LocalNoxColors.current.muted, fontSize = 11.sp,
                lineHeight = 16.sp, modifier = Modifier.padding(top = 5.dp))
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun ChoiceRow(title: String, value: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(end = 12.dp))
        Text(value, color = LocalNoxColors.current.muted, fontSize = 12.sp, modifier = Modifier.widthIn(max = 145.dp))
        Icon(Icons.Rounded.ChevronRight, null, tint = LocalNoxColors.current.muted,
            modifier = Modifier.padding(start = 8.dp).size(16.dp))
    }
}

@Composable
private fun SettingDivider() = HorizontalDivider(color = LocalNoxColors.current.line, thickness = .5.dp,
    modifier = Modifier.padding(horizontal = 18.dp))

@Composable
private fun SafetyNote(text: String) {
    Text(text, color = LocalNoxColors.current.muted, fontSize = 11.sp, lineHeight = 17.sp,
        modifier = Modifier.padding(top = 12.dp, start = 2.dp, end = 2.dp))
}

@Composable
private fun dnsLabel(value: TunnelDns) = stringResource(when (value) {
    TunnelDns.Google -> R.string.dns_google
    TunnelDns.Cloudflare -> R.string.dns_cloudflare
    TunnelDns.Quad9 -> R.string.dns_quad9
})
@Composable
private fun udpLabel(value: Xudp443) = stringResource(when (value) {
    Xudp443.Reject -> R.string.udp443_reject
    Xudp443.Allow -> R.string.udp443_allow
    Xudp443.Skip -> R.string.udp443_skip
})
@Composable
private fun muxLabel(value: MultiplexProtocol) = stringResource(when (value) {
    MultiplexProtocol.H2mux -> R.string.multiplex_h2mux
    MultiplexProtocol.Smux -> R.string.multiplex_smux
    MultiplexProtocol.Yamux -> R.string.multiplex_yamux
})
@Composable
private fun stackLabel(value: TunStack) = stringResource(when (value) {
    TunStack.Mixed -> R.string.tun_mixed
    TunStack.System -> R.string.tun_system
    TunStack.Gvisor -> R.string.tun_gvisor
})
