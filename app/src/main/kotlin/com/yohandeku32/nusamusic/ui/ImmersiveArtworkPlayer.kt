package com.yohandeku32.nusamusic.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    discoveryOpen: Boolean = false,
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
    onSwipeRight: () -> Unit = onDiscovery,
    showVolumeSlider: Boolean = false,
    volumeSliderActive: Boolean = true,
    miniPlayerArtwork: (@Composable (Modifier) -> Unit)? = null,
    onSearchLibrary: () -> Unit = {}
) {
    var playerBounds by remember { mutableStateOf<Rect?>(null) }
    var navigationPillBounds by remember { mutableStateOf<Rect?>(null) }
    var discoverButtonBounds by remember { mutableStateOf<Rect?>(null) }
    val artistLift = remember { Animatable(0f) }
    // Both content sources are recorded beneath the same small glass
    // controls: current-player artwork and the currently visible portal.
    var portalSettled by remember { mutableStateOf(false) }
    val dragScope = rememberCoroutineScope()
    var dragActive by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(1f) }
    val shownProgress: () -> Float = {
        if (dragActive) dragFraction else artistLift.value
    }
    var portalMounted by remember { mutableStateOf(false) }
    var lastOverlayIsLibrary by remember { mutableStateOf(false) }
    val overlayOpen = discoveryOpen || libraryOpen
    // Make the first overlay frame part of the tap recomposition, instead
    // of waiting for LaunchedEffect to mount the portal a frame later.
    val portalVisible = overlayOpen || portalMounted
    val presentingLibrary = if (overlayOpen) libraryOpen else lastOverlayIsLibrary
    LaunchedEffect(discoveryOpen, libraryOpen) {
        if (overlayOpen) {
            dragActive = false
            lastOverlayIsLibrary = libraryOpen
            portalMounted = true
            portalSettled = false
            // Start the animation immediately. Previously awaiting the next
            // frame added noticeable latency on Library taps; its expensive
            // metadata indexing is still deferred until the sheet settles.
            artistLift.animateTo(
                1f,
                animationSpec = tween(
                    if (libraryOpen) 300 else 350,
                    easing = FastOutSlowInEasing
                )
            )
            portalSettled = true
        } else {
            portalSettled = false
            // Continue closing from the actual finger position, not 100%.
            if (dragActive) {
                artistLift.snapTo(dragFraction)
                dragActive = false
            }
            // Touch-down dismiss should not leave a 600ms tail after the
            // sheet has already followed the finger most of the way.
            val remainingMs = (225f * artistLift.value)
                .toInt().coerceIn(75, 225)
            artistLift.animateTo(
                0f, animationSpec = tween(remainingMs, easing = FastOutSlowInEasing)
            )
            portalMounted = false
        }
    }
    val openMinimizedLibrary by rememberUpdatedState(onLibrary)
    val minimizeGesture = if (miniPlayerArtwork != null && !portalVisible && !lyricsOpen) {
        Modifier.pointerInput(Unit) {
            val threshold = 64.dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (down.position.y > size.height * 0.55f) return@awaitEachGesture
                var draggingDown = false
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes
                        .firstOrNull { it.id == down.id } ?: break
                    val distance = change.position - down.position
                    if (!change.pressed) {
                        if (draggingDown && shouldDismissOverlaySwipe(distance.x, distance.y, threshold)) {
                            change.consume()
                            openMinimizedLibrary()
                        }
                        break
                    }
                    if (!draggingDown && distance.getDistance() > viewConfiguration.touchSlop) {
                        if (distance.y <= kotlin.math.abs(distance.x) * 1.25f) break
                        draggingDown = true
                    }
                    if (draggingDown && change.position != change.previousPosition) change.consume()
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
        val navigationWidth = if (lyricsEnabled) 242.dp else 194.dp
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
        // Switching Lyrics changes only compositor-layer opacity/translation:
        // no header height collapse, transport jump, hero relayout or feedback
        // from onSizeChanged during the entrance animation.
        val targetHeaderTop = topInset + if (compact) 16.dp else 20.dp
        val lyricsTransition by animateFloatAsState(
            targetValue = if (lyricsOpen) 1f else 0f,
            animationSpec = tween(250, easing = FastOutSlowInEasing),
            label = "immersiveLyricsCrossfade"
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
        val lyricsViewportTop = if (wide) targetHeaderTop + 48.dp
            else targetHeaderTop + 48.dp
        val lyricsBottomReserve = if (wide) bottomInset + 20.dp
            else transportHeight + bottomInset + playerBottomPadding + 12.dp
        val lyricsViewportHeight = (viewportHeight - lyricsViewportTop - lyricsBottomReserve)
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
        val minimizeMotion = if (miniPlayerArtwork != null && presentingLibrary && portalVisible) {
            Modifier.graphicsLayer { translationY = shownProgress().coerceIn(0f, 1f) * 24.dp.toPx() }
        } else Modifier
        artwork(
            Modifier.matchParentSize().then(minimizeMotion),
            heroHeight, if (wide) (1f - controlsFraction + 0.06f) else 1f
        )
        // The artwork owns both horizontal gestures. The seek bar and
        // playback controls are layered above this touch surface.
        if (!portalVisible && !lyricsOpen) {
            val openLibrary by androidx.compose.runtime.rememberUpdatedState(onLibrary)
            val openArtist by androidx.compose.runtime.rememberUpdatedState(onSwipeRight)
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
        if (portalVisible) {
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

        // Dedicated top composer instead of reflowing the large Now Playing
        // title into smaller credits. Both fades are graphics layers only.
        Column(
            Modifier.align(Alignment.TopStart)
                .padding(start = horizontal, end = horizontal, top = targetHeaderTop)
                .graphicsLayer {
                    alpha = lyricsTransition * (1f - shownProgress())
                    translationY = (1f - lyricsTransition) * 8.dp.toPx()
                }
        ) {
            Text(
                text = "SONGWRITERS",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.58f)
            )
            Text(
                text = composerNames.ifBlank { "Unknown songwriter" },
                fontSize = if (compact) 11.sp else 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.90f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Render lyrics above the artwork-derived ambient but BELOW the
        // foreground controls. A delayed, gentle fade lets the album metadata
        // start its smooth trip upward before lines come into focus.
        if (lyricsEnabled && lyricsViewportHeight > 0.dp) {
            androidx.compose.animation.AnimatedVisibility(
                visible = showLyricsContent && lyricsViewportHeight > 0.dp,
                modifier = Modifier.align(if (wide) Alignment.TopStart else Alignment.TopCenter)
                    .fillMaxWidth(if (wide) (1f - controlsFraction).coerceIn(0.42f, 0.75f) else 1f)
                    // Slightly more breathing room than the previous
                    // revision: 20dp outer + 16dp safe glyph inset = 36dp.
                    // The glyph padding itself remains untouched for glow.
                    .padding(start = 20.dp, end = 16.dp)
                    .padding(top = lyricsViewportTop)
                    .height(lyricsViewportHeight),
                // Only composite the existing lyric canvas: do not animate
                // its bounds or seek target while the viewport is created.
                enter = fadeIn(animationSpec = tween(240)),
                exit = fadeOut(animationSpec = tween(160))
            ) {
                Box(Modifier.fillMaxSize()) {
                    // Reuse the existing synced lyrics, timing and follow-scroll.
                    lyrics(Modifier.fillMaxSize())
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
                            alpha = (1f - lyricsTransition) * (1f - shownProgress())
                            translationY = -8.dp.toPx() * lyricsTransition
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
                                if (!lyricsOpen && !overlayOpen) miniLyrics(lightMode)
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
                            immersiveText("Favorit", "Favorite"), onFavorite, hasSong && !lyricsOpen,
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
                            val bounds = coordinates.boundsInRoot()
                            if (navigationPillBounds != bounds) navigationPillBounds = bounds
                        }
                )
                }
            }
        }

        if (wide) {
            Box(Modifier.align(Alignment.CenterEnd).width(controlsWidth).fillMaxHeight()
                .then(minimizeMotion)
                .padding(top = 68.dp - volumeNavigationLift).verticalScroll(rememberScrollState())) {
                foreground()
            }
        } else if (maxHeight < 560.dp || density.fontScale > 1.35f || tightControls) {
            Column(Modifier.fillMaxSize().then(minimizeMotion).verticalScroll(rememberScrollState())) {
                Spacer(Modifier.height(maxOf(180.dp, viewportHeight * 0.35f) - volumeNavigationLift))
                foreground()
            }
        } else {
            Box(Modifier.align(Alignment.BottomCenter).then(minimizeMotion)) { foreground() }
        }

        if (portalVisible) CompositionLocalProvider(LocalDensity provides overlayDensity) {
        ImmersiveArtistPortal(
            open = overlayOpen,
            progress = shownProgress,
            source = discoverButtonBounds ?: navigationPillBounds,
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
                        1f, animationSpec = tween(170, easing = FastOutSlowInEasing)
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
            profile = {
                if (presentingLibrary) {
                    val navigationTop = navigationPillBounds?.top
                    val hostBounds = playerBounds
                    val libraryBottomPadding = if (miniPlayerArtwork != null) {
                        ImmersiveMiniDockHeight + 12.dp
                    } else if (navigationTop != null && hostBounds != null) {
                        with(overlayDensity) {
                            // Library already consumes the system bottom inset.
                            (hostBounds.bottom - navigationTop - contentInsets.getBottom(overlayDensity))
                                .coerceAtLeast(0f).toDp() + 12.dp
                        }.coerceAtLeast(24.dp)
                    } else 96.dp
                    libraryContent(portalSettled, libraryBottomPadding)
                }
                else discoveryContent(portalSettled)
            },
            modifier = Modifier.fillMaxSize()
        )
        }

        val pill = navigationPillBounds
        val root = playerBounds
        if (portalVisible && miniPlayerArtwork != null) {
            CompositionLocalProvider(LocalDensity provides overlayDensity) {
                ImmersiveMiniPlayerDock(
                    title = title,
                    artist = artist,
                    artwork = miniPlayerArtwork,
                    hasSong = hasSong,
                    isPlaying = isPlaying,
                    librarySelected = presentingLibrary,
                    lightMode = presentingLibrary && libraryLightMode,
                    enabled = overlayOpen,
                    onExpand = onHome,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onDiscover = onDiscovery,
                    onLibrary = onLibrary,
                    onSearch = onSearchLibrary,
                    onSettings = onSettings,
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .windowInsetsPadding(contentInsets.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                        .graphicsLayer {
                            val reveal = shownProgress().coerceIn(0f, 1f)
                            alpha = reveal
                            translationY = (1f - reveal) * 30.dp.toPx()
                        }
                )
            }
        } else if (pill != null && root != null) PlayerNavigationScaleHost(density, overlayDensity, shownProgress) {
            val navigationDensity = LocalDensity.current
            val pillWidth = with(density) { pill.width.toDp() }
            val anchorX = pill.center.x - root.left - with(navigationDensity) { pillWidth.toPx() / 2 }
            val anchorY = pill.center.y - root.top - with(navigationDensity) { 28.dp.toPx() }
            ImmersiveOverlayActionPill(
                anchorX = anchorX,
                anchorY = anchorY,
                fullWidth = pillWidth,
                lightMode = if (presentingLibrary && portalVisible) libraryLightMode else lightMode,
                lyricsEnabled = lyricsEnabled,
                lyricsOpen = lyricsOpen,
                libraryOpen = libraryOpen,
                discoveryOpen = discoveryOpen,
                liquidGlassEnabled = liquidGlassEnabled,
                hasSong = hasSong,
                onDiscoverPositioned = { coordinates ->
                    val bounds = coordinates.boundsInRoot()
                    if (!portalVisible && discoverButtonBounds != bounds) discoverButtonBounds = bounds
                },
                onDiscovery = onDiscovery,
                onLyrics = onLyrics,
                onLibrary = onLibrary,
                onHome = onHome,
                onSettings = onSettings
            )
        }
    }
}

@Composable
private fun ImmersiveOverlayActionPill(
    anchorX: Float,
    anchorY: Float,
    fullWidth: Dp,
    lightMode: Boolean,
    lyricsEnabled: Boolean,
    lyricsOpen: Boolean,
    libraryOpen: Boolean,
    discoveryOpen: Boolean,
    liquidGlassEnabled: Boolean,
    hasSong: Boolean,
    onDiscoverPositioned: (LayoutCoordinates) -> Unit,
    onDiscovery: () -> Unit,
    onLyrics: () -> Unit,
    onLibrary: () -> Unit,
    onHome: () -> Unit,
    onSettings: () -> Unit
) {
    Row(
        modifier = Modifier.absoluteOffset { IntOffset(anchorX.roundToInt(), anchorY.roundToInt()) }
            .size(fullWidth, 56.dp)
            .immersiveGlassPill(lightMode = lightMode),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        Box(Modifier.onGloballyPositioned(onDiscoverPositioned)) {
            ImmersiveAction(
                lightMode,
                if (discoveryOpen) SaltIcons.ArrowBack else NusaNavigationIcons.Discover,
                if (discoveryOpen) immersiveText("Kembali ke pemutar", "Back to Now Playing")
                else immersiveText("Jelajahi", "Discover"),
                if (discoveryOpen) onHome else onDiscovery,
                iconSize = if (discoveryOpen) 23.dp else 25.dp,
                liquidMotion = liquidGlassEnabled,
                inactiveAlpha = 1f, saltIcon = true
            )
        }
        if (lyricsEnabled) {
            ImmersiveAction(
                lightMode, Lucide.MessageSquareText,
                if (lyricsOpen) immersiveText("Tutup lirik", "Close lyrics")
                else immersiveText("Buka lirik", "Open lyrics"),
                onLyrics, hasSong, active = lyricsOpen, iconSize = 23.dp,
                liquidMotion = liquidGlassEnabled, saltIcon = true
            )
        }
        // A single stable 50dp slot morphs Library into the return arrow. Keeping
        // the same measured slot prevents the entire navigation row from
        // redistributing its icons in the middle of a page transition.
        Crossfade(
            targetState = libraryOpen,
            animationSpec = tween(95),
            label = "navigationLibraryHomeGlyph"
        ) { showingLibraryHome ->
            ImmersiveAction(
                lightMode,
                if (showingLibraryHome)
                    SaltIcons.ArrowBack
                else NusaNavigationIcons.Library,
                if (showingLibraryHome)
                    immersiveText("Kembali ke pemutar", "Back to Now Playing")
                else immersiveText("Perpustakaan", "Library"),
                if (showingLibraryHome) onHome else onLibrary,
                enabled = showingLibraryHome == libraryOpen,
                iconSize = 23.dp,
                liquidMotion = liquidGlassEnabled, saltIcon = true
            )
        }
        ImmersiveAction(
            lightMode, Lucide.Settings,
            immersiveText("Pengaturan", "Settings"),
            onSettings, iconSize = 23.dp,
            liquidMotion = liquidGlassEnabled, saltIcon = true
        )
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
