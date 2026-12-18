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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.cos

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
    val sheen = remember { Animatable(1.7f) }
    LaunchedEffect(pressed) {
        if (pressed) sheen.snapTo(-.6f)
        else sheen.animateTo(1.7f, tween(650, easing = FastOutSlowInEasing))
    }
    val connected = state == ConnectControlState.Connected
    val pending = state == ConnectControlState.Connecting || state == ConnectControlState.Stopping
    val haptic = LocalHapticFeedback.current
    val extraTextSpace = ((LocalDensity.current.fontScale - 1f).coerceIn(0f, 1f) * 96).dp
    val depth by animateFloatAsState(if (pressed) 1f else 0f,
        spring(dampingRatio = .48f, stiffness = 380f), label = "plate-travel")
    val tilt by animateFloatAsState(if (pressed) 0f else if (connected) 1f else -2f,
        spring(dampingRatio = .58f, stiffness = 260f), label = "plate-rotation")
    val restingTilt by animateFloatAsState(if (connected) 1f else -2f,
        spring(dampingRatio = .58f, stiffness = 260f), label = "base-rotation")
    val cut by animateDpAsState(if (connected) 28.dp else if (pending) 48.dp else 38.dp,
        spring(dampingRatio = .65f, stiffness = 160f), label = "plate-chamfer")
    val fill by animateColorAsState(if (connected) colors.positive else colors.accent,
        tween(450), label = "control-fill")
    val unavailable = !enabled && state == ConnectControlState.Idle
    val foreground by animateColorAsState(
        if (unavailable) colors.muted else if (connected) colors.onPositive else colors.onAccent,
        tween(220), label = "control-foreground")
    val plate = if (unavailable) colors.soft else fill
    val shape = CutCornerShape(topStart = 8.dp, topEnd = cut, bottomEnd = 8.dp, bottomStart = cut)
    val travel = if (pending) {
        val motion = rememberInfiniteTransition(label = "mechanical-signal")
        val value by motion.animateFloat(0f, 1f,
            infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "signal-phase")
        value
    } else 0f

    val hint = stringResource(when (state) {
        ConnectControlState.Connected -> R.string.control_active_hint
        ConnectControlState.Connecting -> R.string.control_pending_hint
        ConnectControlState.Stopping -> R.string.control_stop_hint
        else -> R.string.control_idle_hint
    })
    Box(modifier.fillMaxWidth().height(236.dp + extraTextSpace).padding(horizontal = 5.dp, vertical = 15.dp)) {
        Box(Modifier.matchParentSize().graphicsLayer {
            rotationZ = restingTilt
            translationX = 4.dp.toPx()
            translationY = 8.dp.toPx()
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
            BoxWithConstraints {
                val compact = maxWidth < 300.dp || LocalDensity.current.fontScale > 1.3f
                Canvas(Modifier.matchParentSize()) {
                    drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .14f),
                        Color.Transparent, Color.Black.copy(alpha = .07f))))
                    val light = sheen.value * size.width
                    drawRect(Brush.linearGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = .28f), Color.Transparent),
                        start = Offset(light - size.width * .28f, 0f),
                        end = Offset(light + size.width * .28f, size.height * .6f)))
                    for (i in 0..14) {
                        val x = size.width * .63f + i * 8.dp.toPx()
                        drawLine(foreground.copy(alpha = .06f), Offset(x, 0f),
                            Offset(x - size.height * .45f, size.height), strokeWidth = .7.dp.toPx())
                    }
                    drawLine(foreground.copy(alpha = .4f),
                        Offset(28.dp.toPx(), size.height - 44.dp.toPx()),
                        Offset(size.width - 30.dp.toPx(), size.height - 44.dp.toPx()),
                        strokeWidth = 1.dp.toPx(), cap = StrokeCap.Square,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()),
                            travel * 20.dp.toPx()))
                }
                FlowRow(
                    Modifier.fillMaxSize().padding(start = 22.dp, end = 24.dp, top = 36.dp, bottom = 48.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                    itemVerticalAlignment = Alignment.CenterVertically,
                    maxItemsInEachRow = if (compact) 1 else 2,
                ) {
                    Box(Modifier.size(if (compact) 84.dp else 100.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.matchParentSize()) {
                            drawCircle(foreground.copy(alpha = .22f), size.minDimension / 2 - 1.dp.toPx(),
                                style = Stroke(1.dp.toPx()))
                            repeat(24) { index ->
                                val angle = (index * 15f - 90) * PI / 180
                                val start = size.minDimension * .455f
                                val end = size.minDimension * (if (index % 3 == 0) .415f else .435f)
                                drawLine(foreground.copy(alpha = .6f),
                                    Offset(center.x + cos(angle).toFloat() * start, center.y + sin(angle).toFloat() * start),
                                    Offset(center.x + cos(angle).toFloat() * end, center.y + sin(angle).toFloat() * end),
                                    strokeWidth = 1.dp.toPx())
                            }
                            rotate(if (pending) travel * 360f else if (connected) 120f else -25f) {
                                drawArc(foreground, -80f, if (connected) 240f else 68f, false,
                                    topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
                                    size = Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()),
                                    style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
                            }
                        }
                        Surface(shape = CircleShape, color = foreground, contentColor = plate,
                            shadowElevation = if (pressed) 0.dp else 6.dp) {
                            Box(Modifier.size(if (compact) 60.dp else 72.dp), contentAlignment = Alignment.Center) {
                                AnimatedContent(state, label = "control-symbol",
                                    transitionSpec = { (fadeIn(tween(180)) + scaleIn(initialScale = .5f))
                                        .togetherWith(fadeOut(tween(100)) + scaleOut(targetScale = .6f)) }) { phase ->
                                    if (phase == ConnectControlState.Connecting || phase == ConnectControlState.Stopping) {
                                        MechanicalSignal(travel, plate)
                                    } else {
                                        Icon(Icons.Rounded.PowerSettingsNew, null,
                                             Modifier.size(34.dp).graphicsLayer { rotationZ = depth * 25f }, tint = plate)
                                    }
                                }
                            }
                        }
                    }
                    // Action and power disc form one aligned unit, clear of every chamfer.
                    // Long localized actions wrap as a phrase instead of hugging the lower edge.
                    Text(label, fontSize = 23.sp, lineHeight = 29.sp,
                         fontWeight = FontWeight.ExtraBold, letterSpacing = (-.8).sp,
                         maxLines = if (LocalDensity.current.fontScale > 1.3f) 4 else 2,
                         textAlign = if (compact) TextAlign.Center else TextAlign.Start,
                         modifier = if (compact) Modifier.fillMaxWidth() else Modifier.weight(1f))
                }
                Text(stringResource(R.string.control_system), fontSize = 8.sp, letterSpacing = 1.3.sp,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    color = foreground.copy(alpha = .7f),
                    modifier = Modifier.align(Alignment.TopStart).padding(start = 24.dp, top = 20.dp))
                Text(hint, fontSize = 10.sp, fontWeight = FontWeight.Medium,
                    color = foreground.copy(alpha = .8f),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 28.dp, bottom = 18.dp))
                AnimatedContent(connected, label = "control-direction",
                     modifier = Modifier.align(Alignment.TopEnd).padding(top = 16.dp, end = 40.dp)) { active ->
                    Icon(if (active) Icons.Rounded.Check else Icons.Rounded.ArrowOutward,
                         null, Modifier.size(18.dp), tint = foreground.copy(alpha = .7f))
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
