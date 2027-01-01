package app.phonokeep.player.ui

import android.database.ContentObserver
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import app.phonokeep.player.artwork.ArtworkLoader
import app.phonokeep.player.data.Track
import app.phonokeep.player.library.LibraryCache
import app.phonokeep.player.library.formatTime
import app.phonokeep.player.library.withLibraryFacts
import app.phonokeep.player.library.trackArtistLinks
import app.phonokeep.player.lyrics.LYRICS_BACKGROUND_ALPHA
import app.phonokeep.player.lyrics.LYRICS_BACKGROUND_SCALE
import app.phonokeep.player.lyrics.ExternalLyricsStore
import app.phonokeep.player.lyrics.ImportedLyricsStore
import app.phonokeep.player.lyrics.LyricLine
import app.phonokeep.player.lyrics.LyricsFolderScanner
import app.phonokeep.player.lyrics.LyricWordState
import app.phonokeep.player.lyrics.Lyrics
import app.phonokeep.player.lyrics.LyricsParser
import app.phonokeep.player.lyrics.LyricsSource
import app.phonokeep.player.lyrics.duetTintSlot
import app.phonokeep.player.lyrics.translationFor
import app.phonokeep.player.lyrics.translationLanguageLabel
import app.phonokeep.player.lyrics.lyricWordSlots
import app.phonokeep.player.lyrics.lyricWordState
import app.phonokeep.player.lyrics.lyricsSeekMs
import app.phonokeep.player.lyrics.lyricsTimeMs
import app.phonokeep.player.lyrics.totalLyricsDelayMs
import app.phonokeep.player.playback.PlaybackToolsSession
import app.phonokeep.player.player.PlayerController
import app.phonokeep.player.player.RepeatMode
import app.phonokeep.player.player.SongSlidePart
import app.phonokeep.player.settings.AppSettings
import app.phonokeep.player.sleep.SleepTimerSession
import app.phonokeep.player.sleep.SleepTimerState
import app.phonokeep.player.sleep.sleepTimerBanner
import app.phonokeep.player.system.AudioOutputSession
import app.phonokeep.player.ui.theme.AlloRound
import app.phonokeep.player.ui.theme.CodaLikeRed
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType
import app.phonokeep.player.ui.theme.alloStyle
import app.phonokeep.player.ui.theme.sized
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal enum class NowPlayingMode { Player, Lyrics, Queue }

/**
 * Remembers, across a rotation or other re-creation of the screen, that the player is open
 * and which page (lyrics or queue) sits on it, so the listener comes back to the same view:
 * over the player in portrait, in the side pane in landscape.
 */
internal object NowPlayingResume {
    var open by mutableStateOf(false)
    var mode by mutableStateOf(NowPlayingMode.Player)
}

/**
 * Finger-driven motion between the mini player and the full player.
 *
 * One value, [progress], runs from 0 (the player sheet rests below the screen and the
 * mini player is in place) to 1 (the player fills the screen). The finger moves it at
 * once while dragging up on the mini player or dragging down on the player; on release
 * it settles to an end with the finger's speed. The sheet's travel, corners, shadow,
 * scrim and the bottom chrome all read this one value, so every part moves in step and
 * a drag can take over at any point.
 */
@Stable
class PlayerMorph internal constructor(private val motion: DragMotion, initial: Float) {
    /** 0 = mini player in place, 1 = full player on screen. */
    val progress: Float get() = motion.value

    /** True while a finger holds the transition. */
    var dragging by mutableStateOf(false)
        private set

    /** Full travel of the sheet in px: the screen height. */
    var travelPx: Float = 1f

    /** Where the mini player pill rests, in root px; set by the pill itself. */
    var miniBounds by mutableStateOf(Rect.Zero)

    private var pendingVelocity = 0f

    init {
        motion.jumpTo(initial)
    }

    /** Takes hold of the transition: stops any running motion. */
    fun beginDrag() {
        motion.stop()
        dragging = true
    }

    /** Moves the transition by [dy] px of finger travel: up on the mini player, down on the player. */
    fun dragByPx(dy: Float) {
        motion.dragBy(dy / travelPx.coerceAtLeast(1f), 0f..1f)
    }

    /** Releases the transition and keeps [progressVelocity] (progress per second) for the settle. */
    fun endDrag(progressVelocity: Float = 0f) {
        dragging = false
        pendingVelocity = progressVelocity
    }

    /** Springs to an end from where the finger let go, keeping the finger's speed. */
    fun settle(open: Boolean) {
        val velocity = pendingVelocity.also { pendingVelocity = 0f }
        val spec = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 420f, visibilityThreshold = 0.001f)
        motion.launch { animateTo(if (open) 1f else 0f, spec, initialVelocity = velocity, range = 0f..1f) }
    }

    /** Opens the player from wherever it is: a finger drag carries on with its speed, else a calm rise. */
    fun open() {
        val velocity = pendingVelocity.also { pendingVelocity = 0f }
        motion.launch {
            if (velocity != 0f) {
                animateTo(
                    1f,
                    spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 420f, visibilityThreshold = 0.001f),
                    initialVelocity = velocity,
                    range = 0f..1f,
                )
            } else {
                animateTo(1f, tween(CodaMotion.SLOW + 120, easing = CodaMotion.Ease))
            }
        }
    }

    /** Closes the player to the mini player: a finger drag carries on with its speed, else a calm fall. */
    fun close() {
        val velocity = pendingVelocity.also { pendingVelocity = 0f }
        motion.launch {
            if (velocity != 0f) {
                animateTo(
                    0f,
                    spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 420f, visibilityThreshold = 0.001f),
                    initialVelocity = velocity,
                    range = 0f..1f,
                )
            } else {
                animateTo(0f, tween(CodaMotion.SLOW, easing = CodaMotion.Leave))
            }
        }
    }
}

/** While the lyrics or queue page rests on top, the player beneath sits back by this share of its size. */
private const val UnderScale = 0.035f

/** How far the player beneath darkens while a lyrics or queue page rests on top of it. */
private const val UnderDim = 0.24f

// Allo styles for the lines that change size or weight on their own; built once.
private val ArtistLineStyle = alloStyle(19f, 24f, FontWeight.Normal, tracking = 0.05f, roundness = AlloRound.Body)

/**
 * Full-screen Now Playing layer: the player page, with the lyrics and queue pages stacked
 * on top of it. Both pages belong to the same layer, so the layer rises and falls as one
 * sheet over the app.
 */
@Composable
internal fun LegacyNowPlayingOverlay(controller: CodaController, morph: PlayerMorph, modifier: Modifier = Modifier) {
    val track = controller.player.currentTrack
    // The open page (lyrics or queue) is kept with the screen, so a rotation comes back to
    // the same page: over the player in portrait, in the side pane in landscape.
    var mode by remember { mutableStateOf(NowPlayingResume.mode) }
    SideEffect { NowPlayingResume.mode = mode }
    if (track == null) {
        // A screen re-created by a rotation comes back to the player before the playback
        // service has answered again: give the song a moment to arrive before closing.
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
    // Position of the lyrics or queue page over the player, in px: 0 at rest on top of the
    // player, pageHeight just below the screen edge. Taps, Back and the finger's pull all
    // move this one value, so a page always arrives and leaves with the same motion, and
    // the player beneath eases back and forward in exact step with it.
    val pagePull = rememberDragMotion()
    // The page drawn over the player (lyrics or queue); null while the player is alone. In
    // landscape the page sits in the right pane of the player instead, so this stays null.
    var topPage by remember { mutableStateOf<NowPlayingMode?>(null) }
    // Hands the travel a downward drag makes past the top of the lyrics or queue list to
    // the page pull. The list passes it on when it has scrolled: the page then follows the
    // finger, and a swipe the phone delivers as one late move still closes the page.
    val handover = remember { PullHandover() }
    var pageHeight by remember { mutableIntStateOf(0) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val statusPx = with(density) { statusBarHeight().toPx() }
    val widePx = with(density) { 720.dp.toPx() }
    // Landscape and tablets: the cover sits left, and the controls (or the lyrics or queue
    // page, in their place) sit right beside it.
    val wide by remember(statusPx, widePx) {
        derivedStateOf {
            val w = rootSize.width.toFloat()
            val h = (rootSize.height - statusPx).coerceAtLeast(1f)
            w > 0f && (w > h * 1.05f || w >= widePx)
        }
    }
    val closeAt = with(density) { 110.dp.toPx() }
    val flingAt = with(density) { 700.dp.toPx() }
    // How far the player rests under the page on top: 1 while the page rests on it, 0 when
    // the page is gone. It follows the page's own position, so the player comes forward in
    // step with the page as it slides away. Read only while drawing.
    val covered: () -> Float = {
        val page = topPage
        if (page == null) 0f else (1f - pagePull.value / pageHeight.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    }
    // Opens the lyrics or queue page: it rises from the bottom edge over the player and
    // settles on top of it. In landscape it simply takes the place of the controls.
    val openPage: (NowPlayingMode) -> Unit = { target ->
        if (target != NowPlayingMode.Player && mode == NowPlayingMode.Player) {
            mode = target
            if (!wide) {
                topPage = target
                pagePull.stop()
                pagePull.jumpTo(pageHeight.toFloat())
                pagePull.launch { animateTo(0f, tween(CodaMotion.SLOW + 40, easing = CodaMotion.Ease)) }
            }
        }
    }
    // Leaves the lyrics or queue page: it slides back down off the bottom edge, and the
    // player, easing forward beneath it, is there when it is gone. In landscape the pane
    // fades back to the controls.
    val closePage: () -> Unit = {
        if (mode != NowPlayingMode.Player) {
            mode = NowPlayingMode.Player
            if (topPage != null) {
                pagePull.stop()
                pagePull.launch {
                    animateTo(pageHeight.toFloat(), tween(CodaMotion.SLOW, easing = CodaMotion.Leave))
                    if (mode == NowPlayingMode.Player) {
                        pagePull.jumpTo(0f)
                        topPage = null
                    }
                }
            }
        }
    }
    // Rotating the phone while a page is open: the page moves into the side pane
    // (landscape) or back over the player (portrait) without a slide.
    LaunchedEffect(wide, rootSize.width > 0) {
        if (rootSize.width == 0) return@LaunchedEffect
        if (wide) {
            if (topPage != null) {
                pagePull.stop()
                pagePull.jumpTo(0f)
                topPage = null
            }
        } else if (mode != NowPlayingMode.Player && topPage == null) {
            pagePull.stop()
            pagePull.jumpTo(0f)
            topPage = mode
        }
    }
    // A page stacked on the player (lyrics or queue) slides away on a downward pull: below
    // the distance it glides back to rest, past it or flung it runs off the bottom edge and
    // the player, easing forward beneath it, is simply there. The player sheet itself follows
    // the finger on [morph], shared with the mini player, so it can be pulled up and down too.
    val settlePage: (Float) -> Unit = { velocity ->
        pagePull.launch {
            animateTo(
                target = 0f,
                spec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.5f),
                initialVelocity = velocity,
            )
        }
    }
    val fallPage: (Float) -> Unit = { velocity ->
        CodaHaptics.tick(hapticView)
        pagePull.launch {
            animateTo(
                target = pageHeight.toFloat(),
                spec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 1f),
                initialVelocity = maxOf(velocity, 0f),
            )
            // The page is off screen: hand over with nothing moving.
            pagePull.jumpTo(0f)
            mode = NowPlayingMode.Player
            topPage = null
        }
    }
    val releaseDrag: (Float) -> Unit = { velocity ->
        if (pagePull.value > closeAt || velocity > flingAt) fallPage(velocity) else settlePage(velocity)
    }
    // The list on the page hands its unused pull travel here. While the finger is down
    // the page follows it at once and the gesture below moves it with the rest of the
    // drag. If the finger has already lifted (the phone delivered the swipe late), the
    // page takes the travel now and settles: away when it is past the distance or fast
    // enough, and back to rest when it is not.
    SideEffect {
        handover.onExtra = {
            val extra = handover.take()
            if (extra > 0f && topPage != null && mode != NowPlayingMode.Player) {
                pagePull.dragBy(extra, 0f..pageHeight.toFloat())
                if (handover.fingerDown) {
                    handover.pulling = true
                    handover.pullTotal += extra
                } else {
                    handover.pulling = false
                    releaseDrag(handover.liftVelocity)
                }
            }
        }
    }
    // System Back on the lyrics or queue page goes back to the player first, like the Back
    // button there. A sheet on top takes Back for itself.
    BackHandler(enabled = (mode != NowPlayingMode.Player || topPage != null) && controller.sheet == null) {
        if (mode != NowPlayingMode.Player) closePage()
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { rootSize = it; pageHeight = it.height; morph.travelPx = it.height.toFloat() }
            .pointerInput(mode, wide, morph) {
                val tracker = VelocityTracker()
                if (mode == NowPlayingMode.Player) {
                    detectVerticalDragGestures(
                        onDragStart = {
                            tracker.resetTracking()
                            if (controller.showNowPlaying) morph.beginDrag()
                        },
                        onVerticalDrag = { change, dragAmount ->
                            // Only a downward pull moves the sheet; upward drags belong to the content.
                            if (morph.dragging && (dragAmount > 0f || morph.progress < 1f)) {
                                change.consume()
                                tracker.addPosition(change.uptimeMillis, change.position)
                                morph.dragByPx(-dragAmount)
                            }
                        },
                        onDragEnd = {
                            if (morph.dragging) {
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
                            // Another gesture took over (for example a system edge swipe): rest again.
                            if (morph.dragging) {
                                morph.endDrag()
                                morph.settle(open = true)
                            }
                        },
                    )
                } else if (!wide) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        // A new touch starts watching for a pull; anything left from the
                        // touch before is dropped.
                        handover.begin()
                        var lastY = down.position.y
                        // The finger's own speed, from the first touch on, so a flick that
                        // started deep in the list still reports its speed at the lift.
                        tracker.resetTracking()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            // The list on the page scrolls on its own (on the main pass).
                            // Once the handover has started the pull, this gesture takes the
                            // event first: the page follows the finger and the list beneath
                            // stays still.
                            val pulling = handover.pulling
                            if (!change.pressed) {
                                // Finger lifted: the lift event carries the last travel, which
                                // matters when the system drops move events on slow frames.
                                val travel = change.position.y - lastY
                                tracker.addPosition(change.uptimeMillis, change.position)
                                val velocity = tracker.calculateVelocity().y
                                if (pulling) {
                                    if (travel > 0f) {
                                        handover.pullTotal += travel
                                        pagePull.dragBy(travel, 0f..pageHeight.toFloat())
                                    }
                                    handover.lift(velocity)
                                    change.consume()
                                    handover.pulling = false
                                    releaseDrag(velocity)
                                } else if (travel > viewConfiguration.touchSlop && handover.watching) {
                                    // The whole fast swipe came in the lift event, with no move
                                    // before it. Do what the drag would have done: scroll the list
                                    // with the travel first, then give the rest to the page. The
                                    // consumed lift also keeps the line under the finger from
                                    // taking the swipe for a tap.
                                    val used = handover.scrollList?.invoke(travel) ?: 0f
                                    val dt = change.uptimeMillis - down.uptimeMillis
                                    val speed = if (dt > 0) maxOf(velocity, travel * 1000f / dt) else velocity
                                    handover.latePull(travel - used, speed)
                                    change.consume()
                                } else {
                                    handover.lift(velocity)
                                }
                                break
                            }
                            if (!pulling) {
                                // The list is still scrolling on its own. A sideways or
                                // upward drag is not a pull: leave the rest of it to the list.
                                if (abs(change.position.x - down.position.x) > viewConfiguration.touchSlop ||
                                    change.position.y - down.position.y < -viewConfiguration.touchSlop
                                ) {
                                    handover.reject()
                                    break
                                }
                                lastY = change.position.y
                                tracker.addPosition(change.uptimeMillis, change.position)
                                continue
                            }
                            val dy = change.position.y - lastY
                            // A drag that comes back up to the top of the page gives the
                            // gesture up again, and the page rests where it is.
                            if (dy < 0f && handover.pullTotal <= 0f) {
                                handover.reject()
                                releaseDrag(0f)
                                break
                            }
                            handover.pullTotal += dy
                            lastY = change.position.y
                            tracker.addPosition(change.uptimeMillis, change.position)
                            pagePull.dragBy(dy, 0f..pageHeight.toFloat())
                            change.consume()
                        }
                        // The pointer vanished mid-pull (for example a system gesture took
                        // over): let the page go.
                        if (handover.pulling) {
                            handover.pulling = false
                            releaseDrag(tracker.calculateVelocity().y)
                        }
                    }
                }
            },
    ) {
        // Scrim over the page behind: it fades with the sheet's own position, so the app dims
        // as the player rises and clears as it falls.
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                alpha = 0.45f * morph.progress.coerceIn(0f, 1f)
            }.background(Color.Black),
        )
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val p = morph.progress.coerceIn(0f, 1f)
                val corner = 28.dp.toPx() * (1f - p)
                // The sheet follows the finger one-to-one: progress is the finger travel
                // over the screen height, so its top edge moves exactly with the drag.
                translationY = (1f - p) * pageHeight
                // Rounded top corners and a soft shadow only while the sheet travels.
                // The layer stays clipped whenever it is off its rest pose, so the blurred
                // backdrop always travels inside the sheet and never leaks over the page below.
                shape = RoundedCornerShape(corner)
                clip = p < 0.999f
                shadowElevation = 28.dp.toPx() * (1f - p)
            },
        ) {
            // Flat dark base: the player rests slightly smaller under a page on top, and the
            // app page below the sheet must never show through the thin border that leaves.
            Box(Modifier.fillMaxSize().background(Color(0xFF0A0610)))
            // The player page is always here, live. While lyrics or queue rests on top it
            // sits back a little and darkens, and eases back to rest in step with the page as
            // that page slides away. Covered, it leaves the screen reader tree so only the
            // page on top is read.
            val coveredByPage = !wide && topPage != null
            Box(
                Modifier.fillMaxSize()
                    .then(if (coveredByPage) Modifier.clearAndSetSemantics {} else Modifier)
                    .graphicsLayer {
                        val scale = 1f - UnderScale * covered()
                        scaleX = scale
                        scaleY = scale
                    },
            ) {
                BlurBackdrop(
                    backdropArt,
                    palette,
                    Modifier.matchParentSize(),
                    blurred = !(wide && mode == NowPlayingMode.Lyrics) || AppSettings.lyricsDisplayState.backdropBlur,
                )
                PlayerBody(
                    controller = controller,
                    track = track,
                    mode = mode,
                    wide = wide,
                    // Under a page the player holds a song's slide until the page is gone,
                    // so the pick from the queue is seen sliding in as the player comes back.
                    holdSwipe = coveredByPage,
                    onOpenLyrics = { openPage(NowPlayingMode.Lyrics) },
                    onOpenQueue = { openPage(NowPlayingMode.Queue) },
                    onClosePage = closePage,
                )
            }
            // Shade over the resting player while a page covers it; it lifts as the page slides away.
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = UnderDim * covered() }.background(Color.Black))
            // Lyrics and queue are stacked on the player: the page is opaque over it with its
            // own blurred backdrop, rises from the bottom edge when opened and slides back
            // down off it when closed. Its motion is the only motion, so the player beneath
            // follows it exactly and the way back is as smooth as the way in.
            val page = topPage
            if (!wide && page != null) {
                TopPage(
                    pull = pagePull,
                    closeAtPx = closeAt,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // The list under the page reports the travel it cannot scroll to
                    // [handover], on the same event in which it handled the drag.
                    Box(Modifier.fillMaxSize().nestedScroll(handover)) {
                        BlurBackdrop(
                            backdropArt,
                            palette,
                            Modifier.matchParentSize(),
                            blurred = page != NowPlayingMode.Lyrics || AppSettings.lyricsDisplayState.backdropBlur,
                        )
                        if (page == NowPlayingMode.Lyrics) {
                            LyricsBody(
                                controller = controller,
                                track = track,
                                coverArt = coverArt,
                                onBack = closePage,
                                handover = handover,
                            )
                        } else {
                            QueueBody(
                                controller = controller,
                                onClose = closePage,
                                handover = handover,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Handover between the list on a lyrics or queue page and the page pull.
 *
 * The list scrolls on its own, like any list. When a finger drags it down past its top,
 * the travel it could not scroll arrives in [onPostScroll] with the event that handled
 * the drag. While the finger is still down, the page takes that travel at once and the
 * gesture goes on moving the page; if the finger has already lifted (a slow phone can
 * deliver the whole swipe as one late move, with the lift right behind it), the page
 * takes the travel then and settles. A swipe that arrives as nothing but a touch down
 * and a lift is handled by the gesture around the page: it scrolls the list with
 * [scrollList], then gives the travel past the list top to [latePull]. Plain list
 * scrolling never reaches this handover, so it is left exactly as it was.
 */
internal class PullHandover : NestedScrollConnection {
    /** True while a touch that began on the page may still pull it, or is settling. */
    var watching = false
        private set
    /** True while the finger of that touch is on the screen. */
    var fingerDown = false
        private set
    /** True once the list's unused travel has started the page pull. */
    var pulling = false
    /** Page travel pulled by this touch so far, in px. */
    var pullTotal = 0f
    /** Downward finger speed at the lift, in px/s. */
    var liftVelocity = 0f
    /** Scrolls the list on the page back toward its top by [travel] px; gives back the travel it took. */
    var scrollList: ((travel: Float) -> Float)? = null
    private var extra = 0f

    /** Called when [extra] has grown; the page takes it from [take]. */
    var onExtra: (() -> Unit)? = null

    /** A new touch on the page: watch it for a pull. */
    fun begin() {
        watching = true
        fingerDown = true
        pulling = false
        pullTotal = 0f
        liftVelocity = 0f
        extra = 0f
    }

    /** This touch is not a pull (it scrolls the list, or drags sideways). */
    fun reject() {
        watching = false
        fingerDown = false
        pulling = false
        extra = 0f
    }

    /** The finger lifted; a late arrival from the list settles with this speed. */
    fun lift(velocity: Float) {
        if (!fingerDown) return
        fingerDown = false
        liftVelocity = velocity
    }

    /**
     * Travel past the list top that came in the lift event itself, with no move before it:
     * the page takes it now and settles with [velocity].
     */
    fun latePull(travel: Float, velocity: Float) {
        if (!watching || travel <= 0f) return
        extra = travel
        liftVelocity = velocity
        fingerDown = false
        onExtra?.invoke()
    }

    /** Travel past the list top waiting for the page, in px. */
    fun take(): Float {
        val value = extra
        extra = 0f
        return value
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (!watching || source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
        extra += available.y
        onExtra?.invoke()
        // Count the travel as taken, so the list does not stretch under the page that moves.
        return Offset(0f, available.y)
    }
}

/**
 * A page stacked on top of the player page (lyrics or queue). It carries its own blurred
 * backdrop so it is opaque over the player. Its [pull] moves it down over the player
 * beneath: soft top corners and a soft shadow grow in as it leaves its rest place, and
 * the page keeps taps and drags on its area from reaching the player controls underneath.
 */
@Composable
private fun TopPage(pull: DragMotion, closeAtPx: Float, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val cornerPx = with(density) { 28.dp.toPx() }
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val y = pull.value
                translationY = y
                val travel = (y / closeAtPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                shape = RoundedCornerShape(cornerPx * travel)
                clip = y > 0.5f
                shadowElevation = cornerPx * 0.8f * travel
            }
            // The page on top keeps taps and drags from reaching the player controls beneath.
            // It only watches the events; its own content handles them as usual.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent()
                }
            },
        content = { content() },
    )
}

/**
 * Artist line of Now Playing: the artists sit on one horizontal line, split so a
 * multi-artist tag never mixes names up ("Clara Vale · The Slow Pines · Atlas June").
 * A tap on a single artist opens that artist's page. With more artists a small
 * pop-up lists them, and a tap on one name opens that artist's page.
 */
@Composable
private fun ArtistLinks(
    controller: CodaController,
    track: Track,
    color: Color,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    val names = remember(track.id, track.artist, track.title) { trackArtistLinks(track) }
    var chooserOpen by remember(track.id) { mutableStateOf(false) }
    val openArtist: (String) -> Unit = { name ->
        chooserOpen = false
        controller.showNowPlaying = false
        controller.open(CodaDetail.Artist(name))
    }
    Box(modifier) {
        Row(
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).tap {
                if (names.size > 1) chooserOpen = true else openArtist(names.first())
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            MarqueeText(
                text = names.joinToString(" · "),
                style = style.copy(fontWeight = FontWeight.Medium),
                color = color,
                modifier = Modifier.weight(1f, fill = false),
                fadeEdge = 16.dp,
            )
            if (names.size > 1) {
                CodaIcon(CodaIcons.ChevronRight, color.copy(alpha = 0.75f), size = 16.dp)
            }
        }
        if (chooserOpen) {
            ArtistChooser(names, onPick = openArtist, onDismiss = { chooserOpen = false })
        }
    }
}

/** Small pop-up above (or below) the artist line that lists every artist of the song. */
@Composable
private fun ArtistChooser(names: List<String>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
    val positioner = remember(gap) { ArtistPopupPosition(gap) }
    Popup(
        popupPositionProvider = positioner,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 200.dp, max = 300.dp)
                .shadow(18.dp, RoundedCornerShape(18.dp), clip = false, ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = 0.5f))
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF23212B))
                .padding(vertical = 6.dp),
        ) {
            CodaText(
                "Go to artist",
                style = CodaType.Caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.7.sp),
                color = Color.White.copy(alpha = 0.55f),
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
            )
            names.forEach { name ->
                Row(
                    modifier = Modifier.fillMaxWidth().tap { onPick(name) }.padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CodaIcon(CodaIcons.User, Color.White.copy(alpha = 0.8f), size = 18.dp)
                    CodaText(
                        name,
                        style = CodaType.Body.copy(fontWeight = FontWeight.Medium),
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** Places a pop-up just above the anchor, or below it when there is no room above. */
private class ArtistPopupPosition(private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val edge = gap * 2
        val maxX = (windowSize.width - popupContentSize.width - edge).coerceAtLeast(edge)
        val x = anchorBounds.left.coerceIn(edge, maxX)
        val above = anchorBounds.top - popupContentSize.height - gap
        val maxY = (windowSize.height - popupContentSize.height - edge).coerceAtLeast(edge)
        val y = if (above >= edge) above else (anchorBounds.bottom + gap).coerceIn(edge, maxY)
        return IntOffset(x, y)
    }
}

/** The grabber at the top of Now Playing, Lyrics and Queue; the layer's drag gesture follows the finger from here. */
@Composable
private fun DragHandle() {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.width(38.dp).height(5.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.5f)))
    }
}

@Composable
private fun IconTap(icon: ImageVector, contentDescription: String, onClick: () -> Unit, tint: Color, size: Dp = 24.dp) {
    Box(Modifier.size(40.dp).clip(CircleShape).tap(onClick, pressedScale = 0.82f), contentAlignment = Alignment.Center) {
        Image(
            imageVector = icon,
            contentDescription = localizedText(contentDescription),
            modifier = Modifier.size(size),
            colorFilter = ColorFilter.tint(tint),
        )
    }
}

/** The heart button: like red, with a short pop each time it is tapped. */
@Composable
private fun LikeTap(liked: Boolean, onClick: () -> Unit, iconSize: Dp = 24.dp, bump: Int = 0) {
    val pop = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    // A double tap on the cover also pops this heart, in step with the burst on the cover.
    LaunchedEffect(bump) {
        if (bump > 0) {
            pop.snapTo(0.7f)
            pop.animateTo(1f, spring(dampingRatio = 0.36f, stiffness = 480f))
        }
    }
    val tint by animateColorAsState(
        targetValue = if (liked) CodaLikeRed else Color.White,
        animationSpec = tween(220, easing = CodaMotion.Ease),
        label = "likeTint",
    )
    Box(
        modifier = Modifier.size(40.dp).clip(CircleShape).tap(
            onClick = {
                onClick()
                scope.launch {
                    pop.snapTo(0.76f)
                    pop.animateTo(1f, spring(dampingRatio = 0.38f, stiffness = 540f))
                }
            },
            pressedScale = 0.86f,
        ),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = if (liked) CodaFilledIcons.Heart else CodaIcons.Heart,
            contentDescription = localizedText(if (liked) "Remove from Liked Songs" else "Add to Liked Songs"),
            modifier = Modifier.size(iconSize).graphicsLayer { scaleX = pop.value; scaleY = pop.value },
            colorFilter = ColorFilter.tint(tint),
        )
    }
}

/**
 * Cover with the swipe song gesture: drag left for the next song, right for the
 * previous one. The covers slide inside a fixed window: the cover of the song
 * on that side waits beside the current one and lands in place on release,
 * while the window and its shadow stay still. A short pull springs back.
 */
@Composable
private fun ArtworkCarousel(
    player: PlayerController,
    track: Track,
    swipe: SongSwipe,
    liked: Boolean,
    onDoubleTapLike: () -> Unit,
    modifier: Modifier = Modifier,
    onBounds: ((Rect) -> Unit)? = null,
    coverAlpha: () -> Float = { 1f },
) {
    val shape = RoundedCornerShape(22.dp)
    val view = LocalView.current
    val density = LocalDensity.current
    // The cover card tilts back for a moment while a like bursts over it, then settles
    // level again, like a sleeve pressed and let go.
    val tilt = remember { Animatable(0f) }
    // While the music is paused the cover rests a little smaller; it grows back when the music plays.
    val restScale by animateFloatAsState(
        targetValue = if (player.isPlaying) 1f else 0.90f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 300f, visibilityThreshold = 0.001f),
        label = "artworkRest",
    )
    // Double tap on the cover likes the song: a heart bursts over the cover (it pops in
    // with a little overshoot and tilt, lifts and fades, while a ring and sparks open
    // outward around it) and then fades away.
    var burstAt by remember(track.id) { mutableIntStateOf(0) }
    val pop = remember { Animatable(0f) }
    val spark = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }
    LaunchedEffect(burstAt) {
        if (burstAt == 0) return@LaunchedEffect
        pop.snapTo(0f)
        spark.snapTo(0f)
        fade.snapTo(1f)
        launch { pop.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 320f, visibilityThreshold = 0.002f)) }
        launch { spark.animateTo(1f, tween(560, easing = CodaMotion.Leave)) }
        launch {
            tilt.snapTo(0f)
            tilt.animateTo(1f, tween(130, easing = CodaMotion.Ease))
            tilt.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 240f, visibilityThreshold = 0.002f))
        }
        fade.animateTo(0f, tween(280, delayMillis = 460, easing = CodaMotion.Ease))
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .onGloballyPositioned { onBounds?.invoke(it.boundsInRoot()) }
            .graphicsLayer {
                val tiltNow = tilt.value
                val scale = restScale * (1f - 0.035f * tiltNow)
                scaleX = scale
                scaleY = scale
                alpha = coverAlpha()
                rotationX = -13f * tiltNow
                cameraDistance = 14f * density.density
            }
            .shadow(24.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = 0.5f))
            .clip(shape)
            .onSizeChanged { swipe.windowPx = it.width.coerceAtLeast(1) }
            .songSwipe(swipe, player)
            .pointerInput(track.id) {
                detectTapGestures(onDoubleTap = {
                    onDoubleTapLike()
                    CodaHaptics.tick(view)
                    burstAt++
                })
            },
    ) {
        ArtworkSlide(track, offsetX = { swipe.offset }, description = "Cover art for ${track.title}")
        swipe.next?.let { ArtworkSlide(it, offsetX = { swipe.offset + swipe.windowPx }, hidden = true) }
        swipe.prev?.let { ArtworkSlide(it, offsetX = { swipe.offset - swipe.windowPx }, hidden = true) }
        if (burstAt > 0) {
            LikeBurst(pop = { pop.value }, spark = { spark.value }, fade = { fade.value }, modifier = Modifier.matchParentSize())
        }
    }
}

/** Ease-out curve for the opening ring and the flying sparks. */
private fun burstEase(t: Float): Float = 1f - (1f - t) * (1f - t)

/**
 * The burst over the cover when a double tap likes the song: a heart that pops in with an
 * overshoot and a little tilt, lifts and fades, while a ring and ten sparks open outward.
 * Every value is read at draw time, so the cover never recomposes while the burst plays.
 */
@Composable
private fun LikeBurst(pop: () -> Float, spark: () -> Float, fade: () -> Float, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = spark()
            if (s <= 0f || s >= 1f) return@Canvas
            val c = center
            val unit = size.minDimension
            // The ring opens fast around the heart and thins out as it fades.
            val ring = ((s - 0.05f) / 0.6f).coerceIn(0f, 1f)
            if (ring > 0f && ring < 1f) {
                drawCircle(
                    color = CodaLikeRed.copy(alpha = 0.55f * (1f - ring)),
                    radius = unit * (0.15f + 0.20f * burstEase(ring)),
                    center = c,
                    style = Stroke(width = unit * 0.014f * (1f - ring * 0.6f)),
                )
            }
            // Ten sparks fly out around the heart; the even ones reach a little further.
            val fly = ((s - 0.04f) / 0.7f).coerceIn(0f, 1f)
            if (fly > 0f && fly < 1f) {
                val reach = unit * (0.19f + 0.17f * burstEase(fly))
                val alpha = (1f - fly * fly).coerceIn(0f, 1f)
                for (i in 0 until 10) {
                    val angle = (i * 36.0 + 18.0) * PI / 180.0
                    val dist = reach * (if (i % 2 == 0) 1f else 0.84f)
                    drawCircle(
                        color = CodaLikeRed.copy(alpha = 0.9f * alpha),
                        radius = unit * (if (i % 2 == 0) 0.016f else 0.011f) * (1f - 0.45f * fly),
                        center = Offset(c.x + cos(angle).toFloat() * dist, c.y + sin(angle).toFloat() * dist * 0.94f),
                    )
                }
            }
        }
        Image(
            imageVector = CodaFilledIcons.Heart,
            contentDescription = null,
            modifier = Modifier.size(96.dp).graphicsLayer {
                val p = pop()
                // 0.35 -> 1.17 at rest (the spring overshoots a little on the way).
                val scale = 0.35f + 0.82f * p
                scaleX = scale
                scaleY = scale
                rotationZ = -18f * (1f - p.coerceIn(0f, 1f))
                translationY = -12.dp.toPx() * (1f - fade().coerceIn(0f, 1f))
                alpha = fade().coerceIn(0f, 1f)
            },
            colorFilter = ColorFilter.tint(CodaLikeRed),
        )
    }
}

/** One song's cover in the sliding window of the Now Playing carousel. */
@Composable
private fun ArtworkSlide(track: Track, offsetX: () -> Float, hidden: Boolean = false, description: String? = null) {
    val slide = Modifier.fillMaxSize().songSlide(offsetX, hidden)
    ArtworkImage(
        art = rememberTrackArt(track, 800),
        modifier = if (hidden || description == null) slide else slide.semantics { contentDescription = description },
        corner = 22.dp,
        seed = track.album.ifBlank { track.title },
        glyph = CodaIcons.MusicNote,
        glyphSize = 72.dp,
    )
}

/**
 * The main Now Playing page: cover, title row, progress, transport, volume and the
 * bottom links. Tall screens keep one column with the cover on top; landscape phones
 * and tablets put the cover on the left and the controls on the right. A short screen
 * scales the cover down so every control still fits above the bottom bar.
 */
@Composable
internal fun PlayerBody(
    controller: CodaController,
    track: Track,
    mode: NowPlayingMode,
    wide: Boolean,
    holdSwipe: Boolean,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onClosePage: () -> Unit,
    onCoverBounds: (Rect) -> Unit = {},
    coverAlpha: () -> Float = { 1f },
) {
    // One swipe drives the cover and the title line together.
    val swipe = rememberSongSwipe(controller.player, track.id, SongSlidePart.NowPlaying, hold = holdSwipe)
    // The sleep timer bar adds a row under the progress bar, so the cover gives it room.
    val sleepTimer by SleepTimerSession.state.collectAsState()
    val sleepBarSpace = if (sleepTimer.timer == SleepTimerState.Off) 0.dp else 56.dp
    // Warm the covers of the songs on either side of this one, so a swipe or a skip
    // shows the real cover at once instead of a placeholder.
    val context = LocalContext.current
    val nextTrack = swipe.next
    val prevTrack = swipe.prev
    LaunchedEffect(track.id, nextTrack?.id, prevTrack?.id, nextTrack?.fileModifiedSec, prevTrack?.fileModifiedSec) {
        withContext(Dispatchers.IO) {
            listOfNotNull(nextTrack, prevTrack).forEach { other ->
                ArtworkLoader.preloadBitmap(context, other, 800)
                ArtworkLoader.preloadBitmap(context, other, 256)
            }
        }
    }
    // A double tap on the cover adds the song to Liked Songs; a song already liked stays liked.
    val liked = track.id in controller.liked
    // Counts the likes made by a double tap on the cover, so the heart button pops along with the burst.
    var likeBump by remember(track.id) { mutableIntStateOf(0) }
    val likeFromCover: () -> Unit = {
        if (track.id !in controller.liked) {
            controller.toggleLike(track)
            likeBump++
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding()) {
        if (wide) {
            val paneWidth = ((maxWidth - 72.dp) / 2).coerceAtLeast(120.dp)
            val paneHeight = (maxHeight - navigationBarHeight() - 16.dp).coerceAtLeast(140.dp)
            PlayerWide(controller, track, swipe, liked, likeFromCover, likeBump, mode, onOpenLyrics, onOpenQueue, onClosePage, paneWidth, paneHeight)
        } else {
            // The cover takes what is left above and below the fixed controls (larger transport row included).
            val artMax = (maxHeight - 336.dp - navigationBarHeight() - sleepBarSpace).coerceIn(140.dp, (maxWidth - 48.dp).coerceAtLeast(140.dp))
            PlayerTall(controller, track, swipe, liked, likeFromCover, likeBump, onOpenLyrics, onOpenQueue, artMax, onCoverBounds, coverAlpha)
        }
    }
}

@Composable
private fun PlayerTall(
    controller: CodaController,
    track: Track,
    swipe: SongSwipe,
    liked: Boolean,
    likeFromCover: () -> Unit,
    likeBump: Int,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    artMax: Dp,
    onCoverBounds: (Rect) -> Unit,
    coverAlpha: () -> Float,
) {
    val player = controller.player
    Column(Modifier.fillMaxSize()) {
        // The drag handle is no control for screen readers, so the page has a
        // labelled Close button in the same top band.
        Box(Modifier.fillMaxWidth()) {
            DragHandle()
            CircleButton(
                icon = CodaIcons.Close,
                onClick = { controller.showNowPlaying = false },
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 14.dp),
                contentDescription = "Close player",
                background = Color.White.copy(alpha = 0.16f),
                tint = Color.White,
                size = 36.dp,
                iconSize = 18.dp,
            )
        }
        Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 24.dp)) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                ArtworkCarousel(player, track, swipe, liked, likeFromCover, Modifier.padding(top = 2.dp).widthIn(max = artMax), onBounds = onCoverBounds, coverAlpha = coverAlpha)
            }
            Spacer(Modifier.height(14.dp))
            PlayerTitleRow(controller, track, swipe, likeBump = likeBump)
            Spacer(Modifier.height(8.dp))
            ProgressSection(player, track, qualityLabel(track)) { controller.sheet = CodaSheetState.SongInfo(track) }
            SleepTimerBar(controller, Modifier.padding(top = 10.dp))
            Spacer(Modifier.weight(1f))
            TransportRow(player)
            Spacer(Modifier.weight(1f))
            VolumeRow()
            Spacer(Modifier.height(10.dp))
        }
        // Output pill: the active audio output; tap it to pick another one.
        Box(
            Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.38f))))
                .navigationBarsPadding(),
        ) {
            OutputRow(controller, onOpenQueue, onOpenLyrics, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 6.dp))
        }
    }
}

@Composable
private fun PlayerWide(
    controller: CodaController,
    track: Track,
    swipe: SongSwipe,
    liked: Boolean,
    likeFromCover: () -> Unit,
    likeBump: Int,
    mode: NowPlayingMode,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onClosePage: () -> Unit,
    paneWidth: Dp,
    paneHeight: Dp,
) {
    val player = controller.player
    // As tall as the pane allows, never wider than the pane, with a calm cap on big tablets.
    val cover = minOf(paneWidth - 4.dp, paneHeight, 460.dp).coerceAtLeast(120.dp)
    Column(Modifier.fillMaxSize()) {
        // The two panes sit in the middle of the screen. On tall tablets their block keeps
        // a calm height instead of stretching the controls to the top and bottom edges.
        Box(Modifier.fillMaxWidth().weight(1f).cutoutSidePadding(), contentAlignment = Alignment.Center) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp).padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    ArtworkCarousel(player, track, swipe, liked, likeFromCover, Modifier.widthIn(max = cover))
                }
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    // The right pane holds the controls. Lyrics and queue open here, in the
                    // place of the controls beside the cover, and give the place back to the
                    // controls when the listener closes them; the cover never moves.
                    AnimatedContent(
                        targetState = mode,
                        modifier = Modifier.fillMaxSize(),
                        transitionSpec = {
                            (fadeIn(tween(CodaMotion.NORMAL, delayMillis = 40, easing = CodaMotion.Ease)) +
                                slideInVertically(tween(CodaMotion.SLOW, easing = CodaMotion.Ease)) { it / 22 })
                                .togetherWith(
                                    fadeOut(tween(CodaMotion.QUICK, easing = CodaMotion.Leave)) +
                                        slideOutVertically(tween(CodaMotion.NORMAL, easing = CodaMotion.Leave)) { -it / 22 },
                                )
                        },
                        label = "widePane",
                    ) { current ->
                        when (current) {
                            NowPlayingMode.Player -> Column(Modifier.fillMaxSize()) {
                                PlayerTitleRow(controller, track, swipe, likeBump = likeBump, showClose = true)
                                Spacer(Modifier.height(10.dp))
                                ProgressSection(player, track, qualityLabel(track)) { controller.sheet = CodaSheetState.SongInfo(track) }
                                SleepTimerBar(controller, Modifier.padding(top = 10.dp))
                                Spacer(Modifier.weight(1f))
                                TransportRow(player)
                                Spacer(Modifier.weight(1f))
                                VolumeRow()
                                Spacer(Modifier.height(14.dp))
                                OutputRow(controller, onOpenQueue, onOpenLyrics)
                            }
                            NowPlayingMode.Lyrics -> LyricsBody(
                                controller = controller,
                                track = track,
                                coverArt = null,
                                onBack = onClosePage,
                                inline = true,
                            )
                            NowPlayingMode.Queue -> QueueBody(
                                controller = controller,
                                onClose = onClosePage,
                                inline = true,
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.navigationBarsPadding())
    }
}

/**
 * Title, artist links, like and more; the wide layout carries the Close button in
 * this row. The title and artist line slide with the cover swipe; the like, more
 * and Close buttons stay in place.
 */
@Composable
private fun PlayerTitleRow(controller: CodaController, track: Track, swipe: SongSwipe, likeBump: Int = 0, showClose: Boolean = false) {
    val liked = track.id in controller.liked
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // The title window is narrower than the cover, so its slide is scaled to its
        // own width on every frame: the neighbours land in place when the cover does,
        // and a window built fresh uses its real width from the first frame.
        var titleWindowPx by remember { mutableIntStateOf(1) }
        val share: () -> Float = { titleWindowPx.toFloat() / swipe.windowPx.coerceAtLeast(1) }
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(end = 4.dp)
                .clipToBounds()
                .onSizeChanged { titleWindowPx = it.width.coerceAtLeast(1) },
        ) {
            TitleSlide(controller, track, offsetX = { swipe.offset * share() })
            swipe.next?.let { TitleSlide(controller, it, offsetX = { swipe.offset * share() + titleWindowPx }, hidden = true) }
            swipe.prev?.let { TitleSlide(controller, it, offsetX = { swipe.offset * share() - titleWindowPx }, hidden = true) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            LikeTap(liked = liked, onClick = { controller.toggleLike(track) }, bump = likeBump)
            IconTap(CodaIcons.More, contentDescription = "More options", onClick = { controller.sheet = CodaSheetState.NowPlayingMore(track) }, tint = Color.White)
            if (showClose) {
                CircleButton(
                    icon = CodaIcons.Close,
                    onClick = { controller.showNowPlaying = false },
                    modifier = Modifier.padding(start = 6.dp),
                    contentDescription = "Close player",
                    background = Color.White.copy(alpha = 0.16f),
                    tint = Color.White,
                    size = 36.dp,
                    iconSize = 18.dp,
                )
            }
        }
    }
}

/** One song's title and artist line in the sliding window of the title row. */
@Composable
private fun TitleSlide(controller: CodaController, track: Track, offsetX: () -> Float, hidden: Boolean = false) {
    Column(modifier = Modifier.fillMaxWidth().songSlide(offsetX, hidden)) {
        MarqueeText(track.title, modifier = Modifier.fillMaxWidth(), style = CodaType.SectionTitle, color = Color.White, fadeEdge = 20.dp)
        ArtistLinks(
            controller = controller,
            track = track,
            color = Color.White.copy(alpha = 0.86f),
            style = ArtistLineStyle,
        )
    }
}

/** Output pill and the Queue and Lyrics links. */
@Composable
private fun OutputRow(controller: CodaController, onOpenQueue: () -> Unit, onOpenLyrics: () -> Unit, modifier: Modifier = Modifier) {
    val output by AudioOutputSession.state.collectAsState()
    val outputName = output.active?.name ?: "This phone"
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.12f))
                .tap { controller.sheet = CodaSheetState.AudioOutput }
                .padding(start = 12.dp, end = 9.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CodaIcon(CodaIcons.Device, Color.White, size = 18.dp)
            Spacer(Modifier.width(7.dp))
            CodaText(
                outputName,
                style = CodaType.Secondary.sized(15f, weight = FontWeight.SemiBold),
                color = Color.White.copy(alpha = 0.95f),
                maxLines = 1,
                modifier = Modifier.widthIn(max = 190.dp),
            )
            Spacer(Modifier.width(3.dp))
            CodaIcon(CodaIcons.ChevronRight, Color.White.copy(alpha = 0.7f), size = 15.dp)
        }
        Spacer(Modifier.weight(1f))
        IconTap(CodaIcons.Queue, contentDescription = "Queue", onClick = onOpenQueue, tint = Color.White)
        Spacer(Modifier.width(4.dp))
        IconTap(CodaIcons.Lyrics, contentDescription = "Lyrics", onClick = onOpenLyrics, tint = Color.White)
    }
}

/**
 * Sleep timer bar: the time left, or the end-of-song note, with pause or resume,
 * +5 minutes and turn off. Shown in the player only while a timer is set: counting
 * down, paused, stopping at the end of the current song, or fading out.
 */
@Composable
private fun SleepTimerBar(controller: CodaController, modifier: Modifier = Modifier) {
    val snapshot by SleepTimerSession.state.collectAsState()
    val timer = snapshot.timer
    if (timer is SleepTimerState.Off) return
    // The countdown and the fade change every second; read the clock only while they run.
    val ticking = timer is SleepTimerState.Running || timer is SleepTimerState.Fading
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(ticking) {
        now = SystemClock.elapsedRealtime()
        while (ticking) {
            delay(200)
            now = SystemClock.elapsedRealtime()
        }
    }
    val banner = sleepTimerBanner(timer, now) ?: return
    val player = controller.player
    val controlFill = Color.White.copy(alpha = 0.14f)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Color.White.copy(alpha = 0.12f))
            .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CodaIcon(if (banner.fading) CodaIcons.VolumeLow else CodaIcons.Moon, Color.White.copy(alpha = 0.9f), size = 17.dp)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            CodaText(
                banner.title,
                style = CodaType.Secondary.sized(15f, weight = FontWeight.SemiBold),
                color = Color.White,
                maxLines = 1,
            )
            CodaText(
                banner.subtitle,
                style = CodaType.Caption.sized(11f),
                color = Color.White.copy(alpha = 0.75f),
                maxLines = 1,
            )
        }
        if (banner.canPause) {
            CircleButton(
                icon = if (banner.paused) CodaFilledIcons.Play else CodaFilledIcons.Pause,
                onClick = { if (banner.paused) player.resumeSleepTimer() else player.pauseSleepTimer() },
                contentDescription = if (banner.paused) "Resume sleep timer" else "Pause sleep timer",
                background = controlFill,
                tint = Color.White,
                size = 34.dp,
                iconSize = 15.dp,
            )
        }
        if (banner.canAddTime) {
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(50))
                    .background(controlFill)
                    .tap({ player.addFiveMinutesToSleepTimer() })
                    .padding(horizontal = 11.dp),
                contentAlignment = Alignment.Center,
            ) {
                CodaText(
                    "+5 min",
                    style = CodaType.Caption.sized(13f, weight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        CircleButton(
            icon = CodaIcons.Close,
            onClick = { player.cancelSleepTimer() },
            contentDescription = "Turn off timer",
            background = controlFill,
            tint = Color.White,
            size = 34.dp,
            iconSize = 14.dp,
        )
    }
}

/**
 * Progress bar, elapsed and remaining time and the quality badge. Only this small
 * part reads the position tick, so the rest of the player does not redraw every 250 ms.
 * A tap on the badge opens the song info (codec, bitrate, sample rate and more); the
 * badge can be turned off in Settings, and the time row then closes up around it.
 */
@Composable
private fun ProgressSection(player: PlayerController, track: Track, quality: String, onQualityTap: () -> Unit) {
    val duration = player.durationMs
    val position = player.positionMs
    var scrub by remember(track.id) { mutableStateOf<Float?>(null) }
    val fraction = scrub ?: if (duration > 0L) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val showBadge = AppSettings.audioBadgeState && quality.isNotEmpty()
    Column(Modifier.fillMaxWidth()) {
        ProgressSlider(
            fraction = fraction,
            scrubbing = scrub != null,
            valueText = "${formatTime(scrub?.let { (it * duration).toLong() } ?: position)} / ${formatTime(duration)}",
            onValueChange = { scrub = it },
            onValueChangeFinished = {
                scrub?.let { player.seekToFraction(it) }
                scrub = null
            },
        )
        // The time labels sit at the two ends of the row and the badge sits on the
        // middle of the row on its own: the changing width of the digits never moves it.
        Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp).heightIn(min = if (showBadge) 26.dp else 0.dp),
        ) {
            CodaText(
                formatTime(scrub?.let { (it * duration).toLong() } ?: position),
                style = CodaType.Secondary,
                color = Color.White.copy(alpha = 0.8f),
                modifier = Modifier.align(Alignment.CenterStart),
            )
            if (showBadge) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(50))
                        .tap(onClick = onQualityTap, onClickLabel = "Audio quality details", pressedScale = 0.94f),
                ) {
                    OutlinedBadge(quality)
                }
            }
            CodaText(
                "-" + formatTime((duration - position).coerceAtLeast(0L)),
                style = CodaType.Secondary,
                color = Color.White.copy(alpha = 0.8f),
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

/**
 * Progress bar: glides between the position updates so it never jumps, and
 * follows the finger at once while the user drags. Only this small composable
 * reads the animated value; its Canvas redraw is drawn by the GPU.
 */
@Composable
private fun ProgressSlider(fraction: Float, scrubbing: Boolean, valueText: String, onValueChange: (Float) -> Unit, onValueChangeFinished: () -> Unit) {
    val shown by animateFloatAsState(
        targetValue = fraction,
        animationSpec = if (scrubbing) snap() else tween(250, easing = LinearEasing),
        label = "progress",
    )
    CodaSlider(
        value = shown,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        activeColor = Color.White,
        inactiveColor = Color.White.copy(alpha = 0.30f),
        height = 22.dp,
        trackHeight = 5.dp,
        label = "Playback position",
        valueText = valueText,
    )
}

@Composable
private fun TransportRow(player: PlayerController) {
    val shuffleOn = player.queue.shuffled
    val repeat = player.repeatMode
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        TransportToggle(CodaIcons.Shuffle, contentDescription = "Shuffle", active = shuffleOn, onClick = { player.setShuffle(!shuffleOn) })
        TransportButton(CodaFilledIcons.Previous, contentDescription = "Previous song", onClick = { player.previous() }, size = 42.dp)
        PlayPauseButton(player)
        TransportButton(CodaFilledIcons.Next, contentDescription = "Next song", onClick = { player.next() }, size = 42.dp)
        TransportToggle(
            icon = if (repeat == RepeatMode.One) CodaIcons.RepeatOne else CodaIcons.Repeat,
            contentDescription = if (repeat == RepeatMode.One) "Repeat one" else "Repeat",
            active = repeat != RepeatMode.Off,
            onClick = { player.cycleRepeat() },
        )
    }
}

/** Play/pause: the icon swaps with a short spring so the button never looks frozen. */
@Composable
private fun PlayPauseButton(player: PlayerController) {
    Box(Modifier.size(80.dp).clip(CircleShape).tap({ player.togglePlayPause() }, pressedScale = 0.86f), contentAlignment = Alignment.Center) {
        AnimatedContent(
            targetState = player.isPlaying,
            transitionSpec = {
                (fadeIn(tween(CodaMotion.QUICK, easing = CodaMotion.Ease)) +
                    scaleIn(spring(dampingRatio = 0.5f, stiffness = 520f), initialScale = 0.55f)) togetherWith
                    (fadeOut(tween(110, easing = CodaMotion.Leave)) +
                        scaleOut(tween(CodaMotion.QUICK, easing = CodaMotion.Leave), targetScale = 0.55f))
            },
            label = "playPause",
        ) { playing ->
            Image(
                imageVector = if (playing) CodaFilledIcons.Pause else CodaFilledIcons.Play,
                contentDescription = localizedText(if (playing) "Pause" else "Play"),
                modifier = Modifier.size(56.dp),
                colorFilter = ColorFilter.tint(Color.White),
            )
        }
    }
}

@Composable
private fun TransportButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit, size: Dp) {
    Box(Modifier.size(58.dp).clip(CircleShape).tap(onClick, pressedScale = 0.8f), contentAlignment = Alignment.Center) {
        Image(imageVector = icon, contentDescription = localizedText(contentDescription), modifier = Modifier.size(size), colorFilter = ColorFilter.tint(Color.White))
    }
}

@Composable
private fun TransportToggle(icon: ImageVector, contentDescription: String, active: Boolean, onClick: () -> Unit) {
    val fill by animateColorAsState(
        targetValue = if (active) Color.White.copy(alpha = 0.18f) else Color.Transparent,
        animationSpec = tween(200, easing = CodaMotion.Ease),
        label = "toggleFill",
    )
    val tint by animateColorAsState(
        targetValue = if (active) Color.White else Color.White.copy(alpha = 0.85f),
        animationSpec = tween(200, easing = CodaMotion.Ease),
        label = "toggleTint",
    )
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(fill)
            .tap(onClick, pressedScale = 0.84f)
            // Screen readers announce whether the toggle is on.
            .semantics { toggleableState = if (active) ToggleableState.On else ToggleableState.Off },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = icon,
            contentDescription = localizedText(contentDescription),
            modifier = Modifier.size(23.dp),
            colorFilter = ColorFilter.tint(tint),
        )
    }
}

@Composable
private fun VolumeRow() {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val max = remember { (audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 1).coerceAtLeast(1) }
    var volume by remember { mutableIntStateOf(audio?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0) }
    // The volume buttons change the music stream behind Compose's back: follow the system
    // volume setting, so the slider moves the moment a phone button is pressed.
    DisposableEffect(audio, context) {
        val resolver = context.applicationContext.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                audio?.let { volume = it.getStreamVolume(AudioManager.STREAM_MUSIC) }
            }
        }
        val watches = listOf(
            runCatching { Settings.System.CONTENT_URI }.getOrNull(),
            runCatching { Settings.System.getUriFor("volume_music") }.getOrNull(),
        ).filterNotNull()
        watches.forEach { uri -> runCatching { resolver.registerContentObserver(uri, true, observer) } }
        onDispose { runCatching { resolver.unregisterContentObserver(observer) } }
    }
    val fraction = (volume.toFloat() / max).coerceIn(0f, 1f)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CodaIcon(CodaIcons.VolumeLow, Color.White.copy(alpha = 0.9f), size = 20.dp)
        CodaSlider(
            value = fraction,
            onValueChange = { f ->
                val v = (f * max).roundToInt().coerceIn(0, max)
                if (audio != null) runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0) }
                volume = v
            },
            modifier = Modifier.weight(1f),
            activeColor = Color.White,
            inactiveColor = Color.White.copy(alpha = 0.30f),
            height = 24.dp,
            trackHeight = 5.dp,
            label = "Volume",
            valueText = "${(fraction * 100).roundToInt()}%",
        )
        CodaIcon(CodaIcons.VolumeHigh, Color.White.copy(alpha = 0.9f), size = 20.dp)
    }
}

/** Lyrics page: small header with the song facts, then the big scrolling lines. */
@Composable
internal fun LyricsBody(
    controller: CodaController,
    track: Track,
    coverArt: ImageBitmap?,
    onBack: () -> Unit,
    inline: Boolean = false,
    handover: PullHandover? = null,
    onCoverBounds: ((Rect) -> Unit)? = null,
    coverAlpha: () -> Float = { 1f },
    entryLift: () -> Float = { 0f },
) {
    val player = controller.player
    val liked = track.id in controller.liked
    val context = controller.context
    val scope = rememberCoroutineScope()
    // Imported or edited lyrics and a lyrics folder scan change what this song shows,
    // so the page reads the lyrics again when either store changes.
    val importedLyrics = ImportedLyricsStore.lyrics
    val folderLyrics = ExternalLyricsStore.lyrics
    var lyrics by remember(track.id) { mutableStateOf<Lyrics?>(null) }
    var loaded by remember(track.id) { mutableStateOf(false) }
    // The loading line only shows when a slow read leaves the page empty for a moment:
    // local lyrics load in a frame or two, so most opens go straight to the lines.
    var slowLoad by remember(track.id) { mutableStateOf(false) }
    // What the import button or the folder search last said, shown under the buttons.
    var notice by remember(track.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(track.id, importedLyrics, folderLyrics) {
        lyrics = LyricsSource.load(context, track)
        loaded = true
    }
    LaunchedEffect(track.id, loaded) {
        if (!loaded) {
            delay(160)
            slowLoad = true
        }
    }
    val folderUri = AppSettings.lrcFolderUriState
    val scanningFolder = ExternalLyricsStore.scanning
    val importLyrics = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = readLyricsDocument(context, uri)?.trim()
                if (raw.isNullOrEmpty() || LyricsParser.parse(raw) == null) {
                    notice = "No lyrics found in that file"
                } else {
                    notice = null
                    ImportedLyricsStore.save(context, track.id, raw)
                }
            }
        }
    }
    val searchFolder: () -> Unit = {
        if (folderUri.isNotBlank() && !ExternalLyricsStore.scanning) {
            scope.launch {
                val matched = LyricsFolderScanner.scan(context, folderUri, controller.tracks)
                notice = when {
                    !ExternalLyricsStore.scanned -> "Could not read the lyrics folder"
                    matched == 0 -> "No lyrics file matched a song"
                    else -> null
                }
            }
        }
    }
    val current = lyrics
    val syncedState = rememberLazyListState()
    val plainScroll = rememberScrollState()
    val synced = current?.synced == true
    // The lyrics look and delays come from the lyrics settings sheet, so changes show at once.
    val display = AppSettings.lyricsDisplayState
    val delayMs = totalLyricsDelayMs(display.delayMs, AppSettings.lyricsSongDelay(track.id))
    // Translations come from the file itself (TTML); nothing is fetched online. A file with
    // more than one translation language gets a chip for each, and the first is shown
    // until the listener picks another.
    val translationLangs = remember(current) { current?.translationLanguages.orEmpty() }
    var pickedLang by rememberSaveable(track.id) { mutableStateOf<String?>(null) }
    val translationLang = pickedLang?.let { pick -> translationLangs.firstOrNull { it.equals(pick, ignoreCase = true) } }
        ?: translationLangs.firstOrNull()
    val showLangChips = translationLangs.size > 1
    // A fast swipe that arrives as one lift scrolls this list back toward its top through
    // the page handover, the way a drag with move events would.
    SideEffect {
        handover?.scrollList = { travel ->
            val used = if (synced) syncedState.dispatchRawDelta(-travel) else plainScroll.dispatchRawDelta(-travel)
            -used
        }
    }
    // The lines fade up when they arrive instead of popping in.
    val reveal = remember(track.id) { Animatable(0f) }
    LaunchedEffect(track.id, current) {
        if (current != null) {
            reveal.snapTo(0f)
            reveal.animateTo(1f, tween(440, easing = CodaMotion.Ease))
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxHeight < 480.dp
        // Inline is the landscape side pane: the page sits beside the cover, inside the
        // player, with a small header of its own and no system bar insets.
        val topPad = (if (inline) 54.dp else statusBarHeight() + if (compact) 74.dp else 108.dp) + if (showLangChips) 38.dp else 0.dp
        val nav = if (inline) 0.dp else navigationBarHeight()
        // On wide displays the lines keep a comfortable reading measure in the middle.
        val side = if (inline) 0.dp else ((maxWidth - 680.dp) / 2).coerceAtLeast(if (compact) 20.dp else 24.dp)
        // Lines dissolve into the backdrop toward the bottom edge: a soft alpha fade over
        // the page itself, never a dark box laid over the text.
        val bottomFade = if (inline) 32.dp else 72.dp + nav
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val h = bottomFade.toPx().coerceAtMost(size.height)
                    drawRect(
                        brush = Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = size.height - h, endY = size.height),
                        topLeft = Offset(0f, size.height - h),
                        size = Size(size.width, h),
                        blendMode = BlendMode.DstIn,
                    )
                },
        ) {
            Column(Modifier.fillMaxSize()) {
                // Landscape side pane: the header takes its own place above the list on the
                // page colour itself, so the top of the pane blends into the page: no band,
                // no blur strip and no cut shape over the lines.
                if (inline) {
                    // No start padding: the title sits on the same left edge as the lines below it.
                    Column(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = if (showLangChips) 8.dp else 18.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CodaText("Lyrics", style = CodaType.SectionTitle, color = Color.White, maxLines = 1, modifier = Modifier.weight(1f))
                            IconTap(CodaIcons.Settings, contentDescription = "Lyrics settings", onClick = { controller.sheet = CodaSheetState.LyricsSettings(track) }, tint = Color.White)
                            CircleButton(CodaIcons.Close, onClick = onBack, contentDescription = "Back", background = Color.White.copy(alpha = 0.16f), tint = Color.White, size = 34.dp, iconSize = 17.dp)
                        }
                        if (showLangChips) {
                            TranslationLangRow(translationLangs, translationLang, { pickedLang = it })
                        }
                    }
                }
                Box(
                    Modifier.fillMaxWidth().weight(1f).graphicsLayer {
                        // Loading and empty states show at once; loaded lines rise in softly.
                        val shown = if (current != null) reveal.value else 1f
                        alpha = shown
                        translationY = (1f - shown) * 16.dp.toPx() + entryLift()
                    },
                ) {
                    when {
                        current == null && !loaded -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            androidx.compose.animation.AnimatedVisibility(
                                visible = slowLoad,
                                enter = fadeIn(tween(CodaMotion.NORMAL, easing = CodaMotion.Ease)),
                                exit = fadeOut(tween(CodaMotion.QUICK, easing = CodaMotion.Leave)),
                            ) {
                                CodaText("Loading lyrics…", style = CodaType.Body, color = Color.White.copy(alpha = 0.6f))
                            }
                        }
                        current == null || current.lines.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = if (compact) 20.dp else 28.dp, vertical = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                CodaText("No lyrics for this song", style = CodaType.CardTitle, color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center)
                                Spacer(Modifier.height(14.dp))
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    PillButton(
                                        text = "Import lyrics file",
                                        onClick = { importLyrics.launch(arrayOf("*/*")) },
                                        icon = CodaIcons.UploadSimple,
                                        background = Color.White.copy(alpha = 0.16f),
                                        foreground = Color.White,
                                        height = 38.dp,
                                    )
                                    PillButton(
                                        text = if (scanningFolder) "Searching lyrics folder…" else "Search lyrics folder",
                                        onClick = searchFolder,
                                        icon = CodaIcons.Folder,
                                        background = Color.White.copy(alpha = 0.16f),
                                        foreground = Color.White,
                                        height = 38.dp,
                                        enabled = folderUri.isNotBlank() && !scanningFolder,
                                    )
                                }
                                if (folderUri.isBlank()) {
                                    Spacer(Modifier.height(12.dp))
                                    CodaText(
                                        "Choose a lyrics folder in Settings, then search it here.",
                                        style = CodaType.Caption,
                                        color = Color.White.copy(alpha = 0.7f),
                                        textAlign = TextAlign.Center,
                                    )
                                }
                                val emptyNotice = notice
                                if (emptyNotice != null) {
                                    Spacer(Modifier.height(10.dp))
                                    CodaText(
                                        emptyNotice,
                                        style = CodaType.Secondary,
                                        color = Color.White.copy(alpha = 0.85f),
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                        current.synced -> {
                            val scrolled = syncedState.firstVisibleItemIndex > 0 || syncedState.firstVisibleItemScrollOffset > 0
                            val list: @Composable () -> Unit = {
                                SyncedLyrics(
                                    lyrics = current,
                                    player = player,
                                    state = syncedState,
                                    translationLang = translationLang,
                                    topPad = if (inline) 0.dp else topPad,
                                    // The inline pane pads past its bottom fade, so the last line scrolls clear of it.
                                    bottomPad = if (inline) 40.dp else (if (compact) 160.dp else 240.dp) + nav,
                                    sidePad = side,
                                    compact = compact,
                                    delayMs = delayMs,
                                    textScale = display.textScale,
                                    bold = display.bold,
                                    centered = display.centered,
                                    follow = display.follow,
                                    wordAnimation = display.wordAnimation,
                                    onSeek = { player.seekTo(it) },
                                )
                            }
                            // The inline pane keeps its lines below its header, so nothing passes
                            // under the header and no blur strip is needed there.
                            if (inline) list() else ScrollEdgeBlur(visible = scrolled, bandHeight = topPad + 16.dp, modifier = Modifier.fillMaxSize(), tint = Color.Transparent) { list() }
                        }
                        else -> {
                            val list: @Composable () -> Unit = {
                                PlainLyrics(
                                    current.lines,
                                    plainScroll,
                                    if (inline) 0.dp else topPad,
                                    if (inline) 40.dp else 120.dp + nav,
                                    side,
                                    compact,
                                    textScale = display.textScale,
                                    bold = display.bold,
                                    centered = display.centered,
                                    translationLang = translationLang,
                                )
                            }
                            if (inline) list() else ScrollEdgeBlur(visible = plainScroll.value > 0, bandHeight = topPad + 16.dp, modifier = Modifier.fillMaxSize(), tint = Color.Transparent) { list() }
                        }
                    }
                }
            }
            // Tall page: the header floats over the lines on a soft dark scrim, so the title
            // stays clear over the lines that scroll under it.
            if (!inline) {
                val headerScrim = Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.90f),
                    0.85f to Color.Black.copy(alpha = 0.82f),
                    1f to Color.Transparent,
                )
                Column(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(headerScrim)
                        .statusBarsPadding()
                        .padding(bottom = if (compact) 12.dp else 20.dp),
                ) {
                    // The drag handle is no control for screen readers, so the header has
                    // a labelled Back button in the same top band, like the Queue page.
                    if (!compact) {
                        Box(Modifier.fillMaxWidth()) {
                            DragHandle()
                            CircleButton(
                                icon = CodaIcons.Close,
                                onClick = onBack,
                                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 14.dp),
                                contentDescription = "Back",
                                background = Color.White.copy(alpha = 0.16f),
                                tint = Color.White,
                                size = 36.dp,
                                iconSize = 18.dp,
                            )
                        }
                    }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = if (compact) 10.dp else 2.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Tap the cover at the top to go back to the player page.
                    val coverBackLabel = localizedText("Back to player")
                    Box(
                        modifier = Modifier
                            .size(if (compact) 44.dp else 60.dp)
                            .onGloballyPositioned { onCoverBounds?.invoke(it.boundsInRoot()) }
                            .graphicsLayer { alpha = coverAlpha() }
                            .clip(RoundedCornerShape(13.dp))
                            // The cover has no text, so its description names the button; no second click label.
                            .tap(onBack, pressedScale = 0.92f)
                            .semantics { contentDescription = coverBackLabel },
                    ) {
                        ArtworkImage(
                            coverArt,
                            Modifier.fillMaxSize(),
                            corner = 13.dp,
                            seed = track.album.ifBlank { track.title },
                            glyph = CodaIcons.MusicNote,
                            glyphSize = 22.dp,
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        CodaText(track.title, style = CodaType.CardTitle.sized(17f), color = Color.White, maxLines = 1)
                        ArtistLinks(
                            controller = controller,
                            track = track,
                            color = Color.White.copy(alpha = 0.82f),
                            style = CodaType.Secondary.sized(15f),
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LikeTap(liked = liked, onClick = { controller.toggleLike(track) }, iconSize = 22.dp)
                        IconTap(CodaIcons.Settings, contentDescription = "Lyrics settings", onClick = { controller.sheet = CodaSheetState.LyricsSettings(track) }, tint = Color.White)
                        IconTap(CodaIcons.More, contentDescription = "More options", onClick = { controller.sheet = CodaSheetState.NowPlayingMore(track) }, tint = Color.White)
                        if (compact) {
                            Spacer(Modifier.width(2.dp))
                            CircleButton(
                                icon = CodaIcons.Close,
                                onClick = onBack,
                                contentDescription = "Back",
                                background = Color.White.copy(alpha = 0.16f),
                                tint = Color.White,
                                size = 36.dp,
                                iconSize = 18.dp,
                            )
                        }
                    }
                }
                // Under the header row, when the file holds more than one translation language.
                if (showLangChips) {
                    TranslationLangRow(
                        languages = translationLangs,
                        chosen = translationLang,
                        onPick = { pickedLang = it },
                        modifier = Modifier.padding(start = 20.dp, end = 10.dp, top = 2.dp, bottom = if (compact) 2.dp else 8.dp),
                    )
                }
                }
            }
        }
    }
}

@Composable
private fun SyncedLyrics(
    lyrics: Lyrics,
    player: PlayerController,
    state: LazyListState,
    translationLang: String?,
    topPad: Dp,
    bottomPad: Dp,
    sidePad: Dp,
    compact: Boolean,
    delayMs: Int,
    textScale: Float,
    bold: Boolean,
    centered: Boolean,
    follow: Boolean,
    wordAnimation: Boolean,
    onSeek: (Long) -> Unit,
) {
    val lines = lyrics.lines
    // Every line lays out in one fixed style (the active size and weight); the sung line
    // grows into it on a graphics layer instead of re-laying out text every frame. That
    // keeps every line the same height, so the list never shifts when the active line
    // changes, and the whole animation runs on the GPU.
    val activeStyle = remember(textScale, bold) {
        alloStyle(30f * textScale, 38f * textScale, if (bold) FontWeight.Bold else FontWeight.SemiBold, tracking = -0.3f, roundness = AlloRound.Title)
    }
    // Background (harmony) lines read a little smaller than the main lines.
    val quietStyle = remember(activeStyle) { activeStyle.scaled(LYRICS_BACKGROUND_SCALE) }
    // The word-by-word fill rides the frame clock while a word-timed song is open.
    val wordTime = if (wordAnimation && lyrics.wordSynced) rememberSmoothLyricTimeMs(player, delayMs) else null
    // The active line is also washed left to right across the time of the line, so even
    // a line without word timings fills smoothly as it is sung.
    val lineTime = rememberSmoothLyricTimeMs(player, delayMs)

    // Only the active line index is state here, so the page redraws when the line changes, not on every tick.
    // The delay shifts the reading time: a later delay shows each line later.
    val activeState = remember(lines, player, delayMs) {
        derivedStateOf { LyricsParser.activeLineIndex(lines, lyricsTimeMs(player.positionMs, delayMs)) }
    }
    val active = activeState.value
    // The list follows the line being sung, but only until the listener scrolls the lyrics
    // by hand: then it stays where they put them, so the lines are never pulled back to
    // the line being sung while they read, and a downward pull toward the close gesture
    // always scrolls back to the top and then slides the page away. Following starts
    // again when they tap a line, and when the page is opened again. With Follow the song
    // off in the lyrics settings sheet, the list never follows on its own.
    var following by remember(lines, follow) { mutableStateOf(follow) }
    // The first time the lines are placed, the list is put straight at the line being sung
    // while the page is still fading in, so it never scrolls into view. Later line changes
    // glide.
    var firstPlace by remember(lines) { mutableStateOf(true) }
    LaunchedEffect(active, following, follow) {
        if (active != null && lines.isNotEmpty() && follow && following) {
            // Keep the line being sung in the upper part of the page, with the line just sung
            // above it and the next lines in view below it, as the list glides line by line.
            val target = (active - 1).coerceIn(0, lines.size - 1)
            if (firstPlace) {
                firstPlace = false
                state.scrollToItem(target)
            } else {
                state.animateScrollToItem(target)
            }
        }
    }
    // Watches for a drag by hand without taking the drag from the list. The follow stops
    // only when the lines themselves move under the finger: a pull on the page at its top
    // leaves the list where it is, so the lyrics keep following the song.
    val dragWatch = Modifier.pointerInput(lines) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val startIndex = state.firstVisibleItemIndex
            val startOffset = state.firstVisibleItemScrollOffset
            var dragging = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!dragging && abs(change.position.y - down.position.y) > viewConfiguration.touchSlop) dragging = true
                if (dragging && (state.firstVisibleItemIndex != startIndex || state.firstVisibleItemScrollOffset != startOffset)) {
                    following = false
                    break
                }
                if (!change.pressed) break
            }
        }
    }
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize().then(dragWatch),
        contentPadding = PaddingValues(top = topPad + if (compact) 18.dp else 40.dp, bottom = bottomPad, start = sidePad, end = sidePad),
        verticalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 16.dp),
    ) {
        itemsIndexed(lines) { index, line ->
            val distance = if (active == null) 99 else abs(index - active)
            val background = line.background
            // Duet lines take the colour of their singer; solo lines stay white.
            val tint = duetTint(duetTintSlot(line.agent, lyrics.agents))
            val translation = line.translationFor(translationLang)
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                SyncedLyricLine(
                    line = line,
                    active = index == active,
                    distance = distance,
                    style = if (background) quietStyle else activeStyle,
                    centered = centered,
                    tint = tint,
                    background = background,
                    wordAnimation = wordAnimation,
                    wordTime = wordTime,
                    sweep = {
                        val start = line.timeMs
                        if (start == null) {
                            1f
                        } else {
                            val end = lines.getOrNull(index + 1)?.timeMs?.takeIf { it > start } ?: (start + 3500L)
                            val elapsed = lineTime.value - start
                            (elapsed.toFloat() / (end - start).toFloat()).coerceIn(0f, 1f)
                        }
                    },
                    // Tapping a line seeks to it and, with following on, lets the list follow the song again.
                    // The delay shifts the seek: the line is reached when the position minus the delay gets to it.
                    onSeek = { time ->
                        if (follow) following = true
                        onSeek(lyricsSeekMs(time, delayMs))
                    },
                )
                if (translation != null) {
                    LyricTranslationRow(
                        text = translation,
                        active = index == active,
                        distance = distance,
                        tint = tint,
                        centered = centered,
                        textScale = textScale,
                        background = background,
                    )
                }
            }
        }
    }
}

// Duet colours: the first singer stays white like a solo song; each further singer
// gets a soft colour that reads on the dark backdrop.
private val DuetTints = listOf(
    Color.White,
    Color(0xFFFFC46B),
    Color(0xFF8ECBFF),
    Color(0xFFC9A6FF),
    Color(0xFF8FE6C0),
)

/** The text colour of a line: white for a solo song, the singer's colour in a duet. */
private fun duetTint(slot: Int?): Color = if (slot == null) Color.White else DuetTints[slot % DuetTints.size]

/** The same style at a smaller size, for background (harmony) lines. */
private fun TextStyle.scaled(factor: Float): TextStyle =
    copy(fontSize = fontSize * factor, lineHeight = lineHeight * factor)

/**
 * The language chips of a song's translations (TTML). The chosen language is filled
 * white, the others sit on a soft white tint. A file with one language shows no chips.
 */
@Composable
private fun TranslationLangRow(
    languages: List<String>,
    chosen: String?,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        languages.forEach { lang ->
            val isChosen = lang.equals(chosen, ignoreCase = true)
            val label = remember(lang, locale) { translationLanguageLabel(lang, locale) }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (isChosen) Color.White else Color.White.copy(alpha = 0.16f))
                    .semantics { selected = isChosen }
                    .tap { onPick(lang) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                CodaText(
                    label,
                    style = CodaType.Secondary.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isChosen) Color.Black else Color.White,
                    maxLines = 1,
                )
            }
        }
    }
}

/** A translated line under the original line: smaller, dimmer and in the same colour. */
@Composable
private fun LyricTranslationRow(
    text: String,
    active: Boolean,
    distance: Int,
    tint: Color,
    centered: Boolean,
    textScale: Float,
    background: Boolean,
) {
    val targetAlpha = when {
        active -> 0.88f
        distance == 1 -> 0.58f
        distance == 2 -> 0.42f
        else -> 0.30f
    } * if (background) LYRICS_BACKGROUND_ALPHA else 1f
    val alpha by animateFloatAsState(targetAlpha, tween(if (active) 420 else 360, easing = CodaMotion.Ease), label = "lyricTranslation")
    val style = remember(textScale, background) {
        val base = alloStyle(17f * textScale, 23f * textScale, FontWeight.Normal, tracking = 0.01f, roundness = AlloRound.Body)
        if (background) base.scaled(LYRICS_BACKGROUND_SCALE) else base
    }
    CodaText(
        text = text,
        style = style,
        color = tint.copy(alpha = alpha.coerceIn(0f, 1f)),
        textAlign = if (centered) TextAlign.Center else TextAlign.Start,
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * The lyric time (position minus delay) for word-by-word animation. The player reads
 * its position four times a second, so between reads this rides the frame clock at the
 * current playback speed to keep the word fill smooth. The frame loop never restarts
 * when a position report arrives: each report only corrects drift, and a stale report
 * never moves the clock backward, so word fill and the word float stay steady. Only the
 * words of the line being sung read [State.value], on their draw layers.
 */
@Composable
private fun rememberSmoothLyricTimeMs(player: PlayerController, delayMs: Int): State<Long> {
    val smooth = remember { mutableLongStateOf(player.positionMs - delayMs) }
    val playing = player.isPlaying
    val observed = player.positionMs
    val speed = PlaybackToolsSession.state.collectAsState().value.currentSpeed
    val latestObserved = rememberUpdatedState(observed)
    // Paused (or after a seek while paused), the clock rests exactly on the player position.
    LaunchedEffect(observed, playing) {
        if (!playing) smooth.longValue = observed - delayMs
    }
    LaunchedEffect(playing, delayMs, speed) {
        val start = latestObserved.value - delayMs
        smooth.longValue = start
        if (!playing || speed <= 0f) return@LaunchedEffect
        var anchorMs = start
        var anchorNs = -1L
        while (true) {
            withFrameNanos { now ->
                if (anchorNs < 0L) anchorNs = now
                var predicted = anchorMs + ((now - anchorNs) / 1_000_000.0 * speed).toLong()
                val reported = latestObserved.value - delayMs
                if (reported > predicted + 80L || reported < predicted - 400L) {
                    // A seek or a fresh start: put the clock where the player is.
                    anchorMs = reported
                    anchorNs = now
                    predicted = reported
                } else if (reported > predicted) {
                    // Small forward drift: ease the clock onto the report, at most a few ms per frame.
                    val nudge = minOf(reported - predicted, 4L)
                    anchorMs += nudge
                    anchorNs = now
                    predicted += nudge
                }
                // A report behind the clock is stale (the player reports four times a second): ignore it.
                smooth.longValue = predicted
            }
        }
    }
    return smooth
}

/**
 * A word-timed line drawn as its single words. On the line being sung each word
 * brightens from its dim unsung look to the line's tint as it is sung, and the word
 * being sung floats up a little (the karaoke fill with a soft float). Other lines show
 * their words at the normal line fade. [timeState] is null when the line is not being
 * sung. The word clock is read on each word's draw layer only, so the words never
 * recompose or re-lay out frame by frame.
 */
@Composable
private fun LyricWordLine(
    line: LyricLine,
    timeState: State<Long>?,
    style: TextStyle,
    tint: Color,
    centered: Boolean,
) {
    val slots = remember(line) { lyricWordSlots(line) }
    val gap = with(LocalDensity.current) { (style.fontSize.toDp() * 0.26f).coerceAtLeast(2.dp) }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start,
        verticalArrangement = Arrangement.Top,
    ) {
        slots.forEach { slot ->
            BasicText(
                text = slot.word.text,
                style = style.copy(color = tint),
                modifier = Modifier
                    .padding(end = if (slot.spaceAfter) gap else 0.dp)
                    .graphicsLayer {
                        // Read the word clock only here, on the draw layer: no recomposition
                        // and no text re-layout as the song plays, so the fill stays smooth.
                        val time = timeState?.value
                        if (time == null) {
                            alpha = 1f
                        } else {
                            val state = lyricWordState(slot.word, time)
                            // Sung words are full white; words not yet reached stay dim and fill as they are sung.
                            alpha = 0.34f + 0.66f * state.fill
                        }
                    },
            )
        }
    }
}

/** Idle lines draw at this share of the active size, grown on a layer with no layout change. */
private const val LYRIC_IDLE_SCALE = 25f / 30f

/** Share of the colour the not-yet-sung part of the active line shows before the wash reaches it. */
private const val UNSUNG_ACTIVE_LINE_ALPHA = 0.36f

/**
 * One synced line. The line being sung grows into the larger bold look, brightens
 * and picks up a soft glow; the line that was just sung settles back. Grow, glow and
 * brightness move on the same calm curve, on layers of their own, so the page never
 * shifts and the motion stays smooth. Lines with word timings fill word by word
 * while Word animation is on; duet lines take their singer's colour; background
 * (harmony) lines read smaller and dimmer. A tap on any line seeks the song to it.
 */
@Composable
private fun SyncedLyricLine(
    line: LyricLine,
    active: Boolean,
    distance: Int,
    style: TextStyle,
    centered: Boolean,
    tint: Color,
    background: Boolean,
    wordAnimation: Boolean,
    wordTime: State<Long>?,
    sweep: () -> Float,
    onSeek: (Long) -> Unit,
) {
    val targetAlpha = when {
        active -> 1f
        distance == 1 -> 0.58f
        distance == 2 -> 0.36f
        distance == 3 -> 0.22f
        else -> 0.15f
    } * if (background) LYRICS_BACKGROUND_ALPHA else 1f
    // Read on draw layers only: the lines never recompose frame by frame while they grow or fade.
    val emphasisState = animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(if (active) 460 else 380, easing = CodaMotion.Ease),
        label = "lyricGrow",
    )
    val alphaState = animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(if (active) 420 else 360, easing = CodaMotion.Ease),
        label = "lyricAlpha",
    )
    // Lines away from the one being sung soften and blur with distance, so the active
    // line stands clear while its neighbours stay readable.
    val blur by animateFloatAsState(
        targetValue = when {
            active -> 0f
            distance == 1 -> 1.1f
            distance == 2 -> 2.2f
            else -> 3.2f
        } * if (background) 0.6f else 1f,
        animationSpec = tween(if (active) 420 else 340, easing = CodaMotion.Ease),
        label = "lyricBlur",
    )
    val blurLayer = if (blur > 0.05f) Modifier.blur(blur.dp, BlurredEdgeTreatment.Unbounded) else Modifier
    val lineLayer = Modifier.graphicsLayer {
        val scale = LYRIC_IDLE_SCALE + (1f - LYRIC_IDLE_SCALE) * emphasisState.value
        scaleX = scale
        scaleY = scale
        alpha = alphaState.value
        transformOrigin = TransformOrigin(if (centered) 0.5f else 0f, 0f)
    }
    val lineTap = Modifier
        .fillMaxWidth()
        .then(if (line.timeMs != null) Modifier.tap(onClick = { onSeek(line.timeMs) }, pressedScale = 0.985f) else Modifier)
    val activeStyle = remember(style, tint) {
        style.copy(shadow = Shadow(tint.copy(alpha = 0.22f), Offset.Zero, blurRadius = 16f))
    }
    if (wordAnimation && line.words.isNotEmpty() && wordTime != null) {
        val lineLabel = line.text
        Box(modifier = lineTap.then(blurLayer).then(lineLayer).semantics { contentDescription = lineLabel }) {
            LyricWordLine(
                line = line,
                timeState = if (active) wordTime else null,
                style = if (active) activeStyle else style,
                tint = tint,
                centered = centered,
            )
        }
        return
    }
    // The active line is a dim base with a bright copy washed in from left to right as the
    // line is sung. The bright copy is drawn only; the base keeps the text and click semantics.
    if (active && line.timeMs != null) {
        val text = line.text.ifBlank { " " }
        val align = if (centered) TextAlign.Center else TextAlign.Start
        val washLayer = Modifier.graphicsLayer {
            val scale = LYRIC_IDLE_SCALE + (1f - LYRIC_IDLE_SCALE) * emphasisState.value
            scaleX = scale
            scaleY = scale
            alpha = alphaState.value
            transformOrigin = TransformOrigin(if (centered) 0.5f else 0f, 0f)
        }.drawWithContent {
            val s = sweep().coerceIn(0f, 1f)
            clipRect(right = size.width * s) { this@drawWithContent.drawContent() }
        }
        Box(modifier = Modifier.fillMaxWidth()) {
            CodaText(
                text = text,
                style = style,
                color = tint.copy(alpha = UNSUNG_ACTIVE_LINE_ALPHA),
                textAlign = align,
                modifier = lineTap.then(lineLayer),
            )
            CodaText(
                text = text,
                style = activeStyle,
                color = tint,
                textAlign = align,
                modifier = Modifier.clearAndSetSemantics {}.then(washLayer),
            )
        }
        return
    }
    CodaText(
        text = line.text.ifBlank { " " },
        style = if (active) activeStyle else style,
        color = tint,
        textAlign = if (centered) TextAlign.Center else TextAlign.Start,
        // No clip: the soft glow of a growing line must be free to spread past the text box.
        modifier = lineTap.then(blurLayer).then(lineLayer),
    )
}

@Composable
private fun PlainLyrics(
    lines: List<LyricLine>,
    scroll: ScrollState,
    topPad: Dp,
    bottomPad: Dp,
    sidePad: Dp,
    compact: Boolean,
    textScale: Float,
    bold: Boolean,
    centered: Boolean,
    translationLang: String?,
) {
    val style = remember(textScale, bold) {
        alloStyle(20f * textScale, 29f * textScale, if (bold) FontWeight.SemiBold else FontWeight.Normal, tracking = -0.05f, roundness = AlloRound.Title)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(start = sidePad, end = sidePad, top = topPad + if (compact) 14.dp else 16.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 15.dp),
    ) {
        lines.forEach { line ->
            val translation = line.translationFor(translationLang)
            if (translation == null) {
                CodaText(
                    line.text,
                    style = style,
                    color = Color.White.copy(alpha = 0.88f),
                    textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    CodaText(
                        line.text,
                        style = style,
                        color = Color.White.copy(alpha = 0.88f),
                        textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                    )
                    CodaText(
                        translation,
                        style = style.scaled(0.68f),
                        color = Color.White.copy(alpha = 0.62f),
                        textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                    )
                }
            }
        }
    }
}

/** Queue page: the playing song and everything after it, on the same blurred backdrop. */
@Composable
internal fun QueueBody(
    controller: CodaController,
    onClose: () -> Unit,
    inline: Boolean = false,
    handover: PullHandover? = null,
    entryLift: () -> Float = { 0f },
) {
    val player = controller.player
    val queue = player.queue
    val nav = navigationBarHeight()
    val state = rememberLazyListState()
    // A fast swipe that arrives as one lift scrolls this list back toward its top through
    // the page handover, the way a drag with move events would.
    SideEffect {
        handover?.scrollList = { travel -> -state.dispatchRawDelta(-travel) }
    }
    val view = LocalView.current
    val density = LocalDensity.current
    // The rows as shown. A drag moves them here at once, so the list follows the finger
    // without waiting for the player; the player's queue takes the new order on drop.
    val entries = remember(queue.items, queue.currentIndex) {
        mutableStateListOf<ReorderEntry>().apply {
            queue.items.forEachIndexed { index, track ->
                add(ReorderEntry(track, key = index.toLong(), active = index == queue.currentIndex))
            }
        }
    }
    val reorder = remember(entries) {
        ReorderState(
            entries = entries,
            listState = state,
            firstRowItem = 1, // the "NOW PLAYING" header is item 0
            onStep = { CodaHaptics.step(view) },
            onDrop = { from, to -> player.moveQueueItem(from, to) },
        )
    }
    // A held row handle keeps the page from pulling down: the handle drag takes the
    // moves first (on the initial pass), so the list never scrolls under it and the
    // handover never sees unused travel.
    val dragging = reorder.draggingKey != null
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxHeight < 480.dp
        // Inline is the landscape side pane: the queue sits beside the cover, inside the
        // player, with a small header of its own and no system bar insets.
        val topPad = if (inline) 50.dp else statusBarHeight() + if (compact) 64.dp else 100.dp
        val navInset = if (inline) 0.dp else nav
        // On wide displays the rows keep a comfortable measure in the middle.
        val side = if (inline) 0.dp else ((maxWidth - 680.dp) / 2).coerceAtLeast(14.dp)
        val scrolled = state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0
        val heightPx = constraints.maxHeight.toFloat()
        // Height of the landscape header row; the list sits below it.
        var headerPx by remember { mutableIntStateOf(0) }
        Box(Modifier.fillMaxSize().reorderHandleDrag(reorder, view)) {
            val bottomFade = if (inline) 26.dp else 44.dp + navInset
            Column(Modifier.fillMaxSize()) {
                // Landscape side pane: the header takes its own place above the list on the
                // page colour itself, so the top of the pane blends into the page: no band,
                // no blur strip and no cut shape over the rows.
                if (inline) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .onSizeChanged { headerPx = it.height }
                            .padding(start = 8.dp, end = 0.dp, top = 2.dp, bottom = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CodaText("Queue", style = CodaType.SectionTitle, color = Color.White, maxLines = 1, modifier = Modifier.weight(1f))
                        CircleButton(CodaIcons.Close, onClick = onClose, contentDescription = "Back", background = Color.White.copy(alpha = 0.16f), tint = Color.White, size = 34.dp, iconSize = 17.dp)
                    }
                }
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    val rows: @Composable () -> Unit = {
                        LazyColumn(
                            state = state,
                            // The last rows fade softly into the backdrop toward the bottom edge. The
                            // fade masks the list itself, so it never leaves a dark box over a row.
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    compositingStrategy = CompositingStrategy.Offscreen
                                    translationY = entryLift()
                                }
                                .drawWithContent {
                                    drawContent()
                                    val h = bottomFade.toPx().coerceAtMost(size.height)
                                    drawRect(
                                        brush = Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = size.height - h, endY = size.height),
                                        topLeft = Offset(0f, size.height - h),
                                        size = Size(size.width, h),
                                        blendMode = BlendMode.DstIn,
                                    )
                                },
                            contentPadding = PaddingValues(start = side, end = side, top = if (inline) 2.dp else topPad, bottom = if (inline) 14.dp else 44.dp + navInset),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            item {
                                CodaText(
                                    if (queue.shuffled) "PLAYING · SHUFFLED" else "NOW PLAYING",
                                    style = CodaType.Caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.7.sp),
                                    color = Color.White.copy(alpha = 0.62f),
                                    modifier = Modifier.padding(start = 10.dp, top = 8.dp, bottom = 6.dp),
                                )
                            }
                            itemsIndexed(entries, key = { _, entry -> entry.key }) { index, entry ->
                                val held = entry.key == reorder.draggingKey
                                // The held row floats over its neighbours; the rows it passes glide aside.
                                val rowModifier = reorderRowModifier(held, reorder)
                                // The handle drags the row up and down; a screen reader moves it with the two actions.
                                val handleDrag = rememberReorderHandleModifier(reorder, entry.key)
                                QueueRow(
                                    track = entry.track,
                                    active = entry.active,
                                    held = held,
                                    onClick = { if (reorder.draggingKey == null) player.playAt(index) },
                                    modifier = rowModifier,
                                    dragHandle = handleDrag,
                                    onMoveUp = if (index > 0) ({ CodaHaptics.tick(view); reorder.move(entry.key, -1) }) else null,
                                    onMoveDown = if (index < entries.lastIndex) ({ CodaHaptics.tick(view); reorder.move(entry.key, 1) }) else null,
                                )
                            }
                        }
                    }
                    // The inline pane keeps its rows below its header, so nothing passes under
                    // the header and no blur strip is needed there.
                    if (inline) rows() else ScrollEdgeBlur(visible = scrolled, bandHeight = topPad + 12.dp, modifier = Modifier.fillMaxSize(), tint = Color.Transparent) { rows() }
                }
            }
            // Tall page: the rows scroll under the header, so it needs a dark backdrop to
            // keep the title clear.
            if (!inline) {
                val headerScrim = Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.90f),
                    0.85f to Color.Black.copy(alpha = 0.82f),
                    1f to Color.Transparent,
                )
                Column(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(headerScrim)
                        .statusBarsPadding()
                        .padding(bottom = if (compact) 10.dp else 20.dp),
                ) {
                    if (!compact) DragHandle()
                    Row(
                        Modifier.fillMaxWidth().padding(start = 22.dp, end = 14.dp, top = if (compact) 8.dp else 0.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CodaText("Queue", style = CodaType.SectionTitle, color = Color.White, modifier = Modifier.weight(1f))
                        CircleButton(CodaIcons.Close, onClick = onClose, contentDescription = "Back", background = Color.White.copy(alpha = 0.16f), tint = Color.White, size = 36.dp, iconSize = 18.dp)
                    }
                }
            }
        }
        // The held row stays under the finger as the list moves, and the list scrolls on its
        // own near the top and the bottom edges, so a long queue can be reordered too.
        ReorderEffects(
            reorder = reorder,
            listState = state,
            dragging = dragging,
            topEdgePx = with(density) { ((if (inline) 2.dp else topPad) + 24.dp).toPx() },
            bottomEdgePx = heightPx - headerPx - with(density) { (if (inline) 14.dp else navInset + 44.dp).toPx() },
        )
    }
}

@Composable
private fun QueueRow(
    track: Track,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    held: Boolean = false,
    dragHandle: Modifier = Modifier,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
) {
    val art = rememberTrackArt(track, 128)
    // A lifted queue row gets a solid dark card, so its text reads cleanly over the
    // rows it passes; an active song keeps its accent tint over that card.
    val heldFill = if (active) lerp(Color(0xFF241D2E), CodaTheme.colors.accent, 0.16f) else Color(0xFF1D1726)
    val fill by animateColorAsState(
        targetValue = when {
            held -> heldFill
            active -> Color.White.copy(alpha = 0.16f)
            else -> Color.Transparent
        },
        animationSpec = tween(if (held) 120 else 220, easing = CodaMotion.Ease),
        label = "queueActive",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(ReorderRowShape)
            .background(fill)
            .then(if (held) Modifier.border(1.dp, Color.White.copy(alpha = 0.32f), ReorderRowShape) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .tap(onClick)
                .padding(start = 8.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ArtworkImage(art, Modifier.size(44.dp), corner = 8.dp, seed = track.album.ifBlank { track.title }, glyph = CodaIcons.MusicNote, glyphSize = 17.dp)
            Column(Modifier.weight(1f)) {
                CodaText(track.title, style = CodaType.TrackTitle, color = if (active) CodaTheme.colors.accent else Color.White, maxLines = 1)
                CodaText(trackSubtitle(track), style = CodaType.Secondary.sized(13f), color = Color.White.copy(alpha = 0.68f), maxLines = 1)
            }
            CodaText(formatTime(track.durationMs), style = CodaType.Secondary.sized(13f), color = Color.White.copy(alpha = 0.6f), maxLines = 1)
        }
        // Drag handle: hold and drag the row to a new place; a screen reader uses the two actions.
        ReorderHandle(
            title = track.title,
            onMoveUp = onMoveUp,
            onMoveDown = onMoveDown,
            modifier = dragHandle,
        )
    }
}

/** The codec badge shown under the progress bar ("FLAC · Lossless", "MP3", …). */
fun qualityLabel(track: Track): String {
    // MediaStore URIs carry no file extension: read the codec from the file name.
    // A song restored from an old saved queue can miss its file name; the library copy still has it.
    val live = track.withLibraryFacts { id -> LibraryCache.tracks.firstOrNull { it.id == id } }
    val name = live.displayName.ifBlank { track.uri.substringAfterLast('/').substringAfterLast("%2F") }.lowercase()
    val ext = name.substringAfterLast('.', "")
    val codec = when (ext) {
        "flac" -> "FLAC"
        "mp3" -> "MP3"
        "m4a", "aac" -> "AAC"
        "ogg", "opus" -> "Opus"
        "wav" -> "WAV"
        "wma" -> "WMA"
        "ape" -> "APE"
        "alac" -> "ALAC"
        "aiff", "aif" -> "AIFF"
        "dsf" -> "DSD"
        else -> ext.uppercase().ifEmpty { "AUDIO" }
    }
    val lossless = ext in setOf("flac", "wav", "ape", "alac", "aiff", "aif", "dsf")
    return if (lossless) "$codec · Lossless" else codec
}
