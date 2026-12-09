package com.yohandeku32.nusamusic.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

@Composable
internal fun MiniPlayerSurface(
    backdrop: GraphicsLayer?,
    motion: MiniPlayerMotion,
    geometryProgress: () -> Float,
    blurProgress: () -> Float,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(percent = 50)
    val tint = Color(0xFF191B20)
    val blurRadius = with(LocalDensity.current) { 8.dp.toPx() }
    val blur = remember(backdrop, blurRadius) {
        if (backdrop == null) null else BlurEffect(blurRadius, blurRadius, TileMode.Clamp)
    }
    Box(
        modifier.clip(shape)
            .border(1.dp, Color.White.copy(alpha = 0.18f), shape)
            .drawWithContent {
                drawContent()
                val glass = if (blur != null && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                    miniPlayerBlurFraction(blurProgress())
                } else 0f
                drawRect(tint.copy(alpha = 1f - 0.22f * glass))
            }
    ) {
        if (backdrop != null) {
            Canvas(Modifier.matchParentSize().graphicsLayer {
                val glass = miniPlayerBlurFraction(blurProgress())
                // The blur kernel is reused. There is no blur pass while the pill is opaque.
                alpha = if (glass > 0f) 1f else 0f
                renderEffect = blur
                clip = true
            }) {
                if (drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                    val reveal = geometryProgress().coerceIn(0f, 1f)
                    val scaleX = motion.scaleX(reveal)
                    val scaleY = motion.scaleY(reveal)
                    val left = motion.position.x + motion.translationX(reveal) + size.width * (1f - scaleX) / 2f
                    val top = motion.position.y + motion.translationY(reveal) + size.height * (1f - scaleY) / 2f
                    // Invert the dock transform so the content under the moving pill stays aligned.
                    scale(1f / scaleX, 1f / scaleY, pivot = Offset.Zero) {
                        translate(-left, -top) { drawLayer(backdrop) }
                    }
                }
            }
        }
    }
}

internal data class MiniPlayerMotion(
    val position: IntOffset,
    val startTranslation: Offset,
    val startScaleX: Float
) {
    fun translationX(progress: Float): Float = startTranslation.x * (1f - progress)
    fun translationY(progress: Float): Float = startTranslation.y * (1f - progress)
    fun scaleX(progress: Float): Float = startScaleX + (1f - startScaleX) * progress
    fun scaleY(progress: Float): Float = 0.875f + 0.125f * progress
}

internal fun miniPlayerBlurFraction(progress: Float): Float {
    val blend = ((progress - 0.2f) / 0.6f).coerceIn(0f, 1f)
    return blend * blend * (3f - 2f * blend)
}

internal fun Modifier.miniPlayerProgress(
    playbackProgress: (() -> Float)?
): Modifier = drawBehind {
    if (playbackProgress == null || size.width <= 0f) return@drawBehind

    val inset = 4.dp.toPx()
    val trackWidth = (size.width - 2f * inset).coerceAtLeast(0f)
    if (trackWidth == 0f) return@drawBehind
    val thickness = 2.dp.toPx()
    val start = Offset(inset, size.height - 5.dp.toPx())
    val radius = CornerRadius(thickness / 2)
    drawRoundRect(
        color = Color.White.copy(alpha = 0.19f),
        topLeft = start,
        size = Size(trackWidth, thickness),
        cornerRadius = radius
    )
    // Reading playback in the draw phase keeps time updates out of the layout.
    val filled = trackWidth * playbackProgress().coerceIn(0f, 1f)
    if (filled > 0f) {
        drawRoundRect(
            color = Color(0xFFDDAD77),
            topLeft = start,
            size = Size(filled, thickness),
            cornerRadius = radius
        )
    }
}

internal fun Modifier.navigationGlassSurface(lightFraction: Float): Modifier {
    val top = lerp(Color.White.copy(alpha = 0.17f), Color.White.copy(alpha = 0.35f), lightFraction)
    val middle = lerp(Color.White.copy(alpha = 0.035f), Color.White.copy(alpha = 0.06f), lightFraction)
    val base = lerp(Color(0xFF303946).copy(alpha = 0.22f), Color(0xFFE9F1F7).copy(alpha = 0.22f), lightFraction)
    return immersiveGlassPill(lightFraction = lightFraction)
        .background(Brush.verticalGradient(0f to top, 0.55f to middle, 1f to base))
}
