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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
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
    Row(modifier.fillMaxWidth().padding(top = 4.dp, bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.nox_wordmark), fontSize = 36.sp, fontWeight = FontWeight.Black,
            fontStyle = FontStyle.Italic, letterSpacing = (-2.5).sp)
        Text(stringResource(R.string.nox_vpn), color = colors.muted, fontSize = 10.sp,
            fontFamily = FontFamily.Monospace, letterSpacing = 2.sp,
            modifier = Modifier.padding(start = 10.dp, top = 11.dp))
        Spacer(Modifier.weight(1f))
        Canvas(Modifier.size(30.dp, 23.dp)) {
            repeat(3) { index ->
                val x = size.width * (.12f + index * .29f)
                drawLine(if (index == 2) colors.accent else colors.text,
                    androidx.compose.ui.geometry.Offset(x, size.height),
                    androidx.compose.ui.geometry.Offset(x + size.width * .25f, 0f), 3.dp.toPx())
            }
        }
    }
}

@Composable
fun NoxSectionLabel(title: String, trailing: String? = null) {
    val colors = LocalNoxColors.current
    Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp, 2.dp).background(colors.accent))
        Text(title.uppercase(), color = colors.muted, fontSize = 10.sp, fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace, letterSpacing = 1.5.sp, modifier = Modifier.padding(start = 8.dp))
        Spacer(Modifier.weight(1f))
        trailing?.let { Text(it, color = colors.muted, fontSize = 11.sp) }
    }
}

@Composable
fun NoxNavigationItem(label: String, icon: ImageVector, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = LocalNoxColors.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .95f else 1f,
        spring(dampingRatio = .65f), label = "navigation-press")
    val tint by animateColorAsState(if (selected) colors.background else colors.muted, label = "tab-tint")
    val fill by animateColorAsState(if (selected) colors.text else Color.Transparent, label = "tab-fill")
    Row(modifier.fillMaxHeight().padding(vertical = 8.dp, horizontal = 4.dp)
        .graphicsLayer { scaleX = scale; scaleY = scale }.clip(RoundedCornerShape(12.dp))
        .background(fill)
        .selectable(selected, interactionSource = interaction, indication = ripple(), role = Role.Tab, onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = tint, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
fun NoxActionCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(20.dp),
    border: BorderStroke? = null,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .985f else 1f,
        spring(dampingRatio = .6f, stiffness = 450f), label = "card-press")
    Surface(onClick = onClick, enabled = enabled, interactionSource = interaction,
        shape = shape, border = border, color = LocalNoxColors.current.surface,
        modifier = modifier.graphicsLayer { scaleX = scale; scaleY = scale },
        content = content)
}
