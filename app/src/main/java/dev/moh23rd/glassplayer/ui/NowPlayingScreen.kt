package dev.moh23rd.glassplayer.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.bookmarks.BookmarkStore
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.library.LibraryCache
import dev.moh23rd.glassplayer.library.formatTime
import dev.moh23rd.glassplayer.player.PlayerController
import dev.moh23rd.glassplayer.player.RepeatMode
import dev.moh23rd.glassplayer.playback.DEFAULT_PLAYBACK_SPEED
import dev.moh23rd.glassplayer.playback.EqualizerSession
import dev.moh23rd.glassplayer.playback.PlaybackToolsSession
import dev.moh23rd.glassplayer.playback.eqIsActive
import dev.moh23rd.glassplayer.settings.LikedStore
import dev.moh23rd.glassplayer.share.ShareCardKind
import dev.moh23rd.glassplayer.sleep.SleepTimerSession
import dev.moh23rd.glassplayer.sleep.SleepTimerState
import dev.moh23rd.glassplayer.system.AudioOutputSession
import dev.moh23rd.glassplayer.ux.FileInfoStore
import dev.moh23rd.glassplayer.ux.HapticKind
import dev.moh23rd.glassplayer.ux.NowPlayingAction
import dev.moh23rd.glassplayer.ux.PlayPauseShape
import dev.moh23rd.glassplayer.ux.SeekBarStyle
import dev.moh23rd.glassplayer.ux.UxSettings
import dev.moh23rd.glassplayer.ux.UxSettingsStore
import dev.moh23rd.glassplayer.ux.WaveformStore
import dev.moh23rd.glassplayer.ux.albumCarouselAlbums
import dev.moh23rd.glassplayer.ux.carouselPageFor
import dev.moh23rd.glassplayer.ux.isOtherAlbumPage
import dev.moh23rd.glassplayer.ux.outputChipLabel
import dev.moh23rd.glassplayer.ux.qualityLabel
import dev.moh23rd.glassplayer.ux.seekAfterDoubleTap
import dev.moh23rd.glassplayer.ux.seekStepLabel
import dev.moh23rd.glassplayer.ux.shownNowPlayingActions
import dev.moh23rd.glassplayer.ux.smoothCornerDp
import dev.moh23rd.glassplayer.ux.sourceChipLabel
import dev.supergooey.materialglass.components.GlassButtonGroup
import dev.supergooey.materialglass.components.GlassButtonSize
import dev.supergooey.materialglass.components.GlassHorizontalFloatingToolbar
import dev.supergooey.materialglass.components.GlassIconButton
import dev.supergooey.materialglass.components.GlassIconButtonWidth
import dev.supergooey.materialglass.components.GlassMediaControls
import dev.supergooey.materialglass.components.GlassToolbarItem
import dev.supergooey.materialglass.glass.GlassScope
import kotlinx.coroutines.delay

/** M3 Expressive slider handle: a 4dp bar with a 6dp gap on each side. */
private val ThumbSize = DpSize(4.dp, 44.dp)
private val ThumbTrackGap = 6.dp

/**
 * Now Playing: the album art on a blurred, darkened copy of itself, with the
 * glass controls floating over it. Every control follows the settings saved
 * from Settings -> Appearance (Now Playing look, Now Playing buttons,
 * Gestures and Layout).
 *
 * - Top: [GlassHorizontalFloatingToolbar] with a back FAB, the track title and
 *   the queue button. A predictive back gesture scales and fades the screen
 *   before it closes. Tapping the empty background closes the screen too.
 * - Middle: album art in an optional [HorizontalPager] carousel (swipe to see
 *   other albums, tap another album's art or Play album to play it).
 *   Double-tap the left or right side of the current art to seek 10 seconds
 *   back or forward. Below it: title, artist, like, why and share buttons.
 * - Chips: source (Library or radio), quality (opens [FileInfoSheet] with
 *   codec, bitrate, sample rate, bit depth, channels, size and path), audio
 *   output (opens [OutputSheet]) and equaliser.
 * - Seek bar: Wavy, Waveform (loudness bars decoded from the local file) or
 *   Flat, then the configurable action buttons and [GlassMediaControls] with
 *   a Circle, Squircle or Pill halo behind the play/pause button that can
 *   spin while a song plays.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NowPlayingScreen(
    controller: PlayerController,
    onBack: () -> Unit,
    onOpenLyrics: () -> Unit,
) {
    val track = controller.currentTrack ?: return
    val context = LocalContext.current
    val settings = UxSettingsStore.settings
    val haptics = rememberAppHaptics()
    val notify = rememberNotifier()

    // The player doesn't push its position; read it while this screen is visible.
    LaunchedEffect(controller) {
        while (true) {
            controller.refreshProgress()
            delay(200L)
        }
    }

    val output by AudioOutputSession.state.collectAsState()
    val shuffled = controller.queue.shuffled
    val repeat = controller.repeatMode

    // Read the store versions so the chip and seek bar recompose when a read finishes.
    val infoVersion = FileInfoStore.version
    val waveVersion = WaveformStore.version
    val fileInfo = FileInfoStore.info(track)
    LaunchedEffect(track.id, track.fileModifiedSec) {
        FileInfoStore.ensure(context, track)
    }
    LaunchedEffect(track.id, settings.seekBarStyle) {
        if (settings.seekBarStyle == SeekBarStyle.Waveform) WaveformStore.ensure(context, track)
    }

    var showQueueSheet by rememberSaveable { mutableStateOf(false) }
    var showSleepTimer by rememberSaveable { mutableStateOf(false) }
    var showSpeedSheet by rememberSaveable { mutableStateOf(false) }
    var showABSheet by rememberSaveable { mutableStateOf(false) }
    var showEqualizer by rememberSaveable { mutableStateOf(false) }
    var showOutputSheet by rememberSaveable { mutableStateOf(false) }
    var showBookmarks by rememberSaveable { mutableStateOf(false) }
    var showWhySheet by rememberSaveable { mutableStateOf(false) }
    var showShareSheet by rememberSaveable { mutableStateOf(false) }
    var showFileInfo by rememberSaveable { mutableStateOf(false) }
    val sleepTimer by SleepTimerSession.state.collectAsState()
    val sleepTimerActive = sleepTimer.timer != SleepTimerState.Off
    val tools by PlaybackToolsSession.state.collectAsState()
    val speedChanged = tools.currentSpeed != DEFAULT_PLAYBACK_SPEED
    val abRepeatMarked = tools.abRepeat.startMs != null
    val equalizer by EqualizerSession.state.collectAsState()
    val equalizerActive = eqIsActive(equalizer.enabled, equalizer.bandLevelsMb)
    val bookmarksActive = BookmarkStore.bookmarks.any { it.trackId == track.id }
    val outputPinned = !output.followsSystem

    // Predictive back: the screen shrinks and fades as the gesture moves back.
    var backProgress by remember { mutableFloatStateOf(0f) }
    PredictiveBackHandler(enabled = true) { progress ->
        try {
            progress.collect { event ->
                backProgress = event.progress.coerceIn(0f, 1f)
            }
            onBack()
        } finally {
            backProgress = 0f
        }
    }

    // Double-tap seek hint, cleared shortly after it appears.
    var seekHint by remember { mutableStateOf("") }
    LaunchedEffect(seekHint) {
        if (seekHint.isNotEmpty()) {
            delay(700L)
            seekHint = ""
        }
    }

    val albums = remember(LibraryCache.tracks, track.id, track.album, settings.albumCarousel) {
        if (settings.albumCarousel) albumCarouselAlbums(LibraryCache.tracks, track) else emptyList()
    }
    val pagerState = rememberPagerState(
        initialPage = carouselPageFor(albums, track),
        pageCount = { albums.size.coerceAtLeast(1) },
    )
    LaunchedEffect(albums, track.album, settings.albumCarousel) {
        if (settings.albumCarousel && albums.isNotEmpty()) {
            val target = carouselPageFor(albums, track)
            if (pagerState.currentPage != target) pagerState.animateScrollToPage(target)
        }
    }
    val pageAlbum = if (settings.albumCarousel) albums.getOrNull(pagerState.currentPage) else null
    val showingOtherAlbum = settings.albumCarousel && isOtherAlbumPage(pageAlbum, track)

    fun onArtDoubleTap(fraction: Float) {
        val before = controller.positionMs
        val after = seekAfterDoubleTap(fraction, before, controller.durationMs)
        controller.seekTo(after)
        val label = seekStepLabel(before, after)
        if (label.isNotEmpty()) {
            seekHint = label
            haptics(HapticKind.Tick)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = backProgress
                scaleX = 1f - 0.06f * p
                scaleY = 1f - 0.06f * p
                alpha = 1f - 0.35f * p
                translationX = -size.width * 0.04f * p
            }
            .pointerInput(settings.tapBackgroundToClose) {
                if (settings.tapBackgroundToClose) {
                    detectTapGestures(onTap = { onBack() })
                }
            },
    ) {
        GlassScope(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize()) {
                AlbumBackdrop(track)

                val horizontal = if (settings.compactMode) 16.dp else 24.dp
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = horizontal),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Room for the floating toolbar above.
                    Spacer(Modifier.height(if (settings.compactMode) 84.dp else 96.dp))

                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        val artFraction = if (settings.compactMode) 0.78f else 0.84f
                        val reserve = if (settings.compactMode) 96.dp else 132.dp
                        val artSize = minOf(maxWidth * artFraction, maxHeight - reserve).coerceAtLeast(96.dp)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (settings.albumCarousel && albums.isNotEmpty()) {
                                HorizontalPager(
                                    state = pagerState,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(artSize),
                                    pageSpacing = 8.dp,
                                ) { page ->
                                    val album = albums.getOrNull(page) ?: return@HorizontalPager
                                    val isCurrent = !isOtherAlbumPage(album, track)
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        NowArt(
                                            artTrack = if (isCurrent) track else album.cover,
                                            artSize = artSize,
                                            isCurrent = isCurrent,
                                            doubleTapSeek = settings.doubleTapSeek,
                                            smooth = settings.smoothCorners,
                                            seekHint = if (isCurrent) seekHint else "",
                                            onDoubleTap = { fraction -> onArtDoubleTap(fraction) },
                                            onTapOther = if (!isCurrent) {
                                                {
                                                    controller.playAll(album.tracks)
                                                    haptics(HapticKind.Confirm)
                                                    notify("Playing ${album.title}")
                                                }
                                            } else {
                                                null
                                            },
                                        )
                                    }
                                }
                            } else {
                                NowArt(
                                    artTrack = track,
                                    artSize = artSize,
                                    isCurrent = true,
                                    doubleTapSeek = settings.doubleTapSeek,
                                    smooth = settings.smoothCorners,
                                    seekHint = seekHint,
                                    onDoubleTap = { fraction -> onArtDoubleTap(fraction) },
                                    onTapOther = null,
                                )
                            }

                            Spacer(Modifier.height(if (settings.compactMode) 16.dp else 24.dp))

                            if (showingOtherAlbum && pageAlbum != null) {
                                Text(
                                    text = pageAlbum.title,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = pageAlbum.artist,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = Color.White.copy(alpha = 0.78f),
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    TextButton(
                                        onClick = {
                                            controller.playAll(pageAlbum.tracks)
                                            haptics(HapticKind.Confirm)
                                            notify("Playing ${pageAlbum.title}")
                                        },
                                    ) {
                                        Text("Play album", color = Color.White)
                                    }
                                }
                            } else {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = track.artist,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = Color.White.copy(alpha = 0.78f),
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    val liked = track.id in LikedStore.ids
                                    IconButton(
                                        onClick = { LikedStore.toggle(context, track.id) },
                                        modifier = Modifier
                                            .padding(start = 4.dp)
                                            .size(36.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                            contentDescription = if (liked) {
                                                "Unlike ${track.title}"
                                            } else {
                                                "Like ${track.title}"
                                            },
                                            tint = if (liked) Color(0xFFFF5C7A) else Color.White.copy(alpha = 0.86f),
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = { showWhySheet = true },
                                        modifier = Modifier
                                            .padding(start = 2.dp)
                                            .size(36.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lightbulb,
                                            contentDescription = "Why this song?",
                                            tint = Color.White.copy(alpha = 0.86f),
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = { showShareSheet = true },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Share,
                                            contentDescription = "Share card",
                                            tint = Color.White.copy(alpha = 0.86f),
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Chips: source, quality (opens File info), audio output and equaliser.
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        InfoChip(text = sourceChipLabel(controller.radioSeed))
                        InfoChip(
                            text = qualityLabel(fileInfo).ifEmpty { "File info" },
                            onClick = { showFileInfo = true },
                        )
                        InfoChip(
                            text = outputChipLabel(output.active?.name, output.ready),
                            onClick = { showOutputSheet = true },
                        )
                        InfoChip(
                            text = if (equalizerActive) "Equaliser on" else "Equaliser",
                            onClick = { showEqualizer = true },
                        )
                    }

                    Spacer(Modifier.height(if (settings.compactMode) 4.dp else 8.dp))

                    SeekSection(
                        controller = controller,
                        positionMs = controller.positionMs,
                        durationMs = controller.durationMs,
                        playing = controller.isPlaying,
                        style = settings.seekBarStyle,
                        bars = if (settings.seekBarStyle == SeekBarStyle.Waveform) {
                            WaveformStore.barsFor(track)
                        } else {
                            null
                        },
                    )

                    Spacer(Modifier.height(if (settings.compactMode) 8.dp else 14.dp))

                    NowPlayingActions(
                        controller = controller,
                        settings = settings,
                        bookmarksActive = bookmarksActive,
                        sleepTimerActive = sleepTimerActive,
                        speedChanged = speedChanged,
                        abRepeatMarked = abRepeatMarked,
                        equalizerActive = equalizerActive,
                        outputPinned = outputPinned,
                        onLyrics = onOpenLyrics,
                        onBookmarks = { showBookmarks = true },
                        onSleepTimer = { showSleepTimer = true },
                        onSpeed = { showSpeedSheet = true },
                        onABRepeat = { showABSheet = true },
                        onEqualizer = { showEqualizer = true },
                        onOutput = { showOutputSheet = true },
                    )

                    Spacer(Modifier.height(if (settings.compactMode) 8.dp else 12.dp))

                    Box(contentAlignment = Alignment.Center) {
                        PlayPauseHalo(
                            shape = settings.playPauseShape,
                            spin = settings.playPauseSpin && controller.isPlaying,
                        )
                        GlassMediaControls(
                            playing = controller.isPlaying,
                            onPlayingChange = {
                                haptics(HapticKind.Tick)
                                controller.togglePlayPause()
                            },
                            onReplay = {
                                haptics(HapticKind.Tick)
                                controller.previous()
                            },
                            onForward = {
                                haptics(HapticKind.Tick)
                                controller.next()
                            },
                        )
                    }

                    Spacer(Modifier.height(if (settings.compactMode) 8.dp else 12.dp))
                }

                // The top bar: back FAB, track title, and the queue button.
                GlassHorizontalFloatingToolbar(
                    showFab = true,
                    onFabClick = onBack,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(top = 8.dp),
                    fabIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            modifier = Modifier.fillMaxSize(),
                        )
                    },
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .widthIn(max = 132.dp)
                            .padding(start = 12.dp, end = 2.dp),
                    )
                    GlassToolbarItem(
                        selected = false,
                        onClick = { showQueueSheet = true },
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = "Show queue",
                        )
                    }
                }
            }
        }
    }

    if (showFileInfo) {
        FileInfoSheet(track = track, info = fileInfo, onDismiss = { showFileInfo = false })
    }
    if (showSleepTimer) {
        SleepTimerSheet(controller = controller, onDismiss = { showSleepTimer = false })
    }
    if (showSpeedSheet) {
        SpeedSheet(controller = controller, onDismiss = { showSpeedSheet = false })
    }
    if (showABSheet) {
        ABRepeatSheet(controller = controller, onDismiss = { showABSheet = false })
    }
    if (showEqualizer) {
        EqualizerSheet(controller = controller, onDismiss = { showEqualizer = false })
    }
    if (showOutputSheet) {
        OutputSheet(controller = controller, onDismiss = { showOutputSheet = false })
    }
    if (showQueueSheet) {
        QueueSheet(controller = controller, onDismiss = { showQueueSheet = false })
    }
    if (showBookmarks) {
        BookmarkSheet(controller = controller, onDismiss = { showBookmarks = false })
    }
    if (showWhySheet) {
        WhySongSheet(
            controller = controller,
            track = track,
            tracks = LibraryCache.tracks,
            onShareCard = {
                showWhySheet = false
                showShareSheet = true
            },
            onDismiss = { showWhySheet = false },
        )
    }
    if (showShareSheet) {
        ShareCardSheet(
            tracks = LibraryCache.tracks,
            initialKind = ShareCardKind.Song,
            track = track,
            onDismiss = { showShareSheet = false },
        )
    }
}
