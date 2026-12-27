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
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private enum class ArtworkDrag { Down, Left, Right }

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
    val settleLightSwipe = remember {
        spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 320f)
    }
    val canBlurDock = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        LocalView.current.isHardwareAccelerated && miniPlayerArtwork != null
    val dockBackdrop = if (canBlurDock) rememberGraphicsLayer() else null
    var portalSettled by remember { mutableStateOf(false) }
    val dragScope = rememberCoroutineScope()
    var dragActive by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(1f) }
    var openingVelocity by remember { mutableFloatStateOf(0f) }
    var closingVelocity by remember { mutableFloatStateOf(0f) }
    var openingDrag by remember { mutableStateOf<ArtworkDrag?>(null) }
    var portalDismissAxis by remember { mutableStateOf<OverlayDragAxis?>(null) }
    val previewingLibrary = openingDrag == ArtworkDrag.Down || openingDrag == ArtworkDrag.Left
    var restorePlayerJob by remember { mutableStateOf<Job?>(null) }
    val shownProgress: () -> Float = {
        if (dragActive) dragFraction else artistLift.value
    }
    var portalMounted by remember { mutableStateOf(false) }
    var lastOverlayIsLibrary by remember { mutableStateOf(false) }
    val overlayOpen = discoveryOpen || libraryOpen
    val detailsOpen = lyricsOpen || queueOpen
    // Make the first overlay frame part of the tap recomposition, instead
    // of waiting for LaunchedEffect to mount the portal a frame later.
    val portalVisible = overlayOpen || portalMounted
    val visibleDockBackdrop = dockBackdrop.takeIf { portalVisible || previewingLibrary }
    val presentingLibrary = if (overlayOpen) libraryOpen else previewingLibrary || lastOverlayIsLibrary
    LaunchedEffect(discoveryOpen, libraryOpen) {
        if (overlayOpen) {
            restorePlayerJob?.cancel()
            val releasedDrag = dragActive && openingDrag != null
            if (dragActive) artistLift.snapTo(dragFraction)
            lastOverlayIsLibrary = libraryOpen
            portalDismissAxis = null
            closingVelocity = 0f
            portalMounted = true
            dragActive = false
            portalSettled = false
            // Start the animation immediately. Previously awaiting the next
            // frame added noticeable latency on Library taps; its expensive
            // metadata indexing is still deferred until the sheet settles.
            val lightSwipe = releasedDrag && openingDrag == ArtworkDrag.Down
            artistLift.animateTo(
                1f,
                animationSpec = when {
                    lightSwipe -> settleLightSwipe
                    releasedDrag -> settleMiniPlayer
                    else -> tween(
                        durationMillis = if (miniPlayerArtwork != null || libraryOpen) 300 else 350,
                        easing = FastOutSlowInEasing
                    )
                },
                initialVelocity = if (releasedDrag && openingVelocity > 0f) openingVelocity else 0f
            )
            openingDrag = null
            openingVelocity = 0f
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
                0f,
                animationSpec = if (releasedDrag) settleMiniPlayer
                    else tween(remainingMs, easing = FastOutSlowInEasing),
                initialVelocity = if (releasedDrag) closingVelocity else 0f
            )
            closingVelocity = 0f
            portalDismissAxis = null
            portalMounted = false
        }
    }
    val openMinimizedLibrary by rememberUpdatedState(onLibrary)
    val openArtistFromGesture by rememberUpdatedState(onSwipeRight)
    val canOpenArtist by rememberUpdatedState(hasSong && artist.isNotBlank())
    val minimizeGesture = if (miniPlayerArtwork != null && !portalVisible && !detailsOpen) {
        Modifier.pointerInput(Unit) {
            val verticalThreshold = 32.dp.toPx()
            val horizontalThreshold = 64.dp.toPx()
            val flingThreshold = 12.dp.toPx()
            val horizontalFlingThreshold = 20.dp.toPx()
            val flingSpeed = 520.dp.toPx()
            val horizontalFlingSpeed = 480.dp.toPx()
            val reverseSpeed = 300.dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (down.position.y > size.height * 0.64f) return@awaitEachGesture
                val touchSlop = viewConfiguration.touchSlop
                val downSlop = touchSlop.coerceAtMost(4.dp.toPx())
                val horizontalSlop = touchSlop.coerceAtMost(8.dp.toPx())
                val canDragDown = down.position.y <= size.height * 0.55f
                val verticalTravel = (size.height * 0.28f).coerceIn(120.dp.toPx(), 220.dp.toPx())
                val velocityTracker = VelocityTracker().also { it.addPointerInputChange(down) }
                var direction: ArtworkDrag? = null
                var commit = false
                var releaseVelocity = 0f
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes
                        .firstOrNull { it.id == down.id } ?: break
                    val distance = change.position - down.position
                    val absX = kotlin.math.abs(distance.x)
                    val absY = kotlin.math.abs(distance.y)
                    velocityTracker.addPointerInputChange(change)
                    if (direction == null && change.pressed) {
                        direction = when {
                            canDragDown && distance.y > downSlop && distance.y > absX * 1.25f -> ArtworkDrag.Down
                            absX > horizontalSlop && absX > absY * 1.25f && distance.x < 0f -> ArtworkDrag.Left
                            absX > horizontalSlop && absX > absY * 1.25f && canOpenArtist -> ArtworkDrag.Right
                            absY > touchSlop && (distance.y < 0f || !canDragDown) -> break
                            else -> continue
                        }
                        restorePlayerJob?.cancel()
                        openingVelocity = 0f
                        portalDismissAxis = null
                        openingDrag = direction
                        dragActive = true
                    }
                    val drag = direction ?: break
                    val travel = when (drag) {
                        ArtworkDrag.Down -> verticalTravel
                        ArtworkDrag.Left -> size.width.toFloat().coerceAtLeast(145.dp.toPx())
                        ArtworkDrag.Right -> size.width.toFloat().coerceAtLeast(200.dp.toPx())
                    }
                    val offset = when (drag) {
                        ArtworkDrag.Down -> distance.y
                        ArtworkDrag.Left -> -distance.x
                        ArtworkDrag.Right -> distance.x
                    }
                    val dragSlop = if (drag == ArtworkDrag.Down) downSlop else horizontalSlop
                    dragFraction = ((offset - dragSlop) / travel).coerceIn(0f, 1f)
                    change.consume()
                    if (!change.pressed) {
                        val velocity = velocityTracker.calculateVelocity()
                        when (drag) {
                            ArtworkDrag.Down -> {
                                val fling = velocity.y >= flingSpeed && velocity.y > kotlin.math.abs(velocity.x) * 1.25f
                                val threshold = if (fling) flingThreshold else verticalThreshold
                                releaseVelocity = (velocity.y / travel).coerceIn(-4f, 4f)
                                commit = velocity.y >= -reverseSpeed &&
                                    shouldDismissOverlaySwipe(distance.x, distance.y, threshold)
                            }
                            ArtworkDrag.Left -> {
                                val fling = velocity.x <= -horizontalFlingSpeed &&
                                    kotlin.math.abs(velocity.x) > kotlin.math.abs(velocity.y) * 1.25f
                                val threshold = if (fling) horizontalFlingThreshold else horizontalThreshold
                                releaseVelocity = (-velocity.x / travel).coerceIn(-4f, 4f)
                                commit = velocity.x <= reverseSpeed &&
                                    offset >= threshold && offset > absY * 1.2f
                            }
                            ArtworkDrag.Right -> {
                                val fling = velocity.x >= horizontalFlingSpeed &&
                                    velocity.x > kotlin.math.abs(velocity.y) * 1.25f
                                val threshold = if (fling) horizontalFlingThreshold else horizontalThreshold
                                releaseVelocity = (velocity.x / travel).coerceIn(-4f, 4f)
                                commit = velocity.x >= -reverseSpeed &&
                                    offset >= threshold && offset > absY * 1.2f
                            }
                        }
                        if (commit) openingVelocity = releaseVelocity.coerceIn(0f, 4f)
                        break
                    }
                }
                if (commit) {
                    if (direction == ArtworkDrag.Right) openArtistFromGesture()
                    else openMinimizedLibrary()
                }
                if (direction != null) {
                    // Cancelled or rejected gestures spring back from the release point.
                    // A successful open cancels this fallback before it changes geometry.
                    val settleVelocity = releaseVelocity
                    restorePlayerJob = dragScope.launch {
                        if (commit) delay(80L)
                        artistLift.snapTo(dragFraction)
                        dragActive = false
                        artistLift.animateTo(0f, settleMiniPlayer, initialVelocity = settleVelocity)
                        openingDrag = null
                        openingVelocity = 0f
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
            val actionCount = miniPlayerNavigationActionCount(lyricsEnabled, onOpenQueue != null, castButton != null)
            50.dp * actionCount + 32.dp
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
            val progress = shownProgress().coerceIn(0f, 1f)
            val rightSwipe = openingDrag == ArtworkDrag.Right
            val leftSwipe = openingDrag == ArtworkDrag.Left
            val returningLeft = openingDrag == null && portalDismissAxis == OverlayDragAxis.Left && !presentingLibrary
            val closingProgress = if (isCollapsing) progress else 0f
            when {
                rightSwipe -> {
                    val scale = 1f - progress * 0.04f
                    scaleX = scale
                    scaleY = scale
                    translationX = size.width * progress
                    translationY = 0f
                    alpha = 1f - ((progress - 0.65f) / 0.35f).coerceIn(0f, 1f)
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp * progress)
                    clip = progress > 0f
                }
                leftSwipe -> {
                    val scale = 1f - progress * 0.05f
                    scaleX = scale
                    scaleY = scale
                    translationX = -size.width * progress
                    translationY = 0f
                    alpha = 1f - ((progress - 0.65f) / 0.35f).coerceIn(0f, 1f)
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp * progress)
                    clip = progress > 0f
                }
                returningLeft -> {
                    val scale = 1f - closingProgress * 0.05f
                    scaleX = scale
                    scaleY = scale
                    translationX = size.width * closingProgress * 0.28f
                    translationY = 0f
                    alpha = 1f - closingProgress * closingProgress
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp * closingProgress)
                    clip = closingProgress > 0f
                }
                openingDrag == null && portalDismissAxis == OverlayDragAxis.Down && !presentingLibrary -> {
                    val scale = 1f - closingProgress * 0.05f
                    scaleX = scale
                    scaleY = scale
                    translationX = 0f
                    translationY = 0f
                    alpha = 1f - closingProgress * closingProgress * 0.5f
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp * closingProgress)
                    clip = closingProgress > 0f
                }
                else -> {
                    val scale = 1f - closingProgress * 0.22f
                    scaleX = scale
                    scaleY = scale
                    translationX = 0f
                    translationY = size.height * 0.28f * closingProgress
                    alpha = 1f - closingProgress * closingProgress
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp * closingProgress)
                    clip = closingProgress > 0f
                }
            }
        }
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().then(minimizeMotion)) {
                artwork(
                    Modifier.matchParentSize(),
                    heroHeight, if (wide) (1f - controlsFraction + 0.06f) else 1f
                )
                // The artwork owns both horizontal gestures. The seek bar and
                // playback controls are layered above this touch surface.
                if (miniPlayerArtwork == null && !portalVisible && !detailsOpen) {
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
                                        .height(with(density) { (15.sp.toDp() + 8.dp).coerceAtLeast(25.dp) }),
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
                                    if ((!isCollapsing && openingDrag == null) || navigationPillBounds == null) {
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
                onDragAxisChanged = { axis ->
                    portalDismissAxis = axis
                },
                onReleaseVelocity = { velocity ->
                    closingVelocity = velocity
                },
                onSwipeCancelled = {
                    val releasedAt = dragFraction
                    val releaseVel = closingVelocity
                    dragScope.launch {
                        portalSettled = false
                        artistLift.snapTo(releasedAt)
                        dragActive = false
                        artistLift.animateTo(1f, settleMiniPlayer, initialVelocity = releaseVel)
                        closingVelocity = 0f
                        portalDismissAxis = null
                        portalSettled = true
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
                openingFromRight = openingDrag == ArtworkDrag.Right && !presentingLibrary,
                activeDismissAxis = portalDismissAxis.takeIf { !presentingLibrary },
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
                ).then(if (visibleDockBackdrop == null) Modifier else Modifier.drawWithContent {
                    if (drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                        visibleDockBackdrop.record { this@drawWithContent.drawContent() }
                        drawLayer(visibleDockBackdrop)
                    } else {
                        drawContent()
                    }
                })
            )
            }
        }

        val pill = navigationPillBounds
        val root = playerBounds
        if (pill != null && root != null) {
            val usesDock = miniPlayerArtwork != null
            val returningFromArtist = portalVisible && !presentingLibrary && (!overlayOpen || dragActive)
            // The three player actions are centered in the untransformed viewport.
            // Do not use a horizontally translated artwork position as their anchor.
            val fullWidth = if (usesDock && !wide) {
                navigationWidth.coerceAtMost((controlsViewport - horizontal * 2).coerceAtLeast(0.dp))
            } else with(density) { pill.width.toDp() }
            val fullWidthPx = with(density) { fullWidth.toPx() }
            val fullLeft = if (usesDock && !wide) {
                (root.width + contentInsets.getLeft(density, layoutDirection) -
                    contentInsets.getRight(density, layoutDirection) - fullWidthPx) / 2f
            } else pill.left - root.left
            val showFullNavigation by remember(usesDock) {
                derivedStateOf { !usesDock || shownProgress() < 0.97f }
            }
            if (showFullNavigation) {
                val fullActionsEnabled = !usesDock || (!portalVisible && openingDrag == null)
                val fullNavLight = if (presentingLibrary && portalVisible && !usesDock) libraryLightMode else lightMode
                ImmersiveOverlayActionPill(
                    modifier = Modifier.absoluteOffset {
                        IntOffset(fullLeft.roundToInt(), (pill.top - root.top).roundToInt())
                    }.size(fullWidth, 56.dp).graphicsLayer {
                        if (usesDock) {
                            val fade = if (returningFromArtist) 0.20f else 0.45f
                            alpha = (1f - shownProgress() / fade).coerceIn(0f, 1f)
                        }
                    },
                    showLibraryActions = !usesDock,
                    showBackground = usesDock || portalVisible,
                    actionsEnabled = fullActionsEnabled,
                    lightMode = fullNavLight,
                    lyricsEnabled = lyricsEnabled,
                    lyricsOpen = lyricsOpen,
                    queueOpen = queueOpen,
                    libraryOpen = libraryOpen,
                    discoveryOpen = discoveryOpen,
                    liquidGlassEnabled = liquidGlassEnabled,
                    hasSong = hasSong,
                    onLeadingPositioned = { coordinates ->
                        val bounds = coordinates.boundsInRoot()
                        if (!portalVisible && openingDrag == null && leadingButtonBounds != bounds) leadingButtonBounds = bounds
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
            if (miniPlayerArtwork != null && (portalVisible || previewingLibrary)) {
                CompositionLocalProvider(LocalDensity provides overlayDensity) {
                    val leftInset = contentInsets.getLeft(overlayDensity, layoutDirection)
                    val rightInset = contentInsets.getRight(overlayDensity, layoutDirection)
                    val bottomInsetPx = contentInsets.getBottom(overlayDensity)
                    val width = with(overlayDensity) {
                        ((root.width - leftInset - rightInset).toDp() - 48.dp).coerceIn(0.dp, 560.dp)
                    }
                    val finalLeft = ((root.width + leftInset - rightInset - with(overlayDensity) { width.toPx() }) / 2f)
                    val finalTop = root.height - bottomInsetPx -
                        with(overlayDensity) { (ImmersiveMiniDockHeight + 10.dp).toPx() }
                    val dockPosition = IntOffset(finalLeft.roundToInt(), finalTop.roundToInt())
                    val dockWidthPx = with(overlayDensity) { width.toPx() }
                    val dockHeightPx = with(overlayDensity) { ImmersiveMiniDockHeight.toPx() }
                    val motion = MiniPlayerMotion(
                        position = dockPosition,
                        startTranslation = Offset(
                            fullLeft + fullWidthPx / 2f - dockPosition.x - dockWidthPx / 2f,
                            pill.center.y - root.top - dockPosition.y - dockHeightPx / 2f
                        ),
                        startScaleX = (fullWidthPx / dockWidthPx.coerceAtLeast(1f)).coerceIn(0.35f, 1f)
                    )
                    val enabled by remember(overlayOpen) {
                        derivedStateOf { overlayOpen && shownProgress() >= 0.85f }
                    }
                    val dockMotionProgress: () -> Float = {
                        if (returningFromArtist) 1f else shownProgress().coerceIn(0f, 1f)
                    }
                    Box(
                        Modifier.absoluteOffset { dockPosition }
                            .size(width, ImmersiveMiniDockHeight)
                            .graphicsLayer {
                                val progress = shownProgress().coerceIn(0f, 1f)
                                // Only the compositor layer follows the finger. The mini player
                                // stays measured at screen density and its final dimensions.
                                val fadeStart = when {
                                    returningFromArtist -> 0.25f
                                    openingDrag == ArtworkDrag.Down -> 0.025f
                                    else -> 0.16f
                                }
                                alpha = ((progress - fadeStart) / (1f - fadeStart)).coerceIn(0f, 1f)
                                val geometry = dockMotionProgress()
                                translationX = motion.translationX(geometry)
                                translationY = motion.translationY(geometry)
                                scaleX = motion.scaleX(geometry)
                                scaleY = motion.scaleY(geometry)
                            }
                    ) {
                        MiniPlayerSurface(
                            visibleDockBackdrop, motion, dockMotionProgress, shownProgress,
                            Modifier.matchParentSize()
                        )
                        ImmersiveMiniPlayerControls(
                            title, artist, miniPlayerArtwork, hasSong, isPlaying,
                            Color.White, enabled, onHome, onPlayPause, onNext,
                            onLyrics = onLyrics.takeIf { lyricsEnabled },
                            onQueue = onOpenQueue?.let { openQueue ->
                                {
                                    onHome()
                                    openQueue()
                                }
                            },
                            playbackProgress = miniPlayerProgress,
                            modifier = Modifier.matchParentSize().graphicsLayer {
                                alpha = FastOutSlowInEasing.transform(
                                    ((shownProgress() -
                                        if (openingDrag == ArtworkDrag.Down) 0.14f else 0.28f) / 0.50f)
                                        .coerceIn(0f, 1f)
                                )
                            }
                        )
                    }
                }
            }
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

private fun miniPlayerNavigationActionCount(lyrics: Boolean, queue: Boolean, cast: Boolean): Int =
    1 + (if (lyrics) 1 else 0) + (if (queue) 1 else 0) + (if (cast) 1 else 0)

@Composable
private fun ImmersiveOverlayActionPill(
    modifier: Modifier,
    showLibraryActions: Boolean,
    showBackground: Boolean,
    actionsEnabled: Boolean,
    lightMode: Boolean,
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
    val ink = if (lightMode) Color(0xFF171A20) else Color.White
    BoxWithConstraints(modifier.clipToBounds()) {
        val actionWidth = if (showLibraryActions) 50.dp else {
            val count = miniPlayerNavigationActionCount(lyricsEnabled, onOpenQueue != null, castButton != null)
            50.dp.coerceAtMost(maxWidth / count)
        }
        if (showBackground) {
            val surface = if (showLibraryActions) {
                Modifier.matchParentSize().navigationGlassSurface(if (lightMode) 1f else 0f)
            } else {
                Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 3.dp)
                    .height(48.dp).immersiveGlassPill()
            }
            Box(surface)
        }
        Row(Modifier.fillMaxSize(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
            if (!showLibraryActions) {
                Box(Modifier.width(actionWidth).onGloballyPositioned(onLeadingPositioned)) {
                    ImmersiveAction(
                        lightMode, Lucide.House,
                        immersiveText("Beranda", "Home"),
                        onDiscovery, enabled = actionsEnabled, iconSize = 25.dp, touchSize = actionWidth,
                        iconTint = ink, liquidMotion = liquidGlassEnabled, saltIcon = true
                    )
                }
            }
            val showLeadingAction = if (onOpenQueue != null) lyricsEnabled else showLibraryActions
            if (showLeadingAction) {
                Box(Modifier.width(actionWidth).clipToBounds().then(
                    if (showLibraryActions) Modifier.onGloballyPositioned(onLeadingPositioned) else Modifier
                )) {
                    if (onOpenQueue != null) {
                        ImmersiveAction(
                            lightMode, Lucide.MessageSquareQuote,
                            if (lyricsOpen) immersiveText("Tutup lirik", "Close lyrics")
                            else immersiveText("Buka lirik", "Open lyrics"),
                            onLyrics, enabled = hasSong && actionsEnabled, active = lyricsOpen,
                            iconSize = 23.dp, touchSize = actionWidth, iconTint = ink,
                            liquidMotion = liquidGlassEnabled, saltIcon = true
                        )
                    } else {
                        ImmersiveAction(
                            lightMode,
                            if (discoveryOpen) SaltIcons.ArrowBack else NusaNavigationIcons.Discover,
                            if (discoveryOpen) immersiveText("Kembali ke pemutar", "Back to Now Playing")
                            else immersiveText("Jelajahi", "Discover"),
                            if (discoveryOpen) onHome else onDiscovery,
                            enabled = actionsEnabled, iconSize = if (discoveryOpen) 23.dp else 25.dp,
                            touchSize = actionWidth, iconTint = ink, liquidMotion = liquidGlassEnabled,
                            inactiveAlpha = 1f, saltIcon = true
                        )
                    }
                }
            }
            if (onOpenQueue != null) {
                ImmersiveAction(
                    lightMode, Lucide.ListMusic,
                    if (queueOpen) immersiveText("Tutup antrean lagu", "Close playback queue")
                    else immersiveText("Antrean lagu", "Playback queue"),
                    onOpenQueue, enabled = actionsEnabled, active = queueOpen, iconSize = 23.dp,
                    touchSize = actionWidth, iconTint = ink, liquidMotion = liquidGlassEnabled, saltIcon = true
                )
            } else if (lyricsEnabled) {
                ImmersiveAction(
                    lightMode, Lucide.MessageSquareText,
                    if (lyricsOpen) immersiveText("Tutup lirik", "Close lyrics")
                    else immersiveText("Buka lirik", "Open lyrics"),
                    onLyrics, enabled = hasSong && actionsEnabled, active = lyricsOpen, iconSize = 23.dp,
                    touchSize = actionWidth, iconTint = ink, liquidMotion = liquidGlassEnabled, saltIcon = true
                )
            }
            if (castButton != null) {
                Box(Modifier.size(actionWidth)) { castButton(Modifier.fillMaxSize(), ink) }
            }
            if (showLibraryActions) {
                Crossfade(libraryOpen, animationSpec = tween(95), label = "navigationLibraryHomeGlyph") { returning ->
                    ImmersiveAction(
                        lightMode,
                        if (returning) SaltIcons.ArrowBack else NusaNavigationIcons.Library,
                        if (returning) immersiveText("Kembali ke pemutar", "Back to Now Playing")
                        else immersiveText("Perpustakaan", "Library"),
                        if (returning) onHome else onLibrary,
                        enabled = returning == libraryOpen, iconSize = 23.dp, touchSize = actionWidth,
                        iconTint = ink, liquidMotion = liquidGlassEnabled, saltIcon = true
                    )
                }
                ImmersiveAction(
                    lightMode, Lucide.Settings,
                    immersiveText("Pengaturan", "Settings"), onSettings,
                    enabled = true, iconSize = 23.dp, touchSize = actionWidth,
                    iconTint = ink, liquidMotion = liquidGlassEnabled, saltIcon = true
                )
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
