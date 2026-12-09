package com.yohandeku32.nusamusic.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
internal fun ImmersiveNavigationReveal(
    modifier: Modifier,
    canHide: Boolean,
    interactive: Boolean,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    lightMode: Boolean,
    actions: @Composable (Boolean) -> Unit
) {
    if (!canHide) {
        Box(modifier) { actions(interactive) }
        return
    }

    var touchingControls by remember { mutableStateOf(false) }
    val timeout = LocalAccessibilityManager.current?.calculateRecommendedTimeoutMillis(
        4_000L, containsIcons = true, containsText = false, containsControls = true
    ) ?: 4_000L
    LaunchedEffect(expanded, interactive, touchingControls, timeout) {
        if (expanded && interactive && !touchingControls) {
            delay(timeout)
            onExpandedChange(false)
        }
    }

    Box(modifier.clipToBounds()) {
        AnimatedVisibility(
            visible = expanded,
            modifier = Modifier.fillMaxSize(),
            enter = slideInVertically(spring(dampingRatio = 0.68f, stiffness = 500f)) { it } +
                fadeIn(tween(150)),
            exit = slideOutVertically(tween(210)) { it } + fadeOut(tween(180))
        ) {
            // Observe touches without consuming them, including those handled by Cast.
            Box(Modifier.fillMaxSize().pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    touchingControls = true
                    try {
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                        } while (event.changes.any { it.pressed })
                    } finally {
                        touchingControls = false
                    }
                }
            }) {
                actions(interactive && expanded)
            }
        }

        AnimatedVisibility(
            visible = !expanded,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(tween(140, delayMillis = 100)),
            exit = fadeOut(tween(90))
        ) {
            IconButton(
                onClick = { onExpandedChange(true) },
                enabled = interactive && !expanded,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowUp,
                    contentDescription = if (Locale.getDefault().language == "id") {
                        "Tampilkan navigasi pemutar"
                    } else {
                        "Show player navigation"
                    },
                    tint = (if (lightMode) Color(0xFF171A20) else Color.White).copy(alpha = 0.76f),
                    modifier = Modifier.size(24.dp).offset(y = 3.dp)
                )
            }
        }
    }
}
