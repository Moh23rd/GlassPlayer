package app.phonokeep.player.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phonokeep.player.Brand
import app.phonokeep.player.data.Track
import app.phonokeep.player.library.AlbumGroup
import app.phonokeep.player.library.ArtistGroup
import app.phonokeep.player.library.pullRefreshCommits
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType
import app.phonokeep.player.ui.theme.sized

/** Extra pull below the status bar that arms a refresh, and the farthest the page pulls down. */
private val PullRefreshArm = 48.dp
private val PullRefreshMax = 104.dp

/** How long the spinner stays up at least, so a quick local scan is still seen. */
private const val PULL_REFRESH_MIN_SHOW_MS = 450L

/**
 * A vertically scrolling page. It draws edge-to-edge and adds a progressive
 * blur under the status bar once the content scrolls up.
 *
 * @param edgeTint colour of the blur wash; pass [Color.Transparent] on pages
 * with a tinted backdrop so only the blur shows.
 * @param onRefresh when set, pulling the page down from the top refreshes it: the
 * page follows the finger, a spinner shows above it, and letting go past the mark
 * runs [onRefresh] while the spinner turns. A short pull springs back.
 */
@Composable
fun PageScroll(
    bottomPad: Dp,
    modifier: Modifier = Modifier,
    edgeTint: Color = CodaTheme.colors.background,
    onRefresh: (suspend () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    val top = statusBarHeight()
    val density = LocalDensity.current
    val view = LocalView.current
    val pull = rememberDragMotion()
    val scope = rememberCoroutineScope()
    // True while a pull refresh runs: the page rests open and the spinner turns.
    var refreshing by remember { mutableStateOf(false) }
    val currentOnRefresh by rememberUpdatedState(onRefresh)
    val enabled = onRefresh != null
    // How far the page must be pulled down to refresh: past the status bar plus a short travel.
    val armPx = with(density) { (top + PullRefreshArm).toPx() }
    val maxPx = with(density) { (top + PullRefreshMax).toPx() }
    val settle = remember {
        spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.5f)
    }
    // At the top, a downward drag that the page cannot scroll pulls the page open instead;
    // dragging up shortens an open pull before the page scrolls.
    val pullConnection = remember(pull, armPx, maxPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y < 0f && !refreshing && pull.value > 0f) {
                    val before = pull.value
                    pull.dragBy(available.y, 0f..maxPx)
                    return Offset(0f, pull.value - before)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f && !refreshing) {
                    val before = pull.value
                    pull.dragBy(available.y, 0f..maxPx)
                    return Offset(0f, pull.value - before)
                }
                return Offset.Zero
            }
        }
    }
    // The finger lifted (or the gesture was taken away): the pull either runs the
    // refresh or springs back to rest.
    val release: () -> Unit = release@{
        val from = pull.value
        if (from <= 0f || refreshing) return@release
        if (enabled && pullRefreshCommits(from, armPx)) {
            CodaHaptics.gesture(view)
            refreshing = true
            pull.launch { animateTo(armPx, tween(CodaMotion.NORMAL, easing = CodaMotion.Ease)) }
            scope.launch {
                // Hold the spinner a moment at least, so a quick refresh is still seen.
                val minShow = launch { delay(PULL_REFRESH_MIN_SHOW_MS) }
                currentOnRefresh?.invoke()
                minShow.join()
                refreshing = false
                pull.launch { animateTo(0f, settle) }
            }
        } else {
            pull.launch { animateTo(0f, settle) }
        }
    }
    ScrollEdgeBlur(
        visible = scroll.value > 0,
        bandHeight = top + 22.dp,
        modifier = modifier,
        tint = edgeTint,
    ) {
        // On tablets and wide screens the page keeps a comfortable reading width in the middle.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (enabled) {
                        Modifier.pointerInput(enabled, armPx) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                var pressed = true
                                while (pressed) {
                                    pressed = awaitPointerEvent().changes.any { it.pressed }
                                }
                                release()
                            }
                        }
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.TopCenter,
        ) {
            if (enabled) {
                // The spinner sits in the gap the open page leaves below the status bar; the
                // page, drawn after it, covers it until the pull uncovers it.
                PullRefreshIndicator(
                    pullPx = { pull.value },
                    armPx = armPx,
                    refreshing = { refreshing },
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = top + 9.dp),
                )
            }
            Column(
                Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .offset { IntOffset(0, pull.value.roundToInt()) }
                    .then(if (enabled) Modifier.nestedScroll(pullConnection) else Modifier)
                    .verticalScroll(scroll),
            ) {
                Spacer(Modifier.height(top))
                content()
                Spacer(Modifier.height(bottomPad))
            }
        }
    }
}

/**
 * Spinner of the pull-to-refresh gesture. While the page is pulled it turns and fills
 * with the pull; while a refresh runs it turns on its own.
 */
@Composable
private fun PullRefreshIndicator(pullPx: () -> Float, armPx: Float, refreshing: () -> Boolean, modifier: Modifier = Modifier) {
    val colors = CodaTheme.colors
    val spin = if (refreshing()) {
        val transition = rememberInfiniteTransition(label = "pullRefresh")
        val angle by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
            label = "pullRefreshSpin",
        )
        angle
    } else {
        0f
    }
    Canvas(
        modifier = modifier.size(30.dp).graphicsLayer {
            val progress = if (refreshing()) 1f else (pullPx() / armPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
            alpha = progress
            scaleX = 0.6f + 0.4f * progress
            scaleY = scaleX
        },
    ) {
        val progress = if (refreshing()) 1f else (pullPx() / armPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val stroke = 2.5.dp.toPx()
        val topLeft = Offset(stroke / 2f, stroke / 2f)
        val arc = Size(size.width - stroke, size.height - stroke)
        val style = Stroke(width = stroke, cap = StrokeCap.Round)
        drawArc(colors.textTertiary.copy(alpha = 0.28f), 0f, 360f, useCenter = false, topLeft = topLeft, size = arc, style = style)
        val sweep = if (refreshing()) 270f else 40f + 260f * progress
        val start = if (refreshing()) spin else -90f + 180f * progress
        drawArc(colors.accent, start, sweep, useCenter = false, topLeft = topLeft, size = arc, style = style)
    }
}

/** Round-square cover card used in horizontal shelves (albums, playlists, artists). */
@Composable
fun ShelfCard(
    title: String,
    subtitle: String,
    art: ImageBitmap?,
    seed: String,
    glyph: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 150.dp,
    corner: Dp = 18.dp,
) {
    val colors = CodaTheme.colors
    Column(modifier.width(width).tap(onClick)) {
        Box(Modifier.width(width).aspectRatio(1f)) {
            ArtworkImage(art, Modifier.fillMaxSize(), corner = corner, seed = seed, glyph = glyph, glyphSize = 42.dp)
        }
        Spacer(Modifier.height(8.dp))
        CodaText(title, style = CodaType.CardTitle.sized(16f), maxLines = 1)
        // The second line always takes its space, so every card of a row is the same height
        // even when an album has no artist name: the row height then never changes while it
        // scrolls, and the shelves below stay still.
        Spacer(Modifier.height(2.dp))
        CodaText(subtitle.ifEmpty { " " }, style = CodaType.Secondary.sized(13f), color = colors.textSecondary, maxLines = 1)
    }
}

/** Album cover card with its own cover art. */
@Composable
fun AlbumShelfCard(album: AlbumGroup, onClick: () -> Unit, modifier: Modifier = Modifier, width: Dp = 150.dp, corner: Dp = 18.dp) {
    val art = rememberTrackArt(album.cover, 320)
    ShelfCard(album.title, album.artist, art, album.title, CodaIcons.Album, onClick, modifier, width, corner)
}

/** Width of one artist cell in an artist shelf. */
val ArtistCellWidth = 98.dp

/** Diameter of the round artist portrait at the top of a cell. */
private val ArtistBubbleSize = 84.dp

/**
 * Round artist portrait with the name below. Every cell has the same fixed size (the name
 * line keeps its own room at every font size), so an artist shelf is always the same
 * height, whichever artists are on screen, and the page below never jumps while it scrolls.
 */
@Composable
fun ArtistBubble(name: String, track: Track?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val art = rememberArtistArt(name, track, 256)
    val density = LocalDensity.current
    val nameStyle = CodaType.Secondary.sized(13f)
    // Text room for one line plus a little air, so taller fallback fonts still fit.
    val nameRoom = with(density) { nameStyle.lineHeight.toDp() } + 4.dp
    Column(
        modifier = modifier.width(ArtistCellWidth).height(ArtistBubbleSize + 6.dp + nameRoom).tap(onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(ArtistBubbleSize).clip(CircleShape)) {
            ArtworkImage(art, Modifier.fillMaxSize(), shape = CircleShape, seed = name, glyph = CodaIcons.User, glyphSize = 30.dp)
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(nameRoom), contentAlignment = Alignment.Center) {
            CodaText(name, style = nameStyle, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** A playlist-style cover card: blurred cover, icon overlay and count badge (like Coda's collections). */
@Composable
fun PlaylistCover(
    art: ImageBitmap?,
    seed: String,
    glyph: ImageVector?,
    badge: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentCover: Boolean = false,
    title: String? = null,
    subtitle: String? = null,
) {
    val colors = CodaTheme.colors
    // Only the cover is clipped: clipping the whole column would round the
    // corners of the text lines under it and cut the first letters.
    Column(modifier.tap(onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            if (accentCover) {
                Box(
                    Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)).background(
                        Brush.linearGradient(listOf(colors.accent, colors.accentDeep)),
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (glyph != null) CodaIcon(glyph, Color.White, size = 54.dp)
                }
            } else {
                ArtworkImage(art, Modifier.fillMaxSize(), corner = 20.dp, seed = seed, glyph = glyph, glyphSize = 46.dp)
            }
            if (badge != null) {
                Row(
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.40f)).padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CodaIcon(CodaIcons.Play, Color.White, size = 11.dp)
                    CodaText(badge, style = CodaType.Badge, color = Color.White, maxLines = 1)
                }
            }
        }
        if (title != null) {
            Spacer(Modifier.height(8.dp))
            CodaText(title, style = CodaType.CardTitle, maxLines = 1, modifier = Modifier.padding(horizontal = 2.dp))
            if (!subtitle.isNullOrEmpty()) {
                Spacer(Modifier.height(2.dp))
                CodaText(subtitle, style = CodaType.Secondary.sized(13f), color = colors.textSecondary, maxLines = 1, modifier = Modifier.padding(horizontal = 2.dp))
            }
        }
    }
}

/**
 * Round avatar: the listener's profile photo when one is set, else the default
 * character profile (a neutral person silhouette on a plain surface circle).
 * The silhouette fills the circle and is clipped by it, so it reads as a profile
 * picture at every size from the 24 dp playlist line up to the 96 dp profile sheet.
 */
@Composable
fun ProfileAvatar(size: Dp = 56.dp, modifier: Modifier = Modifier) {
    val colors = CodaTheme.colors
    val photo = rememberProfilePhoto(256)
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(colors.surfaceStrong),
        contentAlignment = Alignment.Center,
    ) {
        if (photo != null) {
            Image(
                bitmap = photo,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            CodaIcon(CodaIcons.UserFill, colors.textSecondary, size = size)
        }
    }
}

/** Library loading, permission and empty states. */
@Composable
fun LibraryEmptyState(controller: CodaController, modifier: Modifier = Modifier) {
    val colors = CodaTheme.colors
    when {
        !controller.hasPermission -> EmptyState(
            icon = CodaIcons.Waveform,
            title = "Your music, offline",
            subtitle = "Allow access to audio files so ${Brand.NAME} can build your library on this phone.",
            modifier = modifier,
            action = { PlayPill("Allow access", onClick = { controller.requestPermission() }) },
        )
        controller.loading -> EmptyState(
            icon = CodaIcons.Waveform,
            title = "Reading your library…",
            subtitle = "Looking for audio files on this phone.",
            modifier = modifier,
        )
        else -> EmptyState(
            icon = CodaIcons.MusicNote,
            title = "No music yet",
            subtitle = "Add audio files to your phone. New songs show up here on their own.",
            modifier = modifier,
            action = { PillButton("Refresh library", onClick = { controller.requestLibrary() }, icon = CodaIcons.History) },
        )
    }
    if (controller.denied && !controller.hasPermission) {
        CodaText(
            "You can turn on music access in Android Settings › Apps › ${Brand.NAME} › Permissions.",
            style = CodaType.Caption,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 36.dp),
        )
    }
}

/** Round-robin merge of several song lists, without duplicates. */
fun interleave(groups: List<List<Track>>, limit: Int, excluding: Set<Long> = emptySet()): List<Track> {
    if (limit <= 0) return emptyList()
    val seen = excluding.toMutableSet()
    val result = ArrayList<Track>()
    val longest = groups.maxOfOrNull { it.size } ?: 0
    for (i in 0 until longest) {
        for (group in groups) {
            val track = group.getOrNull(i) ?: continue
            if (seen.add(track.id)) result.add(track)
            if (result.size >= limit) return result
        }
    }
    return result
}

/** "N songs" label. */
fun songsLabel(count: Int): String = if (count == 1) "1 song" else "$count songs"

/** "N albums" label. */
fun albumsLabel(count: Int): String = if (count == 1) "1 album" else "$count albums"
