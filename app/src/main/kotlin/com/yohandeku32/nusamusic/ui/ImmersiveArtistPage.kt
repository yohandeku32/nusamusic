package com.yohandeku32.nusamusic.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MusicNote
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yohandeku32.nusamusic.data.AppleArtistPortraitLoader
import com.yohandeku32.nusamusic.data.AppleMusicAnimatedArtworkLoader
import com.yohandeku32.nusamusic.data.AppleMusicAlbumInfo
import com.yohandeku32.nusamusic.data.AppleMusicAlbumInfoLoader
import com.yohandeku32.nusamusic.data.ArtistAlbum
import com.yohandeku32.nusamusic.data.ArtistLibrary
import com.yohandeku32.nusamusic.data.ArtistLogo
import com.yohandeku32.nusamusic.data.ImmersiveArtworkCache
import com.yohandeku32.nusamusic.data.ArtistLogoLoader
import com.yohandeku32.nusamusic.data.ArtistNameUtils
import com.yohandeku32.nusamusic.data.PlaybackHistory
import com.yohandeku32.nusamusic.model.Song
import java.util.Locale
import kotlinx.coroutines.launch

private val artistBase = Color(0xFF090A0D)
private val artistOverviewBase = Color(0xFF171723)
private val artistSurface = Color(0xFF17191F)
private val artistInk = Color(0xFFF7F8FA)
private val artistMuted = Color(0xFF999EAA)
internal const val ArtistHeroTextScrimAlpha = 0.72f

private fun artistText(id: String, en: String): String =
    if (Locale.getDefault().language == "id") id else en

/** Artist profile with Apple catalog visuals and playback from the local library. */
@Composable
fun ImmersiveArtistPage(
    artistName: String?,
    songs: List<Song>,
    currentSong: Song?,
    isVisible: Boolean,
    state: ImmersiveArtistPageState,
    onBack: () -> Unit,
    onPlay: (Song, List<Song>) -> Unit,
    artwork: @Composable (Song, Modifier) -> Unit,
    heroArtwork: @Composable (Song, Modifier) -> Unit = artwork,
    overlayMode: Boolean = false
) {
    val artist = ArtistNameUtils.firstArtist(artistName)
    val displayName = artist.ifBlank { artistText("Artis", "Artist") }
    val tracks = remember(songs, artist) { ArtistLibrary.tracks(songs, artist) }
    val albums = remember(tracks) { ArtistLibrary.albums(tracks) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember(context) { PlaybackHistory.preferences(context) }
    var counts by remember(prefs) { mutableStateOf(PlaybackHistory.counts(prefs)) }
    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            counts = PlaybackHistory.counts(prefs)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    val played = remember(tracks, counts) { ArtistLibrary.mostPlayed(tracks, counts) }
    val popular = remember(tracks, played) {
        (played + tracks.filterNot { s -> played.any { it.uri == s.uri } }).take(5)
    }
    var selectedAlbumKey by state::selectedAlbumKey
    val selectedAlbum = albums.firstOrNull { it.key == selectedAlbumKey }
    val listState = state.listState
    val scope = rememberCoroutineScope()
    val heroSong = selectedAlbum?.tracks?.firstOrNull()
        ?: currentSong?.takeIf {
            ArtistNameUtils.cacheKey(it.artist) == ArtistNameUtils.cacheKey(artist)
        } ?: popular.firstOrNull() ?: tracks.firstOrNull()

    // The local cover appears instantly while a cached Apple portrait is
    // resolved. The player prewarms the likely artist, and on-demand loading
    // begins immediately when this page opens; no extra 380ms delay.
    var portrait by remember(artist) {
        mutableStateOf(AppleArtistPortraitLoader.cached(artist))
    }
    LaunchedEffect(artist, isVisible, selectedAlbumKey) {
        if (!isVisible || selectedAlbumKey != null ||
            portrait != null || artist.isBlank()
        ) return@LaunchedEffect
        portrait = AppleArtistPortraitLoader.load(context, artist)
    }
    var artistLogo by remember(artist) { mutableStateOf(ArtistLogoLoader.cached(artist)) }
    LaunchedEffect(artist, isVisible, selectedAlbumKey) {
        if (isVisible && selectedAlbumKey == null && artist.isNotBlank() && artistLogo == null) {
            artistLogo = ArtistLogoLoader.load(context, artist)
        }
    }
    val localBackdrop = heroSong?.let { ImmersiveArtworkCache.cached(it)?.backdrop }
    val portraitTone by produceState<Color?>(null, portrait, selectedAlbumKey) {
        value = if (selectedAlbumKey == null) portrait?.let { vinylArtworkColor(it) } else null
    }
    val overviewBackground = remember(portraitTone, localBackdrop) {
        val tone = portraitTone ?: localBackdrop?.let { Color(it) }
        if (tone == null) artistOverviewBase else lerp(artistOverviewBase, tone, 0.46f)
    }
    val featuredAlbum = remember(albums) {
        albums.asSequence().filter { it.title.isNotBlank() }
            .maxByOrNull { album -> album.tracks.maxOf { it.dateAddedMs } }
    }
    val portraitOpacity by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (selectedAlbum == null && portrait != null) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(260),
        label = "appleArtistPortraitReveal"
    )

    // Each selected ALBUM resolves independently. Both tasks run off the UI
    // thread and never postpone the local cover, actions or track listing.
    // Opening another album cancels stale calls and clears the previous data.
    val albumTitle = selectedAlbum?.title.orEmpty()
    var appleAlbum by remember(artist, albumTitle) {
        mutableStateOf<AppleMusicAlbumInfo?>(null)
    }
    var albumNotes by remember(artist, albumTitle) { mutableStateOf<String?>(null) }
    var animatedSquare by remember(artist, albumTitle) { mutableStateOf<String?>(null) }
    LaunchedEffect(artist, albumTitle, isVisible) {
        if (!isVisible || albumTitle.isBlank()) return@LaunchedEffect
        launch {
            appleAlbum = AppleMusicAlbumInfoLoader.load(artist, albumTitle)
            appleAlbum?.appleMusicUrl?.let {
                albumNotes = AppleMusicAlbumInfoLoader.editorialNotes(it)
            }
        }
        launch {
            animatedSquare = AppleMusicAnimatedArtworkLoader
                .loadAlbumSquareArtworkUrl(artist, albumTitle)
        }
    }

    fun showAlbum(key: String?) {
        selectedAlbumKey = key
        scope.launch { listState.scrollToItem(0) }
    }
    fun navigateBack() {
        if (selectedAlbumKey != null) showAlbum(null) else onBack()
    }
    BackHandler(enabled = isVisible) { navigateBack() }

    // Reuse a stable theme object instead of building a new color scheme
    // when Now Playing state updates while the Artist page is precomposed.
    val artistScheme = remember {
        darkColorScheme(
            background = artistBase, surface = artistSurface,
            surfaceVariant = Color(0xFF22242B), primary = artistInk,
            onPrimary = artistBase, onBackground = artistInk,
            onSurface = artistInk, onSurfaceVariant = artistMuted
        )
    }
    MaterialTheme(colorScheme = artistScheme) {
        val pageBackground = when {
            selectedAlbum == null -> overviewBackground
            overlayMode -> Color.Black
            else -> artistBase
        }
        Box(Modifier.fillMaxSize().background(pageBackground)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                // The Artist profile now reaches behind the integrated pill.
                // Extra scroll clearance keeps the final album/song row above
                // the pill rather than obscured by its glass hit targets.
                contentPadding = PaddingValues(
                    bottom = if (overlayMode) 152.dp else 54.dp
                )
            ) {
            if (selectedAlbum == null) {
                item(key = "artist-hero") {
                    ArtistOverviewHero(
                        displayName = displayName,
                        logo = artistLogo,
                        background = pageBackground,
                        showBack = !overlayMode,
                        onBack = { navigateBack() },
                        tracks = tracks,
                        popular = popular,
                        onPlay = onPlay
                    ) {
                        if (heroSong != null && (portrait == null || portraitOpacity < 1f)) {
                            heroArtwork(heroSong, Modifier.matchParentSize())
                        }
                        portrait?.let { photo ->
                            val image = remember(photo) { photo.asImageBitmap() }
                            Image(
                                bitmap = image,
                                contentDescription = artistText("Foto artis", "Artist portrait"),
                                contentScale = ContentScale.Crop,
                                alignment = Alignment.TopCenter,
                                modifier = Modifier.matchParentSize().graphicsLayer {
                                    alpha = portraitOpacity
                                }
                            )
                        }
                    }
                }
                featuredAlbum?.let { album ->
                    item(key = "artist-featured-album") {
                        ArtistFeaturedAlbum(album, artwork) { showAlbum(album.key) }
                    }
                }
            } else {
                item(key = "artist-hero") {
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = if (overlayMode) 360.dp else 450.dp)
                            .background(pageBackground)
                    ) {
                    heroSong?.let { heroArtwork(it, Modifier.matchParentSize()) }
                    if (isVisible) {
                        animatedSquare?.let { url ->
                            AppleAlbumAnimatedHero(
                                url = url,
                                active = isVisible,
                                modifier = Modifier.matchParentSize()
                            )
                        }
                    }
                        // The album hero is an edge-to-edge video, but its
                        // lower gradient must land on EXACTLY the same surface
                        // as the first content row. Multiple eased stops soften
                        // the handoff without creating a dark horizontal band.
                        Box(
                            Modifier.matchParentSize().background(
                                Brush.verticalGradient(
                                    0f to Color.Black.copy(alpha = 0.18f),
                                    0.26f to Color.Transparent,
                                    0.45f to Color.Black.copy(alpha = 0.08f),
                                    0.58f to pageBackground.copy(alpha = 0.24f),
                                    0.70f to pageBackground.copy(alpha = 0.50f),
                                    0.82f to pageBackground.copy(alpha = 0.77f),
                                    0.92f to pageBackground.copy(alpha = 0.94f),
                                    0.98f to pageBackground.copy(alpha = 0.995f),
                                    1f to pageBackground
                                )
                            )
                        )
                        if (!overlayMode) IconButton(
                            onClick = { navigateBack() },
                            modifier = Modifier.statusBarsPadding()
                                .padding(start = 16.dp, top = 10.dp)
                                .size(46.dp).immersiveGlassPill(100.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = artistText("Kembali", "Back"),
                                tint = Color.White
                            )
                        }
                        Column(
                            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                                .padding(top = 96.dp)
                        ) {
                            // Fade into a text-sized scrim so even a wrapped title
                            // stays protected over a white cover or video frame.
                            Spacer(
                                Modifier.fillMaxWidth().height(56.dp).background(
                                    Brush.verticalGradient(listOf(
                                        Color.Transparent,
                                        Color.Black.copy(alpha = ArtistHeroTextScrimAlpha)
                                    ))
                                )
                            )
                            Column(
                                Modifier.fillMaxWidth().background(
                                    Brush.verticalGradient(listOf(
                                        Color.Black.copy(alpha = ArtistHeroTextScrimAlpha),
                                        pageBackground
                                    ))
                                ).padding(horizontal = 24.dp).padding(bottom = 22.dp),
                                horizontalAlignment = Alignment.Start
                            ) {
                                Text(
                                    artistText("ALBUM • KOLEKSI LOKAL", "ALBUM • YOUR LIBRARY"),
                                    color = Color.White.copy(alpha = 0.8f),
                                    fontSize = 11.sp, letterSpacing = 1.4.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    selectedAlbum.title.ifBlank {
                                        artistText("Album tanpa judul", "Untitled album")
                                    },
                                    color = artistInk, fontSize = 37.sp, lineHeight = 41.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(10.dp))
                                val trackCount = selectedAlbum.tracks.size
                                Text(
                                    artistText(
                                        "$displayName  ·  $trackCount lagu",
                                        "$displayName  ·  $trackCount songs"
                                    ),
                                    color = Color.White.copy(alpha = 0.73f),
                                    fontSize = 13.sp, fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            if (selectedAlbum != null) {
                item(key = "artist-actions") {
                    val playable = selectedAlbum.tracks
                    Row(
                        Modifier.fillMaxWidth()
                            .padding(horizontal = 24.dp)
                            .padding(top = 8.dp, bottom = 26.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ArtistActionButton(
                            label = artistText("Putar", "Play"),
                            icon = NusaPlayerIcons.Play,
                            primary = true,
                            modifier = Modifier.weight(1f),
                            onClick = { onPlay(playable.first(), playable) }
                        )
                        ArtistActionButton(
                            label = artistText("Acak", "Shuffle"),
                            icon = Lucide.Shuffle,
                            primary = false,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val shuffled = playable.shuffled()
                                if (shuffled.isNotEmpty()) onPlay(shuffled.first(), shuffled)
                            }
                        )
                    }
                }
            }

            if (selectedAlbum != null) {
                if (appleAlbum != null) {
                    item(key = "apple-album-information") {
                        val info = appleAlbum!!
                        Column(
                            Modifier.fillMaxWidth()
                                .padding(horizontal = 24.dp)
                                .padding(bottom = 28.dp)
                        ) {
                            Text(
                                artistText("TENTANG ALBUM", "ABOUT THE ALBUM"),
                                color = artistMuted,
                                fontSize = 11.sp,
                                letterSpacing = 1.2.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(10.dp))
                            val details = listOfNotNull(
                                info.releaseDate?.take(4)?.takeIf { it.length == 4 },
                                info.genre,
                                info.trackCount?.let {
                                    artistText("${it} lagu", "${it} tracks")
                                }
                            )
                            if (details.isNotEmpty()) {
                                Text(
                                    details.joinToString("  ·  "),
                                    color = artistInk, fontSize = 13.sp
                                )
                            }
                            albumNotes?.takeIf { it.isNotBlank() }?.let { description ->
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    description,
                                    color = artistInk.copy(alpha = 0.86f),
                                    fontSize = 13.sp,
                                    lineHeight = 21.sp
                                )
                            }
                            info.copyright?.let { notice ->
                                Spacer(Modifier.height(11.dp))
                                Text(
                                    notice,
                                    color = artistMuted,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp
                                )
                            }
                            info.appleMusicUrl?.let { appleUrl ->
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    artistText("Lihat di Apple Music ↗", "View on Apple Music ↗"),
                                    modifier = Modifier.clickable {
                                        val intent = android.content.Intent(
                                            android.content.Intent.ACTION_VIEW,
                                            android.net.Uri.parse(appleUrl)
                                        )
                                        runCatching { context.startActivity(intent) }
                                    },
                                    color = artistInk,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
                item(key = "album-title") {
                    ArtistSectionHeader(
                        artistText("Daftar Lagu", "Tracklist"),
                        artistText(
                            selectedAlbum.tracks.size.toString() + " lagu",
                            selectedAlbum.tracks.size.toString() + " tracks"
                        )
                    )
                }
                items(selectedAlbum.tracks, key = { "track:" + it.uri }) { song ->
                    ArtistMusicRow(song, currentSong, song.album, artwork) {
                        onPlay(song, selectedAlbum.tracks)
                    }
                }
            } else {
                if (popular.isNotEmpty()) {
                    item(key = "popular-heading") {
                        ArtistSectionHeader(
                            artistText("Lagu Populer", "Top Songs"),
                            if (played.isNotEmpty())
                                artistText("Sering kamu putar", "From your listening history")
                            else artistText("Dari koleksimu", "From your library")
                        )
                    }
                    items(popular, key = { "popular:" + it.uri }) { song ->
                        ArtistMusicRow(song, currentSong, song.album, artwork) {
                            onPlay(song, tracks)
                        }
                    }
                }

                if (albums.isNotEmpty()) {
                    item(key = "albums-title") {
                        Spacer(Modifier.height(18.dp))
                        ArtistSectionHeader(
                            artistText("Album", "Albums"),
                            artistText("Di perpustakaanmu", "In your library")
                        )
                    }
                    items(albums.chunked(2), key = { "albums:" + it.first().key }) { row ->
                        Row(
                            Modifier.fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(15.dp)
                        ) {
                            row.forEach { album ->
                                Column(
                                    Modifier.weight(1f)
                                        .clickable { showAlbum(album.key) }
                                        .padding(bottom = 8.dp)
                                ) {
                                    Box(
                                        Modifier.fillMaxWidth().aspectRatio(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(artistSurface)
                                    ) {
                                        artwork(album.tracks.first(), Modifier.fillMaxSize())
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        album.title.ifBlank {
                                            artistText("Album tanpa judul", "Untitled album")
                                        },
                                        color = artistInk, fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp, maxLines = 2,
                                        lineHeight = 18.sp, overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        artistText(
                                            album.tracks.size.toString() + " lagu",
                                            album.tracks.size.toString() + " tracks"
                                        ),
                                        color = artistMuted, fontSize = 12.sp
                                    )
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }

                if (tracks.isNotEmpty()) {
                    item(key = "footer") {
                        Column(
                            Modifier.fillMaxWidth()
                                .padding(horizontal = 24.dp)
                                .padding(top = 20.dp, bottom = 24.dp)
                        ) {
                            HorizontalDivider(
                                color = Color.White.copy(alpha = 0.08f),
                                thickness = 1.dp
                            )
                            Spacer(Modifier.height(18.dp))
                            Text(
                                artistText(
                                    "Musik dari koleksi perangkatmu",
                                    "Music from your device library"
                                ),
                                color = artistMuted, fontSize = 12.sp
                            )
                        }
                    }
                }
            }
            if (tracks.isEmpty()) {
                item(key = "empty") {
                    Column(
                        Modifier.fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.Album, null,
                            modifier = Modifier.size(35.dp), tint = artistMuted
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            artistText(
                                "Lagu artis ini belum ada di koleksimu.",
                                "This artist has no songs in your library."
                            ),
                            color = artistMuted, fontSize = 14.sp
                        )
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun ArtistOverviewHero(
    displayName: String,
    logo: ArtistLogo?,
    background: Color,
    showBack: Boolean,
    onBack: () -> Unit,
    tracks: List<Song>,
    popular: List<Song>,
    onPlay: (Song, List<Song>) -> Unit,
    image: @Composable BoxScope.() -> Unit
) {
    val uriHandler = LocalUriHandler.current
    var menuOpen by remember(displayName) { mutableStateOf(false) }
    val fade = remember(background) {
        Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.14f),
            0.23f to Color.Transparent,
            0.48f to Color.Transparent,
            0.67f to background.copy(alpha = 0.42f),
            0.81f to background.copy(alpha = 0.91f),
            1f to background
        )
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val portraitHeight = (maxWidth * 1.04f).coerceIn(300.dp, 510.dp)
        Box(
            Modifier.fillMaxWidth().height(portraitHeight).clipToBounds()
                .background(lerp(background, artistSurface, 0.5f))
        ) {
            image()
            Box(Modifier.matchParentSize().background(fade))
        }
        Column(
            Modifier.fillMaxWidth()
                .padding(top = portraitHeight * 0.80f - (if (logo != null) 10.dp else 0.dp))
                .padding(horizontal = if (logo != null) 20.dp else 24.dp).padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (logo != null) {
                val wordmark = remember(logo) { logo.bitmap.asImageBitmap() }
                Image(
                    bitmap = wordmark,
                    contentDescription = displayName,
                    modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth().height(80.dp),
                    colorFilter = ColorFilter.tint(artistInk),
                    contentScale = ContentScale.Fit
                )
            } else {
                Text(
                    displayName,
                    color = artistInk,
                    fontSize = 38.sp,
                    lineHeight = 43.sp,
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Bold
                )
            }
            if (tracks.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtistRoundButton(artistText("Acak", "Shuffle"), Lucide.Shuffle) {
                        val queue = tracks.shuffled()
                        onPlay(queue.first(), queue)
                    }
                    ArtistRoundButton(
                        artistText("Putar", "Play"), NusaPlayerIcons.Play, primary = true
                    ) {
                        onPlay(tracks.first(), tracks)
                    }
                    Box {
                        ArtistRoundButton(
                            artistText("Opsi artis", "Artist options"), Icons.Default.MoreHoriz
                        ) { menuOpen = true }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(artistText("Putar lagu populer", "Play top songs")) },
                                onClick = {
                                    menuOpen = false
                                    onPlay(popular.first(), popular)
                                }
                            )
                            if (logo != null) {
                                DropdownMenuItem(
                                    text = { Text(artistText("Lihat sumber logo", "View logo source")) },
                                    onClick = {
                                        menuOpen = false
                                        runCatching { uriHandler.openUri(logo.sourceUrl) }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
        if (showBack) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.statusBarsPadding().padding(start = 16.dp, top = 10.dp)
                    .size(48.dp).background(artistBase.copy(alpha = 0.65f), CircleShape)
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = artistText("Kembali", "Back"),
                    tint = artistInk
                )
            }
        }
    }
}

@Composable
private fun ArtistRoundButton(
    label: String,
    icon: ImageVector,
    primary: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.size(if (primary) 64.dp else 48.dp),
        shape = CircleShape,
        color = if (primary) artistInk else Color.White.copy(alpha = 0.12f),
        contentColor = if (primary) artistOverviewBase else artistInk,
        border = if (primary) null else BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, label, modifier = Modifier.size(if (primary) 30.dp else 22.dp))
        }
    }
}

@Composable
private fun ArtistFeaturedAlbum(
    album: ArtistAlbum,
    artwork: @Composable (Song, Modifier) -> Unit,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f))
    ) {
        Row(
            Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(68.dp).clip(RoundedCornerShape(8.dp)).background(artistSurface)) {
                artwork(album.tracks.first(), Modifier.fillMaxSize())
            }
            Column(Modifier.weight(1f)) {
                Text(
                    album.title, color = artistInk, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                val count = album.tracks.size
                val trackLabel = if (count == 1) "track" else "tracks"
                Text(
                    artistText("$count lagu di koleksimu", "$count $trackLabel in your library"),
                    color = artistInk.copy(alpha = 0.76f), fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun ArtistActionButton(
    label: String,
    icon: ImageVector,
    primary: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(50.dp),
        shape = RoundedCornerShape(17.dp),
        color = if (primary) artistInk else Color.White.copy(alpha = 0.09f),
        border = if (primary) null else androidx.compose.foundation.BorderStroke(
            1.dp, Color.White.copy(alpha = 0.10f)
        )
    ) {
        Row(
            Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon, null,
                tint = if (primary) artistBase else artistInk,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(7.dp))
            Text(
                label,
                color = if (primary) artistBase else artistInk,
                fontWeight = FontWeight.SemiBold, fontSize = 15.sp
            )
        }
    }
}

@Composable
private fun ArtistSectionHeader(title: String, subtitle: String) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 13.dp)
    ) {
        Text(
            title, fontWeight = FontWeight.Bold, color = artistInk,
            fontSize = 23.sp, letterSpacing = (-0.4).sp
        )
        Spacer(Modifier.height(3.dp))
        Text(subtitle, fontSize = 12.sp, color = artistMuted)
    }
}

@Composable
private fun ArtistMusicRow(
    song: Song,
    currentSong: Song?,
    detail: String,
    artwork: @Composable (Song, Modifier) -> Unit,
    onClick: () -> Unit
) {
    val selected = song.uri == currentSong?.uri
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) Color.White.copy(alpha = 0.065f) else Color.Transparent
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(54.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(artistSurface)
        ) { artwork(song, Modifier.fillMaxSize()) }
        Column(
            Modifier.weight(1f).padding(start = 13.dp, end = 8.dp)
        ) {
            Text(
                song.title,
                color = artistInk,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 14.5.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                detail.ifBlank { artistText("Lagu lokal", "Local track") },
                color = artistMuted, fontSize = 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            if (selected) Icons.Default.MusicNote else NusaPlayerIcons.Play,
            contentDescription = artistText("Putar lagu", "Play song"),
            tint = if (selected) artistInk else artistMuted,
            modifier = Modifier.size(21.dp)
        )
        Spacer(Modifier.width(7.dp))
    }
}
