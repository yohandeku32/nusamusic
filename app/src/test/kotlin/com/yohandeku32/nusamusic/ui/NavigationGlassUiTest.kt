package com.yohandeku32.nusamusic.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ContextThemeWrapper
import androidx.activity.ComponentActivity
import androidx.mediarouter.app.MediaRouteButton
import com.yohandeku32.nusamusic.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NavigationGlassUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val background = mutableStateOf(Color(0xFF832E36))
    private val reference = mutableStateOf(false)
    private val enabled = mutableStateOf(true)
    private val library = mutableStateOf(false)
    private val discovery = mutableStateOf(false)
    private val previousLocale = Locale.getDefault()
    private var settings = 0
    private var lyrics = 0
    private var discoveries = 0
    private var miniPlaybackTaps = 0
    private var miniNextTaps = 0
    private var queueTaps = 0

    @Before fun english() { Locale.setDefault(Locale.ENGLISH) }
    @After fun restore() { Locale.setDefault(previousLocale) }

    private fun surface(light: Boolean = false) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                Box(Modifier.size(240.dp, 80.dp).background(background.value).testTag("navigation-preview")) {
                    val radius = if (reference.value) 7.dp else 100.dp
                    Box(Modifier.padding(12.dp).fillMaxSize().immersiveGlassPill(radius, light))
                }
            }
        }
        settle()
    }

    private fun player(
        light: Boolean = false,
        width: Int = 411,
        height: Int = 800,
        fontScale: Float = 1f,
        hasSong: Boolean = true,
        miniPlayer: Boolean = false,
        playbackQueue: Boolean = false,
        cast: Boolean = false
    ) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                MaterialTheme(colorScheme = if (light) lightColorScheme() else darkColorScheme()) {
                    ImmersiveArtworkPlayer(
                        title = "Aruna", artist = "Hi-Res navigation preview", composerNames = "",
                        titleFontFamily = FontFamily.Serif, titleFontSize = 34f,
                        hasSong = hasSong, isPlaying = false, lightMode = light, isFavorite = false,
                        shuffleEnabled = false, repeatMode = 0, lyricsOpen = false, lyricsEnabled = true,
                        onPlayPause = { miniPlaybackTaps++ }, onPrevious = {}, onNext = { miniNextTaps++ },
                        onShuffle = {}, onRepeat = {}, onFavorite = {},
                        miniPlayerArtwork = if (miniPlayer) ({ artworkModifier ->
                            Box(artworkModifier.background(Color.DarkGray))
                        }) else null,
                        onOpenQueue = if (playbackQueue) ({ queueTaps++ }) else null,
                        castButton = if (cast) ({ modifier, _ -> Box(modifier.testTag("cast-preview")) }) else null,
                        onLyrics = { lyrics++ }, onDiscovery = {
                            discoveries++
                            if (miniPlayer) discovery.value = true
                        }, onLibrary = { library.value = true },
                        onSwipeRight = { discovery.value = true },
                        onHome = { library.value = false }, onLibraryClose = { library.value = false },
                        libraryOpen = library.value, libraryLightMode = light,
                        discoveryOpen = discovery.value,
                        onDiscoveryClose = { discovery.value = false },
                        discoveryContent = { Box(Modifier.fillMaxSize().background(Color.Black).testTag("discovery-page")) },
                        glassArtworkColor = background.value, liquidGlassEnabled = enabled.value,
                        libraryContent = { _, _ ->
                            Box(Modifier.fillMaxSize().background(if (light) Color.White else Color.Black)
                                .testTag("library-during-swipe"))
                        },
                        onShare = {}, onSettings = { settings++ },
                        artwork = { modifier, _, _ -> Box(modifier.background(background.value)) },
                        progress = {}, quality = {
                            Box(Modifier.immersiveGlassPill(7.dp, light).padding(horizontal = 9.dp, vertical = 4.dp)) {
                                Text("Hi-Res", color = if (light) Color(0xFF171A20) else Color.White,
                                    fontSize = 11.sp, lineHeight = 13.sp)
                            }
                        },
                        modifier = Modifier.size(width.dp, height.dp).testTag("navigation-preview")
                    )
                }
            }
        }
        settle()
    }

    private fun settle() {
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(800)
        compose.waitForIdle()
    }

    private fun image(name: String? = null): Bitmap {
        compose.waitForIdle()
        val bounds = compose.onNodeWithTag("navigation-preview").getUnclippedBoundsInRoot()
        lateinit var bitmap: Bitmap
        compose.runOnIdle {
            bitmap = Bitmap.createBitmap((bounds.right - bounds.left).value.roundToInt(),
                (bounds.bottom - bounds.top).value.roundToInt(), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.translate(-bounds.left.value, -bounds.top.value)
            compose.activity.findViewById<View>(android.R.id.content).draw(canvas)
            if (name != null) {
                val folder = File("build/reports/navigation-glass-preview").apply { mkdirs() }
                File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        return bitmap
    }

    private fun pixels(bitmap: Bitmap) = IntArray(bitmap.width * bitmap.height).also {
        bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    }

    private fun materialPixels(bitmap: Bitmap) = IntArray(120 * 32).also {
        bitmap.getPixels(it, 0, 120, 60, 24, 120, 32)
    }

    private fun matchesHiRes(light: Boolean) {
        surface(light)
        val navigation = image(if (light) "hires-light-navigation" else "hires-dark-navigation")
        compose.runOnIdle { reference.value = true }
        settle()
        val badge = image(if (light) "hires-light-reference" else "hires-dark-reference")
        assertArrayEquals("The shared material must match outside the different corner radii",
            materialPixels(badge), materialPixels(navigation))
    }

    @Test fun darkHiResMaterialIsIndependentOfCornerRadius() = matchesHiRes(false)
    @Test fun lightHiResMaterialIsIndependentOfCornerRadius() = matchesHiRes(true)

    @Test fun artworkChangesShowThroughWithoutAnExtraColourTween() {
        surface()
        compose.runOnIdle { background.value = Color(0xFF235DC2) }
        repeat(3) { compose.mainClock.advanceTimeByFrame(); compose.waitForIdle() }
        val immediate = image("hires-artwork-blue")
        val colour = Color(immediate.getPixel(120, 40))
        assertTrue(colour.blue - colour.red > 0.35f)
        settle()
        assertArrayEquals(pixels(immediate), pixels(image()))
        compose.runOnIdle { background.value = Color(0xFFB82732) }
        settle()
        image("hires-artwork-red").recycle()
    }

    @Test fun lightMaterialSupportsDarkInk() {
        background.value = Color.White
        surface(light = true)
        val plate = Color(image("hires-white-artwork").getPixel(120, 40))
        val ink = Color(0xFF171A20)
        assertTrue((plate.luminance() + 0.05f) / (ink.luminance() + 0.05f) >= 4.5f)
    }

    @Test fun nativePlayerKeepsActionsAndLibraryReturn() {
        player()
        val bitmap = image("hires-player-dark")
        val discover = compose.onNodeWithContentDescription("Discover").getUnclippedBoundsInRoot()
        val lyricsButton = compose.onNodeWithContentDescription("Open lyrics").getUnclippedBoundsInRoot()
        val gapX = ((discover.right.value + lyricsButton.left.value) / 2).roundToInt()
        val centerY = ((discover.top.value + discover.bottom.value) / 2).roundToInt()
        val platePixel = bitmap.getPixel(gapX, centerY - 17)
        assertEquals("Full player navigation is icon-only", background.value.toArgb(), platePixel)
        for (x in gapX - 2..gapX + 2) {
            assertEquals("The space between icons has no separator", platePixel, bitmap.getPixel(x, centerY))
        }
        bitmap.recycle()
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithContentDescription("Open lyrics").performClick()
        compose.onNodeWithContentDescription("Discover").performClick()
        assertEquals(1, settings)
        assertEquals(1, lyrics)
        assertEquals(1, discoveries)
        compose.onNodeWithContentDescription("Library").performClick()
        settle()
        compose.onNodeWithContentDescription("Back to Now Playing").performClick()
        settle()
        compose.onNodeWithContentDescription("Library").assertIsDisplayed()
    }

    @Test fun castButtonCanBeCreatedWithTheApplicationTheme() {
        compose.runOnUiThread {
            val context = ContextThemeWrapper(compose.activity, R.style.Theme_NusaMusic)
            assertNotNull(MediaRouteButton(context))
        }
    }

    @Test fun homeIsInTheCenteredPlayerPillAndOpensDiscovery() {
        player(miniPlayer = true, playbackQueue = true, cast = true)
        val home = compose.onNodeWithContentDescription("Home").assertIsDisplayed()
        val homeBounds = home.getUnclippedBoundsInRoot()
        val lyricsBounds = compose.onNodeWithContentDescription("Open lyrics").getUnclippedBoundsInRoot()
        val queueBounds = compose.onNodeWithContentDescription("Playback queue").getUnclippedBoundsInRoot()
        val castBounds = compose.onNodeWithTag("cast-preview").getUnclippedBoundsInRoot()
        val playerBounds = compose.onNodeWithTag("navigation-preview").getUnclippedBoundsInRoot()
        assertTrue(homeBounds.right < lyricsBounds.left)
        assertTrue(lyricsBounds.right < queueBounds.left)
        assertTrue(queueBounds.right < castBounds.left)
        assertEquals(
            ((playerBounds.left + playerBounds.right) / 2f).value,
            ((homeBounds.left + castBounds.right) / 2f).value,
            2f
        )
        compose.runOnIdle { discovery.value = true }
        settle()
        compose.onNodeWithTag("discovery-page").assertIsDisplayed()
        compose.runOnIdle { discovery.value = false }
        settle()
        home.performTouchInput { click() }
        settle()
        compose.onNodeWithTag("discovery-page").assertIsDisplayed()
        compose.onNodeWithTag("library-during-swipe").assertDoesNotExist()
        compose.onNodeWithContentDescription("Home").assertDoesNotExist()
    }

    @Test fun discoveryUsesTheSameFullWidthMiniPlayerAsLibrary() {
        player(miniPlayer = true)
        compose.runOnIdle { discovery.value = true }
        settle()
        val discoveryDock = compose.onNodeWithContentDescription("Expand player")
            .assertIsDisplayed().getUnclippedBoundsInRoot()
        compose.onNodeWithContentDescription("Library").assertDoesNotExist()
        compose.onNodeWithContentDescription("Settings").assertDoesNotExist()
        compose.onNodeWithContentDescription("Next").assertIsDisplayed().performClick()
        assertEquals(1, miniNextTaps)
        compose.runOnIdle {
            discovery.value = false
            library.value = true
        }
        settle()
        val libraryDock = compose.onNodeWithContentDescription("Expand player")
            .assertIsDisplayed().getUnclippedBoundsInRoot()
        assertEquals(libraryDock, discoveryDock)
    }

    @Test fun downwardSwipeOpensLibraryWithMiniPlayerAndKeepsPlaybackControls() {
        player(miniPlayer = true, playbackQueue = true)
        val lyricsButton = compose.onNodeWithContentDescription("Open lyrics").assertIsDisplayed()
        val queueButton = compose.onNodeWithContentDescription("Playback queue").assertIsDisplayed()
        assertTrue(lyricsButton.getUnclippedBoundsInRoot().right < queueButton.getUnclippedBoundsInRoot().left)
        queueButton.performClick()
        assertEquals(1, queueTaps)
        compose.onNodeWithContentDescription("Discover").assertDoesNotExist()
        compose.onNodeWithContentDescription("Library").assertDoesNotExist()
        compose.onNodeWithContentDescription("Settings").assertDoesNotExist()
        compose.onNodeWithTag("navigation-preview").performTouchInput {
            swipeDown(startY = 102f, endY = 325f)
        }
        settle()
        compose.onNodeWithContentDescription("Library").assertDoesNotExist()
        compose.onNodeWithContentDescription("Settings").assertDoesNotExist()
        compose.onNodeWithContentDescription("Open lyrics").assertDoesNotExist()
        compose.onNodeWithContentDescription("Lyrics").assertIsDisplayed()
        compose.onNodeWithContentDescription("Playback queue").assertIsDisplayed()
        compose.onNodeWithContentDescription("Discover").assertDoesNotExist()
        compose.onNodeWithContentDescription("Expand player").assertIsDisplayed()
        compose.onAllNodesWithContentDescription("Play").onLast().performClick()
        compose.onAllNodesWithContentDescription("Next").onLast().performClick()
        compose.onNodeWithContentDescription("Search").assertDoesNotExist()
        assertEquals(1, miniPlaybackTaps)
        assertEquals(1, miniNextTaps)
        image("immersive-mini-player").recycle()
        compose.onNodeWithContentDescription("Expand player").performClick()
        settle()
        compose.onNodeWithContentDescription("Expand player").assertDoesNotExist()
    }

    @Test fun horizontalSwipesFromArtworkKeepTheirSeparateDestinations() {
        player(miniPlayer = true)
        val player = compose.onNodeWithTag("navigation-preview")
        player.performTouchInput {
            swipe(Offset(width * 0.8f, 150f), Offset(width * 0.2f, 150f), durationMillis = 350)
        }
        settle()
        compose.onNodeWithTag("library-during-swipe").assertIsDisplayed()
        compose.onNodeWithContentDescription("Expand player").performClick()
        settle()

        player.performTouchInput {
            swipe(Offset(width * 0.2f, 150f), Offset(width * 0.8f, 150f), durationMillis = 350)
        }
        settle()
        compose.runOnIdle { assertTrue(discovery.value) }
        compose.onNodeWithTag("library-during-swipe").assertDoesNotExist()
        compose.onNodeWithContentDescription("Expand player").assertIsDisplayed()
    }

    @Test fun returningFromArtistKeepsPlayerActionsAtTheirOriginalHorizontalPosition() {
        player(miniPlayer = true, playbackQueue = true)
        val lyrics = compose.onNodeWithContentDescription("Open lyrics")
        val initialLeft = lyrics.getUnclippedBoundsInRoot().left.value
        val player = compose.onNodeWithTag("navigation-preview")
        player.performTouchInput {
            swipe(Offset(width * 0.2f, 150f), Offset(width * 0.8f, 150f), durationMillis = 350)
        }
        settle()
        player.performTouchInput {
            swipe(Offset(width * 0.8f, 150f), Offset(width * 0.2f, 150f), durationMillis = 350)
        }
        compose.mainClock.advanceTimeBy(160)
        compose.waitForIdle()
        assertEquals(initialLeft, lyrics.getUnclippedBoundsInRoot().left.value, 1f)
        settle()
        assertEquals(initialLeft, lyrics.getUnclippedBoundsInRoot().left.value, 1f)
    }

    @Test fun dockBlurRampsInBeforeTheGestureSettles() {
        assertEquals(0f, miniPlayerBlurFraction(0f), 0f)
        assertTrue(miniPlayerBlurFraction(0.35f) in 0.01f..0.49f)
        assertEquals(0.5f, miniPlayerBlurFraction(0.5f), 0.001f)
        assertTrue(miniPlayerBlurFraction(0.65f) in 0.51f..0.99f)
        assertEquals(1f, miniPlayerBlurFraction(1f), 0.001f)
    }

    @Test fun aShortSlowDownwardSwipeOpensTheMiniPlayer() {
        player(miniPlayer = true, playbackQueue = true)
        compose.onNodeWithTag("navigation-preview").performTouchInput {
            swipe(Offset(centerX, 102f), Offset(centerX, 142f), durationMillis = 300)
        }
        settle()
        compose.onNodeWithTag("library-during-swipe").assertIsDisplayed()
        compose.onNodeWithContentDescription("Expand player").assertIsDisplayed()
    }

    @Test fun fullPlayerShrinksWithTheFingerAndRestoresAfterReversingTheSwipe() {
        player(miniPlayer = true)
        val original = image()
        assertEquals(original.getPixel(3, 300), original.getPixel(original.width / 2, 300))
        val player = compose.onNodeWithTag("navigation-preview")
        player.performTouchInput {
            down(Offset(centerX, 102f))
            for (y in listOf(128f, 152f, 180f, 208f, 235f)) {
                moveTo(Offset(centerX, y))
            }
        }
        compose.mainClock.advanceTimeBy(100)
        compose.waitForIdle()
        compose.onNodeWithTag("library-during-swipe").assertIsDisplayed()
        val duringDrag = image()
        val edge = Color(duringDrag.getPixel(3, 300))
        val center = Color(duringDrag.getPixel(duringDrag.width / 2, 300))
        assertTrue("Dragging exposes the background beside the artwork", center.red > edge.red + 0.05f)
        duringDrag.recycle()

        player.performTouchInput {
            moveTo(Offset(centerX, 130f))
            up()
        }
        settle()
        val restored = image()
        assertArrayEquals(pixels(original), pixels(restored))
        original.recycle()
        restored.recycle()
        compose.onNodeWithContentDescription("Open lyrics").assertIsDisplayed()
    }

    @Test fun rightSwipeMovesPlayerWithFingerAndCancelsOnReverse() {
        player(miniPlayer = true)
        val original = image()
        val target = compose.onNodeWithTag("navigation-preview")
        target.performTouchInput {
            down(Offset(width * 0.15f, 150f))
            for (x in listOf(0.25f, 0.38f, 0.50f, 0.62f)) {
                moveTo(Offset(width * x, 150f))
            }
        }
        compose.mainClock.advanceTimeBy(60)
        compose.waitForIdle()
        val originalEdge = original.getPixel(4, 150)
        val duringDrag = image()
        // Left edge exposed behind the player as it slides right with the finger
        val leftEdge = duringDrag.getPixel(4, 150)
        val rightSide = duringDrag.getPixel(duringDrag.width - 10, 150)
        assertNotEquals("Right swipe should shift player right exposing left edge", originalEdge, leftEdge)
        assertNotEquals("Left edge and right player region should differ mid-drag", leftEdge, rightSide)
        duringDrag.recycle()
        compose.runOnIdle { assertFalse(discovery.value) }

        target.performTouchInput {
            moveTo(Offset(width * 0.20f, 150f))
            up()
        }
        settle()
        val restored = image()
        assertArrayEquals(pixels(original), pixels(restored))
        original.recycle()
        restored.recycle()
        compose.runOnIdle { assertFalse(discovery.value) }
    }

    @Test fun leftSwipeMovesPlayerHorizontallyAndCancelsOnReverse() {
        player(miniPlayer = true)
        val original = image()
        val target = compose.onNodeWithTag("navigation-preview")
        target.performTouchInput {
            down(Offset(width * 0.85f, 150f))
            for (x in listOf(0.75f, 0.62f, 0.50f, 0.38f)) {
                moveTo(Offset(width * x, 150f))
            }
        }
        compose.mainClock.advanceTimeBy(60)
        compose.waitForIdle()
        val duringDrag = image()
        val leftSide = Color(duringDrag.getPixel(10, 150))
        val rightEdge = Color(duringDrag.getPixel(duringDrag.width - 4, 150))
        assertTrue("Left swipe should shift player left exposing library on right", leftSide.red > rightEdge.red + 0.2f)
        duringDrag.recycle()
        compose.runOnIdle { assertFalse(library.value) }

        target.performTouchInput {
            moveTo(Offset(width * 0.82f, 150f))
            up()
        }
        settle()
        val restored = image()
        assertArrayEquals(pixels(original), pixels(restored))
        original.recycle()
        restored.recycle()
        compose.runOnIdle { assertFalse(library.value) }
    }

    @Test fun discoveryLeftAndDownSwipesTrackFingerWithoutEarlyCutoff() {
        player(miniPlayer = true)
        compose.runOnIdle { discovery.value = true }
        settle()
        val target = compose.onNodeWithTag("navigation-preview")
        val openFrame = image()

        // Drag Discovery LEFT past old threshold, keep finger down: must NOT close yet
        target.performTouchInput {
            down(Offset(width * 0.85f, 200f))
            for (x in listOf(0.72f, 0.60f, 0.48f)) {
                moveTo(Offset(width * x, 200f))
            }
        }
        compose.mainClock.advanceTimeBy(60)
        compose.waitForIdle()
        compose.runOnIdle { assertTrue("Discovery must remain open while finger is down", discovery.value) }
        val midLeftDrag = image()
        val rightRevealed = Color(midLeftDrag.getPixel(midLeftDrag.width - 10, 200))
        assertTrue("Dragging Discovery left should reveal player behind on right", rightRevealed.red > 0.1f)
        midLeftDrag.recycle()

        // Drag back right and release: must stay open
        target.performTouchInput {
            moveTo(Offset(width * 0.84f, 200f))
            up()
        }
        settle()
        compose.runOnIdle { assertTrue(discovery.value) }

        // Drag Discovery DOWN well past 64dp while holding finger down: must NOT cut off early
        target.performTouchInput {
            down(Offset(centerX, 120f))
            for (y in listOf(160f, 210f, 260f, 320f)) {
                moveTo(Offset(centerX, y))
            }
        }
        compose.mainClock.advanceTimeBy(60)
        compose.waitForIdle()
        compose.runOnIdle { assertTrue("Downward drag must not cut off while finger is pressed", discovery.value) }
        val midDownDrag = image()
        val topRevealed = Color(midDownDrag.getPixel(midDownDrag.width / 2, 120))
        assertTrue("Dragging Discovery down should reveal player behind at top", topRevealed.red > 0.1f)
        midDownDrag.recycle()

        // Reverse back up and release: stays open
        target.performTouchInput {
            moveTo(Offset(centerX, 130f))
            up()
        }
        settle()
        compose.runOnIdle { assertTrue(discovery.value) }
        openFrame.recycle()
    }

    @Test fun miniPlayerSurfaceKeepsADarkTintOnDarkPages() {
        player(miniPlayer = true)
        compose.runOnIdle { discovery.value = true }
        settle()
        val bounds = compose.onNodeWithContentDescription("Expand player").getUnclippedBoundsInRoot()
        val bitmap = image("mini-player-dark-pill")
        val centerX = ((bounds.left.value + bounds.right.value) / 2).roundToInt()
        val sample = Color(bitmap.getPixel(centerX, bounds.bottom.value.roundToInt() - 4))
        assertTrue(sample.red in 0.04f..0.25f && sample.green in 0.04f..0.25f && sample.blue in 0.04f..0.25f)
        bitmap.recycle()
    }

    @Test fun legacyGlassPreferenceCannotReintroduceTheOpaqueLayer() {
        background.value = Color.Black
        player(hasSong = false)
        val before = pixels(image("hires-player-empty"))
        compose.runOnIdle { enabled.value = false }
        settle()
        assertArrayEquals(before, pixels(image()))
    }

    @Test fun narrowLightPlayerWithLargeTextKeepsNavigationReachable() {
        background.value = Color(0xFFF8F9FB)
        player(light = true, width = 320, height = 568, fontScale = 1.5f)
        compose.onNodeWithTag("navigation-preview").performTouchInput { swipeUp() }
        settle()
        compose.onNodeWithContentDescription("Library").assertIsDisplayed()
        image("hires-player-light-large-text").recycle()
        compose.onNodeWithContentDescription("Settings").performClick()
        assertEquals(1, settings)
    }
}
