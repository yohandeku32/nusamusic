package com.yohandeku32.nusamusic.ui

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

internal fun Modifier.captureNavigationBackdrop(layer: GraphicsLayer?): Modifier {
    if (layer == null) return this
    return drawWithContent {
        if (drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
        } else {
            drawContent()
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
internal fun Modifier.navigationLiquidGlass(
    backdrop: GraphicsLayer,
    samplePosition: IntOffset,
    lightFraction: Float
): Modifier {
    val lens = rememberGraphicsLayer()
    val shader = remember { RuntimeShader(NavigationGlassShader) }
    val position = rememberUpdatedState(samplePosition)
    val light = rememberUpdatedState(lightFraction)
    val glass = remember(backdrop, lens, shader, position, light) {
        Modifier.drawWithCache {
            val padding = 14.dp.roundToPx()
            val sampleSize = IntSize(
                size.width.roundToInt() + 2 * padding,
                size.height.roundToInt() + 2 * padding
            )
            shader.setFloatUniform("pill", size.width, size.height)
            shader.setFloatUniform("inset", padding.toFloat())
            shader.setFloatUniform("edgeWidth", 10.dp.toPx())
            shader.setFloatUniform("bendAmount", 9.dp.toPx())
            lens.renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "scene").asComposeRenderEffect()

            onDrawWithContent {
                val canSample = drawContext.canvas.nativeCanvas.isHardwareAccelerated &&
                    backdrop.size.width > 0 && backdrop.size.height > 0
                if (canSample) {
                    // The lens records only the area under the pill and a margin for refraction.
                    val offset = position.value
                    lens.record(size = sampleSize) {
                        translate((padding - offset.x).toFloat(), (padding - offset.y).toFloat()) {
                            drawLayer(backdrop)
                        }
                    }
                    translate(-padding.toFloat(), -padding.toFloat()) { drawLayer(lens) }
                    val tint = lerp(
                        Color(0xFF181C24).copy(alpha = 0.24f),
                        Color.White.copy(alpha = 0.18f),
                        light.value
                    )
                    drawRect(tint)
                }
                drawContent()
            }
        }
    }
    return immersiveGlassPill(lightFraction = lightFraction).then(glass)
}

private const val NavigationGlassShader = """
    uniform shader scene;
    uniform float2 pill;
    uniform float inset;
    uniform float edgeWidth;
    uniform float bendAmount;

    half4 main(float2 p) {
        float2 local = p - float2(inset) - pill * 0.5;
        float radius = min(pill.x, pill.y) * 0.5;
        float halfSegment = max(0.0, pill.x * 0.5 - radius);
        float2 fromAxis = local - float2(clamp(local.x, -halfSegment, halfSegment), 0.0);
        float distance = length(fromAxis);
        float2 normal = fromAxis / max(distance, 0.001);
        float depth = max(0.0, radius - distance);

        // Push the sample along the lens normal near the edge. The center is clear.
        float bend = bendAmount * (1.0 - smoothstep(0.0, edgeWidth, depth));
        half4 refracted = scene.eval(p - normal * bend);

        float light = max(0.0, dot(normal, float2(-0.55, -0.835)));
        float rim = 1.0 - smoothstep(0.0, edgeWidth * 0.22, depth);
        float reflection = rim * (0.09 + 0.36 * light);
        return mix(refracted, half4(half3(refracted.a), refracted.a), half(reflection));
    }
"""
