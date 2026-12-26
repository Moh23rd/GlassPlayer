package app.nacre.player.ui

import android.media.AudioManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nacre.player.data.Track
import app.nacre.player.library.formatTime
import app.nacre.player.lyrics.LyricLine
import app.nacre.player.lyrics.Lyrics
import app.nacre.player.lyrics.LyricsParser
import app.nacre.player.lyrics.LyricsSource
import app.nacre.player.player.PlayerController
import app.nacre.player.player.RepeatMode
import app.nacre.player.ui.glass.GlassButtonGroup
import app.nacre.player.ui.glass.GlassGroupAction
import app.nacre.player.ui.glass.GlassGroupDivider
import app.nacre.player.ui.glass.GlassIconButton
import app.nacre.player.ui.glass.GlassMaterial
import app.nacre.player.ui.glass.GlassRangeSlider
import app.nacre.player.ui.glass.GlassSurface
import app.nacre.player.ui.glass.LocalGlassBackdrop
import app.nacre.player.ui.glass.LocalGlassSurface
import app.nacre.player.ui.glass.glassSource
import app.nacre.player.ui.glass.rememberGlassBackdropState
import app.nacre.player.ui.theme.AlloRound
import app.nacre.player.ui.theme.CodaTheme
import app.nacre.player.ui.theme.CodaType
import app.nacre.player.ui.theme.alloStyle
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class NowPlayingMode { Player, Lyrics, Queue }

/** Full-screen Now Playing layer with the lyrics and queue views on the same blurred backdrop. */
// Allo styles for the lines that change size or weight on their own; built once.
private val ArtistLineStyle = alloStyle(19f, 24f, FontWeight.Normal, tracking = 0.05f, roundness = AlloRound.Body)
private val LyricActiveStyle = alloStyle(28f, 35f, FontWeight.Bold, tracking = -0.25f, roundness = AlloRound.Title)
private val LyricIdleStyle = alloStyle(26f, 33f, FontWeight.Bold, tracking = -0.25f, roundness = AlloRound.Title)
private val PlainLyricStyle = alloStyle(20f, 28f, FontWeight.SemiBold, tracking = -0.05f, roundness = AlloRound.Title)

@Composable
fun NowPlayingOverlay(controller: CodaController) {
    val track = controller.player.currentTrack
    var mode by remember { mutableStateOf(NowPlayingMode.Player) }
    if (track == null) {
        LaunchedEffect(Unit) { controller.showNowPlaying = false }
        return
    }
    val backdropArt = rememberTrackArt(track, 256)
    val coverArt = rememberTrackArt(track, 800)
    val palette = rememberPalette(track)
    // The blurred artwork is the backdrop layer the clear glass controls bend on this screen.
    val backdrop = rememberGlassBackdropState()
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(
            LocalGlassBackdrop provides backdrop,
            LocalGlassSurface provides GlassSurface.Liquid,
        ) {
            Box(Modifier.matchParentSize().glassSource(backdrop)) {
                BlurBackdrop(backdropArt, palette, Modifier.matchParentSize())
            }
            // Player, lyrics and queue cross-fade with a small rise on the GPU.
            AnimatedContent(
                targetState = mode,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = { CodaMotion.modeTransform() },
                label = "npMode",
            ) { current ->
                when (current) {
                    NowPlayingMode.Player -> PlayerBody(
                        controller = controller,
                        track = track,
                        coverArt = coverArt,
                        onOpenLyrics = { mode = NowPlayingMode.Lyrics },
                        onOpenQueue = { mode = NowPlayingMode.Queue },
                    )
                    NowPlayingMode.Lyrics -> LyricsBody(
                        controller = controller,
                        track = track,
                        coverArt = coverArt,
                        onBack = { mode = NowPlayingMode.Player },
                    )
                    NowPlayingMode.Queue -> QueueBody(controller, onClose = { mode = NowPlayingMode.Player })
                }
            }
        }
    }
}

/** The grabber at the top: drag it down to close the Now Playing layer. */
@Composable
private fun DragHandle(controller: CodaController, onDragDown: (() -> Unit)? = null) {
    var pulled by remember { mutableFloatStateOf(0f) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { pulled = 0f },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        pulled += dragAmount
                        if (pulled > 80.dp.toPx()) {
                            pulled = 0f
                            if (onDragDown != null) onDragDown() else controller.showNowPlaying = false
                        }
                    },
                    onDragEnd = { pulled = 0f },
                    onDragCancel = { pulled = 0f },
                )
            }
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.width(38.dp).height(5.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.5f)))
    }
}

/** The main Now Playing page: cover, title row, progress, transport, volume and the bottom links. */
@Composable
private fun PlayerBody(
    controller: CodaController,
    track: Track,
    coverArt: ImageBitmap?,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
) {
    val player = controller.player
    val colors = CodaTheme.colors
    val liked = track.id in controller.liked
    val duration = player.durationMs
    val position = player.positionMs
    var scrub by remember(track.id) { mutableStateOf<Float?>(null) }
    val fraction = scrub ?: if (duration > 0L) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        DragHandle(controller)
        Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 26.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .aspectRatio(1f)
                    .shadow(24.dp, RoundedCornerShape(22.dp), clip = false, ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = 0.5f))
                    .clip(RoundedCornerShape(22.dp)),
            ) {
                ArtworkImage(coverArt, Modifier.fillMaxSize(), corner = 22.dp, seed = track.album.ifBlank { track.title }, glyph = CodaIcons.MusicNote, glyphSize = 72.dp)
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    CodaText(track.title, style = CodaType.SectionTitle, color = Color.White, maxLines = 1)
                    CodaText(
                        track.artist.ifBlank { "Unknown artist" },
                        style = ArtistLineStyle,
                        color = Color.White.copy(alpha = 0.82f),
                        maxLines = 1,
                    )
                }
                // Icons for actions: three clear glass buttons, 8 dp apart.
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassIconButton(
                        icon = CodaIcons.AddToQueue,
                        contentDescription = "Add to queue",
                        onClick = { player.addToQueue(track) },
                        tintContent = Color.White,
                    )
                    GlassIconButton(
                        icon = if (liked) CodaFilledIcons.Heart else CodaIcons.Heart,
                        contentDescription = if (liked) "Remove from Liked Songs" else "Add to Liked Songs",
                        onClick = { controller.toggleLike(track) },
                        material = if (liked) GlassMaterial.Tinted else GlassMaterial.Clear,
                        tint = colors.accent,
                        tintContent = Color.White,
                    )
                    GlassIconButton(
                        icon = CodaIcons.More,
                        contentDescription = "More options",
                        onClick = { controller.sheet = CodaSheetState.NowPlayingMore(track) },
                        tintContent = Color.White,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            ProgressSlider(
                fraction = fraction,
                scrubbing = scrub != null,
                onValueChange = { scrub = it },
                onValueChangeFinished = {
                    scrub?.let { player.seekToFraction(it) }
                    scrub = null
                },
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                CodaText(
                    formatTime(scrub?.let { (it * duration).toLong() } ?: position),
                    style = CodaType.Secondary,
                    color = Color.White.copy(alpha = 0.8f),
                )
                Spacer(Modifier.weight(1f))
                OutlinedBadge(qualityLabel(track))
                Spacer(Modifier.weight(1f))
                CodaText(
                    "-" + formatTime((duration - position).coerceAtLeast(0L)),
                    style = CodaType.Secondary,
                    color = Color.White.copy(alpha = 0.8f),
                )
            }
            Spacer(Modifier.weight(1f))
            TransportRow(player)
            Spacer(Modifier.weight(1f))
            VolumeRow()
            Spacer(Modifier.height(18.dp))
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.38f))))
                .navigationBarsPadding()
                .padding(start = 26.dp, end = 20.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CodaIcon(CodaIcons.Device, Color.White, size = 19.dp)
            Spacer(Modifier.width(8.dp))
            CodaText("This phone", style = CodaType.Secondary.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = Color.White.copy(alpha = 0.95f), maxLines = 1)
            Spacer(Modifier.weight(1f))
            // Two actions sharing one glass body (the kit's Button Group), words for choices.
            GlassButtonGroup(height = 44.dp) {
                GlassGroupAction(text = "Queue", icon = CodaIcons.Queue, contentDescription = "Open queue", onClick = onOpenQueue, iconSize = 18.dp, contentColor = Color.White)
                GlassGroupDivider(height = 18.dp, color = Color.White)
                GlassGroupAction(text = "Lyrics", icon = CodaIcons.Lyrics, contentDescription = "Open lyrics", onClick = onOpenLyrics, iconSize = 18.dp, contentColor = Color.White)
            }
        }
    }
}

/**
 * Progress bar: glides between the position updates so it never jumps, and
 * follows the finger at once while the user drags. Only this small composable
 * reads the animated value; its Canvas redraw is drawn by the GPU.
 */
@Composable
private fun ProgressSlider(fraction: Float, scrubbing: Boolean, onValueChange: (Float) -> Unit, onValueChangeFinished: () -> Unit) {
    val shown by animateFloatAsState(
        targetValue = fraction,
        animationSpec = if (scrubbing) snap() else tween(250, easing = LinearEasing),
        label = "progress",
    )
    // Glass slider: a white pill that opens into a clear lens that bends the backdrop while held.
    GlassRangeSlider(
        value = shown,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        activeColor = Color.White,
        trackColor = Color.White.copy(alpha = 0.28f),
        trackHeight = 8.dp,
        iconTint = Color.White,
    )
}

/**
 * Transport: one tinted glass button (Play, the row's primary action) and clear
 * glass buttons beside it. Toggled-on shuffle and repeat take the accent, as
 * the kit's tinted glass does.
 */
@Composable
private fun TransportRow(player: PlayerController) {
    val colors = CodaTheme.colors
    val shuffleOn = player.queue.shuffled
    val repeat = player.repeatMode
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        GlassIconButton(
            icon = CodaIcons.Shuffle,
            contentDescription = if (shuffleOn) "Shuffle on" else "Shuffle off",
            onClick = { player.setShuffle(!shuffleOn) },
            size = 44.dp,
            iconSize = 20.dp,
            material = if (shuffleOn) GlassMaterial.Tinted else GlassMaterial.Clear,
            tint = colors.accent,
            tintContent = Color.White,
        )
        GlassIconButton(
            icon = CodaFilledIcons.Previous,
            contentDescription = "Previous",
            onClick = { player.previous() },
            size = 56.dp,
            iconSize = 26.dp,
            tintContent = Color.White,
        )
        Crossfade(targetState = player.isPlaying, animationSpec = tween(180, easing = CodaMotion.Ease), label = "playPause") { playing ->
            GlassIconButton(
                icon = if (playing) CodaFilledIcons.Pause else CodaFilledIcons.Play,
                contentDescription = if (playing) "Pause" else "Play",
                onClick = { player.togglePlayPause() },
                size = 64.dp,
                iconSize = 30.dp,
                material = GlassMaterial.Tinted,
                tint = colors.accent,
                tintContent = Color.White,
            )
        }
        GlassIconButton(
            icon = CodaFilledIcons.Next,
            contentDescription = "Next",
            onClick = { player.next() },
            size = 56.dp,
            iconSize = 26.dp,
            tintContent = Color.White,
        )
        GlassIconButton(
            icon = if (repeat == RepeatMode.One) CodaIcons.RepeatOne else CodaIcons.Repeat,
            contentDescription = when (repeat) {
                RepeatMode.Off -> "Repeat off"
                RepeatMode.All -> "Repeat all"
                RepeatMode.One -> "Repeat one"
            },
            onClick = { player.cycleRepeat() },
            size = 44.dp,
            iconSize = 20.dp,
            material = if (repeat != RepeatMode.Off) GlassMaterial.Tinted else GlassMaterial.Clear,
            tint = colors.accent,
            tintContent = Color.White,
        )
    }
}

@Composable
private fun VolumeRow() {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val max = remember { (audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 1).coerceAtLeast(1) }
    var volume by remember { mutableIntStateOf(audio?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0) }
    val fraction = (volume.toFloat() / max).coerceIn(0f, 1f)
    GlassRangeSlider(
        value = fraction,
        onValueChange = { f ->
            val v = (f * max).roundToInt().coerceIn(0, max)
            if (audio != null) runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0) }
            volume = v
        },
        activeColor = Color.White,
        trackColor = Color.White.copy(alpha = 0.28f),
        trackHeight = 12.dp,
        startIcon = CodaIcons.VolumeLow,
        endIcon = CodaIcons.VolumeHigh,
        iconTint = Color.White.copy(alpha = 0.9f),
    )
}

/** Lyrics page: small header with the song facts, then the big scrolling lines. */
@Composable
private fun LyricsBody(controller: CodaController, track: Track, coverArt: ImageBitmap?, onBack: () -> Unit) {
    val player = controller.player
    val colors = CodaTheme.colors
    val liked = track.id in controller.liked
    var lyrics by remember(track.id) { mutableStateOf<Lyrics?>(null) }
    var loaded by remember(track.id) { mutableStateOf(false) }
    LaunchedEffect(track.id) {
        loaded = false
        lyrics = LyricsSource.load(controller.context, track)
        loaded = true
    }
    val topPad = statusBarHeight() + 108.dp
    val nav = navigationBarHeight()
    val syncedState = rememberLazyListState()
    val plainScroll = rememberScrollState()
    val current = lyrics
    Box(Modifier.fillMaxSize()) {
        when {
            current == null && !loaded -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CodaText("Loading lyrics…", style = CodaType.Body, color = Color.White.copy(alpha = 0.6f))
            }
            current == null || current.lines.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CodaText("No lyrics for this song", style = CodaType.CardTitle, color = Color.White.copy(alpha = 0.75f))
            }
            current.synced -> {
                val scrolled = syncedState.firstVisibleItemIndex > 0 || syncedState.firstVisibleItemScrollOffset > 0
                ScrollEdgeBlur(visible = scrolled, bandHeight = topPad + 16.dp, modifier = Modifier.fillMaxSize(), tint = Color.Transparent) {
                    SyncedLyrics(current, player.positionMs, syncedState, topPad, 240.dp + nav, onSeek = { player.seekTo(it) })
                }
            }
            else -> ScrollEdgeBlur(visible = plainScroll.value > 0, bandHeight = topPad + 16.dp, modifier = Modifier.fillMaxSize(), tint = Color.Transparent) {
                PlainLyrics(current.lines, plainScroll, topPad, 120.dp + nav)
            }
        }
        // Bottom fade: lines dissolve before the system navigation bar.
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(72.dp + nav).background(
                Brush.verticalGradient(0f to Color.Transparent, 0.5f to Color.Black.copy(alpha = 0.20f), 1f to Color.Black.copy(alpha = 0.52f)),
            ),
        )
        // Header keeps a soft dark scrim so the title stays clear over scrolling lines.
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.90f),
                        0.85f to Color.Black.copy(alpha = 0.82f),
                        1f to Color.Transparent,
                    ),
                )
                .statusBarsPadding()
                .padding(bottom = 20.dp),
        ) {
            DragHandle(controller, onDragDown = onBack)
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 2.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ArtworkImage(coverArt, Modifier.size(60.dp), corner = 13.dp, seed = track.album.ifBlank { track.title }, glyph = CodaIcons.MusicNote, glyphSize = 22.dp)
                Column(Modifier.weight(1f)) {
                    CodaText(track.title, style = CodaType.CardTitle.copy(fontSize = 17.sp), color = Color.White, maxLines = 1)
                    CodaText(track.artist.ifBlank { "Unknown artist" }, style = CodaType.Secondary.copy(fontSize = 15.sp), color = Color.White.copy(alpha = 0.8f), maxLines = 1)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassIconButton(
                        icon = CodaIcons.AddToQueue,
                        contentDescription = "Add to queue",
                        onClick = { player.addToQueue(track) },
                        tintContent = Color.White,
                    )
                    GlassIconButton(
                        icon = if (liked) CodaFilledIcons.Heart else CodaIcons.Heart,
                        contentDescription = if (liked) "Remove from Liked Songs" else "Add to Liked Songs",
                        onClick = { controller.toggleLike(track) },
                        material = if (liked) GlassMaterial.Tinted else GlassMaterial.Clear,
                        tint = colors.accent,
                        tintContent = Color.White,
                    )
                    GlassIconButton(
                        icon = CodaIcons.More,
                        contentDescription = "More options",
                        onClick = { controller.sheet = CodaSheetState.NowPlayingMore(track) },
                        tintContent = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun SyncedLyrics(lyrics: Lyrics, positionMs: Long, state: LazyListState, topPad: Dp, bottomPad: Dp, onSeek: (Long) -> Unit) {
    val lines = lyrics.lines
    val active = LyricsParser.activeLineIndex(lines, positionMs)
    LaunchedEffect(active) {
        if (active != null && lines.isNotEmpty()) {
            val target = (active - 2).coerceIn(0, lines.size - 1)
            runCatching { state.animateScrollToItem(target) }
        }
    }
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topPad + 40.dp, bottom = bottomPad, start = 24.dp, end = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        itemsIndexed(lines) { index, line ->
            val isActive = index == active
            val distance = if (active == null) 99 else abs(index - active)
            val targetAlpha = when {
                isActive -> 1f
                distance == 1 -> 0.44f
                distance == 2 -> 0.27f
                else -> 0.16f
            }
            // Brightness glides to the new line instead of snapping.
            val alpha by animateFloatAsState(targetAlpha, tween(CodaMotion.SLOW, easing = CodaMotion.Ease), label = "lyricAlpha")
            CodaText(
                text = line.text.ifBlank { " " },
                style = if (isActive) LyricActiveStyle else LyricIdleStyle,
                color = Color.White.copy(alpha = alpha),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isActive && line.timeMs != null) Modifier.tap { onSeek(line.timeMs) } else Modifier),
            )
        }
    }
}

@Composable
private fun PlainLyrics(lines: List<LyricLine>, scroll: ScrollState, topPad: Dp, bottomPad: Dp) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(start = 24.dp, end = 24.dp, top = topPad + 16.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        lines.forEach { line ->
            CodaText(
                line.text,
                style = PlainLyricStyle,
                color = Color.White.copy(alpha = 0.86f),
            )
        }
    }
}

/** Queue page: the playing song and everything after it, on the same blurred backdrop. */
@Composable
private fun QueueBody(controller: CodaController, onClose: () -> Unit) {
    val player = controller.player
    val queue = player.queue
    val nav = navigationBarHeight()
    val topPad = statusBarHeight() + 100.dp
    val state = rememberLazyListState()
    val scrolled = state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0
    Box(Modifier.fillMaxSize()) {
        ScrollEdgeBlur(visible = scrolled, bandHeight = topPad + 12.dp, modifier = Modifier.fillMaxSize(), tint = Color.Transparent) {
            LazyColumn(
                state = state,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = topPad, bottom = 44.dp + nav),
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
                itemsIndexed(queue.items) { index, track ->
                    QueueRow(
                        track = track,
                        active = index == queue.currentIndex,
                        onClick = { player.playAt(index) },
                    )
                }
            }
        }
        // Bottom fade under the last rows.
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(44.dp + nav).background(
                Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f))),
            ),
        )
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.90f),
                        0.85f to Color.Black.copy(alpha = 0.82f),
                        1f to Color.Transparent,
                    ),
                )
                .statusBarsPadding()
                .padding(bottom = 20.dp),
        ) {
            DragHandle(controller, onDragDown = onClose)
            Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                CodaText("Queue", style = CodaType.SectionTitle, color = Color.White, modifier = Modifier.weight(1f))
                GlassIconButton(icon = CodaIcons.Close, contentDescription = "Close queue", onClick = onClose, iconSize = 18.dp, tintContent = Color.White)
            }
        }
    }
}

@Composable
private fun QueueRow(track: Track, active: Boolean, onClick: () -> Unit) {
    val art = rememberTrackArt(track, 128)
    val fill by animateColorAsState(
        targetValue = if (active) Color.White.copy(alpha = 0.16f) else Color.Transparent,
        animationSpec = tween(220, easing = CodaMotion.Ease),
        label = "queueActive",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(fill)
            .tap(onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ArtworkImage(art, Modifier.size(44.dp), corner = 8.dp, seed = track.album.ifBlank { track.title }, glyph = CodaIcons.MusicNote, glyphSize = 17.dp)
        Column(Modifier.weight(1f)) {
            CodaText(track.title, style = CodaType.TrackTitle, color = if (active) CodaTheme.colors.accent else Color.White, maxLines = 1)
            CodaText(trackSubtitle(track), style = CodaType.Secondary.copy(fontSize = 13.sp), color = Color.White.copy(alpha = 0.68f), maxLines = 1)
        }
        CodaText(formatTime(track.durationMs), style = CodaType.Secondary.copy(fontSize = 13.sp), color = Color.White.copy(alpha = 0.6f), maxLines = 1)
    }
}

/** The codec badge shown under the progress bar ("FLAC · Lossless", "MP3", …). */
fun qualityLabel(track: Track): String {
    // MediaStore URIs carry no file extension: read the codec from the file name.
    val name = track.displayName.ifBlank { track.uri.substringAfterLast('/').substringAfterLast("%2F") }.lowercase()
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
