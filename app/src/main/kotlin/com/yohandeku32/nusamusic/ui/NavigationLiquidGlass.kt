package com.yohandeku32.nusamusic.ui

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.scale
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

internal fun Modifier.navigationGlassSurface(lightFraction: Float): Modifier {
    val top = lerp(Color.White.copy(alpha = 0.17f), Color.White.copy(alpha = 0.35f), lightFraction)
    val middle = lerp(Color.White.copy(alpha = 0.035f), Color.White.copy(alpha = 0.06f), lightFraction)
    val base = lerp(Color(0xFF303946).copy(alpha = 0.22f), Color(0xFFE9F1F7).copy(alpha = 0.22f), lightFraction)
    return immersiveGlassPill(lightFraction = lightFraction)
        .background(Brush.verticalGradient(0f to top, 0.55f to middle, 1f to base))
}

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
            val resolution = 0.5f
            val padding = 24.dp.roundToPx()
            val blurRadius = 6.dp.toPx() * resolution
            val sampleSize = IntSize(
                ((size.width + 2 * padding) * resolution).roundToInt().coerceAtLeast(1),
                ((size.height + 2 * padding) * resolution).roundToInt().coerceAtLeast(1)
            )
            var recordedOffset: IntOffset? = null
            val effect by lazy {
                try {
                    createNavigationRefractionEffect(
                        size.width * resolution, size.height * resolution, padding * resolution,
                        10.dp.toPx() * resolution, 9.dp.toPx() * resolution
                    ).let { refraction ->
                        // Frost the sampled scene across the pill before bending it at the rim.
                        val blur = RenderEffect.createBlurEffect(
                            blurRadius, blurRadius, Shader.TileMode.CLAMP
                        )
                        RenderEffect.createChainEffect(refraction, blur)
                    }.also { lens.renderEffect = it.asComposeRenderEffect() }
                } catch (_: IllegalArgumentException) {
                    null
                }
            }

            onDrawWithContent {
                val canSample = drawContext.canvas.nativeCanvas.isHardwareAccelerated &&
                    backdrop.size.width > 0 && backdrop.size.height > 0
                if (canSample && effect != null) {
                    // Keep the cropped lens display list while the pill is in place.
                    // The referenced backdrop layer still redraws as the list scrolls.
                    val offset = position.value
                    if (recordedOffset != offset) {
                        lens.record(size = sampleSize) {
                            scale(resolution, resolution, Offset.Zero) {
                                translate((padding - offset.x).toFloat(), (padding - offset.y).toFloat()) {
                                    drawLayer(backdrop)
                                }
                            }
                        }
                        recordedOffset = offset
                    }
                    translate(-padding.toFloat(), -padding.toFloat()) {
                        scale(1f / resolution, 1f / resolution, Offset.Zero) { drawLayer(lens) }
                    }
                    val tint = lerp(
                        Color(0xFF181C24).copy(alpha = 0.16f),
                        Color.White.copy(alpha = 0.12f),
                        lightAmount.value
                    )
                    drawRect(tint)
                }
                drawContent()
            }
        }
    }
    return navigationGlassSurface(lightFraction).then(glass)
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

        // The body acts as a shallow lens, with stronger bending at the rim.
        float2 body = clamp(centeredPixel / max(pill * 0.5, float2(1.0)), float2(-1.0), float2(1.0));
        float bend = bendAmount * (1.0 - smoothstep(0.0, edgeWidth, depth));
        float2 refraction = normal * bend + body * (bendAmount * 0.29);
        half4 refracted = scene.eval(p - refraction);

        float lightAmount = max(0.0, dot(normal, float2(-0.55, -0.835)));
        float rim = 1.0 - smoothstep(0.0, edgeWidth * 0.22, depth);
        float upperSheen = 1.0 - smoothstep(-0.95, 0.38, body.y + body.x * 0.24);
        float reflection = rim * (0.07 + 0.30 * lightAmount) + 0.025 + 0.13 * upperSheen;
        return half4(mix(float3(refracted.rgb), float3(refracted.a), reflection), refracted.a);
    }
"""
