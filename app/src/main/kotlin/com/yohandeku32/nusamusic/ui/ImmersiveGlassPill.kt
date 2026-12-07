package com.yohandeku32.nusamusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Thin material over the artwork blur for the Hi-Res badge. */
internal fun Modifier.immersiveGlassPill(
    radius: Dp = 100.dp,
    lightMode: Boolean = false,
    lightFraction: Float = if (lightMode) 1f else 0f
): Modifier {
    val shape = RoundedCornerShape(radius)
    val fill = lerp(Color.White.copy(alpha = 0.09f), Color.Black.copy(alpha = 0.055f), lightFraction)
    val outline = lerp(Color.White.copy(alpha = 0.08f), Color.Black.copy(alpha = 0.09f), lightFraction)
    return clip(shape).background(fill).border(1.dp, outline, shape)
}
