package app.phonokeep.player.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phonokeep.player.artwork.ArtworkLoader
import app.phonokeep.player.data.Track
import app.phonokeep.player.library.formatTime
import app.phonokeep.player.player.PlayerController
import app.phonokeep.player.player.SongSlidePart
import app.phonokeep.player.player.miniPlayerLiftCommits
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
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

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

/** Window width from which the bottom chrome uses the wide layout: one pill holding the mini player and the tabs. */
private val WideChromeMinWidth = 600.dp

/** True when the bottom chrome is the single wide pill instead of the phone's stacked mini player and tab bar. */
@Composable
private fun isWideChrome(): Boolean {
    val windowWidth = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    return windowWidth >= WideChromeMinWidth
}

/**
 * Bottom space a scrolling page needs to clear the bottom chrome. A phone stacks the 64 dp
 * mini player above the 64 dp tab bar, so a song needs more room there. The wide layout keeps
 * both in one 64 dp bar, so it needs the same room whether a song is loaded or not.
 */
@Composable
fun chromeClearance(hasMiniPlayer: Boolean): Dp {
    val chrome = if (!isWideChrome() && hasMiniPlayer) 148.dp else 80.dp
    return chrome + navigationBarHeight()
}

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
 *
 * In the wide layout the pill is the left part of the merged bar ([merged]): the bar draws
 * the glass, its shadow and its grain, and this composable draws only the row inside it.
 */
@Composable
fun MiniPlayer(
    player: PlayerController,
    track: Track,
    onOpen: () -> Unit,
    morph: PlayerMorph,
    modifier: Modifier = Modifier,
    merged: Boolean = false,
) {
    val shape = RoundedCornerShape(50)
    val palette = LocalGlassPalette.current
    val backdrop = LocalGlassBackdrop.current
    val grain = rememberGrain()
    val grainAlpha = grainAlphaFor(palette)
    val glass = if (merged) {
        Modifier
    } else {
        Modifier.frostedShadow(shape).frostedSurface(backdrop, shape, palette, CodaTheme.colors.accent)
    }
    // The cover and text slide together inside the pill; the glass and the two
    // controls stay in place. While the player covers the pill, a song change waits
    // and the pill slides it in once the player closes.
    val covered by remember { derivedStateOf { morph.progress > 0f || morph.dragging } }
    val swipe = rememberSongSwipe(player, track.id, SongSlidePart.Pill, hold = covered)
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
    // and clear of the pill's curve: a 46 dp cover in a 64 dp pill, 9 dp from each edge.
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(NavBarHeight)
            // Where the pill rests, so the player sheet can grow out of this exact card.
            .onGloballyPositioned { coords ->
                if (morph.progress <= 0.001f && !morph.dragging) morph.miniBounds = coords.boundsInRoot()
            }
            .graphicsLayer { alpha = if (morph.progress > 0.004f || morph.dragging) 0f else 1f }
            .then(glass)
            .songSwipe(swipe, player)
            .miniPlayerExpand(morph, onOpen)
            .tap(onOpen, onClickLabel = "Open player"),
    ) {
        // Fine grain over the glass, under the cover, text and controls. A merged pill shares the grain of the bar it sits in.
        if (!merged) Box(Modifier.matchParentSize().grainOverlay(grain, grainAlpha))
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

/** Height of the floating navigation bar and the mini player pill it matches. */
internal val NavBarHeight = 64.dp

/** The lit pill sits this far in from the bar's top, bottom and both ends. */
private val NavHighlightInset = 8.dp

/** Room between the lit pill and where its neighbour's would be. */
private val NavHighlightGap = 4.dp

/** Half the gap is the row's padding and half is inside each slot, so the pill sits as far from the ends as from the top and bottom. */
private val NavRowPadding = NavHighlightInset - NavHighlightGap / 2

/** Mochy's motion for the tab bar: the lit pill, its lift under a finger and the press bounce. */
internal object NavMotion {
    /** Front edge of the lit pill on its way to a tab: quick, with a touch of overshoot. */
    val Lead = spring<Float>(dampingRatio = 0.93f, stiffness = 560f)

    /** Back edge: softer, so the pill stretches toward the new tab and gathers into it instead of sliding over as a block. */
    val Trail = spring<Float>(dampingRatio = 0.95f, stiffness = 270f)

    /** Rising under a finger overshoots a touch, like a drop being picked up. */
    val Rise = spring<Float>(dampingRatio = 0.74f, stiffness = 420f)

    /** Settling back down is softer. */
    val Settle = spring<Float>(dampingRatio = 0.88f, stiffness = 260f)

    /** The squish of a tab under a finger, and the springy release. */
    val Press = spring<Float>(dampingRatio = 1f, stiffness = 1600f)
    val Release = spring<Float>(dampingRatio = 0.38f, stiffness = 520f)

    /** How small a pressed tab gets. */
    const val PRESS_SCALE = 0.85f

    /** Fade of the icon and label between lit and unlit. */
    const val LIT_FADE_MS = 200

    /** After a plain tap that changes nothing, the pill goes back to the lit tab after this long. */
    const val TAP_SETTLE_MS = 450L

    /** Lifted, the pill grows this much past its slot and brightens by this share. */
    val LIFT_GROW = 3.dp
    const val LIFT_BRIGHTEN = 0.7f
}

/** Where the lit pill is, in tabs: its back and front edges, and how lifted it is by a finger. */
@Stable
private class NavPillState(initial: Int) {
    val start = Animatable(initial.coerceAtLeast(0).toFloat())
    val end = Animatable(initial.coerceAtLeast(0).toFloat())
    val lift = Animatable(0f)

    /** Moves to tab [target]: the edge toward the new tab springs ahead, the other follows. */
    suspend fun moveTo(target: Float) = coroutineScope {
        val movingRight = target > (start.value + end.value) / 2f
        launch { start.animateTo(target, if (movingRight) NavMotion.Trail else NavMotion.Lead) }
        end.animateTo(target, if (movingRight) NavMotion.Lead else NavMotion.Trail)
    }
}

/**
 * Floating navigation bar, in the style of Mochy: one stadium of frosted glass, 64 dp tall,
 * with a lit pill in the app's accent colour behind the chosen tab. A tap switches tabs.
 * Pressing lifts the pill under the finger and a sideways drag carries it across the bar,
 * ticking on each tab it passes and lighting the tab it is let go on.
 */
@Composable
fun CodaTabBar(current: CodaTab, onSelect: (CodaTab) -> Unit, modifier: Modifier = Modifier) {
    val tabs = CodaTab.entries
    val colors = CodaTheme.colors
    val palette = LocalGlassPalette.current
    val backdrop = LocalGlassBackdrop.current
    val shape = RoundedCornerShape(50)
    val grain = rememberGrain()
    val grainAlpha = grainAlphaFor(palette)
    val chosen = tabs.indexOf(current).coerceAtLeast(0)
    val pill = remember { NavPillState(chosen) }
    LaunchedEffect(chosen) { pill.moveTo(chosen.toFloat()) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(NavBarHeight)
            .frostedShadow(shape)
            .frostedSurface(backdrop, shape, palette, colors.accent),
    ) {
        // Fine grain over the glass, under the lit pill and the icons.
        Box(Modifier.matchParentSize().grainOverlay(grain, grainAlpha))
        NavTabs(chosen = chosen, pill = pill, onSelect = onSelect, modifier = Modifier.matchParentSize())
    }
}

/**
 * The tabs of a navigation bar with the lit pill behind the chosen one: the pill's two edges
 * run on their own springs, so it stretches toward the new tab and gathers into it; under a
 * finger it lifts a little and brightens. Shared by the phone bar and the merged wide bar.
 */
@Composable
private fun NavTabs(chosen: Int, pill: NavPillState, onSelect: (CodaTab) -> Unit, modifier: Modifier = Modifier) {
    val tabs = CodaTab.entries
    val colors = CodaTheme.colors
    val view = LocalView.current
    Box(modifier.padding(horizontal = NavRowPadding)) {
        Box(Modifier.matchParentSize().drawBehind { drawNavPill(pill, tabs.size, colors.dark, colors.accent) })
        Row(
            modifier = Modifier
                .fillMaxSize()
                .navPillDrag(
                    pill = pill,
                    tabCount = tabs.size,
                    selectedIndex = chosen,
                    onPick = { index ->
                        val tab = tabs.getOrNull(index)
                        if (tab != null && index != chosen) {
                            CodaHaptics.gesture(view)
                            onSelect(tab)
                        }
                    },
                    onTick = { CodaHaptics.tick(view) },
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { index, tab ->
                NavTabItem(
                    tab = tab,
                    selected = index == chosen,
                    onClick = {
                        CodaHaptics.tick(view)
                        onSelect(tab)
                    },
                )
            }
        }
    }
}

/** One tab of the bar: a 24 dp icon with its 11 sp label, in a slot that lights up under the pill. */
@Composable
private fun RowScope.NavTabItem(tab: CodaTab, selected: Boolean, onClick: () -> Unit) {
    val colors = CodaTheme.colors
    val litTint = if (colors.dark) colors.accent else colors.accentDeep
    val source = remember { MutableInteractionSource() }
    val scale = rememberPressScale(source, NavMotion.PRESS_SCALE)
    val tint by animateColorAsState(
        targetValue = if (selected) litTint else colors.floatingInactive,
        animationSpec = tween(NavMotion.LIT_FADE_MS, easing = CodaMotion.Ease),
        label = "tabTint",
    )
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .selectable(
                selected = selected,
                interactionSource = source,
                indication = null,
                role = Role.Tab,
                onClick = { if (!selected) onClick() },
            )
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
    ) {
        CodaIcon(tab.icon, tint, size = 24.dp)
        CodaText(tab.label, style = CodaType.TabLabel, color = tint, maxLines = 1)
    }
}

/** Squishes a tab under a finger and springs it back with a little overshoot. */
@Composable
private fun rememberPressScale(source: MutableInteractionSource, pressedScale: Float): Animatable<Float, AnimationVector1D> {
    val scale = remember { Animatable(1f) }
    LaunchedEffect(source, pressedScale) {
        var pressed = 0
        source.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    pressed++
                    launch { scale.animateTo(pressedScale, NavMotion.Press) }
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    pressed = (pressed - 1).coerceAtLeast(0)
                    if (pressed == 0) {
                        launch {
                            // A quick tap lets go before the squish has shown, so dip first.
                            if (scale.value > pressedScale + 0.03f) scale.animateTo(pressedScale, tween(70))
                            scale.animateTo(1f, NavMotion.Release)
                        }
                    }
                }
            }
        }
    }
    return scale
}

/** Draws the lit pill behind the tabs, in the row's own pixels, in the app's accent colour. */
private fun DrawScope.drawNavPill(pill: NavPillState, tabCount: Int, dark: Boolean, accent: Color) {
    if (tabCount <= 0) return
    val slot = size.width / tabCount
    val halfGap = NavHighlightGap.toPx() / 2f
    val inset = NavHighlightInset.toPx()
    val left = pill.start.value * slot + halfGap
    val right = (pill.end.value + 1f) * slot - halfGap
    if (right - left <= 0f) return
    val lift = pill.lift.value.coerceIn(0f, 1f)
    // Lifted, the pill swells a little past its slot and brightens, as if it rose off the bar.
    val grow = lift * NavMotion.LIFT_GROW.toPx()
    val top = inset - grow
    val width = right - left + grow * 2f
    val height = size.height - inset * 2f + grow * 2f
    val corner = CornerRadius(height / 2f)
    val bright = 1f + NavMotion.LIFT_BRIGHTEN * lift
    if (dark) {
        // Dark glass: a soft pill of the accent, brightened as it lifts, under the bright accent tab.
        drawRoundRect(
            color = accent.copy(alpha = (0.26f * bright).coerceAtMost(0.55f)),
            topLeft = Offset(left - grow, top),
            size = Size(width, height),
            cornerRadius = corner,
        )
    } else {
        // Light glass: a pastel accent pill with a soft white rim, so the lit tab stands out on the milky glass.
        drawRoundRect(
            color = lerp(Color.White, accent, 0.24f).copy(alpha = (0.60f * bright).coerceAtMost(0.92f)),
            topLeft = Offset(left - grow, top),
            size = Size(width, height),
            cornerRadius = corner,
        )
        val stroke = 1.dp.toPx()
        drawRoundRect(
            color = Color.White.copy(alpha = (0.85f * bright).coerceAtMost(1f)),
            topLeft = Offset(left - grow + stroke / 2f, top + stroke / 2f),
            size = Size(width - stroke, height - stroke),
            cornerRadius = CornerRadius((height - stroke) / 2f),
            style = Stroke(stroke),
        )
    }
}

/**
 * Lifts the lit pill under a finger and lets it be dragged across the tabs. A sideways drag takes
 * over from the tabs once it passes the touch slop, so a plain tap stays the tab's own click;
 * the drag picks the tab it is let go on with [onPick].
 */
@Composable
private fun Modifier.navPillDrag(
    pill: NavPillState,
    tabCount: Int,
    selectedIndex: Int,
    onPick: (Int) -> Unit,
    onTick: () -> Unit,
): Modifier {
    val lit by rememberUpdatedState(selectedIndex)
    val pick by rememberUpdatedState(onPick)
    val tick by rememberUpdatedState(onTick)
    return pointerInput(pill, tabCount) {
        if (tabCount == 0) return@pointerInput
        coroutineScope {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val slot = size.width.toFloat() / tabCount
                fun tabAt(x: Float) = (x / slot - 0.5f).coerceIn(0f, tabCount - 1f)
                launch { pill.lift.animateTo(1f, NavMotion.Rise) }
                launch { pill.moveTo(tabAt(down.position.x)) }
                var dragging = false
                var travel = 0f
                var x = down.position.x
                var hovered = tabAt(x).roundToInt()
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    travel += change.positionChange().x
                    x = change.position.x
                    if (!dragging && abs(travel) > viewConfiguration.touchSlop) {
                        dragging = true
                        tick()
                    }
                    if (dragging) {
                        // Taking the moves here cancels the tab's own press, so a drag never also taps the tab it started on.
                        change.consume()
                        val pos = tabAt(x)
                        val over = pos.roundToInt()
                        if (over != hovered) {
                            hovered = over
                            tick()
                        }
                        launch { pill.moveTo(pos) }
                    }
                }
                launch { pill.lift.animateTo(0f, NavMotion.Settle) }
                val target = tabAt(x).roundToInt()
                launch { pill.moveTo(target.toFloat()) }
                if (dragging) {
                    pick(target)
                } else {
                    // A plain tap is the tab's own click; if nothing changed by now, the pill goes back to the lit tab.
                    launch {
                        delay(NavMotion.TAP_SETTLE_MS)
                        val current = lit
                        if (current >= 0 && current != target) pill.moveTo(current.toFloat())
                    }
                }
            }
        }
    }
}

/**
 * Bottom chrome. On a phone in portrait it is the mini player above the tab bar, both the same
 * width and 64 dp tall. On a wide window (a phone on its side or a tablet) the mini player and
 * the tabs share one pill of glass: with a song loaded the glass takes the mini player in on
 * its left and the tabs sit on its right, and with nothing playing it rests on the tabs alone.
 */
@Composable
fun BottomChrome(
    player: PlayerController,
    currentTab: CodaTab,
    onSelectTab: (CodaTab) -> Unit,
    onOpenPlayer: () -> Unit,
    morph: PlayerMorph,
    modifier: Modifier = Modifier,
) {
    if (isWideChrome()) {
        WideBottomChrome(player, currentTab, onSelectTab, onOpenPlayer, morph, modifier)
    } else {
        PhoneBottomChrome(player, currentTab, onSelectTab, onOpenPlayer, morph, modifier)
    }
}

/** Phone chrome: the mini player pill above the tab bar pill, 4 dp apart. */
@Composable
private fun PhoneBottomChrome(
    player: PlayerController,
    currentTab: CodaTab,
    onSelectTab: (CodaTab) -> Unit,
    onOpenPlayer: () -> Unit,
    morph: PlayerMorph,
    modifier: Modifier = Modifier,
) {
    // On a phone the floating chrome keeps a comfortable width in the middle of the display.
    // It stays centred on the screen: the room a camera cutout or a side system bar needs is
    // taken on both sides alike, so the mini player and the tab bar never slide to one side.
    val sideInset = sideSystemInset()
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val maxWidth = minOf(560.dp, (screenWidth - sideInset * 2).coerceAtLeast(0.dp))
    Column(
        modifier = modifier.widthIn(max = maxWidth).fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 8.dp + navigationBarHeight()),
        verticalArrangement = Arrangement.spacedBy(4.dp),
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
        CodaTabBar(currentTab, onSelectTab)
    }
}

/** Where the room for the wide bar starts and ends across the window: the side system bars and the camera cutout. */
@Immutable
private data class ChromeRoom(val start: Dp, val end: Dp, val width: Dp)

@Composable
private fun rememberChromeRoom(): ChromeRoom {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val bars = WindowInsets.navigationBars.asPaddingValues()
    val cutout = WindowInsets.displayCutout.asPaddingValues()
    val window = with(density) { LocalWindowInfo.current.containerSize.width.toDp() }
    val start = maxOf(bars.calculateLeftPadding(direction), cutout.calculateLeftPadding(direction))
    val end = maxOf(bars.calculateRightPadding(direction), cutout.calculateRightPadding(direction))
    return ChromeRoom(start, end, (window - start - end).coerceAtLeast(0.dp))
}

/** Width of one wide tab slot: enough for the 24 dp icon with its 11 sp label under it. */
private val WideTabWidth = 72.dp

/** The mini player's share of the wide pill, and the least it shrinks to on a narrow wide window. */
private val WideMiniWidth = 340.dp
private val WideMiniMinWidth = 240.dp

/** The least room left beside the wide pill on either side. */
private val WideBarMargin = 24.dp

/**
 * Wide chrome: one pill of glass, 64 dp tall, centred in the room between the side system bars
 * and the camera cutout. The mini player sits on its left and the tabs on its right; while
 * nothing plays the glass rests on the tabs alone, centred. When a song loads the glass widens
 * smoothly to take the mini player in while the tabs slide to the right end, and the same
 * motion runs back when the queue is cleared. Tabs, their lit pill and their drag stay inside
 * the tabs' own part of the pill, so they never meet the mini player beside them.
 */
@Composable
private fun WideBottomChrome(
    player: PlayerController,
    currentTab: CodaTab,
    onSelectTab: (CodaTab) -> Unit,
    onOpenPlayer: () -> Unit,
    morph: PlayerMorph,
    modifier: Modifier = Modifier,
) {
    val tabs = CodaTab.entries
    val colors = CodaTheme.colors
    val palette = LocalGlassPalette.current
    val backdrop = LocalGlassBackdrop.current
    val shape = RoundedCornerShape(50)
    val grain = rememberGrain()
    val grainAlpha = grainAlphaFor(palette)
    val chosen = tabs.indexOf(currentTab).coerceAtLeast(0)
    val pill = remember { NavPillState(chosen) }
    LaunchedEffect(chosen) { pill.moveTo(chosen.toFloat()) }

    val room = rememberChromeRoom()
    val tabsWidth = WideTabWidth * tabs.size + NavRowPadding * 2
    val maxMini = (room.width - WideBarMargin * 2 - tabsWidth).coerceAtLeast(0.dp)
    val miniWidth = WideMiniWidth.coerceAtMost(maxMini).coerceAtLeast(minOf(WideMiniMinWidth, maxMini))
    val pillWidth = miniWidth + tabsWidth
    val pillStart = room.start + ((room.width - pillWidth) / 2).coerceAtLeast(0.dp)
    val tabsAloneStart = room.start + ((room.width - tabsWidth) / 2).coerceAtLeast(0.dp)

    // One glass for both: with a song loaded it takes the mini player in, with nothing playing it rests on the tabs alone.
    val withPlayer = animateFloatAsState(
        targetValue = if (player.currentTrack != null) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 320f),
        label = "wideChromeWithPlayer",
    )
    val t: () -> Float = { withPlayer.value.coerceIn(0f, 1f) }
    val density = LocalDensity.current
    val miniPx = with(density) { miniWidth.toPx() }
    val tabsPx = with(density) { tabsWidth.toPx() }
    val pillStartPx = with(density) { pillStart.toPx() }
    val tabsAlonePx = with(density) { tabsAloneStart.toPx() }
    val pillWidthPx = with(density) { pillWidth.toPx() }

    Box(modifier.fillMaxWidth().padding(bottom = 8.dp + navigationBarHeight())) {
        Box(Modifier.fillMaxWidth().height(NavBarHeight)) {
            // The one pill of glass. Its place and width are read while laying out, so the widening never recomposes it.
            Box(
                modifier = Modifier
                    .offset { IntOffset((tabsAlonePx + (pillStartPx - tabsAlonePx) * t()).roundToInt(), 0) }
                    .layout { measurable, constraints ->
                        val w = (tabsPx + (pillWidthPx - tabsPx) * t()).roundToInt().coerceAtLeast(1)
                        val h = constraints.maxHeight
                        val placeable = measurable.measure(Constraints.fixed(w, h))
                        layout(w, h) { placeable.place(0, 0) }
                    }
                    .frostedShadow(shape)
                    .frostedSurface(backdrop, shape, palette, colors.accent),
            ) {
                // Fine grain over the glass, under the mini player's content and the lit pill.
                Box(Modifier.matchParentSize().grainOverlay(grain, grainAlpha))
                // The mini player fills the left of the pill. It is laid out at its full width from the
                // first frame, so the player sheet can grow out of this exact card, and the glass
                // uncovers it from the left as the pill widens and the tabs slide aside.
                Box(
                    Modifier
                        .clipToBounds()
                        .layout { measurable, constraints ->
                            val h = constraints.maxHeight
                            val reveal = (miniPx * t()).roundToInt().coerceIn(0, miniPx.roundToInt())
                            val placeable = measurable.measure(Constraints.fixed(miniPx.roundToInt(), h))
                            layout(reveal, h) { placeable.place(0, 0) }
                        },
                ) {
                    AnimatedContent(
                        targetState = player.currentTrack,
                        contentKey = { it != null },
                        transitionSpec = { CodaMotion.riseEnter(fraction = 2f) togetherWith CodaMotion.sinkExit(fraction = 2f) },
                        label = "wideMiniPlayer",
                    ) { track ->
                        if (track != null) MiniPlayer(player, track, onOpenPlayer, morph, merged = true)
                    }
                }
                // The tabs sit at the pill's right end, on top of the glass and clear of the mini player.
                NavTabs(
                    chosen = chosen,
                    pill = pill,
                    onSelect = onSelectTab,
                    modifier = Modifier
                        .offset { IntOffset((miniPx * t()).roundToInt(), 0) }
                        .width(tabsWidth)
                        .fillMaxHeight(),
                )
            }
        }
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
