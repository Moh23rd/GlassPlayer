package app.nacre.player.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nacre.player.data.Track
import app.nacre.player.player.PlayerController
import app.nacre.player.shell.AppTab
import app.nacre.player.ux.HapticKind
import app.nacre.player.ux.SkipDirection
import app.nacre.player.ux.UxSettingsStore
import app.nacre.player.ux.smoothCornerDp
import app.nacre.player.ux.swipeSkipDirection
import app.nacre.player.ui.icons.Lucide as Icons
import dev.supergooey.materialglass.components.GlassButtonSize
import dev.supergooey.materialglass.components.GlassIconButton
import dev.supergooey.materialglass.glass.GlassAppearance
import dev.supergooey.materialglass.glass.GlassScope

/**
 * Sizes of the floating bottom navigation bar: the glass mini-player pill,
 * the glass tab pill with the round Search button in the expanded state, and
 * the one-row state it shrinks to when the content scrolls down.
 */
internal object ShellNavDefaults {
    /** Height of every piece: the pills and the round buttons. */
    val Height: Dp = 56.dp

    /** Gap between the tab pill, the mini-player pill and the round buttons. */
    val Gap: Dp = 8.dp

    /** Gap between the mini-player row and the tab row. */
    val RowGap: Dp = 8.dp

    /** Side margin of the bar from the screen edges. */
    val EdgeMargin: Dp = 16.dp

    /** Gap between the bar and the system navigation bar. */
    val BottomMargin: Dp = 10.dp

    /** Full height of the expanded bar: the mini-player row, the gap and the tab row. */
    val ExpandedHeight: Dp = Height * 2 + RowGap

    /** Cover art size inside the mini-player pill. */
    val ArtSize: Dp = 40.dp

    /** How much of the frosted surface colour the glass carries. */
    const val TintAlpha = 0.82f
}

/**
 * The space the shell's scrolling content keeps free below its last row, so
 * the floating navigation bar never hides it: the expanded bar height, its
 * bottom margin and the system navigation bar. AppShell provides it around
 * the tab and detail content; screens outside the shell get 0 dp.
 */
internal val LocalShellBottomInset = compositionLocalOf { 0.dp }

/**
 * The glass of the navigation bar: a thin lens rim, little colour split and a
 * strong backdrop blur, so the content scrolling behind the pills dissolves
 * into a frosted surface like the other frosted glass of the app.
 */
internal val ShellNavGlassAppearance = GlassAppearance(
    bevelWidth = 10.dp,
    extrusion = 3.dp,
    strength = 55f,
    aberration = 6f,
    blurRadius = 12.dp,
)

/** The colours the bottom bar paints from the Material theme; the settings glass controls share them. */
internal data class ShellNavColours(
    val tint: Color,
    val content: Color,
    val muted: Color,
    val accent: Color,
    val highlight: Color,
    val placeholder: Color,
)

@Composable
internal fun rememberShellNavColours(): ShellNavColours {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    return remember(scheme, dark) {
        ShellNavColours(
            tint = scheme.surfaceContainerLow.copy(alpha = ShellNavDefaults.TintAlpha),
            content = scheme.onSurface,
            muted = scheme.onSurfaceVariant,
            accent = scheme.primary,
            highlight = scheme.onSurface.copy(alpha = if (dark) 0.12f else 0.08f),
            placeholder = scheme.onSurface.copy(alpha = 0.08f),
        )
    }
}

/** How much of the expanded content shows at expand progress [t]: hidden while collapsed, shown when expanded. */
private fun expandedAlpha(t: Float): Float = ((t - 0.5f) / 0.5f).coerceIn(0f, 1f)

/** How much of the collapsed content shows at expand progress [t]: shown when collapsed, hidden when expanded. */
private fun collapsedAlpha(t: Float): Float = (1f - t / 0.5f).coerceIn(0f, 1f)

/**
 * The floating MaterialGlass navigation bar for phones.
 *
 * Expanded (content at the top, or scrolling up), it is two rows:
 *  - the mini-player pill: cover art, the song title in a continuous marquee
 *    with fading edges when it overflows, the artist, and play/pause and next;
 *  - the tab pill with the visible tabs (a sliding highlight marks the
 *    selected one) and the round Search button beside it.
 *
 * Collapsed (content scrolling down), it shrinks to one row: a round glass
 * button with the current tab's icon, the compact mini-player pill and the
 * round Search button. Playback that has not started shows "Not Playing" in
 * the compact pill.
 *
 * Every piece is real glass in the shell's [GlassScope]: the screen behind
 * the bar is blurred and tinted. The bar floats over the content, so the
 * lists keep [LocalShellBottomInset] free at their end. Tapping the
 * mini-player opens Now Playing; when no song is loaded, a tap starts the
 * library and opens Now Playing.
 */
@Composable
internal fun GlassScope.ShellBottomBar(
    visibleTabs: List<AppTab>,
    currentTab: AppTab,
    tabSelected: Boolean,
    expanded: Boolean,
    controller: PlayerController,
    onSelectTab: (AppTab) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onPlayFromIdle: (() -> Unit)?,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // The tab pill holds the content tabs; Search is its own round button,
    // like the mock-up. When Search is the only visible tab it moves into the pill.
    val contentTabs = visibleTabs.filter { it != AppTab.Search }
    val showSearch = AppTab.Search in visibleTabs && contentTabs.isNotEmpty()
    val pillTabs = contentTabs.ifEmpty { visibleTabs }
    val searchTabActive = showSearch && currentTab == AppTab.Search && tabSelected
    val selectedTab = if (tabSelected) currentTab else null
    val selectedIndex = pillTabs.indexOfFirst { it == selectedTab }
    // The collapsed round button shows the current tab, or the first pill tab
    // when Search (its own round button) is the current tab.
    val circleTab = if (currentTab in pillTabs) currentTab else pillTabs.first()
    val circleActive = tabSelected && circleTab == currentTab

    val colours = rememberShellNavColours()
    val reduced = rememberReducedMotion()
    val haptics = rememberAppHaptics()
    val d = ShellNavDefaults
    val track = controller.currentTrack

    // 1 = expanded (two rows), 0 = collapsed (one row).
    val progress = animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = if (reduced) tween(0) else spring(dampingRatio = 0.9f, stiffness = 420f),
        label = "shellNavExpand",
    )
    // 1 while a song is loaded (the mini-player row takes its place), else 0.
    val trackFactor = animateFloatAsState(
        targetValue = if (track != null) 1f else 0f,
        animationSpec = if (reduced) tween(0) else tween(260),
        label = "shellNavTrack",
    )
    // Slides the selected-tab highlight under the tabs.
    val highlightIndex = animateFloatAsState(
        targetValue = selectedIndex.coerceAtLeast(0).toFloat(),
        animationSpec = if (reduced) tween(0) else spring(dampingRatio = 0.85f, stiffness = 420f),
        label = "shellNavHighlight",
    )
    val highlightPresence = animateFloatAsState(
        targetValue = if (selectedIndex >= 0) 1f else 0f,
        animationSpec = tween(if (reduced) 0 else 160),
        label = "shellNavHighlightAlpha",
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = d.EdgeMargin, end = d.EdgeMargin, bottom = d.BottomMargin),
    ) {
        val barWidth = maxWidth
        // The Search button takes one slot on the right of the row; without it
        // the tab pill fills the row and the compact pill keeps the saved slot.
        val searchSlots = if (showSearch) 2 else 1
        val tabPillWidth = barWidth - (d.Height + d.Gap) * (searchSlots - 1)
        val compactMiniWidth = barWidth - (d.Height + d.Gap) * searchSlots
        // The mini-player pill has nothing to show while the bar is expanded
        // and no song is loaded. Leave it out then: its full-width glass would
        // fill the gap and join the tab pill to the Search button.
        val showMiniPill by remember {
            derivedStateOf { trackFactor.value > 0.001f || progress.value < 0.999f }
        }

        Layout(
            modifier = Modifier.fillMaxWidth(),
            content = {
                // 1. Mini-player pill first, only while it has something to show.
                if (showMiniPill) {
                    ShellMiniPillFrame(
                        controller = controller,
                        track = track,
                        expandedWidth = barWidth,
                        compactWidth = compactMiniWidth,
                        progress = progress,
                        trackFactor = trackFactor,
                        colours = colours,
                        onOpenNowPlaying = onOpenNowPlaying,
                        onPlayFromIdle = onPlayFromIdle,
                    )
                }
                // 2. Tab pill that narrows into the current-tab round button.
                ShellTabPillFrame(
                    tabs = pillTabs,
                    selectedTab = selectedTab,
                    circleTab = circleTab,
                    circleActive = circleActive,
                    expandedWidth = tabPillWidth,
                    progress = progress,
                    highlightIndex = highlightIndex,
                    highlightPresence = highlightPresence,
                    circleClickable = !expanded,
                    colours = colours,
                    onSelectTab = onSelectTab,
                    onExpand = onExpand,
                )
                // 3. Round Search button.
                if (showSearch) {
                    GlassIconButton(
                        onClick = {
                            haptics(HapticKind.Tick)
                            onSelectTab(AppTab.Search)
                        },
                        size = GlassButtonSize.Medium,
                        containerColor = colours.tint,
                        contentColor = if (searchTabActive) colours.accent else colours.content,
                        tintAlpha = 1f,
                        appearance = ShellNavGlassAppearance,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search",
                            modifier = Modifier.size(NacreIconSize.large),
                        )
                    }
                }
            },
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            val heightPx = d.Height.roundToPx()
            val t = progress.value.coerceIn(0f, 1f)
            val tf = trackFactor.value.coerceIn(0f, 1f)

            // The bottom row sits one row lower only while the mini-player row shows.
            val rowY = ((d.Height + d.RowGap) * t * tf).roundToPx()

            // Mini-player pill: full width when expanded, the middle slot when collapsed.
            val miniWidth = (compactMiniWidth + (barWidth - compactMiniWidth) * t).roundToPx()
            val miniX = ((d.Height + d.Gap) * (1f - t)).roundToPx()

            // Tab pill: the row left of the Search button when expanded, a round button when collapsed.
            val tabWidth = (d.Height + (tabPillWidth - d.Height) * t).roundToPx()

            var index = 0
            val miniPlaceable = if (showMiniPill) {
                measurables[index++].measure(Constraints.fixed(miniWidth.coerceAtLeast(1), heightPx))
            } else {
                null
            }
            val tabPlaceable = measurables[index++].measure(
                Constraints.fixed(tabWidth.coerceAtLeast(1), heightPx),
            )
            val searchPlaceable = if (showSearch) {
                measurables[index++].measure(Constraints.fixed(heightPx, heightPx))
            } else {
                null
            }

            layout(width, heightPx + rowY) {
                miniPlaceable?.placeRelative(miniX, 0)
                tabPlaceable.placeRelative(0, rowY)
                if (searchPlaceable != null) {
                    searchPlaceable.placeRelative(width - heightPx, rowY)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Tab pill → current-tab round button

@Composable
private fun GlassScope.ShellTabPillFrame(
    tabs: List<AppTab>,
    selectedTab: AppTab?,
    circleTab: AppTab,
    circleActive: Boolean,
    expandedWidth: Dp,
    progress: State<Float>,
    highlightIndex: State<Float>,
    highlightPresence: State<Float>,
    circleClickable: Boolean,
    colours: ShellNavColours,
    onSelectTab: (AppTab) -> Unit,
    onExpand: () -> Unit,
) {
    val d = ShellNavDefaults
    val haptics = rememberAppHaptics()
    Box(
        modifier = Modifier
            .glass(
                cornerRadius = d.Height / 2,
                tint = colours.tint,
                appearance = ShellNavGlassAppearance,
            )
            // After .glass, so the content is recorded with the clip.
            .graphicsLayer {
                shape = RoundedCornerShape(50)
                clip = true
            },
    ) {
        // Compose only the visible part: a faded-out sibling still takes
        // pointer events, and the hidden round button on top blocked the
        // left part of the Home tab while the bar was expanded.
        val showTabs by remember { derivedStateOf { progress.value > 0.001f } }
        val showCircle by remember { derivedStateOf { progress.value < 0.999f } }
        // Expanded: the tabs, with a highlight pill that slides to the selection.
        if (showTabs) Box(
            modifier = Modifier
                .wrapContentWidth(Alignment.Start, unbounded = true)
                .width(expandedWidth)
                .height(d.Height)
                .graphicsLayer { alpha = expandedAlpha(progress.value) },
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(4.dp)
                    .drawBehind {
                        val presence = highlightPresence.value
                        if (presence <= 0.01f || tabs.isEmpty()) return@drawBehind
                        val itemWidth = size.width / tabs.size
                        val index = highlightIndex.value.coerceIn(0f, (tabs.size - 1).toFloat())
                        // In RTL the tabs run right to left, so tab 0 sits at the right edge.
                        val left = if (layoutDirection == LayoutDirection.Rtl) {
                            size.width - (index + 1f) * itemWidth
                        } else {
                            index * itemWidth
                        }
                        drawRoundRect(
                            color = colours.highlight.copy(alpha = colours.highlight.alpha * presence),
                            topLeft = Offset(left, 0f),
                            size = Size(itemWidth, size.height),
                            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                        )
                    },
            )
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEach { tab ->
                    ShellTabItem(
                        tab = tab,
                        selected = tab == selectedTab,
                        colours = colours,
                        onClick = { onSelectTab(tab) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        // Collapsed: the current tab's icon, centred in the circle.
        if (showCircle) Box(
            modifier = Modifier
                .size(d.Height)
                .graphicsLayer { alpha = collapsedAlpha(progress.value) }
                .clip(CircleShape)
                .clickable(enabled = circleClickable, role = Role.Button) {
                    haptics(HapticKind.Tick)
                    onExpand()
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = circleTab.icon(),
                contentDescription = "Show tabs",
                tint = if (circleActive) colours.accent else colours.content,
                modifier = Modifier.size(NacreIconSize.large),
            )
        }
    }
}

@Composable
private fun ShellTabItem(
    tab: AppTab,
    selected: Boolean,
    colours: ShellNavColours,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint by animateColorAsState(
        targetValue = if (selected) colours.accent else colours.muted,
        animationSpec = tween(180),
        label = "shellTabTint",
    )
    val haptics = rememberAppHaptics()
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(50))
            .selectable(
                selected = selected,
                onClick = {
                    // A light tick when the tap changes the tab.
                    if (!selected) haptics(HapticKind.Tick)
                    onClick()
                },
                role = Role.Tab,
                interactionSource = null,
                indication = ripple(),
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = tab.icon(),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(NacreIconSize.large),
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = tab.label,
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp, lineHeight = 14.sp),
            color = tint,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}

// ---------------------------------------------------------------------------
// Mini-player pill

@Composable
private fun GlassScope.ShellMiniPillFrame(
    controller: PlayerController,
    track: Track?,
    expandedWidth: Dp,
    compactWidth: Dp,
    progress: State<Float>,
    trackFactor: State<Float>,
    colours: ShellNavColours,
    onOpenNowPlaying: () -> Unit,
    onPlayFromIdle: (() -> Unit)?,
) {
    val d = ShellNavDefaults
    Box(
        modifier = Modifier
            .glass(
                cornerRadius = d.Height / 2,
                tint = colours.tint,
                appearance = ShellNavGlassAppearance,
            )
            .graphicsLayer {
                shape = RoundedCornerShape(50)
                clip = true
            },
    ) {
        // Compose only the visible row: the hidden compact row sits on top
        // of the expanded row and took its taps and swipes on the left.
        val showExpandedRow by remember {
            derivedStateOf { trackFactor.value > 0.001f && progress.value > 0.001f }
        }
        val showCompactRow by remember { derivedStateOf { progress.value < 0.999f } }
        if (track != null && showExpandedRow) {
            ShellMiniExpandedRow(
                controller = controller,
                track = track,
                width = expandedWidth,
                colours = colours,
                enabled = true,
                fade = { expandedAlpha(progress.value) * trackFactor.value },
                onOpenNowPlaying = onOpenNowPlaying,
            )
        }
        if (showCompactRow) ShellMiniCompactRow(
            controller = controller,
            track = track,
            width = compactWidth,
            colours = colours,
            enabled = true,
            fade = { collapsedAlpha(progress.value) },
            onOpenNowPlaying = onOpenNowPlaying,
            onPlayFromIdle = onPlayFromIdle,
        )
    }
}

/**
 * Swipe on the mini-player: the content follows the finger, a light tick
 * marks the moment the drag passes the skip threshold, and a release past
 * the threshold skips to the next song (left) or the previous one (right)
 * with a firmer confirm tick. It does nothing when the swipe setting is off
 * or the row is idle.
 */
@Composable
private fun Modifier.miniPlayerSwipe(
    controller: PlayerController,
    enabled: Boolean,
    drag: () -> Float,
    onDrag: (Float) -> Unit,
): Modifier {
    val settings = UxSettingsStore.settings
    val haptics = rememberAppHaptics()
    val density = LocalDensity.current
    val threshold = with(density) { 88.dp.toPx() }
    val maxDrag = with(density) { 150.dp.toPx() }
    val active = settings.swipeMiniPlayer && enabled
    return pointerInput(active, threshold, maxDrag, haptics) {
        if (!active) return@pointerInput
        // Ticks once when the drag passes the skip threshold, so the skip is
        // felt before the finger lifts.
        var armed = false
        detectHorizontalDragGestures(
            onDragStart = { armed = false },
            onHorizontalDrag = { change, amount ->
                change.consume()
                val next = (drag() + amount).coerceIn(-maxDrag, maxDrag)
                onDrag(next)
                val past = swipeSkipDirection(next, threshold) != SkipDirection.None
                if (past && !armed) haptics(HapticKind.Tick)
                armed = past
            },
            onDragEnd = {
                val direction = swipeSkipDirection(drag(), threshold)
                onDrag(0f)
                armed = false
                when (direction) {
                    SkipDirection.Next -> {
                        haptics(HapticKind.Confirm)
                        controller.next()
                    }
                    SkipDirection.Previous -> {
                        haptics(HapticKind.Confirm)
                        controller.previous()
                    }
                    SkipDirection.None -> Unit
                }
            },
            onDragCancel = {
                armed = false
                onDrag(0f)
            },
        )
    }
}

/** The expanded mini-player content: art, marquee title, artist, play/pause and next. */
@Composable
private fun ShellMiniExpandedRow(
    controller: PlayerController,
    track: Track,
    width: Dp,
    colours: ShellNavColours,
    enabled: Boolean,
    fade: () -> Float,
    onOpenNowPlaying: () -> Unit,
) {
    val d = ShellNavDefaults
    val settings = UxSettingsStore.settings
    val haptics = rememberAppHaptics()
    var drag by remember { mutableFloatStateOf(0f) }

    Row(
        modifier = Modifier
            .wrapContentWidth(Alignment.Start, unbounded = true)
            .width(width)
            .height(d.Height)
            .graphicsLayer {
                alpha = fade()
                translationX = drag
            }
            .miniPlayerSwipe(controller, enabled, { drag }, { drag = it })
            .clickable(enabled = enabled, onClick = onOpenNowPlaying)
            .padding(start = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlbumArt(
            track = track,
            modifier = Modifier.size(d.ArtSize),
            corner = smoothCornerDp(10f, settings.smoothCorners).dp,
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            MarqueeText(
                text = track.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colours.content,
                modifier = Modifier.fillMaxWidth(),
                fade = 14.dp,
                gap = 44.dp,
                speed = 30.dp,
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall,
                color = colours.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        ShellPillButton(
            icon = if (controller.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            description = if (controller.isPlaying) "Pause" else "Play",
            colour = colours.content,
            enabled = enabled,
            iconSize = 26.dp,
            onClick = {
                haptics(HapticKind.Tick)
                controller.togglePlayPause()
            },
        )
        ShellPillButton(
            icon = Icons.Rounded.SkipNext,
            description = "Next",
            colour = colours.content,
            enabled = enabled,
            onClick = {
                haptics(HapticKind.Tick)
                controller.next()
            },
        )
    }
}

/** The compact mini-player content: art (or the music-note placeholder), marquee title and play/pause. */
@Composable
private fun ShellMiniCompactRow(
    controller: PlayerController,
    track: Track?,
    width: Dp,
    colours: ShellNavColours,
    enabled: Boolean,
    fade: () -> Float,
    onOpenNowPlaying: () -> Unit,
    onPlayFromIdle: (() -> Unit)?,
) {
    val d = ShellNavDefaults
    val settings = UxSettingsStore.settings
    val haptics = rememberAppHaptics()
    var drag by remember { mutableFloatStateOf(0f) }

    Row(
        modifier = Modifier
            .wrapContentWidth(Alignment.Start, unbounded = true)
            .width(width)
            .height(d.Height)
            .graphicsLayer {
                alpha = fade()
                translationX = drag
            }
            .miniPlayerSwipe(controller, enabled && track != null, { drag }, { drag = it })
            .clickable(
                enabled = enabled && (track != null || onPlayFromIdle != null),
                onClick = {
                    // With no song loaded, the tap starts the library first.
                    if (track == null) onPlayFromIdle?.invoke()
                    onOpenNowPlaying()
                },
            )
            .padding(start = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (track != null) {
            AlbumArt(
                track = track,
                modifier = Modifier.size(d.ArtSize),
                corner = smoothCornerDp(10f, settings.smoothCorners).dp,
            )
            Spacer(Modifier.width(8.dp))
            MarqueeText(
                text = track.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colours.content,
                modifier = Modifier.weight(1f),
                fade = 14.dp,
                gap = 44.dp,
                speed = 30.dp,
            )
            ShellPillButton(
                icon = if (controller.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                description = if (controller.isPlaying) "Pause" else "Play",
                colour = colours.content,
                enabled = enabled,
                iconSize = 26.dp,
                onClick = {
                    haptics(HapticKind.Tick)
                    controller.togglePlayPause()
                },
            )
        } else {
            Box(
                modifier = Modifier
                    .size(d.ArtSize)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colours.placeholder),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = colours.muted,
                    modifier = Modifier.size(NacreIconSize.medium),
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = "Not Playing",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colours.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            ShellPillButton(
                icon = Icons.Rounded.PlayArrow,
                description = "Play",
                colour = colours.content,
                enabled = enabled && onPlayFromIdle != null,
                iconSize = 26.dp,
                onClick = {
                    haptics(HapticKind.Tick)
                    onPlayFromIdle?.invoke()
                },
            )
        }
    }
}

/** A plain icon button inside the glass mini-player: a 44 dp touch circle with a ripple. */
@Composable
private fun ShellPillButton(
    icon: ImageVector,
    description: String,
    colour: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = NacreIconSize.large,
) {
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .graphicsLayer { alpha = if (enabled) 1f else 0.38f },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = colour,
            modifier = Modifier.size(iconSize),
        )
    }
}

// ---------------------------------------------------------------------------
// Mini-player pill for the navigation rail layout

/**
 * The mini-player for the wide layout (the navigation rail), which keeps its
 * own navigation. It sits above the system navigation bar and
 * slides in when a song starts and out when the queue is cleared.
 */
@Composable
internal fun GlassScope.ShellMiniPlayer(
    controller: PlayerController,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val track = controller.currentTrack
    val reduced = rememberReducedMotion()
    val scope: GlassScope = this
    AnimatedVisibility(
        visible = track != null,
        modifier = modifier,
        enter = if (reduced) {
            fadeIn(tween(0))
        } else {
            fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 2 }
        },
        exit = if (reduced) {
            fadeOut(tween(0))
        } else {
            fadeOut(tween(150)) + slideOutVertically(tween(160)) { it / 2 }
        },
    ) {
        val shown = controller.currentTrack ?: return@AnimatedVisibility
        val colours = rememberShellNavColours()
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ShellNavDefaults.EdgeMargin, vertical = ShellNavDefaults.BottomMargin),
        ) {
            val width = maxWidth
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(ShellNavDefaults.Height)
                    .then(
                        with(scope) {
                            Modifier.glass(
                                cornerRadius = ShellNavDefaults.Height / 2,
                                tint = colours.tint,
                                appearance = ShellNavGlassAppearance,
                            )
                        },
                    )
                    .graphicsLayer {
                        shape = RoundedCornerShape(50)
                        clip = true
                    },
            ) {
                ShellMiniExpandedRow(
                    controller = controller,
                    track = shown,
                    width = width,
                    colours = colours,
                    enabled = true,
                    fade = { 1f },
                    onOpenNowPlaying = onOpenNowPlaying,
                )
            }
        }
    }
}
