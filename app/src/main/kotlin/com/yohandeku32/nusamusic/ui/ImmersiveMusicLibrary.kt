package com.yohandeku32.nusamusic.ui

import android.content.Context
import java.util.Locale
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.yohandeku32.nusamusic.data.AudioCodecLoader
import com.yohandeku32.nusamusic.model.Song
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.LocateFixed
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first

// The CD/Vinyl libraries stay unchanged. Immersive uses inexpensive static
// surfaces instead of live blur, per-row animations, shadows or scroll effects.
private val libraryBlack = Color(0xFF090A0D)
private val librarySurface = Color(0xFF1B1D22)
private val librarySecondary = Color(0xFF92949E)
private val libraryWhite = Color(0xFFF8F8FA)

private enum class ImmersiveSort(private val id: String, private val en: String) {
    TITLE("Judul A–Z", "Title A–Z"), TITLE_DESC("Judul Z–A", "Title Z–A"),
    ARTIST("Artis", "Artist"), ALBUM("Album", "Album"),
    NEWEST("Baru ditambahkan", "Recently added"), LONGEST("Durasi terpanjang", "Longest first");

    val label: String get() = libraryText(id, en)
}
private enum class FocusType { ARTIST, ALBUM }
private data class LibraryFocus(val type: FocusType, val name: String)

/**
 * Reopening the library should not re-sort thousands of tracks on the first
 * animated frame. Retain only the last base-order result; search and focused
 * views remain request-specific and are not cached.
 */
private object ImmersiveBaseOrderCache {
    private var source: List<Song>? = null
    private var order: ImmersiveSort? = null
    private var result: List<Song>? = null

    fun get(songs: List<Song>, sort: ImmersiveSort): List<Song>? =
        if (source === songs && order == sort) result else null

    fun put(songs: List<Song>, sort: ImmersiveSort, sorted: List<Song>) {
        source = songs
        order = sort
        result = sorted
    }
}

private fun findImmersiveSongs(
    songs: List<Song>, search: String, focus: LibraryFocus?, sort: ImmersiveSort
): List<Song> {
    val term = search.trim()
    val matches = songs.filter { song ->
        val inFocus = when (focus?.type) {
            FocusType.ARTIST -> song.artist.equals(focus.name, ignoreCase = true)
            FocusType.ALBUM -> song.album.equals(focus.name, ignoreCase = true)
            null -> true
        }
        inFocus && (term.isEmpty() ||
            song.title.contains(term, ignoreCase = true) ||
            song.artist.contains(term, ignoreCase = true) ||
            song.album.contains(term, ignoreCase = true))
    }
    return when (sort) {
        ImmersiveSort.TITLE -> matches.sortedBy { it.title.lowercase(Locale.ROOT) }
        ImmersiveSort.TITLE_DESC -> matches.sortedByDescending { it.title.lowercase(Locale.ROOT) }
        ImmersiveSort.ARTIST -> matches.sortedWith(
            compareBy<Song> { it.artist.lowercase(Locale.ROOT) }.thenBy { it.title.lowercase(Locale.ROOT) })
        ImmersiveSort.ALBUM -> matches.sortedWith(
            compareBy<Song> { it.album.lowercase(Locale.ROOT) }.thenBy { it.title.lowercase(Locale.ROOT) })
        ImmersiveSort.NEWEST -> matches.sortedWith(
            compareByDescending<Song> { it.dateAddedMs }.thenBy { it.title.lowercase(Locale.ROOT) })
        ImmersiveSort.LONGEST -> matches.sortedByDescending { it.durationMs }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun ImmersiveMusicLibrary(
    songs: List<Song>,
    currentSong: Song?,
    isPlaying: Boolean,
    isVisible: Boolean,
    lightMode: Boolean = false,
    hasMusicAccess: Boolean,
    isScanning: Boolean,
    emptyMessage: String,
    onReturnToPlayer: () -> Unit,
    onPlay: (Song, List<Song>) -> Unit,
    onPlayNext: (Song) -> Unit,
    onShare: (Song) -> Unit,
    onDeleteSong: (Song) -> Unit,
    onTogglePlay: () -> Unit,
    onScanMusic: () -> Unit,
    onRequestPermission: () -> Unit,
    artwork: @Composable (Song, Modifier, Boolean, Int) -> Unit,
    bottomContentPadding: Dp = 24.dp,
    modifier: Modifier = Modifier,
    onChooseMusicFolder: (() -> Unit)? = null,
    onOpenSettings: (() -> Unit)? = null,
    loadArtwork: Boolean = isVisible,
    albumArtwork: (@Composable (Song, Modifier) -> Unit)? = null,
    animatedAlbumArtworkEnabled: Boolean = true
) {
    val palette = immersiveColors(lightMode)
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val prefs = remember(context) {
        context.getSharedPreferences("ui_preferences", Context.MODE_PRIVATE)
    }
    var search by rememberSaveable { mutableStateOf("") }
    var focus by remember { mutableStateOf<LibraryFocus?>(null) }
    var openedAlbumSong by remember { mutableStateOf<Song?>(null) }
    var sort by rememberSaveable {
        mutableStateOf(runCatching {
            prefs.getString("immersive_library_sort", null)?.let { ImmersiveSort.valueOf(it) }
        }.getOrNull() ?: ImmersiveSort.NEWEST)
    }
    var sortOpen by remember { mutableStateOf(false) }
    var searchDialogOpen by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<Song?>(null) }
    val dismissKeyboard: () -> Unit = {
        keyboard?.hide()
        focusManager.clearFocus(force = true)
        searchDialogOpen = false
    }
    // The first Library frame is intentionally not "settled" yet.
    // Do not request keyboard hide / force-clear focus on that entrance
    // frame; that work can trigger an unnecessary Android UI traversal.
    var wasSettledVisible by remember { mutableStateOf(false) }
    LaunchedEffect(isVisible) {
        if (isVisible) {
            wasSettledVisible = true
        } else if (wasSettledVisible) {
            dismissKeyboard()
            wasSettledVisible = false
        }
    }
    var displayedSongs by remember {
        mutableStateOf(ImmersiveBaseOrderCache.get(songs, sort).takeIf { search.isBlank() })
    }
    val visibleSongs = displayedSongs.orEmpty()
    val currentlyVisible by rememberUpdatedState(isVisible)
    // Prepare nearby rows before they enter the viewport and retain a short
    // window of previous rows when the user reverses the scroll.
    val listState = remember {
        LazyListState(cacheWindow = LazyLayoutCacheWindow(aheadFraction = 0.75f, behindFraction = 0.25f))
    }
    val scrollScope = androidx.compose.runtime.rememberCoroutineScope()
    var pendingLocateSongId by remember { mutableStateOf<Long?>(null) }
    fun selectSort(option: ImmersiveSort) {
        if (sort == option) return
        sort = option
        prefs.edit().putString("immersive_library_sort", option.name).apply()
    }
    val refreshLibrary: () -> Unit = {
        pendingLocateSongId = null
        selectSort(ImmersiveSort.NEWEST)
        listState.requestScrollToItem(0)
        onScanMusic()
    }
    // Locate by track ID: search and sorting can change the row index.
    val nowPlayingIndex = remember(visibleSongs, currentSong?.id) {
        visibleSongs.indexOfFirst { it.id == currentSong?.id }
    }
    val hasNowPlaying = remember(songs, currentSong?.id) {
        currentSong != null && songs.any { it.id == currentSong.id }
    }
    val showNowPlayingLocator by remember(listState, nowPlayingIndex) {
        derivedStateOf {
            val visible = listState.layoutInfo.visibleItemsInfo
            nowPlayingIndex < 0 ||
                (visible.isNotEmpty() && visible.none { it.index == nowPlayingIndex })
        }
    }
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    // Observe only visibility (not every pixel of the IME animation).
    val imeVisible by remember(imeInsets, density) {
        derivedStateOf { imeInsets.getBottom(density) > 0 }
    }
    // Wait for a stable viewport before scheduling native metadata reads.
    // Prefetched rows and brief pauses between flings don't enqueue work.
    LaunchedEffect(isVisible, visibleSongs, searchDialogOpen, imeInsets, density) {
        if (!isVisible || searchDialogOpen) return@LaunchedEffect
        snapshotFlow {
            if (listState.isScrollInProgress || imeInsets.getBottom(density) > 0) {
                emptyList()
            } else {
                listState.layoutInfo.visibleItemsInfo.mapNotNull { item ->
                    visibleSongs.getOrNull(item.index)?.takeIf { it.id == item.key }?.uri
                }
            }
        }.collectLatest { visibleUris ->
            if (visibleUris.isEmpty()) return@collectLatest
            delay(220L)
            visibleUris.forEach { uri -> AudioCodecLoader.requestHiResBadgeOnce(context, uri) }
        }
    }

    // Debounce text locally in the input composable; sort only settled queries
    // off-main to avoid competing with system keyboard animation.
    LaunchedEffect(songs, search, focus, sort) {
        val result = withContext(Dispatchers.Default) {
            findImmersiveSongs(songs, search, focus, sort)
        }
        if (search.isBlank() && focus == null) {
            // Background sort once; the next Library open gets the prepared
            // order immediately instead of a second sort and list reset.
            ImmersiveBaseOrderCache.put(songs, sort, result)
        }
        // Keep existing rows during transitions. The first list can appear
        // as soon as its order is ready without showing raw scan order.
        if (displayedSongs != null) snapshotFlow { currentlyVisible }.first { it }
        displayedSongs = result
        // Apply the index with the new rows so Compose cannot anchor the
        // viewport to a track that moved down after an insert or re-sort.
        if (pendingLocateSongId == null) listState.requestScrollToItem(0)
    }
    LaunchedEffect(pendingLocateSongId, visibleSongs) {
        val songId = pendingLocateSongId ?: return@LaunchedEffect
        val index = visibleSongs.indexOfFirst { it.id == songId }
        if (index < 0) return@LaunchedEffect
        // A one-result filter may have been replaced by hundreds of rows.
        // Wait until LazyColumn has measured the new count before jumping;
        // otherwise scrollToItem could clamp to the stale list length.
        snapshotFlow { listState.layoutInfo.totalItemsCount }
            .first { it == visibleSongs.size }
        listState.scrollToItem(index)
        pendingLocateSongId = null
    }
    BackHandler(enabled = focus != null) {
        focus = null
        search = ""
    }

    val albumSong = openedAlbumSong
    if (albumSong != null && albumArtwork != null) {
        val albumTracks = remember(albumSong, songs) {
            songs.filter { track ->
                track.album.trim().equals(albumSong.album.trim(), ignoreCase = true) &&
                    if (albumSong.albumId > 0) track.albumId == albumSong.albumId
                    else track.artist.trim().equals(albumSong.artist.trim(), ignoreCase = true)
            }.distinctBy(Song::uri)
        }
        if (albumTracks.isNotEmpty()) {
            ImmersiveAlbumPage(
                title = albumSong.album.trim(),
                artist = albumSong.artist,
                tracks = albumTracks,
                currentSong = currentSong,
                visible = isVisible,
                animatedArtworkEnabled = animatedAlbumArtworkEnabled,
                bottomContentPadding = bottomContentPadding + 16.dp,
                onBack = { openedAlbumSong = null },
                onPlay = onPlay,
                artwork = { track, tile -> artwork(track, tile, loadArtwork, 0) },
                coverArtwork = albumArtwork,
                modifier = modifier
            )
            return
        }
    }

    // New window: only text rendering and search filtering are active while
    // Gboard animates. Existing player, blur, album art and metadata jobs are
    // not recomposed by IME input.
    if (searchDialogOpen && isVisible) {
        ImmersiveSearchDialog(
            songs = songs,
            initialQuery = search,
            lightMode = lightMode,
            onDismiss = { query ->
                searchDialogOpen = false
                search = query
            },
            onPlay = onPlay
        )
    }

    MaterialTheme(
        colorScheme = if (lightMode) lightColorScheme(
            background = palette.background,
            surface = palette.surface,
            surfaceVariant = palette.surfaceVariant,
            surfaceContainer = palette.surface,
            surfaceContainerHigh = palette.surface,
            surfaceTint = palette.surface,
            onBackground = palette.primaryText,
            onSurface = palette.primaryText,
            onSurfaceVariant = palette.secondaryText,
            primary = palette.primaryText,
            onPrimary = palette.background,
            error = palette.destructiveText
        ) else darkColorScheme(
            background = palette.background,
            surface = palette.surface,
            surfaceVariant = palette.surfaceVariant,
            surfaceContainer = palette.surface,
            surfaceContainerHigh = palette.surface,
            surfaceTint = palette.surface,
            onBackground = palette.primaryText,
            onSurface = palette.primaryText,
            onSurfaceVariant = palette.secondaryText,
            primary = palette.primaryText,
            onPrimary = palette.background,
            error = palette.destructiveText
        )
    ) {
    deleteCandidate?.let { candidate ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text(libraryText("Hapus lagu secara permanen?", "Delete song permanently?")) },
            text = {
                Text(libraryText(
                    "“${candidate.title}” akan dihapus dari penyimpanan perangkat, bukan hanya dari Aruna. Tindakan ini tidak dapat dibatalkan.",
                    "“${candidate.title}” will be deleted from device storage, not just removed from Aruna. This cannot be undone."
                ))
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    deleteCandidate = null
                    onDeleteSong(candidate)
                }) { Text(libraryText("Hapus permanen", "Delete permanently"), color = palette.destructiveText) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { deleteCandidate = null }) {
                    Text(libraryText("Batal", "Cancel"))
                }
            }
        )
    }
    Box(
        modifier = modifier.fillMaxSize().background(palette.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)

    ) {
        // Fixed layout height: Android IME overlays the lower song rows,
        // rather than forcing the entire animated player/pager to relayout
        // on every keyboard-animation frame. Search stays near the top.
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    if (focus != null) { focus = null; search = "" }
                    else onReturnToPlayer()
                }) {
                    Icon(Icons.Rounded.ArrowBack, libraryText("Kembali", "Back"), tint = palette.primaryText)
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = refreshLibrary, enabled = !isScanning) {
                    Icon(Icons.Rounded.Refresh, libraryText("Perbarui koleksi", "Refresh library"), tint = palette.primaryText)
                }
                if (onOpenSettings != null) {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, libraryText("Pengaturan", "Settings"), tint = palette.primaryText)
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        focus?.name ?: libraryText("Lagu", "Songs"), color = palette.primaryText,
                        fontSize = 29.sp, fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.8).sp, lineHeight = 36.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(5.dp))
                    val count = librarySongCount(displayedSongs?.size ?: songs.size)
                    val focusLabel = when (focus?.type) {
                        FocusType.ALBUM -> libraryText("Album", "Album")
                        FocusType.ARTIST -> libraryText("Artis", "Artist")
                        null -> null
                    }
                    Text(
                        if (focusLabel == null) count else "$focusLabel · $count",
                        color = palette.secondaryText, fontSize = 12.sp, lineHeight = 16.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                }
                if (visibleSongs.isNotEmpty()) {
                    Button(
                        onClick = { onPlay(visibleSongs.first(), visibleSongs) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.primaryText, contentColor = palette.background),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.height(40.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(libraryText("Putar semua", "Play all"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // A lightweight, separate dialog window handles Gboard.
            // The heavy Library pager and all artwork stay at a fixed size.
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp)
                    .height(48.dp).clip(RoundedCornerShape(15.dp))
                    .background(palette.surface)
                    .clickable { searchDialogOpen = true }
                    .padding(horizontal = 15.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, null, tint = palette.secondaryText,
                    modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    search.ifBlank { libraryText("Cari lagu, artis, album", "Search songs, artists, albums") },
                    color = if (search.isBlank()) palette.secondaryText else palette.primaryText,
                    fontSize = 13.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (search.isNotBlank()) {
                    IconButton(onClick = { search = "" }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, libraryText("Hapus pencarian", "Clear search"), tint = palette.secondaryText,
                            modifier = Modifier.size(17.dp))
                    }
                }
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp), contentAlignment = Alignment.CenterEnd) {
                Box {
                    val sortDescription = libraryText("Urutkan lagu", "Sort songs")
                    TextButton(
                        onClick = { sortOpen = true },
                        modifier = Modifier.semantics { contentDescription = sortDescription },
                        contentPadding = PaddingValues(start = 12.dp, end = 0.dp, top = 6.dp, bottom = 6.dp)
                    ) {
                        Text(
                            sort.label, color = palette.secondaryText, fontSize = 12.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Rounded.KeyboardArrowDown, null, tint = palette.secondaryText,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    DropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                        ImmersiveSort.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(option.label, fontWeight =
                                        if (sort == option) FontWeight.SemiBold else FontWeight.Normal)
                                },
                                trailingIcon = {
                                    if (sort == option) Icon(Icons.Rounded.Check, null)
                                },
                                onClick = {
                                    selectSort(option)
                                    sortOpen = false
                                }
                            )
                        }
                    }
                }
            }

            PullToRefreshBox(
                isRefreshing = isScanning, onRefresh = refreshLibrary,
                modifier = Modifier.weight(1f)
            ) {
                if (!hasMusicAccess || (songs.isEmpty() && !isScanning)) {
                    Column(
                        Modifier.fillMaxSize().padding(bottom = bottomContentPadding.coerceAtLeast(24.dp))
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 32.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            if (!hasMusicAccess) libraryText("Izinkan akses ke musik Anda", "Allow access to your music") else emptyMessage,
                            color = palette.primaryText, fontWeight = FontWeight.SemiBold,
                            fontSize = 17.sp, textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(14.dp))
                        if (onChooseMusicFolder != null) {
                            MusicImportActions(onChooseMusicFolder, onRequestPermission)
                            if (hasMusicAccess) androidx.compose.material3.TextButton(onClick = refreshLibrary) {
                                Text(libraryText("Pindai lagi", "Scan again"))
                            }
                        } else {
                            OutlinedButton(onClick = if (!hasMusicAccess) onRequestPermission else refreshLibrary) {
                                Text(if (!hasMusicAccess) libraryText("Izinkan akses", "Allow access")
                                    else libraryText("Pindai lagi", "Scan again"), color = palette.primaryText)
                            }
                        }
                    }
                } else {
                    Box(Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState, modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 12.dp, end = 12.dp, top = 2.dp,
                            // The last track/menu stays above the floating
                            // control as well as the player navigation.
                            bottom = bottomContentPadding.coerceAtLeast(24.dp) +
                                (if (hasNowPlaying) 74.dp else 0.dp))
                    ) {
                        itemsIndexed(
                            items = visibleSongs,
                            key = { _, song -> song.id },
                            contentType = { _, _ -> "immersive-track" }
                        ) { index, song ->
                            ImmersiveTrackRow(
                                song = song, active = currentSong?.id == song.id,
                                lightMode = lightMode,
                                artwork = { track, imageModifier ->
                                    artwork(track, imageModifier, loadArtwork, index)
                                },
                                onPlay = { onPlay(song, visibleSongs) },
                                onPlayNext = { onPlayNext(song) },
                                onShare = { onShare(song) },
                                onDelete = { deleteCandidate = song },
                                onAlbum = {
                                    if (song.album.isNotBlank() && albumArtwork != null) {
                                        openedAlbumSong = song
                                    } else if (song.album.isNotBlank()) {
                                        focus = LibraryFocus(FocusType.ALBUM, song.album)
                                        search = ""
                                    }
                                },
                                onArtist = {
                                    if (song.artist.isNotBlank()) {
                                        focus = LibraryFocus(FocusType.ARTIST, song.artist)
                                        search = ""
                                    }
                                }
                            )
                        }
                        if (displayedSongs != null && visibleSongs.isEmpty()) {
                            item(key = "empty-search", contentType = "empty") {
                                Text(libraryText("Tidak ada lagu yang cocok", "No matching songs"), color = palette.secondaryText,
                                    textAlign = TextAlign.Center, fontSize = 14.sp,
                                    modifier = Modifier.fillMaxWidth().padding(top = 70.dp))
                            }
                        }
                    }
                    // Reuse the navigation glass over the static Library
                    // surface; avoid capturing extra blurred frames.
                    if (displayedSongs != null && hasNowPlaying && isVisible && !searchDialogOpen &&
                        !imeVisible && showNowPlayingLocator) {
                        IconButton(
                            onClick = {
                                val id = currentSong?.id ?: return@IconButton
                                if (nowPlayingIndex >= 0) {
                                    // Direct positioning avoids composing
                                    // hundreds of intermediary rows.
                                    scrollScope.launch { listState.scrollToItem(nowPlayingIndex) }
                                } else {
                                    pendingLocateSongId = id
                                    search = ""
                                    focus = null
                                }
                            },
                            modifier = Modifier.align(Alignment.BottomEnd)
                                .padding(
                                    end = 20.dp,
                                    bottom = bottomContentPadding.coerceAtLeast(24.dp) + 12.dp
                                )
                                .size(54.dp)
                                .shadow(7.dp, RoundedCornerShape(100.dp))
                                .background(palette.surface.copy(alpha = 0.94f), RoundedCornerShape(100.dp))
                                .immersiveGlassPill(radius = 100.dp, lightMode = lightMode)
                                .testTag("locate-now-playing")
                        ) {
                            Icon(
                                Lucide.LocateFixed,
                                contentDescription = libraryText(
                                    "Temukan lagu yang sedang diputar",
                                    "Locate now playing song"
                                ),
                                tint = palette.primaryText,
                                modifier = Modifier.size(23.dp)
                            )
                        }
                    }
                    }
                }
            }
        }


    }
    } // Immersive-only Material theme
}


@Composable
private fun ImmersiveTrackRow(
    song: Song, active: Boolean,
    lightMode: Boolean,
    artwork: @Composable (Song, Modifier) -> Unit,
    onPlay: () -> Unit, onPlayNext: () -> Unit, onShare: () -> Unit,
    onDelete: () -> Unit,
    onAlbum: () -> Unit, onArtist: () -> Unit
) {
    val palette = immersiveColors(lightMode)
    val audioFormat by remember(song.uri) {
        derivedStateOf { AudioCodecLoader.qualityFormatCached(song.uri) }
    }
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(if (active) palette.activeRow else Color.Transparent)
            .clickable(onClick = onPlay)
            .padding(start = 8.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        artwork(song, Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, color = palette.primaryText, fontSize = 14.5.sp,
                lineHeight = 19.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (active) {
                    Icon(Icons.Rounded.GraphicEq, libraryText("Lagu saat ini", "Now playing"), tint = palette.primaryText,
                        modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(5.dp))
                }
                Text(song.artist.ifBlank { libraryText("Artis tidak diketahui", "Unknown artist") },
                    color = palette.secondaryText, fontSize = 11.5.sp, lineHeight = 15.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false))
            }
        }
        Spacer(Modifier.width(7.dp))
        val duration = remember(song.durationMs) { librarySongDuration(song.durationMs) }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            audioFormat?.let { LibraryQualityBadge(it.isHiRes) }
            Text(
                duration, color = palette.secondaryText, fontSize = 10.5.sp,
                lineHeight = 13.sp, maxLines = 1
            )
        }
        Box {
            IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(38.dp)) {
                Icon(Icons.Rounded.MoreHoriz, libraryText("Opsi lainnya untuk ${song.title}", "More options for ${song.title}"),
                    tint = palette.secondaryText, modifier = Modifier.size(21.dp))
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(text = { Text(libraryText("Putar berikutnya", "Play next")) }, onClick = {
                    menuOpen = false; onPlayNext()
                })
                if (song.album.isNotBlank()) {
                    DropdownMenuItem(text = { Text(libraryText("Lihat album", "View album")) }, onClick = {
                        menuOpen = false; onAlbum()
                    })
                }
                if (song.artist.isNotBlank()) {
                    DropdownMenuItem(text = { Text(libraryText("Lihat artis", "View artist")) }, onClick = {
                        menuOpen = false; onArtist()
                    })
                }
                DropdownMenuItem(text = { Text(libraryText("Bagikan", "Share")) }, onClick = {
                    menuOpen = false; onShare()
                })
                androidx.compose.material3.HorizontalDivider()
                DropdownMenuItem(
                    text = { Text(libraryText("Hapus permanen", "Delete permanently"), color = palette.destructiveText) },
                    onClick = { menuOpen = false; onDelete() }
                )
            }
        }
    }
}

@Composable
private fun LibraryQualityBadge(hiRes: Boolean) {
    Text(
        text = if (hiRes) "HR" else "HQ",
        color = if (hiRes) Color(0xFF251803) else Color(0xFF091A2D),
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        lineHeight = 11.sp,
        maxLines = 1,
        modifier = Modifier
            .background(if (hiRes) Color(0xFFE7B64F) else Color(0xFF79B7FF), RoundedCornerShape(4.dp))
            .padding(horizontal = 5.dp, vertical = 3.dp)
            .clearAndSetSemantics { contentDescription = if (hiRes) "Hi-Res Audio" else "Lossless" }
    )
}

private fun librarySongDuration(durationMs: Long): String {
    val seconds = (durationMs / 1000L).coerceAtLeast(0L)
    return if (seconds >= 3600L) {
        "%d:%02d:%02d".format(seconds / 3600L, (seconds % 3600L) / 60L, seconds % 60L)
    } else {
        "%d:%02d".format(seconds / 60L, seconds % 60L)
    }
}
