package com.yohandeku32.nusamusic.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yohandeku32.nusamusic.data.AudioCodecInfo
import java.text.NumberFormat
import kotlin.math.roundToInt

internal val AudioCodecInfo.losslessCodecLabel: String?
    get() = losslessCodecName

@Composable
internal fun LosslessAudioFormat(
    info: AudioCodecInfo?,
    contentColor: Color,
    modifier: Modifier = Modifier,
    showStreamDetails: Boolean = false,
    bitrateBps: Int? = null
) {
    val format = info ?: return
    val codec = format.losslessCodecLabel ?: return
    val bitDepth = format.bitDepth?.takeIf { it > 0 }
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val details = remember(format, showStreamDetails, bitrateBps, locale) {
        buildList {
            add(codec)
            bitDepth?.let { add("$it-bit") }
            if (showStreamDetails) {
                val number = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 3 }
                format.sampleRateHz?.takeIf { it > 0 }?.let { add(number.format(it / 1000.0) + " kHz") }
                bitrateBps?.takeIf { it > 0 }?.let { add(number.format((it / 1000.0).roundToInt()) + " kbps") }
            }
        }.joinToString(" · ")
    }

    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (format.isHiRes) "Hi-Res" else "Lossless",
            color = contentColor,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier
                .border(
                    1.dp, contentColor.copy(alpha = 0.34f),
                    if (showStreamDetails) RoundedCornerShape(5.dp) else RoundedCornerShape(percent = 50)
                )
                .padding(horizontal = 7.dp, vertical = 3.dp)
        )
        Text(
            text = details,
            color = contentColor.copy(alpha = 0.72f),
            fontSize = 11.sp,
            lineHeight = 13.sp,
            maxLines = if (showStreamDetails) 2 else 1,
            overflow = if (showStreamDetails) TextOverflow.Ellipsis else TextOverflow.Clip
        )
    }
}
