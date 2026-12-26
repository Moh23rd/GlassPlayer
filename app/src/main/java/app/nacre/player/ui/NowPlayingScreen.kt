package app.nacre.player.ui

import app.nacre.player.ui.icons.Lucide as Icons

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nacre.player.data.Track
import app.nacre.player.player.PlayerController
import app.nacre.player.settings.LikedStore
import app.nacre.player.ux.HapticKind
import dev.supergooey.materialglass.glass.GlassScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Now Playing, redesigned to the podcast-player layout:
 *
 * - Full-bleed cover art at the top that fades into the solid cover colour;
 *   the colour comes from the song's palette and is darkened until white
 *   text reads on it.
 * - A small drag handle at the top centre. Drag down (or use system back)
 *   to close; a predictive back gesture scales and fades the screen.
 * - Title block: the artist in a small muted line, the bold single-line
 *   title, the Like heart and the "•••" button beside it. All rarely used
 *   actions live in its frosted menu: shuffle, repeat, A-B repeat,
 *   bookmarks, equaliser, why this song, share card and file info.
 * - Thin seek line with elapsed time at the left and remaining time at the
 *   right; tap or drag to seek.
 * - The redesigned MaterialGlass transport: round Previous, pale Play/Pause
 *   pill, round Next (replaces the 15 / 60 skip buttons of the design).
 * - The bottom glass dock with the five main tools: speed, lyrics, audio
 *   output, queue and sleep timer. Speed, output and sleep timer show a dot
 *   when they are changed or active.
 *
 * The "•••" menu and every bottom sheet draw inside this screen's glass
 * scope ([NowMenu], [NowSheets]), so each one blurs the screen behind it.
 */
@Composable
fun NowPlayingScreen(
    controller: PlayerController,
    onBack: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenArtist: ((String) -> Unit)? = null,
) {
    val track = controller.currentTrack ?: return
    val context = LocalContext.current
    val haptics = rememberAppHaptics()
    val reduced = rememberReducedMotion()

    // The player doesn't push its position; read it while this screen is visible.
    LaunchedEffect(controller) {
        while (true) {
            controller.refreshProgress()
            delay(200L)
        }
    }

    val state = rememberNowControlState(controller, track)
    val overlays = rememberNowOverlays()
    val menuAnchor = remember { NowMenuAnchor() }
    val liked = track.id in LikedStore.ids

    // Predictive back: the screen shrinks and fades as the gesture moves back.
    // With the menu or a sheet open, back only closes that overlay.
    var backProgress by remember { mutableFloatStateOf(0f) }
    PredictiveBackHandler(enabled = true) { progress ->
        if (overlays.anyOpen) {
            try {
                progress.collect { }
                overlays.closeTop()
            } finally {
                backProgress = 0f
            }
            return@PredictiveBackHandler
        }
        try {
            progress.collect { event ->
                backProgress = event.progress.coerceIn(0f, 1f)
            }
            onBack()
        } finally {
            backProgress = 0f
        }
    }

    // Drag the sheet down to close, like the drag handle suggests. The offset
    // is accumulated right in the pointer callback so a fast flick is never
    // lost; the settle animation then plays it out or back.
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val settle = remember { Animatable(0f) }
    val dragScope = rememberCoroutineScope()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = if (reduced) 0f else backProgress
                val s = 1f - 0.06f * p
                scaleX = s
                scaleY = s
                val dragFraction = (dragOffset / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
                alpha = (1f - 0.35f * p - 0.45f * dragFraction).coerceIn(0.3f, 1f)
                translationX = -size.width * 0.04f * p
                translationY = if (reduced) 0f else dragOffset
            }
            .pointerInput(reduced) {
                val threshold = 88.dp.toPx()
                detectVerticalDragGestures(
                    onDragStart = {},
                    onVerticalDrag = { change, amount ->
                        change.consume()
                        // The menu and the sheets take drags while they are open.
                        if (!overlays.anyOpen) dragOffset = (dragOffset + amount).coerceIn(0f, size.height.toFloat())
                    },
                    onDragEnd = {
                        if (overlays.anyOpen) return@detectVerticalDragGestures
                        val from = dragOffset
                        if (from > threshold) {
                            if (reduced) {
                                onBack()
                            } else {
                                dragScope.launch {
                                    settle.snapTo(from)
                                    settle.animateTo(size.height.toFloat(), NacreTween.exit(reduced)) {
                                        dragOffset = value
                                    }
                                    onBack()
                                }
                            }
                        } else {
                            dragScope.launch {
                                settle.snapTo(from)
                                settle.animateTo(
                                    targetValue = 0f,
                                    animationSpec = NacreSpring.settle(reduced),
                                ) {
                                    dragOffset = value
                                }
                            }
                        }
                    },
                    onDragCancel = {
                        if (overlays.anyOpen) return@detectVerticalDragGestures
                        val from = dragOffset
                        dragScope.launch {
                            settle.snapTo(from)
                            settle.animateTo(0f, NacreSpring.settle(reduced)) { dragOffset = value }
                        }
                    },
                )
            },
    ) {
        val colours = rememberNowPlayingColours(track)
        val horizontal = 20.dp

        GlassScope(modifier = Modifier.fillMaxSize(), appearance = NacreGlass.Lens) {
            val host = remember(this, colours) { GlassSheetHost(this, colours) }
            CompositionLocalProvider(LocalGlassSheetHost provides host) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { menuAnchor.onRootPositioned(it) },
                ) {
                    NowBackdrop(track = track, colours = colours)

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = horizontal),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        NowGrabber(Modifier.padding(top = 6.dp))

                        // Pushes the title block, seek line and controls to the bottom.
                        Spacer(Modifier.weight(1f))

                        NowTitleRow(
                            track = track,
                            liked = liked,
                            onArtist = onOpenArtist?.let { open -> { open(track.artist) } },
                            onLike = {
                                LikedStore.toggle(context, track.id)
                                haptics(HapticKind.Tick)
                            },
                            onMenuOpen = { overlays.menu = true },
                            onMenuAnchor = { menuAnchor.onButtonPositioned(it) },
                        )

                        Spacer(Modifier.height(8.dp))

                        NowSeekBar(
                            positionMs = controller.positionMs,
                            durationMs = controller.durationMs,
                            onSeekFraction = { fraction ->
                                controller.seekToFraction(fraction)
                                haptics(HapticKind.Tick)
                            },
                        )

                        Spacer(Modifier.height(22.dp))

                        NowTransport(
                            playing = controller.isPlaying,
                            colours = colours,
                            onPrevious = {
                                haptics(HapticKind.Tick)
                                controller.previous()
                            },
                            onPlayPause = {
                                haptics(HapticKind.Tick)
                                controller.togglePlayPause()
                            },
                            onNext = {
                                haptics(HapticKind.Tick)
                                controller.next()
                            },
                        )

                        Spacer(Modifier.height(24.dp))

                        NowDock(
                            colours = colours,
                            speedActive = state.speedChanged,
                            outputActive = state.outputPinned,
                            sleepActive = state.sleepTimerActive,
                            onSpeed = { overlays.speed = true },
                            onLyrics = onOpenLyrics,
                            onOutput = { overlays.output = true },
                            onQueue = { overlays.queue = true },
                            onSleep = { overlays.sleepTimer = true },
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )

                        Spacer(Modifier.height(6.dp))
                    }

                    NowMenu(
                        overlays = overlays,
                        state = state,
                        colours = colours,
                        anchor = menuAnchor.rect,
                        controller = controller,
                        haptics = haptics,
                    )

                    // The frosted sheets live in the same glass scope as the
                    // screen, so each one blurs the screen behind it.
                    NowSheets(overlays = overlays, controller = controller, track = track)
                }
            }
        }
    }
}

/**
 * Artist line, bold scrolling single-line title, the Like heart and the
 * "•••" button that opens the frosted menu of rare actions. Like comes
 * first, then the ellipsis beside it. Titles that fit stay still; a title
 * that overflows scrolls with fading edges (see [MarqueeText]).
 */
@Composable
private fun NowTitleRow(
    track: Track,
    liked: Boolean,
    onArtist: (() -> Unit)?,
    onLike: () -> Unit,
    onMenuOpen: () -> Unit,
    onMenuAnchor: (LayoutCoordinates) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        if (onArtist != null) {
            // The artist line is a link to the artist page, marked with a small
            // chevron so the tap target is easy to find.
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onArtist)
                    .padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ChevronRight,
                    contentDescription = "Open artist",
                    tint = Color.White.copy(alpha = 0.62f),
                    modifier = Modifier.size(18.dp),
                )
            }
        } else {
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.74f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MarqueeText(
                text = track.title,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onLike,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (liked) "Unlike" else "Like",
                    tint = Color.White.copy(alpha = if (liked) 1f else 0.92f),
                    modifier = Modifier.size(24.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onMenuOpen,
                    )
                    .onGloballyPositioned(onMenuAnchor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreHorizontal,
                    contentDescription = "More actions",
                    tint = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.size(NacreIconSize.large),
                )
            }
        }
    }
}
