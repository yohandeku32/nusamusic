package com.yohandeku32.nusamusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.ListMusic
import com.composables.icons.lucide.MessageSquareQuote
import com.composables.icons.lucide.Music
import java.util.Locale

internal val ImmersiveMiniDockHeight = 64.dp

private fun dockText(id: String, en: String) = if (Locale.getDefault().language == "id") id else en

@Composable
internal fun ImmersiveMiniPlayerControls(
    title: String,
    artist: String,
    artwork: @Composable (Modifier) -> Unit,
    hasSong: Boolean,
    isPlaying: Boolean,
    ink: Color,
    enabled: Boolean,
    onExpand: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onLyrics: (() -> Unit)?,
    onQueue: (() -> Unit)?,
    playbackProgress: (() -> Float)?,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier) {
        val sidePadding = when {
            maxWidth >= 300.dp -> 22.dp
            maxWidth >= 220.dp -> 18.dp
            else -> 14.dp
        }
        val controlsWidth = (maxWidth - sidePadding * 2).coerceAtLeast(0.dp)
        val showTitles = controlsWidth >= 144.dp
        val showShortcuts = controlsWidth >= 232.dp
        Row(
            Modifier.fillMaxSize().padding(start = sidePadding, end = sidePadding, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val expandLabel = dockText("Buka pemutar", "Expand player")
            Row(
                Modifier.weight(1f).fillMaxHeight()
                    .miniPlayerProgress(playbackProgress)
                    .padding(bottom = 4.dp)
                    .clickable(enabled = enabled, role = Role.Button, onClick = onExpand)
                    .semantics { contentDescription = expandLabel },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    Modifier.size(if (showShortcuts) 36.dp else 40.dp).clip(RoundedCornerShape(8.dp))
                        .background(ink.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (hasSong) artwork(Modifier.matchParentSize())
                    else Icon(Lucide.Music, null, Modifier.size(17.dp), tint = ink.copy(alpha = 0.64f))
                }
                if (showTitles) {
                    Column(Modifier.weight(1f)) {
                        Text(title, color = ink, fontSize = 13.sp, lineHeight = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(artist, color = ink.copy(alpha = 0.72f), fontSize = 11.sp, lineHeight = 13.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (controlsWidth >= 92.dp) {
                IconButton(
                    onClick = onPlayPause, enabled = enabled && hasSong,
                    modifier = Modifier.size(40.dp, 48.dp)
                ) {
                    Icon(
                        if (isPlaying) NusaPlayerIcons.Pause else NusaPlayerIcons.Play,
                        if (isPlaying) dockText("Jeda", "Pause") else dockText("Putar", "Play"),
                        Modifier.size(22.dp), tint = ink.copy(alpha = if (hasSong) 1f else 0.38f)
                    )
                }
            }
            if (controlsWidth >= 136.dp) {
                IconButton(
                    onClick = onNext, enabled = enabled && hasSong,
                    modifier = Modifier.size(40.dp, 48.dp)
                ) {
                    Icon(NusaPlayerIcons.Next, dockText("Berikutnya", "Next"),
                        Modifier.size(22.dp), tint = ink.copy(alpha = if (hasSong) 1f else 0.38f))
                }
            }
            if (showShortcuts && onLyrics != null) {
                IconButton(onClick = onLyrics, enabled = enabled && hasSong,
                    modifier = Modifier.size(40.dp, 48.dp)) {
                    Icon(Lucide.MessageSquareQuote, dockText("Lirik", "Lyrics"),
                        modifier = Modifier.size(19.dp), tint = ink)
                }
            }
            if (showShortcuts && onQueue != null) {
                IconButton(onClick = onQueue, enabled = enabled && hasSong,
                    modifier = Modifier.size(40.dp, 48.dp)) {
                    Icon(Lucide.ListMusic, dockText("Antrean lagu", "Playback queue"),
                        modifier = Modifier.size(19.dp), tint = ink)
                }
            }
        }
    }
}
