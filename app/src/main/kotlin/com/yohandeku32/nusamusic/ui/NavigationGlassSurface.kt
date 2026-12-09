package com.yohandeku32.nusamusic.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

@Composable
internal fun MiniPlayerSurface(
    backdrop: GraphicsLayer?,
    backdropOffset: IntOffset,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(percent = 50)
    val tint = Color(0xFF191B20)
    Box(modifier.clip(shape).border(1.dp, Color.White.copy(alpha = 0.18f), shape)) {
        if (backdrop != null) {
            Canvas(Modifier.matchParentSize().graphicsLayer {
                val radius = 8.dp.toPx()
                renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
            }) {
                // Sample the portal at the dock's position and blur only this small layer.
                if (drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                    translate(-backdropOffset.x.toFloat(), -backdropOffset.y.toFloat()) {
                        drawLayer(backdrop)
                    }
                }
            }
        }
        Box(Modifier.matchParentSize().background(tint.copy(alpha = if (backdrop == null) 1f else 0.78f)))
    }
}

internal fun Modifier.miniPlayerProgress(
    playbackProgress: (() -> Float)?
): Modifier = drawBehind {
    if (playbackProgress == null || size.width <= 0f) return@drawBehind

    val trackWidth = size.width
    val thickness = 2.dp.toPx()
    val start = Offset(0f, size.height - 3.dp.toPx())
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
