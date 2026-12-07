package com.yohandeku32.nusamusic.ui

import android.media.AudioManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

internal val ImmersiveSliderTrackHeight = 5.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ImmersiveVolumeSlider(
    tint: Color,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val audio = remember(context) { context.getSystemService(AudioManager::class.java) } ?: return
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var volume by remember(audio) { mutableStateOf(audio.mediaVolume()) }

    LaunchedEffect(audio, lifecycle, active) {
        if (!active) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // Refresh while visible so hardware keys and audio route changes also update the slider.
            while (true) {
                volume = audio.mediaVolume()
                delay(500L)
            }
        }
    }

    val label = if (Locale.getDefault().language == "id") "Volume media" else "Media volume"
    val controlTint = tint.copy(alpha = if (volume.adjustable) 0.86f else 0.42f)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(Icons.Default.VolumeDown, null, Modifier.size(17.dp), tint = controlTint)
        Slider(
            value = volume.level.toFloat(),
            onValueChange = { value ->
                val level = value.roundToInt()
                if (level != volume.level) {
                    runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, level, 0) }
                    volume = audio.mediaVolume()
                }
            },
            modifier = Modifier.weight(1f).semantics { contentDescription = label },
            enabled = active && volume.adjustable,
            valueRange = volume.min.toFloat()..volume.max.toFloat(),
            steps = (volume.max - volume.min - 1).coerceAtLeast(0),
            thumb = { Spacer(Modifier.size(0.dp, ImmersiveSliderTrackHeight)) },
            track = {
                Box(
                    Modifier.fillMaxWidth()
                        .height(ImmersiveSliderTrackHeight)
                        .clip(RoundedCornerShape(50))
                        .background(controlTint.copy(alpha = 0.28f))
                ) {
                    Box(Modifier.fillMaxWidth(volume.fraction).height(ImmersiveSliderTrackHeight).background(controlTint))
                }
            }
        )
        Icon(Icons.Default.VolumeUp, null, Modifier.size(17.dp), tint = controlTint)
    }
}

private data class MediaVolume(val min: Int, val max: Int, val level: Int, val adjustable: Boolean) {
    val fraction: Float
        get() = if (max > min) (level - min).toFloat() / (max - min) else 0f
}

private fun AudioManager.mediaVolume(): MediaVolume {
    val stream = AudioManager.STREAM_MUSIC
    val min = getStreamMinVolume(stream)
    val max = getStreamMaxVolume(stream).coerceAtLeast(min)
    val level = getStreamVolume(stream).coerceIn(min, max)
    return MediaVolume(min, max, level, !isVolumeFixed && max > min)
}
