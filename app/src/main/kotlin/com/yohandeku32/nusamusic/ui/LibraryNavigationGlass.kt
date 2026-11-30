package com.yohandeku32.nusamusic.ui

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
import androidx.compose.ui.graphics.TileMode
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
            val radius = 16.dp.toPx()
            lens?.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)

            val body = Brush.verticalGradient(
                0f to tint.copy(alpha = 0.79f),
                0.5f to tint.copy(alpha = 0.58f),
                1f to tint.copy(alpha = 0.72f)
            )
            val reflection = Brush.verticalGradient(
                0f to Color.White.copy(alpha = if (lightMode) 0.4f else 0.21f),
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
                }
                drawRect(body)
                drawRect(reflection)
                drawContent()
            }
        }
}
