package dev.moh23rd.glassplayer.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.library.formatTime
import dev.moh23rd.glassplayer.player.PlayerController
import dev.moh23rd.glassplayer.player.RepeatMode
import dev.supergooey.materialglass.components.GlassButtonGroup
import dev.supergooey.materialglass.components.GlassButtonSize
import dev.supergooey.materialglass.components.GlassHorizontalFloatingToolbar
import dev.supergooey.materialglass.components.GlassIconButton
import dev.supergooey.materialglass.components.GlassIconButtonWidth
import dev.supergooey.materialglass.components.GlassMediaControls
import dev.supergooey.materialglass.components.GlassToolbarItem
import dev.supergooey.materialglass.glass.GlassScope
import dev.supergooey.materialglass.ui.theme.ThemeSettings
import kotlinx.coroutines.delay

/** M3 Expressive slider handle: a 4dp bar with a 6dp gap on each side. */
private val ThumbSize = DpSize(4.dp, 44.dp)
private val ThumbTrackGap = 6.dp

/**
 * Now Playing: the album art on a blurred, darkened copy of itself, with the
 * glass controls floating over it.
 *
 * - Top: [GlassHorizontalFloatingToolbar] with a back FAB, the track title and
 *   the queue button.
 * - Middle: large album art, title and artist.
 * - Bottom: the wavy Material seek bar with current and total time, the
 *   shuffle / repeat [GlassButtonGroup], and [GlassMediaControls] for
 *   play/pause, previous and next.
 */
@Composable
fun NowPlayingScreen(controller: PlayerController, onBack: () -> Unit) {
    val track = controller.currentTrack ?: return
    var queueOpen by rememberSaveable { mutableStateOf(false) }

    // The player doesn't push its position; read it while this screen is visible.
    LaunchedEffect(controller) {
        while (true) {
            controller.refreshProgress()
            delay(200L)
        }
    }

    if (queueOpen) {
        BackHandler { queueOpen = false }
        QueuePanel(controller = controller, onBack = { queueOpen = false })
        return
    }

    val shuffled = controller.queue.shuffled
    val repeat = controller.repeatMode

    GlassScope(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            NowPlayingBackdrop(track)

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
                    val artSize = minOf(maxWidth * 0.84f, maxHeight - 124.dp).coerceAtLeast(96.dp)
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
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White.copy(alpha = 0.78f),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                SeekSection(
                    controller = controller,
                    positionMs = controller.positionMs,
                    durationMs = controller.durationMs,
                    playing = controller.isPlaying,
                )

                Spacer(Modifier.height(16.dp))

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

                Spacer(Modifier.height(16.dp))

                GlassMediaControls(
                    playing = controller.isPlaying,
                    onPlayingChange = { controller.togglePlayPause() },
                    onReplay = { controller.previous() },
                    onForward = { controller.next() },
                )

                Spacer(Modifier.height(12.dp))
            }

            // The top bar: back FAB, track title, and the queue toggle.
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
                    selected = queueOpen,
                    onClick = { queueOpen = true },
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

/** Blurred, darkened album art filling the screen; a theme gradient if the file has no art. */
@Composable
private fun NowPlayingBackdrop(track: Track) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(scheme.primaryContainer, scheme.surface, scheme.tertiaryContainer))),
    ) {
        AsyncImage(
            model = remember(track.uri) {
                ImageRequest.Builder(context).data(Uri.parse(track.uri)).crossfade(true).build()
            },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .blur(44.dp)
                .graphicsLayer { alpha = 0.92f },
        )
        // Darken the art so white text and glass controls read on any cover.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (ThemeSettings.dark) 0.52f else 0.38f)),
        )
    }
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

/** The queue: every queued track in play order, with the current one marked. */
@Composable
private fun QueuePanel(controller: PlayerController, onBack: () -> Unit) {
    val queue = controller.queue
    GlassScope(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(Modifier.width(8.dp))
                    GlassIconButton(
                        onClick = onBack,
                        size = GlassButtonSize.Small,
                        width = GlassIconButtonWidth.Wide,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to now playing",
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Queue",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (queue.items.isEmpty()) {
                                "Empty"
                            } else {
                                "${queue.currentIndex + 1} of ${queue.items.size}"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    itemsIndexed(
                        items = queue.items,
                        key = { index, item -> "$index-${item.id}" },
                    ) { index, item ->
                        val current = index == queue.currentIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .clickable { controller.playAt(index) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AlbumArt(track = item, modifier = Modifier.size(46.dp), corner = 12.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = item.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            if (current) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = "Now playing",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            } else {
                                Text(
                                    text = formatTime(item.durationMs),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
