package app.nox.vpn.uikit

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun NoxBrandHeader(modifier: Modifier = Modifier) {
    val colors = LocalNoxColors.current
    Row(modifier.fillMaxWidth().padding(top = 12.dp, bottom = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.nox_wordmark), fontSize = 40.sp, fontWeight = FontWeight.ExtraBold,
            fontStyle = FontStyle.Italic, letterSpacing = (-2.7).sp, color = colors.text)
        Text(stringResource(R.string.nox_vpn), color = colors.muted, fontSize = 10.sp,
            fontFamily = FontFamily.Monospace, letterSpacing = 2.sp,
            modifier = Modifier.padding(start = 11.dp, top = 13.dp))
        Spacer(Modifier.weight(1f))
        NoxSlashes(Modifier.size(32.dp), color = colors.text, accent = colors.accent)
    }
}

@Composable
fun NoxSectionLabel(title: String, trailing: String? = null) {
    val colors = LocalNoxColors.current
    Row(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title.uppercase(), color = colors.muted, fontSize = 10.sp, fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace, letterSpacing = 1.2.sp, modifier = Modifier.weight(1f))
        Box(Modifier.padding(horizontal = 12.dp).width(24.dp).height(1.dp).background(colors.line))
        trailing?.let { Text(it, color = colors.muted, fontSize = 11.sp) }
    }
}

@Composable
fun NoxNavigationItem(label: String, icon: ImageVector, selected: Boolean, modifier: Modifier,
                      indicatorProgress: Float? = null, onClick: () -> Unit) {
    val colors = LocalNoxColors.current
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .95f else 1f,
        spring(dampingRatio = .65f), label = "navigation-press")
    val fallbackTint by animateColorAsState(if (selected) colors.background else colors.muted, label = "tab-tint")
    val tint = indicatorProgress?.let { lerp(colors.muted, colors.background, it.coerceIn(0f, 1f)) } ?: fallbackTint
    val iconTint = indicatorProgress?.let { lerp(colors.muted, colors.accent, it.coerceIn(0f, 1f)) }
        ?: if (selected) colors.accent else tint
    Row(modifier.padding(vertical = 9.dp, horizontal = 3.dp).heightIn(min = 54.dp)
        .graphicsLayer { scaleX = scale; scaleY = scale }.clip(CutCornerShape(topEnd = 12.dp, bottomStart = 12.dp))
        .selectable(selected, interactionSource = interaction, indication = ripple(), role = Role.Tab,
            onClick = { if (!selected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() })
        .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = iconTint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(7.dp))
        Text(label, color = tint, fontSize = 11.sp, lineHeight = 15.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
fun NoxActionCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(24.dp),
    border: BorderStroke? = null,
    containerColor: Color = LocalNoxColors.current.surface,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .985f else 1f,
        spring(dampingRatio = .6f, stiffness = 450f), label = "card-press")
    Surface(onClick = onClick, enabled = enabled, interactionSource = interaction,
        shape = shape, border = border, color = containerColor,
        modifier = modifier.graphicsLayer { scaleX = scale; scaleY = scale },
        content = content)
}

/** Static vector identity. No bitmap assets, rendering threads or perpetual idle animation. */
@Composable
fun NoxSlashes(modifier: Modifier = Modifier, color: Color = LocalNoxColors.current.text,
                 accent: Color = LocalNoxColors.current.accent) {
    Canvas(modifier) {
        repeat(3) { index ->
            val x = size.width * (.12f + index * .27f)
            drawLine(if (index == 2) accent else color,
                Offset(x, size.height * .8f), Offset(x + size.width * .22f, size.height * .2f),
                strokeWidth = size.width * .09f)
        }
    }
}

@Composable
fun NoxScreenHeading(index: String, title: String, subtitle: String? = null,
                     accessory: @Composable (() -> Unit)? = null) {
    val colors = LocalNoxColors.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(index, fontSize = 9.sp, fontFamily = FontFamily.Monospace,
                letterSpacing = 2.sp, color = colors.muted)
            Text(title, style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(top = 9.dp))
        }
        accessory?.invoke()
    }
    if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.muted,
        modifier = Modifier.padding(top = 12.dp))
}

@Composable
fun NoxTag(text: String, color: Color = LocalNoxColors.current.muted,
           fill: Color = LocalNoxColors.current.soft, dot: Boolean = false) {
    Surface(color = fill, shape = RoundedCornerShape(50)) {
        Row(Modifier.padding(horizontal = 11.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            if (dot) Box(Modifier.padding(end = 6.dp).size(5.dp).background(color, CircleShape))
            Text(text, fontFamily = FontFamily.Monospace, fontSize = 9.sp, lineHeight = 13.sp,
                color = color, letterSpacing = .3.sp)
        }
    }
}
