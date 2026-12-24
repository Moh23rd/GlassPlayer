package dev.moh23rd.glassplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.bookmarks.BookmarkStore
import dev.moh23rd.glassplayer.library.LibraryCache
import dev.moh23rd.glassplayer.library.formatTime
import dev.moh23rd.glassplayer.player.PlayerController
import dev.moh23rd.glassplayer.player.RepeatMode
import dev.moh23rd.glassplayer.playback.DEFAULT_PLAYBACK_SPEED
import dev.moh23rd.glassplayer.playback.EqualizerSession
import dev.moh23rd.glassplayer.playback.PlaybackToolsSession
import dev.moh23rd.glassplayer.playback.eqIsActive
import dev.moh23rd.glassplayer.playback.playbackSpeedLabel
import dev.moh23rd.glassplayer.settings.LikedStore
import dev.moh23rd.glassplayer.share.ShareCardKind
import dev.moh23rd.glassplayer.sleep.SleepTimerSession
import dev.moh23rd.glassplayer.sleep.SleepTimerState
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
 * glass controls floating over it.
 *
 * - Top: [GlassHorizontalFloatingToolbar] with a back FAB, the track title and
 *   the queue button, which opens [QueueSheet].
 * - Middle: large album art, title, artist and a heart button that likes or
 *   unlikes the song (liked songs feed the Favor liked songs shuffle rule).
 * - Bottom: the wavy Material seek bar with current and total time, the
 *   shuffle / repeat [GlassButtonGroup] next to the lyrics, sleep timer,
 *   speed, A-B repeat, equaliser and audio output [GlassIconButton]s, and
 *   [GlassMediaControls] for play/pause, previous and next.
 *
 * The bookmark button opens [BookmarkSheet] to mark the current position and
 * jump to, rename or delete the song's bookmarks. The lightbulb button beside
 * the artist opens [WhySongSheet] (why this song was picked, start radio from
 * it, exclude it or its album from mixes, share a card) and the share button
 * opens [ShareCardSheet]. The sleep timer button opens [SleepTimerSheet], the
 * speed button opens [SpeedSheet], the A-B button opens [ABRepeatSheet], the
 * equaliser button opens [EqualizerSheet], the output button opens [OutputSheet]
 * and the queue button opens [QueueSheet]. A button gets a small dot while its
 * tool is active (a timer is on, the speed is not 1x, A-B repeat has a mark
 * set, or the equaliser is on with a band moved), so the state is visible
 * after the sheet is closed.
 */
@Composable
fun NowPlayingScreen(
    controller: PlayerController,
    onBack: () -> Unit,
    onOpenLyrics: () -> Unit,
) {
    val track = controller.currentTrack ?: return
    val context = LocalContext.current

    // The player doesn't push its position; read it while this screen is visible.
    LaunchedEffect(controller) {
        while (true) {
            controller.refreshProgress()
            delay(200L)
        }
    }

    val shuffled = controller.queue.shuffled
    val repeat = controller.repeatMode
    var showQueueSheet by rememberSaveable { mutableStateOf(false) }
    var showSleepTimer by rememberSaveable { mutableStateOf(false) }
    var showSpeedSheet by rememberSaveable { mutableStateOf(false) }
    var showABSheet by rememberSaveable { mutableStateOf(false) }
    var showEqualizer by rememberSaveable { mutableStateOf(false) }
    var showOutputSheet by rememberSaveable { mutableStateOf(false) }
    var showBookmarks by rememberSaveable { mutableStateOf(false) }
    var showWhySheet by rememberSaveable { mutableStateOf(false) }
    var showShareSheet by rememberSaveable { mutableStateOf(false) }
    val sleepTimer by SleepTimerSession.state.collectAsState()
    val sleepTimerActive = sleepTimer.timer != SleepTimerState.Off
    val tools by PlaybackToolsSession.state.collectAsState()
    val speedChanged = tools.currentSpeed != DEFAULT_PLAYBACK_SPEED
    val abRepeatMarked = tools.abRepeat.startMs != null
    val equalizer by EqualizerSession.state.collectAsState()
    val equalizerActive = eqIsActive(equalizer.enabled, equalizer.bandLevelsMb)

    GlassScope(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            AlbumBackdrop(track)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Room for the floating toolbar above.
                Spacer(Modifier.height(96.dp))

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    val artSize = minOf(maxWidth * 0.84f, maxHeight - 140.dp).coerceAtLeast(96.dp)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        AlbumArt(
                            track = track,
                            modifier = Modifier
                                .size(artSize)
                                .shadow(
                                    elevation = 28.dp,
                                    shape = RoundedCornerShape(32.dp),
                                    ambientColor = Color.Black,
                                    spotColor = Color.Black,
                                ),
                            corner = 32.dp,
                        )
                        Spacer(Modifier.height(24.dp))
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

                SeekSection(
                    controller = controller,
                    positionMs = controller.positionMs,
                    durationMs = controller.durationMs,
                    playing = controller.isPlaying,
                )

                Spacer(Modifier.height(16.dp))

                // Row 1: shuffle / repeat group, lyrics and bookmarks.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassButtonGroup(
                        checked = listOf(shuffled, repeat != RepeatMode.Off),
                        onCheckedChange = { index, _ ->
                            if (index == 0) controller.setShuffle(!shuffled) else controller.cycleRepeat()
                        },
                        size = GlassButtonSize.Medium,
                        role = Role.Checkbox,
                        contentPadding = PaddingValues(horizontal = 22.dp),
                    ) { index ->
                        if (index == 0) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = if (shuffled) "Shuffle on" else "Shuffle off",
                                modifier = Modifier.size(22.dp),
                            )
                        } else {
                            Icon(
                                imageVector = if (repeat == RepeatMode.One) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                contentDescription = when (repeat) {
                                    RepeatMode.Off -> "Repeat off"
                                    RepeatMode.All -> "Repeat all"
                                    RepeatMode.One -> "Repeat one"
                                },
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    GlassIconButton(
                        onClick = onOpenLyrics,
                        size = GlassButtonSize.Medium,
                        width = GlassIconButtonWidth.Default,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lyrics,
                            contentDescription = "Lyrics",
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    GlassIconButton(
                        onClick = { showBookmarks = true },
                        size = GlassButtonSize.Medium,
                        width = GlassIconButtonWidth.Default,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkAdd,
                                contentDescription = "Bookmarks",
                                modifier = Modifier.size(24.dp),
                            )
                            if (BookmarkStore.bookmarks.any { it.trackId == track.id }) {
                                ActiveDot(Modifier.align(Alignment.TopEnd))
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Row 2: the playback tools, as narrow glass buttons.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassIconButton(
                        onClick = { showSleepTimer = true },
                        size = GlassButtonSize.Medium,
                        width = GlassIconButtonWidth.Narrow,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Bedtime,
                                contentDescription = if (sleepTimerActive) "Sleep timer on" else "Sleep timer",
                                modifier = Modifier.size(24.dp),
                            )
                            if (sleepTimerActive) ActiveDot(Modifier.align(Alignment.TopEnd))
                        }
                    }
                    GlassIconButton(
                        onClick = { showSpeedSheet = true },
                        size = GlassButtonSize.Medium,
                        width = GlassIconButtonWidth.Narrow,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Speed,
                                contentDescription = if (speedChanged) {
                                    "Playback speed ${playbackSpeedLabel(tools.currentSpeed)}"
                                } else {
                                    "Playback speed"
                                },
                                modifier = Modifier.size(24.dp),
                            )
                            if (speedChanged) ActiveDot(Modifier.align(Alignment.TopEnd))
                        }
                    }
                    GlassIconButton(
                        onClick = { showABSheet = true },
                        size = GlassButtonSize.Medium,
                        width = GlassIconButtonWidth.Narrow,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Loop,
                                contentDescription = if (abRepeatMarked) "A-B repeat on" else "A-B repeat",
                                modifier = Modifier.size(24.dp),
                            )
                            if (abRepeatMarked) ActiveDot(Modifier.align(Alignment.TopEnd))
                        }
                    }
                    GlassIconButton(
                        onClick = { showEqualizer = true },
                        size = GlassButtonSize.Medium,
                        width = GlassIconButtonWidth.Narrow,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Equalizer,
                                contentDescription = if (equalizerActive) "Equaliser on" else "Equaliser",
                                modifier = Modifier.size(24.dp),
                            )
                            if (equalizerActive) ActiveDot(Modifier.align(Alignment.TopEnd))
                        }
                    }
                    GlassIconButton(
                        onClick = { showOutputSheet = true },
                        size = GlassButtonSize.Medium,
                        width = GlassIconButtonWidth.Narrow,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Speaker,
                            contentDescription = "Audio output",
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                GlassMediaControls(
                    playing = controller.isPlaying,
                    onPlayingChange = { controller.togglePlayPause() },
                    onReplay = { controller.previous() },
                    onForward = { controller.next() },
                )

                Spacer(Modifier.height(12.dp))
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

/** A small white dot that marks an active tool on a glass button. */
@Composable
private fun ActiveDot(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(7.dp)
            .background(Color.White, CircleShape),
    )
}

/** The wavy seek bar and the current / total time under it. */
@Composable
private fun SeekSection(
    controller: PlayerController,
    positionMs: Long,
    durationMs: Long,
    playing: Boolean,
) {
    val interaction = remember { MutableInteractionSource() }
    val dragging by interaction.collectIsDraggedAsState()
    val pressing by interaction.collectIsPressedAsState()
    val scrubbing = dragging || pressing
    var scrub by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(scrubbing) {
        if (!scrubbing) scrub = null
    }

    val playerFraction = if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    val fraction = scrub ?: playerFraction

    Column(Modifier.fillMaxWidth()) {
        WavySeekBar(
            fraction = fraction,
            onFractionChange = { value ->
                val clamped = value.coerceIn(0f, 1f)
                scrub = clamped
                controller.seekToFraction(clamped)
            },
            wavy = playing && !scrubbing,
            interactionSource = interaction,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val style = MaterialTheme.typography.labelLarge
            val color = Color.White.copy(alpha = 0.82f)
            Text(formatTime((fraction * durationMs).toLong()), style = style, color = color)
            Text(formatTime(durationMs), style = style, color = color)
        }
    }
}

/**
 * M3's slider with Expressive's bar handle and the stock wavy progress
 * indicator as its track. The wave flattens while paused or scrubbing.
 * Colors are white so they read on the darkened album art in both themes.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WavySeekBar(
    fraction: Float,
    onFractionChange: (Float) -> Unit,
    wavy: Boolean,
    interactionSource: MutableInteractionSource,
) {
    val activeColor = Color.White
    val trackColor = Color.White.copy(alpha = 0.28f)
    val colors = SliderDefaults.colors(thumbColor = activeColor)
    val halfGap = with(LocalDensity.current) { (ThumbSize.width / 2 + ThumbTrackGap).toPx() }
    // Material 3 1.5's custom thumb and track need a SliderState. It follows
    // playback; a drag reports through onValueChange and comes back as [fraction].
    val state = remember { SliderState(value = fraction.coerceIn(0f, 1f)) }
    SideEffect { state.value = fraction.coerceIn(0f, 1f) }
    Slider(
        state = state,
        onValueChange = onFractionChange,
        interactionSource = interactionSource,
        colors = colors,
        thumb = {
            SliderDefaults.Thumb(
                interactionSource = interactionSource,
                colors = colors,
                thumbSize = ThumbSize,
            )
        },
        track = { sliderState ->
            var widthPx by remember { mutableFloatStateOf(0f) }
            LinearWavyProgressIndicator(
                progress = {
                    if (widthPx == 0f) 0f
                    else ((sliderState.value * widthPx - halfGap) / widthPx).coerceIn(0f, 1f)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { widthPx = it.width.toFloat() },
                color = activeColor,
                trackColor = trackColor,
                gapSize = ThumbSize.width + ThumbTrackGap * 2,
                amplitude = { if (wavy) 1f else 0f },
            )
        },
        modifier = Modifier.fillMaxWidth(),
    )
}
