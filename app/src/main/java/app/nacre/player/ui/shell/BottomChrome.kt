package app.nacre.player.ui.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.nacre.player.R
import app.nacre.player.player.PlayerController
import app.nacre.player.shell.AppTab
import app.nacre.player.ui.components.AmArtwork
import app.nacre.player.ui.components.AmGlassKind
import app.nacre.player.ui.components.AmGlassScope
import app.nacre.player.ui.components.AmIconButton
import app.nacre.player.ui.components.AmProgressLine
import app.nacre.player.ui.components.amGlassAppearance
import app.nacre.player.ui.components.amPressable
import app.nacre.player.ui.components.rememberAmHaptics
import app.nacre.player.ui.components.rememberGlassTint
import app.nacre.player.ui.design.NacreHaptics
import app.nacre.player.ui.design.NacreMotion
import app.nacre.player.ui.design.NacreShape
import app.nacre.player.ui.design.NacreTheme
import app.nacre.player.ui.design.ProvideNacreTheme
import app.nacre.player.ui.design.capsuleShape
import app.nacre.player.ui.icons.GenIcons
import app.nacre.player.ui.util.rememberTrackArtwork
import app.nacre.player.ux.SkipDirection
import app.nacre.player.ux.UxSettingsStore
import app.nacre.player.ux.swipeSkipDirection
import dev.supergooey.materialglass.glass.GlassScope
import kotlin.math.roundToInt

/**
 * Sizes of the rebuilt bottom chrome (spec section 4.3): a 56 dp glass
 * mini-player capsule over a 56 dp tab pill (Home and Library) with a
 * separate 56 dp Search circle beside it, 8 dp apart, 16 dp from the side
 * edges and 10 dp above the navigation bar.
 */
object AmChrome {
    val Height: Dp = 56.dp
    val RowGap: Dp = 8.dp
    val EdgeMargin: Dp = 16.dp
    val BottomMargin: Dp = 10.dp
    val ArtSize: Dp = 40.dp

    /** How far the chrome slides down while the content scrolls forward. */
    val CollapseTravel: Dp = 12.dp

    /** Forward scroll distance that collapses the chrome. */
    val CollapseDistance: Dp = 24.dp

    /** Backward scroll distance that expands it again. */
    val ExpandDistance: Dp = 16.dp

    /** Horizontal swipe distance on the mini player that skips a song. */
    val SwipeThreshold: Dp = 72.dp

    /** Furthest the mini-player content follows a swipe. */
    val SwipeMax: Dp = 150.dp

    /**
     * Bottom padding for scrolling screen content: the bars plus their gaps
     * and bottom margin. Add the navigation bar inset. Pass whether a track
     * is loaded (the mini player is absent without one).
     */
    fun contentInset(hasTrack: Boolean): Dp =
        BottomMargin + Height + if (hasTrack) RowGap + Height + RowGap else 0.dp
}

/** One tab in the bottom pill: the tab, its localized label and its glyph. */
@Immutable
data class AmTabEntry(
    val tab: AppTab,
    val label: String,
    val icon: ImageVector,
)

/**
 * Pure logic for the scroll-linked chrome (spec section 4.3): scrolling
 * forward by [collapsePx] collapses it; scrolling back by [expandPx] expands
 * it. Deltas are in pixels with positive = forward (content moving up, list
 * moving down). A direction change starts the travel over, so small jitters
 * at rest do nothing.
 */
class ChromeCollapseLogic(
    private val collapsePx: Float,
    private val expandPx: Float,
) {
    var collapsed: Boolean = false
        private set
    private var travel = 0f

    /** Feeds one scroll delta in pixels and returns the new collapsed state. */
    fun onScroll(deltaPx: Float): Boolean {
        if (deltaPx == 0f) return collapsed
        val forward = deltaPx > 0f
        if (forward == collapsed) {
            travel = 0f
            return collapsed
        }
        travel += deltaPx
        if (!collapsed && travel >= collapsePx) {
            collapsed = true
            travel = 0f
        } else if (collapsed && travel <= -expandPx) {
            collapsed = false
            travel = 0f
        }
        return collapsed
    }

    fun reset() {
        collapsed = false
        travel = 0f
    }
}

/** The result of [rememberChromeCollapse]: attach [connection] to the scrolling content. */
class ChromeCollapse internal constructor(
    val connection: NestedScrollConnection,
    val collapsed: Boolean,
    val reset: () -> Unit,
)

/**
 * Tracks [ChromeCollapseLogic] through nested scroll so the bottom chrome
 * can slide down while the content scrolls forward and come back when it
 * scrolls backward. Attach [ChromeCollapse.connection] with
 * `Modifier.nestedScroll(connection)` on the scrolling content.
 */
@Composable
fun rememberChromeCollapse(): ChromeCollapse {
    val density = LocalDensity.current
    val logic = remember(density) {
        with(density) {
            ChromeCollapseLogic(
                collapsePx = AmChrome.CollapseDistance.toPx(),
                expandPx = AmChrome.ExpandDistance.toPx(),
            )
        }
    }
    var collapsed by remember(logic) { mutableStateOf(false) }
    val connection = remember(logic) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y != 0f) {
                    // Finger up (scrolling forward) gives a negative y.
                    val now = logic.onScroll(-available.y)
                    if (now != collapsed) collapsed = now
                }
                return Offset.Zero
            }
        }
    }
    return remember(connection, collapsed) {
        ChromeCollapse(
            connection = connection,
            collapsed = collapsed,
            reset = {
                logic.reset()
                collapsed = false
            },
        )
    }
}

/**
 * The stateful bottom chrome for the rebuilt shell: reads the player and
 * builds the localized tab entries. [tabs] are the visible content tabs
 * (Home and Library; Search, when [showSearch] is true, gets the separate
 * circle). Place it at the bottom of the screen's root [AmGlassScope], on
 * top of the scrolling content.
 */
@Composable
fun GlassScope.AmPlayerChrome(
    controller: PlayerController,
    tabs: List<AppTab>,
    currentTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
    showSearch: Boolean = true,
    collapsed: Boolean = false,
    visible: Boolean = true,
) {
    val homeLabel = stringResource(R.string.am_tab_home)
    val libraryLabel = stringResource(R.string.am_tab_library)
    val entries = remember(tabs, homeLabel, libraryLabel) {
        tabs.mapNotNull { tab ->
            when (tab) {
                AppTab.Home -> AmTabEntry(tab, homeLabel, GenIcons.Rounded.Home)
                AppTab.Library -> AmTabEntry(tab, libraryLabel, GenIcons.Rounded.LibraryMusic)
                AppTab.Search -> null
            }
        }
    }
    val track = controller.currentTrack
    val artwork = rememberTrackArtwork(track, 256)
    val duration = controller.durationMs
    val progress = if (duration > 0L) {
        (controller.positionMs.toFloat() / duration).coerceIn(0f, 1f)
    } else {
        0f
    }
    val settings = UxSettingsStore.settings
    val miniPlayer: (@Composable () -> Unit)? = if (track != null) {
        {
            AmMiniPlayerBar(
                title = track.title,
                artist = track.artist,
                isPlaying = controller.isPlaying,
                progress = progress,
                onOpen = onOpenNowPlaying,
                onPlayPause = { controller.togglePlayPause() },
                onNext = { controller.next() },
                artwork = artwork,
                onSwipeSkip = if (settings.swipeMiniPlayer) {
                    { next -> if (next) controller.next() else controller.previous() }
                } else {
                    null
                },
            )
        }
    } else {
        null
    }
    AmBottomChrome(
        tabs = entries,
        currentTab = currentTab,
        onSelectTab = onSelectTab,
        onSearchClick = { onSelectTab(AppTab.Search) },
        modifier = modifier,
        showSearch = showSearch,
        collapsed = collapsed,
        visible = visible,
        miniPlayer = miniPlayer,
    )
}

/**
 * The stateless bottom chrome: the mini-player slot (when a track is loaded)
 * above the tab pill and Search circle. With [collapsed] the whole chrome
 * sits [AmChrome.CollapseTravel] lower, and it is not composed at all while
 * [visible] is false (an overlay is open).
 */
@Composable
fun GlassScope.AmBottomChrome(
    tabs: List<AmTabEntry>,
    currentTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier,
    showSearch: Boolean = true,
    collapsed: Boolean = false,
    visible: Boolean = true,
    miniPlayer: (@Composable () -> Unit)? = null,
) {
    if (!visible) return
    val colors = NacreTheme.colors
    val reduced = NacreTheme.reducedMotion
    val haptics = rememberAmHaptics()
    val searchLabel = stringResource(R.string.am_search)
    val shift by animateDpAsState(
        targetValue = if (collapsed) AmChrome.CollapseTravel else 0.dp,
        animationSpec = NacreMotion.quick(reduced),
        label = "amChromeShift",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .offset { IntOffset(0, shift.roundToPx()) },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = AmChrome.BottomMargin),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (miniPlayer != null) {
                miniPlayer()
                Spacer(Modifier.height(AmChrome.RowGap))
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AmChrome.EdgeMargin),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (tabs.isNotEmpty()) {
                    AmTabPill(
                        tabs = tabs,
                        selectedTab = currentTab,
                        onSelectTab = onSelectTab,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if (showSearch) {
                    Spacer(Modifier.width(AmChrome.RowGap))
                    AmChromeCircleButton(
                        icon = GenIcons.Rounded.Search,
                        contentDescription = searchLabel,
                        onClick = {
                            haptics(NacreHaptics.Kind.Selection)
                            onSearchClick()
                        },
                        tint = if (currentTab == AppTab.Search) colors.accentText else colors.label,
                    )
                }
            }
        }
    }
}

/**
 * A round 56 dp regular-glass button for the bottom chrome (the Search
 * circle), with the same edge hairline as the tab pill so it reads on a
 * light page. Place it inside the screen's [AmGlassScope].
 */
@Composable
fun GlassScope.AmChromeCircleButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    size: Dp = AmChrome.Height,
) {
    val colors = NacreTheme.colors
    val haptics = rememberAmHaptics()
    val shape = CircleShape
    Box(
        modifier = modifier
            .size(size)
            .glass(
                cornerRadius = size / 2,
                tint = rememberGlassTint(AmGlassKind.Regular),
                appearance = amGlassAppearance(),
            )
            .border(0.5.dp, colors.label4, shape)
            .clip(shape)
            .amPressable(
                onClick = {
                    haptics(NacreHaptics.Kind.Press)
                    onClick()
                },
                role = Role.Button,
                scaleOnPress = true,
                pressedScale = 0.94f,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint ?: colors.label,
            modifier = Modifier.size(22.dp),
        )
    }
}

/**
 * The glass tab pill: one equal zone per tab, the selected zone filled with
 * `accentSoft` and its glyph and label in `accentText`. Place it inside the
 * screen's [AmGlassScope].
 */
@Composable
fun GlassScope.AmTabPill(
    tabs: List<AmTabEntry>,
    selectedTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NacreTheme.colors
    val type = NacreTheme.type
    val reduced = NacreTheme.reducedMotion
    val haptics = rememberAmHaptics()
    Box(
        modifier = modifier
            .height(AmChrome.Height)
            .glass(
                cornerRadius = AmChrome.Height / 2,
                tint = rememberGlassTint(AmGlassKind.Regular),
                appearance = amGlassAppearance(),
            )
            // Hairline over the glass edge so the capsule reads on a light page.
            .border(0.5.dp, colors.label4, capsuleShape()),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .clip(capsuleShape())
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { entry ->
                val selected = entry.tab == selectedTab
                val tint by animateColorAsState(
                    targetValue = if (selected) colors.accentText else colors.label2,
                    animationSpec = NacreMotion.short(reduced),
                    label = "amTabTint",
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(capsuleShape())
                        .background(if (selected) colors.accentSoft else Color.Transparent)
                        .selectable(
                            selected = selected,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Tab,
                            onClick = {
                                if (!selected) {
                                    haptics(NacreHaptics.Kind.Selection)
                                    onSelectTab(entry.tab)
                                }
                            },
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = entry.icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = entry.label,
                        style = type.caption2Emphasized,
                        color = tint,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                    )
                }
            }
        }
    }
}

/**
 * The glass mini-player capsule: 40 dp artwork, two-line title and artist,
 * Play/Pause and Next (44 dp targets) and a 2 dp accent progress line on the
 * bottom edge, with no track behind it. Tap opens Now Playing; a horizontal
 * swipe past 72 dp calls [onSwipeSkip] with true (left, next song) or false
 * (right, previous song) when that callback is set. Place it inside the
 * screen's [AmGlassScope].
 */
@Composable
fun GlassScope.AmMiniPlayerBar(
    title: String,
    artist: String,
    isPlaying: Boolean,
    progress: Float,
    onOpen: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    artwork: ImageBitmap? = null,
    onSwipeSkip: ((next: Boolean) -> Unit)? = null,
) {
    val colors = NacreTheme.colors
    val type = NacreTheme.type
    val haptics = rememberAmHaptics()
    val density = LocalDensity.current
    val threshold = with(density) { AmChrome.SwipeThreshold.toPx() }
    val maxDrag = with(density) { AmChrome.SwipeMax.toPx() }
    var drag by remember { mutableFloatStateOf(0f) }
    val swipeEnabled = onSwipeSkip != null
    val playLabel = stringResource(if (isPlaying) R.string.am_pause else R.string.am_play)
    val openLabel = stringResource(R.string.am_open_now_playing)
    val nextLabel = stringResource(R.string.common_next)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AmChrome.EdgeMargin)
            .offset { IntOffset(drag.roundToInt(), 0) }
            .height(AmChrome.Height)
            .glass(
                cornerRadius = AmChrome.Height / 2,
                tint = rememberGlassTint(AmGlassKind.Regular),
                appearance = amGlassAppearance(),
            )
            // Hairline over the glass edge so the capsule reads on a light page.
            .border(0.5.dp, colors.label4, capsuleShape()),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .clip(capsuleShape())
                .pointerInput(swipeEnabled, threshold, maxDrag) {
                    if (!swipeEnabled) return@pointerInput
                    var armed = false
                    detectHorizontalDragGestures(
                        onDragStart = { armed = false },
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            val next = (drag + amount).coerceIn(-maxDrag, maxDrag)
                            drag = next
                            val past = swipeSkipDirection(next, threshold) != SkipDirection.None
                            if (past && !armed) haptics(NacreHaptics.Kind.DragStart)
                            armed = past
                        },
                        onDragEnd = {
                            val direction = swipeSkipDirection(drag, threshold)
                            drag = 0f
                            armed = false
                            when (direction) {
                                SkipDirection.Next -> {
                                    haptics(NacreHaptics.Kind.DragDrop)
                                    onSwipeSkip?.invoke(true)
                                }

                                SkipDirection.Previous -> {
                                    haptics(NacreHaptics.Kind.DragDrop)
                                    onSwipeSkip?.invoke(false)
                                }

                                SkipDirection.None -> Unit
                            }
                        },
                        onDragCancel = {
                            drag = 0f
                            armed = false
                        },
                    )
                }
                .amPressable(
                    onClick = {
                        haptics(NacreHaptics.Kind.Selection)
                        onOpen()
                    },
                    role = Role.Button,
                    onClickLabel = openLabel,
                    pressedFill = false,
                )
                .padding(start = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AmArtwork(
                bitmap = artwork,
                modifier = Modifier.size(AmChrome.ArtSize),
                cornerRadius = NacreShape.artRow,
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = type.subheadEmphasized,
                    color = colors.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = artist,
                    style = type.footnote,
                    color = colors.label2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            AmIconButton(
                icon = if (isPlaying) GenIcons.Rounded.Pause else GenIcons.Rounded.PlayArrow,
                contentDescription = playLabel,
                onClick = onPlayPause,
                tint = colors.label,
                size = 44.dp,
                iconSize = 22.dp,
            )
            AmIconButton(
                icon = GenIcons.Rounded.SkipNext,
                contentDescription = nextLabel,
                onClick = onNext,
                tint = colors.label,
                size = 44.dp,
                iconSize = 22.dp,
            )
        }
        AmProgressLine(
            progress = progress,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 22.dp, end = 22.dp, bottom = 1.dp),
            tint = colors.accent,
            track = Color.Transparent,
        )
    }
}

// ---------------------------------------------------------------------------
// Previews (compile-time samples; not reachable in the app)

@Composable
private fun PreviewChromeTheme(dark: Boolean, content: @Composable () -> Unit) {
    val scheme = if (dark) {
        darkColorScheme(background = Color.Black, surface = Color.Black)
    } else {
        lightColorScheme(background = Color.White, surface = Color.White)
    }
    MaterialTheme(colorScheme = scheme) {
        ProvideNacreTheme(dark = dark, amoled = false, content = content)
    }
}

@Composable
private fun PreviewChrome(dark: Boolean, collapsed: Boolean) {
    PreviewChromeTheme(dark = dark) {
        val colors = NacreTheme.colors
        val tabs = listOf(
            AmTabEntry(AppTab.Home, "Home", GenIcons.Rounded.Home),
            AmTabEntry(AppTab.Library, "Library", GenIcons.Rounded.LibraryMusic),
        )
        Box(modifier = Modifier.fillMaxSize().background(colors.bg)) {
            AmGlassScope(modifier = Modifier.fillMaxSize()) {
                // A few sample list lines as the backdrop the glass refracts.
                Column(modifier = Modifier.padding(top = 48.dp)) {
                    repeat(9) { index ->
                        Text(
                            text = "Sample song ${index + 1}",
                            style = NacreTheme.type.body,
                            color = colors.label2,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    AmBottomChrome(
                        tabs = tabs,
                        currentTab = AppTab.Home,
                        onSelectTab = {},
                        onSearchClick = {},
                        collapsed = collapsed,
                        modifier = Modifier.align(Alignment.BottomCenter),
                        miniPlayer = {
                            AmMiniPlayerBar(
                                title = "Midnight Drive",
                                artist = "Alpha",
                                isPlaying = true,
                                progress = 0.42f,
                                onOpen = {},
                                onPlayPause = {},
                                onNext = {},
                                onSwipeSkip = {},
                            )
                        },
                    )
                }
            }
        }
    }
}

@Preview(name = "Bottom chrome light", widthDp = 360, heightDp = 640)
@Composable
private fun AmBottomChromePreviewLight() {
    PreviewChrome(dark = false, collapsed = false)
}

@Preview(name = "Bottom chrome dark", widthDp = 360, heightDp = 640)
@Composable
private fun AmBottomChromePreviewDark() {
    PreviewChrome(dark = true, collapsed = false)
}

@Preview(name = "Bottom chrome dark collapsed", widthDp = 360, heightDp = 640)
@Composable
private fun AmBottomChromePreviewCollapsed() {
    PreviewChrome(dark = true, collapsed = true)
}
