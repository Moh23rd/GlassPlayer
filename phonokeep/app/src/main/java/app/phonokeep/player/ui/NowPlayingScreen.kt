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
    likeBurst: LikeBurstState? = null,
    headerCoverArt: Boolean = false,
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
            LyricsHeader(controller, track, coverArt, onBack, onHeaderCover, coverAlpha, compact, likeBurst, headerCoverArt)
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

/** The header of the lyrics page in the flagship look: cover slot (tap to go back), title, artist, settings and more. */
@Composable
private fun LyricsHeader(
    controller: CodaController,
    track: Track,
    coverArt: ImageBitmap?,
    onBack: () -> Unit,
    onHeaderCover: (Rect) -> Unit,
    coverAlpha: () -> Float,
    compact: Boolean,
    likeBurst: LikeBurstState?,
    drawCover: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 36.dp, end = 22.dp, top = 28.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // The cover itself flies in from the player page above this slot; the slot takes the tap back.
        val coverBackLabel = localizedText("Back to player")
        Box(
            modifier = Modifier
                .size(if (compact) 44.dp else 60.dp)
                .onGloballyPositioned { onHeaderCover(it.boundsInRoot()) }
                .graphicsLayer { alpha = coverAlpha() }
                .clip(RoundedCornerShape(10.dp))
                .tap(onBack, pressedScale = 0.92f)
                .semantics { contentDescription = coverBackLabel },
        ) {
            // The wide pages have no flying cover: the header draws the art itself.
            if (drawCover) {
                ArtworkImage(coverArt, Modifier.matchParentSize(), corner = 10.dp, seed = track.album.ifBlank { track.title }, glyph = CodaIcons.MusicNote, glyphSize = if (compact) 18.dp else 24.dp)
            }
        }
        Column(Modifier.weight(1f)) {
            CodaText(track.title, style = CodaType.CardTitle.sized(18f, weight = FontWeight.SemiBold), color = Color.White, maxLines = 1)
            ArtistLinks(
                controller = controller,
                track = track,
                color = Color.White.copy(alpha = 0.66f),
                style = flagshipHeaderArtistStyle,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val liked = track.id in controller.liked
            FlagshipLikeButton(
                liked = liked,
                likeBurst = likeBurst,
                slot = LikeSlot.LYRICS,
                onClick = { likeBurst?.likeFromButton(LikeSlot.LYRICS, liked) { controller.toggleLike(track) } ?: controller.toggleLike(track) },
            )
            FlagshipHeaderButton(CodaIcons.Settings, contentDescription = "Lyrics settings", onClick = { controller.sheet = CodaSheetState.LyricsSettings(track) })
            FlagshipHeaderButton(CodaIcons.More, contentDescription = "More options", onClick = { controller.sheet = CodaSheetState.NowPlayingMore(track) })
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
    likeBurst: LikeBurstState? = null,
    headerCoverArt: Boolean = false,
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
                    QueueHeader(controller, track, coverArt, onBack, onHeaderCover, coverAlpha, compact, likeBurst, Modifier.onSizeChanged { headerPx = it.height }, drawCover = headerCoverArt)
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

/** The header of the queue page in the flagship look: cover slot (tap to go back), title, artist and more. */
@Composable
private fun QueueHeader(
    controller: CodaController,
    track: Track,
    coverArt: ImageBitmap?,
    onBack: () -> Unit,
    onHeaderCover: (Rect) -> Unit,
    coverAlpha: () -> Float,
    compact: Boolean,
    likeBurst: LikeBurstState?,
    modifier: Modifier = Modifier,
    drawCover: Boolean = false,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(start = 36.dp, end = 22.dp, top = 28.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val coverBackLabel = localizedText("Back to player")
        Box(
            modifier = Modifier
                .size(if (compact) 44.dp else 60.dp)
                .onGloballyPositioned { onHeaderCover(it.boundsInRoot()) }
                .graphicsLayer { alpha = coverAlpha() }
                .clip(RoundedCornerShape(10.dp))
                .tap(onBack, pressedScale = 0.92f)
                .semantics { contentDescription = coverBackLabel },
        ) {
            if (drawCover) {
                ArtworkImage(coverArt, Modifier.matchParentSize(), corner = 10.dp, seed = track.album.ifBlank { track.title }, glyph = CodaIcons.MusicNote, glyphSize = if (compact) 18.dp else 24.dp)
            }
        }
        Column(Modifier.weight(1f)) {
            CodaText(track.title, style = CodaType.CardTitle.sized(18f, weight = FontWeight.SemiBold), color = Color.White, maxLines = 1)
            ArtistLinks(
                controller = controller,
                track = track,
                color = Color.White.copy(alpha = 0.66f),
                style = flagshipHeaderArtistStyle,
            )
        }
        val liked = track.id in controller.liked
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FlagshipLikeButton(
                liked = liked,
                likeBurst = likeBurst,
                slot = LikeSlot.QUEUE,
                onClick = { likeBurst?.likeFromButton(LikeSlot.QUEUE, liked) { controller.toggleLike(track) } ?: controller.toggleLike(track) },
            )
            FlagshipHeaderButton(CodaIcons.More, contentDescription = "More options", onClick = { controller.sheet = CodaSheetState.NowPlayingMore(track) })
        }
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
