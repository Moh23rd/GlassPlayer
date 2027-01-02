package app.phonokeep.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.phonokeep.player.data.Track
import app.phonokeep.player.player.PlayerController
import app.phonokeep.player.settings.AppSettings
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType
import app.phonokeep.player.ui.theme.sized
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** Share of a value between [a] and [b] at [t], unclamped. */
private fun mix(a: Float, b: Float, t: Float): Float = a + (b - a) * t

/** Smooth step between [edge0] and [edge1]. */
private fun smooth(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** One small, pre-shrunk bitmap of the cover used as the backdrop wash instead of a live blur. */
private fun washOf(art: ImageBitmap): ImageBitmap? = runCatching {
    val source = art.asAndroidBitmap()
    val side = 40
    android.graphics.Bitmap.createScaledBitmap(source, side, side, true).asImageBitmap()
}.getOrNull()

/** Where the moving player card sits on the screen at this moment, in px. */
private class CardSpec(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val topCorner: Float,
    val bottomCorner: Float,
    val elevation: Float,
)

/**
 * The player card grows out of the mini player pill: every edge moves on one straight
 * line from the pill's outline (progress 0) to the full screen (progress 1), the corners
 * round from the pill's half height to square, and the shadow fades out on the way.
 * Only read this inside draw or layout blocks, never while composing.
 */
private fun cardSpec(morph: PlayerMorph, density: Density, w: Float, h: Float): CardSpec {
    val p = morph.progress.coerceIn(0f, 1f)
    val mini = morph.miniBounds
    val hasMini = mini.width > 0f && mini.height > 0f
    val fallbackInset = with(density) { 12.dp.toPx() }
    val miniLeft = if (hasMini) mini.left else fallbackInset
    val miniBottom = if (hasMini) mini.bottom else h - with(density) { 150.dp.toPx() }
    val miniTop = if (hasMini) mini.top else miniBottom - with(density) { 62.dp.toPx() }
    val pill = if (hasMini) mini.height * 0.5f else with(density) { 31.dp.toPx() }
    val left = miniLeft * (1f - p)
    val top = miniTop * (1f - p)
    val bottom = mix(miniBottom, h, p)
    val corner = pill * (1f - p)
    val elevation = with(density) { 24.dp.toPx() } * (1f - p)
    return CardSpec(left, top, (w - left * 2f).coerceAtLeast(1f), (bottom - top).coerceAtLeast(1f), corner, corner, elevation)
}

/** How long the Lyrics | Queue pill takes to split apart or join back together. */
private const val PAGE_SPLIT_MS = 180

/** The page growing out of its pill half to the full page, slightly soft at the end. */
private val PageOpenSpring = spring<Float>(dampingRatio = 0.92f, stiffness = 230f, visibilityThreshold = 0.001f)

/** The page shrinking back into its pill half. */
private val PageCloseSpring = spring<Float>(dampingRatio = 0.98f, stiffness = 260f, visibilityThreshold = 0.001f)

/** Where a growing page sits on the screen at this moment, in px. */
private class PageBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val corner: Float,
    val elevation: Float,
)

/**
 * The goal page grows out of its pill half: every edge moves on one straight line from the
 * half's rect (progress 0) to the full page (progress 1), the corners round from 24 dp to
 * square, and the page's shadow fades out on the way. Only read this inside draw or
 * layout blocks, never while composing.
 */
private fun pageBounds(progress: Float, from: Rect, density: Density, w: Float, h: Float): PageBounds {
    val p = progress.coerceIn(0f, 1f)
    val start = if (from.width > 0f && from.height > 0f) from else Rect(w, h, w, h)
    val left = mix(start.left, 0f, p)
    val top = mix(start.top, 0f, p)
    val right = mix(start.right, w, p)
    val bottom = mix(start.bottom, h, p)
    val corner = with(density) { 24.dp.toPx() } * (1f - p)
    val elevation = with(density) { 18.dp.toPx() } * (1f - p)
    return PageBounds(left, top, right, bottom, corner, elevation)
}

/**
 * Share of the rise still left for the row at [index] while a page grows: the first rows
 * start lower and later rows need less travel, so the rows catch up with a small stagger.
 */
private fun pageRowFraction(progress: Float, index: Int): Float {
    val v = progress.coerceIn(0f, 1f)
    val delay = (index * 0.035f).coerceAtMost(0.25f)
    val t = ((v - delay) / 0.70f).coerceIn(0f, 1f)
    val eased = t * t * (3f - 2f * t)
    val decay = (1f - index * 0.07f).coerceAtLeast(0.35f)
    return (1f - eased) * decay
}

/**
 * Full-screen Now Playing layer with the motion of one continuous surface.
 *
 * The mini player grows into the full player on one progress value: the card's outline
 * moves from the pill's own rect to the full screen, the pill's row stays in place and
 * fades, the artwork docks from the pill's cover into the player cover, and the player
 * page fades and rises inside the growing card. The card carries its artwork-coloured
 * backdrop from the very first frame, so the card and the mini player feel like one
 * surface. Closing runs the same motion back to the pill, from a drag or from a tap.
 *
 * In portrait the Lyrics and Queue pages grow out of their own half of the Lyrics | Queue
 * pill: the page's outline grows from that half to the full screen with rounded corners
 * and a soft shadow, and its rows rise with a small stagger. While a page is open the
 * other half lingers at the bottom right as a small pill: tap it to switch pages in one
 * motion, the open page shrinking back into that half while the other grows out of it.
 * A drag down on a page's top band pulls it toward its half; past the close point, or
 * with Back, it shrinks into its half and the pill joins again, while the player under
 * the shrinking page takes touches at once. The shared cover flies
 * between the player cover and the lyrics header cover while Lyrics opens from or closes
 * to the player. Wide layout opens both pages in the side pane, with no page motion.
 */
@Composable
fun NowPlayingOverlay(controller: CodaController, morph: PlayerMorph, modifier: Modifier = Modifier) {
    val track = controller.player.currentTrack
    var mode by remember { mutableStateOf(NowPlayingResume.mode) }
    SideEffect { NowPlayingResume.mode = mode }
    if (track == null) {
        LaunchedEffect(Unit) {
            delay(3000)
            if (controller.player.currentTrack == null) controller.showNowPlaying = false
        }
        return
    }
    val hapticView = LocalView.current
    val backdropArt = rememberTrackArt(track, 256)
    val coverArt = rememberTrackArt(track, 800)
    // The wash is a tiny copy of the cover stretched over the screen; no live blur runs
    // while the card moves or a song changes.
    val wash = remember(backdropArt) { backdropArt?.let { washOf(it) } }
    val loadedPalette = rememberPalette(track)
    val artPalette = remember(backdropArt) {
        backdropArt?.let { runCatching { paletteFromBitmap(it.asAndroidBitmap()) }.getOrNull() }
    }
    val placeholder = remember(track.album, track.title) { placeholderPalette(track.album.ifBlank { track.title }) }
    val palette = loadedPalette ?: artPalette ?: placeholder
    val blurred = mode != NowPlayingMode.Lyrics || AppSettings.lyricsDisplayState.backdropBlur
    // Two finger-driven values: how far the Lyrics page and the Queue page have grown out
    // of their own half of the Lyrics | Queue pill (0 = in the pill, 1 = full page).
    val lyricsMorph = rememberDragMotion()
    val queueFade = rememberDragMotion()
    var pageH by remember { mutableIntStateOf(0) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val statusPx = with(density) { statusBarHeight().toPx() }
    val widePx = with(density) { 720.dp.toPx() }
    val wide by remember(statusPx, widePx) {
        derivedStateOf {
            val w = rootSize.width.toFloat()
            val h = (rootSize.height - statusPx).coerceAtLeast(1f)
            w > 0f && (w > h * 1.05f || w >= widePx)
        }
    }
    val flingAt = with(density) { 700.dp.toPx() }
    var playerCover by remember { mutableStateOf(Rect.Zero) }
    var lyricCover by remember { mutableStateOf(Rect.Zero) }
    // The two halves of the Lyrics | Queue pill on the portrait player, in root px: each
    // page grows out of its own half, and the other half lingers at the bottom right.
    var lyricsHalf by remember { mutableStateOf(Rect.Zero) }
    var queueHalf by remember { mutableStateOf(Rect.Zero) }
    // Where the Lyrics page grows from on the way in, or shrinks to on the way out.
    var lyricsFrom by remember { mutableStateOf(Rect.Zero) }
    // The pill splitting apart (1) and joining again (0): the Lyrics half slides between
    // its own place in the joined pill and the bottom-right corner.
    val split = remember { Animatable(if (mode != NowPlayingMode.Player) 1f else 0f) }
    LaunchedEffect(mode) {
        val target = if (mode != NowPlayingMode.Player) 1f else 0f
        if (split.value != target) split.animateTo(target, tween(PAGE_SPLIT_MS, easing = FastOutSlowInEasing))
    }
    // Bottom edge of the band that can start a close drag, per page, in root px.
    var playerBand by remember { mutableFloatStateOf(0f) }
    var lyricsBand by remember { mutableFloatStateOf(0f) }
    var queueBand by remember { mutableFloatStateOf(0f) }

    // A page restored with the screen (a rotation, or a lyrics search hit) opens at rest.
    var restored by remember { mutableStateOf(false) }
    SideEffect {
        if (!restored) {
            restored = true
            if (mode == NowPlayingMode.Lyrics) lyricsMorph.jumpTo(1f)
            if (mode == NowPlayingMode.Queue) queueFade.jumpTo(1f)
        }
    }
    // Wide layout opens both pages in the right pane, so no page keeps a portrait motion there.
    LaunchedEffect(wide) {
        if (wide) {
            lyricsMorph.jumpTo(0f)
            queueFade.jumpTo(0f)
        } else if (mode != NowPlayingMode.Player) {
            if (mode == NowPlayingMode.Lyrics) lyricsMorph.jumpTo(1f) else queueFade.jumpTo(1f)
        }
    }

    val openPage: (NowPlayingMode) -> Unit = { target ->
        if (target != NowPlayingMode.Player && target != mode) {
            if (wide) {
                mode = target
            } else when (target) {
                NowPlayingMode.Lyrics -> {
                    // From the player's pill the page grows out of the Lyrics half; from the
                    // Queue page it grows out of the switch pill at the bottom right while
                    // the Queue page shrinks into that same place.
                    val fromQueue = mode == NowPlayingMode.Queue
                    lyricsFrom = if (fromQueue) queueHalf else lyricsHalf
                    mode = NowPlayingMode.Lyrics
                    lyricsMorph.launch { animateTo(1f, PageOpenSpring, range = 0f..1f) }
                    if (fromQueue) queueFade.launch { animateTo(0f, PageCloseSpring, range = 0f..1f) }
                }
                NowPlayingMode.Queue -> {
                    val fromLyrics = mode == NowPlayingMode.Lyrics
                    if (fromLyrics) lyricsFrom = queueHalf
                    mode = NowPlayingMode.Queue
                    queueFade.launch { animateTo(1f, PageOpenSpring, range = 0f..1f) }
                    if (fromLyrics) lyricsMorph.launch { animateTo(0f, PageCloseSpring, range = 0f..1f) }
                }
                NowPlayingMode.Player -> {}
            }
        }
    }
    val closePage: () -> Unit = {
        if (mode != NowPlayingMode.Player) {
            val leaving = mode
            mode = NowPlayingMode.Player
            if (!wide) {
                // Every page shrinks into its own half and the pill joins back together.
                if (leaving == NowPlayingMode.Lyrics) {
                    lyricsFrom = lyricsHalf
                    lyricsMorph.launch { animateTo(0f, PageCloseSpring, range = 0f..1f) }
                } else {
                    queueFade.launch { animateTo(0f, PageCloseSpring, range = 0f..1f) }
                }
                // A page that was still on its way to the other half settles into the pill too.
                if (leaving == NowPlayingMode.Queue && lyricsMorph.value > 0.001f) {
                    lyricsFrom = lyricsHalf
                    lyricsMorph.launch { animateTo(0f, PageCloseSpring, range = 0f..1f) }
                }
                if (leaving == NowPlayingMode.Lyrics && queueFade.value > 0.001f) {
                    queueFade.launch { animateTo(0f, PageCloseSpring, range = 0f..1f) }
                }
            }
        }
    }
    val openPageState = rememberUpdatedState(openPage)
    val closePageState = rememberUpdatedState(closePage)
    val onOpenLyrics = remember { { openPageState.value(NowPlayingMode.Lyrics) } }
    val onOpenQueue = remember { { openPageState.value(NowPlayingMode.Queue) } }
    val onClosePage = remember { { closePageState.value() } }
    val onPlayerCover = remember { { rect: Rect -> playerCover = rect } }
    val onLyricCover = remember { { rect: Rect -> lyricCover = rect } }
    val onLyricsHalf = remember { { rect: Rect -> lyricsHalf = rect } }
    val onQueueHalf = remember { { rect: Rect -> queueHalf = rect } }
    val onPlayerBand = remember { { rect: Rect -> playerBand = rect.bottom } }
    val onLyricsBand = remember { { rect: Rect -> lyricsBand = rect.bottom } }
    val onQueueBand = remember { { rect: Rect -> queueBand = rect.bottom } }
    // The real covers step aside while the shared cover flies between the player cover and
    // the lyrics header cover. A page-to-page switch grows out of the switch half instead,
    // so there the covers stay in their pages.
    val coverAlpha = remember(lyricsMorph, lyricsFrom) {
        {
            val v = lyricsMorph.value.coerceIn(0f, 1f)
            if (lyricsFrom != lyricsHalf || v <= 0.02f || v >= 0.98f) 1f else 0f
        }
    }

    // System Back goes a page at a time, back to the player first.
    BackHandler(enabled = (mode != NowPlayingMode.Player) && controller.sheet == null) {
        if (mode != NowPlayingMode.Player) closePage()
    }

    // When the player closes for good (also from the Lyrics or Queue page), the next open
    // starts on the player page again; a rotation while open still resumes the same page.
    DisposableEffect(Unit) {
        onDispose {
            if (!controller.showNowPlaying && !morph.dragging && morph.progress <= 0f) {
                NowPlayingResume.mode = NowPlayingMode.Player
            }
        }
    }

    // The card is the live surface while it is open or follows the finger. On its way back
    // to the pill it is only a picture, so the library under it takes touches at once: a tap
    // on the mini player pill (or on the card above it) opens the player again.
    val playerLive = controller.showNowPlaying || morph.dragging
    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged {
                rootSize = it
                pageH = it.height
                morph.travelPx = it.height.toFloat()
            }
            .then(
                if (playerLive) {
                    Modifier
                        // Portrait Lyrics and Queue sit over scrolling lists, so their header-band drag
                        // is read on the initial pass before a list can take it: a drag down pulls the
                        // page back toward its pill half. An upward drag on the header does nothing.
                        .pointerInput(mode, wide) {
                            if (wide || mode == NowPlayingMode.Player) return@pointerInput
                            val tracker = VelocityTracker()
                            val touchSlop = viewConfiguration.touchSlop
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                val band = if (mode == NowPlayingMode.Lyrics) lyricsBand else queueBand
                                if (band <= 0f || down.position.y > band) return@awaitEachGesture
                                val motion = if (mode == NowPlayingMode.Lyrics) lyricsMorph else queueFade
                                tracker.resetTracking()
                                tracker.addPosition(down.uptimeMillis, down.position)
                                var lastX = down.position.x
                                var lastY = down.position.y
                                var totalX = 0f
                                var totalY = 0f
                                var pulling = false
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!ch.pressed) break
                                    val dx = ch.position.x - lastX
                                    val dy = ch.position.y - lastY
                                    lastX = ch.position.x
                                    lastY = ch.position.y
                                    if (!pulling) {
                                        totalX += dx
                                        totalY += dy
                                        if (abs(totalX) > touchSlop && abs(totalX) >= abs(totalY)) break
                                        if (abs(totalY) > touchSlop) {
                                            // Only a pull down moves the page; up on the header leaves it as it is.
                                            if (totalY <= 0f) break
                                            pulling = true
                                            // A page always closes into its own pill half, whichever way it came in.
                                            if (mode == NowPlayingMode.Lyrics) lyricsFrom = lyricsHalf
                                            motion.dragBy(-totalY / pageH.toFloat().coerceAtLeast(1f), 0f..1f)
                                            tracker.addPosition(ch.uptimeMillis, ch.position)
                                            ch.consume()
                                        }
                                    } else {
                                        ch.consume()
                                        tracker.addPosition(ch.uptimeMillis, ch.position)
                                        motion.dragBy(-dy / pageH.toFloat().coerceAtLeast(1f), 0f..1f)
                                    }
                                }
                                if (pulling) {
                                    val travel = pageH.toFloat().coerceAtLeast(1f)
                                    val velocityY = tracker.calculateVelocity().y
                                    val pulled = (1f - motion.value.coerceIn(0f, 1f)) * travel
                                    val quickFlick = pulled > 12.dp.toPx() && velocityY > 900.dp.toPx()
                                    if (pulled > travel * 0.30f || velocityY > 300.dp.toPx() || quickFlick) {
                                        CodaHaptics.gesture(hapticView)
                                        mode = NowPlayingMode.Player
                                        motion.launch {
                                            animateTo(0f, PageCloseSpring, initialVelocity = -velocityY / travel, range = 0f..1f)
                                        }
                                    } else {
                                        motion.launch {
                                            animateTo(1f, PageOpenSpring, initialVelocity = -velocityY / travel, range = 0f..1f)
                                        }
                                    }
                                }
                            }
                        }
                        .pointerInput(mode, wide, morph) {
                            val tracker = VelocityTracker()
                            fun lyricsTravel(): Float = (pageH.toFloat() * 0.42f).coerceAtLeast(1f)
                            // The top band that can start a close drag for the player page.
                            fun closeBand(): Float = playerBand
                            // Player page and wide layout: drag up grows the Lyrics page out of its pill
                            // half; drag down pulls the card to the pill from the top band (anywhere in
                            // the wide layout). Scrollable lists and handles still take their own drags.
                            var target = 0
                            var startY = 0f
                            detectVerticalDragGestures(
                                onDragStart = { offset ->
                                    tracker.resetTracking()
                                    target = 0
                                    startY = offset.y
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    if (target == 0) {
                                        target = if (mode == NowPlayingMode.Player || wide) {
                                            when {
                                                dragAmount < 0f && !wide && lyricsMorph.value <= 0.001f && queueFade.value <= 0.001f -> {
                                                    lyricsFrom = lyricsHalf
                                                    -1
                                                }
                                                dragAmount > 0f && (wide || (closeBand() > 0f && startY <= closeBand())) -> {
                                                    morph.beginDrag()
                                                    1
                                                }
                                                else -> 2
                                            }
                                        } else {
                                            2
                                        }
                                    }
                                    if (target == -1) {
                                        change.consume()
                                        tracker.addPosition(change.uptimeMillis, change.position)
                                        lyricsMorph.dragBy(-dragAmount / lyricsTravel(), 0f..1f)
                                    } else if (target == 1 && morph.dragging && (dragAmount > 0f || morph.progress < 1f)) {
                                        change.consume()
                                        tracker.addPosition(change.uptimeMillis, change.position)
                                        morph.dragByPx(-dragAmount)
                                    }
                                },
                                onDragEnd = {
                                    if (target == -1) {
                                        val vy = tracker.calculateVelocity().y
                                        val open = lyricsMorph.value > 0.30f || vy < -flingAt
                                        if (open) {
                                            CodaHaptics.gesture(hapticView)
                                            mode = NowPlayingMode.Lyrics
                                        }
                                        lyricsMorph.launch {
                                            animateTo(
                                                if (open) 1f else 0f,
                                                if (open) PageOpenSpring else PageCloseSpring,
                                                initialVelocity = -vy / lyricsTravel(),
                                                range = 0f..1f,
                                            )
                                        }
                                    } else if (target == 1 && morph.dragging) {
                                        val velocityY = tracker.calculateVelocity().y
                                        val travel = morph.travelPx.coerceAtLeast(1f)
                                        val pulled = (1f - morph.progress) * travel
                                        val quickFlick = pulled > 12.dp.toPx() && velocityY > 900.dp.toPx()
                                        if (pulled > travel * 0.30f || velocityY > 300.dp.toPx() || quickFlick) {
                                            CodaHaptics.gesture(hapticView)
                                            morph.endDrag(progressVelocity = -velocityY / travel)
                                            controller.showNowPlaying = false
                                        } else {
                                            morph.endDrag(progressVelocity = -velocityY / travel)
                                            morph.settle(open = true)
                                        }
                                    }
                                },
                                onDragCancel = {
                                    if (target == -1) {
                                        lyricsMorph.launch { animateTo(0f, PageCloseSpring, range = 0f..1f) }
                                    }
                                    if (morph.dragging) {
                                        morph.endDrag()
                                        morph.settle(open = true)
                                    }
                                },
                            )
                        }
                } else {
                    Modifier
                },
            ),
    ) {
        // Scrim over the pages behind: it fades with the card's progress.
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                alpha = 0.45f * morph.progress.coerceIn(0f, 1f)
            }.background(Color.Black),
        )
        if (wide) {
            WidePlayerSheet(
                controller = controller,
                track = track,
                mode = mode,
                wash = wash,
                coverArt = coverArt,
                palette = palette,
                blurred = blurred,
                morph = morph,
                rootWidth = (rootSize.width.takeIf { it > 0 } ?: hapticView.width).toFloat(),
                rootHeight = (rootSize.height.takeIf { it > 0 } ?: hapticView.height).toFloat(),
                playerCover = playerCover,
                onPlayerCover = onPlayerCover,
                onOpenLyrics = onOpenLyrics,
                onOpenQueue = onOpenQueue,
                onClosePage = onClosePage,
            )
        } else {
            PortraitPlayerSheet(
                controller = controller,
                track = track,
                mode = mode,
                wash = wash,
                coverArt = coverArt,
                palette = palette,
                blurred = blurred,
                morph = morph,
                lyricsMorph = lyricsMorph,
                queueFade = queueFade,
                lyricsFrom = lyricsFrom,
                lyricsHalf = lyricsHalf,
                queueHalf = queueHalf,
                split = { split.value },
                rootWidth = (rootSize.width.takeIf { it > 0 } ?: hapticView.width).toFloat(),
                rootHeight = (rootSize.height.takeIf { it > 0 } ?: hapticView.height).toFloat(),
                playerCover = playerCover,
                lyricCover = lyricCover,
                onPlayerCover = onPlayerCover,
                onLyricCover = onLyricCover,
                onLyricsHalf = onLyricsHalf,
                onQueueHalf = onQueueHalf,
                coverAlpha = coverAlpha,
                onOpenLyrics = onOpenLyrics,
                onOpenQueue = onOpenQueue,
                onClosePage = onClosePage,
                onPlayerDragBand = onPlayerBand,
                onLyricsDragBand = onLyricsBand,
                onQueueDragBand = onQueueBand,
            )
        }
    }
}

/**
 * Landscape/tablet: the same card that grows out of the mini player pill, clipped to its
 * moving outline, with the cover docking into the cover in the left pane. Lyrics and the
 * queue open in the right pane, so the page switch stays in place.
 */
@Composable
private fun WidePlayerSheet(
    controller: CodaController,
    track: Track,
    mode: NowPlayingMode,
    wash: ImageBitmap?,
    coverArt: ImageBitmap?,
    palette: ArtPalette?,
    blurred: Boolean,
    morph: PlayerMorph,
    rootWidth: Float,
    rootHeight: Float,
    playerCover: Rect,
    onPlayerCover: (Rect) -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onClosePage: () -> Unit,
) {
    val density = LocalDensity.current
    val w = rootWidth.coerceAtLeast(1f)
    val h = rootHeight.coerceAtLeast(1f)
    val miniRowShowing by remember {
        derivedStateOf { morph.progress < 0.20f && morph.miniBounds.width > 0f && morph.miniBounds.height > 0f }
    }
    val dockShowing by remember {
        derivedStateOf {
            morph.progress < 0.999f &&
                morph.miniCoverBounds.width > 0f && morph.miniCoverBounds.height > 0f
        }
    }
    // The page's own drawing for the frames where it is only a picture.
    val picture = rememberGraphicsLayer()
    Box(Modifier.fillMaxSize()) {
        // Soft shadow under the moving card, on an empty layer of its own.
        Box(
            Modifier
                .offset {
                    val spec = cardSpec(morph, this, w, h)
                    IntOffset(spec.left.roundToInt(), spec.top.roundToInt())
                }
                .layout { measurable, _ ->
                    val spec = cardSpec(morph, density, w, h)
                    val placeable = measurable.measure(Constraints.fixed(0, 0))
                    layout(spec.width.roundToInt().coerceAtLeast(1), spec.height.roundToInt().coerceAtLeast(1)) {
                        placeable.place(0, 0)
                    }
                }
                .graphicsLayer {
                    val spec = cardSpec(morph, this, w, h)
                    shape = RoundedCornerShape(
                        topStart = spec.topCorner,
                        topEnd = spec.topCorner,
                        bottomEnd = spec.bottomCorner,
                        bottomStart = spec.bottomCorner,
                    )
                    shadowElevation = spec.elevation
                    clip = true
                },
        )
        // The card: full-screen workspace clipped to the card outline at draw time.
        Box(
            Modifier.fillMaxSize().drawWithContent {
                val spec = cardSpec(morph, this, w, h)
                val outline = Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = spec.left,
                            top = spec.top,
                            right = spec.left + spec.width,
                            bottom = spec.top + spec.height,
                            topLeftCornerRadius = CornerRadius(spec.topCorner, spec.topCorner),
                            topRightCornerRadius = CornerRadius(spec.topCorner, spec.topCorner),
                            bottomRightCornerRadius = CornerRadius(spec.bottomCorner, spec.bottomCorner),
                            bottomLeftCornerRadius = CornerRadius(spec.bottomCorner, spec.bottomCorner),
                        ),
                    )
                }
                clipPath(outline) { this@drawWithContent.drawContent() }
            },
        ) {
            MorphBackdrop(wash, palette, blurred, morph, Modifier.matchParentSize())
            // The page is live while the card is open or follows the finger. On its way back
            // to the pill it sits off screen and only its recorded picture is drawn in the
            // card, so the library behind the card takes touches at once.
            val live = controller.showNowPlaying || morph.dragging
            PlayerPageSlot(live, { morph.progress }, picture, Modifier.fillMaxSize()) {
                PlayerBody(
                    controller = controller,
                    track = track,
                    mode = mode,
                    wide = true,
                    holdSwipe = false,
                    onOpenLyrics = onOpenLyrics,
                    onOpenQueue = onOpenQueue,
                    onClosePage = onClosePage,
                    onCoverBounds = { if (live) onPlayerCover(it) },
                    // The docked cover is the cover in the left pane while the card moves.
                    coverAlpha = { if (morph.progress < 0.999f) 0f else 1f },
                )
            }
            if (dockShowing) {
                val to = if (playerCover.width > 0f && playerCover.height > 0f) playerCover else morph.miniCoverBounds
                DockedCover(coverArt, track, morph.miniCoverBounds, to) { morph.progress }
            }
        }
        if (miniRowShowing) PillLift(morph, controller.player, track)
    }
}

/**
 * Portrait: one card that grows from the mini player pill, holding the player, the lyrics
 * and the queue. The Lyrics and Queue pages grow out of their own half of the Lyrics |
 * Queue pill, and the other half lingers at the bottom right as a switch pill; the cover
 * is shared between the player and the lyrics header.
 *
 * The card is the full screen clipped to its moving outline in the draw phase, so a frame
 * of the open, close or page motion never recomposes this sheet or re-lays out the pages:
 * the work is drawing and layer transforms only.
 */
@Composable
private fun PortraitPlayerSheet(
    controller: CodaController,
    track: Track,
    mode: NowPlayingMode,
    wash: ImageBitmap?,
    coverArt: ImageBitmap?,
    palette: ArtPalette?,
    blurred: Boolean,
    morph: PlayerMorph,
    lyricsMorph: DragMotion,
    queueFade: DragMotion,
    lyricsFrom: Rect,
    lyricsHalf: Rect,
    queueHalf: Rect,
    split: () -> Float,
    rootWidth: Float,
    rootHeight: Float,
    playerCover: Rect,
    lyricCover: Rect,
    onPlayerCover: (Rect) -> Unit,
    onLyricCover: (Rect) -> Unit,
    onLyricsHalf: (Rect) -> Unit,
    onQueueHalf: (Rect) -> Unit,
    coverAlpha: () -> Float,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onClosePage: () -> Unit,
    onPlayerDragBand: (Rect) -> Unit,
    onLyricsDragBand: (Rect) -> Unit,
    onQueueDragBand: (Rect) -> Unit,
) {
    val density = LocalDensity.current
    val w = rootWidth.coerceAtLeast(1f)
    val h = rootHeight.coerceAtLeast(1f)
    // Presence only flips at the ends of a motion, so these booleans keep the sheet from
    // recomposing on every frame of a drag.
    val lyricsPresent by remember(mode) {
        derivedStateOf { mode == NowPlayingMode.Lyrics || lyricsMorph.value > 0.001f }
    }
    val queuePresent by remember(mode) {
        derivedStateOf { mode == NowPlayingMode.Queue || queueFade.value > 0.001f }
    }
    // The other page's half lingers at the bottom right as the switch pill.
    val switchPage by remember(mode) {
        derivedStateOf<NowPlayingMode?> {
            when (mode) {
                NowPlayingMode.Lyrics -> NowPlayingMode.Queue
                NowPlayingMode.Queue -> NowPlayingMode.Lyrics
                else -> when {
                    lyricsMorph.value > 0.001f -> NowPlayingMode.Queue
                    queueFade.value > 0.001f -> NowPlayingMode.Lyrics
                    else -> null
                }
            }
        }
    }
    // The switch pill takes a tap only when no page is on its way in or out.
    val switchReady by remember(mode) {
        derivedStateOf {
            when (mode) {
                NowPlayingMode.Lyrics -> queueFade.value <= 0.001f
                NowPlayingMode.Queue -> lyricsMorph.value <= 0.001f
                else -> false
            }
        }
    }
    val miniRowShowing by remember {
        derivedStateOf { morph.progress < 0.20f && morph.miniBounds.width > 0f && morph.miniBounds.height > 0f }
    }
    val dockShowing by remember {
        derivedStateOf {
            morph.progress < 0.999f &&
                morph.miniCoverBounds.width > 0f && morph.miniCoverBounds.height > 0f
        }
    }
    val coverFlying by remember(playerCover, lyricCover, lyricsFrom) {
        derivedStateOf {
            val v = lyricsMorph.value
            v > 0.001f && v < 0.999f && lyricsFrom == lyricsHalf &&
                playerCover.width > 0f && lyricCover.width > 0f
        }
    }
    // The page contents rise as the page grows: the whole list first, then each row with a
    // small stagger, so the first rows start lower and the later rows catch up.
    val lyricsEntryLift: () -> Float = remember(lyricsMorph, density) {
        val maxLift = with(density) { 30.dp.toPx() }
        val lift: () -> Float = { val left = 1f - lyricsMorph.value.coerceIn(0f, 1f); left * left * maxLift }
        lift
    }
    val queueEntryLift: () -> Float = remember(queueFade, density) {
        val maxLift = with(density) { 18.dp.toPx() }
        val lift: () -> Float = { val left = 1f - queueFade.value.coerceIn(0f, 1f); left * maxLift }
        lift
    }
    val lyricsRowLift: (Int) -> Float = remember(lyricsMorph, density) {
        val maxLift = with(density) { 16.dp.toPx() }
        val lift: (Int) -> Float = { index -> pageRowFraction(lyricsMorph.value, index) * maxLift }
        lift
    }
    val queueRowLift: (Int) -> Float = remember(queueFade, density) {
        val maxLift = with(density) { 14.dp.toPx() }
        val lift: (Int) -> Float = { index -> pageRowFraction(queueFade.value, index) * maxLift }
        lift
    }

    Box(Modifier.fillMaxSize()) {
        // Soft shadow under the moving card. An empty layer of its own, sized and placed in
        // the layout phase, so the shadow follows the card without touching the pages.
        Box(
            Modifier
                .offset {
                    val spec = cardSpec(morph, this, w, h)
                    IntOffset(spec.left.roundToInt(), spec.top.roundToInt())
                }
                .layout { measurable, _ ->
                    val spec = cardSpec(morph, density, w, h)
                    val placeable = measurable.measure(Constraints.fixed(0, 0))
                    layout(spec.width.roundToInt().coerceAtLeast(1), spec.height.roundToInt().coerceAtLeast(1)) {
                        placeable.place(0, 0)
                    }
                }
                .graphicsLayer {
                    val spec = cardSpec(morph, this, w, h)
                    shape = RoundedCornerShape(
                        topStart = spec.topCorner,
                        topEnd = spec.topCorner,
                        bottomEnd = spec.bottomCorner,
                        bottomStart = spec.bottomCorner,
                    )
                    shadowElevation = spec.elevation
                    clip = true
                },
        )
        // The card: full-screen workspace clipped to the card outline at draw time.
        Box(
            Modifier.fillMaxSize().drawWithContent {
                val spec = cardSpec(morph, this, w, h)
                val outline = Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = spec.left,
                            top = spec.top,
                            right = spec.left + spec.width,
                            bottom = spec.top + spec.height,
                            topLeftCornerRadius = CornerRadius(spec.topCorner, spec.topCorner),
                            topRightCornerRadius = CornerRadius(spec.topCorner, spec.topCorner),
                            bottomRightCornerRadius = CornerRadius(spec.bottomCorner, spec.bottomCorner),
                            bottomLeftCornerRadius = CornerRadius(spec.bottomCorner, spec.bottomCorner),
                        ),
                    )
                }
                clipPath(outline) { this@drawWithContent.drawContent() }
            },
        ) {
            // Card backdrop: the pill's surface colour at rest, fading into the artwork
            // backdrop as the card grows, then kept through player and lyrics.
            MorphBackdrop(wash, palette, blurred, morph, Modifier.matchParentSize())
            // Player page: the live bottom page. It stays beneath the pages; a page growing
            // out of its pill half covers it, and it shows again as the page shrinks. On its
            // way back to the pill it is the same page, kept composed, and drawn from its
            // picture: no touch sticks to the page, and the library under the card answers.
            val picture = rememberGraphicsLayer()
            val live = controller.showNowPlaying || morph.dragging
            PlayerPageSlot(
                live = live,
                progress = { morph.progress },
                picture = picture,
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(if (live) 0f else -1f)
                    .then(if (live && mode == NowPlayingMode.Player) Modifier else Modifier.clearAndSetSemantics {})
                    .then(if (live && mode == NowPlayingMode.Player) Modifier.pointerInput(Unit) {
                        awaitPointerEventScope { while (true) awaitPointerEvent() }
                    } else Modifier),
            ) {
                PlayerBody(
                    controller = controller,
                    track = track,
                    mode = NowPlayingMode.Player,
                    wide = false,
                    holdSwipe = mode != NowPlayingMode.Player,
                    onOpenLyrics = onOpenLyrics,
                    onOpenQueue = onOpenQueue,
                    onClosePage = onClosePage,
                    onCoverBounds = { if (live) onPlayerCover(it) },
                    // The docked cover is the player cover while the card moves; the real one waits.
                    coverAlpha = { if (morph.progress < 0.999f) 0f else coverAlpha() },
                    onDragBand = { if (live) onPlayerDragBand(it) },
                    onLyricsHalf = { if (live) onLyricsHalf(it) },
                    onQueueHalf = { if (live) onQueueHalf(it) },
                    // The pill steps aside while a page grows out of its half, or shrinks back into it.
                    pillAlpha = {
                        if (mode != NowPlayingMode.Player || lyricsMorph.value > 0.001f || queueFade.value > 0.001f) 0f else 1f
                    },
                )
            }
            // Lyrics page: grows out of the Lyrics half of the pill over the player, with the
            // shared cover flying to the lyrics header cover. While it leaves for the Queue
            // page it stays on top and shrinks into the switch half at the bottom right.
            if (lyricsPresent) {
                PageLayer(
                    progress = { lyricsMorph.value },
                    from = { lyricsFrom },
                    current = mode == NowPlayingMode.Lyrics && live,
                    wash = wash,
                    palette = palette,
                    blurred = blurred,
                    widthPx = w,
                    heightPx = h,
                ) {
                    LyricsBody(
                        controller = controller,
                        track = track,
                        coverArt = coverArt,
                        onBack = onClosePage,
                        onCoverBounds = { if (mode == NowPlayingMode.Lyrics && live) onLyricCover(it) },
                        // The docked cover is the lyrics header cover while the card moves.
                        coverAlpha = { if (morph.progress < 0.999f) 0f else coverAlpha() },
                        entryLift = lyricsEntryLift,
                        rowLift = lyricsRowLift,
                        onDragBand = { if (mode == NowPlayingMode.Lyrics && live) onLyricsDragBand(it) },
                    )
                }
            }
            // The cover in flight between the player and the lyrics header.
            if (coverFlying) {
                SharedCoverMorph(coverArt, track, playerCover, lyricCover) { lyricsMorph.value }
            }
            // Queue page: grows out of the Queue half of the pill over the page below.
            if (queuePresent) {
                PageLayer(
                    progress = { queueFade.value },
                    from = { queueHalf },
                    current = mode == NowPlayingMode.Queue && live,
                    wash = wash,
                    palette = palette,
                    blurred = blurred,
                    widthPx = w,
                    heightPx = h,
                ) {
                    QueueBody(
                        controller = controller,
                        onClose = onClosePage,
                        entryLift = queueEntryLift,
                        rowLift = queueRowLift,
                        onDragBand = { if (mode == NowPlayingMode.Queue && live) onQueueDragBand(it) },
                    )
                }
            }
            // The lingering half of the pill: the other page's icon at the bottom right.
            // Tap it to switch pages in one motion. While the pill is splitting apart or
            // joining again it is a picture only, so a finger can't hit it in mid-motion.
            if (switchPage != null && queueHalf.width > 0f && queueHalf.height > 0f) {
                when (switchPage) {
                    NowPlayingMode.Queue -> SwitchPill(
                        icon = CodaIcons.Queue,
                        contentDescription = "Queue",
                        onClick = onOpenQueue,
                        x = { queueHalf.left },
                        y = { queueHalf.top },
                        widthPx = queueHalf.width,
                        heightPx = queueHalf.height,
                        alpha = { 1f - smooth(0.06f, 0.12f, queueFade.value) },
                        interactive = switchReady && live,
                    )
                    NowPlayingMode.Lyrics -> SwitchPill(
                        icon = CodaIcons.Lyrics,
                        contentDescription = "Lyrics",
                        onClick = onOpenLyrics,
                        x = { mix(lyricsHalf.left, queueHalf.left, split()) },
                        y = { mix(lyricsHalf.top, queueHalf.top, split()) },
                        widthPx = queueHalf.width,
                        heightPx = queueHalf.height,
                        alpha = { 1f - smooth(0.06f, 0.12f, lyricsMorph.value) },
                        interactive = switchReady && live,
                    )
                    else -> {}
                }
            }
            // The cover that docks between the mini player pill and the page that is open:
            // the lyrics header cover on the Lyrics page, else the player cover. Until the
            // cover has reported its place it rests in the pill's cover slot.
            if (dockShowing) {
                val lyricsDock = mode == NowPlayingMode.Lyrics && lyricCover.width > 0f && lyricCover.height > 0f
                val to = when {
                    lyricsDock -> lyricCover
                    playerCover.width > 0f && playerCover.height > 0f -> playerCover
                    else -> morph.miniCoverBounds
                }
                // Queue has no cover of its own: the cover fades in while the queue fades out.
                val dockAlpha: () -> Float = if (mode == NowPlayingMode.Queue) {
                    { 1f - smooth(0.25f, 0.88f, morph.progress.coerceIn(0f, 1f)) }
                } else {
                    { 1f }
                }
                DockedCover(
                    art = coverArt,
                    track = track,
                    from = morph.miniCoverBounds,
                    to = to,
                    fromCorner = if (lyricsDock) 13f else 14f,
                    alpha = dockAlpha,
                ) { morph.progress }
            }
        }
        if (miniRowShowing) PillLift(morph, controller.player, track)
    }
}

/**
 * The player page while it is the live surface or only a picture on its way back to the
 * pill. The page [content] stays composed in the same place either way: while [live] it
 * takes touches and screen readers and fades and rises with the card progress; otherwise
 * it sits off screen, hidden from screen readers, and records itself into [picture] again
 * on every frame, while a picture of it is drawn in the card at the same place and rise.
 * So no touch sticks to the page while the card closes, and the library under the card
 * answers at once. The page takes the rest of its modifier chain from [modifier].
 */
@Composable
private fun PlayerPageSlot(
    live: Boolean,
    progress: () -> Float,
    picture: GraphicsLayer,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier.then(
            if (live) {
                Modifier.pageRise(progress)
            } else {
                Modifier.recordedOffScreen(progress, picture)
            },
        ),
    ) {
        content()
    }
    if (!live) {
        Box(
            Modifier
                .fillMaxSize()
                .zIndex(0.5f)
                .pageRise(progress)
                .drawWithContent { drawLayer(picture) },
        )
    }
}

/** Fade and rise of the player page in the card, read from the card progress at draw time. */
private fun Modifier.pageRise(progress: () -> Float): Modifier = graphicsLayer {
    val m = progress().coerceIn(0f, 1f)
    val t = smooth(0.25f, 0.88f, m)
    alpha = t
    translationY = (1f - t) * 18.dp.toPx()
}

/**
 * Off screen and hidden from screen readers, recording the content into [picture] again on
 * every frame, so the content can never take a touch or stop one in the player's place.
 */
private fun Modifier.recordedOffScreen(progress: () -> Float, picture: GraphicsLayer): Modifier = this
    .offset { IntOffset(-100_000, 0) }
    .clearAndSetSemantics {}
    .drawWithContent {
        // Read the progress so the picture is recorded again every frame.
        progress()
        picture.record { this@drawWithContent.drawContent() }
    }

/**
 * One in-player page on its way out of (or back into) its pill half. The page is laid out
 * full size and clipped to a rounded rect that grows from [from] to the full screen, with
 * a soft shadow that fades as the page fills the screen; it carries the same artwork
 * backdrop as the card, so it sits over the backdrop while it covers the player.
 *
 * The current page is the live one: it sits above the player, shows in the screen reader
 * tree and takes the touches. A page on its way out is only a picture: its content is
 * recorded into a layer beneath the player, so it can never take a touch or stop one, and
 * the moving outline above the player shows that picture clipped to its shrinking shape.
 * The player underneath answers at once while a page shrinks into its half.
 * Position, size, corners and shadow read the progress in draw and layout only.
 */
@Composable
private fun PageLayer(
    progress: () -> Float,
    from: () -> Rect,
    current: Boolean,
    wash: ImageBitmap?,
    palette: ArtPalette?,
    blurred: Boolean,
    widthPx: Float,
    heightPx: Float,
    content: @Composable () -> Unit,
) {
    // The page's own drawing for the frames where it is only a picture.
    val picture = rememberGraphicsLayer()
    val page: @Composable BoxScope.() -> Unit = {
        NowPlayingBackdrop(wash, palette, blurred, Modifier.matchParentSize())
        content()
    }
    if (current) {
        Box(Modifier.fillMaxSize().zIndex(2f)) {
            PageShadow(progress, from, widthPx, heightPx)
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
            ) {
                page()
            }
        }
    } else {
        // Only a picture: recorded off screen and hidden from screen readers, with no
        // touch handler anywhere, so nothing under it is blocked.
        Box(
            Modifier
                .fillMaxSize()
                .zIndex(-1f)
                .recordedOffScreen(progress, picture),
        ) {
            page()
        }
        // The moving page above the player: the soft shadow and the recorded picture
        // clipped to the rounded rect that grows from [from] to the full screen. It takes
        // no touches, so the player below stays live from the first frame of the motion.
        Box(Modifier.fillMaxSize().zIndex(2.5f)) {
            PageShadow(progress, from, widthPx, heightPx)
            Box(
                Modifier.fillMaxSize().drawWithContent {
                    val b = pageBounds(progress(), from(), this, widthPx, heightPx)
                    val outline = Path().apply {
                        addRoundRect(
                            RoundRect(
                                left = b.left,
                                top = b.top,
                                right = b.right,
                                bottom = b.bottom,
                                topLeftCornerRadius = CornerRadius(b.corner, b.corner),
                                topRightCornerRadius = CornerRadius(b.corner, b.corner),
                                bottomRightCornerRadius = CornerRadius(b.corner, b.corner),
                                bottomLeftCornerRadius = CornerRadius(b.corner, b.corner),
                            ),
                        )
                    }
                    clipPath(outline) { drawLayer(picture) }
                },
            )
        }
    }
}

/** Soft shadow under a growing or shrinking page, on an empty layer of its own. */
@Composable
private fun PageShadow(progress: () -> Float, from: () -> Rect, widthPx: Float, heightPx: Float) {
    Box(
        Modifier
            .offset {
                val b = pageBounds(progress(), from(), this, widthPx, heightPx)
                IntOffset(b.left.roundToInt(), b.top.roundToInt())
            }
            .layout { measurable, _ ->
                val b = pageBounds(progress(), from(), this, widthPx, heightPx)
                val placeable = measurable.measure(Constraints.fixed(0, 0))
                layout((b.right - b.left).roundToInt().coerceAtLeast(1), (b.bottom - b.top).roundToInt().coerceAtLeast(1)) {
                    placeable.place(0, 0)
                }
            }
            .graphicsLayer {
                val b = pageBounds(progress(), from(), this, widthPx, heightPx)
                shape = RoundedCornerShape(b.corner)
                shadowElevation = b.elevation
                ambientShadowColor = Color.Black.copy(alpha = 0.45f)
                spotShadowColor = Color.Black.copy(alpha = 0.45f)
                clip = true
            },
    )
}

/**
 * The lingering half of the Lyrics | Queue pill while a page is open: a small pill at the
 * bottom right with the other page's icon. Tap it to switch pages in one motion; while the
 * pill is splitting, joining or switching it is a picture only.
 */
@Composable
private fun SwitchPill(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    x: () -> Float,
    y: () -> Float,
    widthPx: Float,
    heightPx: Float,
    alpha: () -> Float,
    interactive: Boolean,
) {
    val density = LocalDensity.current
    val w = with(density) { widthPx.toDp() }
    val h = with(density) { heightPx.toDp() }
    val view = LocalView.current
    val source = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .zIndex(3f)
            .offset { IntOffset(x().roundToInt(), y().roundToInt()) }
            .size(w, h)
            .graphicsLayer { this.alpha = alpha() }
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.18f))
            // While the pill is only a picture it carries no touch handler at all, so a tap
            // where it rests still reaches the player's pill half underneath.
            .then(
                if (interactive) {
                    Modifier.clickable(
                        interactionSource = source,
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            CodaHaptics.tick(view)
                            onClick()
                        },
                    )
                } else {
                    Modifier.clearAndSetSemantics {}
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = icon,
            contentDescription = if (interactive) localizedText(contentDescription) else null,
            modifier = Modifier.size(20.dp),
            colorFilter = ColorFilter.tint(Color.White),
        )
    }
}

/**
 * The pill's own row stays where the pill rests while the card grows out of it, then fades
 * out as the card's backdrop and player page take over. Its cover slot is empty: the docked
 * cover draws the artwork above the card at that spot. In light theme the row starts in the
 * pill's dark ink over the light card base and turns white as the artwork backdrop fades in.
 */
@Composable
private fun PillLift(morph: PlayerMorph, player: PlayerController, track: Track) {
    val colors = CodaTheme.colors
    val mixToWhite = smooth(0f, 0.10f, morph.progress.coerceIn(0f, 1f))
    val ink = lerp(colors.text, Color.White, mixToWhite)
    val subInk = lerp(if (colors.dark) colors.textSecondary else colors.floatingInactive, Color.White.copy(alpha = 0.78f), mixToWhite)
    Box(
        Modifier
            .offset {
                val mini = morph.miniBounds
                IntOffset(mini.left.roundToInt(), mini.top.roundToInt())
            }
            .layout { measurable, _ ->
                val mini = morph.miniBounds
                val mw = mini.width.roundToInt().coerceAtLeast(1)
                val mh = mini.height.roundToInt().coerceAtLeast(1)
                val placeable = measurable.measure(Constraints.fixed(mw, mh))
                layout(mw, mh) { placeable.place(0, 0) }
            }
            .clearAndSetSemantics {}
            .graphicsLayer { alpha = 1f - smooth(0.02f, 0.20f, morph.progress.coerceIn(0f, 1f)) },
    ) {
        PillLiftRow(player, track, ink, subInk)
    }
}

/** The mini player pill's row at rest: an empty cover slot, title, artist, play and next. */
@Composable
private fun PillLiftRow(player: PlayerController, track: Track, ink: Color, subInk: Color) {
    Row(
        modifier = Modifier.fillMaxSize().padding(start = 8.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Spacer(Modifier.size(46.dp))
        Column(Modifier.weight(1f)) {
            CodaText(track.title, style = CodaType.CardTitle.sized(15f), color = ink, maxLines = 1)
            CodaText(track.artist.ifBlank { "Unknown artist" }, style = CodaType.Secondary, color = subInk, maxLines = 1)
        }
        Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
            CodaIcon(if (player.isPlaying) CodaFilledIcons.Pause else CodaFilledIcons.Play, ink, size = 24.dp)
        }
        Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
            CodaIcon(CodaIcons.Next, ink, size = 19.dp)
        }
    }
}

/**
 * The cover that docks between the mini player pill and the page that is open. One shared
 * cover moves smoothly from the pill's 46 dp cover into the page cover (22 dp corners, or
 * 13 dp for the lyrics header) and back. The gentle curve keeps the cover inside the card
 * outline on open and close, so it never clips away and pops back at the pill. Position,
 * size, corners, shadow and opacity read the morph value in the layer, so the dock never
 * recomposes or re-lays out the page.
 */
@Composable
private fun DockedCover(
    art: ImageBitmap?,
    track: Track,
    from: Rect,
    to: Rect,
    fromCorner: Float = 14f,
    toCorner: Float = 22f,
    alpha: () -> Float = { 1f },
    p: () -> Float,
) {
    if (from.width <= 0f || from.height <= 0f || to.width <= 0f || to.height <= 0f) return
    val density = LocalDensity.current
    val toW = with(density) { to.width.toDp() }
    val toH = with(density) { to.height.toDp() }
    Box(
        modifier = Modifier
            .zIndex(3.5f)
            .offset { IntOffset(to.left.roundToInt(), to.top.roundToInt()) }
            .size(toW, toH)
            .graphicsLayer {
                val v = p().coerceIn(0f, 1f)
                val t = v * v * (3f - 2f * v)
                transformOrigin = TransformOrigin(0f, 0f)
                translationX = mix(from.left, to.left, t) - to.left
                translationY = mix(from.top, to.top, t) - to.top
                scaleX = mix(from.width, to.width, t) / to.width.coerceAtLeast(1f)
                scaleY = mix(from.height, to.height, t) / to.height.coerceAtLeast(1f)
                shape = RoundedCornerShape(mix(fromCorner, toCorner, t).dp)
                clip = true
                this.alpha = alpha()
                shadowElevation = 24.dp.toPx() * t
                ambientShadowColor = Color.Black.copy(alpha = 0.5f)
                spotShadowColor = Color.Black.copy(alpha = 0.5f)
            },
    ) {
        ArtworkImage(
            art,
            Modifier.fillMaxSize(),
            corner = 0.dp,
            seed = track.album.ifBlank { track.title },
            glyph = CodaIcons.MusicNote,
            glyphSize = 56.dp,
        )
    }
}

/**
 * Backdrop of the moving card: the pill's surface colour at rest, which fades into the
 * artwork backdrop as the card grows. In dark theme the base is the song's own deep
 * colour; in light theme it is the light surface, so the card starts the way the pill
 * looks and turns into the artwork backdrop instead of flashing dark.
 */
@Composable
private fun MorphBackdrop(
    wash: ImageBitmap?,
    palette: ArtPalette?,
    blurred: Boolean,
    morph: PlayerMorph,
    modifier: Modifier = Modifier,
) {
    val colors = CodaTheme.colors
    val base = if (colors.dark) palette?.base ?: Color(0xFF171226) else colors.surface
    Box(modifier) {
        Box(Modifier.matchParentSize().background(base))
        Box(
            Modifier.matchParentSize().graphicsLayer {
                alpha = smooth(0f, 0.10f, morph.progress.coerceIn(0f, 1f))
            },
        ) {
            NowPlayingBackdrop(wash, palette, blurred, Modifier.matchParentSize())
        }
    }
}

/**
 * The cover shared by the player page and the lyrics header. It flies between the two
 * places on its own layer, tilting back in 3D and softening its shadow through the middle
 * of the move, then lands flat and square in the other place. Position, size, corner and
 * tilt all read the morph value inside the layer, so the flight never recomposes or
 * re-lays out the page.
 */
@Composable
private fun SharedCoverMorph(
    art: ImageBitmap?,
    track: Track,
    from: Rect,
    to: Rect,
    p: () -> Float,
) {
    if (from.width <= 0f || from.height <= 0f || to.width <= 0f || to.height <= 0f) return
    val density = LocalDensity.current
    val fromW = with(density) { from.width.toDp() }
    val fromH = with(density) { from.height.toDp() }
    Box(
        modifier = Modifier
            .zIndex(3f)
            .offset { IntOffset(from.left.roundToInt(), from.top.roundToInt()) }
            .size(fromW, fromH)
            .graphicsLayer {
                val v = p().coerceIn(0f, 1f)
                val t = smooth(0.03f, 0.95f, v)
                translationX = mix(from.left, to.left, t) - from.left
                translationY = mix(from.top, to.top, t) - from.top
                scaleX = mix(from.width, to.width, t) / from.width.coerceAtLeast(1f)
                scaleY = mix(from.height, to.height, t) / from.height.coerceAtLeast(1f)
                val arc = sin((PI * v).toFloat()).coerceAtLeast(0f)
                rotationX = -12f * arc
                cameraDistance = 14f * density.density
                shape = RoundedCornerShape(mix(22f, 13f, t).dp)
                clip = true
                shadowElevation = 14.dp.toPx() * arc
            },
    ) {
        ArtworkImage(
            art,
            Modifier.fillMaxSize(),
            corner = 20.dp,
            seed = track.album.ifBlank { track.title },
            glyph = CodaIcons.MusicNote,
            glyphSize = 56.dp,
        )
    }
}

/** One song's colours for the backdrop: its wash bitmap, palette and blurred flag. */
@Immutable
private data class BackdropWash(val art: ImageBitmap?, val palette: ArtPalette?, val blurred: Boolean)

/**
 * The artwork-coloured backdrop of Now Playing, Lyrics and the Queue.
 *
 * It draws the tiny wash copy of the cover stretched over the whole area (a smooth blurred
 * colour field with no live blur effect), over a matching palette gradient, with soft
 * shade at the top and bottom so white text reads. When the song changes the old colours
 * fade under the new ones while the cover slides, so the backdrop never snaps or flashes
 * black. It is the same artwork colour from the first frame of the open drag.
 */
@Composable
private fun NowPlayingBackdrop(
    wash: ImageBitmap?,
    palette: ArtPalette?,
    blurred: Boolean,
    modifier: Modifier = Modifier,
) {
    val current = BackdropWash(wash, palette, blurred)
    var shown by remember { mutableStateOf(current) }
    var leaving by remember { mutableStateOf<BackdropWash?>(null) }
    val fade = remember { Animatable(1f) }
    LaunchedEffect(current) {
        if (current == shown) return@LaunchedEffect
        val hadContent = shown.art != null || shown.palette != null
        leaving = if (hadContent) shown else null
        shown = current
        if (hadContent) {
            fade.snapTo(0f)
            fade.animateTo(1f, tween(CodaMotion.SLOW + 40, easing = CodaMotion.Ease))
            leaving = null
        } else {
            fade.snapTo(1f)
        }
    }
    Box(modifier) {
        leaving?.let { prev -> BackdropLayer(prev.art, prev.palette, prev.blurred, Modifier.matchParentSize()) }
        BackdropLayer(shown.art, shown.palette, shown.blurred, Modifier.matchParentSize().graphicsLayer { alpha = fade.value })
    }
}

/** One song's backdrop colours: palette gradient, stretched wash cover, and soft shade. */
@Composable
private fun BackdropLayer(art: ImageBitmap?, palette: ArtPalette?, blurred: Boolean, modifier: Modifier = Modifier) {
    val primary = palette?.primary ?: Color(0xFF5B4A8A)
    val secondary = palette?.secondary ?: Color(0xFF33264F)
    val base = palette?.base ?: Color(0xFF171226)
    Box(modifier) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to primary, 0.52f to secondary, 1f to lerp(secondary, base, 0.55f)),
            ),
        )
        if (art != null && blurred) {
            Image(
                bitmap = art,
                contentDescription = null,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = 1.25f
                    scaleY = 1.25f
                },
                contentScale = ContentScale.Crop,
            )
        }
        // Soft dark shade so white text reads on bright covers too; the top is a little
        // deeper for the status bar and header, the bottom for the controls.
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.22f)))
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.46f),
                    0.15f to Color.Black.copy(alpha = 0.24f),
                    0.32f to Color.Transparent,
                    0.72f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.34f),
                ),
            ),
        )
    }
}
