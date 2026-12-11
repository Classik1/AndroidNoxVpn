package app.nox.vpn.uikit

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowOutward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.sin

enum class ConnectControlState { Idle, Connecting, Connected, Stopping }

/**
 * A mechanical two-plane control: hard offset shadow, chamfered plate and spring-loaded travel.
 * Only connection activity animates continuously. No native/core dependencies.
 */
@Composable
fun NoxConnectControl(
    state: ConnectControlState,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = LocalNoxColors.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val connected = state == ConnectControlState.Connected
    val pending = state == ConnectControlState.Connecting || state == ConnectControlState.Stopping
    val haptic = LocalHapticFeedback.current
    val extraTextSpace = ((LocalDensity.current.fontScale - 1f).coerceIn(0f, 1f) * 96).dp
    val depth by animateFloatAsState(if (pressed) 1f else 0f,
        spring(dampingRatio = .48f, stiffness = 380f), label = "plate-travel")
    val tilt by animateFloatAsState(if (pressed) 0f else if (connected) 2f else -4f,
        spring(dampingRatio = .58f, stiffness = 260f), label = "plate-rotation")
    val cut by animateDpAsState(if (connected) 24.dp else if (pending) 66.dp else 48.dp,
        spring(dampingRatio = .65f, stiffness = 160f), label = "plate-chamfer")
    val fill by animateColorAsState(if (connected) colors.positive else colors.accent,
        tween(450), label = "control-fill")
    val foreground = if (!enabled) colors.muted else if (connected) colors.onPositive else colors.onAccent
    val plate = if (enabled) fill else colors.soft
    val shape = CutCornerShape(topStart = 8.dp, topEnd = cut, bottomEnd = 8.dp, bottomStart = cut)
    val travel = if (pending) {
        val motion = rememberInfiniteTransition(label = "mechanical-signal")
        val value by motion.animateFloat(0f, 1f,
            infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "signal-phase")
        value
    } else 0f

    Box(modifier.fillMaxWidth().height(236.dp + extraTextSpace).padding(horizontal = 8.dp, vertical = 17.dp)) {
        Box(Modifier.matchParentSize().graphicsLayer {
            rotationZ = if (connected) 2f else -4f
            translationX = 7.dp.toPx()
            translationY = 10.dp.toPx()
        }.background(colors.text, shape))
        Surface(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            },
            enabled = enabled,
            interactionSource = interaction,
            shape = shape,
            color = plate,
            contentColor = foreground,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = 1f - .025f * depth
                scaleY = 1f - .025f * depth
                rotationZ = tilt
                translationX = 5.dp.toPx() * depth
                translationY = 8.dp.toPx() * depth
            }.semantics { contentDescription = label },
        ) {
            Box {
                Canvas(Modifier.matchParentSize()) {
                    for (i in 0..4) {
                        val x = size.width * .64f + i * 12.dp.toPx()
                        drawLine(foreground.copy(alpha = .13f), Offset(x, 0f),
                            Offset(x + size.height, size.height), strokeWidth = 1.dp.toPx())
                    }
                    drawLine(foreground.copy(alpha = .4f),
                        Offset(size.width * .51f, size.height * .26f),
                        Offset(size.width * .83f, size.height * .26f),
                        strokeWidth = 1.dp.toPx(), cap = StrokeCap.Square,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()),
                            travel * 20.dp.toPx()))
                }
                Row(
                    Modifier.fillMaxSize().padding(start = 28.dp, end = 32.dp, top = 34.dp, bottom = 28.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                        Surface(shape = CircleShape, color = foreground, contentColor = plate) {
                            Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                                AnimatedContent(state, label = "control-symbol",
                                    transitionSpec = { (fadeIn(tween(180)) + scaleIn(initialScale = .5f))
                                        .togetherWith(fadeOut(tween(100)) + scaleOut(targetScale = .6f)) }) { phase ->
                                    if (phase == ConnectControlState.Connecting || phase == ConnectControlState.Stopping) {
                                        MechanicalSignal(travel, plate)
                                    } else {
                                        Icon(Icons.Rounded.PowerSettingsNew, null,
                                            Modifier.size(38.dp).graphicsLayer { rotationZ = depth * 30f }, tint = plate)
                                    }
                                }
                            }
                        }
                    Spacer(Modifier.width(18.dp))
                    // Action and power disc form one aligned unit, clear of every chamfer.
                    // Long localized actions wrap as a phrase instead of hugging the lower edge.
                    Text(label, fontSize = 23.sp, lineHeight = 28.sp,
                        fontWeight = FontWeight.SemiBold, letterSpacing = (-.6).sp,
                        maxLines = if (LocalDensity.current.fontScale > 1.3f) 4 else 2,
                        modifier = Modifier.weight(1f))
                }
                AnimatedContent(connected, label = "control-direction",
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 18.dp, end = 52.dp)) { active ->
                    Icon(if (active) Icons.Rounded.Check else Icons.Rounded.ArrowOutward,
                        null, Modifier.size(26.dp), tint = foreground.copy(alpha = .7f))
                }
            }
        }
    }
}

@Composable
private fun MechanicalSignal(progress: Float, color: Color) {
    Canvas(Modifier.size(36.dp)) {
        val bar = size.width / 7f
        repeat(4) { index ->
            val wave = ((sin(progress * PI * 2 + index * .85) + 1) / 2).toFloat()
            val height = size.height * (.25f + wave * .65f)
            drawRoundRect(color, Offset(index * bar * 1.8f, (size.height - height) / 2),
                Size(bar, height), cornerRadius = CornerRadius(bar / 2, bar / 2))
        }
    }
}

@Preview(name = "Control / Light", widthDp = 390, showBackground = true)
@Composable
private fun ConnectControlPreview() {
    NoxTheme(NoxThemeMode.Light) {
        Box(Modifier.padding(24.dp)) {
            NoxConnectControl(ConnectControlState.Idle, stringResource(R.string.preview_control_connect), {})
        }
    }
}

@Preview(name = "Control / Connected", widthDp = 390, showBackground = true)
@Composable
private fun ConnectedControlPreview() {
    NoxTheme(NoxThemeMode.Dark) {
        Surface(color = LocalNoxColors.current.background) {
            Box(Modifier.padding(24.dp)) {
                NoxConnectControl(ConnectControlState.Connected, stringResource(R.string.preview_control_disconnect), {})
            }
        }
    }
}

@Preview(name = "Control / Long label", widthDp = 360, showBackground = true, fontScale = 1.15f)
@Composable
private fun LongLabelControlPreview() {
    NoxTheme(NoxThemeMode.Light) {
        Surface(color = LocalNoxColors.current.background) {
            Box(Modifier.padding(24.dp)) {
                NoxConnectControl(ConnectControlState.Connecting,
                    stringResource(R.string.preview_control_long_label), {})
            }
        }
    }
}
