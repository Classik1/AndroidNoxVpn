package app.nox.vpn.feature.main

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nox.vpn.domain.VpnPhase
import app.nox.vpn.uikit.LocalNoxColors

/** A connection diagram, not a traffic/latency graph. Only pending work loops. */
@Composable
internal fun ConnectionTrace(phase: VpnPhase, core: String, endpoint: String) {
    val colors = LocalNoxColors.current
    val connected = phase == VpnPhase.Connected
    val pending = phase == VpnPhase.Connecting || phase == VpnPhase.Stopping
    val ink by animateColorAsState(if (connected) colors.positive else colors.accent, label = "trace-color")
    val engagement by animateFloatAsState(if (connected) 1f else 0f, tween(800), label = "trace-lock")
    val sweep = if (pending) {
        val transition = rememberInfiniteTransition(label = "route-search")
        val value by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(1900, easing = LinearEasing)),
            label = "route-sweep")
        value
    } else 0f
    Column(Modifier.fillMaxWidth().background(colors.soft.copy(alpha = .65f), RoundedCornerShape(6.dp))) {
        Canvas(Modifier.fillMaxWidth().height(78.dp)) {
            val w = size.width
            val h = size.height
            for (x in 0..24) for (y in 0..5) {
                drawCircle(colors.muted.copy(alpha = .19f), .65.dp.toPx(),
                    Offset(w * x / 24f, h * y / 5f))
            }
            val track = Path().apply {
                moveTo(w * .09f, h * .62f)
                lineTo(w * .29f, h * .62f)
                lineTo(w * .39f, h * .30f)
                lineTo(w * .61f, h * .30f)
                lineTo(w * .71f, h * .62f)
                lineTo(w * .91f, h * .62f)
            }
            val measure = PathMeasure().apply { setPath(track, false) }
            drawPath(track, colors.muted.copy(alpha = .28f), style = Stroke(1.5.dp.toPx()))
            if (engagement > 0f) {
                val segment = Path()
                measure.getSegment(0f, measure.length * engagement, segment, true)
                drawPath(segment, ink, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            }
            if (pending) {
                repeat(9) { index ->
                    val t = ((sweep - index * .013f) % 1f + 1f) % 1f
                    drawCircle(ink.copy(alpha = (1f - index / 9f) * .8f),
                        (if (index == 0) 3f else 1.7f).dp.toPx(), measure.getPosition(t * measure.length))
                }
            }
            listOf(Offset(w * .09f, h * .62f), Offset(w * .5f, h * .30f),
                Offset(w * .91f, h * .62f)).forEachIndexed { index, point ->
                drawCircle(colors.background, 6.dp.toPx(), point)
                drawCircle(if (connected || pending && index == 1) ink else colors.muted,
                    6.dp.toPx(), point, style = Stroke(1.5.dp.toPx()))
                if (connected) drawCircle(ink, 2.5.dp.toPx(), point)
            }
            // Engraved registration marks.
            drawLine(colors.muted.copy(alpha = .4f), Offset(10.dp.toPx(), 8.dp.toPx()),
                Offset(17.dp.toPx(), 8.dp.toPx()), .7.dp.toPx())
            drawLine(colors.muted.copy(alpha = .4f), Offset(w - 17.dp.toPx(), h - 8.dp.toPx()),
                Offset(w - 10.dp.toPx(), h - 8.dp.toPx()), .7.dp.toPx())
        }
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.trace_device), fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = colors.muted)
            Text(core, fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = if (connected) colors.positive else colors.muted)
            Text(endpoint, fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = colors.muted)
        }
    }
}
