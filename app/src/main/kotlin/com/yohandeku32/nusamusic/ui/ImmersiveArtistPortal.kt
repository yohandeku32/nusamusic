package com.yohandeku32.nusamusic.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.abs

internal enum class OverlayDragAxis { Down, Left }

/**
 * Full-screen compositor-only Artist overlay. The upper-left corner stays
 * clear of duplicate profile icons; the bottom pill handles navigation.
 *
 * No blur, layout-frame animation, whole-page scaling, bounce or overlaid
 * artwork leaks. The profile always fills the viewport; the real four-action
 * pill is composed after this portal so it floats above the Artist content.
 */
@Composable
internal fun ImmersiveArtistPortal(
    open: Boolean,
    progress: () -> Float,
    source: Rect?,
    host: Rect?,
    topInsetPx: Float,
    onClose: () -> Unit,
    // Keep external callbacks non-suspending inside awaitEachGesture's
    // restricted gesture coroutine.
    onDragFraction: (Float) -> Unit = {},
    onDragAxisChanged: (OverlayDragAxis?) -> Unit = {},
    onReleaseVelocity: (Float) -> Unit = {},
    onSwipeCancelled: () -> Unit = {},
    canSwipeDown: () -> Boolean = { true },
    swipeFromHeaderOnly: Boolean = false,
    swipeLeftToClose: Boolean = false,
    openingFromRight: Boolean = false,
    activeDismissAxis: OverlayDragAxis? = null,
    profile: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    // Keep the portal anchored to the measured player without inserting
    // a redundant Artist icon into the top-left of the Hero section.
    if (source == null || host == null) return
    val density = LocalDensity.current
    val minSwipe = with(density) { 56.dp.toPx() }
    val flingMinSwipe = with(density) { 18.dp.toPx() }
    val horizontalThreshold = with(density) { 64.dp.toPx() }
    val horizontalFlingThreshold = with(density) { 20.dp.toPx() }
    val flingSpeed = with(density) { 480.dp.toPx() }
    val reverseSpeed = with(density) { 300.dp.toPx() }
    val maxHeaderY = topInsetPx + with(density) { 118.dp.toPx() }
    // Audio progress can recompose the player frequently. Keep the pointer
    // detector alive across callback changes so a slow gesture is never lost.
    val closeCallback by rememberUpdatedState(onClose)
    val swipeAllowed by rememberUpdatedState(canSwipeDown)
    val updateDrag by rememberUpdatedState(onDragFraction)
    val updateAxis by rememberUpdatedState(onDragAxisChanged)
    val updateVelocity by rememberUpdatedState(onReleaseVelocity)
    val restoreAfterDrag by rememberUpdatedState(onSwipeCancelled)
    // Horizontal carousels get first use of their drag events on the Main pass.
    // Track leftward drags continuously so the page follows the finger 1:1.
    val horizontalDismiss = if (swipeLeftToClose) Modifier.pointerInput(open, swipeLeftToClose) {
        awaitEachGesture {
            val down = awaitFirstDown(
                requireUnconsumed = false, pass = PointerEventPass.Main
            )
            if (!open) return@awaitEachGesture
            val touchSlop = viewConfiguration.touchSlop.coerceAtMost(8.dp.toPx())
            val velocityTracker = VelocityTracker().also { it.addPointerInputChange(down) }
            var deltaX = 0f
            var deltaY = 0f
            var dragCaptured = false
            var pointer = down.id
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val change = event.changes.firstOrNull { it.id == pointer }
                    ?: event.changes.firstOrNull { it.pressed }
                if (change == null) {
                    if (dragCaptured) {
                        updateVelocity(0f)
                        restoreAfterDrag()
                    }
                    break
                }
                velocityTracker.addPointerInputChange(change)
                if (!change.pressed) {
                    if (dragCaptured) {
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        val velocity = velocityTracker.calculateVelocity()
                        val fling = velocity.x <= -flingSpeed &&
                            abs(velocity.x) > abs(velocity.y) * 1.25f
                        val threshold = if (fling) horizontalFlingThreshold else horizontalThreshold
                        val releaseVelocity = (velocity.x / width).coerceIn(-4f, 4f)
                        updateVelocity(releaseVelocity)
                        if (velocity.x <= reverseSpeed &&
                            -deltaX >= threshold && -deltaX > abs(deltaY) * 1.2f
                        ) {
                            closeCallback()
                        } else {
                            restoreAfterDrag()
                        }
                    }
                    break
                }
                val diff = change.position - change.previousPosition
                deltaX += diff.x
                deltaY += diff.y
                if (!dragCaptured) {
                    if (change.isConsumed) break
                    if (abs(deltaX) > touchSlop || abs(deltaY) > touchSlop) {
                        if (deltaX >= -touchSlop || -deltaX <= abs(deltaY) * 1.25f) break
                        dragCaptured = true
                        updateAxis(OverlayDragAxis.Left)
                    }
                }
                if (dragCaptured) {
                    change.consume()
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    val fraction = (1f - (-deltaX - touchSlop).coerceAtLeast(0f) / width)
                        .coerceIn(0f, 1f)
                    updateDrag(fraction)
                }
                pointer = change.id
            }
        }
    } else Modifier
    Box(modifier.then(horizontalDismiss).pointerInput(open, swipeFromHeaderOnly, maxHeaderY) {
        awaitEachGesture {
            val down = awaitFirstDown(
                requireUnconsumed = false, pass = PointerEventPass.Initial
            )
            if (!open || (swipeFromHeaderOnly && down.position.y > maxHeaderY) ||
                !swipeAllowed()
            ) return@awaitEachGesture
            val touchSlop = viewConfiguration.touchSlop.coerceAtMost(8.dp.toPx())
            val velocityTracker = VelocityTracker().also { it.addPointerInputChange(down) }
            var deltaX = 0f
            var deltaY = 0f
            var dragCaptured = false
            var pointer = down.id
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == pointer }
                    ?: event.changes.firstOrNull { it.pressed }
                if (change == null) {
                    if (dragCaptured) {
                        updateVelocity(0f)
                        restoreAfterDrag()
                    }
                    break
                }
                velocityTracker.addPointerInputChange(change)
                if (!change.pressed) {
                    if (dragCaptured) {
                        val travel = (size.height * 0.72f).coerceAtLeast(1f)
                        val velocity = velocityTracker.calculateVelocity()
                        val fling = velocity.y >= flingSpeed &&
                            velocity.y > abs(velocity.x) * 1.25f
                        val threshold = if (fling) flingMinSwipe else minSwipe
                        val releaseVelocity = (-velocity.y / travel).coerceIn(-4f, 4f)
                        updateVelocity(releaseVelocity)
                        if (velocity.y >= -reverseSpeed &&
                            shouldDismissOverlaySwipe(deltaX, deltaY, threshold)
                        ) {
                            closeCallback()
                        } else {
                            // An incomplete or reversed gesture springs smoothly back.
                            restoreAfterDrag()
                        }
                    }
                    break
                }
                val diff = change.position - change.previousPosition
                deltaX += diff.x
                deltaY += diff.y
                if (!dragCaptured &&
                    (abs(deltaX) > touchSlop || abs(deltaY) > touchSlop)
                ) {
                    if (deltaY <= touchSlop || deltaY <= abs(deltaX) * 1.25f) break
                    dragCaptured = true
                    updateAxis(OverlayDragAxis.Down)
                }
                if (dragCaptured) {
                    change.consume()
                    val fraction = overlayDragRevealFraction(
                        deltaY - touchSlop, size.height.toFloat()
                    )
                    updateDrag(fraction)
                }
                pointer = change.id
            }
        }
    }) {
        // Full-screen profile from the very TOP to the very BOTTOM.
        // Only the presentation transform moves; final measured size is
        // always the full viewport and follows the active swipe axis 1:1.
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer {
                    val p = progress().coerceIn(0f, 1f)
                    val remaining = 1f - p
                    when {
                        activeDismissAxis == OverlayDragAxis.Left -> {
                            translationX = -remaining * size.width
                            translationY = 0f
                            alpha = 1f
                            shape = RoundedCornerShape(24.dp * remaining)
                            clip = remaining > 0.001f
                        }
                        activeDismissAxis == OverlayDragAxis.Down -> {
                            translationX = 0f
                            translationY = remaining * size.height * 0.72f
                            alpha = 1f - remaining * remaining * 0.25f
                            shape = RoundedCornerShape(
                                topStart = 24.dp * remaining,
                                topEnd = 24.dp * remaining
                            )
                            clip = remaining > 0.001f
                        }
                        openingFromRight -> {
                            translationX = -remaining * size.width * 0.35f
                            translationY = 0f
                            alpha = ((p - 0.04f) / 0.94f).coerceIn(0f, 1f)
                            clip = false
                        }
                        else -> {
                            translationX = 0f
                            translationY = remaining * 14.dp.toPx()
                            alpha = ((p - 0.04f) / 0.94f).coerceIn(0f, 1f)
                            clip = false
                        }
                    }
                }
        ) {
            profile()
        }

        // No duplicate profile bubble in the Artist header. Navigation
        // remains in the bottom pill and swipe-to-close stays available.
    }
}

// Use actual placement coordinates rather than graphics translation:
// tap targets track the pill precisely when it shifts to center.
internal fun artistPillLeftPx(
    artistLeftPx: Float, circlePx: Float, gapPx: Float, progress: Float
): Float {
    val shift = (circlePx + gapPx) * 0.5f * progress.coerceIn(0f, 1f)
    return artistLeftPx + circlePx + gapPx - shift
}

/** Fraction of the open panel remaining while the finger drags down.
 * A 72% screen travel reveals the underlying player completely, while the
 * first frames remain smooth and reversible without a sudden jump. */
internal fun overlayDragRevealFraction(
    distancePx: Float, heightPx: Float
): Float {
    if (!distancePx.isFinite() || !heightPx.isFinite() || heightPx <= 0f) return 1f
    return (1f - distancePx.coerceAtLeast(0f) / (heightPx * 0.72f))
        .coerceIn(0f, 1f)
}

/** Directional, thresholded release avoids interpreting a small list scroll
 * or horizontal finger wobble as a request to close the profile. */
internal fun shouldDismissOverlaySwipe(
    deltaX: Float, deltaY: Float, thresholdPx: Float
): Boolean = deltaY.isFinite() && deltaX.isFinite() &&
    deltaY >= thresholdPx && deltaY > kotlin.math.abs(deltaX) * 1.35f

/** Keep the separate circular Artist button and Library action pill one
 * constant 10dp apart while Home increases the width symmetrically. */
internal fun libraryArtistCircleLeftPx(
    artistStartPx: Float, pillExtraWidthPx: Float
): Float = artistStartPx - pillExtraWidthPx.coerceAtLeast(0f) * 0.5f

internal fun libraryActionPillLeftPx(
    artistStartPx: Float,
    circleWidthPx: Float,
    gapPx: Float,
    pillExtraWidthPx: Float
): Float = libraryArtistCircleLeftPx(artistStartPx, pillExtraWidthPx) +
    circleWidthPx + gapPx

/** Library's independent Artist circle and the pill must share identical
 * fade progress, including finger-driven partial dismissal. */
internal fun libraryArtistCircleOpacity(openProgress: Float): Float =
    if (openProgress.isFinite()) openProgress.coerceIn(0f, 1f) else 0f
