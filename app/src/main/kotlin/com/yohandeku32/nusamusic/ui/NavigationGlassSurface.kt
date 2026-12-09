package com.yohandeku32.nusamusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

internal fun Modifier.solidMiniPlayerSurface(
    playbackProgress: (() -> Float)?,
    progressAlpha: Float
): Modifier = background(Color.White, RoundedCornerShape(16.dp)).drawBehind {
    if (playbackProgress == null || progressAlpha <= 0f) return@drawBehind

    val inset = 10.dp.toPx()
    val trackWidth = (size.width - 2 * inset).coerceAtLeast(0f)
    if (trackWidth == 0f) return@drawBehind
    val thickness = 2.dp.toPx()
    val start = Offset(inset, size.height - 5.dp.toPx())
    val radius = CornerRadius(thickness / 2)
    drawRoundRect(
        color = Color(0xFFE2E0DE).copy(alpha = progressAlpha),
        topLeft = start,
        size = Size(trackWidth, thickness),
        cornerRadius = radius
    )
    // Reading playback in the draw phase keeps time updates out of the layout.
    val filled = trackWidth * playbackProgress().coerceIn(0f, 1f)
    if (filled > 0f) {
        drawRoundRect(
            color = Color(0xFF9B7049).copy(alpha = progressAlpha),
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
