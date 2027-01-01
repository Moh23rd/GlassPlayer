package app.phonokeep.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.phonokeep.player.data.Track
import app.phonokeep.player.player.PlayerController
import app.phonokeep.player.settings.AppSettings
import app.phonokeep.player.ui.theme.CodaType
import app.phonokeep.player.ui.theme.sized
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/** Share of a value between [a] and [b] at [t], unclamped. */
private fun mix(a: Float, b: Float, t: Float): Float = a + (b - a) * t

/** Smooth step between [edge0] and [edge1]. */
private fun smooth(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Full-screen Now Playing layer with the motion of one continuous surface.
 *
 * The mini player grows into the full player: its card rises from the pill's own place
 * and height, the pill's content hands over to the player page, and the card's corners
 * open out to the screen. The player page then bends into the lyrics page with a shared
 * cover: the big cover flies, tilts and shrinks into the lyrics header cover while the
 * player controls fade and the lyrics rise in. Lyrics and queue cross-dissolve over the
 * same backdrop, the outgoing page staying faintly visible beneath the incoming one.
 *
 * One finger drives the player sheet and the lyrics morph one-to-one, so either motion
 * can be taken over, reversed or let go mid-way.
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
    val palette = rememberPalette(track)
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
    val closeAt = with(density) { 110.dp.toPx() }
    val flingAt = with(density) { 700.dp.toPx() }
    val switchDownPx = with(density) { 24.dp.toPx() }
    val queueSwipePx = with(density) { 56.dp.toPx() }
    val queueHeaderBottom = with(density) { (statusBarHeight() + 120.dp).toPx() }
    var playerCover by remember { mutableStateOf(Rect.Zero) }
    var lyricCover by remember { mutableStateOf(Rect.Zero) }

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

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged {
                rootSize = it
                pageH = it.height
                morph.travelPx = it.height.toFloat()
            }
            .pointerInput(mode, wide, morph) {
                val tracker = VelocityTracker()
                val touchSlop = viewConfiguration.touchSlop
                fun lyricsTravel(): Float = (pageH.toFloat() * 0.42f).coerceAtLeast(1f)
                when {
                    // Player: drag down to close the sheet, drag up to bend into Lyrics.
                    mode == NowPlayingMode.Player -> {
                        var target = 0
                        detectVerticalDragGestures(
                            onDragStart = { tracker.resetTracking(); target = 0 },
                            onVerticalDrag = { change, dragAmount ->
                                if (target == 0) {
                                    target = if (dragAmount < 0f && !wide) -1 else 1
                                    if (target == 1) morph.beginDrag()
                                }
                                if (target == -1) {
                                    change.consume()
                                    tracker.addPosition(change.uptimeMillis, change.position)
                                    lyricsMorph.dragBy(-dragAmount / lyricsTravel(), 0f..1f)
                                } else if (morph.dragging && (dragAmount > 0f || morph.progress < 1f)) {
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
                                    settleLyrics(open, -vy / lyricsTravel())
                                } else if (morph.dragging) {
                                    val velocityY = tracker.calculateVelocity().y
                                    val travel = morph.travelPx.coerceAtLeast(1f)
                                    val pulled = (1f - morph.progress) * travel
                                    if (pulled > closeAt || velocityY > flingAt) {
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
                    }
                    // Lyrics: a downward swipe on the page slips over to the queue.
                    mode == NowPlayingMode.Lyrics && !wide -> {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            tracker.resetTracking()
                            tracker.addPosition(down.uptimeMillis, down.position)
                            var lastY = down.position.y
                            var totalY = 0f
                            var armed = false
                            var switched = false
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                val dx = ch.position.x - down.position.x
                                totalY += ch.position.y - lastY
                                lastY = ch.position.y
                                if (!armed) {
                                    // Upward drags belong to the lyrics list, sideways drags to nothing here.
                                    if (abs(dx) > touchSlop) break
                                    if (totalY > touchSlop) {
                                        armed = true
                                    } else if (totalY < -touchSlop) {
                                        break
                                    }
                                }
                                if (armed) {
                                    ch.consume()
                                    if (!switched && totalY > switchDownPx) {
                                        switched = true
                                        CodaHaptics.tick(hapticView)
                                        openPageState.value(NowPlayingMode.Queue)
                                        break
                                    }
                                }
                            }
                        }
                    }
                    // Queue: a swipe on the header goes up to Lyrics, down back to the player.
                    mode == NowPlayingMode.Queue && !wide -> {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            if (down.position.y > queueHeaderBottom) return@awaitEachGesture
                            tracker.resetTracking()
                            tracker.addPosition(down.uptimeMillis, down.position)
                            var lastY = down.position.y
                            var totalY = 0f
                            var decided = false
                            var rejected = false
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                if (abs(ch.position.x - down.position.x) > touchSlop) {
                                    rejected = true
                                    break
                                }
                                totalY += ch.position.y - lastY
                                lastY = ch.position.y
                                if (!decided) {
                                    if (abs(totalY) > touchSlop) decided = true
                                }
                                if (decided) ch.consume()
                                tracker.addPosition(ch.uptimeMillis, ch.position)
                            }
                            if (!rejected && decided) {
                                val vy = tracker.calculateVelocity().y
                                if (totalY < -queueSwipePx || vy < -flingAt) {
                                    CodaHaptics.tick(hapticView)
                                    openPageState.value(NowPlayingMode.Lyrics)
                                } else if (totalY > queueSwipePx || vy > flingAt) {
                                    closePageState.value()
                                }
                            }
                        }
                    }
                }
            },
    ) {
        // Scrim over the pages behind: it fades with the player sheet.
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                alpha = 0.45f * morph.progress.coerceIn(0f, 1f)
            }.background(Color.Black),
        )
        if (wide) {
            WidePlayerSheet(controller, track, mode, backdropArt, palette, morph, pageH, onOpenLyrics, onOpenQueue, onClosePage)
        } else {
            PortraitPlayerSheet(
                controller = controller,
                track = track,
                mode = mode,
                backdropArt = backdropArt,
                coverArt = coverArt,
                palette = palette,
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
            )
        }
    }
}

/** Landscape/tablet: the sheet still rises over the app; the page sits in the side pane. */
@Composable
private fun WidePlayerSheet(
    controller: CodaController,
    track: Track,
    mode: NowPlayingMode,
    backdropArt: ImageBitmap?,
    palette: ArtPalette?,
    morph: PlayerMorph,
    pageH: Int,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onClosePage: () -> Unit,
) {
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            val p = morph.progress.coerceIn(0f, 1f)
            translationY = (1f - p) * pageH
            shape = RoundedCornerShape(28.dp.toPx() * (1f - p))
            clip = p < 0.999f
            shadowElevation = 28.dp.toPx() * (1f - p)
        }.background(Color(0xFF0A0610)),
    ) {
        BlurBackdrop(
            backdropArt,
            palette,
            Modifier.matchParentSize(),
            blurred = mode != NowPlayingMode.Lyrics || AppSettings.lyricsDisplayState.backdropBlur,
        )
        PlayerBody(
            controller = controller,
            track = track,
            mode = mode,
            wide = true,
            holdSwipe = false,
            onOpenLyrics = onOpenLyrics,
            onOpenQueue = onOpenQueue,
            onClosePage = onClosePage,
        )
    }
}

/**
 * Portrait: one card that grows from the mini player pill, holding the player, the lyrics
 * and the queue, with the cover shared between the player and the lyrics header.
 */
@Composable
private fun PortraitPlayerSheet(
    controller: CodaController,
    track: Track,
    mode: NowPlayingMode,
    backdropArt: ImageBitmap?,
    coverArt: ImageBitmap?,
    palette: ArtPalette?,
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
) {
    val density = LocalDensity.current
    val w = rootWidth.coerceAtLeast(1f)
    val h = rootHeight.coerceAtLeast(1f)
    val p = morph.progress.coerceIn(0f, 1f)
    val mini = morph.miniBounds
    val hasMini = mini.width > 0f && mini.height > 0f
    val bottomEase = smooth(0.45f, 1f, p)
    val fallbackInset = with(density) { 12.dp.toPx() }
    val miniLeft = if (hasMini) mini.left else fallbackInset
    val miniBottom = if (hasMini) mini.bottom else h - with(density) { 80.dp.toPx() }
    val inset = miniLeft * (1f - p)
    val top = if (hasMini) mix(mini.top, 0f, p) else (1f - p) * h
    val bottom = mix(miniBottom, h, bottomEase)
    val corner = mix(if (hasMini) mini.height * 0.5f else with(density) { 31.dp.toPx() }, 0f, p)
    val boxW = (w - inset * 2f).coerceAtLeast(1f)
    val boxH = (bottom - top).coerceAtLeast(1f)
    val boxWDp = with(density) { boxW.toDp() }
    val boxHDp = with(density) { boxH.toDp() }

    Box(Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .offset { IntOffset(inset.roundToInt(), top.roundToInt()) }
                .width(boxWDp)
                .height(boxHDp)
                .graphicsLayer {
                    val now = morph.progress.coerceIn(0f, 1f)
                    shape = RoundedCornerShape(mix(if (hasMini) mini.height * 0.5f else corner, 0f, now))
                    clip = now < 0.999f
                    shadowElevation = 24.dp.toPx() * (1f - now)
                }
                .background(Color(0xFF0A0610)),
        ) {
            // Full-screen workspace, kept at one size and pinned to the screen's own
            // top-left, so the pages inside never reflow or shift while the card around
            // them grows or shrinks; the card simply reveals more of it.
            Box(
                modifier = Modifier.layout { measurable, constraints ->
                    val fullW = w.roundToInt().coerceAtLeast(1)
                    val fullH = h.roundToInt().coerceAtLeast(1)
                    val placeable = measurable.measure(Constraints.fixed(fullW, fullH))
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.place(-inset.roundToInt(), -top.roundToInt())
                    }
                },
            ) {
                // Shared blurred backdrop: stays still through player and lyrics.
                BlurBackdrop(
                    backdropArt,
                    palette,
                    Modifier.matchParentSize().graphicsLayer {
                        alpha = smooth(0.05f, 0.8f, morph.progress.coerceIn(0f, 1f))
                    },
                    blurred = true,
                )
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
                            val t = smooth(0.30f, 0.92f, m)
                            val l = lyricsMorph.value.coerceIn(0f, 1f)
                            val q = queueFade.value.coerceIn(0f, 1f)
                            val covered = if (mode == NowPlayingMode.Player || mode == NowPlayingMode.Queue) maxOf(l, q) else l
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
                        coverAlpha = coverAlpha,
                    )
                }
                // Lyrics page: fades and rises in behind the shared cover. While the queue
                // fades in over it, lyrics stay drawn beneath as the ghost the queue melts through;
                // once the queue has fully arrived they leave the drawing. While the player is
                // live and lyrics are leaving, lyrics stay still and opaque beneath the player.
                if ((mode == NowPlayingMode.Lyrics || lyricsMorph.value > 0.001f) &&
                    (mode != NowPlayingMode.Queue || queueFade.value < 0.999f) &&
                    (mode != NowPlayingMode.Player || queueFade.value <= 0.001f)
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .zIndex(1f)
                            .then(if (mode != NowPlayingMode.Lyrics) Modifier.clearAndSetSemantics {} else Modifier)
                            .graphicsLayer {
                                val l = lyricsMorph.value.coerceIn(0f, 1f)
                                alpha = if (mode == NowPlayingMode.Player) 1f else smooth(0.12f, 0.88f, l)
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
                            coverAlpha = coverAlpha,
                            entryLift = lyricsEntryLift,
                        )
                    }
                }
                // The cover in flight between the player and the lyrics header.
                val lv = lyricsMorph.value.coerceIn(0f, 1f)
                if (lv > 0.001f && lv < 0.999f && playerCover.width > 0f && lyricCover.width > 0f) {
                    SharedCoverMorph(coverArt, track, playerCover, lyricCover, lv)
                }
                // Queue page: cross-dissolves over the page below and rises softly into place.
                // While the player is live and the queue is leaving, the queue stays opaque
                // beneath the player as the player fades in over it.
                if (mode == NowPlayingMode.Queue || queueFade.value > 0.001f) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .zIndex(if (mode == NowPlayingMode.Player) 1.5f else 2f)
                            .then(if (mode != NowPlayingMode.Queue) Modifier.clearAndSetSemantics {} else Modifier)
                            .graphicsLayer {
                                queueFade.value.coerceIn(0f, 1f).let { q ->
                                    alpha = if (mode == NowPlayingMode.Player) 1f else q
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
                        )
                    }
                }
            }
            // The mini player's own row rides the bottom of the card while it opens, then
            // hands over to the player page inside it.
            if (p < 0.999f && hasMini) {
                val rowAlpha = 1f - smooth(0.28f, 0.62f, p)
                if (rowAlpha > 0.001f) {
                    Box(
                        Modifier
                            .align(Alignment.BottomStart)
                            .offset { IntOffset((miniLeft - inset).roundToInt(), 0) }
                            .width(with(density) { mini.width.toDp() })
                            .height(with(density) { mini.height.toDp() })
                            .clearAndSetSemantics {}
                            .graphicsLayer { alpha = rowAlpha },
                    ) {
                        MiniMorphRow(controller.player, track)
                    }
                }
            }
        }
    }
}

/** The mini player content drawn inside the growing card: cover, title, play and next. */
@Composable
private fun MiniMorphRow(player: PlayerController, track: Track) {
    val art = rememberTrackArt(track, 128)
    Row(
        modifier = Modifier.fillMaxSize().padding(start = 8.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ArtworkImage(
            art,
            Modifier.size(46.dp),
            corner = 14.dp,
            seed = track.album.ifBlank { track.title },
            glyph = CodaIcons.MusicNote,
            glyphSize = 19.dp,
        )
        Column(Modifier.weight(1f)) {
            CodaText(track.title, style = CodaType.CardTitle.sized(15f), color = Color.White, maxLines = 1)
            CodaText(track.artist.ifBlank { "Unknown artist" }, style = CodaType.Secondary, color = Color.White.copy(alpha = 0.78f), maxLines = 1)
        }
        CodaIcon(if (player.isPlaying) CodaFilledIcons.Pause else CodaFilledIcons.Play, Color.White, size = 24.dp)
        CodaIcon(CodaIcons.Next, Color.White, size = 19.dp)
    }
}

/**
 * The cover shared by the player page and the lyrics header. It flies between the two
 * rectangles, tilting back in 3D and softening its shadow through the middle of the move,
 * then lands flat and square in the other place.
 */
@Composable
private fun SharedCoverMorph(
    art: ImageBitmap?,
    track: Track,
    from: Rect,
    to: Rect,
    p: Float,
) {
    val density = LocalDensity.current
    val t = smooth(0.03f, 0.95f, p)
    val x = mix(from.left, to.left, t)
    val y = mix(from.top, to.top, t)
    val w = mix(from.width, to.width, t)
    val h = mix(from.height, to.height, t)
    val corner = mix(22f, 13f, t)
    val arc = sin((PI * p).toFloat()).coerceAtLeast(0f)
    Box(
        modifier = Modifier
            .zIndex(3f)
            .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
            .size(with(density) { w.toDp() }, with(density) { h.toDp() })
            .graphicsLayer {
                rotationX = -16f * arc
                cameraDistance = 14f * density.density
                val s = 1f + 0.02f * arc
                scaleX = s
                scaleY = s
                shape = RoundedCornerShape(corner.dp)
                clip = true
                shadowElevation = 20.dp.toPx() * arc
            },
    ) {
        ArtworkImage(
            art,
            Modifier.fillMaxSize(),
            corner = corner.dp,
            seed = track.album.ifBlank { track.title },
            glyph = CodaIcons.MusicNote,
            glyphSize = mix(72f, 22f, t).dp,
        )
    }
}
