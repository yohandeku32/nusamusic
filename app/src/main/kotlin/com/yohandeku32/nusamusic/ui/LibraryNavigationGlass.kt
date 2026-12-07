package com.yohandeku32.nusamusic.ui

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp

internal class LibraryGlassBackdrop(val layer: GraphicsLayer) {
    var origin by mutableStateOf<Offset?>(null)
        private set

    fun capture(modifier: Modifier): Modifier = modifier
        .onGloballyPositioned { origin = it.positionInRoot() }
        .drawWithContent {
            if (drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
            } else {
                drawContent()
            }
        }
}

@Composable
internal fun Modifier.libraryNavigationGlass(
    lightMode: Boolean,
    backdrop: LibraryGlassBackdrop?
): Modifier {
    val lens = if (backdrop != null) rememberGraphicsLayer() else null
    var origin by remember { mutableStateOf<Offset?>(null) }

    val tint = if (lightMode) Color(0xFFF3F5F8) else Color(0xFF24272E)
    val rim = Brush.linearGradient(
        0f to Color.White.copy(alpha = if (lightMode) 0.86f else 0.49f),
        0.46f to (if (lightMode) Color(0xFF9198A5) else Color.White).copy(alpha = 0.19f),
        1f to Color.White.copy(alpha = if (lightMode) 0.73f else 0.34f)
    )

    return onGloballyPositioned { origin = it.positionInRoot() }
        .clip(CircleShape)
        .border(1.dp, rim, CircleShape)
        .drawWithCache {
            if (lens != null && size.width > 0f && size.height > 0f) {
                lens.renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    libraryRefraction(size.width, size.height, 12.dp.toPx())
                } else {
                    val radius = 5.dp.toPx()
                    BlurEffect(radius, radius, TileMode.Clamp)
                }
            }

            val fallback = Brush.verticalGradient(
                0f to tint.copy(alpha = 0.73f),
                0.5f to tint.copy(alpha = 0.56f),
                1f to tint.copy(alpha = 0.68f)
            )
            val translucent = Brush.verticalGradient(
                0f to tint.copy(alpha = 0.42f),
                0.5f to tint.copy(alpha = 0.27f),
                1f to tint.copy(alpha = 0.37f)
            )
            val reflection = Brush.verticalGradient(
                0f to Color.White.copy(alpha = if (lightMode) 0.30f else 0.19f),
                0.34f to Color.Transparent
            )

            onDrawWithContent {
                val glassOrigin = origin
                val sourceOrigin = backdrop?.origin
                if (lens != null && backdrop != null && glassOrigin != null && sourceOrigin != null &&
                    drawContext.canvas.nativeCanvas.isHardwareAccelerated
                ) {
                    val offset = sourceOrigin - glassOrigin
                    // Record only the pill-sized window into the library layer.
                    lens.record {
                        translate(offset.x, offset.y) { drawLayer(backdrop.layer) }
                    }
                    drawLayer(lens)
                    drawRect(translucent)
                } else {
                    drawRect(fallback)
                }
                drawRect(reflection)
                drawContent()
            }
        }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun libraryRefraction(width: Float, height: Float, edgeWidth: Float): RenderEffect {
    val shader = RuntimeShader(LibraryRefractionShader).apply {
        setFloatUniform("lensSize", width, height)
        setFloatUniform("edgeWidth", edgeWidth)
    }
    return AndroidRenderEffect.createRuntimeShaderEffect(shader, "backdrop").asComposeRenderEffect()
}

// Find the nearest part of the rounded rim. Bend the backdrop inward along
// that rim's normal, with a small magnification across the clear center.
private const val LibraryRefractionShader = """
    uniform shader backdrop;
    uniform float2 lensSize;
    uniform float edgeWidth;

    half4 main(float2 position) {
        float2 halfSize = lensSize * 0.5;
        float radius = min(halfSize.x, halfSize.y);
        float2 centerLine = max(halfSize - float2(radius), float2(0.0));
        float2 centered = position - halfSize;
        float2 toRim = centered - clamp(centered, -centerLine, centerLine);
        float rimDistance = length(toRim);
        float edge = 1.0 - smoothstep(0.0, min(edgeWidth, radius), radius - rimDistance);
        float2 inward = -toRim / max(rimDistance, 0.001);
        float2 samplePoint = halfSize + centered * 0.98 + inward * edge * min(edgeWidth * 0.7, radius * 0.5);
        return backdrop.eval(clamp(samplePoint, float2(0.5), lensSize - float2(0.5)));
    }
"""
