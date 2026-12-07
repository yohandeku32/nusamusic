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
    val position = rememberUpdatedState(samplePosition)
    val lightAmount = rememberUpdatedState(lightFraction)
    val glass = remember(backdrop, lens, position, lightAmount) {
        Modifier.drawWithCache {
            val padding = 14.dp.roundToPx()
            val sampleSize = IntSize(
                size.width.roundToInt() + 2 * padding,
                size.height.roundToInt() + 2 * padding
            )
            val effect by lazy {
                try {
                    createNavigationRefractionEffect(
                        size.width, size.height, padding.toFloat(), 10.dp.toPx(), 9.dp.toPx()
                    ).also { lens.renderEffect = it.asComposeRenderEffect() }
                } catch (_: IllegalArgumentException) {
                    null
                }
            }

            onDrawWithContent {
                val canSample = drawContext.canvas.nativeCanvas.isHardwareAccelerated &&
                    backdrop.size.width > 0 && backdrop.size.height > 0
                if (canSample && effect != null) {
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
                        lightAmount.value
                    )
                    drawRect(tint)
                }
                drawContent()
            }
        }
    }
    return immersiveGlassPill(lightFraction = lightFraction).then(glass)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun createNavigationRefractionEffect(
    width: Float,
    height: Float,
    sampleInset: Float,
    edgeWidth: Float,
    bendAmount: Float
): RenderEffect {
    val shader = RuntimeShader(NavigationGlassShader)
    shader.setFloatUniform("pill", width, height)
    shader.setFloatUniform("sampleInset", sampleInset)
    shader.setFloatUniform("edgeWidth", edgeWidth)
    shader.setFloatUniform("bendAmount", bendAmount)
    return RenderEffect.createRuntimeShaderEffect(shader, "scene")
}

private const val NavigationGlassShader = """
    uniform shader scene;
    uniform float2 pill;
    uniform float sampleInset;
    uniform float edgeWidth;
    uniform float bendAmount;

    half4 main(float2 p) {
        float2 centeredPixel = p - float2(sampleInset) - pill * 0.5;
        float radius = min(pill.x, pill.y) * 0.5;
        float halfSegment = max(0.0, pill.x * 0.5 - radius);
        float2 fromAxis = centeredPixel - float2(clamp(centeredPixel.x, -halfSegment, halfSegment), 0.0);
        float radialLength = length(fromAxis);
        float2 normal = fromAxis / max(radialLength, 0.001);
        float depth = max(0.0, radius - radialLength);

        // Push the sample along the lens normal near the edge. The center is clear.
        float bend = bendAmount * (1.0 - smoothstep(0.0, edgeWidth, depth));
        half4 refracted = scene.eval(p - normal * bend);

        float lightAmount = max(0.0, dot(normal, float2(-0.55, -0.835)));
        float rim = 1.0 - smoothstep(0.0, edgeWidth * 0.22, depth);
        float reflection = rim * (0.09 + 0.36 * lightAmount);
        return half4(mix(float3(refracted.rgb), float3(refracted.a), reflection), refracted.a);
    }
"""
