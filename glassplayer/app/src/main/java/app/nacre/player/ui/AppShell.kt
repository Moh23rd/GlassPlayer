package app.nacre.player.ui

import app.nacre.player.ui.icons.GenIcons as Icons

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.nacre.player.artwork.ArtThemeSession
import app.nacre.player.artwork.ArtworkFolderScanner
import app.nacre.player.info.PerfCounter
import app.nacre.player.info.PerfMetric
import app.nacre.player.info.PerformanceRecorder
import app.nacre.player.library.LibraryCache
import app.nacre.player.library.LibraryEvents
import app.nacre.player.library.LibrarySection
import app.nacre.player.library.MediaStoreSource
import app.nacre.player.lyrics.LyricsFolderScanner
import app.nacre.player.playback.LoudnessAnalysis
import app.nacre.player.player.PlayerController
import app.nacre.player.playlist.PlaylistStore
import app.nacre.player.settings.AppSettings
import app.nacre.player.shell.AppTab
import app.nacre.player.shell.DEFAULT_TABS
import app.nacre.player.shell.resolveDefaultTab
import app.nacre.player.shell.sanitizeTabs
import app.nacre.player.stats.RecapPeriod
import app.nacre.player.ui.components.AmGlassScope
import app.nacre.player.ui.home.HomeScreen
import app.nacre.player.ui.shell.AmChrome
import app.nacre.player.ui.shell.AmPlayerChrome
import app.nacre.player.ui.shell.rememberChromeCollapse
import app.nacre.player.ux.NavLayout
import app.nacre.player.ux.UxSettingsStore
import app.nacre.player.ux.isSplitLayout
import app.nacre.player.ux.resolveNavLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Which full-screen overlay sits above the tabs, if any. */
private enum class Overlay { None, NowPlaying, Lyrics, Settings, Stats, Recap, DailyMix, YourMix }

/** One page of the shell's content area: a tab, or a detail opened from it. */
private data class ShellPage(val tab: AppTab, val detail: LibraryDetail?)

/**
 * The app shell: Home, Search and Library tabs under the floating glass
 * bottom chrome ([AmPlayerChrome]: the glass mini-player bar above the glass
 * tab pill and the round Search button), the wide-screen navigation rail, and
 * the Now Playing, Lyrics, Settings, Listening stats, Recap, Daily Mix and
 * Your Mix overlays.
 *
 * The shell owns the library load (one MediaStore read, kept in
 * [LibraryCache]) and the overlay/tab state. Home and Library pages scroll
 * edge to edge behind their floating top bar ([PageTopBar]), whose progressive
 * blur keeps the status bar readable as content passes under it, on the plain
 * page surface like Settings (Search keeps the dotted Nacre backdrop). Glass
 * lives on the fixed floating controls only: the navigation bar, the top-bar
 * buttons, the "Play all / Shuffle all" split button, the sort menu and the
 * Now Playing media controls. The scrolling lists are plain Material.
 *
 * The bottom chrome floats over the content and hides while an overlay or the
 * playlist equaliser sheet is open. It slides down to the collapsed state
 * while the content scrolls forward and returns when the content scrolls back
 * ([rememberChromeCollapse]). Tapping the mini-player opens Now Playing. Tab
 * visibility and order come from Settings → Appearance → App shell. Library opens on its home page (category list and recently added
 * grid); a section ([librarySection]) opens its own page with a back button.
 * The shell loads the library again when [LibraryEvents] asks for it (after
 * the metadata editor saved tags or the duplicate finder removed files) and
 * scans the chosen `.lrc` folder when the library loads and Lyric files
 * auto-scan is on.
 */
@Composable
fun AppShell(player: PlayerController) {
    val context = LocalContext.current
    val notify = rememberNotifier()
    val scope = rememberCoroutineScope()
    val reduced = rememberReducedMotion()
    val tabStateHolder = rememberSaveableStateHolder()

    // Read the live settings state, so changes in Settings apply at once.
    val visibleTabs = sanitizeTabs(AppSettings.visibleTabsState).ifEmpty { DEFAULT_TABS }
    // The tab pill holds Home and Library; Search is the separate circle. When
    // Search is the only visible tab it moves into the pill instead.
    val contentTabs = visibleTabs.filter { it != AppTab.Search }.ifEmpty { visibleTabs }
    val showSearchCircle = AppTab.Search in visibleTabs && AppTab.Search !in contentTabs
    val defaultTab = resolveDefaultTab(AppSettings.defaultTabState, visibleTabs)
    var currentTab by rememberSaveable { mutableStateOf(defaultTab) }
    var librarySection by remember { mutableStateOf<LibrarySection?>(null) }
    var detail by remember { mutableStateOf<LibraryDetail?>(null) }
    var detailFromTab by remember { mutableStateOf(AppTab.Library) }
    var overlay by rememberSaveable { mutableStateOf(Overlay.None) }
    var recapPeriod by remember { mutableStateOf<RecapPeriod?>(null) }
    var eqPlaylistId by remember { mutableStateOf<String?>(null) }
    var showSetupWizard by remember { mutableStateOf(false) }
    // The floating bottom chrome slides down a little while the content
    // scrolls forward and returns when the content scrolls back.
    val chrome = rememberChromeCollapse()
    var hasPermission by remember { mutableStateOf(MediaStoreSource.hasPermission(context)) }
    var denied by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var tracks by remember { mutableStateOf(LibraryCache.tracks) }

    // If the current tab was hidden in Settings, fall back to the default tab.
    LaunchedEffect(visibleTabs, defaultTab) {
        if (currentTab !in visibleTabs) {
            currentTab = defaultTab
            detail = null
        }
    }

    // A new tab, detail screen or library section starts with the chrome at rest.
    LaunchedEffect(currentTab, detail, librarySection) { chrome.reset() }

    val loadLibrary: () -> Unit = {
        val granted = MediaStoreSource.hasPermission(context)
        hasPermission = granted
        if (!granted) {
            tracks = emptyList()
            LibraryCache.tracks = emptyList()
        } else if (!loading) {
            loading = true
            scope.launch {
                val started = System.nanoTime()
                try {
                    // The MediaStore query and per-file tag reads are blocking;
                    // keep them off the main thread so a large library cannot freeze the UI.
                    val fresh = withContext(Dispatchers.IO) { MediaStoreSource.load(context) }
                    LibraryCache.tracks = fresh
                    tracks = fresh
                    LoudnessAnalysis.notifyLibraryLoaded()
                } catch (_: Exception) {
                    notify("Could not read your music")
                } finally {
                    loading = false
                    PerformanceRecorder.record(PerfMetric.LibraryLoad, (System.nanoTime() - started) / 1_000_000.0)
                    PerformanceRecorder.increment(PerfCounter.LibraryLoads)
                }
            }
        }
    }

    // Load the library again when a tool changes files (metadata editor, duplicates).
    val reloadToken = LibraryEvents.reloadToken
    LaunchedEffect(reloadToken) {
        if (reloadToken > 0) loadLibrary()
    }

    // Scan the chosen lyrics folder for .lrc files when the library loads.
    val lrcAutoScan = AppSettings.lrcAutoScanState
    val lrcFolder = AppSettings.lrcFolderUriState
    LaunchedEffect(tracks, lrcAutoScan, lrcFolder) {
        if (lrcAutoScan && lrcFolder.isNotEmpty() && tracks.isNotEmpty()) {
            LyricsFolderScanner.scan(context, lrcFolder, tracks)
        }
    }

    // Scan the chosen artwork folder for folder covers and local artist images.
    val artworkFolder = AppSettings.artworkSettingsState.artworkFolderUri
    LaunchedEffect(artworkFolder) {
        ArtworkFolderScanner.scan(context, artworkFolder)
    }

    // Extract (or reuse) the current song's cover-art palette for the app and Now Playing colours.
    val currentTrack = player.currentTrack
    val paletteAccuracy = AppSettings.paletteAccuracyState
    val artworkSettings = AppSettings.artworkSettingsState
    val artworkScanIndex = ArtworkFolderScanner.index
    var lastPaletteArtworkKey by remember { mutableStateOf("") }
    LaunchedEffect(
        currentTrack?.uri,
        currentTrack?.fileModifiedSec,
        artworkFolder,
        paletteAccuracy,
        artworkSettings.embedded,
        artworkSettings.folderCovers,
        artworkSettings.artistImages,
        artworkScanIndex,
    ) {
        val track = currentTrack
        if (track != null) {
            val sourceKey = listOf(
                track.uri,
                track.fileModifiedSec,
                artworkSettings.embedded,
                artworkSettings.folderCovers,
                artworkSettings.artistImages,
                artworkScanIndex,
            ).joinToString("|")
            if (lastPaletteArtworkKey.isNotEmpty() && lastPaletteArtworkKey != sourceKey) {
                // Artwork sources or the folder scan changed: drop this song's old
                // cached palette so the new cover art is used.
                AppSettings.setArtPaletteEntries(
                    context,
                    AppSettings.artPaletteEntriesState.filterNot {
                        it.key == track.uri && it.modified == track.fileModifiedSec
                    },
                )
            }
            lastPaletteArtworkKey = sourceKey
            ArtThemeSession.load(context, track)
        } else {
            lastPaletteArtworkKey = ""
            ArtThemeSession.clear()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPermission = granted
        denied = !granted
        if (granted) loadLibrary()
    }
    val requestPermission: () -> Unit = { permissionLauncher.launch(Manifest.permission.READ_MEDIA_AUDIO) }

    // Ask for permission at start, and refresh when the app comes back to the front.
    LaunchedEffect(Unit) {
        if (!MediaStoreSource.hasPermission(context)) {
            requestPermission()
        }
        loadLibrary()
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = MediaStoreSource.hasPermission(context)
                if (granted) {
                    if ((!hasPermission || tracks.isEmpty()) && !loading) loadLibrary()
                    denied = false
                } else if (hasPermission || tracks.isNotEmpty()) {
                    // Music access was revoked in system settings: drop the
                    // cached songs and show the access state again.
                    hasPermission = false
                    tracks = emptyList()
                    LibraryCache.tracks = emptyList()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Keep the mini-player's progress bar moving while a song plays.
    val playing = player.isPlaying
    LaunchedEffect(playing) {
        while (playing) {
            player.refreshProgress()
            delay(250)
        }
    }

    val openDetail: (LibraryDetail, AppTab) -> Unit = { target, from ->
        detail = target
        detailFromTab = from
    }

    // An artist name on Now Playing or Lyrics opens the artist page in the tab
    // the listener came from.
    val openArtistFromOverlay: (String) -> Unit = { name ->
        overlay = Overlay.None
        openDetail(LibraryDetail.Artist(name), currentTab)
    }

    val closeDetail: () -> Unit = {
        val current = detail
        if (current is LibraryDetail.Folder && current.path.isNotEmpty()) {
            val parent = current.path.substringBeforeLast('/', "")
            detail = LibraryDetail.Folder(parent)
            librarySection = LibrarySection.Folders
        } else {
            detail = null
            currentTab = detailFromTab
        }
    }

    // System back: close overlays first, then the detail screen, then return to the default tab.
    BackHandler(enabled = overlay != Overlay.None) {
        overlay = when (overlay) {
            Overlay.Lyrics -> Overlay.NowPlaying
            Overlay.Recap -> Overlay.Stats
            else -> Overlay.None
        }
    }
    BackHandler(enabled = overlay == Overlay.None && detail != null) { closeDetail() }
    BackHandler(enabled = overlay == Overlay.None && detail == null && currentTab != defaultTab) {
        currentTab = defaultTab
    }
    BackHandler(
        enabled = overlay == Overlay.None && detail == null &&
            currentTab == AppTab.Library && librarySection != null,
    ) {
        librarySection = null
    }
    BackHandler(enabled = overlay == Overlay.None && eqPlaylistId != null) { eqPlaylistId = null }

    val ui = UxSettingsStore.settings
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val widthDp = maxWidth.value
        val navLayout = resolveNavLayout(ui.navLayout, widthDp)
        val splitNow = isSplitLayout(widthDp) && (overlay == Overlay.NowPlaying || overlay == Overlay.Lyrics)
        // Space the scrolling content keeps free below its last row for the
        // floating chrome: the bars, their gaps and the bottom margin, plus the
        // system navigation bar. The mini-player row counts only while a song
        // is loaded; the inset glides between the two heights.
        val density = LocalDensity.current
        val navInsetDp = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
        val shellBottomInset by animateDpAsState(
            targetValue = navInsetDp + AmChrome.contentInset(hasTrack = player.currentTrack != null),
            animationSpec = NacreSpring.gentle(reduced),
            label = "shellBottomInset",
        )
        val statusTopDp = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
        val shellTopInset = statusTopDp + ShellTopDefaults.ContentHeight

        // Tell the window's single bar-colour owner when a single-pane dark
        // stage covers the shell. In the split-pane layout the light shell
        // keeps theme polarity, so bar icons stay readable over it.
        SideEffect {
            SystemBarsState.darkStage =
                (overlay == Overlay.NowPlaying || overlay == Overlay.Lyrics) && !splitNow
        }
        DisposableEffect(Unit) {
            onDispose { SystemBarsState.darkStage = false }
        }

        Row(modifier = Modifier.fillMaxSize()) {
            if (navLayout == NavLayout.NavigationRail) {
                NavigationRailPane(
                    visibleTabs = visibleTabs,
                    currentTab = currentTab,
                    onOpenTab = { tab ->
                        currentTab = tab
                        detail = null
                        if (tab == AppTab.Library) librarySection = null
                    },
                    onOpenSettings = { overlay = Overlay.Settings },
                )
            }
            // The shell (tabs, mini-player, navigation bar) lives in one glass scope.
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
        AmGlassScope(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Home and Library sit on the plain page surface, like Settings;
                // the Search tab keeps the dotted Nacre backdrop.
                if (detail == null && currentTab == AppTab.Search) {
                    CalmBackdrop(Modifier.matchParentSize())
                } else {
                    PlainPageBackdrop(Modifier.matchParentSize())
                }

                CompositionLocalProvider(
                    LocalShellBottomInset provides shellBottomInset,
                    LocalShellTopInset provides shellTopInset,
                ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .nestedScroll(chrome.connection),
                    ) {
                        AnimatedContent(
                            targetState = ShellPage(currentTab, detail),
                            contentKey = { page -> page.detail?.let { "detail:$it" } ?: "tab:${page.tab.name}" },
                            transitionSpec = {
                                if (reduced) {
                                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                } else {
                                    val opening = initialState.detail == null && targetState.detail != null
                                    val closing = initialState.detail != null && targetState.detail == null
                                    val nested = initialState.detail != null && targetState.detail != null
                                    val forward = targetState.tab.ordinal >= initialState.tab.ordinal
                                    // A detail slides in from the trailing edge and leaves the same way;
                                    // tabs cross-slide a short step in the direction of travel.
                                    val enter = when {
                                        opening -> fadeIn(NacreTween.page()) + slideInHorizontally(NacreTween.page()) { it / 12 }
                                        closing -> fadeIn(NacreTween.page()) + slideInHorizontally(NacreTween.page()) { -it / 16 }
                                        nested -> fadeIn(NacreTween.page())
                                        forward -> fadeIn(NacreTween.page()) + slideInHorizontally(NacreTween.page()) { it / 18 }
                                        else -> fadeIn(NacreTween.page()) + slideInHorizontally(NacreTween.page()) { -it / 18 }
                                    }
                                    enter togetherWith fadeOut(NacreTween.exit())
                                }
                            },
                            label = "shellPage",
                            modifier = Modifier.fillMaxSize(),
                        ) { page ->
                            val activeDetail = page.detail
                            when {
                                activeDetail != null -> LibraryDetailScreen(
                                    controller = player,
                                    tracks = tracks,
                                    detail = activeDetail,
                                    applyFilters = detailFromTab == AppTab.Library,
                                    onBack = closeDetail,
                                    onOpenDetail = { next -> detail = next },
                                    onOpenNowPlaying = { overlay = Overlay.NowPlaying },
                                    onOpenSettings = { overlay = Overlay.Settings },
                                    onOpenPlaylistEq = { id -> eqPlaylistId = id },
                                    onOpenArtist = { name -> detail = LibraryDetail.Artist(name) },
                                )

                                page.tab == AppTab.Home -> HomeScreen(
                                    controller = player,
                                    tracks = tracks,
                                    loading = loading,
                                    hasPermission = hasPermission,
                                    denied = denied,
                                    onOpenNowPlaying = { overlay = Overlay.NowPlaying },
                                    onOpenSettings = { overlay = Overlay.Settings },
                                    onOpenSection = { section ->
                                        librarySection = section
                                        currentTab = AppTab.Library
                                    },
                                    onOpenStats = { overlay = Overlay.Stats },
                                    onOpenRecap = { period ->
                                        recapPeriod = period
                                        overlay = Overlay.Recap
                                    },
                                    onOpenDailyMix = { overlay = Overlay.DailyMix },
                                    onOpenYourMix = { overlay = Overlay.YourMix },
                                    onRequestPermission = requestPermission,
                                    onOpenAppSettings = { openAppSettings(context) },
                                    onOpenSetupWizard = { showSetupWizard = true },
                                    onRescan = { loadLibrary() },
                                )

                                page.tab == AppTab.Search -> tabStateHolder.SaveableStateProvider("tab-search") {
                                    SearchTab(
                                        controller = player,
                                        tracks = tracks,
                                        playlists = PlaylistStore.playlists,
                                        smartPlaylists = PlaylistStore.smartPlaylists,
                                        loading = loading,
                                        hasPermission = hasPermission,
                                        denied = denied,
                                        onOpenNowPlaying = { overlay = Overlay.NowPlaying },
                                        onOpenSettings = { overlay = Overlay.Settings },
                                            onOpenAlbum = { key -> openDetail(LibraryDetail.Album(key), AppTab.Search) },
                                        onOpenArtist = { name -> openDetail(LibraryDetail.Artist(name), AppTab.Search) },
                                        onOpenGenre = { name -> openDetail(LibraryDetail.Genre(name), AppTab.Search) },
                                        onOpenPlaylist = { id -> openDetail(LibraryDetail.Playlist(id), AppTab.Search) },
                                        onOpenSmartPlaylist = { id -> openDetail(LibraryDetail.SmartPlaylist(id), AppTab.Search) },
                                        onRequestPermission = requestPermission,
                                        onOpenAppSettings = { openAppSettings(context) },
                                    )
                                }

                                else -> LibraryTab(
                                    controller = player,
                                    tracks = tracks,
                                    loading = loading,
                                    hasPermission = hasPermission,
                                    denied = denied,
                                    section = librarySection,
                                    onSectionChange = { librarySection = it },
                                    onOpenDetail = { target -> openDetail(target, AppTab.Library) },
                                    onOpenNowPlaying = { overlay = Overlay.NowPlaying },
                                    onOpenSettings = { overlay = Overlay.Settings },
                                    onRequestPermission = requestPermission,
                                    onOpenAppSettings = { openAppSettings(context) },
                                )
                            }
                        }
                    }

                    if (navLayout != NavLayout.BottomBar) {
                        // The navigation rail layout keeps its own navigation
                        // and shows the glass mini-player at the bottom.
                        ShellMiniPlayer(
                            controller = player,
                            onOpenNowPlaying = { overlay = Overlay.NowPlaying },
                            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                        )
                    }
                }
                }

                if (navLayout == NavLayout.BottomBar) {
                    // The floating glass bottom chrome: the mini-player bar, the
                    // tab pill and the Search circle. It floats over the content,
                    // slides down while the content scrolls forward, and hides
                    // while an overlay or the playlist equaliser sheet is open.
                    AmPlayerChrome(
                        controller = player,
                        tabs = contentTabs,
                        currentTab = currentTab,
                        onSelectTab = { tab ->
                            currentTab = tab
                            detail = null
                            if (tab == AppTab.Library) librarySection = null
                        },
                        onOpenNowPlaying = { overlay = Overlay.NowPlaying },
                        showSearch = showSearchCircle,
                        collapsed = chrome.collapsed,
                        visible = overlay == Overlay.None && eqPlaylistId == null,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }

            // The playlist equaliser sheet: frosted glass in the shell's own
            // scope, so it blurs the screen behind it like the other sheets.
            val eqPlaylist = eqPlaylistId?.let { id -> PlaylistStore.playlists.firstOrNull { it.id == id } }
            if (eqPlaylist != null && overlay == Overlay.None) {
                val colours = rememberTintColours(eqPlaylist.coverColor)
                val host = remember(colours) { GlassSheetHost(this, colours) }
                CompositionLocalProvider(LocalGlassSheetHost provides host) {
                    PlaylistEqSheet(
                        controller = player,
                        playlist = eqPlaylist,
                        onDismiss = { eqPlaylistId = null },
                    )
                }
            }

        }
            }

            if (splitNow) {
                // In the split-pane layout the shell backdrop carries on across
                // the status and navigation bars, so the window keeps one
                // bar-icon polarity; the dark stage sits inside both bars.
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NacreBackdrop(Modifier.matchParentSize())
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        if (overlay == Overlay.NowPlaying) {
                            NowPlayingScreen(
                                controller = player,
                                onBack = { overlay = Overlay.None },
                                onOpenLyrics = { overlay = Overlay.Lyrics },
                                onOpenArtist = openArtistFromOverlay,
                            )
                        } else if (overlay == Overlay.Lyrics) {
                            LyricsScreen(
                                controller = player,
                                onBack = { overlay = Overlay.NowPlaying },
                                onOpenArtist = openArtistFromOverlay,
                            )
                        }
                    }
                }
            }
        }

        // On narrow screens every overlay eases in above the shell with its own
        // glass scope: a soft fade with a slight rise and zoom, so the stage
        // settles into place instead of popping. Reduced motion swaps at once.
        if (!splitNow) {
            AnimatedContent(
                targetState = overlay,
                transitionSpec = {
                    if (reduced) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        (fadeIn(NacreTween.page()) + slideInVertically(NacreTween.page()) { it / 22 } +
                            scaleIn(NacreTween.page(), initialScale = 0.985f)) togetherWith
                            (fadeOut(NacreTween.exit()) + scaleOut(NacreTween.exit(), targetScale = 0.992f))
                    }
                },
                label = "overlay",
                modifier = Modifier.fillMaxSize(),
            ) { target ->
                when (target) {
                    Overlay.None -> Unit
                    Overlay.NowPlaying -> NowPlayingScreen(
                        controller = player,
                        onBack = { overlay = Overlay.None },
                        onOpenLyrics = { overlay = Overlay.Lyrics },
                        onOpenArtist = openArtistFromOverlay,
                    )
                    Overlay.Lyrics -> LyricsScreen(
                        controller = player,
                        onBack = { overlay = Overlay.NowPlaying },
                        onOpenArtist = openArtistFromOverlay,
                    )
                    Overlay.Settings -> SettingsScreen(
                        controller = player,
                        trackCount = tracks.size,
                        backLabel = currentTab.label,
                        onBack = { overlay = Overlay.None },
                    )
                    Overlay.Stats -> StatsScreen(
                        controller = player,
                        tracks = tracks,
                        onBack = { overlay = Overlay.None },
                        onOpenRecap = { period ->
                            recapPeriod = period
                            overlay = Overlay.Recap
                        },
                        onOpenNowPlaying = { overlay = Overlay.NowPlaying },
                    )
                    Overlay.Recap -> {
                        val period = recapPeriod
                        if (period != null) {
                            RecapScreen(
                                period = period,
                                controller = player,
                                tracks = tracks,
                                onBack = { overlay = Overlay.Stats },
                                onOpenNowPlaying = { overlay = Overlay.NowPlaying },
                            )
                        }
                    }
                    Overlay.DailyMix -> DailyMixScreen(
                        controller = player,
                        tracks = tracks,
                        onBack = { overlay = Overlay.None },
                        onOpenNowPlaying = { overlay = Overlay.NowPlaying },
                    )
                    Overlay.YourMix -> YourMixScreen(
                        controller = player,
                        tracks = tracks,
                        onBack = { overlay = Overlay.None },
                        onOpenNowPlaying = { overlay = Overlay.NowPlaying },
                    )
                }
            }
        }

        // The setup wizard, opened from the empty Home page (spec 6.2).
        if (showSetupWizard) {
            SetupWizard(
                onDone = {
                    showSetupWizard = false
                    loadLibrary()
                },
            )
        }
    }
}

/** The icon of a tab in the bottom bar and the navigation rail. */
fun AppTab.icon(): ImageVector = when (this) {
    AppTab.Home -> Icons.Rounded.Home
    AppTab.Search -> Icons.Rounded.Search
    AppTab.Library -> Icons.Rounded.LibraryMusic
}

/** The icon of a Library section. */
fun LibrarySection.icon(): ImageVector = when (this) {
    LibrarySection.Songs -> Icons.Rounded.LibraryMusic
    LibrarySection.Albums -> Icons.Rounded.Album
    LibrarySection.Artists -> Icons.Rounded.Person
    LibrarySection.Genres -> Icons.Rounded.Category
    LibrarySection.Folders -> Icons.Rounded.Folder
    LibrarySection.Liked -> Icons.Rounded.FavoriteBorder
    LibrarySection.Playlists -> Icons.Rounded.PlaylistPlay
}
