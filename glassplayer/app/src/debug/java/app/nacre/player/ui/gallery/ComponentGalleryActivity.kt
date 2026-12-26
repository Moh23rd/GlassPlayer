package app.nacre.player.ui.gallery

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.nacre.player.shell.AppTab
import app.nacre.player.ui.components.AmArtwork
import app.nacre.player.ui.components.AmArtworkTile
import app.nacre.player.ui.components.AmBars
import app.nacre.player.ui.components.AmButton
import app.nacre.player.ui.components.AmButtonKind
import app.nacre.player.ui.components.AmCarousel
import app.nacre.player.ui.components.AmChip
import app.nacre.player.ui.components.AmContextItem
import app.nacre.player.ui.components.AmContextMenu
import app.nacre.player.ui.components.AmEmptyState
import app.nacre.player.ui.components.AmGlassIconButton
import app.nacre.player.ui.components.AmGlassScope
import app.nacre.player.ui.components.AmGrid
import app.nacre.player.ui.components.AmGroupCard
import app.nacre.player.ui.components.AmGroupDivider
import app.nacre.player.ui.components.AmGroupLabel
import app.nacre.player.ui.components.AmIconButton
import app.nacre.player.ui.components.AmLargeTitleHeader
import app.nacre.player.ui.components.AmListRow
import app.nacre.player.ui.components.AmMoveHandle
import app.nacre.player.ui.components.AmPlaySplit
import app.nacre.player.ui.components.AmProgressLine
import app.nacre.player.ui.components.AmScrubber
import app.nacre.player.ui.components.AmSearchField
import app.nacre.player.ui.components.AmSectionHeader
import app.nacre.player.ui.components.AmSegmented
import app.nacre.player.ui.components.AmSheet
import app.nacre.player.ui.components.AmSheetActionRow
import app.nacre.player.ui.components.AmSheetDetent
import app.nacre.player.ui.components.AmSheetHeader
import app.nacre.player.ui.components.AmSlider
import app.nacre.player.ui.components.AmSnackbar
import app.nacre.player.ui.components.AmSnackbarMessage
import app.nacre.player.ui.components.AmSongRow
import app.nacre.player.ui.components.AmSwitch
import app.nacre.player.ui.components.AmTopBar
import app.nacre.player.ui.components.AmTransport
import app.nacre.player.ui.design.NacreSpace
import app.nacre.player.ui.design.NacreTheme
import app.nacre.player.ui.design.ProvideNacreTheme
import app.nacre.player.ui.icons.GenIcons
import app.nacre.player.ui.onboarding.SplashScreen
import app.nacre.player.ui.shell.AmBottomChrome
import app.nacre.player.ui.shell.AmMiniPlayerBar
import app.nacre.player.ui.shell.AmTabEntry
import dev.supergooey.materialglass.ui.theme.SharedTheme
import dev.supergooey.materialglass.ui.theme.ThemeMode
import dev.supergooey.materialglass.ui.theme.ThemeSettings
import kotlinx.coroutines.delay

/**
 * Debug-only gallery of the rebuilt components (spec phase 1 check). Launch
 * with `--ez dark true|false`; the page bar at the top switches pages:
 * 0 = top bar, rows and group card; 1 = tiles; 2 = bottom chrome;
 * 3 = playback stage, snackbar and empty state; 4 = buttons and inputs;
 * 5 = sheet; 6 = context menu; 7 = splash.
 */
class ComponentGalleryActivity : ComponentActivity() {

    private var darkState by mutableStateOf(true)
    private var pageState by mutableIntStateOf(0)
    private var cycleState by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        readIntent(intent)
        setContent {
            SharedTheme {
                ProvideNacreTheme {
                    GalleryScreen(
                        dark = darkState,
                        page = pageState,
                        cycle = cycleState,
                        onPage = { pageState = it },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readIntent(intent)
    }

    private fun readIntent(intent: Intent) {
        val dark = intent.getBooleanExtra(EXTRA_DARK, true)
        darkState = dark
        ThemeSettings.mode = if (dark) ThemeMode.Dark else ThemeMode.Light
        val style = if (dark) {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        pageState = intent.getIntExtra(EXTRA_PAGE, 0)
        cycleState = intent.getBooleanExtra(EXTRA_CYCLE, false)
    }

    companion object {
        const val EXTRA_DARK = "dark"
        const val EXTRA_PAGE = "page"
        const val EXTRA_CYCLE = "cycle"
    }
}

private const val PAGE_COUNT = 8
private const val LOG_TAG = "NacreGallery"

@Composable
private fun GalleryScreen(
    dark: Boolean,
    page: Int,
    cycle: Boolean,
    onPage: (Int) -> Unit,
) {
    val colors = NacreTheme.colors
    // Debug convenience: with `cycle` set, the pages advance by themselves.
    LaunchedEffect(cycle) {
        if (!cycle) return@LaunchedEffect
        delay(5000)
        while (true) {
            onPage((page + 1) % PAGE_COUNT)
            delay(5000)
        }
    }
    // Tells a screenshot script that this page has been composed and drawn.
    LaunchedEffect(page, dark, colors) {
        delay(400)
        Log.i(LOG_TAG, "ready dark=$dark page=$page")
    }
    Box(modifier = Modifier.fillMaxSize().background(colors.bg)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars),
        ) {
            // Debug-only page switcher, visible on every page.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(PAGE_COUNT) { index ->
                    AmChip(
                        text = "P$index",
                        selected = page == index,
                        onClick = { onPage(index) },
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            ) {
                when (page) {
                    0 -> PageRowsAndCard()
                    1 -> PageTiles()
                    2 -> PageChrome()
                    3 -> PageStageAndFeedback()
                    4 -> PageButtonsAndInputs()
                    5 -> PageSheet()
                    6 -> PageMenu()
                    else -> PageSplash()
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun PageRowsAndCard() {
    val colors = NacreTheme.colors
    // Glass top bar over the plain page background.
    Box(modifier = Modifier.fillMaxWidth().height(56.dp)) {
        AmGlassScope(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize().background(colors.bg))
            AmTopBar(
                title = "Library",
                collapsed = true,
                onBack = {},
                actions = {
                    AmGlassIconButton(
                        icon = GenIcons.Rounded.Search,
                        contentDescription = "Search",
                        onClick = {},
                    )
                },
            )
        }
    }
    AmLargeTitleHeader(
        title = "Songs",
        eyebrow = "LIBRARY",
        subtitle = "312 songs · 21 hours",
        modifier = Modifier.padding(horizontal = NacreSpace.screenH, vertical = NacreSpace.s),
    )
    AmSongRow(
        title = "Nacre Theme",
        artist = "Beta Plus",
        album = "Test Album",
        duration = "3:42",
        isCurrent = true,
        isPlaying = true,
        isExplicit = true,
        isLiked = true,
        onClick = {},
        onMoreClick = {},
    )
    AmSongRow(
        title = "Midnight Drive",
        artist = "Alpha",
        album = "Night Mix",
        duration = "4:05",
        isLiked = true,
        onClick = {},
        onMoreClick = {},
    )
    AmSongRow(
        title = "Paper Lanterns",
        artist = "Gamma Ray",
        duration = "3:18",
        index = 3,
        showArtwork = false,
        onClick = {},
        onMoreClick = {},
    )
    Spacer(Modifier.height(NacreSpace.s))
    AmSectionHeader(
        title = "Recently Played",
        actionLabel = "See All",
        onAction = {},
        modifier = Modifier.padding(horizontal = NacreSpace.screenH),
    )
    // A grouped settings section: the card (surface) sits on bgGrouped.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgGrouped)
            .padding(vertical = NacreSpace.l),
    ) {
        AmGroupCard(
            header = "Playback",
            footer = "Applies to all songs.",
            modifier = Modifier.padding(horizontal = NacreSpace.screenH),
        ) {
            AmListRow(title = "Crossfade", value = "6 s", showChevron = true, onClick = {})
            AmGroupDivider()
            AmListRow(title = "Gapless playback", trailing = { AmSwitch(checked = true, onCheckedChange = {}) })
            AmGroupDivider()
            AmListRow(
                title = "Equaliser",
                icon = GenIcons.Rounded.Equalizer,
                showChevron = true,
                onClick = {},
            )
        }
    }
}

@Composable
private fun PageTiles() {
    val titles = listOf("Test Album", "Night Mix", "Paper Lanterns", "Slow Morning")
    AmGroupLabel("Tiles", modifier = Modifier.padding(horizontal = NacreSpace.screenH, vertical = NacreSpace.s))
    AmCarousel {
        items(titles.size) { index ->
            AmArtworkTile(
                title = titles[index],
                subtitle = "Beta Plus",
                size = 140.dp,
                isCurrent = index == 0,
                isPlaying = index == 0,
                onClick = {},
            )
        }
    }
    Spacer(Modifier.height(NacreSpace.l))
    AmGrid(columns = 2, modifier = Modifier.fillMaxWidth().height(430.dp)) {
        items(4) { index ->
            AmArtworkTile(
                title = titles[index],
                subtitle = "Beta Plus",
                isCurrent = index == 1,
                onClick = {},
            )
        }
    }
}

@Composable
private fun PageChrome() {
    val colors = NacreTheme.colors
    // Bottom chrome over a sample list.
    Box(
        modifier = Modifier
            .padding(NacreSpace.screenH)
            .fillMaxWidth()
            .height(320.dp)
            .clip(RoundedCornerShape(26.dp)),
    ) {
        AmGlassScope(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize().background(colors.bg))
            Column(modifier = Modifier.padding(top = NacreSpace.l)) {
                repeat(6) { index ->
                    Text(
                        text = "Sample song ${index + 1}",
                        style = NacreTheme.type.body,
                        color = colors.label2,
                        modifier = Modifier.padding(horizontal = NacreSpace.l, vertical = NacreSpace.s),
                    )
                }
            }
            Box(modifier = Modifier.fillMaxSize()) {
                AmBottomChrome(
                    tabs = listOf(
                        AmTabEntry(AppTab.Home, "Home", GenIcons.Rounded.Home),
                        AmTabEntry(AppTab.Library, "Library", GenIcons.Rounded.LibraryMusic),
                    ),
                    currentTab = AppTab.Home,
                    onSelectTab = {},
                    onSearchClick = {},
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

@Composable
private fun PageMenu() {
    val colors = NacreTheme.colors
    // Context menu over a sample backdrop.
    Box(
        modifier = Modifier
            .padding(horizontal = 12.dp, vertical = NacreSpace.s)
            .fillMaxWidth()
            .height(440.dp)
            .clip(RoundedCornerShape(26.dp)),
    ) {
        AmGlassScope(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize().background(colors.bgGrouped))
            Column(modifier = Modifier.padding(NacreSpace.l)) {
                repeat(5) { index ->
                    Text(
                        text = "Sample song ${index + 1}",
                        style = NacreTheme.type.body,
                        color = colors.label2,
                        modifier = Modifier.padding(vertical = NacreSpace.s),
                    )
                }
            }
            AmContextMenu(
                visible = true,
                onDismissRequest = {},
                items = listOf(
                    AmContextItem(label = "Play Next", icon = GenIcons.Rounded.PlaylistAdd, onClick = {}, group = 0),
                    AmContextItem(label = "Add to Queue", icon = GenIcons.Rounded.ListMusic, onClick = {}, group = 0),
                    AmContextItem(label = "Like", icon = GenIcons.Rounded.FavoriteBorder, onClick = {}, group = 1),
                    AmContextItem(label = "Share", icon = GenIcons.Rounded.Share, onClick = {}, group = 1),
                    AmContextItem(label = "Remove", icon = GenIcons.Rounded.DeleteOutline, onClick = {}, destructive = true, group = 2),
                ),
                header = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(NacreSpace.m),
                    ) {
                        AmArtwork(bitmap = null, modifier = Modifier.size(40.dp), cornerRadius = 6.dp)
                        Column {
                            Text("Nacre Theme", style = NacreTheme.type.subheadEmphasized, color = colors.label)
                            Text("Beta Plus", style = NacreTheme.type.footnote, color = colors.label2)
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun PageStageAndFeedback() {
    // Stage playback: clear glass controls over dark artwork-like colour.
    Box(
        modifier = Modifier
            .padding(horizontal = NacreSpace.screenH, vertical = NacreSpace.s)
            .fillMaxWidth()
            .height(290.dp)
            .clip(RoundedCornerShape(26.dp)),
    ) {
        AmGlassScope(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color(0xFF6A2D3F), Color(0xFF14141A)))),
            )
            Box(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.align(Alignment.TopCenter).padding(NacreSpace.l),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(NacreSpace.l),
                ) {
                    AmBars()
                    AmBars(animating = false)
                    AmProgressLine(
                        progress = 0.6f,
                        modifier = Modifier.width(120.dp),
                        track = Color.White.copy(alpha = 0.2f),
                    )
                }
                Column(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(NacreSpace.xl),
                ) {
                    AmScrubber(
                        position = 0.35f,
                        onSeek = {},
                        elapsed = "1:12",
                        remaining = "-2:05",
                        onStage = true,
                    )
                    Spacer(Modifier.height(NacreSpace.s))
                    AmTransport(isPlaying = true, onPlayPause = {}, onPrevious = {}, onNext = {})
                }
            }
        }
    }
    Box(modifier = Modifier.padding(horizontal = NacreSpace.screenH, vertical = NacreSpace.s)) {
        AmSnackbar(
            message = AmSnackbarMessage(text = "Added to queue", actionLabel = "Undo"),
            onAction = {},
        )
    }
    Box(modifier = Modifier.fillMaxWidth().height(210.dp)) {
        AmEmptyState(
            icon = GenIcons.Rounded.Search,
            title = "No results",
            message = "Try another search.",
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun PageButtonsAndInputs() {
    Column(modifier = Modifier.padding(horizontal = NacreSpace.screenH)) {
        AmPlaySplit(onPlay = {}, onShuffle = {}, onMore = {})
        Spacer(Modifier.height(NacreSpace.m))
        Row(horizontalArrangement = Arrangement.spacedBy(NacreSpace.s)) {
            AmButton(text = "Filled", onClick = {}, modifier = Modifier.weight(1f))
            AmButton(text = "Tinted", onClick = {}, modifier = Modifier.weight(1f), kind = AmButtonKind.Tinted)
            AmButton(text = "Plain", onClick = {}, modifier = Modifier.weight(1f), kind = AmButtonKind.Plain)
        }
        Spacer(Modifier.height(NacreSpace.m))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(NacreSpace.xs)) {
            AmIconButton(icon = GenIcons.Rounded.PlayArrow, contentDescription = "Play", onClick = {})
            AmIconButton(icon = GenIcons.Rounded.Heart, contentDescription = "Like", onClick = {})
            AmChip(text = "All", selected = true, onClick = {})
            AmChip(text = "Songs", selected = false, onClick = {})
            Spacer(Modifier.weight(1f))
            AmMoveHandle()
        }
        Spacer(Modifier.height(NacreSpace.l))
        AmSearchField(query = "", onQueryChange = {}, placeholder = "Search songs")
        Spacer(Modifier.height(NacreSpace.m))
        AmSegmented(options = listOf("Songs", "Albums", "Artists"), selectedIndex = 0, onSelect = {})
        Spacer(Modifier.height(NacreSpace.m))
        AmSlider(value = 0.6f, onValueChange = {}, description = "Volume")
    }
}

@Composable
private fun PageSheet() {
    Box(
        modifier = Modifier
            .padding(horizontal = 12.dp, vertical = NacreSpace.s)
            .fillMaxWidth()
            .height(460.dp)
            .clip(RoundedCornerShape(26.dp)),
    ) {
        AmGlassScope(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize().background(NacreTheme.colors.bgGrouped))
            AmSheet(onDismissRequest = {}, detent = AmSheetDetent.Large) {
                AmSheetHeader(
                    title = "Sleep Timer",
                    subtitle = "Stops playback when the time ends",
                    onClose = {},
                )
                AmSheetActionRow(
                    label = "15 minutes",
                    onClick = {},
                    icon = GenIcons.Rounded.Bedtime,
                    trailingText = "On",
                )
                AmSheetActionRow(label = "30 minutes", onClick = {}, icon = GenIcons.Rounded.Bedtime)
                AmGroupDivider()
                AmSheetActionRow(
                    label = "Cancel timer",
                    onClick = {},
                    icon = GenIcons.Rounded.Close,
                    destructive = true,
                    showChevron = false,
                )
            }
        }
    }
}

@Composable
private fun PageSplash() {
    Box(
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .height(560.dp)
            .clip(RoundedCornerShape(26.dp)),
    ) {
        SplashScreen()
    }
}
