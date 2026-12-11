package app.nox.vpn.feature.main

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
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
) {
    val colors = LocalNoxColors.current
    Column(modifier) {
        Text(stringResource(R.string.screen_settings), fontSize = 30.sp,
            fontWeight = FontWeight.SemiBold, letterSpacing = (-.8).sp)
        NoxSectionLabel(stringResource(R.string.directory_section))
        NoxActionCard(onClick = onOpenProfile, shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, colors.line), modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AlternateEmail, null, tint = colors.accent, modifier = Modifier.size(22.dp))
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
        AppTheme.entries.forEach { option ->
            ThemeTile(option, theme == option, Modifier.fillMaxWidth().padding(bottom = 10.dp)) { onTheme(option) }
        }
        NoxSectionLabel(stringResource(R.string.section_connection))
        NoxActionCard(onClick = onOpenCores, shape = CutCornerShape(topEnd = 24.dp),
            border = BorderStroke(1.dp, colors.line), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.setting_core_selection), fontSize = 14.sp)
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
        NoxActionCard(onClick = onAbout, shape = RoundedCornerShape(6.dp),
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
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .96f else 1f,
        spring(dampingRatio = .55f), label = "theme-tile-press")
    val border by animateColorAsState(if (selected) colors.accent else colors.line, label = "theme-tile-border")
    val palette = noxPalette(theme.toUiTheme(), isSystemInDarkTheme())
    val name = themeLabel(theme)
    val description = stringResource(R.string.theme_accessibility, name)
    val shape = CutCornerShape(topEnd = 20.dp)
    Surface(shape = shape, color = if (selected) colors.soft else colors.surface,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, border),
        modifier = modifier.graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .selectable(selected, interactionSource = interaction, indication = ripple(),
                role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = description }) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(90.dp, 66.dp).clip(RoundedCornerShape(4.dp)).background(palette.background)) {
                if (theme == AppTheme.System) Box(Modifier.fillMaxHeight().fillMaxWidth(.5f)
                    .align(Alignment.CenterEnd).background(
                        noxPalette(if (isSystemInDarkTheme()) NoxThemeMode.Light else NoxThemeMode.Dark).background))
                Canvas(Modifier.matchParentSize()) {
                    rotate(-9f) {
                        drawRoundRect(palette.text, Offset(size.width * .16f, size.height * .32f),
                            Size(size.width * .72f, size.height * .47f), CornerRadius(2.dp.toPx()))
                        drawRoundRect(palette.accent, Offset(size.width * .12f, size.height * .25f),
                            Size(size.width * .72f, size.height * .47f), CornerRadius(2.dp.toPx()))
                        drawCircle(palette.onAccent, size.height * .13f, Offset(size.width * .3f, size.height * .48f))
                        drawLine(palette.onAccent, Offset(size.width * .58f, size.height * .55f),
                            Offset(size.width * .71f, size.height * .38f), strokeWidth = 2.dp.toPx())
                    }
                }
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(name, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(when (theme) {
                    AppTheme.System -> R.string.theme_system_detail
                    AppTheme.Light -> R.string.theme_light_detail
                    AppTheme.Dark -> R.string.theme_dark_detail
                    AppTheme.Midnight -> R.string.theme_midnight_detail
                }), fontFamily = FontFamily.Monospace, fontSize = 9.sp, color = colors.muted,
                    modifier = Modifier.padding(top = 5.dp))
            }
            Icon(if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                null, tint = if (selected) colors.accent else colors.muted, modifier = Modifier.size(22.dp))
        }
    }
}
