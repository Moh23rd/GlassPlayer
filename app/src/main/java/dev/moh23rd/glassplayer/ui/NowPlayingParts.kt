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

/** One album page's cover art, with double-tap seek on the current album and tap-to-play on others. */
@Composable
internal fun NowArt(
    artTrack: Track,
    artSize: Dp,
    isCurrent: Boolean,
    doubleTapSeek: Boolean,
    smooth: Boolean,
    seekHint: String,
    onDoubleTap: (Float) -> Unit,
    onTapOther: (() -> Unit)?,
) {
    val corner = smoothCornerDp(32f, smooth).dp
    val shape = RoundedCornerShape(corner)
    Box(
        modifier = Modifier
            .size(artSize)
            .shadow(
                elevation = 28.dp,
                shape = shape,
                ambientColor = Color.Black,
                spotColor = Color.Black,
            )
            .clip(shape)
            .pointerInput(isCurrent, doubleTapSeek, artTrack.id) {
                if (isCurrent && doubleTapSeek) {
                    detectTapGestures(
                        onDoubleTap = { position ->
                            val width = size.width.toFloat()
                            if (width > 0f) onDoubleTap((position.x / width).coerceIn(0f, 1f))
                        },
                    )
                } else if (!isCurrent && onTapOther != null) {
                    detectTapGestures(onTap = { onTapOther() })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        AlbumArt(track = artTrack, modifier = Modifier.fillMaxSize(), corner = corner)
        if (isCurrent && seekHint.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.58f),
                contentColor = Color.White,
            ) {
                Text(
                    text = seekHint,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/** A small rounded chip over the art; clickable when [onClick] is set. */
@Composable
internal fun InfoChip(text: String, onClick: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(50)
    Surface(
        shape = shape,
        color = Color.White.copy(alpha = 0.16f),
        contentColor = Color.White,
        modifier = Modifier
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .widthIn(max = 210.dp)
                .padding(horizontal = 12.dp, vertical = 6.dp),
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

/** The shape behind the glass play/pause button: Circle, Squircle or Pill. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PlayPauseHalo(shape: PlayPauseShape, spin: Boolean) {
    val transition = rememberInfiniteTransition(label = "playPauseSpin")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(animation = tween(durationMillis = 7000, easing = LinearEasing)),
        label = "playPauseAngle",
    )
    val haloShape: Shape = when (shape) {
        PlayPauseShape.Circle -> MaterialShapes.Circle.toShape()
        PlayPauseShape.Squircle -> RoundedCornerShape(30.dp)
        PlayPauseShape.Pill -> MaterialShapes.Pill.toShape()
    }
    Box(
        modifier = Modifier
            .size(width = 136.dp, height = 100.dp)
            .graphicsLayer { rotationZ = if (spin) angle else 0f }
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f), haloShape),
    )
}

/**
 * The action buttons under the seek bar, in the user's order and without the
 * hidden ones. Shuffle and Repeat share one [GlassButtonGroup] when both are
 * shown next to each other in the order; otherwise each is a single button.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GlassScope.NowPlayingActions(
    controller: PlayerController,
    settings: UxSettings,
    bookmarksActive: Boolean,
    sleepTimerActive: Boolean,
    speedChanged: Boolean,
    abRepeatMarked: Boolean,
    equalizerActive: Boolean,
    outputPinned: Boolean,
    onLyrics: () -> Unit,
    onBookmarks: () -> Unit,
    onSleepTimer: () -> Unit,
    onSpeed: () -> Unit,
    onABRepeat: () -> Unit,
    onEqualizer: () -> Unit,
    onOutput: () -> Unit,
) {
    val shuffled = controller.queue.shuffled
    val repeat = controller.repeatMode
    val visible = shownNowPlayingActions(settings)
    val hasBoth = NowPlayingAction.Shuffle in visible && NowPlayingAction.Repeat in visible
    var groupRendered = false
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        visible.forEach { action ->
            when (action) {
                NowPlayingAction.Shuffle, NowPlayingAction.Repeat -> {
                    if (hasBoth) {
                        if (!groupRendered) {
                            groupRendered = true
                            GlassButtonGroup(
                                checked = listOf(shuffled, repeat != RepeatMode.Off),
                                onCheckedChange = { index, _ ->
                                    if (index == 0) controller.setShuffle(!shuffled) else controller.cycleRepeat()
                                },
                                size = GlassButtonSize.Medium,
                                role = Role.Checkbox,
                                contentPadding = PaddingValues(horizontal = 18.dp),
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
                                        contentDescription = repeatDescription(repeat),
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                        }
                    } else if (action == NowPlayingAction.Shuffle) {
                        ActionButton(
                            icon = Icons.Rounded.Shuffle,
                            description = if (shuffled) "Shuffle on" else "Shuffle off",
                            active = shuffled,
                            narrow = true,
                            onClick = { controller.setShuffle(!shuffled) },
                        )
                    } else {
                        ActionButton(
                            icon = if (repeat == RepeatMode.One) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            description = repeatDescription(repeat),
                            active = repeat != RepeatMode.Off,
                            narrow = true,
                            onClick = { controller.cycleRepeat() },
                        )
                    }
                }
                NowPlayingAction.Lyrics -> ActionButton(
                    icon = Icons.Rounded.Lyrics,
                    description = "Lyrics",
                    active = false,
                    narrow = false,
                    onClick = onLyrics,
                )
                NowPlayingAction.Bookmarks -> ActionButton(
                    icon = Icons.Rounded.BookmarkAdd,
                    description = "Bookmarks",
                    active = bookmarksActive,
                    narrow = false,
                    onClick = onBookmarks,
                )
                NowPlayingAction.SleepTimer -> ActionButton(
                    icon = Icons.Rounded.Bedtime,
                    description = if (sleepTimerActive) "Sleep timer on" else "Sleep timer",
                    active = sleepTimerActive,
                    narrow = true,
                    onClick = onSleepTimer,
                )
                NowPlayingAction.Speed -> ActionButton(
                    icon = Icons.Rounded.Speed,
                    description = if (speedChanged) "Playback speed changed" else "Playback speed",
                    active = speedChanged,
                    narrow = true,
                    onClick = onSpeed,
                )
                NowPlayingAction.ABRepeat -> ActionButton(
                    icon = Icons.Rounded.Loop,
                    description = if (abRepeatMarked) "A-B repeat on" else "A-B repeat",
                    active = abRepeatMarked,
                    narrow = true,
                    onClick = onABRepeat,
                )
                NowPlayingAction.Equalizer -> ActionButton(
                    icon = Icons.Rounded.Equalizer,
                    description = if (equalizerActive) "Equaliser on" else "Equaliser",
                    active = equalizerActive,
                    narrow = true,
                    onClick = onEqualizer,
                )
                NowPlayingAction.Output -> ActionButton(
                    icon = Icons.Rounded.Speaker,
                    description = "Audio output",
                    active = outputPinned,
                    narrow = true,
                    onClick = onOutput,
                )
            }
        }
    }
}

private fun repeatDescription(repeat: RepeatMode): String = when (repeat) {
    RepeatMode.Off -> "Repeat off"
    RepeatMode.All -> "Repeat all"
    RepeatMode.One -> "Repeat one"
}

@Composable
private fun GlassScope.ActionButton(
    icon: ImageVector,
    description: String,
    active: Boolean,
    narrow: Boolean,
    onClick: () -> Unit,
) {
    GlassIconButton(
        onClick = onClick,
        size = GlassButtonSize.Medium,
        width = if (narrow) GlassIconButtonWidth.Narrow else GlassIconButtonWidth.Default,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                modifier = Modifier.size(24.dp),
            )
            if (active) ActiveDot(Modifier.align(Alignment.TopEnd))
        }
    }
}

/** The seek bar and the current / total time under it, in the chosen style. */
@Composable
internal fun SeekSection(
    controller: PlayerController,
    positionMs: Long,
    durationMs: Long,
    playing: Boolean,
    style: SeekBarStyle,
    bars: FloatArray?,
) {
    val playerFraction = if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    if (style == SeekBarStyle.Waveform && bars != null) {
        var scrub by remember { mutableStateOf<Float?>(null) }
        var widthPx by remember { mutableFloatStateOf(0f) }
        val fraction = scrub ?: playerFraction
        var dragging by remember { mutableStateOf(false) }
        LaunchedEffect(dragging) {
            if (!dragging) scrub = null
        }
        Column(Modifier.fillMaxWidth()) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .onSizeChanged { widthPx = it.width.toFloat() }
                    .pointerInput(widthPx) {
                        detectTapGestures { position ->
                            if (widthPx > 0f) {
                                val value = (position.x / widthPx).coerceIn(0f, 1f)
                                scrub = value
                                controller.seekToFraction(value)
                            }
                        }
                    }
                    .pointerInput(widthPx) {
                        detectHorizontalDragGestures(
                            onDragStart = { position ->
                                dragging = true
                                if (widthPx > 0f) {
                                    val value = (position.x / widthPx).coerceIn(0f, 1f)
                                    scrub = value
                                    controller.seekToFraction(value)
                                }
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                if (widthPx > 0f) {
                                    val value = (change.position.x / widthPx).coerceIn(0f, 1f)
                                    scrub = value
                                    controller.seekToFraction(value)
                                }
                            },
                            onDragEnd = { dragging = false },
                            onDragCancel = { dragging = false },
                        )
                    },
            ) {
                val count = bars.size
                if (count > 0) {
                    val gap = 2.dp.toPx()
                    val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1.5f)
                    val activeX = size.width * fraction
                    val minBar = 4.dp.toPx()
                    for (index in 0 until count) {
                        val height = (size.height * bars[index].coerceIn(0.08f, 1f)).coerceAtLeast(minBar)
                        val x = index * (barWidth + gap)
                        val top = (size.height - height) / 2f
                        val activeBar = x + barWidth / 2f <= activeX
                        drawRoundRect(
                            color = if (activeBar) Color.White else Color.White.copy(alpha = 0.30f),
                            topLeft = Offset(x, top),
                            size = Size(barWidth, height),
                            cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                        )
                    }
                    val headWidth = 3.dp.toPx()
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset((activeX - headWidth / 2f).coerceIn(0f, size.width - headWidth), 0f),
                        size = Size(headWidth, size.height),
                        cornerRadius = CornerRadius(headWidth / 2f, headWidth / 2f),
                    )
                }
            }
            SeekTimes(fraction = fraction, durationMs = durationMs)
        }
        return
    }

    val interaction = remember { MutableInteractionSource() }
    val dragging by interaction.collectIsDraggedAsState()
    val pressing by interaction.collectIsPressedAsState()
    val scrubbing = dragging || pressing
    var scrub by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(scrubbing) {
        if (!scrubbing) scrub = null
    }

    val fraction = scrub ?: playerFraction

    Column(Modifier.fillMaxWidth()) {
        WavySeekBar(
            fraction = fraction,
            onFractionChange = { value ->
                val clamped = value.coerceIn(0f, 1f)
                scrub = clamped
                controller.seekToFraction(clamped)
            },
            wavy = style == SeekBarStyle.Wavy && playing && !scrubbing,
            interactionSource = interaction,
        )
        SeekTimes(fraction = fraction, durationMs = durationMs)
    }
}

@Composable
private fun SeekTimes(fraction: Float, durationMs: Long) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        val textStyle = MaterialTheme.typography.labelLarge
        val color = Color.White.copy(alpha = 0.82f)
        Text(formatTime((fraction * durationMs).toLong()), style = textStyle, color = color)
        Text(formatTime(durationMs), style = textStyle, color = color)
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
