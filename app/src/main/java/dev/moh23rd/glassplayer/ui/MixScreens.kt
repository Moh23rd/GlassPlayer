package dev.moh23rd.glassplayer.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.library.songCountLabel
import dev.moh23rd.glassplayer.mixes.COLLAGE_PAGE_SIZE
import dev.moh23rd.glassplayer.mixes.COLLAGE_ROTATE_MS
import dev.moh23rd.glassplayer.mixes.CollageMotion
import dev.moh23rd.glassplayer.mixes.CollageSettings
import dev.moh23rd.glassplayer.mixes.CollageShape
import dev.moh23rd.glassplayer.mixes.collagePages
import dev.moh23rd.glassplayer.mixes.dailyMix
import dev.moh23rd.glassplayer.mixes.nextCollagePage
import dev.moh23rd.glassplayer.mixes.yourMix
import dev.moh23rd.glassplayer.player.PlayerController
import dev.moh23rd.glassplayer.settings.AppSettings
import dev.moh23rd.glassplayer.settings.LikedStore
import dev.moh23rd.glassplayer.stats.StatsStore
import dev.supergooey.materialglass.components.GlassHorizontalFloatingToolbar
import dev.supergooey.materialglass.glass.GlassScope
import kotlinx.coroutines.delay
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The Daily Mix screen: songs built from likes and listening history, with
 * the rest of the library as fill, refreshed each day. Opened from the Daily
 * Mix card on Home. Excluded songs and albums stay out (Settings → Library →
 * Mixes). Glass sits on the fixed top bar and the floating "Play Daily Mix /
 * Shuffle Daily Mix" split button; the cards and song rows are plain Material.
 */
@Composable
fun DailyMixScreen(
    controller: PlayerController,
    tracks: List<Track>,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
) {
    val stats = StatsStore.stats
    val likedIds = LikedStore.ids
    val exclusions = AppSettings.mixExclusionsState
    val today = LocalDate.now()
    val nowSec = System.currentTimeMillis() / 1000L
    val mix = remember(tracks, stats, likedIds, exclusions, today) {
        dailyMix(tracks, stats, likedIds, exclusions, today, nowSec)
    }
    var shuffleMode by rememberSaveable { mutableStateOf(false) }

    GlassScope(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            CalmBackdrop(Modifier.matchParentSize())

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars),
            ) {
                // Room for the floating toolbar above.
                Spacer(Modifier.height(96.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    if (mix.isEmpty()) {
                        EmptyState(
                            icon = Icons.Rounded.AutoAwesome,
                            title = "No Daily Mix yet",
                            body = "Songs you exclude from mixes stay out of Daily Mix and Your Mix. " +
                                "Add songs to your library or restore exclusions in Settings → Library → Mixes.",
                            modifier = Modifier.align(Alignment.Center),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 120.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            item(key = "hero") {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(28.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.82f),
                                    tonalElevation = 1.dp,
                                ) {
                                    Column(
                                        modifier = Modifier.padding(20.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = "Made for you",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                        )
                                        Text(
                                            text = "Daily Mix",
                                            style = MaterialTheme.typography.headlineSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                        Text(
                                            text = "${songCountLabel(mix.size)} from your likes and listening history, " +
                                                "refreshed every day. Excluded songs and albums stay out.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                                        )
                                    }
                                }
                            }
                            items(mix, key = { it.id }) { track ->
                                SongRow(
                                    track = track,
                                    playing = controller.currentTrack?.id == track.id && controller.isPlaying,
                                    onClick = {
                                        controller.playTrack(track, mix)
                                        onOpenNowPlaying()
                                    },
                                    modifier = Modifier
                                        .animateItem()
                                        .padding(horizontal = 4.dp),
                                )
                            }
                        }
                    }

                    if (mix.isNotEmpty()) {
                        PlayAllButton(
                            controller = controller,
                            tracks = mix,
                            shuffleMode = shuffleMode,
                            onShuffleChange = { shuffleMode = it },
                            onPlayed = onOpenNowPlaying,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(16.dp),
                            playLabel = "Play Daily Mix",
                            shuffleLabel = "Shuffle Daily Mix",
                            trailingDescription = "Shuffle Daily Mix",
                        )
                    }
                }
            }

            // The top bar: back FAB and the title.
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
                    text = "Daily Mix",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp),
                )
            }
        }
    }
}

/**
 * The Your Mix collage: the mix split into pages of 3 x 3 album-art tiles.
 * The tiles use the shape, motion and spacing chosen in Settings → Appearance
 * → Your Mix, and auto-rotate turns to the next page every few seconds when
 * it is on. Tap a tile to play the mix from that song; the floating glass
 * "Play Your Mix / Shuffle mix" split button plays or shuffles the whole mix.
 * Opened from the Your Mix card on Home.
 */
@Composable
fun YourMixScreen(
    controller: PlayerController,
    tracks: List<Track>,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
) {
    val stats = StatsStore.stats
    val likedIds = LikedStore.ids
    val exclusions = AppSettings.mixExclusionsState
    val nowSec = System.currentTimeMillis() / 1000L
    val settings = AppSettings.collageSettingsState
    val mix = remember(tracks, stats, likedIds, exclusions) {
        yourMix(tracks, stats, likedIds, exclusions, nowSec)
    }
    val pages = remember(mix) { collagePages(mix) }
    var shuffleMode by rememberSaveable { mutableStateOf(false) }

    val period = settings.motion.periodMs
    val transition = rememberInfiniteTransition(label = "collage")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (period > 0) period else 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "collagePhase",
    )
    val pagerState = rememberPagerState(pageCount = { pages.size })

    // Auto-rotate turns to the next collage page while it is on and there is more than one page.
    LaunchedEffect(settings.autoRotate, pages.size) {
        if (!settings.autoRotate || pages.size <= 1) return@LaunchedEffect
        while (true) {
            delay(COLLAGE_ROTATE_MS)
            pagerState.animateScrollToPage(nextCollagePage(pagerState.currentPage, pages.size))
        }
    }

    GlassScope(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            CalmBackdrop(Modifier.matchParentSize())

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars),
            ) {
                // Room for the floating toolbar above.
                Spacer(Modifier.height(96.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    if (mix.isEmpty()) {
                        EmptyState(
                            icon = Icons.Rounded.AutoAwesome,
                            title = "No collage yet",
                            body = "Songs you exclude from mixes stay out of Daily Mix and Your Mix. " +
                                "Add songs to your library or restore exclusions in Settings → Library → Mixes.",
                            modifier = Modifier.align(Alignment.Center),
                        )
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "${songCountLabel(mix.size)} · tap a tile to play the mix from there",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                            )
                            HorizontalPager(
                                state = pagerState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentPadding = PaddingValues(horizontal = 24.dp),
                                pageSpacing = 16.dp,
                            ) { pageIndex ->
                                CollagePageView(
                                    page = pages[pageIndex],
                                    pageIndex = pageIndex,
                                    settings = settings,
                                    phase = phase,
                                    onPlay = { track ->
                                        controller.playTrack(track, mix)
                                        onOpenNowPlaying()
                                    },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(vertical = 10.dp),
                                )
                            }
                            if (pages.size > 1) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(vertical = 6.dp),
                                ) {
                                    repeat(pages.size) { index ->
                                        val selected = pagerState.currentPage == index
                                        Box(
                                            modifier = Modifier
                                                .size(if (selected) 10.dp else 8.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (selected) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                                    },
                                                ),
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }

                        PlayAllButton(
                            controller = controller,
                            tracks = mix,
                            shuffleMode = shuffleMode,
                            onShuffleChange = { shuffleMode = it },
                            onPlayed = onOpenNowPlaying,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(16.dp),
                            playLabel = "Play Your Mix",
                            shuffleLabel = "Shuffle mix",
                            trailingDescription = "Shuffle Your Mix",
                        )
                    }
                }
            }

            // The top bar: back FAB and the title.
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
                    text = "Your Mix",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp),
                )
            }
        }
    }
}

/** One 3 x 3 page of the collage, with the chosen shape, spacing and motion on each tile. */
@Composable
private fun CollagePageView(
    page: List<Track>,
    pageIndex: Int,
    settings: CollageSettings,
    phase: Float,
    onPlay: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    val gap = settings.spacing.gapDp.dp
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, maxHeight)
        val cell = (side - gap * 2) / 3
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            for (row in 0 until 3) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (col in 0 until 3) {
                        val indexInPage = row * 3 + col
                        val track = page.getOrNull(indexInPage)
                        if (track != null) {
                            // Each tile sways on its own part of the shared phase, so they move out of step.
                            val tilePhase = (phase + indexInPage.toFloat() / COLLAGE_PAGE_SIZE) % 1f
                            val wave = if (settings.motion == CollageMotion.Still) {
                                0f
                            } else {
                                sin(2.0 * PI * tilePhase).toFloat()
                            }
                            CollageTile(
                                track = track,
                                shape = shapeFor(settings.shape),
                                onClick = { onPlay(track) },
                                modifier = Modifier
                                    .size(cell)
                                    .graphicsLayer {
                                        scaleX = 1f + wave * settings.motion.scaleAmount
                                        scaleY = scaleX
                                        rotationZ = wave * settings.motion.rotationDegrees
                                    },
                            )
                        } else {
                            Spacer(Modifier.size(cell))
                        }
                    }
                }
            }
        }
    }
}

/** One album-art tile in the chosen shape. Tapping it plays its song (when [onClick] is set). */
@Composable
private fun CollageTile(
    track: Track,
    shape: Shape,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        AlbumArt(track = track, modifier = Modifier.fillMaxSize(), corner = 0.dp)
    }
}

/**
 * A small 2 x 2 preview of the collage for the Your Mix card on Home: the
 * first four songs of [tracks] in the chosen shape and spacing.
 */
@Composable
fun CollageMiniGrid(
    tracks: List<Track>,
    settings: CollageSettings,
    modifier: Modifier = Modifier,
    size: Dp = 92.dp,
) {
    val gap = (settings.spacing.gapDp / 2).coerceAtLeast(2).dp
    val cell = (size - gap) / 2
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        for (row in 0 until 2) {
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                for (col in 0 until 2) {
                    val track = tracks.getOrNull(row * 2 + col)
                    if (track != null) {
                        CollageTile(
                            track = track,
                            shape = shapeFor(settings.shape),
                            modifier = Modifier.size(cell),
                        )
                    } else {
                        Spacer(Modifier.size(cell))
                    }
                }
            }
        }
    }
}

// --- Tile shapes -------------------------------------------------------------

/** The Compose shape of each [CollageShape]. */
private fun shapeFor(shape: CollageShape): Shape = when (shape) {
    CollageShape.Circle -> CircleShape
    CollageShape.RoundedSquare -> RoundedCornerShape(percent = 22)
    CollageShape.SoftSquare -> RoundedCornerShape(percent = 12)
    CollageShape.Squircle -> RoundedCornerShape(percent = 36)
    CollageShape.Pill -> RoundedCornerShape(percent = 50)
    CollageShape.Arch -> RoundedCornerShape(topStartPercent = 50, topEndPercent = 50, bottomEndPercent = 8, bottomStartPercent = 8)
    CollageShape.Leaf -> RoundedCornerShape(topStartPercent = 50, topEndPercent = 8, bottomEndPercent = 50, bottomStartPercent = 8)
    CollageShape.Diamond -> GenericShape { size, _ ->
        moveTo(size.width / 2f, 0f)
        lineTo(size.width, size.height / 2f)
        lineTo(size.width / 2f, size.height)
        lineTo(0f, size.height / 2f)
        close()
    }

    CollageShape.Hexagon -> GenericShape { size, _ ->
        val w = size.width
        val h = size.height
        moveTo(w * 0.25f, 0f)
        lineTo(w * 0.75f, 0f)
        lineTo(w, h * 0.5f)
        lineTo(w * 0.75f, h)
        lineTo(w * 0.25f, h)
        lineTo(0f, h * 0.5f)
        close()
    }

    CollageShape.Star -> GenericShape { size, _ -> starPath(size.width, size.height) }
    CollageShape.Blob -> GenericShape { size, _ -> blobPath(size.width, size.height) }
    CollageShape.Flower -> GenericShape { size, _ -> flowerPath(size.width, size.height) }
}

/** A five-point star that fills the tile. */
private fun Path.starPath(width: Float, height: Float) {
    val cx = width / 2f
    val cy = height / 2f
    val outer = min(width, height) / 2f * 0.98f
    val inner = outer * 0.46f
    val points = 5
    for (i in 0 until points * 2) {
        val radius = if (i % 2 == 0) outer else inner
        val angle = -PI / 2.0 + i * PI / points
        val x = cx + (radius * cos(angle)).toFloat()
        val y = cy + (radius * sin(angle)).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** A soft organic blob: a closed smooth curve through eight points at slightly different radii. */
private fun Path.blobPath(width: Float, height: Float) {
    val cx = width / 2f
    val cy = height / 2f
    val factors = floatArrayOf(0.98f, 0.86f, 0.96f, 0.84f, 1.0f, 0.88f, 0.95f, 0.86f)
    val n = factors.size
    val px = FloatArray(n)
    val py = FloatArray(n)
    for (i in 0 until n) {
        val angle = -PI / 2.0 + i * 2.0 * PI / n
        val radius = min(width, height) / 2f * factors[i]
        px[i] = cx + (radius * cos(angle)).toFloat()
        py[i] = cy + (radius * sin(angle)).toFloat()
    }
    moveTo(px[0], py[0])
    for (i in 0 until n) {
        val i0 = (i - 1 + n) % n
        val i1 = i
        val i2 = (i + 1) % n
        val i3 = (i + 2) % n
        val c1x = px[i1] + (px[i2] - px[i0]) / 6f
        val c1y = py[i1] + (py[i2] - py[i0]) / 6f
        val c2x = px[i2] - (px[i3] - px[i1]) / 6f
        val c2y = py[i2] - (py[i3] - py[i1]) / 6f
        cubicTo(c1x, c1y, c2x, c2y, px[i2], py[i2])
    }
    close()
}

/** A six-petal flower made of overlapping circles. */
private fun Path.flowerPath(width: Float, height: Float) {
    val cx = width / 2f
    val cy = height / 2f
    val radius = min(width, height) / 2f
    val petal = radius * 0.46f
    val distance = radius * 0.5f
    for (k in 0 until 6) {
        val angle = -PI / 2.0 + k * PI / 3.0
        val px = cx + (distance * cos(angle)).toFloat() - petal
        val py = cy + (distance * sin(angle)).toFloat() - petal
        addOval(Rect(px, py, px + petal * 2f, py + petal * 2f))
    }
    addOval(Rect(cx - petal, cy - petal, cx + petal, cy + petal))
}
