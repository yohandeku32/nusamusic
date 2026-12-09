package com.yohandeku32.nusamusic.ui

import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateColorAsState
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.*
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.moriafly.salt.ui.Icon as SaltIcon
import com.moriafly.salt.ui.icons.SaltIcons
import com.moriafly.salt.ui.icons.ArrowBack
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.spring
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.zIndex
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.lerp as lerpDp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private fun immersiveText(id: String, en: String) =
    if (Locale.getDefault().language.equals("id", true)) id else en

/** Artwork-first presentation of the existing callbacks; owns no playback or library state. */
@Composable
internal fun ImmersiveArtworkPlayer(
    title: String,
    artist: String,
    composerNames: String,
    titleFontFamily: FontFamily,
    titleFontSize: Float,
    hasSong: Boolean,
    isPlaying: Boolean,
    lightMode: Boolean = false,
    isFavorite: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    lyricsOpen: Boolean,
    lyricsEnabled: Boolean,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onFavorite: () -> Unit,
    onLyrics: () -> Unit,
    onDiscovery: () -> Unit,
    onSwipeRight: () -> Unit = {},
    discoveryOpen: Boolean = false,
    discoverySwipeLeftEnabled: Boolean = true,
    canCloseDiscoveryBySwipe: () -> Boolean = { true },
    onDiscoveryClose: () -> Unit = {},
    discoveryContent: @Composable (Boolean) -> Unit = {},
    libraryOpen: Boolean = false,
    libraryLightMode: Boolean = false,
    liquidGlassEnabled: Boolean = true,
    glassArtworkColor: Color = Color(0xFF141414),
    onLibraryClose: () -> Unit = {},
    onHome: () -> Unit = {},
    libraryContent: @Composable (Boolean, Dp) -> Unit = { _, _ -> },
    onLibrary: () -> Unit,
    onShare: () -> Unit,
    onSettings: () -> Unit,
    artwork: @Composable (Modifier, Dp, Float) -> Unit,
    progress: @Composable (Modifier) -> Unit,
    quality: @Composable () -> Unit,
    lyrics: @Composable (Modifier) -> Unit = {},
    modifier: Modifier = Modifier,
    contentInsets: WindowInsets = WindowInsets.safeDrawing,
    miniLyrics: (@Composable (Boolean) -> Unit)? = null,
    showVolumeSlider: Boolean = false,
    volumeSliderActive: Boolean = true,
    miniPlayerArtwork: (@Composable (Modifier) -> Unit)? = null,
    miniPlayerProgress: (() -> Float)? = null,
    onOpenQueue: (() -> Unit)? = null,
    castButton: (@Composable (Modifier, Color) -> Unit)? = null,
    queueOpen: Boolean = false,
    publisherNames: String = "",
    queue: @Composable (Modifier) -> Unit = {}
) {
    var playerBounds by remember { mutableStateOf<Rect?>(null) }
    var navigationPillBounds by remember { mutableStateOf<Rect?>(null) }
    var leadingButtonBounds by remember { mutableStateOf<Rect?>(null) }
    val artistLift = remember { Animatable(0f) }
    val settleMiniPlayer = remember {
        spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 500f)
    }
    val canBlurDock = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        LocalView.current.isHardwareAccelerated && miniPlayerArtwork != null
    val dockBackdrop = if (canBlurDock) rememberGraphicsLayer() else null
    var portalSettled by remember { mutableStateOf(false) }
    val dragScope = rememberCoroutineScope()
    var dragActive by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(1f) }
    var previewingLibrary by remember { mutableStateOf(false) }
    var restorePlayerJob by remember { mutableStateOf<Job?>(null) }
    val shownProgress: () -> Float = {
        if (dragActive) dragFraction else artistLift.value
    }
    var portalMounted by remember { mutableStateOf(false) }
    var lastOverlayIsLibrary by remember { mutableStateOf(false) }
    val overlayOpen = discoveryOpen || libraryOpen
    val settledDockBackdrop = dockBackdrop.takeIf { overlayOpen && portalSettled && !dragActive }
    val detailsOpen = lyricsOpen || queueOpen
    // Make the first overlay frame part of the tap recomposition, instead
    // of waiting for LaunchedEffect to mount the portal a frame later.
    val portalVisible = overlayOpen || portalMounted
    val presentingLibrary = if (overlayOpen) libraryOpen else previewingLibrary || lastOverlayIsLibrary
    LaunchedEffect(discoveryOpen, libraryOpen) {
        if (overlayOpen) {
            restorePlayerJob?.cancel()
            val releasedDrag = dragActive && previewingLibrary
            if (dragActive) artistLift.snapTo(dragFraction)
            lastOverlayIsLibrary = libraryOpen
            portalMounted = true
            previewingLibrary = false
            dragActive = false
            portalSettled = false
            // Start the animation immediately. Previously awaiting the next
            // frame added noticeable latency on Library taps; its expensive
            // metadata indexing is still deferred until the sheet settles.
            artistLift.animateTo(
                1f,
                animationSpec = if (releasedDrag) settleMiniPlayer else tween(
                    durationMillis = if (miniPlayerArtwork != null || libraryOpen) 300 else 350,
                    easing = FastOutSlowInEasing
                )
            )
            portalSettled = true
        } else {
            portalSettled = false
            // Continue closing from the actual finger position, not 100%.
            val releasedDrag = dragActive
            if (releasedDrag) {
                artistLift.snapTo(dragFraction)
                dragActive = false
            }
            // Touch-down dismiss should not leave a 600ms tail after the
            // sheet has already followed the finger most of the way.
            val remainingMs = (225f * artistLift.value)
                .toInt().coerceIn(75, 225)
            artistLift.animateTo(
                0f, animationSpec = if (releasedDrag) settleMiniPlayer
                    else tween(remainingMs, easing = FastOutSlowInEasing)
            )
            portalMounted = false
        }
    }
    val openMinimizedLibrary by rememberUpdatedState(onLibrary)
    val minimizeGesture = if (miniPlayerArtwork != null && !portalVisible && !detailsOpen) {
        Modifier.pointerInput(Unit) {
            val threshold = 64.dp.toPx()
            awaitEachGesture {
                val dragTravel = (size.height * 0.40f).coerceIn(180.dp.toPx(), 320.dp.toPx())
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (down.position.y > size.height * 0.55f) return@awaitEachGesture
                var draggingDown = false
                var commit = false
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes
                        .firstOrNull { it.id == down.id } ?: break
                    val distance = change.position - down.position
                    if (!change.pressed) {
                        if (draggingDown) {
                            dragFraction = ((distance.y - viewConfiguration.touchSlop) / dragTravel)
                                .coerceIn(0f, 1f)
                            commit = shouldDismissOverlaySwipe(distance.x, distance.y, threshold)
                            change.consume()
                        }
                        break
                    }
                    if (!draggingDown && distance.getDistance() > viewConfiguration.touchSlop) {
                        if (distance.y <= kotlin.math.abs(distance.x) * 1.25f) break
                        restorePlayerJob?.cancel()
                        draggingDown = true
                    }
                    if (draggingDown) {
                        dragFraction = ((distance.y - viewConfiguration.touchSlop) / dragTravel)
                            .coerceIn(0f, 1f)
                        dragActive = true
                        previewingLibrary = true
                        change.consume()
                    }
                }
                if (commit) {
                    openMinimizedLibrary()
                } else if (draggingDown) {
                    restorePlayerJob = dragScope.launch {
                        artistLift.snapTo(dragFraction)
                        dragActive = false
                        artistLift.animateTo(0f, settleMiniPlayer)
                        previewingLibrary = false
                    }
                }
            }
        }
    } else Modifier

    BoxWithConstraints(modifier.then(minimizeGesture).onGloballyPositioned { coordinates ->
        val bounds = coordinates.boundsInRoot()
        if (playerBounds != bounds) playerBounds = bounds
    }) {
        val primaryInk = if (lightMode) Color(0xFF171A20) else Color.White
        // A restrained album-responsive ink: preserve Apple Music-style high
        // contrast rather than painting transport controls in dark cover colors.
        val transportInk by animateColorAsState(
            targetValue = if (lightMode) primaryInk
                else lerp(Color.White, glassArtworkColor.copy(alpha = 1f), 0.20f),
            animationSpec = tween(520, easing = FastOutSlowInEasing),
            label = "albumResponsiveTransportInk"
        )
        val mutedInk = primaryInk.copy(alpha = 0.72f)
        val density = LocalDensity.current
        val overlayDensity = LocalPlayerBaseDensity.current ?: density
        val viewportHeight = maxHeight
        val layoutDirection = LocalLayoutDirection.current
        val wide = maxWidth >= 600.dp && maxWidth > maxHeight * 1.15f
        val insetWidth = with(density) {
            (contentInsets.getLeft(density, layoutDirection) + contentInsets.getRight(density, layoutDirection)).toDp()
        }
        val controlsWidth = (288.dp + insetWidth).coerceIn(maxWidth * 0.46f, maxWidth * 0.58f)
        val controlsFraction = controlsWidth / maxWidth
        val compact = maxHeight < 720.dp || maxWidth < 370.dp
        // More breathing room at both edges without changing icon scale.
        val controlsViewport = ((if (wide) controlsWidth else maxWidth) - insetWidth).coerceAtLeast(0.dp)
        val tightControls = controlsViewport < 312.dp
        val navigationWidth = if (miniPlayerArtwork == null) {
            if (lyricsEnabled) 242.dp else 194.dp
        } else {
            val baseWidth = if (lyricsEnabled) 132.dp else 76.dp
            baseWidth + if (castButton != null) 50.dp else 0.dp
        }
        val horizontal = if (tightControls) ((controlsViewport - navigationWidth) / 2)
            .coerceIn(0.dp, 12.dp) else if (wide) 20.dp else if (compact) 24.dp else 28.dp
        // Lift the entire Now Playing stack, INCLUDING the lower action pill.
        // Padding changes only when viewport size class changes, not per frame.
        val playerBottomPadding = if (wide) 12.dp else 22.dp
        // Shift the transport row upward toward the progress bar while
        // keeping the overall vertical spacing and bottom pill position.
        val transportGap = when {
            maxHeight < 640.dp -> 14.dp
            wide -> 16.dp
            compact -> 18.dp
            else -> 20.dp
        }
        val progressToTransportGap = (transportGap - 8.dp).coerceAtLeast(8.dp)
        val transportToPillGap = transportGap * 2 - progressToTransportGap
        val volumeNavigationLift = if (showVolumeSlider) 12.dp else 0.dp
        var controlsHeightPx by remember { mutableIntStateOf(0) }
        val controlsHeight = with(density) { controlsHeightPx.toDp() }
        var transportHeightPx by remember { mutableIntStateOf(0) }
        val transportHeight = with(density) { transportHeightPx.toDp() }
        val topInset = with(density) { contentInsets.getTop(density).toDp() }
        val bottomInset = with(density) { contentInsets.getBottom(density).toDp() }
        // Keep the entire player stack measured exactly once per song/font.
        // Opening lyrics or the queue changes only compositor-layer opacity and translation.
        val targetHeaderTop = topInset + if (compact) 16.dp else 20.dp
        val detailsTransition by animateFloatAsState(
            targetValue = if (detailsOpen) 1f else 0f,
            animationSpec = tween(250, easing = FastOutSlowInEasing),
            label = "immersiveDetailsCrossfade"
        )
        val composerVisibility by animateFloatAsState(
            targetValue = if (lyricsOpen) 1f else 0f,
            animationSpec = tween(250, easing = FastOutSlowInEasing),
            label = "immersiveComposerCrossfade"
        )
        // Defer expensive lazy lyric measurement until after the artwork
        // fade has largely settled, rather than stacking GPU composition,
        // remeasure and the initial automatic lyric scroll on one frame.
        // Cancelling the effect handles rapid repeated taps safely.
        var showLyricsContent by remember { mutableStateOf(false) }
        LaunchedEffect(lyricsOpen) {
            if (lyricsOpen) {
                delay(220L)
                showLyricsContent = true
            } else {
                showLyricsContent = false
            }
        }
        // Composer has independent, compact top geometry. The normal title
        // remains in its original layout slot (invisible in Lyrics mode), so
        // the seek bar, five transport buttons and lower pill never shift.
        val queueViewportTop = targetHeaderTop + 36.dp
        var creditsHeightPx by remember { mutableIntStateOf(0) }
        val creditsHeight = with(density) { creditsHeightPx.toDp() }
        val lyricsHeaderSpace = (creditsHeight - 36.dp).coerceAtLeast(0.dp) + 12.dp
        val detailsBottomReserve = if (wide) bottomInset + 20.dp
            else transportHeight + bottomInset + playerBottomPadding + 12.dp
        val detailsViewportHeight = (viewportHeight - queueViewportTop - detailsBottomReserve)
            .coerceAtLeast(0.dp)
        // Keep the artwork balanced as the foreground adapts to the
        // compact, evenly spaced transport controls.
        val addedTransportGap = (transportGap -
            (if (wide) 10.dp else if (compact) 14.dp else 16.dp)).coerceAtLeast(0.dp)
        val requestedHero = if (wide) maxHeight else
            (maxHeight - (if (controlsHeightPx > 0) controlsHeight else 320.dp) +
                64.dp + addedTransportGap)
                .coerceIn(maxHeight * 0.45f, maxHeight * 0.80f)
        val heroHeight by animateDpAsState(requestedHero, tween(220), label = "immersiveHeroHeight")
        val isCollapsing = miniPlayerArtwork != null && (portalVisible || previewingLibrary)
        val minimizeMotion = Modifier.graphicsLayer {
            val progress = if (isCollapsing) shownProgress().coerceIn(0f, 1f) else 0f
            val scale = 1f - progress * 0.22f
            scaleX = scale
            scaleY = scale
            translationY = size.height * 0.28f * progress
            alpha = 1f - progress * progress
            shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp * progress)
            clip = progress > 0f
        }
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().then(minimizeMotion)) {
                artwork(
                    Modifier.matchParentSize(),
                    heroHeight, if (wide) (1f - controlsFraction + 0.06f) else 1f
                )
                // The artwork owns both horizontal gestures. The seek bar and
                // playback controls are layered above this touch surface.
                if (!portalVisible && !detailsOpen) {
                    val openLibrary by androidx.compose.runtime.rememberUpdatedState(onLibrary)
                    val openArtist by rememberUpdatedState(onSwipeRight)
                    Box(Modifier.matchParentSize().pointerInput(Unit) {
                        var distance = 0f
                        val thresholdPx = 72.dp.toPx()
                        detectHorizontalDragGestures(
                            onDragStart = { distance = 0f },
                            onHorizontalDrag = { change, amount ->
                                distance += amount
                                change.consume()
                            },
                            onDragEnd = {
                                when {
                                    distance <= -thresholdPx -> openLibrary()
                                    distance >= thresholdPx -> openArtist()
                                    else -> Unit
                                }
                            },
                            onDragCancel = { distance = 0f }
                        )
                    })
                }
                if (portalVisible && !isCollapsing) {
                    // Opaque full-screen black underlay, including BELOW the profile.
                    // No blurred cover or colored artwork can leak around the pill.
                    // The actual floating sheet is rendered over the playback controls.
                    Box(Modifier.matchParentSize()
                        .graphicsLayer { alpha = shownProgress() }
                        .background(
                            if (presentingLibrary) immersiveColors(libraryLightMode).background
                            else Color.Black
                        ))
                }

                // Keep credits separate from the Now Playing title and transport controls.
                Column(
                    Modifier.align(Alignment.TopStart)
                        .fillMaxWidth(if (wide) (1f - controlsFraction).coerceIn(0.42f, 0.75f) else 1f)
                        .padding(start = horizontal, end = horizontal, top = targetHeaderTop)
                        .onSizeChanged { creditsHeightPx = it.height }
                        .graphicsLayer {
                            alpha = composerVisibility * (1f - shownProgress())
                            translationY = (1f - composerVisibility) * 8.dp.toPx()
                        }
                ) {
                    val creditSize = if (compact) 11.sp else 12.sp
                    LyricsHeaderCredit(
                        label = immersiveText("PENULIS LAGU", "SONGWRITERS"),
                        names = composerNames.ifBlank { immersiveText("Kredit belum tersedia", "Credits unavailable") },
                        fontSize = creditSize
                    )
                    if (publisherNames.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        LyricsHeaderCredit(
                            label = immersiveText("PENERBIT MUSIK", "MUSIC PUBLISHER"),
                            names = publisherNames,
                            fontSize = creditSize
                        )
                    }
                }

                // Lyrics reserve extra space for the songwriter credits above them.
                if (detailsViewportHeight > 0.dp) {
                    Box(
                        Modifier.align(if (wide) Alignment.TopStart else Alignment.TopCenter)
                            .fillMaxWidth(if (wide) (1f - controlsFraction).coerceIn(0.42f, 0.75f) else 1f)
                            .padding(start = 20.dp, end = 16.dp, top = queueViewportTop)
                            .height(detailsViewportHeight)
                    ) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = lyricsEnabled && showLyricsContent && !queueOpen,
                            modifier = Modifier.matchParentSize().padding(top = lyricsHeaderSpace),
                            enter = fadeIn(animationSpec = tween(240)),
                            exit = fadeOut(animationSpec = tween(160))
                        ) {
                            lyrics(Modifier.fillMaxSize())
                        }
                        androidx.compose.animation.AnimatedVisibility(
                            visible = queueOpen,
                            modifier = Modifier.matchParentSize(),
                            enter = fadeIn(animationSpec = tween(240)),
                            exit = fadeOut(animationSpec = tween(160))
                        ) {
                            queue(Modifier.fillMaxSize())
                        }
                    }
                }

                val shuffleControl: @Composable () -> Unit = {
                    ImmersiveAction(lightMode, Lucide.Shuffle,
                        if (shuffleEnabled) immersiveText("Acak aktif", "Shuffle on") else immersiveText("Acak nonaktif", "Shuffle off"),
                        onShuffle, hasSong, active = shuffleEnabled, iconSize = 25.dp,
                        iconTint = transportInk, touchSize = if (compact) 48.dp else 50.dp)
                }
                val repeatControl: @Composable () -> Unit = {
                    ImmersiveAction(lightMode, if (repeatMode == 1) Lucide.Repeat1 else Lucide.Repeat,
                        when (repeatMode) {
                            1 -> immersiveText("Ulangi satu lagu", "Repeat one")
                            2 -> immersiveText("Ulangi semua", "Repeat all")
                            else -> immersiveText("Ulangi nonaktif", "Repeat off")
                        }, onRepeat, hasSong, active = repeatMode != 0, iconSize = 25.dp,
                        iconTint = transportInk, touchSize = if (compact) 48.dp else 50.dp)
                }

                // On compact/large-text screens the foreground can scroll rather than
                // clipping transport buttons. The artwork remains a full-screen canvas.
                val foreground: @Composable () -> Unit = {
                    Column(
                        Modifier.fillMaxWidth()
                            .onSizeChanged { controlsHeightPx = it.height }
                            .padding(horizontal = horizontal)
                            .windowInsetsPadding(contentInsets.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                            .padding(bottom = playerBottomPadding)
                    ) {
                        Column(
                            Modifier.fillMaxWidth()
                                .graphicsLayer {
                                    alpha = (1f - detailsTransition) * (1f - shownProgress())
                                    translationY = -8.dp.toPx() * detailsTransition
                                }
                        ) {
                        // Stable typography and measured height in both modes.
                        // Only the parent graphics layer fades this stack.
                        val expandedTitleSize = (titleFontSize *
                            if (compact) 0.78f else 0.84f).coerceIn(24f, 36f)
                        val expandedLineHeight = (titleFontSize *
                            if (compact) 0.90f else 0.97f).coerceIn(29f, 43f)

                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.Start
                            ) {
                                if (miniLyrics != null && hasSong) {
                                    Box(Modifier.fillMaxWidth().height(with(density) { 23.sp.toDp() + 16.dp })) {
                                        if (!detailsOpen && !overlayOpen) miniLyrics(lightMode)
                                    }
                                }
                                Text(
                                    text = title,
                                    fontFamily = titleFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = expandedTitleSize.sp,
                                    lineHeight = expandedLineHeight.sp,
                                    textAlign = TextAlign.Start,
                                    color = primaryInk,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = artist,
                                    fontSize = 16.25f.sp,
                                    color = mutedInk,
                                    textAlign = TextAlign.Start,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    // Artist opens with a right swipe on the artwork.
                                    // Keep this text free of an extra hidden tap target.
                                    modifier = Modifier.padding(top = 5.dp)
                                )
                                // Still measured, but entirely faded out with the
                                // player title when the composer header becomes active.
                                // Reserve the quality-label row from the very first
                                // frame. Native FLAC/ALAC inspection may finish later;
                                // the label fades into this slot instead of moving the
                                // progress bar and transport controls vertically.
                                Box(
                                    Modifier.align(Alignment.Start)
                                        .padding(top = 4.dp)
                                        .height(25.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    quality()
                                }
                            }
                            // Keep its width in the layout on both modes to prevent
                            // changes to title wrapping on every Lyrics toggle.
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Spacer(Modifier.width(12.dp))
                                ImmersiveAction(lightMode, 
                                    if (isFavorite) NusaPlayerIcons.HeartFilled else NusaPlayerIcons.Heart,
                                    immersiveText("Favorit", "Favorite"), onFavorite, hasSong && !detailsOpen,
                                    active = isFavorite, iconSize = 25.dp
                                )
                            }
                        }
                        }
                        Column(Modifier.fillMaxWidth()
                            .graphicsLayer { alpha = 1f - shownProgress() }
                            .onSizeChanged { transportHeightPx = it.height }) {
                        progress(Modifier.fillMaxWidth().padding(top = if (wide) 4.dp else if (compact) 10.dp else 14.dp))
                        Spacer(Modifier.height(progressToTransportGap))
                        // Apple Music-inspired hierarchy: filled transport glyphs,
                        // lighter outline modes and generous, stable touch targets.
                        // Compact sizing avoids horizontal clipping on narrow devices.
                        if (tightControls) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                shuffleControl()
                                repeatControl()
                            }
                            Spacer(Modifier.height(4.dp))
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            if (!tightControls) shuffleControl()
                            TransportGlyphButton(
                                icon = NusaPlayerIcons.Previous,
                                label = immersiveText("Sebelumnya", "Previous"),
                                onClick = onPrevious, enabled = hasSong, tint = transportInk,
                                touchSize = if (compact) 50.dp else 54.dp, iconSize = if (compact) 34.dp else 36.dp
                            )
                            // Only the central glyph is prominent; the button has no
                            // circular plate, shadow or new backdrop blur.
                            TransportGlyphButton(
                                icon = if (isPlaying) NusaPlayerIcons.Pause else NusaPlayerIcons.Play,
                                label = if (isPlaying) immersiveText("Jeda", "Pause") else immersiveText("Putar", "Play"),
                                onClick = onPlayPause, enabled = true, tint = transportInk,
                                touchSize = if (compact) 68.dp else 74.dp,
                                iconSize = if (compact) 46.dp else 50.dp,
                                crossfadeGlyph = true
                            )
                            TransportGlyphButton(
                                icon = NusaPlayerIcons.Next,
                                label = immersiveText("Berikutnya", "Next"),
                                onClick = onNext, enabled = hasSong, tint = transportInk,
                                touchSize = if (compact) 50.dp else 54.dp, iconSize = if (compact) 34.dp else 36.dp
                            )
                            if (!tightControls) repeatControl()
                        }
                        if (showVolumeSlider) {
                            ImmersiveVolumeSlider(
                                tint = transportInk,
                                active = volumeSliderActive && !portalVisible,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Spacer(Modifier.height(
                            if (showVolumeSlider) 6.dp + volumeNavigationLift
                            else transportToPillGap + if (wide) 0.dp else 12.dp
                        ))
                        Spacer(
                            Modifier.align(Alignment.CenterHorizontally)
                                .size(navigationWidth, 56.dp)
                                .onGloballyPositioned { coordinates ->
                                    if (!isCollapsing || navigationPillBounds == null) {
                                        val bounds = coordinates.boundsInRoot()
                                        if (navigationPillBounds != bounds) navigationPillBounds = bounds
                                    }
                                }
                        )
                        }
                    }
                }

                if (wide) {
                    Box(Modifier.align(Alignment.CenterEnd).width(controlsWidth).fillMaxHeight()
                        .padding(top = 68.dp - volumeNavigationLift).verticalScroll(rememberScrollState())) {
                        foreground()
                    }
                } else if (viewportHeight < 560.dp || density.fontScale > 1.35f || tightControls) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        Spacer(Modifier.height(maxOf(180.dp, viewportHeight * 0.35f) - volumeNavigationLift))
                        foreground()
                    }
                } else {
                    Box(Modifier.align(Alignment.BottomCenter)) { foreground() }
                }
            }

            if (portalVisible || previewingLibrary) CompositionLocalProvider(LocalDensity provides overlayDensity) {
            val revealLibraryBehindPlayer = presentingLibrary && miniPlayerArtwork != null
            ImmersiveArtistPortal(
                open = overlayOpen,
                // The real Library is already visible in the space exposed by the shrinking player.
                progress = if (revealLibraryBehindPlayer) ({ 1f }) else shownProgress,
                source = leadingButtonBounds ?: navigationPillBounds,
                host = playerBounds,
                topInsetPx = with(density) { topInset.toPx() },
                onClose = if (presentingLibrary) onLibraryClose else onDiscoveryClose,
                onDragFraction = { fraction ->
                    // No suspend call or coroutine per touch movement.
                    dragFraction = fraction
                    dragActive = true
                },
                onSwipeCancelled = {
                    val releasedAt = dragFraction
                    dragScope.launch {
                        artistLift.snapTo(releasedAt)
                        dragActive = false
                        artistLift.animateTo(
                            1f, animationSpec = settleMiniPlayer
                        )
                    }
                },
                canSwipeDown = {
                    // Do not interrupt the still-opening Animatable with a
                    // drag snapTo; allow gestures once the sheet has settled.
                    portalSettled &&
                        (presentingLibrary || canCloseDiscoveryBySwipe())
                },
                swipeFromHeaderOnly = presentingLibrary,
                swipeLeftToClose = discoveryOpen && portalSettled &&
                    !presentingLibrary && discoverySwipeLeftEnabled,
                profile = {
                    if (presentingLibrary) {
                        val navigationTop = navigationPillBounds?.top
                        val hostBounds = playerBounds
                        val libraryBottomPadding = if (miniPlayerArtwork != null) {
                            ImmersiveMiniDockHeight + 22.dp
                        } else if (navigationTop != null && hostBounds != null) {
                            with(overlayDensity) {
                                // Library already consumes the system bottom inset.
                                (hostBounds.bottom - navigationTop - contentInsets.getBottom(overlayDensity))
                                    .coerceAtLeast(0f).toDp() + 12.dp
                            }.coerceAtLeast(24.dp)
                        } else 96.dp
                        libraryContent(overlayOpen && portalSettled, libraryBottomPadding)
                    }
                    else discoveryContent(portalSettled)
                },
                modifier = Modifier.fillMaxSize().zIndex(
                    if (revealLibraryBehindPlayer && (!overlayOpen || !portalSettled || dragActive)) -1f else 0f
                ).then(if (settledDockBackdrop == null) Modifier else Modifier.drawWithContent {
                    if (drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                        settledDockBackdrop.record { this@drawWithContent.drawContent() }
                        drawLayer(settledDockBackdrop)
                    } else {
                        drawContent()
                    }
                })
            )
            }
        }

        val pill = navigationPillBounds
        val root = playerBounds
        if (pill != null && root != null) PlayerNavigationScaleHost(density, overlayDensity, shownProgress) {
            val navigationDensity = LocalDensity.current
            val reveal = if (miniPlayerArtwork != null) shownProgress().coerceIn(0f, 1f) else 0f
            val startWidth = with(navigationDensity) { pill.width.toDp() }
            val leftInset = contentInsets.getLeft(navigationDensity, LocalLayoutDirection.current)
            val rightInset = contentInsets.getRight(navigationDensity, LocalLayoutDirection.current)
            val bottomScreenInset = contentInsets.getBottom(navigationDensity)
            val compactWidth = with(navigationDensity) {
                (root.width - leftInset - rightInset).toDp() - 48.dp
            }.coerceIn(0.dp, 560.dp)
            val height = lerpDp(56.dp, ImmersiveMiniDockHeight, reveal)
            val width = lerpDp(startWidth, compactWidth, reveal)
            val center = pill.center.x + ((root.center.x + (leftInset - rightInset) / 2f) - pill.center.x) * reveal
            val startY = pill.center.y - with(navigationDensity) { 28.dp.toPx() }
            val endY = root.bottom - bottomScreenInset -
                with(navigationDensity) { (ImmersiveMiniDockHeight + 10.dp).toPx() }
            val miniEnabled = overlayOpen && reveal >= 0.85f
            val playerLight = if (lightMode) 1f else 0f
            val libraryLight = if (libraryLightMode) 1f else 0f
            val navigationLight = when {
                miniPlayerArtwork != null -> playerLight + (1f - playerLight) * reveal
                presentingLibrary && portalVisible -> libraryLight
                else -> playerLight
            }
            val navigationInk = lerp(Color.White, Color(0xFF171A20), navigationLight)
            val miniPlayer: (@Composable (Modifier) -> Unit)? = if (miniPlayerArtwork != null) {
                { slotModifier ->
                    ImmersiveMiniPlayerControls(
                        title, artist, miniPlayerArtwork, hasSong, isPlaying,
                        Color.White, miniEnabled, onHome, onPlayPause, onNext,
                        onLyrics = onLyrics.takeIf { lyricsEnabled },
                        onQueue = onOpenQueue?.let { openQueue ->
                            {
                                onHome()
                                openQueue()
                            }
                        },
                        playbackProgress = miniPlayerProgress,
                        modifier = slotModifier
                    )
                }
            } else null
            ImmersiveOverlayActionPill(
                anchorX = center - root.left - with(navigationDensity) { width.toPx() / 2f },
                anchorY = startY + (endY - startY) * reveal - root.top,
                fullWidth = width,
                miniPlayerWidth = compactWidth,
                height = height,
                miniReveal = reveal,
                glassOpacity = if (miniPlayerArtwork != null) reveal else if (portalVisible) 1f else 0f,
                miniEnabled = miniEnabled,
                miniPlayer = miniPlayer,
                miniPlayerBackdrop = settledDockBackdrop,
                lightFraction = navigationLight,
                ink = navigationInk,
                lyricsEnabled = lyricsEnabled,
                lyricsOpen = lyricsOpen,
                queueOpen = queueOpen,
                libraryOpen = libraryOpen,
                discoveryOpen = discoveryOpen,
                liquidGlassEnabled = liquidGlassEnabled,
                hasSong = hasSong,
                onLeadingPositioned = { coordinates ->
                    val bounds = coordinates.boundsInRoot()
                    if (!portalVisible && reveal == 0f && leadingButtonBounds != bounds) leadingButtonBounds = bounds
                },
                onDiscovery = onDiscovery,
                onLyrics = onLyrics,
                onOpenQueue = onOpenQueue,
                castButton = castButton,
                onLibrary = onLibrary,
                onHome = onHome,
                onSettings = onSettings
            )
        }
    }
}

@Composable
private fun LyricsHeaderCredit(label: String, names: String, fontSize: androidx.compose.ui.unit.TextUnit) {
    Text(
        text = label,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = Color.White.copy(alpha = 0.58f)
    )
    Text(
        text = names,
        fontSize = fontSize,
        lineHeight = 16.sp,
        fontWeight = FontWeight.SemiBold,
        color = Color.White.copy(alpha = 0.90f),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun ImmersiveOverlayActionPill(
    anchorX: Float,
    anchorY: Float,
    fullWidth: Dp,
    miniPlayerWidth: Dp,
    height: Dp,
    miniReveal: Float,
    glassOpacity: Float,
    miniEnabled: Boolean,
    miniPlayer: (@Composable (Modifier) -> Unit)?,
    miniPlayerBackdrop: GraphicsLayer?,
    lightFraction: Float,
    ink: Color,
    lyricsEnabled: Boolean,
    lyricsOpen: Boolean,
    queueOpen: Boolean,
    libraryOpen: Boolean,
    discoveryOpen: Boolean,
    liquidGlassEnabled: Boolean,
    hasSong: Boolean,
    onLeadingPositioned: (LayoutCoordinates) -> Unit,
    onDiscovery: () -> Unit,
    onLyrics: () -> Unit,
    onOpenQueue: (() -> Unit)?,
    castButton: (@Composable (Modifier, Color) -> Unit)?,
    onLibrary: () -> Unit,
    onHome: () -> Unit,
    onSettings: () -> Unit
) {
    val lightMode = lightFraction > 0.5f
    val miniActionSize = 48.dp
    val actionWidth = lerpDp(50.dp, miniActionSize, miniReveal)
    val lyricsVisibility = (1f - miniReveal * 2.5f).coerceIn(0f, 1f)
    val secondActionWidth = if (lyricsEnabled || onOpenQueue != null) 50.dp * lyricsVisibility else 0.dp
    val libraryActionVisibility = if (miniPlayer == null) 1f else 0f
    val libraryActionWidth = actionWidth * libraryActionVisibility
    val discoverVisibility = if (miniPlayer != null) 1f - miniReveal else 1f
    val leadingWidth = if (onOpenQueue == null || lyricsEnabled) actionWidth * discoverVisibility else 0.dp
    val castWidth = if (castButton != null) 50.dp * lyricsVisibility else 0.dp
    val miniWidth = ((fullWidth - leadingWidth - libraryActionWidth * 2 - secondActionWidth - castWidth)
        .coerceAtLeast(0.dp) * miniReveal)
    val position = IntOffset(anchorX.roundToInt(), anchorY.roundToInt())
    Box(Modifier.absoluteOffset { position }.size(fullWidth, height).clipToBounds()) {
        if (glassOpacity > 0f) {
            val surface = Modifier.matchParentSize().graphicsLayer { alpha = glassOpacity }
            if (miniPlayer != null) {
                MiniPlayerSurface(miniPlayerBackdrop, position, surface)
            } else {
                Box(surface.navigationGlassSurface(lightFraction))
            }
        }
        if (miniPlayer != null && lyricsVisibility > 0f) {
            Box(
                Modifier.align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 3.dp)
                    .height(48.dp)
                    .graphicsLayer { alpha = lyricsVisibility }
                    .immersiveGlassPill()
            )
        }
        Row(
            Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            val sharedMiniNavigation = miniPlayer != null && miniReveal > 0f
            val returningFromDiscover = discoveryOpen && !sharedMiniNavigation
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (miniPlayer != null && miniWidth > 0.dp) {
                    Box(Modifier.width(miniWidth).fillMaxHeight().clipToBounds()) {
                        // Keep the dock measured at its final width as its opening is revealed.
                        // Text and playback buttons retain their positions as the shell expands.
                        miniPlayer(
                            Modifier.wrapContentWidth(Alignment.Start, unbounded = true)
                                .width(miniPlayerWidth)
                                .fillMaxHeight()
                                .graphicsLayer {
                                    alpha = FastOutSlowInEasing.transform(
                                        ((miniReveal - 0.28f) / 0.50f).coerceIn(0f, 1f)
                                    )
                                    translationY = 5.dp.toPx() * (1f - miniReveal)
                                }
                        )
                    }
                }
                if (leadingWidth > 0.dp) {
                    Box(Modifier.width(leadingWidth).clipToBounds()
                        .onGloballyPositioned(onLeadingPositioned)
                        .graphicsLayer { alpha = discoverVisibility }) {
                        if (onOpenQueue != null) {
                            ImmersiveAction(
                                lightMode, Lucide.MessageSquareQuote,
                                if (lyricsOpen) immersiveText("Tutup lirik", "Close lyrics")
                                else immersiveText("Buka lirik", "Open lyrics"),
                                onLyrics, enabled = hasSong && miniReveal == 0f,
                                active = lyricsOpen, iconSize = 23.dp, touchSize = actionWidth,
                                iconTint = ink, liquidMotion = liquidGlassEnabled, saltIcon = true
                            )
                        } else ImmersiveAction(
                            lightMode,
                            if (returningFromDiscover) SaltIcons.ArrowBack else NusaNavigationIcons.Discover,
                            if (returningFromDiscover) immersiveText("Kembali ke pemutar", "Back to Now Playing")
                            else immersiveText("Jelajahi", "Discover"),
                            if (returningFromDiscover) onHome else onDiscovery,
                            enabled = discoverVisibility == 1f,
                            iconSize = if (returningFromDiscover) 23.dp else 25.dp,
                            touchSize = actionWidth,
                            iconTint = ink, liquidMotion = liquidGlassEnabled,
                            inactiveAlpha = 1f, saltIcon = true
                        )
                    }
                }
            }
            if (secondActionWidth > 0.dp) {
                Box(Modifier.width(secondActionWidth).clipToBounds().graphicsLayer { alpha = lyricsVisibility }) {
                    if (onOpenQueue != null) {
                        ImmersiveAction(
                            lightMode, Lucide.ListMusic,
                            if (queueOpen) immersiveText("Tutup antrean lagu", "Close playback queue")
                            else immersiveText("Antrean lagu", "Playback queue"),
                            onOpenQueue, enabled = miniReveal == 0f, active = queueOpen, iconSize = 23.dp,
                            iconTint = ink, liquidMotion = liquidGlassEnabled, saltIcon = true
                        )
                    } else {
                        ImmersiveAction(
                            lightMode, Lucide.MessageSquareText,
                            if (lyricsOpen) immersiveText("Tutup lirik", "Close lyrics")
                            else immersiveText("Buka lirik", "Open lyrics"),
                            onLyrics, enabled = hasSong && miniReveal == 0f, active = lyricsOpen, iconSize = 23.dp,
                            iconTint = ink, liquidMotion = liquidGlassEnabled, saltIcon = true
                        )
                    }
                }
            }
            if (castButton != null && castWidth > 0.dp) {
                Box(Modifier.width(castWidth).height(50.dp).clipToBounds()
                    .graphicsLayer { alpha = lyricsVisibility }) {
                    castButton(Modifier.fillMaxSize(), ink)
                }
            }
            if (libraryActionWidth > 0.dp) {
                Box(Modifier.width(libraryActionWidth).clipToBounds().graphicsLayer { alpha = libraryActionVisibility }) {
                    val returningFromLibrary = libraryOpen && !sharedMiniNavigation
                    Crossfade(
                        targetState = returningFromLibrary,
                        animationSpec = tween(95),
                        label = "navigationLibraryHomeGlyph"
                    ) { showingLibraryHome ->
                        ImmersiveAction(
                            lightMode,
                            if (showingLibraryHome) SaltIcons.ArrowBack else NusaNavigationIcons.Library,
                            if (showingLibraryHome) immersiveText("Kembali ke pemutar", "Back to Now Playing")
                            else immersiveText("Perpustakaan", "Library"),
                            if (showingLibraryHome) onHome else onLibrary,
                            active = sharedMiniNavigation && libraryOpen,
                            enabled = showingLibraryHome == returningFromLibrary && libraryActionVisibility == 1f,
                            iconSize = 23.dp, touchSize = actionWidth,
                            iconTint = ink, liquidMotion = liquidGlassEnabled, saltIcon = true
                        )
                    }
                }
            }
            if (libraryActionWidth > 0.dp) {
                Box(Modifier.width(libraryActionWidth).clipToBounds().graphicsLayer { alpha = libraryActionVisibility }) {
                    ImmersiveAction(
                        lightMode, Lucide.Settings,
                        immersiveText("Pengaturan", "Settings"),
                        onSettings, enabled = libraryActionVisibility == 1f,
                        iconSize = 23.dp, touchSize = actionWidth,
                        iconTint = ink, liquidMotion = liquidGlassEnabled, saltIcon = true
                    )
                }
            }
        }
    }
}

/**
 * Filled SF-inspired transport silhouettes built into NusaMusic. This keeps
 * the design familiar on Android without bundling Apple's licensed SF assets.
 * Press animations transform only the icon layer, never the row or touch area.
 */
@Composable
private fun TransportGlyphButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean,
    tint: Color,
    touchSize: Dp,
    iconSize: Dp,
    crossfadeGlyph: Boolean = false
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val iconScale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.91f else 1f,
        animationSpec = spring(dampingRatio = 0.87f, stiffness = 760f),
        label = "transportGlyphPress"
    )
    IconButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = Modifier.size(touchSize)
    ) {
        val glyph: @Composable (ImageVector) -> Unit = { vector ->
            Icon(
                imageVector = vector,
                contentDescription = label,
                tint = tint.copy(alpha = if (enabled) 1f else 0.30f),
                modifier = Modifier.size(iconSize).graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                }
            )
        }
        if (crossfadeGlyph) {
            Crossfade(targetState = icon, animationSpec = tween(135),
                label = "immersivePlayPauseGlyph") { vector -> glyph(vector) }
        } else {
            glyph(icon)
        }
    }
}


@Composable
private fun ImmersiveAction(
    lightMode: Boolean,
    icon: ImageVector, label: String, onClick: () -> Unit, enabled: Boolean = true,
    active: Boolean = false, iconSize: Dp = 22.dp,
    iconTint: Color? = null,
    liquidMotion: Boolean = false,
    touchSize: Dp = 50.dp,
    inactiveAlpha: Float = 0.68f,
    saltIcon: Boolean = false
) {
    // iOS-inspired liquid press response is a restrained native Compose
    // spring, not a screen-wide transform or heavy shader animation.
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val touchScale by animateFloatAsState(
        targetValue = if (liquidMotion && pressed) 0.945f else 1f,
        animationSpec = spring(
            dampingRatio = 0.86f,
            stiffness = 680f
        ),
        label = "liquidNavigationPress"
    )
    val pressLight by animateFloatAsState(
        targetValue = if (liquidMotion && pressed && enabled) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.87f, stiffness = 750f),
        label = "liquidPressReflection"
    )
    IconButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = Modifier.size(touchSize)
            .graphicsLayer {
                scaleX = touchScale
                scaleY = touchScale
            }
            // A tiny caustic glint blooms under the finger on touch, then
            // recedes. Unlike a ripple it stays within the round tap target.
            .drawWithCache {
                val highlight = Brush.radialGradient(
                    listOf(
                        Color.White.copy(alpha = 0.16f * pressLight),
                        Color.White.copy(alpha = 0.045f * pressLight),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.34f, size.height * 0.26f),
                    radius = size.width * 0.63f
                )
                onDrawWithContent {
                    drawContent()
                    if (liquidMotion && pressLight > 0.001f) {
                        drawCircle(
                            brush = highlight,
                            radius = size.width * 0.49f,
                            center = center
                        )
                    }
                }
            }
            .semantics { selected = active }
    ) {
        val tint = (iconTint ?: if (lightMode) Color(0xFF171A20) else Color.White)
            .copy(alpha = if (!enabled) 0.26f else if (active) 1f else inactiveAlpha)
        if (saltIcon) SaltIcon(icon, label, tint = tint, modifier = Modifier.size(iconSize))
        else Icon(icon, label, tint = tint, modifier = Modifier.size(iconSize))
    }
}
