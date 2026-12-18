package app.nox.vpn.feature.main

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import kotlinx.coroutines.launch
import app.nox.vpn.domain.AppTheme
import app.nox.vpn.domain.DirectoryState
import app.nox.vpn.uikit.*

@Composable
fun SettingsScreen(
    theme: AppTheme,
    onTheme: (AppTheme) -> Unit,
    onAbout: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenCores: () -> Unit = {},
    directory: DirectoryState = DirectoryState(),
    onOpenProfile: () -> Unit = {},
    onOpenTools: () -> Unit = {},
) {
    val colors = LocalNoxColors.current
    Column(modifier) {
        Text(stringResource(R.string.screen_settings), fontSize = 34.sp,
            fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.5).sp)
        NoxSectionLabel(stringResource(R.string.directory_section))
        NoxActionCard(onClick = onOpenProfile, shape = RoundedCornerShape(4.dp),
            border = BorderStroke(1.dp, colors.line), modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).background(colors.soft, RoundedCornerShape(3.dp)),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.AlternateEmail, null, tint = colors.text, modifier = Modifier.size(23.dp))
                }
                Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
                    Text(if (directory.nickname == null) stringResource(R.string.directory_connect_profile)
                        else directory.displayName.ifBlank { directory.nickname.orEmpty() }, fontSize = 15.sp)
                    if (directory.nickname != null) Text(stringResource(R.string.directory_account_name, directory.nickname.orEmpty()),
                        color = colors.muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                }
                Icon(Icons.Rounded.ChevronRight, null, tint = colors.muted, modifier = Modifier.size(18.dp))
            }
        }
        NoxSectionLabel(stringResource(R.string.section_appearance))
        ThemeSpecimen(theme)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = if (maxWidth < 290.dp || LocalDensity.current.fontScale > 1.3f) 2 else 4
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AppTheme.entries.chunked(columns).forEach { options ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        options.forEach { option ->
                            ThemeTile(option, theme == option, Modifier.weight(1f)) { onTheme(option) }
                        }
                    }
                }
            }
        }
        NoxSectionLabel(stringResource(R.string.section_connection))
        NoxActionCard(onClick = onOpenCores, shape = CutCornerShape(topEnd = 22.dp, bottomStart = 12.dp),
            border = BorderStroke(1.dp, colors.line), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.setting_core_selection), fontSize = 10.sp, fontFamily = FontFamily.Monospace,
                        color = colors.muted)
                    Icon(Icons.Rounded.Tune, stringResource(R.string.core_settings_title),
                        tint = colors.accent, modifier = Modifier.size(20.dp))
                }
                Text(stringResource(R.string.setting_core_order), color = colors.text, fontSize = 23.sp,
                    fontWeight = FontWeight.Black, letterSpacing = (-.8).sp, modifier = Modifier.padding(top = 12.dp))
                Text(stringResource(R.string.core_settings_summary), color = colors.muted,
                    fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
        NoxSectionLabel(stringResource(R.string.section_app))
        OutlinedButton(onClick = onOpenTools, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.settings_tools), modifier = Modifier.padding(vertical = 4.dp))
        }
        NoxActionCard(onClick = onAbout, shape = RoundedCornerShape(4.dp),
            border = BorderStroke(1.dp, colors.line), modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Info, null, tint = colors.muted, modifier = Modifier.size(20.dp))
                Text(stringResource(R.string.about_title), fontSize = 14.sp,
                    modifier = Modifier.weight(1f).padding(start = 12.dp))
                Text(stringResource(R.string.app_version), color = colors.muted, fontSize = 12.sp)
                Icon(Icons.Rounded.ChevronRight, null, tint = colors.muted,
                    modifier = Modifier.padding(start = 8.dp).size(18.dp))
            }
        }
    }
}

@Composable
private fun ThemeTile(theme: AppTheme, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = LocalNoxColors.current
    val haptic = LocalHapticFeedback.current
    val revealOrigin = LocalNoxRevealOrigin.current
    val scope = rememberCoroutineScope()
    var center by remember { mutableStateOf(Offset.Unspecified) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .96f else 1f,
        spring(dampingRatio = .55f), label = "theme-tile-press")
    val border by animateColorAsState(if (selected) colors.accent else colors.line, label = "theme-tile-border")
    val palette = noxPalette(theme.toUiTheme(), isSystemInDarkTheme())
    val name = themeLabel(theme)
    val description = stringResource(R.string.theme_accessibility, name)
    val shape = RoundedCornerShape(4.dp)
    Surface(shape = shape, color = if (selected) colors.text else colors.surface,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, border),
        modifier = modifier.graphicsLayer { scaleX = scale; scaleY = scale }
            .onGloballyPositioned { center = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f) }
            .clip(shape)
            .selectable(selected, interactionSource = interaction, indication = ripple(),
                 role = Role.RadioButton, onClick = {
                     if (!selected && !revealOrigin.busy) {
                         haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                         scope.launch {
                             revealOrigin.busy = true
                             try {
                                 revealOrigin.position = center
                                 revealOrigin.prepare?.invoke()
                                 onClick()
                             } finally { revealOrigin.busy = false }
                         }
                     }
                 })
            .semantics { contentDescription = description }) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 13.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().height(24.dp).clip(RoundedCornerShape(2.dp))) {
                listOf(palette.background, palette.text, palette.accent).forEach { color ->
                    Box(Modifier.weight(1f).fillMaxHeight().background(color))
                }
            }
            Text(name, fontSize = 10.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold,
                color = if (selected) colors.background else colors.text,
                modifier = Modifier.padding(top = 10.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

@Composable
private fun ThemeSpecimen(theme: AppTheme) {
    val palette = noxPalette(theme.toUiTheme(), isSystemInDarkTheme())
    Box(Modifier.fillMaxWidth().padding(bottom = 12.dp).height(150.dp)
        .clip(CutCornerShape(topEnd = 26.dp, bottomStart = 12.dp)).background(palette.text)) {
        Canvas(Modifier.matchParentSize()) {
            repeat(18) { i ->
                val x = size.width * .52f + i * 7.dp.toPx()
                drawLine(palette.background.copy(alpha = .13f), Offset(x, 0f),
                    Offset(x - size.height * .4f, size.height), .8.dp.toPx())
            }
            rotate(-18f, pivot = Offset(size.width * .8f, size.height * .5f)) {
                drawRect(palette.accent, Offset(size.width * .68f, -size.height * .3f),
                    Size(size.width * .20f, size.height * 1.6f))
                drawRect(palette.background, Offset(size.width * .92f, -size.height * .3f),
                    Size(size.width * .06f, size.height * 1.6f))
            }
        }
        Text("Aa", fontSize = 78.sp, lineHeight = 88.sp, letterSpacing = (-5).sp,
            fontWeight = FontWeight.ExtraBold, color = palette.background,
            modifier = Modifier.padding(start = 22.dp, top = 7.dp))
        Text(themeLabel(theme), fontSize = 10.sp, fontFamily = FontFamily.Monospace,
            color = palette.background.copy(alpha = .7f),
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 25.dp, bottom = 18.dp))
    }
}
