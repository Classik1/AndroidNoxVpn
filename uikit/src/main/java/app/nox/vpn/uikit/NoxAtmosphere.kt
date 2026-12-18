package app.nox.vpn.uikit

import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp

/**
 * An event-driven contour field, not a forever-running animation.
 * API 26–32 and Studio previews use the matching vector treatment.
 */
@Composable
fun NoxAtmosphere(modifier: Modifier = Modifier, signal: Float = 0f) {
    val colors = LocalNoxColors.current
    val phase by animateFloatAsState(signal, tween(1100), label = "contour-settle")
    val preview = LocalInspectionMode.current
    val field = remember(preview) {
        if (Build.VERSION.SDK_INT >= 33 && !preview) runCatching { ContourField() }.getOrNull() else null
    }
    Canvas(modifier) {
        var rendered = false
        if (Build.VERSION.SDK_INT >= 33 && field != null && !field.disabled) {
            try {
                field.shader.setFloatUniform("resolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
                field.shader.setFloatUniform("phase", phase)
                field.shader.setColorUniform("ink", android.graphics.Color.argb(
                    255, (colors.accent.red * 255).toInt(), (colors.accent.green * 255).toInt(),
                    (colors.accent.blue * 255).toInt()))
                drawIntoCanvas { field.draw(it.nativeCanvas, size.width, size.height) }
                rendered = true
            } catch (_: RuntimeException) {
                // Driver/uniform errors must never prevent navigation or VPN operation.
                field.disabled = true
            }
        }
        if (!rendered) {
            repeat(16) { index ->
                val x = size.width * (.68f + index * .045f)
                drawLine(colors.muted.copy(alpha = .055f),
                    Offset(x + phase * 2.dp.toPx(), 0f),
                    Offset(x - size.height * .35f, size.height), .65.dp.toPx())
            }
        }
    }
}

@RequiresApi(33)
private class ContourField {
    var disabled = false
    val shader = RuntimeShader("""
        uniform float2 resolution;
        uniform float phase;
        layout(color) uniform half4 ink;
        half4 main(float2 coord) {
            float2 uv = coord / resolution;
            float contour = (uv.x + uv.y * 0.28) * 145.0 + sin(uv.y * 4.0 + phase) * 0.7;
            float line = smoothstep(0.94, 1.0, cos(contour));
            float fade = (1.0 - smoothstep(0.0, 0.85, uv.y)) * smoothstep(0.5, 1.0, uv.x);
            float a = line * fade * 0.075;
            return half4(ink.rgb * a, a);
        }
    """.trimIndent())
    private val paint = Paint().apply { shader = this@ContourField.shader }
    fun draw(canvas: android.graphics.Canvas, width: Float, height: Float) {
        canvas.drawRect(0f, 0f, width, height, paint)
    }
}
