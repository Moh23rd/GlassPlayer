package app.nacre.player.ui

import app.nacre.player.ui.icons.Lucide as Icons

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import app.nacre.player.ux.NavLayout
import app.nacre.player.ux.UxSettingsStore
import app.nacre.player.ux.isSplitLayout
import app.nacre.player.ux.resolveNavLayout
import app.nacre.player.ux.sidebarWidthDp
import dev.supergooey.materialglass.components.GlassHorizontalFloatingToolbar
import dev.supergooey.materialglass.components.GlassToolbarItem
import dev.supergooey.materialglass.glass.GlassScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Which full-screen overlay sits above the tabs, if any. */
private enum class Overlay { None, NowPlaying, Lyrics, Settings, Stats, Recap, DailyMix, YourMix }

/**
 * The app shell: Home, Search and Library tabs in a floating glass tab bar
 * ([GlassHorizontalFloatingToolbar] with a [GlassToolbarItem] per tab and a
 * sliding selection pill), a persistent mini-player above the bar, the Now
 * Playing, Lyrics, Settings, Listening stats, Recap, Daily Mix and Your Mix
 * overlays, and a right-hand shortcuts sidebar.
 *
 * The shell owns the library load (one MediaStore read, kept in
 * [LibraryCache]) and the overlay/tab state. Glass lives on the fixed
 * floating controls only: the tab bar, the sidebar/settings buttons in each
 * tab header, the shortcuts button, the "Play all / Shuffle all" split
 * buttons, the sort menu, the overlay top bars, the Now Playing media
 * controls and the mini-player's play/next buttons. The mini-player pill, the
 * sidebar and the scrolling lists are plain Material on the calm backdrop.
 * The mini-player slides and fades in when a song starts, and the sidebar
 * slides in from the right.
 *
 * Tab visibility and order come from Settings → Appearance → App shell, and
 * the shortcuts sidebar mirrors the visible tabs plus every Library section.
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
    val tabStateHolder = rememberSaveableStateHolder()

    // Read the live settings state, so changes in Settings apply at once.
    val visibleTabs = sanitizeTabs(AppSettings.visibleTabsState).ifEmpty { DEFAULT_TABS }
    val defaultTab = resolveDefaultTab(AppSettings.defaultTabState, visibleTabs)
    var currentTab by rememberSaveable { mutableStateOf(defaultTab) }
    var librarySection by remember { mutableStateOf(LibrarySection.Songs) }
    var detail by remember { mutableStateOf<LibraryDetail?>(null) }
    var detailFromTab by remember { mutableStateOf(AppTab.Library) }
    var overlay by rememberSaveable { mutableStateOf(Overlay.None) }
    var recapPeriod by remember { mutableStateOf<RecapPeriod?>(null) }
    var sidebarOpen by remember { mutableStateOf(false) }
    var eqPlaylistId by remember { mutableStateOf<String?>(null) }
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
    BackHandler(enabled = overlay == Overlay.None && sidebarOpen) { sidebarOpen = false }
    BackHandler(enabled = overlay == Overlay.None && !sidebarOpen && detail != null) { closeDetail() }
    BackHandler(enabled = overlay == Overlay.None && !sidebarOpen && detail == null && currentTab != defaultTab) {
        currentTab = defaultTab
    }
    BackHandler(enabled = overlay == Overlay.None && eqPlaylistId != null) { eqPlaylistId = null }

    val onOpenSidebar: (() -> Unit)? = if (AppSettings.sidebarShortcutsState) {
        { sidebarOpen = true }
    } else {
        null
    }

    val ui = UxSettingsStore.settings
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val widthDp = maxWidth.value
        val navLayout = resolveNavLayout(ui.navLayout, widthDp)
        val splitNow = isSplitLayout(widthDp) && (overlay == Overlay.NowPlaying || overlay == Overlay.Lyrics)
        val navCorner = ui.navBarCorner.radiusDp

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
                    cornerDp = navCorner,
                    visibleTabs = visibleTabs,
                    currentTab = currentTab,
                    onOpenTab = { tab ->
                        currentTab = tab
                        detail = null
                    },
                    onOpenSettings = { overlay = Overlay.Settings },
                )
            }
            if (navLayout == NavLayout.Sidebar) {
                SidebarPane(
                    widthDp = sidebarWidthDp(widthDp),
                    cornerDp = navCorner,
                    visibleTabs = visibleTabs,
                    currentTab = currentTab,
                    hasTrack = player.currentTrack != null,
                    onOpenTab = { tab ->
                        currentTab = tab
                        detail = null
                    },
                    onOpenNowPlaying = { overlay = Overlay.NowPlaying },
                    onOpenSettings = { overlay = Overlay.Settings },
                )
            }
            // The shell (tabs, mini-player, navigation bar) lives in one glass scope.
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
        GlassScope(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize()) {
                CalmBackdrop(Modifier.matchParentSize())

                Column(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        val activeDetail = detail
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
                                onOpenSidebar = onOpenSidebar,
                                onOpenPlaylistEq = { id -> eqPlaylistId = id },
                            )

                            currentTab == AppTab.Home -> HomeTab(
                                controller = player,
                                tracks = tracks,
                                loading = loading,
                                hasPermission = hasPermission,
                                denied = denied,
                                onOpenNowPlaying = { overlay = Overlay.NowPlaying },
                                onOpenSettings = { overlay = Overlay.Settings },
                                onOpenSidebar = onOpenSidebar,
                                onOpenSearch = { currentTab = AppTab.Search },
                                onOpenSection = { section ->
                                    librarySection = section
                                    currentTab = AppTab.Library
                                },
                                onOpenLiked = { openDetail(LibraryDetail.Liked, AppTab.Home) },
                                onOpenAlbum = { key -> openDetail(LibraryDetail.Album(key), AppTab.Home) },
                                onOpenStats = { overlay = Overlay.Stats },
                                onOpenDailyMix = { overlay = Overlay.DailyMix },
                                onOpenYourMix = { overlay = Overlay.YourMix },
                                onRequestPermission = requestPermission,
                                onOpenAppSettings = { openAppSettings(context) },
                            )

                            currentTab == AppTab.Search -> tabStateHolder.SaveableStateProvider("tab-search") {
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
                                    onOpenSidebar = onOpenSidebar,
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
                                onOpenSidebar = onOpenSidebar,
                                onRequestPermission = requestPermission,
                                onOpenAppSettings = { openAppSettings(context) },
                            )
                        }
                    }

                    // The mini-player slides and fades in when a song starts, and out when the queue is cleared.
                    MiniPlayerVisibility(
                        visible = player.currentTrack != null,
                        modifier = if (navLayout == NavLayout.BottomBar) {
                            Modifier
                        } else {
                            Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                        },
                    ) {
                        MiniPlayer(
                            controller = player,
                            onOpenNowPlaying = { overlay = Overlay.NowPlaying },
                        )
                    }

                    if (navLayout == NavLayout.BottomBar) {
                        // The glass tab bar floats directly over the backdrop, above
                        // the system navigation bar. Labels scale with the system font
                        // while they fit the fixed 48 dp items; at larger font scales
                        // the bar switches to icons and a selected dot so nothing clips.
                        val fontScale = LocalDensity.current.fontScale
                        val showTabLabels = fontScale <= 1.15f
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.navigationBars)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            GlassHorizontalFloatingToolbar(
                                showFab = false,
                                onFabClick = {},
                                fabIcon = {},
                            ) {
                                visibleTabs.forEach { tab ->
                                    GlassToolbarItem(
                                        selected = currentTab == tab && detail == null,
                                        onClick = {
                                            currentTab = tab
                                            detail = null
                                        },
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center,
                                        ) {
                                            Icon(
                                                imageVector = tab.icon(),
                                                contentDescription = if (showTabLabels) null else tab.label,
                                                modifier = Modifier.size(NacreIconSize.large),
                                            )
                                            if (showTabLabels) {
                                                Text(
                                                    text = tab.label,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.sp, lineHeight = 12.sp),
                                                    maxLines = 1,
                                                    softWrap = false,
                                                )
                                            } else if (currentTab == tab && detail == null) {
                                                Spacer(Modifier.height(3.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .size(4.dp)
                                                        .background(MaterialTheme.colorScheme.onPrimary, CircleShape),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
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

        // Sidebar: plain Material, above the shell and below the overlays.
        if (sidebarOpen) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable(onClick = { sidebarOpen = false }),
            )
        }
        SidebarVisibility(
            visible = sidebarOpen,
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            SidebarPanel(
                visibleTabs = visibleTabs,
                currentTab = currentTab,
                currentSection = librarySection,
                hasTrack = player.currentTrack != null,
                onOpenTab = { tab ->
                    currentTab = tab
                    detail = null
                    sidebarOpen = false
                },
                onOpenSection = { section ->
                    librarySection = section
                    currentTab = AppTab.Library
                    detail = null
                    sidebarOpen = false
                },
                onOpenNowPlaying = {
                    sidebarOpen = false
                    overlay = Overlay.NowPlaying
                },
                onOpenSettings = {
                    sidebarOpen = false
                    overlay = Overlay.Settings
                },
                onDismiss = { sidebarOpen = false },
            )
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
                            )
                        } else if (overlay == Overlay.Lyrics) {
                            LyricsScreen(controller = player, onBack = { overlay = Overlay.NowPlaying })
                        }
                    }
                }
            }
        }

        // On narrow screens every overlay fades in above the shell with its own
        // glass scope. Reduced motion removes the fade entirely.
        if (!splitNow) {
            val reduced = rememberReducedMotion()
            Crossfade(
                targetState = overlay,
                animationSpec = tween(durationMillis = if (reduced) 0 else 220),
                label = "overlay",
            ) { target ->
                when (target) {
                    Overlay.None -> Unit
                    Overlay.NowPlaying -> NowPlayingScreen(
                        controller = player,
                        onBack = { overlay = Overlay.None },
                        onOpenLyrics = { overlay = Overlay.Lyrics },
                    )
                    Overlay.Lyrics -> LyricsScreen(
                        controller = player,
                        onBack = { overlay = Overlay.NowPlaying },
                    )
                    Overlay.Settings -> SettingsScreen(
                        controller = player,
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
    }
}

/** The icon of a tab in the bottom bar and the shortcuts sidebar. */
fun AppTab.icon(): ImageVector = when (this) {
    AppTab.Home -> Icons.Rounded.Home
    AppTab.Search -> Icons.Rounded.Search
    AppTab.Library -> Icons.Rounded.LibraryMusic
}

/** The icon of a Library section in the shortcuts sidebar. */
fun LibrarySection.icon(): ImageVector = when (this) {
    LibrarySection.Songs -> Icons.Rounded.LibraryMusic
    LibrarySection.Albums -> Icons.Rounded.Album
    LibrarySection.Artists -> Icons.Rounded.Person
    LibrarySection.Genres -> Icons.Rounded.Category
    LibrarySection.Folders -> Icons.Rounded.Folder
    LibrarySection.Liked -> Icons.Rounded.FavoriteBorder
    LibrarySection.Playlists -> Icons.Rounded.PlaylistPlay
}
