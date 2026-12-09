package com.yohandeku32.nusamusic.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yohandeku32.nusamusic.data.AudioCodecInfo

internal val AudioCodecInfo.losslessCodecLabel: String?
    get() = when (codecName) {
        "FLAC" -> "FLAC"
        "Apple Lossless", "ALAC" -> "ALAC"
        else -> null
    }

@Composable
internal fun LosslessAudioFormat(
    info: AudioCodecInfo?,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    val codec = info?.losslessCodecLabel ?: return
    val bitDepth = info.bitDepth?.takeIf { it > 0 }

    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (info.isHiRes) "Hi-Res" else "Lossless",
            color = contentColor,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier
                .border(1.dp, contentColor.copy(alpha = 0.34f), RoundedCornerShape(percent = 50))
                .padding(horizontal = 7.dp, vertical = 3.dp)
        )
        Text(
            text = if (bitDepth == null) codec else "$codec · $bitDepth-bit",
            color = contentColor.copy(alpha = 0.72f),
            fontSize = 11.sp,
            lineHeight = 13.sp,
            maxLines = 1
        )
    }
}
