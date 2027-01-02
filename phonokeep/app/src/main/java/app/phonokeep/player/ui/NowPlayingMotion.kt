package app.phonokeep.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.phonokeep.player.data.Track
import app.phonokeep.player.player.PlayerController
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType
import app.phonokeep.player.ui.theme.sized
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------
// Motion values of Now Playing, taken from Mochy's flagship player.
// ---------------------------------------------------------------------------

internal object NpMotion {
    /** Standard ease in-out of the page fades. */
    val Standard = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

    /** The spatial spring of a page arriving. */
    val Arrive = spring<Float>(dampingRatio = 1.06f, stiffness = 350f, visibilityThreshold = 0.001f)

    /** A page that springs back after a short pull: a touch of bounce, like a light sheet. */
    val SnapBack = spring<Float>(dampingRatio = 0.86f, stiffness = 420f, visibilityThreshold = 0.5f)

    /** Fade of a page on its way in. */
    fun enterFade(into: NowPlayingMode): FiniteAnimationSpec<Float> = tween(
        durationMillis = when (into) {
            NowPlayingMode.Lyrics -> 180
            NowPlayingMode.Queue -> 300
            NowPlayingMode.Player -> 220
        },
        easing = Standard,
    )

    /** Share of the page height a finger must pull before the page goes back to the player. */
    const val PAGE_PULL_COMMIT = 0.26f

    /** Finger speed in dp/s that sends a lightly pulled page back to the player. */
    const val PAGE_FLING_DP = 650f

    /** Finger speed in dp/s that closes the player from a short pull on its page. */
    const val PLAYER_FLING_DP = 300f

    /** Share of the screen height a finger must pull before the player closes. */
    const val PLAYER_PULL_COMMIT = 0.30f
}

/** Share of a value between [a] and [b] at [t], unclamped. */
private fun mix(a: Float, b: Float, t: Float): Float = a + (b - a) * t

/** Smooth step between [edge0] and [edge1]. */
private fun smooth(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** Where the moving player card sits on the screen at this moment, in px. */
private class CardSpec(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val corner: Float,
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
    val fallbackInset = with(density) { 24.dp.toPx() }
    val miniLeft = if (hasMini) mini.left else fallbackInset
    val miniBottom = if (hasMini) mini.bottom else h - with(density) { 140.dp.toPx() }
    val miniTop = if (hasMini) mini.top else miniBottom - with(density) { 64.dp.toPx() }
    val pill = if (hasMini) mini.height * 0.5f else with(density) { 32.dp.toPx() }
    val left = miniLeft * (1f - p)
    val top = miniTop * (1f - p)
    val bottom = mix(miniBottom, h, p)
    val corner = pill * (1f - p)
    val elevation = with(density) { 24.dp.toPx() } * (1f - p)
    return CardSpec(left, top, (w - left * 2f).coerceAtLeast(1f), (bottom - top).coerceAtLeast(1f), corner, elevation)
}

/** Soft shadow under the moving card, on an empty layer of its own. */
@Composable
private fun CardShadow(morph: PlayerMorph, w: Float, h: Float) {
    val density = LocalDensity.current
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
                shape = RoundedCornerShape(spec.corner)
                shadowElevation = spec.elevation
                clip = true
            },
    )
}

/** Clips the full-screen card workspace to its moving outline at draw time. */
private fun Modifier.cardOutline(morph: PlayerMorph, w: Float, h: Float): Modifier = drawWithContent {
    val spec = cardSpec(morph, this, w, h)
    val r = CornerRadius(spec.corner, spec.corner)
    val outline = Path().apply {
        addRoundRect(
            RoundRect(
                left = spec.left,
                top = spec.top,
                right = spec.left + spec.width,
                bottom = spec.top + spec.height,
                topLeftCornerRadius = r,
                topRightCornerRadius = r,
                bottomRightCornerRadius = r,
                bottomLeftCornerRadius = r,
            ),
        )
    }
    clipPath(outline) { this@drawWithContent.drawContent() }
}

/**
 * Full-screen Now Playing layer: Mochy's flagship player.
 *
 * Opening: the mini player grows into the full player on one progress value. The card's
 * outline moves from the pill's own rect to the full screen, the ambient backdrop fades
 * in, the cover docks from the pill into its full-bleed place, the transport buttons fly
 * from the pill into the big row, and the content fades in around them. Closing runs the
 * same motion back to the pill, from a drag or from a tap.
 *
 * Inside the card the player page, the lyrics page and the queue page share one stage.
 * A page grows out of the bottom card deck into the full screen while the cover shrinks
 * into the page header. On the wide layout the cover stays on the left and the pages take
 * the right panel.
 */
@Composable
fun NowPlayingOverlay(controller: CodaController, morph: PlayerMorph, modifier: Modifier = Modifier) {
    val track = controller.player.currentTrack
    var page by remember { mutableStateOf(NowPlayingResume.mode) }
    var drawnPage by remember { mutableStateOf(NowPlayingResume.mode) }
    val pageProgress = remember { Animatable(if (NowPlayingResume.mode == NowPlayingMode.Player) 0f else 1f) }
    val scope = rememberCoroutineScope()
    SideEffect { NowPlayingResume.mode = page }
    if (track == null) {
        LaunchedEffect(Unit) {
            delay(3000)
            if (controller.player.currentTrack == null) controller.showNowPlaying = false
        }
        return
    }
    val hapticView = LocalView.current
    val density = LocalDensity.current
    val statusPx = with(density) { statusBarHeight().toPx() }
    val player = controller.player

    // Colours for the ambient backdrop: the cover's tones, or a set from its palette.
    val toneArt = rememberTrackArt(track, 64)
    val coverArt = rememberTrackArt(track, 800)
    val loadedPalette = rememberPalette(track)
    val paletteArt = remember(toneArt) {
        toneArt?.let { runCatching { paletteFromBitmap(it.asAndroidBitmap()) }.getOrNull() }
    }
    val palette = loadedPalette ?: paletteArt
    val ambient = rememberAmbientColors()
    LaunchedEffect(ambient, track.id, toneArt, palette) {
        val tones = if (toneArt != null) ambientTonesFor(toneArt.asAndroidBitmap()) ?: tonesFromPalette(palette) else tonesFromPalette(palette)
        ambient.picture(tones, animate = true)
    }
    val ambientTime = rememberAmbientClock(running = controller.showNowPlaying || morph.progress > 0f)

    // Page motion: opening grows the page out of the deck, closing shrinks it back into it.
    LaunchedEffect(page) {
        val target = if (page == NowPlayingMode.Player) 0f else 1f
        if (page != NowPlayingMode.Player) drawnPage = page
        if (pageProgress.value != target) {
            pageProgress.animateTo(target, tween(durationMillis = if (target == 1f) 340 else 300, easing = CodaMotion.Ease))
        }
        if (page == NowPlayingMode.Player && pageProgress.value <= 0f) drawnPage = NowPlayingMode.Player
    }
    LaunchedEffect(track.id) {
        // A new song starts back on the player page.
        if (page != NowPlayingMode.Player) page = NowPlayingMode.Player
    }

    val likeBurst = remember { LikeBurstState() }
    SideEffect {
        likeBurst.slotProvider = {
            when {
                drawnPage == NowPlayingMode.Lyrics -> LikeSlot.LYRICS
                drawnPage == NowPlayingMode.Queue -> LikeSlot.QUEUE
                else -> LikeSlot.PLAYER
            }
        }
    }
    val flight = remember(morph) { TransportFlight { morph.progress } }

    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    val widePx = with(density) { 720.dp.toPx() }
    val wide by remember(statusPx, widePx) {
        derivedStateOf {
            val w = rootSize.width.toFloat()
            val h = (rootSize.height - statusPx).coerceAtLeast(1f)
            w > 0f && (w > h * 1.05f || w >= widePx)
        }
    }
    var deckRect by remember { mutableStateOf(Rect.Zero) }
    var titlePos by remember { mutableStateOf(Offset.Zero) }

    val modeNow = remember { { page } }
    val onClose: () -> Unit = remember(controller) { { controller.showNowPlaying = false } }

    // System Back goes a page at a time, back to the player first.
    BackHandler(enabled = page != NowPlayingMode.Player && controller.sheet == null) {
        page = NowPlayingMode.Player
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
    // to the pill it is only a picture, so the library under it takes touches at once.
    val live = controller.showNowPlaying || morph.dragging
    val rootHeight = rootSize.height.toFloat().coerceAtLeast(1f)
    val scale = density.density
    val flingDp = 12f * scale
    val pageFling = NpMotion.PAGE_FLING_DP * scale
    val playerFling = NpMotion.PLAYER_FLING_DP * scale
    val quickFlickAt = 900f * scale

    // The pill's own buttons fly out of the mini player while the sheet opens or closes.
    val colors = CodaTheme.colors
    val mini = morph.miniBounds
    LaunchedEffect(mini, colors.dark) {
        if (mini.width > 0f && mini.height > 0f) {
            val d = density.density
            val btn = 34f * d
            val gap = 10f * d
            val endPad = 10f * d
            val nextCx = mini.right - endPad - btn / 2f
            val playCx = nextCx - btn / 2f - gap - btn / 2f
            val cy = mini.top + mini.height / 2f
            flight.leaves = MiniButtons(
                previous = null,
                play = Offset(playCx, cy),
                next = Offset(nextCx, cy),
                playHeight = 22.dp,
                skipWidth = 24.dp,
                tint = colors.text,
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged {
                rootSize = it
                morph.travelPx = it.height.toFloat()
            }
            .then(
                if (live) {
                    Modifier
                        // An open page: the grabber band at the top pulls the page back down to the player.
                        .pointerInput(page, wide) {
                            if (wide || page == NowPlayingMode.Player) return@pointerInput
                            val tracker = VelocityTracker()
                            val touchSlop = viewConfiguration.touchSlop
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                val band = statusPx + 48.dp.toPx()
                                if (down.position.y > band) return@awaitEachGesture
                                if (pageProgress.value < 0.98f) return@awaitEachGesture
                                tracker.resetTracking()
                                tracker.addPosition(down.uptimeMillis, down.position)
                                var lastY = down.position.y
                                var totalX = 0f
                                var totalY = 0f
                                var pulling = false
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!ch.pressed) break
                                    val dy = ch.position.y - lastY
                                    lastY = ch.position.y
                                    if (!pulling) {
                                        totalX += abs(ch.position.x - down.position.x)
                                        totalY += dy
                                        if (totalY > touchSlop && totalY > totalX) {
                                            pulling = true
                                            tracker.addPosition(ch.uptimeMillis, ch.position)
                                            ch.consume()
                                        } else if (abs(totalY) > touchSlop || totalX > touchSlop) {
                                            break
                                        }
                                    } else {
                                        ch.consume()
                                        tracker.addPosition(ch.uptimeMillis, ch.position)
                                        val next = (pageProgress.value - dy / rootHeight).coerceIn(0f, 1f)
                                        scope.launch { pageProgress.snapTo(next) }
                                    }
                                }
                                if (pulling) {
                                    val vy = tracker.calculateVelocity().y
                                    val p = pageProgress.value
                                    val pulled = (1f - p) * rootHeight
                                    val far = pulled > rootHeight * NpMotion.PAGE_PULL_COMMIT || (pulled > flingDp && vy > quickFlickAt)
                                    if (far || vy > pageFling) {
                                        CodaHaptics.gesture(hapticView)
                                        page = NowPlayingMode.Player
                                    } else {
                                        scope.launch {
                                            pageProgress.animateTo(1f, NpMotion.SnapBack, initialVelocity = -vy / rootHeight)
                                        }
                                    }
                                }
                            }
                        }
                        // Player page (and the wide layout): a drag down pulls the card back to the pill.
                        .pointerInput(page, wide, morph) {
                            if (page != NowPlayingMode.Player) return@pointerInput
                            val tracker = VelocityTracker()
                            var target = 0
                            detectVerticalDragGestures(
                                onDragStart = { _ ->
                                    tracker.resetTracking()
                                    target = if (pageProgress.value < 0.05f) 1 else 0
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    if (target == 1 && (dragAmount > 0f || morph.progress < 1f)) {
                                        if (!morph.dragging) morph.beginDrag()
                                        change.consume()
                                        tracker.addPosition(change.uptimeMillis, change.position)
                                        morph.dragByPx(-dragAmount)
                                    }
                                },
                                onDragEnd = {
                                    if (target == 1 && morph.dragging) {
                                        val velocityY = tracker.calculateVelocity().y
                                        val travel = morph.travelPx.coerceAtLeast(1f)
                                        val pulled = (1f - morph.progress) * travel
                                        val quickFlick = pulled > flingDp && velocityY > quickFlickAt
                                        if (pulled > travel * NpMotion.PLAYER_PULL_COMMIT || velocityY > playerFling || quickFlick) {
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
                                    if (target == 1 && morph.dragging) {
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
        val rootW = (rootSize.width.takeIf { it > 0 } ?: hapticView.width).toFloat()
        val rootH = (rootSize.height.takeIf { it > 0 } ?: hapticView.height).toFloat()
        val miniRowShowing by remember {
            derivedStateOf { morph.progress < 0.20f && morph.miniBounds.width > 0f && morph.miniBounds.height > 0f }
        }
        val dockShowing by remember {
            derivedStateOf {
                morph.progress < 0.999f &&
                    morph.miniCoverBounds.width > 0f && morph.miniCoverBounds.height > 0f
            }
        }
        val picture = rememberGraphicsLayer()
        val controlsShown: () -> Float = {
            if (drawnPage != NowPlayingMode.Player && pageProgress.value > 0.02f) 0f else 1f
        }

        CardShadow(morph, rootW, rootH)
        Box(Modifier.fillMaxSize().cardOutline(morph, rootW, rootH)) {
            // Backdrop: the pill's dark base, which the ambient cover colours fade in over.
            val base = if (colors.dark) palette?.base ?: Color(0xFF171226) else colors.surface
            Box(Modifier.matchParentSize().background(base))
            Box(
                Modifier.matchParentSize().graphicsLayer {
                    alpha = smoothstepF(morph.progress.coerceIn(0f, 1f) / 0.18f)
                },
            ) {
                AmbientBackdrop(ambient, Modifier.matchParentSize(), ambientTime)
            }
            PlayerPageSlot(live, { morph.progress }, picture, Modifier.fillMaxSize()) {
                if (wide) {
                    FlagshipWidePlayer(
                        controller = controller,
                        track = track,
                        coverArt = coverArt,
                        palette = palette,
                        ambient = ambient,
                        likeBurst = likeBurst,
                        flight = flight,
                        page = drawnPage,
                        pageProgress = if (drawnPage == NowPlayingMode.Player) 0f else pageProgress.value,
                        onOpenPage = { page = it },
                        onTitlePlaced = { titlePos = it },
                        onPageCoverRect = {},
                        modifier = Modifier.fillMaxSize(),
                        pageContent = {
                            when (drawnPage) {
                                NowPlayingMode.Lyrics -> LyricsStage(
                                    controller = controller,
                                    track = track,
                                    coverArt = coverArt,
                                    onBack = { page = NowPlayingMode.Player },
                                    showHeader = true,
                                    compact = true,
                                    sidePad = 0.dp,
                                    likeBurst = likeBurst,
                                    headerCoverArt = true,
                                )
                                NowPlayingMode.Queue -> QueueStage(
                                    controller = controller,
                                    track = track,
                                    coverArt = coverArt,
                                    onBack = { page = NowPlayingMode.Player },
                                    showHeader = true,
                                    compact = true,
                                    sidePad = 0.dp,
                                    likeBurst = likeBurst,
                                    headerCoverArt = true,
                                )
                                else -> Unit
                            }
                        },
                    )
                } else {
                    val coverRect = Rect(0f, 0f, rootW, rootH * 0.63f)
                    val onPage: Boolean = page != NowPlayingMode.Player
                    val controlsHidden by remember {
                        derivedStateOf { drawnPage != NowPlayingMode.Player && pageProgress.value > 0.02f }
                    }
                    Box(Modifier.fillMaxSize()) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val p = if (page == NowPlayingMode.Player) 0f else pageProgress.value
                                    alpha = 1f - smoothstepF(p / 0.45f)
                                    translationY = p * 60.dp.toPx()
                                }
                                .then(
                                    if (controlsHidden) {
                                        Modifier.clearAndSetSemantics {}.pointerInput(Unit) {
                                            awaitPointerEventScope {
                                                while (true) awaitPointerEvent().changes.forEach { it.consume() }
                                            }
                                        }
                                    } else {
                                        Modifier
                                    },
                                ),
                        ) {
                            FlagshipPortraitPlayer(
                                controller = controller,
                                track = track,
                                coverArt = coverArt,
                                palette = palette,
                                ambient = ambient,
                                likeBurst = likeBurst,
                                flight = flight,
                                hidden = controlsHidden,
                                onOpenPage = { page = it },
                                onDeckRect = { deckRect = it },
                                onCoverRect = {},
                                onTitlePlaced = { titlePos = it },
                                rootHeightPx = rootH,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        if (drawnPage != NowPlayingMode.Player) {
                            val from = if (deckRect.width > 0f) deckRect else Rect(0f, rootH * 0.8f, rootW, rootH)
                            ExpandingPage(progress = { pageProgress.value }, from = from) {
                                Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                                    when (drawnPage) {
                                        NowPlayingMode.Lyrics -> LyricsStage(
                                            controller = controller,
                                            track = track,
                                            coverArt = coverArt,
                                            onBack = { page = NowPlayingMode.Player },
                                            compact = false,
                                            sidePad = 20.dp,
                                            likeBurst = likeBurst,
                                        )
                                        NowPlayingMode.Queue -> QueueStage(
                                            controller = controller,
                                            track = track,
                                            coverArt = coverArt,
                                            onBack = { page = NowPlayingMode.Player },
                                            compact = false,
                                            sidePad = 12.dp,
                                            likeBurst = likeBurst,
                                        )
                                        else -> Unit
                                    }
                                }
                            }
                            if (morph.progress >= 0.999f) {
                                val headerX = with(density) { 36.dp.toPx() }
                                val headerY = statusPx + with(density) { 28.dp.toPx() }
                                val headerSize = with(density) { 60.dp.toPx() }
                                FlyingCover(
                                    art = coverArt,
                                    track = track,
                                    from = coverRect,
                                    to = Rect(headerX, headerY, headerX + headerSize, headerY + headerSize),
                                    progress = { pageProgress.value },
                                )
                            }
                        }
                        val onPageNow: Boolean = page != NowPlayingMode.Player || pageProgress.value > 0.5f
                        FlagshipHandle(
                            label = if (onPageNow) "Back" else "Close player",
                            closing = morph.progress > 0.001f && morph.progress < 0.999f,
                            touchSignal = track.id.hashCode() * 31 + page.ordinal + (if (morph.progress > 0.999f) 7 else 0),
                            onClick = {
                                if (page == NowPlayingMode.Player && pageProgress.value <= 0.5f) onClose() else page = NowPlayingMode.Player
                            },
                            modifier = Modifier.align(Alignment.TopCenter).zIndex(6f),
                        )
                    }
                }
            }
            if (dockShowing) {
                val to = if (wide) {
                    val coverWpx = with(density) { landscapeCoverWidth((rootW / scale).dp, (rootH / scale).dp).toPx() }
                    Rect(0f, 0f, coverWpx.coerceAtLeast(1f), rootH)
                } else {
                    Rect(0f, 0f, rootW, rootH * 0.63f)
                }
                DockedCover(art = coverArt, track = track, from = morph.miniCoverBounds, to = to) { morph.progress }
            }
        }
        // The transport buttons travel between the pill and the open row above everything else.
        Box(Modifier.fillMaxSize().zIndex(4f).clearAndSetSemantics {}) {
            FlyingTransport(flight, shown = controlsShown, player = player)
        }
        // Wide sheets show the handle above the right panel too.
        if (wide) {
            val onPageNow = drawnPage != NowPlayingMode.Player
            FlagshipHandle(
                label = if (onPageNow) "Back" else "Close player",
                closing = morph.progress > 0.001f && morph.progress < 0.999f,
                touchSignal = track.id.hashCode() * 31 + page.ordinal + (if (morph.progress > 0.999f) 7 else 0),
                onClick = {
                    if (page == NowPlayingMode.Player) onClose() else page = NowPlayingMode.Player
                },
                modifier = Modifier.align(Alignment.TopCenter).zIndex(6f),
            )
        }
        if (miniRowShowing) PillLift(morph, player, track, flight)
        // "Added to Liked Songs": follows the title from the player page into the page header.
        LikedLabel(
            likeCount = likeBurst.likeCount,
            sourceProvider = { titlePos.takeIf { it != Offset.Zero } },
            headerProvider = {
                if (wide) titlePos else Offset(36.dp.value * scale + 60.dp.value * scale + 12.dp.value * scale, statusPx + 28.dp.value * scale + 14.dp.value * scale)
            },
            pageProgressProvider = { if (drawnPage == NowPlayingMode.Player) 0f else pageProgress.value },
            sheetProgressProvider = { morph.progress },
            modifier = Modifier.zIndex(7f),
        )
        LikeBurstOverlay(likeBurst, Modifier.zIndex(9f))
    }
}

// ---------------------------------------------------------------------------
// Page surface: the bottom card growing into a full page and back.
// ---------------------------------------------------------------------------

@Composable
private fun ExpandingPage(
    progress: () -> Float,
    from: Rect,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = progress().coerceIn(0f, 1f)
                val e = smoothstepF(p)
                alpha = smoothstepF((p - 0.10f) / 0.55f)
                translationY = (1f - e) * 22.dp.toPx()
            }
            .drawWithContent {
                val p = progress().coerceIn(0f, 1f)
                val e = smoothstepF(p)
                val w = size.width
                val h = size.height
                val l = mix(from.left, 0f, e)
                val t = mix(from.top, 0f, e)
                val r = mix(from.right, w, e)
                val b = mix(from.bottom, h, e)
                val cr = mix(PlayerCardCorner.toPx(), 0f, e)
                val rr = CornerRadius(cr, cr)
                val outline = Path().apply { addRoundRect(RoundRect(Rect(l, t, r, b), rr)) }
                clipPath(outline) { this@drawWithContent.drawContent() }
            },
    ) {
        content()
    }
}

/** The cover that shrinks from the player page into the header of an open page, and back. */
@Composable
private fun FlyingCover(
    art: ImageBitmap?,
    track: Track,
    from: Rect,
    to: Rect,
    progress: () -> Float,
) {
    if (from.width <= 0f || from.height <= 0f || to.width <= 0f || to.height <= 0f) return
    val density = LocalDensity.current
    Box(
        modifier = Modifier
            .zIndex(5f)
            .clearAndSetSemantics {}
            .offset { IntOffset(to.left.roundToInt(), to.top.roundToInt()) }
            .size(with(density) { to.width.toDp() }, with(density) { to.height.toDp() })
            .graphicsLayer {
                val e = smoothstepF(progress().coerceIn(0f, 1f))
                transformOrigin = TransformOrigin(0f, 0f)
                translationX = mix(from.left, to.left, e) - to.left
                translationY = mix(from.top, to.top, e) - to.top
                scaleX = mix(from.width, to.width, e) / to.width.coerceAtLeast(1f)
                scaleY = mix(from.height, to.height, e) / to.height.coerceAtLeast(1f)
                shape = RoundedCornerShape(mix(0f, 10.dp.toPx(), e))
                clip = true
            },
    ) {
        ArtworkImage(
            art,
            Modifier.fillMaxSize(),
            corner = 0.dp,
            seed = track.album.ifBlank { track.title },
            glyph = CodaIcons.MusicNote,
            glyphSize = 40.dp,
        )
    }
}

// ---------------------------------------------------------------------------
// Card content plumbing
// ---------------------------------------------------------------------------

/**
 * The player content while it is the live surface or only a picture on its way back to the
 * pill. The content [content] stays composed in the same place either way: while [live] it
 * takes touches and screen readers and fades with the card progress; otherwise it sits off
 * screen, hidden from screen readers, and records itself into [picture] again on every
 * frame, while a picture of it is drawn in the card at the same place. So no touch sticks
 * to the page while the card closes, and the library under the card answers at once.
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
                Modifier.pageFade(progress)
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
                .pageFade(progress)
                .drawWithContent { drawLayer(picture) },
        )
    }
}

/** Fade of the player content in the card, read from the card progress at draw time (fades in pieces). */
private fun Modifier.pageFade(progress: () -> Float): Modifier = graphicsLayer {
    val m = progress().coerceIn(0f, 1f)
    alpha = smooth(0.22f, 0.85f, m)
    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
}

/**
 * Off screen and hidden from screen readers, recording the content into [picture] again on
 * every frame, so the content can never take a touch or stop one in the player's place.
 */
private fun Modifier.recordedOffScreen(progress: () -> Float, picture: GraphicsLayer): Modifier = this
    .offset { IntOffset(-100_000, 0) }
    .clearAndSetSemantics { }
    .drawWithContent {
        // Read the progress so the picture is recorded again every frame.
        progress()
        picture.record { this@drawWithContent.drawContent() }
    }

/**
 * The cover that docks between the mini player pill and the place it rests in the card:
 * full-bleed edge to edge at the top of the phone player, or the full-height left cover on
 * the wide player. Position, size, corners and opacity read the morph value in the layer,
 * so the dock never recomposes or re-lays out the page.
 */
@Composable
private fun DockedCover(
    art: ImageBitmap?,
    track: Track,
    from: Rect,
    to: Rect,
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
                val t = smoothstepF(v)
                transformOrigin = TransformOrigin(0f, 0f)
                translationX = mix(from.left, to.left, t) - to.left
                translationY = mix(from.top, to.top, t) - to.top
                scaleX = mix(from.width, to.width, t) / to.width.coerceAtLeast(1f)
                scaleY = mix(from.height, to.height, t) / to.height.coerceAtLeast(1f)
                shape = RoundedCornerShape(mix(14.dp.toPx(), 0f, t))
                clip = true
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
 * The pill's own row stays where the pill rests while the card grows out of it, then fades
 * out as the card's backdrop and player content take over. Its cover slot is empty: the
 * docked cover draws the artwork above the card at that spot, and its buttons are drawn by
 * [FlyingTransport] once the open begins.
 */
@Composable
private fun PillLift(morph: PlayerMorph, player: PlayerController, track: Track, flight: TransportFlight) {
    val colors = CodaTheme.colors
    val mixToWhite = smooth(0f, 0.10f, morph.progress.coerceIn(0f, 1f))
    val ink = lerp(colors.text, Color.White, mixToWhite)
    val subInk = lerp(if (colors.dark) colors.textSecondary else colors.floatingInactive, Color.White.copy(alpha = 0.78f), mixToWhite)
    val flying = flight.flying
    Box(
        Modifier
            .zIndex(2f)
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
            .clearAndSetSemantics { }
            .graphicsLayer { alpha = 1f - smooth(0.02f, 0.20f, morph.progress.coerceIn(0f, 1f)) },
    ) {
        PillLiftRow(player, track, ink, subInk, showButtons = !flying)
    }
}

/** The mini player pill's row at rest: an empty cover slot, title, artist, play and next. */
@Composable
private fun PillLiftRow(player: PlayerController, track: Track, ink: Color, subInk: Color, showButtons: Boolean) {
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
        if (showButtons) {
            Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                CodaIcon(if (player.isPlaying) CodaFilledIcons.Pause else CodaFilledIcons.Play, ink, size = 24.dp)
            }
            Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                CodaIcon(CodaIcons.Next, ink, size = 19.dp)
            }
        } else {
            Spacer(Modifier.size(34.dp))
            Spacer(Modifier.size(34.dp))
        }
    }
}
