package com.yohandeku32.nusamusic.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Shuffle
import com.yohandeku32.nusamusic.data.AppleMusicAlbumInfo
import com.yohandeku32.nusamusic.data.AppleMusicAlbumInfoLoader
import com.yohandeku32.nusamusic.data.AppleMusicAnimatedArtworkLoader
import com.yohandeku32.nusamusic.data.AudioCodecInfo
import com.yohandeku32.nusamusic.data.AudioCodecLoader
import com.yohandeku32.nusamusic.model.Song
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

private val albumBackground = Color(0xFF141518)
private val albumPanel = Color(0xFF26282E)
private val albumInk = Color(0xFFF7F8FA)
private val albumMuted = Color(0xFFB4B8C1)
internal const val AlbumHeroScrimAlpha = 0.86f

private fun albumText(id: String, en: String) = if (Locale.getDefault().language == "id") id else en

@Composable
internal fun ImmersiveAlbumPage(
    title: String,
    artist: String,
    tracks: List<Song>,
    currentSong: Song?,
    visible: Boolean,
    animatedArtworkEnabled: Boolean,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onPlay: (Song, List<Song>) -> Unit,
    artwork: @Composable (Song, Modifier) -> Unit,
    coverArtwork: @Composable (Song, Modifier) -> Unit = artwork,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    val coverSong = tracks.firstOrNull() ?: return
    val albumTitle = title.ifBlank { albumText("Album tanpa judul", "Untitled album") }
    val artistName = artist.ifBlank { albumText("Artis tidak dikenal", "Unknown artist") }
    var info by remember(artist, title) { mutableStateOf<AppleMusicAlbumInfo?>(null) }
    var description by remember(artist, title) { mutableStateOf<String?>(null) }
    var motionUrls by remember(artist, title, animatedArtworkEnabled) { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(visible, artist, title) {
        if (!visible || title.isBlank()) return@LaunchedEffect
        val result = AppleMusicAlbumInfoLoader.load(artist, title)
        info = result
        description = result?.appleMusicUrl?.let { AppleMusicAlbumInfoLoader.editorialNotes(it) }
    }
    LaunchedEffect(visible, artist, title, animatedArtworkEnabled) {
        if (visible && animatedArtworkEnabled && title.isNotBlank()) {
            motionUrls = AppleMusicAnimatedArtworkLoader.loadAlbumMotionUrls(artist, title)
        }
    }

    val context = LocalContext.current
    val trackUris = remember(tracks) { tracks.map(Song::uri).toHashSet() }
    val formatUri = currentSong?.uri?.takeIf { it in trackUris } ?: coverSong.uri
    var audioFormat by remember(formatUri) { mutableStateOf(AudioCodecLoader.cached(formatUri)) }
    LaunchedEffect(visible, formatUri, context) {
        if (visible) audioFormat = AudioCodecLoader.load(context, formatUri)
    }
    LaunchedEffect(visible, listState, trackUris, context) {
        if (!visible) return@LaunchedEffect
        snapshotFlow {
            if (listState.isScrollInProgress) emptyList()
            else listState.layoutInfo.visibleItemsInfo.mapNotNull { item ->
                (item.key as? String)?.takeIf { it in trackUris }
            }
        }.collectLatest { visibleUris ->
            if (visibleUris.isEmpty()) return@collectLatest
            delay(220L)
            visibleUris.forEach { uri -> AudioCodecLoader.requestHiResBadgeOnce(context, uri) }
        }
    }

    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    BackHandler(enabled = visible, onBack = onBack)
    val uriHandler = LocalUriHandler.current
    val metadata = listOfNotNull(
        info?.genre,
        info?.releaseDate?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) },
        albumText("${tracks.size} lagu", if (tracks.size == 1) "1 track" else "${tracks.size} tracks")
    ).joinToString("  ·  ")

    MaterialTheme(colorScheme = darkColorScheme(
        background = albumBackground, surface = albumPanel, onSurface = albumInk,
        primary = albumInk, onPrimary = albumBackground
    )) {
        LazyColumn(
            modifier.fillMaxSize().background(albumBackground),
            state = listState,
            contentPadding = PaddingValues(bottom = bottomContentPadding)
        ) {
            item(key = "album-header") {
                AlbumHeader(
                    title = albumTitle,
                    artist = artistName,
                    metadata = metadata,
                    audioFormat = audioFormat,
                    motionUrls = if (visible && lifecycle.isAtLeast(Lifecycle.State.STARTED)) {
                        motionUrls
                    } else emptyList()
                ) { coverArtwork(coverSong, it) }
            }
            item(key = "album-actions") {
                Row(
                    Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 6.dp, bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { onPlay(coverSong, tracks) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Icon(NusaPlayerIcons.Play, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(albumText("Putar", "Play"), fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = {
                            val order = tracks.shuffled()
                            onPlay(order.first(), order)
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Icon(Lucide.Shuffle, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(7.dp))
                        Text(albumText("Acak", "Shuffle"))
                    }
                }
            }
            description?.takeIf { it.isNotBlank() }?.let { notes ->
                item(key = "album-notes") {
                    AlbumNotes(notes)
                }
            }
            item(key = "album-tracks-heading") {
                Text(albumText("Daftar Lagu", "Tracklist"),
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 10.dp),
                    color = albumInk, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            items(tracks, key = { it.uri }) { track ->
                ArtistMusicRow(
                    track, currentSong, track.artist, artwork, showDuration = true, showHiRes = true
                ) { onPlay(track, tracks) }
            }
            val copyright = info?.copyright
            val url = info?.appleMusicUrl
            if (!copyright.isNullOrBlank() || !url.isNullOrBlank()) {
                item(key = "album-credits") {
                    Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        copyright?.takeIf { it.isNotBlank() }?.let {
                            Text(it, color = albumMuted, fontSize = 12.sp, lineHeight = 17.sp)
                        }
                        url?.takeIf { it.isNotBlank() }?.let {
                            TextButton(onClick = { runCatching { uriHandler.openUri(it) } }) {
                                Text(albumText("Lihat di Apple Music", "View on Apple Music"))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumNotes(notes: String) {
    val previewLines = 3
    var expanded by rememberSaveable(notes) { mutableStateOf(false) }
    var canExpand by remember(notes) { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 20.dp)) {
        Text(
            text = notes,
            color = albumMuted,
            fontSize = 14.sp,
            lineHeight = 22.sp,
            maxLines = if (expanded) Int.MAX_VALUE else previewLines,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { layout ->
                canExpand = if (expanded) layout.lineCount > previewLines else layout.hasVisualOverflow
            }
        )
        if (canExpand) {
            TextButton(
                onClick = { expanded = !expanded },
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                Text(
                    if (expanded) albumText("Lihat lebih sedikit", "Show less")
                    else albumText("Lihat selengkapnya", "Show more")
                )
            }
        }
    }
}

@Composable
private fun AlbumHeader(
    title: String,
    artist: String,
    metadata: String,
    audioFormat: AudioCodecInfo?,
    motionUrls: List<String>,
    artwork: @Composable (Modifier) -> Unit
) {
    var motionIndex by remember(motionUrls) { mutableIntStateOf(0) }
    val candidateIndex = motionIndex
    val url = motionUrls.getOrNull(candidateIndex)

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val coverHeight = (maxWidth * 1.22f).coerceIn(300.dp, 520.dp)
        Box(Modifier.fillMaxWidth().height(coverHeight).clipToBounds()) {
            artwork(Modifier.matchParentSize())
            if (url != null) {
                key(url) {
                    AppleAlbumAnimatedHero(
                        url = url,
                        modifier = Modifier.matchParentSize(),
                        onUnavailable = {
                            if (motionIndex == candidateIndex) motionIndex = candidateIndex + 1
                        }
                    )
                }
            }
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(
                        0.45f to Color.Transparent,
                        0.73f to Color.Black.copy(alpha = AlbumHeroScrimAlpha),
                        0.94f to albumBackground,
                        1f to albumBackground
                    )
                )
            )
        }
        Column(
            Modifier.fillMaxWidth()
                .padding(top = coverHeight * 0.74f)
                .padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(title, color = albumInk, fontSize = 25.sp, lineHeight = 30.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(5.dp))
            Text(artist, color = albumInk, fontSize = 17.sp, lineHeight = 22.sp,
                textAlign = TextAlign.Center)
            Spacer(Modifier.height(7.dp))
            Text(metadata, color = albumMuted, fontSize = 12.sp, lineHeight = 16.sp,
                textAlign = TextAlign.Center)
            LosslessAudioFormat(
                info = audioFormat,
                contentColor = albumInk,
                modifier = Modifier.padding(top = 10.dp)
            )
        }
    }
}
