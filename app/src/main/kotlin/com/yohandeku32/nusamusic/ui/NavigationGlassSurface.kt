package com.yohandeku32.nusamusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

private val miniPlayerFrost = Brush.verticalGradient(
    0f to Color.White,
    0.55f to Color(0xFFF9FAFC),
    1f to Color(0xFFECEFF3)
)

// A soft, opaque fill has the same appearance over either library theme.
internal fun Modifier.frostedMiniPlayerSurface(): Modifier =
    background(miniPlayerFrost, RoundedCornerShape(percent = 50))

internal fun Modifier.navigationGlassSurface(lightFraction: Float): Modifier {
    val top = lerp(Color.White.copy(alpha = 0.17f), Color.White.copy(alpha = 0.35f), lightFraction)
    val middle = lerp(Color.White.copy(alpha = 0.035f), Color.White.copy(alpha = 0.06f), lightFraction)
    val base = lerp(Color(0xFF303946).copy(alpha = 0.22f), Color(0xFFE9F1F7).copy(alpha = 0.22f), lightFraction)
    return immersiveGlassPill(lightFraction = lightFraction)
        .background(Brush.verticalGradient(0f to top, 0.55f to middle, 1f to base))
}
