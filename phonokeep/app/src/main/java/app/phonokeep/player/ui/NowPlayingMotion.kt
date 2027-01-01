package app.phonokeep.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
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
 * The player page bends into the lyrics page with a shared cover: the big cover flies,
 * tilts and shrinks into the lyrics header cover while the player controls fade and the
 * lyrics rise in. Lyrics and queue cross-dissolve over the same backdrop, the outgoing
 * page staying faintly visible beneath the incoming one. Back from lyrics or the queue
 * fades the player in over the page that is leaving, and the player is live at once.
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
    // Two finger-driven values: the player page bending into lyrics, and the queue fading
    // in over whichever page is below it.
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
    // Bottom edge of the band that can start a close drag, per page, in root px.
    var playerBand by remember { mutableFloatStateOf(0f) }
    var lyricsBand by remember { mutableFloatStateOf(0f) }
    var queueBand by remember { mutableFloatStateOf(0f) }

    // A page restored with the screen (a rotation, or a lyrics search hit) opens at rest.
    var restored by remember { mutableStateOf(false) }
    SideEffect {
        if (!restored) {
            restored = true
            if (mode == NowPlayingMode.Lyrics || mode == NowPlayingMode.Queue) lyricsMorph.jumpTo(1f)
            if (mode == NowPlayingMode.Queue) queueFade.jumpTo(1f)
        }
    }

    val settleLyrics: (Boolean, Float) -> Unit = { open, velocity ->
        val spec = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 380f, visibilityThreshold = 0.001f)
        lyricsMorph.launch { animateTo(if (open) 1f else 0f, spec, initialVelocity = velocity, range = 0f..1f) }
    }
    val openPage: (NowPlayingMode) -> Unit = { target ->
        if (target != NowPlayingMode.Player) {
            if (wide) {
                mode = target
            } else when (target) {
                NowPlayingMode.Lyrics -> {
                    val fromQueue = mode == NowPlayingMode.Queue
                    mode = NowPlayingMode.Lyrics
                    if (fromQueue) {
                        // Queue melts away downward onto Lyrics.
                        queueFade.launch { animateTo(0f, tween(CodaMotion.NORMAL, easing = CodaMotion.Ease), range = 0f..1f) }
                    } else if (lyricsMorph.value < 0.999f) {
                        lyricsMorph.launch { animateTo(1f, tween(CodaMotion.SLOW + 60, easing = CodaMotion.Ease), range = 0f..1f) }
                    }
                }
                NowPlayingMode.Queue -> {
                    val fromLyrics = mode == NowPlayingMode.Lyrics || lyricsMorph.value > 0.5f
                    mode = NowPlayingMode.Queue
                    queueFade.jumpTo(0f)
                    val duration = if (fromLyrics) CodaMotion.NORMAL else CodaMotion.SLOW - 40
                    queueFade.launch { animateTo(1f, tween(duration, easing = CodaMotion.Ease), range = 0f..1f) }
                }
                else -> {}
            }
        }
    }
    val closePage: () -> Unit = {
        if (mode != NowPlayingMode.Player) {
            // The player becomes the live page at once; the page that is leaving stays
            // beneath it as a still picture while the player fades in over the top.
            val fromQueue = queueFade.value > 0.001f
            val fromLyrics = lyricsMorph.value > 0.001f
            mode = NowPlayingMode.Player
            if (!wide) {
                if (fromQueue) {
                    if (fromLyrics) lyricsMorph.jumpTo(0f)
                    queueFade.launch {
                        animateTo(0f, tween(CodaMotion.NORMAL + 40, easing = CodaMotion.Ease), range = 0f..1f)
                    }
                } else if (fromLyrics) {
                    lyricsMorph.launch {
                        animateTo(0f, tween(CodaMotion.NORMAL + 60, easing = CodaMotion.Ease), range = 0f..1f)
                    }
                }
            } else {
                lyricsMorph.jumpTo(0f)
                queueFade.jumpTo(0f)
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
    val onPlayerBand = remember { { rect: Rect -> playerBand = rect.bottom } }
    val onLyricsBand = remember { { rect: Rect -> lyricsBand = rect.bottom } }
    val onQueueBand = remember { { rect: Rect -> queueBand = rect.bottom } }
    // The real covers step aside while the shared cover flies between their places.
    val coverAlpha = remember(lyricsMorph) {
        {
            val v = lyricsMorph.value.coerceIn(0f, 1f)
            if (v <= 0.02f || v >= 0.98f) 1f else 0f
        }
    }
    val lyricsEntryLift = remember(lyricsMorph, density) {
        {
            val left = 1f - lyricsMorph.value.coerceIn(0f, 1f)
            left * left * with(density) { 46.dp.toPx() }
        }
    }
    val queueEntryLift = remember(queueFade, density) {
        { (1f - queueFade.value.coerceIn(0f, 1f)) * with(density) { 24.dp.toPx() } }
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

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged {
                rootSize = it
                pageH = it.height
                morph.travelPx = it.height.toFloat()
            }
            // Portrait Lyrics and Queue sit over scrolling lists, so their top-band drag is
            // read on the initial pass before a list can take it: drag down closes the player,
            // and on the Queue header drag up still bends into Lyrics.
            .pointerInput(mode, wide, morph) {
                if (wide || mode == NowPlayingMode.Player) return@pointerInput
                val tracker = VelocityTracker()
                val touchSlop = viewConfiguration.touchSlop
                fun lyricsTravel(): Float = (pageH.toFloat() * 0.42f).coerceAtLeast(1f)
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val band = if (mode == NowPlayingMode.Lyrics) lyricsBand else queueBand
                    if (band <= 0f || down.position.y > band) return@awaitEachGesture
                    tracker.resetTracking()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    var lastX = down.position.x
                    var lastY = down.position.y
                    var totalX = 0f
                    var totalY = 0f
                    var target = 0
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        val dx = ch.position.x - lastX
                        val dy = ch.position.y - lastY
                        lastX = ch.position.x
                        lastY = ch.position.y
                        if (target == 0) {
                            totalX += dx
                            totalY += dy
                            if (abs(totalX) > touchSlop && abs(totalX) >= abs(totalY)) break
                            if (abs(totalY) > touchSlop) {
                                target = when {
                                    totalY < 0f && mode == NowPlayingMode.Queue -> -1
                                    totalY > 0f -> 1
                                    else -> 2
                                }
                                if (target == 2) break
                                if (target == 1) morph.beginDrag()
                                // Carry the travel already made past the slop.
                                if (target == -1) lyricsMorph.dragBy(-totalY / lyricsTravel(), 0f..1f) else morph.dragByPx(-totalY)
                                tracker.addPosition(ch.uptimeMillis, ch.position)
                                ch.consume()
                            }
                        } else if (target == -1) {
                            ch.consume()
                            tracker.addPosition(ch.uptimeMillis, ch.position)
                            lyricsMorph.dragBy(-dy / lyricsTravel(), 0f..1f)
                        } else if (target == 1 && (dy < 0f || morph.progress < 1f)) {
                            ch.consume()
                            tracker.addPosition(ch.uptimeMillis, ch.position)
                            morph.dragByPx(-dy)
                        }
                    }
                    when (target) {
                        -1 -> {
                            val vy = tracker.calculateVelocity().y
                            val open = lyricsMorph.value > 0.30f || vy < -flingAt
                            if (open) {
                                CodaHaptics.gesture(hapticView)
                                openPageState.value(NowPlayingMode.Lyrics)
                            }
                            settleLyrics(open, -vy / lyricsTravel())
                        }
                        1 -> if (morph.dragging) {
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
                        else -> if (morph.dragging) {
                            morph.endDrag()
                            morph.settle(open = true)
                        }
                    }
                }
            }
            .pointerInput(mode, wide, morph) {
                val tracker = VelocityTracker()
                fun lyricsTravel(): Float = (pageH.toFloat() * 0.42f).coerceAtLeast(1f)
                // The top band that can start a close drag for the player page.
                fun closeBand(): Float = playerBand
                // Player page and wide layout: drag up bends into Lyrics where that gesture
                // exists; drag down pulls the card to the pill from the top band (anywhere
                // in the wide layout). Scrollable lists and handles still take their own drags.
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
                                    dragAmount < 0f && !wide -> -1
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
                                if (mode == NowPlayingMode.Queue) openPageState.value(NowPlayingMode.Lyrics) else mode = NowPlayingMode.Lyrics
                            }
                            settleLyrics(open, -vy / lyricsTravel())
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
                        if (target == -1) settleLyrics(lyricsMorph.value > 0.5f, 0f)
                        if (morph.dragging) {
                            morph.endDrag()
                            morph.settle(open = true)
                        }
                    },
                )
            },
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
                rootWidth = (rootSize.width.takeIf { it > 0 } ?: hapticView.width).toFloat(),
                rootHeight = (rootSize.height.takeIf { it > 0 } ?: hapticView.height).toFloat(),
                playerCover = playerCover,
                lyricCover = lyricCover,
                onPlayerCover = onPlayerCover,
                onLyricCover = onLyricCover,
                coverAlpha = coverAlpha,
                lyricsEntryLift = lyricsEntryLift,
                queueEntryLift = queueEntryLift,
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
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val m = morph.progress.coerceIn(0f, 1f)
                    val t = smooth(0.25f, 0.88f, m)
                    alpha = t
                    translationY = (1f - t) * 18.dp.toPx()
                },
            ) {
                PlayerBody(
                    controller = controller,
                    track = track,
                    mode = mode,
                    wide = true,
                    holdSwipe = false,
                    onOpenLyrics = onOpenLyrics,
                    onOpenQueue = onOpenQueue,
                    onClosePage = onClosePage,
                    onCoverBounds = onPlayerCover,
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
 * and the queue, with the cover shared between the player and the lyrics header.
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
    rootWidth: Float,
    rootHeight: Float,
    playerCover: Rect,
    lyricCover: Rect,
    onPlayerCover: (Rect) -> Unit,
    onLyricCover: (Rect) -> Unit,
    coverAlpha: () -> Float,
    lyricsEntryLift: () -> Float,
    queueEntryLift: () -> Float,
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
        derivedStateOf {
            (mode == NowPlayingMode.Lyrics || lyricsMorph.value > 0.001f) &&
                (mode != NowPlayingMode.Queue || queueFade.value < 0.999f) &&
                (mode != NowPlayingMode.Player || queueFade.value <= 0.001f)
        }
    }
    val queuePresent by remember(mode) {
        derivedStateOf { mode == NowPlayingMode.Queue || queueFade.value > 0.001f }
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
    val coverFlying by remember(playerCover, lyricCover) {
        derivedStateOf {
            val v = lyricsMorph.value
            v > 0.001f && v < 0.999f && playerCover.width > 0f && lyricCover.width > 0f
        }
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
            // Player page: the live bottom page. While Lyrics or Queue is on top, the
            // player stays below at full alpha; while the player is the live page, it
            // sits above a leaving ghost and fades in over it as the ghost fades out.
            Box(
                Modifier
                    .fillMaxSize()
                    .zIndex(if (mode == NowPlayingMode.Player) 2f else 0f)
                    .then(if (mode != NowPlayingMode.Player) Modifier.clearAndSetSemantics {} else Modifier)
                    .then(if (mode == NowPlayingMode.Player) Modifier.pointerInput(Unit) {
                        awaitPointerEventScope { while (true) awaitPointerEvent() }
                    } else Modifier)
                    .graphicsLayer {
                        val m = morph.progress.coerceIn(0f, 1f)
                        val t = smooth(0.25f, 0.88f, m)
                        val l = lyricsMorph.value.coerceIn(0f, 1f)
                        val q = queueFade.value.coerceIn(0f, 1f)
                        val covered = if (mode == NowPlayingMode.Player || mode == NowPlayingMode.Queue) maxOf(l, q) else l
                        // A covering page fades out with the card on the way back to the pill;
                        // the player beneath it must not fade back in under that page.
                        val fade = smooth(0.12f, 0.88f, covered)
                        alpha = t * (1f - fade)
                        translationY = (1f - t) * 18.dp.toPx() + fade * 12.dp.toPx()
                    },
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
                    onCoverBounds = onPlayerCover,
                    // The docked cover is the player cover while the card moves; the real one waits.
                    coverAlpha = { if (morph.progress < 0.999f) 0f else coverAlpha() },
                    onDragBand = onPlayerDragBand,
                )
            }
            // Lyrics page: fades and rises in behind the shared cover. While the queue
            // fades in over it, lyrics stay drawn beneath as the ghost the queue melts through;
            // once the queue has fully arrived they leave the drawing. While the player is
            // live and lyrics are leaving, lyrics stay still and opaque beneath the player.
            if (lyricsPresent) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .zIndex(1f)
                        .then(if (mode != NowPlayingMode.Lyrics) Modifier.clearAndSetSemantics {} else Modifier)
                        .graphicsLayer {
                            val l = lyricsMorph.value.coerceIn(0f, 1f)
                            val t = smooth(0.25f, 0.88f, morph.progress.coerceIn(0f, 1f))
                            alpha = if (mode == NowPlayingMode.Player) 1f else smooth(0.12f, 0.88f, l) * t
                        }
                        .then(if (mode == NowPlayingMode.Lyrics) Modifier.pointerInput(Unit) {
                            awaitPointerEventScope { while (true) awaitPointerEvent() }
                        } else Modifier),
                ) {
                    LyricsBody(
                        controller = controller,
                        track = track,
                        coverArt = coverArt,
                        onBack = onClosePage,
                        onCoverBounds = onLyricCover,
                        // The docked cover is the lyrics header cover while the card moves.
                        coverAlpha = { if (morph.progress < 0.999f) 0f else coverAlpha() },
                        entryLift = lyricsEntryLift,
                        onDragBand = onLyricsDragBand,
                    )
                }
            }
            // The cover in flight between the player and the lyrics header.
            if (coverFlying) {
                SharedCoverMorph(coverArt, track, playerCover, lyricCover) { lyricsMorph.value }
            }
            // Queue page: cross-dissolves over the page below and rises softly into place.
            // While the player is live and the queue is leaving, the queue stays opaque
            // beneath the player as the player fades in over it.
            if (queuePresent) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .zIndex(if (mode == NowPlayingMode.Player) 1.5f else 2f)
                        .then(if (mode != NowPlayingMode.Queue) Modifier.clearAndSetSemantics {} else Modifier)
                        .graphicsLayer {
                            queueFade.value.coerceIn(0f, 1f).let { q ->
                                val t = smooth(0.25f, 0.88f, morph.progress.coerceIn(0f, 1f))
                                alpha = if (mode == NowPlayingMode.Player) 1f else q * t
                                translationY = if (mode == NowPlayingMode.Player) 0f else (1f - q) * 18.dp.toPx()
                            }
                        }
                        .then(if (mode == NowPlayingMode.Queue) Modifier.pointerInput(Unit) {
                            awaitPointerEventScope { while (true) awaitPointerEvent() }
                        } else Modifier),
                ) {
                    QueueBody(
                        controller = controller,
                        onClose = onClosePage,
                        entryLift = queueEntryLift,
                        onDragBand = onQueueDragBand,
                    )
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
