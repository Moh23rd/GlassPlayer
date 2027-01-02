package app.phonokeep.player.ui

import android.database.ContentObserver
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
 * and which page (lyrics or queue) sits on it, so the listener comes back to the same view.
 */
internal object NowPlayingResume {
    var open by mutableStateOf(false)
    var mode by mutableStateOf(NowPlayingMode.Player)
}

/**
 * The mini player grows into the full player on one progress value: the listener's
 * finger or one calm spring moves it from 0 (the player rests inside the mini player
 * pill) to 1 (the player fills the screen). Every part of the motion reads this value.
 */
@Stable
class PlayerMorph internal constructor(private val motion: DragMotion, initial: Float) {
    /** 0 = mini player pill, 1 = full player on screen. */
    val progress: Float get() = motion.value

    /** True while a finger holds the transition. */
    var dragging by mutableStateOf(false)
        private set

    /** Full travel of the card in px: the screen height. */
    var travelPx: Float = 1f

    /** Where the mini player pill rests, in root px; set by the pill itself. */
    var miniBounds by mutableStateOf(Rect.Zero)

    /** Where the mini player cover rests, in root px; the docked cover starts and ends here. */
    var miniCoverBounds by mutableStateOf(Rect.Zero)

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
        motion.launch {
            dragging = false
            animateTo(if (open) 1f else 0f, PlayerSpring, initialVelocity = velocity, range = 0f..1f)
        }
    }

    /** Opens the player from wherever it is: a finger drag carries on with its speed, else the same calm spring. */
    fun open() {
        val velocity = pendingVelocity.also { pendingVelocity = 0f }
        motion.launch {
            dragging = false
            animateTo(1f, PlayerSpring, initialVelocity = velocity, range = 0f..1f)
        }
    }

    /** Closes the player to the mini player, keeping the finger's speed if a drag let go. */
    fun close() {
        val velocity = pendingVelocity.also { pendingVelocity = 0f }
        motion.launch {
            dragging = false
            animateTo(0f, PlayerSpring, initialVelocity = velocity, range = 0f..1f)
        }
    }

    private companion object {
        /** No-bounce spring for both ends: about 0.46 s from one end to the other. */
        val PlayerSpring = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 190f, visibilityThreshold = 0.001f)
    }
}

// ---------------------------------------------------------------------------
// Now Playing design tokens. One place for every measure of the new player:
// the side margin, the sizes and the colours that the screens share.
// ---------------------------------------------------------------------------

internal object Np {
    /** Side margin of the player column and the controls on a phone. */
    val Side = 24.dp

    /** Corner of the big cover and of the header cover thumb. */
    val CoverCorner = 12.dp

    /** Size of the round action buttons (more, like area). */
    val Action = 40.dp

    /** Height of the top grabber band. */
    val HandleBand = 34.dp

    /** Height of the bottom bar with the lyrics, output and queue buttons. */
    val Bar = 48.dp

    /** Diameter of the round page button (lyrics / queue). */
    val PageButton = 44.dp
}

private val NpTitleStyle = CodaType.CardTitle.sized(21f, weight = FontWeight.SemiBold, lineHeight = 26f)
private val NpArtistStyle = alloStyle(15f, 20f, FontWeight.Normal, tracking = 0.04f, roundness = AlloRound.Body)
private val NpTimeStyle = CodaType.Caption.copy(fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
private val NpChipStyle = CodaType.Caption.copy(fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp)
private val NpDarkInk = Color(0xFF1A1420)

/** Translucent white circle behind an icon button on the artwork backdrop. */
internal val NpCircleFill = Color.White.copy(alpha = 0.15f)

/** The grabber at the top of every page: a capsule in a 34 dp band. Tap to close the player
 * (on the player page) or to go back to the player (on the lyrics and queue pages). */
@Composable
internal fun NpHandle(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val view = LocalView.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val spoken = localizedText(label)
    Box(modifier.fillMaxWidth().height(Np.HandleBand), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(88.dp, Np.HandleBand)
                .clip(RoundedCornerShape(50))
                .clickable(
                    interactionSource = source,
                    indication = null,
                    role = Role.Button,
                    onClick = {
                        CodaHaptics.tick(view)
                        onClick()
                    },
                )
                .semantics { contentDescription = spoken },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .width(40.dp)
                    .height(5.dp)
                    .graphicsLayer { alpha = if (pressed) 0.9f else 0.55f }
                    .clip(RoundedCornerShape(50))
                    .background(Color.White),
            )
        }
    }
}

/** A bare icon button with a 40 dp touch target. */
@Composable
internal fun NpIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit, tint: Color = Color.White, size: Dp = Np.Action, iconSize: Dp = 22.dp) {
    Box(Modifier.size(size).clip(CircleShape).tap(onClick, pressedScale = 0.84f), contentAlignment = Alignment.Center) {
        Image(
            imageVector = icon,
            contentDescription = localizedText(contentDescription),
            modifier = Modifier.size(iconSize),
            colorFilter = ColorFilter.tint(tint),
        )
    }
}

/** A round translucent button with an icon (the More options button of the headers and the title row). */
@Composable
internal fun NpCircleButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit, size: Dp = Np.Action, iconSize: Dp = 20.dp) {
    val spoken = localizedText(contentDescription)
    Box(
        modifier = Modifier.size(size).clip(CircleShape).background(NpCircleFill).semantics { this.contentDescription = spoken }.tap(onClick, pressedScale = 0.86f),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(iconSize),
            colorFilter = ColorFilter.tint(Color.White),
        )
    }
}

/** The heart button: like red, with a short pop each time it is tapped. */
@Composable
internal fun LikeTap(liked: Boolean, onClick: () -> Unit, iconSize: Dp = 23.dp, bump: Int = 0) {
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
        modifier = Modifier.size(Np.Action).clip(CircleShape).tap(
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

// ---------------------------------------------------------------------------
// Cover and the song swipe
// ---------------------------------------------------------------------------

/** Ease-out curve for the opening ring and the flying sparks. */
private fun burstEase(t: Float): Float = 1f - (1f - t) * (1f - t)

/**
 * Cover with the swipe song gesture: drag left for the next song, right for the
 * previous one. The covers slide inside a fixed window: the cover of the song
 * on that side waits beside the current one and lands in place on release,
 * while the window and its shadow stay still. A short pull springs back.
 * A short moment after the like burst the cover tilts back a little, like a
 * sleeve pressed and let go; while the music is paused the cover rests smaller.
 */
@Composable
internal fun ArtworkCarousel(
    player: PlayerController,
    track: Track,
    swipe: SongSwipe,
    onDoubleTapLike: () -> Unit,
    modifier: Modifier = Modifier,
    onBounds: ((Rect) -> Unit)? = null,
    coverAlpha: () -> Float = { 1f },
) {
    val shape = RoundedCornerShape(Np.CoverCorner)
    val view = LocalView.current
    val density = LocalDensity.current
    val tilt = remember { Animatable(0f) }
    // While the music is paused the cover rests a little smaller; it grows back when the music plays.
    val restScale by animateFloatAsState(
        targetValue = if (player.isPlaying) 1f else 0.88f,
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
            .aspectRatio(1f)
            .onGloballyPositioned { onBounds?.invoke(it.boundsInRoot()) }
            .graphicsLayer {
                val tiltNow = tilt.value
                val scale = restScale * (1f - 0.03f * tiltNow)
                scaleX = scale
                scaleY = scale
                alpha = coverAlpha()
                rotationX = -12f * tiltNow
                cameraDistance = 14f * density.density
            }
            .shadow(26.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.34f), spotColor = Color.Black.copy(alpha = 0.34f))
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
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = unit * 0.014f * (1f - ring * 0.6f)),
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
        corner = Np.CoverCorner,
        seed = track.album.ifBlank { track.title },
        glyph = CodaIcons.MusicNote,
        glyphSize = 64.dp,
    )
}

// ---------------------------------------------------------------------------
// Portrait player page: big cover, title row
// ---------------------------------------------------------------------------

/**
 * The player page of the phone layout: the cover centred in the free space above the
 * deck, with the title, artist line, like and more right under it. The cover takes the
 * full column width whenever there is room, so every phone sees the same bold square.
 */
@Composable
internal fun PlayerStage(
    controller: CodaController,
    track: Track,
    holdSwipe: Boolean,
    onCoverBounds: (Rect) -> Unit,
    onCloseZone: (Rect) -> Unit,
    coverAlpha: () -> Float = { 1f },
) {
    val player = controller.player
    // One swipe drives the cover and the title line together.
    val swipe = rememberSongSwipe(player, track.id, SongSlidePart.NowPlaying, hold = holdSwipe)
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
    var likeBump by remember(track.id) { mutableIntStateOf(0) }
    val likeFromCover: () -> Unit = {
        if (track.id !in controller.liked) {
            controller.toggleLike(track)
            likeBump++
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Space kept for the title row and the gap above it; the cover takes the rest.
        val titleBlock = 52.dp
        val side = minOf(maxWidth - Np.Side * 2, maxHeight - titleBlock - 44.dp).coerceAtLeast(120.dp)
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = Np.Side),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))
            ArtworkCarousel(
                player = player,
                track = track,
                swipe = swipe,
                onDoubleTapLike = likeFromCover,
                modifier = Modifier.size(side),
                onBounds = onCoverBounds,
                coverAlpha = coverAlpha,
            )
            Spacer(Modifier.height(18.dp))
            PlayerTitleRow(
                controller = controller,
                track = track,
                swipe = swipe,
                likeBump = likeBump,
                modifier = Modifier.onGloballyPositioned { onCloseZone(it.boundsInRoot()) },
            )
            Spacer(Modifier.weight(1f))
        }
    }
}

/** Title, artist links, like and more. The title and artist line slide with the cover swipe; the buttons stay in place. */
@Composable
private fun PlayerTitleRow(
    controller: CodaController,
    track: Track,
    swipe: SongSwipe,
    likeBump: Int = 0,
    modifier: Modifier = Modifier,
) {
    val liked = track.id in controller.liked
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // The title window is narrower than the cover, so its slide is scaled to its
        // own width on every frame: the neighbours land in place when the cover does,
        // and a window built fresh uses its real width from the first frame.
        var titleWindowPx by remember { mutableIntStateOf(1) }
        val share: () -> Float = { titleWindowPx.toFloat() / swipe.windowPx.coerceAtLeast(1) }
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
                .clipToBounds()
                .onSizeChanged { titleWindowPx = it.width.coerceAtLeast(1) },
        ) {
            TitleSlide(controller, track, offsetX = { swipe.offset * share() })
            swipe.next?.let { TitleSlide(controller, it, offsetX = { swipe.offset * share() + titleWindowPx }, hidden = true) }
            swipe.prev?.let { TitleSlide(controller, it, offsetX = { swipe.offset * share() - titleWindowPx }, hidden = true) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            LikeTap(liked = liked, onClick = { controller.toggleLike(track) }, bump = likeBump)
            NpCircleButton(
                icon = CodaIcons.More,
                contentDescription = "More options",
                onClick = { controller.sheet = CodaSheetState.NowPlayingMore(track) },
            )
        }
    }
}

/** One song's title and artist line in the sliding window of the title row. */
@Composable
internal fun TitleSlide(controller: CodaController, track: Track, offsetX: () -> Float, hidden: Boolean = false) {
    Column(modifier = Modifier.fillMaxWidth().songSlide(offsetX, hidden)) {
        MarqueeText(track.title, modifier = Modifier.fillMaxWidth(), style = NpTitleStyle, color = Color.White, fadeEdge = 20.dp)
        ArtistLinks(
            controller = controller,
            track = track,
            color = Color.White.copy(alpha = 0.66f),
            style = NpArtistStyle,
        )
    }
}

// ---------------------------------------------------------------------------
// The deck: progress, transport, volume and the bottom bar
// ---------------------------------------------------------------------------

/**
 * Sleep timer bar: the time left, or the end-of-song note, with pause or resume,
 * +5 minutes and turn off. Shown only while a timer is set.
 */
@Composable
internal fun SleepTimerBar(controller: CodaController, modifier: Modifier = Modifier) {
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
 * Progress bar, elapsed and remaining time and the quality chip. Only this small
 * part reads the position tick, so the rest of the player does not redraw every 250 ms.
 * A tap on the chip opens the song info (codec, bitrate, sample rate and more); the
 * chip can be turned off in Settings, and the time row then closes up around it.
 */
@Composable
internal fun ProgressBlock(player: PlayerController, track: Track, quality: String, onQualityTap: () -> Unit) {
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
        // The time labels sit at the two ends of the row and the chip sits on the
        // middle of the row on its own: the changing width of the digits never moves it.
        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp).height(22.dp)) {
            CodaText(
                formatTime(scrub?.let { (it * duration).toLong() } ?: position),
                style = NpTimeStyle,
                color = Color.White.copy(alpha = 0.56f),
                maxLines = 1,
                modifier = Modifier.align(Alignment.CenterStart),
            )
            if (showBadge) {
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                        .tap(onClick = onQualityTap, onClickLabel = "Audio quality details", pressedScale = 0.94f)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CodaIcon(CodaIcons.Waveform, Color.White.copy(alpha = 0.78f), size = 11.dp)
                    CodaText(quality, style = NpChipStyle, color = Color.White.copy(alpha = 0.78f), maxLines = 1)
                }
            }
            CodaText(
                "-" + formatTime((duration - position).coerceAtLeast(0L)),
                style = NpTimeStyle,
                color = Color.White.copy(alpha = 0.56f),
                maxLines = 1,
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
        inactiveColor = Color.White.copy(alpha = 0.24f),
        height = 28.dp,
        trackHeight = 5.dp,
        label = "Playback position",
        valueText = valueText,
    )
}

/** The transport row: shuffle, previous, play/pause, next and repeat, evenly spread. */
@Composable
internal fun TransportRow(player: PlayerController, compact: Boolean = false) {
    val shuffleOn = player.queue.shuffled
    val repeat = player.repeatMode
    Row(
        modifier = Modifier.fillMaxWidth().height(if (compact) 60.dp else 72.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        TransportToggle(CodaIcons.Shuffle, contentDescription = "Shuffle", active = shuffleOn, compact = compact, onClick = { player.setShuffle(!shuffleOn) })
        TransportButton(CodaFilledIcons.Previous, contentDescription = "Previous song", compact = compact, onClick = { player.previous() })
        PlayPauseButton(player, compact)
        TransportButton(CodaFilledIcons.Next, contentDescription = "Next song", compact = compact, onClick = { player.next() })
        TransportToggle(
            icon = if (repeat == RepeatMode.One) CodaIcons.RepeatOne else CodaIcons.Repeat,
            contentDescription = if (repeat == RepeatMode.One) "Repeat one" else "Repeat",
            active = repeat != RepeatMode.Off,
            compact = compact,
            onClick = { player.cycleRepeat() },
        )
    }
}

/** Play/pause: a bold white glyph; the icon swaps with a short spring so the button never looks frozen. */
@Composable
private fun PlayPauseButton(player: PlayerController, compact: Boolean) {
    val touch = if (compact) 60.dp else 72.dp
    val glyph = if (compact) 40.dp else 48.dp
    Box(Modifier.size(touch).clip(CircleShape).tap({ player.togglePlayPause() }, pressedScale = 0.88f), contentAlignment = Alignment.Center) {
        AnimatedContent(
            targetState = player.isPlaying,
            transitionSpec = {
                (fadeIn(tween(CodaMotion.QUICK, easing = CodaMotion.Ease)) +
                    scaleIn(spring(dampingRatio = 0.55f, stiffness = 520f), initialScale = 0.6f)) togetherWith
                    (fadeOut(tween(100, easing = CodaMotion.Leave)) +
                        scaleOut(tween(CodaMotion.QUICK, easing = CodaMotion.Leave), targetScale = 0.6f))
            },
            label = "playPause",
        ) { playing ->
            Image(
                imageVector = if (playing) CodaFilledIcons.Pause else CodaFilledIcons.Play,
                contentDescription = localizedText(if (playing) "Pause" else "Play"),
                modifier = Modifier.size(glyph),
                colorFilter = ColorFilter.tint(Color.White),
            )
        }
    }
}

@Composable
private fun TransportButton(icon: ImageVector, contentDescription: String, compact: Boolean, onClick: () -> Unit) {
    val touch = if (compact) 54.dp else 62.dp
    val glyph = if (compact) 30.dp else 36.dp
    Box(Modifier.size(touch).clip(CircleShape).tap(onClick, pressedScale = 0.84f), contentAlignment = Alignment.Center) {
        Image(imageVector = icon, contentDescription = localizedText(contentDescription), modifier = Modifier.size(glyph), colorFilter = ColorFilter.tint(Color.White))
    }
}

/** Shuffle and repeat: the icon turns bright white and a small dot lights under it while it is on. */
@Composable
private fun TransportToggle(icon: ImageVector, contentDescription: String, active: Boolean, compact: Boolean, onClick: () -> Unit) {
    val tint by animateColorAsState(
        targetValue = if (active) Color.White else Color.White.copy(alpha = 0.56f),
        animationSpec = tween(200, easing = CodaMotion.Ease),
        label = "toggleTint",
    )
    val dot by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 460f, visibilityThreshold = 0.01f),
        label = "toggleDot",
    )
    val touch = if (compact) 40.dp else 44.dp
    Box(
        modifier = Modifier
            .size(touch)
            .clip(CircleShape)
            .tap(onClick, pressedScale = 0.86f)
            // Screen readers announce whether the toggle is on.
            .semantics { toggleableState = if (active) ToggleableState.On else ToggleableState.Off },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = icon,
            contentDescription = localizedText(contentDescription),
            modifier = Modifier.size(if (compact) 19.dp else 21.dp),
            colorFilter = ColorFilter.tint(tint),
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 5.dp)
                .size(4.dp)
                .graphicsLayer {
                    val d = dot.coerceIn(0f, 1f)
                    alpha = d
                    scaleX = d
                    scaleY = d
                }
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

/**
 * Volume line: a thin line between the two speaker icons. While a finger drags it, the
 * line swells up; pulled past either end it stretches out and springs back on release.
 * It drives the music stream volume and the screen-reader slider.
 */
@Composable
internal fun VolumeLine(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val max = remember { (audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 1).coerceAtLeast(1) }
    var volume by remember { mutableIntStateOf(audio?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0) }
    // The volume buttons change the music stream behind Compose's back: follow the system
    // volume setting, so the line moves the moment a phone button is pressed.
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
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var widthPx by remember { mutableIntStateOf(1) }
    var dragging by remember { mutableStateOf(false) }
    // Rubber-band stretch past either end while the finger is out of the line, in px.
    var stretch by remember { mutableFloatStateOf(0f) }
    val springBack = remember { Animatable(0f) }
    val setFraction: (Float) -> Unit = { f ->
        val v = (f.coerceIn(0f, 1f) * max).roundToInt().coerceIn(0, max)
        if (audio != null) runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0) }
        volume = v
    }
    val spokenLabel = localizedText("Volume")
    val thickness by animateDpAsState(
        targetValue = if (dragging) 9.dp else 3.dp,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 480f, visibilityThreshold = 0.01.dp),
        label = "volumeSwell",
    )
    Row(modifier.fillMaxWidth().height(30.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CodaIcon(CodaIcons.VolumeLow, Color.White.copy(alpha = 0.72f), size = 17.dp)
        Canvas(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
                .semantics {
                    contentDescription = spokenLabel
                    stateDescription = "${(fraction * 100).roundToInt()}%"
                    progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                    setProgress { target ->
                        setFraction(target)
                        true
                    }
                }
                .pointerInput(widthPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        CodaHaptics.tick(view)
                        dragging = true
                        stretch = 0f
                        fun move(x: Float) {
                            val raw = x / widthPx
                            setFraction(raw)
                            // Pulled past an end, the line gives a little and springs back later.
                            val over = (raw - raw.coerceIn(0f, 1f)) * widthPx * 0.35f
                            stretch = over.coerceIn(-widthPx * 0.08f, widthPx * 0.08f)
                        }
                        move(down.position.x)
                        drag(down.id) { change ->
                            move(change.position.x)
                            change.consume()
                        }
                        dragging = false
                        val start = stretch
                        stretch = 0f
                        scope.launch {
                            springBack.snapTo(start)
                            springBack.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 320f, visibilityThreshold = 0.2f))
                        }
                    }
                },
        ) {
            val cy = size.height / 2f
            val th = thickness.toPx()
            val radius = CornerRadius(th / 2f, th / 2f)
            val over = if (dragging) stretch else springBack.value
            val x0 = over.coerceAtMost(0f)
            val x1 = size.width + over.coerceAtLeast(0f)
            val inactive = Color.White.copy(alpha = 0.26f)
            drawRoundRect(inactive, topLeft = Offset(x0, cy - th / 2f), size = Size((x1 - x0).coerceAtLeast(1f), th), cornerRadius = radius)
            val activeEnd = x0 + (x1 - x0) * fraction
            if (activeEnd - x0 > 0.5f) {
                drawRoundRect(Color.White, topLeft = Offset(x0, cy - th / 2f), size = Size(activeEnd - x0, th), cornerRadius = radius)
            }
        }
        CodaIcon(CodaIcons.VolumeHigh, Color.White.copy(alpha = 0.72f), size = 17.dp)
    }
}

/** Output pill: the active audio output; tap it to pick another one. */
@Composable
internal fun OutputPill(controller: CodaController, modifier: Modifier = Modifier) {
    val output by AudioOutputSession.state.collectAsState()
    val outputName = output.active?.name ?: "This phone"
    Box(
        modifier = modifier
            .height(40.dp)
            .widthIn(max = 190.dp)
            .clip(RoundedCornerShape(50))
            .tap { controller.sheet = CodaSheetState.AudioOutput },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .height(32.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.14f))
                .padding(start = 11.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CodaIcon(CodaIcons.Device, Color.White.copy(alpha = 0.92f), size = 14.dp)
            Spacer(Modifier.width(6.dp))
            CodaText(
                outputName,
                style = CodaType.Secondary.sized(13f, weight = FontWeight.SemiBold, lineHeight = 17f),
                color = Color.White.copy(alpha = 0.94f),
                maxLines = 1,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(3.dp))
            CodaIcon(CodaIcons.ChevronRight, Color.White.copy(alpha = 0.6f), size = 12.dp)
        }
    }
}

/** Lyrics or Queue page button of the bottom bar. The open page shows its button as a white disc with a dark icon. */
@Composable
private fun PageButton(icon: ImageVector, contentDescription: String, active: Boolean, onClick: () -> Unit) {
    val fill by animateColorAsState(
        targetValue = if (active) Color.White.copy(alpha = 0.94f) else Color.Transparent,
        animationSpec = tween(durationMillis = CodaMotion.NORMAL, easing = CodaMotion.Ease),
        label = "pageButtonFill",
    )
    val tint by animateColorAsState(
        targetValue = if (active) NpDarkInk else Color.White.copy(alpha = 0.80f),
        animationSpec = tween(durationMillis = CodaMotion.NORMAL, easing = CodaMotion.Ease),
        label = "pageButtonTint",
    )
    Box(Modifier.size(Np.Bar).clip(CircleShape).tap(onClick, pressedScale = 0.88f), contentAlignment = Alignment.Center) {
        Box(Modifier.size(Np.PageButton).clip(CircleShape).background(fill), contentAlignment = Alignment.Center) {
            Image(
                imageVector = icon,
                contentDescription = localizedText(contentDescription),
                modifier = Modifier.size(21.dp),
                colorFilter = ColorFilter.tint(tint),
            )
        }
    }
}

/** Bottom bar of every page: lyrics on the left, the output pill in the middle, queue on the right. */
@Composable
internal fun DeckBar(
    controller: CodaController,
    mode: NowPlayingMode,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().height(Np.Bar).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PageButton(CodaIcons.Lyrics, "Lyrics", active = mode == NowPlayingMode.Lyrics, onClick = onOpenLyrics)
        Spacer(Modifier.weight(1f))
        OutputPill(controller)
        Spacer(Modifier.weight(1f))
        PageButton(CodaIcons.Queue, "Queue", active = mode == NowPlayingMode.Queue, onClick = onOpenQueue)
    }
}

/**
 * The deck of the phone layout, fixed under every page: progress and quality chip,
 * sleep timer when set, transport, volume line and the bottom bar. The soft dark
 * gradient under it keeps white text clear over bright covers.
 */
@Composable
internal fun NpDeck(
    controller: CodaController,
    track: Track,
    mode: NowPlayingMode,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
    announceSliders: Boolean = true,
) {
    val player = controller.player
    // On a page over the player the two bars stay on screen for the eye and the finger,
    // but screen readers meet only the sheet above them: the bars step out of the tree.
    val barSemantics = if (announceSliders) Modifier else Modifier.clearAndSetSemantics {}
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.30f))))
            .navigationBarsPadding()
            .padding(top = 2.dp, bottom = 2.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Np.Side)) {
            Box(Modifier.fillMaxWidth().then(barSemantics)) {
                ProgressBlock(player, track, qualityLabel(track)) { controller.sheet = CodaSheetState.SongInfo(track) }
            }
            SleepTimerBar(controller, Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(6.dp))
            TransportRow(player)
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().then(barSemantics)) {
                VolumeLine()
            }
        }
        Spacer(Modifier.height(4.dp))
        DeckBar(controller, mode, onOpenLyrics, onOpenQueue)
    }
}

// ---------------------------------------------------------------------------
// Lyrics page
// ---------------------------------------------------------------------------

/**
 * Lyrics page: a compact song header (cover thumb, title, artist, lyrics settings and
 * more), then the big scrolling lines. The deck stays under the page, so the controls
 * are always at hand. On the wide layout the header sits in the shared side header
 * ([showHeader] false) and only the lines fill the pane.
 */
@Composable
internal fun LyricsStage(
    controller: CodaController,
    track: Track,
    coverArt: ImageBitmap?,
    onBack: () -> Unit,
    onHeaderCover: (Rect) -> Unit = {},
    coverAlpha: () -> Float = { 1f },
    showHeader: Boolean = true,
    compact: Boolean = false,
    sidePad: Dp = 20.dp,
) {
    val player = controller.player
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
    // The lines fade up when they arrive instead of popping in.
    val reveal = remember(track.id) { Animatable(0f) }
    LaunchedEffect(track.id, current) {
        if (current != null) {
            reveal.snapTo(0f)
            reveal.animateTo(1f, tween(380, easing = CodaMotion.Ease))
        }
    }
    Column(Modifier.fillMaxSize()) {
        if (showHeader) {
            LyricsHeader(controller, track, coverArt, onBack, onHeaderCover, coverAlpha, compact)
        }
        if (showLangChips) {
            TranslationLangRow(
                languages = translationLangs,
                chosen = translationLang,
                onPick = { pickedLang = it },
                modifier = Modifier.padding(start = sidePad, end = 12.dp, bottom = 6.dp),
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .graphicsLayer {
                    // Loading and empty states show at once; loaded lines rise in softly.
                    val shown = if (current != null) reveal.value else 1f
                    alpha = shown
                    translationY = (1f - shown) * 12.dp.toPx()
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    drawContent()
                    // The lines dissolve toward the deck: the list masks itself, so no dark band is needed.
                    val fadeHeight = 26.dp.toPx().coerceAtMost(size.height)
                    drawRect(
                        brush = Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = size.height - fadeHeight, endY = size.height),
                        topLeft = Offset(0f, size.height - fadeHeight),
                        size = Size(size.width, fadeHeight),
                        blendMode = BlendMode.DstIn,
                    )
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
                        modifier = Modifier.fillMaxWidth().padding(horizontal = if (compact) 12.dp else 20.dp, vertical = 16.dp),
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
                current.synced -> SyncedLyrics(
                    lyrics = current,
                    player = player,
                    state = syncedState,
                    translationLang = translationLang,
                    topPad = 0.dp,
                    bottomPad = if (compact) 20.dp else 34.dp,
                    sidePad = sidePad,
                    compact = compact,
                    delayMs = delayMs,
                    textScale = display.textScale,
                    bold = display.bold,
                    centered = display.centered,
                    follow = display.follow,
                    wordAnimation = display.wordAnimation,
                    onSeek = { player.seekTo(it) },
                )
                else -> PlainLyrics(
                    lines = current.lines,
                    scroll = plainScroll,
                    topPad = 0.dp,
                    bottomPad = if (compact) 20.dp else 34.dp,
                    sidePad = sidePad,
                    compact = compact,
                    textScale = display.textScale,
                    bold = display.bold,
                    centered = display.centered,
                    translationLang = translationLang,
                )
            }
        }
    }
}

/** The header of the lyrics page: cover thumb (tap to go back), title, artist, settings and more. */
@Composable
private fun LyricsHeader(
    controller: CodaController,
    track: Track,
    coverArt: ImageBitmap?,
    onBack: () -> Unit,
    onHeaderCover: (Rect) -> Unit,
    coverAlpha: () -> Float,
    compact: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = if (compact) 2.dp else 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Tap the cover at the top to go back to the player page.
        val coverBackLabel = localizedText("Back to player")
        Box(
            modifier = Modifier
                .size(if (compact) 44.dp else 56.dp)
                .onGloballyPositioned { onHeaderCover(it.boundsInRoot()) }
                .graphicsLayer { alpha = coverAlpha() }
                .clip(RoundedCornerShape(Np.CoverCorner))
                // The cover has no text, so its description names the button; no second click label.
                .tap(onBack, pressedScale = 0.92f)
                .semantics { contentDescription = coverBackLabel },
        ) {
            ArtworkImage(
                coverArt,
                Modifier.fillMaxSize(),
                corner = Np.CoverCorner,
                seed = track.album.ifBlank { track.title },
                glyph = CodaIcons.MusicNote,
                glyphSize = 22.dp,
            )
        }
        Column(Modifier.weight(1f)) {
            CodaText(track.title, style = CodaType.CardTitle.sized(18f), color = Color.White, maxLines = 1)
            ArtistLinks(
                controller = controller,
                track = track,
                color = Color.White.copy(alpha = 0.66f),
                style = NpArtistStyle,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            NpIconButton(CodaIcons.Settings, contentDescription = "Lyrics settings", onClick = { controller.sheet = CodaSheetState.LyricsSettings(track) })
            NpCircleButton(icon = CodaIcons.More, contentDescription = "More options", onClick = { controller.sheet = CodaSheetState.NowPlayingMore(track) })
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
    // The list follows the line being sung, until the listener scrolls the lyrics by hand:
    // then it stays where they put them while they read. Once the scrolling has stopped for
    // a moment (about three seconds), the list glides back to the line being sung and follows
    // it again. With Follow the song off in the lyrics settings sheet, the list never
    // follows on its own.
    var following by remember(lines, follow) { mutableStateOf(follow) }
    // When the listener last scrolled the lines by hand, on the uptime clock.
    var manualScrollAt by remember(lines) { mutableLongStateOf(0L) }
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
    // After a hand scroll, the list returns to the line being sung once the finger is off
    // the screen and the lines have rested for a moment, then it follows the song again.
    LaunchedEffect(follow, following, lines) {
        if (!follow || following || lines.isEmpty()) return@LaunchedEffect
        while (true) {
            delay(120)
            if (!state.isScrollInProgress && SystemClock.uptimeMillis() - manualScrollAt >= LYRIC_FOLLOW_IDLE_MS) break
        }
        following = true
    }
    // Watches for a drag by hand without taking the drag from the list. The follow stops
    // only when the lines themselves move under the finger: a pull on the page at its top
    // leaves the list where it is, so the lyrics keep following the song. The idle time
    // counts from the moment the finger leaves the screen, so a finger held down to read
    // still gets the full pause before the list glides back.
    val dragWatch = Modifier.pointerInput(lines) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            val startIndex = state.firstVisibleItemIndex
            val startOffset = state.firstVisibleItemScrollOffset
            var dragging = false
            var moved = false
            while (true) {
                val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!dragging && abs(change.position.y - down.position.y) > viewConfiguration.touchSlop) dragging = true
                if (dragging && (state.firstVisibleItemIndex != startIndex || state.firstVisibleItemScrollOffset != startOffset)) {
                    if (!moved) {
                        moved = true
                        following = false
                    }
                    manualScrollAt = SystemClock.uptimeMillis()
                }
                if (!change.pressed) break
            }
            if (moved) manualScrollAt = SystemClock.uptimeMillis()
        }
    }
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize().then(dragWatch),
        contentPadding = PaddingValues(top = topPad + if (compact) 6.dp else 14.dp, bottom = bottomPad, start = sidePad, end = sidePad),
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

/** How long the lyrics rest after a hand scroll before they return to the line being sung. */
private const val LYRIC_FOLLOW_IDLE_MS = 2600L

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
    // line stands clear while its neighbours stay readable. The blur is set per line
    // instead of being animated frame by frame, so scrolling stays cheap.
    val blur = when {
        active -> 0f
        distance == 1 -> 1.1f
        distance == 2 -> 2.2f
        else -> 3.2f
    } * if (background) 0.6f else 1f
    val blurLayer = if (blur > 0.05f) Modifier.blur(blur.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded) else Modifier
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
    val activeStyle = style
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
            .padding(start = sidePad, end = sidePad, top = topPad + if (compact) 6.dp else 14.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 15.dp),
    ) {
        lines.forEachIndexed { _, line ->
            val translation = line.translationFor(translationLang)
            Box {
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
}

// ---------------------------------------------------------------------------
// Queue page
// ---------------------------------------------------------------------------

/**
 * Queue page: the song header, then the playing song and everything after it. A row can
 * be held by its handle and dragged into a new place; the held row floats over its
 * neighbours and the rows it passes glide aside.
 */
@Composable
internal fun QueueStage(
    controller: CodaController,
    track: Track,
    coverArt: ImageBitmap?,
    onBack: () -> Unit,
    onHeaderCover: (Rect) -> Unit = {},
    coverAlpha: () -> Float = { 1f },
    showHeader: Boolean = true,
    compact: Boolean = false,
    sidePad: Dp = 12.dp,
) {
    val player = controller.player
    val queue = player.queue
    val state = rememberLazyListState()
    val view = LocalView.current
    val density = LocalDensity.current
    // The rows as shown. A drag moves them here at once, so the list follows the finger
    // without waiting for the player; the player's queue takes the new order on drop.
    val entries = remember(queue.items, queue.currentIndex) {
        mutableStateListOf<ReorderEntry>().apply {
            queue.items.forEachIndexed { index, item ->
                add(ReorderEntry(item, key = index.toLong(), active = index == queue.currentIndex))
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
    // moves first (on the initial pass), so the list never scrolls under it.
    val dragging = reorder.draggingKey != null
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val heightPx = constraints.maxHeight.toFloat()
        // Height of the header row; the list sits below it.
        var headerPx by remember { mutableIntStateOf(0) }
        Box(Modifier.fillMaxSize().reorderHandleDrag(reorder, view)) {
            Column(Modifier.fillMaxSize()) {
                if (showHeader) {
                    QueueHeader(controller, track, coverArt, onBack, onHeaderCover, coverAlpha, compact, Modifier.onSizeChanged { headerPx = it.height })
                }
                LazyColumn(
                    state = state,
                    // The rows dissolve toward the deck: the list masks itself, so no dark band is needed.
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            val h = 26.dp.toPx().coerceAtMost(size.height)
                            drawRect(
                                brush = Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = size.height - h, endY = size.height),
                                topLeft = Offset(0f, size.height - h),
                                size = Size(size.width, h),
                                blendMode = BlendMode.DstIn,
                            )
                        },
                    contentPadding = PaddingValues(start = sidePad, end = 6.dp, top = if (showHeader) 2.dp else 6.dp, bottom = if (compact) 14.dp else 26.dp),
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
        }
        // The held row stays under the finger as the list moves, and the list scrolls on its
        // own near the top and the bottom edges, so a long queue can be reordered too.
        ReorderEffects(
            reorder = reorder,
            listState = state,
            dragging = dragging,
            topEdgePx = headerPx + with(density) { 24.dp.toPx() },
            bottomEdgePx = heightPx - with(density) { 30.dp.toPx() },
        )
    }
}

/** The header of the queue page: cover thumb (tap to go back), title, artist and more. */
@Composable
private fun QueueHeader(
    controller: CodaController,
    track: Track,
    coverArt: ImageBitmap?,
    onBack: () -> Unit,
    onHeaderCover: (Rect) -> Unit,
    coverAlpha: () -> Float,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = if (compact) 2.dp else 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val coverBackLabel = localizedText("Back to player")
        Box(
            modifier = Modifier
                .size(if (compact) 44.dp else 56.dp)
                .onGloballyPositioned { onHeaderCover(it.boundsInRoot()) }
                .graphicsLayer { alpha = coverAlpha() }
                .clip(RoundedCornerShape(Np.CoverCorner))
                .tap(onBack, pressedScale = 0.92f)
                .semantics { contentDescription = coverBackLabel },
        ) {
            ArtworkImage(
                coverArt,
                Modifier.fillMaxSize(),
                corner = Np.CoverCorner,
                seed = track.album.ifBlank { track.title },
                glyph = CodaIcons.MusicNote,
                glyphSize = 22.dp,
            )
        }
        Column(Modifier.weight(1f)) {
            CodaText(track.title, style = CodaType.CardTitle.sized(18f), color = Color.White, maxLines = 1)
            ArtistLinks(
                controller = controller,
                track = track,
                color = Color.White.copy(alpha = 0.66f),
                style = NpArtistStyle,
            )
        }
        NpCircleButton(icon = CodaIcons.More, contentDescription = "More options", onClick = { controller.sheet = CodaSheetState.NowPlayingMore(track) })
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
            active -> Color.White.copy(alpha = 0.13f)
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
                .padding(start = 10.dp, end = 2.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ArtworkImage(art, Modifier.size(48.dp), corner = 6.dp, seed = track.album.ifBlank { track.title }, glyph = CodaIcons.MusicNote, glyphSize = 18.dp)
            Column(Modifier.weight(1f)) {
                CodaText(track.title, style = CodaType.TrackTitle, color = if (active) CodaTheme.colors.accent else Color.White, maxLines = 1)
                CodaText(trackSubtitle(track), style = CodaType.Secondary.sized(13f), color = Color.White.copy(alpha = 0.58f), maxLines = 1)
            }
        }
        // Drag handle: hold and drag the row to a new place; a screen reader uses the two actions.
        ReorderHandle(
            title = track.title,
            onMoveUp = onMoveUp,
            onMoveDown = onMoveDown,
            modifier = dragHandle,
            tint = Color.White.copy(alpha = 0.48f),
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
