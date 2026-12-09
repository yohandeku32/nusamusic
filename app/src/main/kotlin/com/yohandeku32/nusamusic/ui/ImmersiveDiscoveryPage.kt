package com.yohandeku32.nusamusic.ui

import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yohandeku32.nusamusic.data.AppleArtistPortraitLoader
import com.yohandeku32.nusamusic.data.DiscoveryAlbum
import com.yohandeku32.nusamusic.data.DiscoveryArtist
import com.yohandeku32.nusamusic.data.DiscoveryContent
import com.yohandeku32.nusamusic.data.DiscoveryLibrary
import com.yohandeku32.nusamusic.data.PlaybackHistory
import com.yohandeku32.nusamusic.model.Song
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val discoveryYellow = Color(0xFFF2D535)
private val discoveryMuted = Color(0xFFADADAD)
private fun discoveryText(id: String, en: String) =
    if (Locale.getDefault().language == "id") id else en

@Composable
internal fun ImmersiveDiscoveryPage(
    songs: List<Song>, currentSong: Song?, isPlaying: Boolean,
    listState: LazyListState, isVisible: Boolean, isSettled: Boolean, onBack: () -> Unit,
    onArtist: (String) -> Unit, onAlbum: (DiscoveryAlbum) -> Unit,
    onPlay: (Song, List<Song>) -> Unit, onTogglePlay: () -> Unit,
    onLibrary: () -> Unit, artwork: @Composable (Song, Modifier) -> Unit,
    trackArtwork: @Composable (Song, Modifier) -> Unit
) {
    val context = LocalContext.current
    val countsPrefs = remember(context) { PlaybackHistory.preferences(context) }
    val recentPrefs = remember(context) { PlaybackHistory.recentPreferences(context) }
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(countsPrefs, recentPrefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> revision++ }
        countsPrefs.registerOnSharedPreferenceChangeListener(listener)
        recentPrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            countsPrefs.unregisterOnSharedPreferenceChangeListener(listener)
            recentPrefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }
    val content by produceState<DiscoveryContent?>(null, songs, revision) {
        value = withContext(Dispatchers.Default) {
            DiscoveryLibrary.build(songs, PlaybackHistory.counts(countsPrefs),
                PlaybackHistory.counts(recentPrefs))
        }
    }
    BackHandler(enabled = isVisible, onBack = onBack)
    Box(Modifier.fillMaxSize().background(Color(0xFF101116))) {
        val data = content
        if (data == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(24.dp), color = discoveryYellow)
        } else {
            DiscoveryFeed(data, songs, currentSong, isPlaying, listState,
                onArtist, onAlbum, onPlay, onTogglePlay, onLibrary, artwork,
                artistArtwork = { artist, modifier ->
                    DiscoveryArtistArtwork(artist, modifier, artwork, isVisible && isSettled)
                }, trackArtwork = trackArtwork)
        }
    }
}

@Composable
internal fun DiscoveryFeed(
    data: DiscoveryContent, songs: List<Song>, currentSong: Song?, isPlaying: Boolean,
    listState: LazyListState, onArtist: (String) -> Unit, onAlbum: (DiscoveryAlbum) -> Unit,
    onPlay: (Song, List<Song>) -> Unit, onTogglePlay: () -> Unit,
    onLibrary: () -> Unit, artwork: @Composable (Song, Modifier) -> Unit,
    artistArtwork: @Composable (DiscoveryArtist, Modifier) -> Unit = { artist, modifier ->
        DiscoveryArtistArtwork(artist, modifier, artwork)
    },
    trackArtwork: @Composable (Song, Modifier) -> Unit = artwork
) {
    val rankedQueue = remember(data.topTracks) { data.topTracks.map { it.song } }
    LazyColumn(
        state = listState, modifier = Modifier.fillMaxSize().testTag("discovery-feed"),
        contentPadding = PaddingValues(bottom = 104.dp)
    ) {
        item(key = "discover-heading") {
            DiscoverySummary(data.totalPlays, onLibrary)
        }
        if (songs.isEmpty()) item(key = "discover-empty") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 40.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(discoveryText("Belum ada lagu", "No songs yet"), color = Color.White,
                    fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text(discoveryText("Tambahkan musik melalui Library untuk mulai menjelajah.",
                    "Add music through Library to start exploring."), color = discoveryMuted,
                    fontSize = 15.sp, lineHeight = 22.sp)
            }
        }
        val rankedArtists = if (data.hasListeningHistory) data.artists.filter { it.plays > 0L } else emptyList()
        val visibleArtists = rankedArtists.ifEmpty { data.artists }
        if (visibleArtists.isNotEmpty()) item(key = "discover-artists") {
            Column(Modifier.padding(top = 28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                DiscoverySectionTitle(if (rankedArtists.isNotEmpty())
                    discoveryText("Artis teratas", "Top artists")
                    else discoveryText("Artis di koleksimu", "Your artists"))
                LazyRow(contentPadding = PaddingValues(horizontal = 22.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(visibleArtists, key = { _, artist -> artist.key }) { index, artist ->
                        DiscoveryArtistCard(artist, index.takeIf { rankedArtists.isNotEmpty() }?.plus(1),
                            onClick = { onArtist(artist.name) }, artwork = artistArtwork)
                    }
                }
            }
        }
        if (data.topTracks.isNotEmpty()) {
            item(key = "discover-top-tracks") {
                DiscoverySectionTitle(discoveryText("Lagu teratas", "Top songs"),
                    Modifier.padding(top = 30.dp, bottom = 16.dp))
            }
            itemsIndexed(data.topTracks, key = { _, track -> "ranked:" + track.song.uri },
                contentType = { _, _ -> "ranked-track" }) { index, track ->
                val active = track.song.uri == currentSong?.uri
                val play = { if (active) onTogglePlay() else onPlay(track.song, rankedQueue) }
                val shape = RoundedCornerShape(
                    topStart = if (index == 0) 18.dp else 0.dp,
                    topEnd = if (index == 0) 18.dp else 0.dp,
                    bottomStart = if (index == data.topTracks.lastIndex) 18.dp else 0.dp,
                    bottomEnd = if (index == data.topTracks.lastIndex) 18.dp else 0.dp
                )
                Column(Modifier.padding(horizontal = 22.dp).clip(shape).background(Color(0xFF191A21))) {
                    DiscoveryRankedTrack(track.song, index + 1, track.plays, active, isPlaying,
                        play, trackArtwork)
                    if (index < data.topTracks.lastIndex) {
                        HorizontalDivider(Modifier.padding(start = 92.dp, end = 12.dp),
                            color = Color.White.copy(alpha = 0.09f))
                    }
                }
            }
        }
        if (data.albums.isNotEmpty()) item(key = "discover-albums") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DiscoverySectionTitle(discoveryText("Album di koleksi", "Albums in your library"))
                LazyRow(contentPadding = PaddingValues(horizontal = 22.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(data.albums, key = { it.key }) { album ->
                        Column(Modifier.width(154.dp).testTag("discovery-album:${album.key}").clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button, onClickLabel = discoveryText("Buka album", "Open album")) {
                                onAlbum(album)
                            }) {
                            artwork(album.tracks.first(), Modifier.fillMaxWidth().aspectRatio(1f)
                                .clip(RoundedCornerShape(5.dp)).background(Color(0xFF222222)))
                            Text(album.title, Modifier.padding(top = 9.dp), color = Color.White,
                                fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(album.artist, Modifier.padding(top = 5.dp), color = discoveryMuted,
                                fontSize = 12.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        if (songs.isNotEmpty()) {
            item(key = "discover-recent-heading") {
                DiscoverySectionTitle(discoveryText("Baru diputar", "Recently played"),
                    Modifier.padding(top = 30.dp, bottom = 16.dp))
            }
            if (data.recent.isEmpty()) item(key = "discover-recent-empty") {
                Text(discoveryText("Riwayat akan muncul setelah Anda mendengarkan lagu.",
                    "Your listening history will appear here."), color = discoveryMuted,
                    fontSize = 14.sp, lineHeight = 21.sp,
                    modifier = Modifier.padding(horizontal = 22.dp))
            }
            items(data.recent, key = { "recent:" + it.uri }, contentType = { "recent-track" }) { song ->
                val active = song.uri == currentSong?.uri
                val play = { if (active) onTogglePlay() else onPlay(song, data.recent) }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button, onClick = play)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    trackArtwork(song, Modifier.size(48.dp).clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF252525)))
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(song.title, color = if (active) discoveryYellow else Color.White,
                            fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(song.artist, color = discoveryMuted, fontSize = 12.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = play, modifier = Modifier.size(48.dp)) {
                        Icon(if (active && isPlaying) NusaPlayerIcons.Pause else NusaPlayerIcons.Play,
                            if (active && isPlaying) discoveryText("Jeda", "Pause") else discoveryText("Putar", "Play"),
                            tint = discoveryYellow, modifier = Modifier.size(21.dp))
                    }
                }
            }
        }
    }
}

private fun formattedCount(count: Long): String = NumberFormat.getIntegerInstance().format(count)

private fun playCountLabel(count: Long): String =
    formattedCount(count) + " " + discoveryText("kali diputar", if (count == 1L) "play" else "plays")

@Composable
private fun DiscoverySummary(totalPlays: Long, onLibrary: () -> Unit) {
    Column(Modifier.fillMaxWidth().drawWithCache {
        val glow = Brush.radialGradient(
            colors = listOf(Color(0xFF714619), Color(0xFF38261F), Color.Transparent),
            center = Offset(size.width * 0.91f, size.height * 0.15f),
            radius = size.width * 0.72f
        )
        onDrawBehind { drawRect(glow) }
    }.padding(start = 22.dp, top = 26.dp, end = 22.dp, bottom = 14.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Text(discoveryText("Jelajahi", "Discover"), Modifier.weight(1f), color = Color.White,
                fontSize = 23.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)
            OutlinedButton(onClick = onLibrary,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                Text(discoveryText("Daftar lagu", "Open Library"), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (totalPlays > 0L) {
            Text(formattedCount(totalPlays), Modifier.padding(top = 20.dp), color = Color.White,
                fontSize = 58.sp, lineHeight = 62.sp, fontWeight = FontWeight.Bold)
            Text(discoveryText("Total pemutaran di koleksimu", "Total plays in your library"),
                Modifier.padding(top = 6.dp), color = discoveryMuted, fontSize = 15.sp, lineHeight = 21.sp)
        }
    }
}

@Composable
private fun DiscoveryArtistCard(
    artist: DiscoveryArtist, rank: Int?, onClick: () -> Unit,
    artwork: @Composable (DiscoveryArtist, Modifier) -> Unit
) {
    Box(Modifier.width(244.dp).aspectRatio(0.78f)
        .testTag("discovery-artist:" + artist.key)
        .clip(RoundedCornerShape(22.dp)).background(Color(0xFF23242B))
        .clickable(role = Role.Button, onClickLabel = discoveryText("Buka artis", "Open artist"), onClick = onClick)) {
        artwork(artist, Modifier.matchParentSize())
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.43f), 0.4f to Color.Transparent,
            0.64f to Color.Black.copy(alpha = 0.14f), 1f to Color.Black.copy(alpha = 0.92f)
        )))
        if (rank != null) {
            Text(rank.toString(), Modifier.align(Alignment.TopStart).padding(14.dp),
                color = Color.White, fontSize = 37.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.align(Alignment.BottomStart).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(artist.name, color = Color.White, fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (rank != null) {
                Text(playCountLabel(artist.plays), color = Color(0xFFE4E2E6),
                    fontSize = 14.sp, lineHeight = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun DiscoveryRankedTrack(
    song: Song, rank: Int, plays: Long, active: Boolean, isPlaying: Boolean, onPlay: () -> Unit,
    artwork: @Composable (Song, Modifier) -> Unit
) {
    Row(Modifier.fillMaxWidth().testTag("discovery-top:" + song.uri)
        .clickable(role = Role.Button, onClick = onPlay).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(rank.toString(), Modifier.widthIn(min = 22.dp), textAlign = TextAlign.Center,
            color = discoveryMuted, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        artwork(song, Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF25252C)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(song.title, color = if (active) discoveryYellow else Color.White,
                fontSize = 15.sp, lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(song.artist, color = discoveryMuted, fontSize = 13.sp, lineHeight = 18.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(playCountLabel(plays), color = discoveryMuted, fontSize = 12.sp, lineHeight = 17.sp)
        }
        Icon(if (active && isPlaying) NusaPlayerIcons.Pause else NusaPlayerIcons.Play,
            if (active && isPlaying) discoveryText("Jeda lagu teratas", "Pause top song")
            else discoveryText("Putar lagu teratas", "Play top song"),
            tint = if (active) discoveryYellow else Color.White, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun DiscoverySectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(horizontal = 22.dp), color = Color.White,
        fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun DiscoveryArtistArtwork(
    artist: DiscoveryArtist, modifier: Modifier, artwork: @Composable (Song, Modifier) -> Unit,
    loadAllowed: Boolean = true
) {
    val context = LocalContext.current
    var portrait by remember(artist.key) { mutableStateOf(AppleArtistPortraitLoader.cached(artist.name)) }
    LaunchedEffect(artist.key, loadAllowed) {
        if (loadAllowed && portrait == null) portrait = AppleArtistPortraitLoader.warm(context, artist.name)
    }
    val image = portrait
    if (image != null) Image(image.asImageBitmap(), null, modifier, contentScale = ContentScale.Crop)
    else artwork(artist.tracks.first(), modifier)
}
