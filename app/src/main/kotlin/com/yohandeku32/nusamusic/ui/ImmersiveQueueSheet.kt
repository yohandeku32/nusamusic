package com.yohandeku32.nusamusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
    artwork: @Composable (PlaybackQueueTrack, Modifier, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = immersiveColors(false)
    val listState = rememberLazyListState()
    val idle by remember(listState) { derivedStateOf { !listState.isScrollInProgress } }
    val rowShape = RoundedCornerShape(12.dp)
    LazyColumn(
        modifier = modifier,
        state = listState,
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        item {
            Text(
                queueText("Antrean lagu", "Playback queue"),
                color = palette.primaryText,
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 12.dp)
            )
        }
        queue.current?.let { current ->
            item {
                Text(queueText("Lagu saat ini", "Current track"), color = palette.secondaryText,
                    fontSize = 13.sp, modifier = Modifier.padding(bottom = 4.dp))
                QueueTrackRow(
                    current, palette.primaryText, palette.secondaryText,
                    modifier = Modifier.clip(rowShape).background(palette.activeRow)
                ) { artwork(current, it, idle) }
            }
        }
        item {
            Text(queueText("Berikutnya", "Up next"), color = palette.secondaryText,
                fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
        }
        if (queue.upcoming.isEmpty()) {
            item {
                Text(queueText("Belum ada lagu berikutnya.", "No upcoming tracks."),
                    color = palette.secondaryText, modifier = Modifier.padding(vertical = 12.dp))
            }
        } else {
            items(queue.upcoming, key = { it.index }) { track ->
                QueueTrackRow(
                    track, palette.primaryText, palette.secondaryText,
                    modifier = Modifier.clip(rowShape).clickable(role = Role.Button) { onPlay(track) }
                ) { artwork(track, it, idle) }
            }
        }
    }
}

@Composable
private fun QueueTrackRow(
    track: PlaybackQueueTrack,
    titleColor: Color,
    artistColor: Color,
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
                color = titleColor, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (track.artist.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(track.artist, fontSize = 12.sp, color = artistColor,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
