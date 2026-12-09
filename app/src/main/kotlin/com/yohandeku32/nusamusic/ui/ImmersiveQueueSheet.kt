package com.yohandeku32.nusamusic.ui

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

internal data class PlaybackQueueTrack(val index: Int, val mediaId: String, val title: String, val artist: String)

internal data class PlaybackQueueSnapshot(
    val current: PlaybackQueueTrack?,
    val upcoming: List<PlaybackQueueTrack>
)

private fun queueText(id: String, en: String) = if (Locale.getDefault().language == "id") id else en

@Composable
internal fun ImmersiveQueuePanel(
    queue: PlaybackQueueSnapshot,
    onPlay: (PlaybackQueueTrack) -> Unit,
    artwork: @Composable (PlaybackQueueTrack, Modifier) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = immersiveColors(false)
    val listState = rememberLazyListState()
    val rowShape = RoundedCornerShape(12.dp)
    LazyColumn(
        modifier = modifier.queueBottomEdge { queue.upcoming.isNotEmpty() && listState.canScrollForward },
        state = listState,
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        item {
            Text(
                queueText("Antrean lagu", "Playback queue"),
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 12.dp)
            )
        }
        queue.current?.let { current ->
            item {
                Text(queueText("Lagu saat ini", "Current track"), color = Color.White,
                    fontSize = 13.sp, modifier = Modifier.padding(bottom = 4.dp))
                QueueTrackRow(
                    current,
                    modifier = Modifier.clip(rowShape).background(palette.activeRow)
                ) { artwork(current, it) }
            }
        }
        item {
            Text(queueText("Berikutnya", "Up next"), color = Color.White,
                fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
        }
        if (queue.upcoming.isEmpty()) {
            item {
                Text(queueText("Belum ada lagu berikutnya.", "No upcoming tracks."),
                    color = Color.White, modifier = Modifier.padding(vertical = 12.dp))
            }
        } else {
            items(queue.upcoming, key = { it.index }) { track ->
                QueueTrackRow(
                    track,
                    modifier = Modifier.clip(rowShape).clickable(role = Role.Button) { onPlay(track) }
                ) { artwork(track, it) }
            }
        }
    }
}

@Composable
private fun Modifier.queueBottomEdge(enabled: () -> Boolean): Modifier {
    val hardwareAccelerated = LocalView.current.isHardwareAccelerated
    val blur = remember(hardwareAccelerated) {
        if (hardwareAccelerated && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { QueueEdgeBlur() }.getOrNull()
        } else null
    }

    // The effect sees only the queue viewport; the artwork backdrop and player controls
    // are drawn in separate layers. Skip the effect when the final song is reachable.
    return if (blur != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        graphicsLayer {
            clip = true
            val bandHeight = 48.dp.toPx().coerceAtMost(size.height * 0.18f)
            renderEffect = if (bandHeight > 0f && enabled()) {
                blur.effect(size.height - bandHeight, bandHeight, 4.dp.toPx())
            } else null
        }
    } else {
        graphicsLayer {
            compositingStrategy = if (enabled()) CompositingStrategy.Offscreen else CompositingStrategy.Auto
        }.drawWithCache {
            val height = size.height.coerceAtLeast(1f)
            val bandHeight = 48.dp.toPx().coerceAtMost(height * 0.18f)
            val mask = Brush.verticalGradient(
                colors = listOf(Color.White, Color.Transparent),
                startY = height - bandHeight,
                endY = height
            )
            onDrawWithContent {
                drawContent()
                if (enabled()) drawRect(mask, blendMode = BlendMode.DstIn)
            }
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class QueueEdgeBlur {
    // A weighted 3x3 kernel samples only the feathered band. The rest of the
    // viewport takes one sample, even while the list is scrolling.
    private val shader = RuntimeShader("""
        uniform shader queueContent;
        uniform float edgeStart;
        uniform float edgeHeight;
        uniform float maxRadius;

        half4 main(float2 p) {
            half4 center = queueContent.eval(p);
            if (p.y <= edgeStart) return center;
            float progress = clamp((p.y - edgeStart) / edgeHeight, 0.0, 1.0);
            float radius = maxRadius * progress;
            float2 x = float2(radius, 0.0);
            float2 y = float2(0.0, radius);
            half4 sides = queueContent.eval(p + x) + queueContent.eval(p - x)
                        + queueContent.eval(p + y) + queueContent.eval(p - y);
            half4 corners = queueContent.eval(p + x + y) + queueContent.eval(p + x - y)
                          + queueContent.eval(p - x + y) + queueContent.eval(p - x - y);
            return (center * 0.25 + sides * 0.125 + corners * 0.0625)
                 * half(1.0 - smoothstep(0.0, 1.0, progress));
        }
    """.trimIndent())

    fun effect(edgeStart: Float, edgeHeight: Float, radius: Float): androidx.compose.ui.graphics.RenderEffect {
        shader.setFloatUniform("edgeStart", edgeStart)
        shader.setFloatUniform("edgeHeight", edgeHeight)
        shader.setFloatUniform("maxRadius", radius)
        return RenderEffect.createRuntimeShaderEffect(shader, "queueContent").asComposeRenderEffect()
    }
}

@Composable
private fun QueueTrackRow(
    track: PlaybackQueueTrack,
    modifier: Modifier = Modifier,
    artwork: @Composable (Modifier) -> Unit
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        artwork(Modifier.size(42.dp).clip(RoundedCornerShape(7.dp)))
        Column(Modifier.weight(1f)) {
            Text(track.title.ifBlank { queueText("Lagu tanpa judul", "Untitled track") },
                color = Color.White, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (track.artist.isNotBlank()) {
                Spacer(Modifier.height(1.dp))
                Text(track.artist, fontSize = 12.sp, lineHeight = 14.sp, color = Color.White,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
