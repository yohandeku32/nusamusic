package com.yohandeku32.nusamusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ImmersiveQueueSheet(
    queue: PlaybackQueueSnapshot,
    onDismiss: () -> Unit,
    onPlay: (PlaybackQueueTrack) -> Unit
) {
    val palette = immersiveColors(false)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.surface,
        contentColor = palette.primaryText
    ) {
        LazyColumn(
            Modifier.fillMaxWidth().heightIn(max = 520.dp),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            item {
                Text(queueText("Antrean lagu", "Playback queue"), fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 12.dp))
            }
            queue.current?.let { current ->
                item {
                    Text(queueText("Lagu saat ini", "Current track"), color = palette.secondaryText,
                        fontSize = 13.sp, modifier = Modifier.padding(bottom = 4.dp))
                    QueueTrackRow(current, Modifier.clip(RoundedCornerShape(12.dp)).background(palette.activeRow))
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
                    QueueTrackRow(track, Modifier.clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button) { onPlay(track) })
                }
            }
        }
    }
}

@Composable
private fun QueueTrackRow(track: PlaybackQueueTrack, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 9.dp)) {
        Text(track.title.ifBlank { queueText("Lagu tanpa judul", "Untitled track") },
            fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (track.artist.isNotBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(track.artist, fontSize = 12.sp, color = immersiveColors(false).secondaryText,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
