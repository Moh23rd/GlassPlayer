package app.phonokeep.player.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phonokeep.player.artwork.ArtworkLoader
import app.phonokeep.player.data.Track
import app.phonokeep.player.library.formatTime
import app.phonokeep.player.player.PlayerController
import app.phonokeep.player.player.SongSlidePart
import app.phonokeep.player.player.miniPlayerLiftCommits
import app.phonokeep.player.ui.glass.FrostedTabBar
import app.phonokeep.player.ui.glass.GlassTabItem
import app.phonokeep.player.ui.glass.LocalGlassBackdrop
import app.phonokeep.player.ui.glass.LocalGlassPalette
import app.phonokeep.player.ui.glass.frostedShadow
import app.phonokeep.player.ui.glass.frostedSurface
import app.phonokeep.player.ui.glass.grainAlphaFor
import app.phonokeep.player.ui.glass.grainOverlay
import app.phonokeep.player.ui.glass.rememberGrain
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType
import app.phonokeep.player.ui.theme.sized
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The three bottom tabs. */
enum class CodaTab(val label: String, val icon: ImageVector) {
    Home("Home", CodaIcons.Home),
    Explore("Explore", CodaIcons.Explore),
    Library("Library", CodaIcons.Library),
}

/** "artist - album" line under a song title. */
fun trackSubtitle(track: Track): String {
    val artist = track.artist.trim()
    val album = track.album.trim()
    return when {
        artist.isNotEmpty() && album.isNotEmpty() -> "$artist - $album"
        artist.isNotEmpty() -> artist
        else -> album
    }
}

/** Bottom space a scrolling page needs to clear the floating mini player and tab bar. */
@Composable
fun chromeClearance(hasMiniPlayer: Boolean): Dp = (if (hasMiniPlayer) 160.dp else 100.dp) + navigationBarHeight()

/**
 * One song row: optional rank number or cover, title, "artist - album" line,
 * the ellipsis button and the duration. The ellipsis and a press and hold on the
 * row both open the song's options menu. Used by the home lists, collection
 * pages and search results.
 *
 * In selection mode ([selecting]) the row becomes a checkbox: a round check takes
 * the place of the rank number, a tap calls [onClick] to pick or unpick the song,
 * and the ellipsis is hidden. Screen readers hear "checked" or "not checked" from
 * the checkbox role, so no extra label is needed.
 */
@Composable
fun TrackRow(
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int? = null,
    showArtwork: Boolean = true,
    dense: Boolean = false,
    subtitle: String? = null,
    isActive: Boolean = false,
    onMore: (() -> Unit)? = null,
    selecting: Boolean = false,
    selected: Boolean = false,
) {
    val colors = CodaTheme.colors
    val rowHeight = if (dense) 56.dp else 64.dp
    val artSize = if (dense) 44.dp else 48.dp
    val art = if (showArtwork) rememberTrackArt(track, 160) else null
    val rowInput = if (selecting) {
        Modifier.toggleable(value = selected, role = Role.Checkbox, onValueChange = { onClick() })
    } else {
        Modifier.tap(onClick, onLongClick = onMore)
    }
    Row(
        modifier = modifier.fillMaxWidth().height(rowHeight).then(rowInput).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (selecting) {
            SelectionCheck(selected)
        } else if (index != null) {
            CodaText(
                text = "${index + 1}",
                modifier = Modifier.width(24.dp),
                style = CodaType.Body,
                color = if (isActive) colors.accent else colors.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
        if (showArtwork) {
            ArtworkImage(
                art = art,
                modifier = Modifier.size(artSize),
                corner = 8.dp,
                seed = track.album.ifBlank { track.title },
                glyph = CodaIcons.MusicNote,
                glyphSize = 18.dp,
            )
        }
        Column(Modifier.weight(1f)) {
            val titleColor = if (isActive || (selecting && selected)) colors.accent else colors.text
            CodaText(track.title, style = CodaType.TrackTitle, color = titleColor, maxLines = 1)
            val sub = subtitle ?: trackSubtitle(track)
            if (sub.isNotEmpty()) CodaText(sub, style = CodaType.Secondary, color = colors.textSecondary, maxLines = 1)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            if (onMore != null && !selecting) {
                Box(Modifier.size(30.dp).clip(CircleShape).tap(onMore), contentAlignment = Alignment.Center) {
                    CodaIcon(CodaIcons.More, colors.textSecondary, size = 18.dp, contentDescription = "More options")
                }
            }
            CodaText(formatTime(track.durationMs), style = CodaType.Secondary, color = colors.textSecondary, maxLines = 1)
        }
    }
}

/**
 * Floating mini player: the same frosted, grained pill as the tab bar, with
 * the cover, title and the two controls (play/pause and next). Tap to open
 * Now Playing. Swipe left for the next song or right for the previous one: the
 * cover and title follow the finger inside the pill and the song on that side
 * slides in beside them, while the glass and the two controls stay in place.
 * A short pull springs back; a longer one, or a quick flick, carries the next
 * song into the pill. A song that changes from anywhere else slides in from
 * the side it came from. Swipe up to open the player: the player sheet follows the
 * finger one-to-one on [morph] from the start of the drag, and glides back down if
 * let go too soon.
 */
@Composable
fun MiniPlayer(player: PlayerController, track: Track, onOpen: () -> Unit, morph: PlayerMorph, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    val palette = LocalGlassPalette.current
    val backdrop = LocalGlassBackdrop.current
    val grain = rememberGrain()
    val grainAlpha = grainAlphaFor(palette)
    // The cover and text slide together inside the pill; the glass and the two
    // controls stay in place.
    val swipe = rememberSongSwipe(player, track.id, SongSlidePart.Pill)
    // Warm the cover of this song and of the songs on either side, so a swipe or a skip
    // shows the real cover at once instead of a placeholder.
    val context = LocalContext.current
    val nextTrack = swipe.next
    val prevTrack = swipe.prev
    LaunchedEffect(track.id, nextTrack?.id, prevTrack?.id, nextTrack?.fileModifiedSec, prevTrack?.fileModifiedSec) {
        withContext(Dispatchers.IO) {
            listOfNotNull(track, nextTrack, prevTrack).forEach { other -> ArtworkLoader.preloadBitmap(context, other, 128) }
        }
    }
    // Same height as the tab bar, with the cover inset equally from the top and bottom
    // and clear of the pill's curve: a 46 dp cover in a 62 dp pill, 8 dp from each edge.
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(62.dp)
            // Where the pill rests, so the player sheet can grow out of this exact card.
            .onGloballyPositioned { coords ->
                if (morph.progress <= 0.001f && !morph.dragging) morph.miniBounds = coords.boundsInRoot()
            }
            .graphicsLayer { alpha = if (morph.progress > 0.004f || morph.dragging) 0f else 1f }
            .frostedShadow(shape)
            .frostedSurface(backdrop, shape, palette)
            .songSwipe(swipe, player)
            .miniPlayerExpand(morph, onOpen)
            .tap(onOpen, onClickLabel = "Open player"),
    ) {
        // Fine grain over the glass, under the cover, text and controls.
        Box(Modifier.matchParentSize().grainOverlay(grain, grainAlpha))
        Row(
            modifier = Modifier.fillMaxSize().padding(start = 8.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Cover and text slide together inside this window; the pill and the
            // two controls never move.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clipToBounds()
                    .onSizeChanged { swipe.windowPx = it.width.coerceAtLeast(1) },
            ) {
                MiniPlayerSlide(track, offsetX = { swipe.offset }, onCoverBounds = { rect ->
                    if (morph.progress <= 0.001f && !morph.dragging) morph.miniCoverBounds = rect
                })
                swipe.next?.let { MiniPlayerSlide(it, offsetX = { swipe.offset + swipe.windowPx }, hidden = true) }
                swipe.prev?.let { MiniPlayerSlide(it, offsetX = { swipe.offset - swipe.windowPx }, hidden = true) }
            }
            MiniPlayerPlay(player)
            MiniPlayerButton(CodaIcons.Next, contentDescription = "Next song", onClick = { player.next() })
        }
    }
}

/** One song's cover and text in the sliding window of the mini player. */
@Composable
private fun MiniPlayerSlide(track: Track, offsetX: () -> Float, hidden: Boolean = false, onCoverBounds: ((Rect) -> Unit)? = null) {
    val colors = CodaTheme.colors
    val art = rememberTrackArt(track, 128)
    Row(
        modifier = Modifier.fillMaxSize().songSlide(offsetX, hidden),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ArtworkImage(
            art,
            Modifier.size(46.dp).then(if (onCoverBounds != null) Modifier.onGloballyPositioned { onCoverBounds(it.boundsInRoot()) } else Modifier),
            corner = 14.dp,
            seed = track.album.ifBlank { track.title },
            glyph = CodaIcons.MusicNote,
            glyphSize = 19.dp,
        )
        // On the light glass the normal secondary grey is too faint to read, so the artist
        // line uses the inactive-tab grey: the app's secondary colour on floating glass in light mode.
        val artistColor = if (colors.dark) colors.textSecondary else colors.floatingInactive
        Column(Modifier.weight(1f)) {
            MarqueeText(track.title, modifier = Modifier.fillMaxWidth(), style = CodaType.CardTitle.sized(15f), color = colors.text, fadeEdge = 10.dp, gap = 36.dp)
            MarqueeText(track.artist.ifBlank { "Unknown artist" }, modifier = Modifier.fillMaxWidth(), style = CodaType.Secondary, color = artistColor, fadeEdge = 10.dp, gap = 36.dp)
        }
    }
}

/** The play/pause control of the mini player; it stays still while the songs slide. */
@Composable
private fun MiniPlayerPlay(player: PlayerController) {
    val colors = CodaTheme.colors
    Box(Modifier.size(34.dp).clip(CircleShape).tap({ player.togglePlayPause() }, pressedScale = 0.84f), contentAlignment = Alignment.Center) {
        AnimatedContent(
            targetState = player.isPlaying,
            transitionSpec = {
                (fadeIn(tween(CodaMotion.QUICK, easing = CodaMotion.Ease)) + scaleIn(tween(CodaMotion.NORMAL, easing = CodaMotion.Ease), initialScale = 0.55f)) togetherWith
                    (fadeOut(tween(100, easing = CodaMotion.Leave)) + scaleOut(tween(CodaMotion.QUICK, easing = CodaMotion.Leave), targetScale = 0.55f))
            },
            label = "miniPlay",
        ) { playing ->
            CodaIcon(
                if (playing) CodaFilledIcons.Pause else CodaFilledIcons.Play,
                colors.text,
                size = 24.dp,
                contentDescription = if (playing) "Pause" else "Play",
            )
        }
    }
}

@Composable
private fun MiniPlayerButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    Box(Modifier.size(34.dp).clip(CircleShape).tap(onClick, pressedScale = 0.8f), contentAlignment = Alignment.Center) {
        CodaIcon(icon, CodaTheme.colors.text, size = 19.dp, contentDescription = contentDescription)
    }
}

/**
 * Swipe up on the pill to open the player. The player sheet follows the finger
 * one-to-one on [morph] from the first move, so the drag feels attached to the
 * finger; let go early and the sheet glides back down to the pill, drag past the
 * mark or flick up and it carries on to the top with the finger's speed. A
 * horizontal swipe still changes the song: the first direction the finger takes
 * owns the gesture.
 */
@Composable
private fun Modifier.miniPlayerExpand(morph: PlayerMorph, onOpen: () -> Unit): Modifier {
    val density = LocalDensity.current
    val view = LocalView.current
    val currentOnOpen by rememberUpdatedState(onOpen)
    return pointerInput(morph, density) {
        val tracker = VelocityTracker()
        val liftAt = with(density) { 48.dp.toPx() }
        val flingAt = with(density) { 700.dp.toPx() }
        detectVerticalDragGestures(
            onDragStart = {
                tracker.resetTracking()
                morph.beginDrag()
            },
            onVerticalDrag = { change, dragAmount ->
                // Only an upward drag lifts the sheet; a downward pull leaves the pill at rest.
                if (dragAmount < 0f || morph.progress > 0f) {
                    change.consume()
                    tracker.addPosition(change.uptimeMillis, change.position)
                    morph.dragByPx(-dragAmount)
                }
            },
            onDragEnd = {
                if (morph.dragging) {
                    val velocityY = tracker.calculateVelocity().y
                    val travel = morph.travelPx.coerceAtLeast(1f)
                    val lift = morph.progress * travel
                    if (lift > 0f && miniPlayerLiftCommits(lift, velocityY, liftAt, flingAt)) {
                        CodaHaptics.gesture(view)
                        // The sheet keeps the finger's speed as it carries on to the top.
                        morph.endDrag(progressVelocity = -velocityY / travel)
                        currentOnOpen()
                    } else {
                        morph.endDrag(progressVelocity = -velocityY / travel)
                        morph.settle(open = false)
                    }
                }
            },
            onDragCancel = {
                if (morph.dragging) {
                    morph.endDrag()
                    morph.settle(open = false)
                }
            },
        )
    }
}

/**
 * Floating tab bar: a static frosted blur with fine grain. A tap switches
 * tabs; the accent pill slides to the chosen tab.
 */
@Composable
fun CodaTabBar(current: CodaTab, onSelect: (CodaTab) -> Unit, modifier: Modifier = Modifier) {
    val tabs = CodaTab.entries
    val view = LocalView.current
    FrostedTabBar(
        items = tabs.map { GlassTabItem(it.label, it.icon) },
        selectedIndex = tabs.indexOf(current).coerceAtLeast(0),
        onSelect = { index ->
            tabs.getOrNull(index)?.let { tab ->
                CodaHaptics.tick(view)
                onSelect(tab)
            }
        },
        modifier = modifier,
    )
}

/** Bottom chrome stack: mini player above the tab bar. */
@Composable
fun BottomChrome(
    player: PlayerController,
    currentTab: CodaTab,
    onSelectTab: (CodaTab) -> Unit,
    onOpenPlayer: () -> Unit,
    morph: PlayerMorph,
    modifier: Modifier = Modifier,
) {
    // On wide screens the floating chrome stays a comfortable width in the middle of the display.
    Column(
        modifier = modifier.widthIn(max = 560.dp).fillMaxWidth().navigationBarsPadding().cutoutSidePadding().padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // The mini player rises in on the first song; the old track rides down if the queue is cleared.
        // contentKey: a track change while it is shown updates the text with no new animation.
        AnimatedContent(
            targetState = player.currentTrack,
            contentKey = { it != null },
            transitionSpec = { CodaMotion.riseEnter(fraction = 2f) togetherWith CodaMotion.sinkExit(fraction = 2f) },
            label = "miniPlayer",
        ) { track ->
            if (track != null) MiniPlayer(player, track, onOpenPlayer, morph)
        }
        CodaTabBar(currentTab, onSelectTab, Modifier.padding(horizontal = 4.dp))
    }
}

/** Round back button used in pushed detail pages. */
@Composable
fun BackButton(onBack: () -> Unit, modifier: Modifier = Modifier, background: Color? = null, tint: Color = CodaTheme.colors.accent) {
    Box(
        modifier = modifier.size(38.dp).clip(CircleShape).then(if (background != null) Modifier.background(background) else Modifier).tap(onBack),
        contentAlignment = Alignment.Center,
    ) {
        CodaIcon(CodaIcons.ChevronLeft, tint, size = 26.dp, contentDescription = "Back")
    }
}

/** Large page title line (iOS large title) with an optional trailing button. */
@Composable
fun LargeTitle(title: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        CodaText(title, style = CodaType.PageTitle, modifier = Modifier.weight(1f), maxLines = 1)
        if (trailing != null) trailing()
    }
}
