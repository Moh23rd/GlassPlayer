package app.phonokeep.player.ui

import android.Manifest
import android.app.Activity
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.phonokeep.player.Brand
import app.phonokeep.player.LaunchActions
import app.phonokeep.player.data.Track
import app.phonokeep.player.diagnostics.DiagnosticSource
import app.phonokeep.player.diagnostics.DiagnosticsLog
import app.phonokeep.player.library.ArtistParsing
import app.phonokeep.player.library.LIBRARY_REFRESH_DELAY_MS
import app.phonokeep.player.library.LibraryCache
import app.phonokeep.player.library.LibraryWatcher
import app.phonokeep.player.library.MediaStoreSource
import app.phonokeep.player.library.albumKey
import app.phonokeep.player.library.batchLikeValue
import app.phonokeep.player.library.foldersToHide
import app.phonokeep.player.library.groupAlbums
import app.phonokeep.player.library.isFolderExcluded
import app.phonokeep.player.library.selectedTracks
import app.phonokeep.player.library.toggleSelected
import app.phonokeep.player.library.trackArtistLinks
import app.phonokeep.player.library.visibleTracks
import app.phonokeep.player.lyrics.LyricsFolderScanner
import app.phonokeep.player.lyrics.LyricsSource
import app.phonokeep.player.lyrics.plainText
import app.phonokeep.player.mixes.FOR_YOU_SIZE
import app.phonokeep.player.mixes.ForYouPick
import app.phonokeep.player.mixes.ForYouReason
import app.phonokeep.player.mixes.HABIT_MIX_SIZE
import app.phonokeep.player.mixes.RECOMMENDED_MIX_SIZE
import app.phonokeep.player.mixes.TasteProfile
import app.phonokeep.player.mixes.backInRotationTracks
import app.phonokeep.player.mixes.dailyMix
import app.phonokeep.player.mixes.forYouTracks
import app.phonokeep.player.mixes.freshPickTracks
import app.phonokeep.player.mixes.lovedTracks
import app.phonokeep.player.mixes.mixPeriod
import app.phonokeep.player.mixes.mixPool
import app.phonokeep.player.mixes.onRepeatTracks
import app.phonokeep.player.mixes.rotatedMix
import app.phonokeep.player.mixes.recommendedMix
import app.phonokeep.player.mixes.tasteProfile
import app.phonokeep.player.mixes.tasteStation
import app.phonokeep.player.mixes.yourMix
import app.phonokeep.player.playback.LoudnessAnalysis
import app.phonokeep.player.player.PlayerController
import app.phonokeep.player.playlist.Playlist
import app.phonokeep.player.playlist.PlaylistStore
import app.phonokeep.player.playlist.SmartPlaylist as SmartPlaylistModel
import app.phonokeep.player.settings.AppSettings
import app.phonokeep.player.settings.LikedStore
import app.phonokeep.player.mixes.MixStore
import app.phonokeep.player.stats.ListeningStats
import app.phonokeep.player.stats.StatsStore
import app.phonokeep.player.ui.glass.LocalGlassBackdrop
import app.phonokeep.player.ui.glass.rememberRuneBackdrop
import app.phonokeep.player.ui.glass.runeSource
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType
import app.phonokeep.player.update.UpdateManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Pages pushed on top of the tabs. */
sealed interface CodaDetail {
    data class Album(val key: String) : CodaDetail
    data class Artist(val name: String) : CodaDetail
    data class ArtistAlbums(val name: String) : CodaDetail
    data class Playlist(val id: String) : CodaDetail
    data class Smart(val id: String) : CodaDetail
    data class Genre(val name: String) : CodaDetail
    /** A folder page: its subfolders and songs. An empty path is the storage root. */
    data class Folder(val path: String) : CodaDetail
    data class Mix(val kind: MixKind) : CodaDetail
    data class Collection(val kind: CollectionKind) : CodaDetail
    /** The listening stats page: totals, top lists, daily chart and habits. */
    data object Stats : CodaDetail
    /** The year report page: one year of listening, month by month. */
    data object YearReport : CodaDetail
}

/** The personal mixes. Each one is built from the listening habits (see mixes/Habits.kt). */
enum class MixKind(val title: String, val subtitle: String) {
    Daily("Daily Mix", "Fresh picks every day, tuned to your taste"),
    Yours("Your Mix", "Your likes, plays and repeat favourites"),
    OnRepeat("On Repeat", "The songs you keep playing again"),
    Forgotten("Back in Rotation", "Songs you loved and have not heard in a while"),
    Loved("Loved for Good", "Songs you finish again and again"),
    Fresh("Fresh Picks", "Songs from artists you like that you have not played"),
    Recommended("Recommended for You", "Picked from your listening habits"),
}

enum class CollectionKind(val title: String) {
    Liked("Liked Songs"),
    Recent("Recently Played"),
    AllSongs("Songs"),
    TopSongs("Top Songs"),
    Albums("Albums"),
    Artists("Artists"),
    Playlists("Playlists"),
}

/** Modal sheets shown above the pages. */
sealed interface CodaSheetState {
    data class TrackMenu(val track: Track) : CodaSheetState
    data class NowPlayingMore(val track: Track) : CodaSheetState
    /** The playlist picker for one song or for a picked batch: [trackIds] are added to the chosen playlist. */
    data class AddToPlaylist(val trackIds: List<Long>) : CodaSheetState
    /** A new playlist that starts with [firstTrackIds] (empty when made from the Library page). */
    data class NewPlaylist(val firstTrackIds: List<Long>) : CodaSheetState
    data object SleepTimer : CodaSheetState
    data class LyricsSettings(val track: Track) : CodaSheetState
    /** The lyrics text editor: import, edit, shift, search, copy and save one song's lyrics. */
    data class LyricsEditor(val track: Track) : CodaSheetState
    /** The lyrics folder picker, automatic-scan switch and scan status. */
    data object LyricsFolder : CodaSheetState
    data class PlaylistMenu(val playlist: Playlist) : CodaSheetState
    data class AlbumMenu(val key: String) : CodaSheetState
    data object AccentColor : CodaSheetState
    data object Language : CodaSheetState
    data object EditProfile : CodaSheetState
    data object PlaybackTools : CodaSheetState
    data object HiddenFolders : CodaSheetState
    data object AudioOutput : CodaSheetState
    data object Backup : CodaSheetState
    data object Sound : CodaSheetState
    data class EditPlaylist(val id: String) : CodaSheetState
    data class SmartPlaylist(val id: String?) : CodaSheetState
    data class SongInfo(val track: Track) : CodaSheetState
    data class TagEditor(val track: Track) : CodaSheetState
    /** The in-app updater: check, changelog of the new version, download and install. [fromLaunch] is the update prompt shown when the app opens. */
    data class SoftwareUpdate(val fromLaunch: Boolean = false) : CodaSheetState
    /** "What's new" for the installed [version], shown once after an update. */
    data class WhatsNew(val version: String) : CodaSheetState
}

/**
 * Shared app state of the rebuilt UI: the current tab, pushed page, overlays,
 * the loaded library and the playback actions the pages call.
 */
class CodaController(
    val context: android.content.Context,
    val player: PlayerController,
    private val scope: CoroutineScope,
) {
    var tab by mutableStateOf(CodaTab.Home)
    /** Pushed pages, oldest first; the last one is on screen. Back pops one page at a time. */
    var detailStack by mutableStateOf<List<CodaDetail>>(emptyList())
    /** The page on screen, or null when a tab is showing. */
    val detail: CodaDetail? get() = detailStack.lastOrNull()
    /** Layers (Search, Settings, Now Playing) that hid when a page opened from them: Back returns to them. */
    private var returnLayers by mutableStateOf<List<ReturnLayer>>(emptyList())
    var showSearch by mutableStateOf(false)
    var showSettings by mutableStateOf(false)
    /**
     * Whether the Now Playing layer is open. It lives in [NowPlayingResume], outside this
     * controller, so rotating the phone with the player open keeps the player on screen.
     */
    var showNowPlaying: Boolean
        get() = NowPlayingResume.open
        set(value) {
            NowPlayingResume.open = value
            if (!value) NowPlayingResume.mode = NowPlayingMode.Player
        }
    var sheet by mutableStateOf<CodaSheetState?>(null)
    var searchQuery by mutableStateOf("")
    /** Every song MediaStore returned, including songs in hidden folders. */
    var allTracks by mutableStateOf(LibraryCache.tracks)
    /** The songs the pages show: all songs minus the hidden folders. */
    var tracks by mutableStateOf(LibraryCache.tracks)
    var hasPermission by mutableStateOf(MediaStoreSource.hasPermission(context))
    var denied by mutableStateOf(false)
    var loading by mutableStateOf(false)
    /** True while the user picks songs for a batch action. */
    var selecting by mutableStateOf(false)
        private set
    /** Ids of the picked songs, in the order they were picked. */
    var selectedIds by mutableStateOf<Set<Long>>(emptySet())
        private set

    /** Set by the app root: asks Android for audio access. */
    var requestPermission: () -> Unit = {}

    /** Set by the app root: asks Android for notification access (the 24-hour update reminder). */
    var requestNotificationPermission: () -> Unit = {}

    val parsing: ArtistParsing get() = AppSettings.artistParsingState
    val stats: ListeningStats get() = StatsStore.stats
    val liked: Set<Long> get() = LikedStore.ids
    val playlists: List<Playlist> get() = PlaylistStore.playlists
    val smartPlaylists: List<SmartPlaylistModel> get() = PlaylistStore.smartPlaylists

    /** True when a load ran and a reload was asked for while it ran. */
    private var reloadQueued = false

    /** The waiting auto-refresh, if one is scheduled. */
    private var refreshJob: Job? = null

    /**
     * Starts a library load in the controller's own scope, so a recomposition
     * can never cancel a load that is still running.
     */
    fun requestLibrary() {
        scope.launch { loadLibrary() }
    }

    /**
     * Reloads the library soon after a change on the phone or a return to the app.
     * A burst of MediaStore notices lands in one reload: a new ask restarts the
     * short wait, and a reload asked for during a load runs right after it.
     */
    fun refreshLibrarySoon() {
        refreshJob?.cancel()
        refreshJob = scope.launch {
            delay(LIBRARY_REFRESH_DELAY_MS)
            refreshLibrary()
        }
    }

    /**
     * Reloads the library after songs were added, removed or changed on the phone.
     * When a load is running now, the reload runs again right after it, so a
     * change that came in during the load is not lost.
     */
    fun refreshLibrary() {
        if (loading) {
            reloadQueued = true
        } else {
            scope.launch { loadLibrary() }
        }
    }

    /**
     * Reloads the library now, for pull-to-refresh, and suspends until the load is done.
     * The load runs in the controller's own scope, so leaving the page does not cancel it.
     * When a load is already running, it runs once more right after that one.
     */
    suspend fun refreshLibraryNow() {
        if (loading) {
            reloadQueued = true
        } else {
            scope.launch { loadLibrary() }.join()
        }
    }

    suspend fun loadLibrary() {
        if (loading) return
        val granted = MediaStoreSource.hasPermission(context)
        if (!granted) {
            onMain {
                hasPermission = false
                allTracks = emptyList()
                tracks = emptyList()
                LibraryCache.tracks = emptyList()
                LibraryCache.allTracks = emptyList()
                // No songs to check a restored queue against; let the player try it as saved.
                player.reconcileWithLibrary(emptyList())
            }
            return
        }
        onMain { hasPermission = true }
        loading = true
        try {
            do {
                reloadQueued = false
                val fresh = withContext(Dispatchers.IO) { MediaStoreSource.load(context) }
                // The player's MediaController and the screen state belong to the main thread. In the app
                // the load already resumes there; a Compose test resumes it on the test thread instead.
                onMain {
                    allTracks = fresh
                    LibraryCache.allTracks = fresh
                    val visible = visibleTracks(fresh, AppSettings.excludedFoldersState)
                    LibraryCache.tracks = visible
                    tracks = visible
                    // Songs that left the library while they were picked drop out of the selection.
                    if (selecting) {
                        val present = visible.mapTo(HashSet()) { it.id }
                        val kept = selectedIds.filterTo(LinkedHashSet()) { it in present }
                        if (kept.size != selectedIds.size) selectedIds = kept
                    }
                    // The restored queue can hold songs that MediaStore now lists under a new id or no longer lists.
                    player.reconcileWithLibrary(fresh)
                    LoudnessAnalysis.notifyLibraryLoaded()
                }
            } while (reloadQueued)
            // Fill in lyrics from the chosen lyrics folder when the automatic scan is on.
            val scanFolder = AppSettings.lrcFolderUriState
            if (AppSettings.lrcAutoScanState && scanFolder.isNotBlank() && tracks.isNotEmpty()) {
                scope.launch { LyricsFolderScanner.scan(context, scanFolder, tracks) }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // Keep what was loaded before. A restored queue still waiting has nothing to check against.
            onMain { player.reconcileWithLibrary(emptyList()) }
            android.util.Log.w("${Brand.NAME}Library", "Library load failed", e)
            DiagnosticsLog.record(context, DiagnosticSource.LIBRARY, "Library load failed", e)
        } finally {
            loading = false
        }
    }

    /** Runs [block] on the Android main thread at once when already there. */
    private suspend fun onMain(block: () -> Unit) {
        withContext(Dispatchers.Main.immediate) { block() }
    }

    /** Rebuilds the visible library after the hidden folders changed. */
    fun applyHiddenFolders() {
        val visible = visibleTracks(allTracks, AppSettings.excludedFoldersState)
        tracks = visible
        LibraryCache.tracks = visible
    }

    /**
     * Personal mixes are held steady for the current rotation (they turn over once a day at
     * MIX_ROTATION_HOUR local time). The mix helpers live in mixes/PersonalMixes.kt so the
     * car and voice browse tree in PlaybackService shows the same songs as the app.
     */

    /** Daily Mix of the current rotation. */
    fun dailyMixTracks(): List<Track> = rotatedMix(context, "daily", tracks, AppSettings.mixExclusionsState) {
        dailyMix(
            tracks = tracks,
            stats = stats,
            likedIds = liked,
            exclusions = AppSettings.mixExclusionsState,
            limit = 30,
        )
    }

    /** Your Mix of the current rotation. */
    fun yourMixTracks(): List<Track> = rotatedMix(context, "yours", tracks, AppSettings.mixExclusionsState) {
        yourMix(
            tracks = tracks,
            stats = stats,
            likedIds = liked,
            exclusions = AppSettings.mixExclusionsState,
            limit = 30,
        )
    }

    /** The taste learned from the current history and likes. */
    fun taste(): TasteProfile = tasteProfile(
        tracks = tracks,
        stats = stats,
        likedIds = liked,
        nowSec = System.currentTimeMillis() / 1000L,
    )

    /** The Home "Recommended for You" picks of the current rotation, with their reasons. */
    fun forYouPicks(): List<ForYouPick> {
        val period = mixPeriod()
        val exclusions = AppSettings.mixExclusionsState
        val pool = mixPool(tracks, exclusions)
        val saved = MixStore.get(context, "forYou", period)
        if (saved != null) {
            val picks = saved.split(',').mapNotNull { entry ->
                val cut = entry.indexOf(':')
                if (cut <= 0) return@mapNotNull null
                val track = pool[entry.substring(0, cut).trim().toLongOrNull() ?: return@mapNotNull null] ?: return@mapNotNull null
                val reason = ForYouReason.entries.firstOrNull { it.name == entry.substring(cut + 1).trim() } ?: return@mapNotNull null
                ForYouPick(track, reason, 0.0)
            }
            if (picks.isNotEmpty()) return picks
        }
        val fresh = forYouTracks(
            tracks = tracks,
            stats = stats,
            likedIds = liked,
            exclusions = exclusions,
            limit = FOR_YOU_SIZE,
        )
        MixStore.put(context, "forYou", period, fresh.joinToString(",") { "${it.track.id}:${it.reason.name}" })
        return fresh
    }

    /** The songs of any [MixKind] mix of the current rotation. */
    fun mixTracks(kind: MixKind): List<Track> = when (kind) {
        MixKind.Daily -> dailyMixTracks()
        MixKind.Yours -> yourMixTracks()
        MixKind.OnRepeat -> rotatedMix(context, "onRepeat", tracks, AppSettings.mixExclusionsState) { onRepeatTracks(tracks, stats, liked, AppSettings.mixExclusionsState, limit = HABIT_MIX_SIZE) }
        MixKind.Forgotten -> rotatedMix(context, "forgotten", tracks, AppSettings.mixExclusionsState) { backInRotationTracks(tracks, stats, liked, AppSettings.mixExclusionsState, limit = HABIT_MIX_SIZE) }
        MixKind.Loved -> rotatedMix(context, "loved", tracks, AppSettings.mixExclusionsState) { lovedTracks(tracks, stats, liked, AppSettings.mixExclusionsState, limit = HABIT_MIX_SIZE) }
        MixKind.Fresh -> rotatedMix(context, "fresh", tracks, AppSettings.mixExclusionsState) { freshPickTracks(tracks, stats, liked, AppSettings.mixExclusionsState, limit = HABIT_MIX_SIZE) }
        MixKind.Recommended -> rotatedMix(context, "recommended", tracks, AppSettings.mixExclusionsState) { recommendedMix(tracks, stats, liked, AppSettings.mixExclusionsState, limit = RECOMMENDED_MIX_SIZE) }
    }

    /** A station order for [list] weighted by the listener's taste: loved songs come up earlier, every song still plays. */
    fun personalStation(list: List<Track>): List<Track> = tasteStation(list, stats, liked)

    fun play(track: Track, list: List<Track> = tracks) {
        player.playTrack(track, if (list.isEmpty()) tracks else list)
    }

    fun playAll(list: List<Track>) {
        if (list.isNotEmpty()) player.playAll(list)
    }

    fun shuffle(list: List<Track>) {
        if (list.isNotEmpty()) player.shuffleAll(list)
    }

    fun toggleLike(track: Track) {
        LikedStore.toggle(context, track.id)
    }

    // --- Multi-select: pick many songs, then act on all of them at once ---------------

    /** Enters selection mode with no songs picked yet. */
    fun startSelection() {
        selectedIds = emptySet()
        selecting = true
        sheet = null
    }

    /** Leaves selection mode and clears the picked songs. */
    fun stopSelection() {
        selecting = false
        selectedIds = emptySet()
    }

    /** Picks or unpicks one song while in selection mode. */
    fun toggleSelection(id: Long) {
        if (!selecting) return
        selectedIds = toggleSelected(selectedIds, id)
    }

    /** Picks [ids] (Select all) or clears the picks when [ids] is empty (Deselect all). */
    fun setSelection(ids: Collection<Long>) {
        if (!selecting) return
        selectedIds = ids.toSet()
    }

    /** The picked songs in pick order, limited to the songs the pages show now. */
    fun pickedTracks(): List<Track> = selectedTracks(tracks, selectedIds)

    /** Appends the picked songs to the queue in pick order and leaves selection mode. */
    fun addSelectionToQueue() {
        val list = pickedTracks()
        stopSelection()
        if (list.isNotEmpty()) player.addToQueue(list)
    }

    /** Likes every picked song, or unlikes them all when every one is already liked. */
    fun likeSelection() {
        val list = pickedTracks()
        stopSelection()
        if (list.isEmpty()) return
        val like = batchLikeValue(list, liked)
        LikedStore.setLiked(context, list.map { it.id }, like)
    }

    /** Opens the playlist picker for the picked songs; they are added when a playlist is chosen. */
    fun addSelectionToPlaylist() {
        val ids = pickedTracks().map { it.id }
        if (ids.isEmpty()) {
            stopSelection()
            return
        }
        sheet = CodaSheetState.AddToPlaylist(ids)
    }

    /** Hides the folder of every picked song and leaves selection mode. */
    fun hideSelectionFolders() {
        val folders = foldersToHide(pickedTracks())
        stopSelection()
        if (folders.isEmpty()) return
        AppSettings.excludeFolders(context, folders)
        applyHiddenFolders()
        // The page of a folder that just became hidden would show "Folder not found": go up one page.
        val page = detail
        if (page is CodaDetail.Folder && isFolderExcluded(page.path, AppSettings.excludedFoldersState)) backDetail()
    }

    fun open(route: CodaDetail) {
        stopSelection()
        // A page opened from Search, Settings or Now Playing keeps that layer for Back,
        // and remembers how deep the page stack was, so Back comes home to it.
        val overlay = when {
            showSettings -> CodaOverlay.Settings
            showSearch -> CodaOverlay.Search
            showNowPlaying -> CodaOverlay.NowPlaying
            else -> null
        }
        if (overlay != null) {
            returnLayers = returnLayers + ReturnLayer(overlay, detailStack.size)
            showSearch = false
            showSettings = false
            showNowPlaying = false
            detailStack = detailStack + route
            return
        }
        showSearch = false
        showSettings = false
        if (detailStack.lastOrNull() != route) detailStack = detailStack + route
    }

    /** Leaves the top page and returns to the one below it, the layer it was opened from, or the tab. */
    fun backDetail() {
        stopSelection()
        if (detailStack.isEmpty()) return
        val next = detailStack.dropLast(1)
        detailStack = next
        val top = returnLayers.lastOrNull()
        if (top != null && top.depth == next.size) {
            returnLayers = returnLayers.dropLast(1)
            showOverlay(top.overlay)
        }
    }

    /** Shows [overlay] and hides the other layers. */
    private fun showOverlay(overlay: CodaOverlay) {
        showSearch = overlay == CodaOverlay.Search
        showSettings = overlay == CodaOverlay.Settings
        showNowPlaying = overlay == CodaOverlay.NowPlaying
    }

    /** Leaves every pushed page and returns to the tab. */
    fun clearDetail() {
        stopSelection()
        if (detailStack.isNotEmpty()) detailStack = emptyList()
        if (returnLayers.isNotEmpty()) returnLayers = emptyList()
    }

    fun openAlbum(track: Track) {
        open(CodaDetail.Album(albumKey(track)))
    }

    fun openArtist(track: Track) {
        open(CodaDetail.Artist(trackArtistLinks(track).first()))
    }

    fun startSearch(query: String = "") {
        stopSelection()
        searchQuery = query
        // Search is a full page: close whatever covered the tabs so it is never hidden behind a page.
        showSettings = false
        showNowPlaying = false
        sheet = null
        showSearch = true
        clearDetail()
    }

    fun canGoBack(): Boolean =
        sheet != null || showNowPlaying || showSettings || showSearch || selecting || detailStack.isNotEmpty() || returnLayers.isNotEmpty() || tab != CodaTab.Home

    fun back() {
        when {
            sheet != null -> sheet = null
            showNowPlaying -> showNowPlaying = false
            showSettings -> showSettings = false
            showSearch -> showSearch = false
            selecting -> stopSelection()
            detailStack.isNotEmpty() -> backDetail()
            returnLayers.isNotEmpty() -> {
                val top = returnLayers.last()
                returnLayers = returnLayers.dropLast(1)
                showOverlay(top.overlay)
            }
            tab != CodaTab.Home -> tab = CodaTab.Home
        }
    }

    fun addToPlaylist(trackIds: List<Long>, playlist: Playlist) {
        if (trackIds.isNotEmpty()) PlaylistStore.addTrackIds(context, playlist.id, trackIds)
        sheet = null
        stopSelection()
    }

    fun createPlaylist(name: String, firstTrackIds: List<Long>): Playlist {
        val created = PlaylistStore.create(context, name, firstTrackIds)
        sheet = null
        stopSelection()
        return created
    }
}

/** A full-screen layer over the pages that a pushed page can be opened from. */
private enum class CodaOverlay { Search, Settings, NowPlaying }

/** A layer that hid when a page opened from it; [depth] is the page stack size it returns at. */
private data class ReturnLayer(val overlay: CodaOverlay, val depth: Int)

/**
 * The visible page, kept across a screen recreation: a system theme switch, a
 * font size change, rotation or a restore after process death.
 */
internal data class CodaNav(
    val tab: String = CodaTab.Home.name,
    val details: List<String> = emptyList(),
    val nowPlaying: Boolean = false,
    val settings: Boolean = false,
)

/**
 * The app's place in its pages (tab, pushed pages, open layers), kept outside the screen
 * composition. A rotation, theme switch or language switch re-creates the screen; the app
 * then comes back to the same page instead of starting again at Home. A fresh launch from
 * the launcher resets it (see MainActivity).
 */
internal object CodaNavSession {
    private const val KEY_TAB = "coda_nav_tab"
    private const val KEY_DETAILS = "coda_nav_details"
    private const val KEY_NOW_PLAYING = "coda_nav_now_playing"
    private const val KEY_SETTINGS = "coda_nav_settings"

    var nav by mutableStateOf(CodaNav())

    /** Back to Home, for a fresh launch. */
    fun reset() {
        nav = CodaNav()
    }

    /** Writes the place into the saved state, so a restore after process death returns to it. */
    fun save(out: android.os.Bundle) {
        val place = nav
        out.putString(KEY_TAB, place.tab)
        out.putStringArrayList(KEY_DETAILS, ArrayList(place.details))
        out.putBoolean(KEY_NOW_PLAYING, place.nowPlaying)
        out.putBoolean(KEY_SETTINGS, place.settings)
    }

    /** Reads back the place [save] wrote, when the saved state has one. */
    fun restore(saved: android.os.Bundle) {
        val tab = saved.getString(KEY_TAB) ?: return
        nav = CodaNav(
            tab = tab,
            details = saved.getStringArrayList(KEY_DETAILS)?.toList().orEmpty(),
            nowPlaying = saved.getBoolean(KEY_NOW_PLAYING, false),
            settings = saved.getBoolean(KEY_SETTINGS, false),
        )
    }
}

/** Pushed pages as plain strings, so the stack can go into the saved state. */
private fun encodeDetail(detail: CodaDetail): String {
    val kind: String
    val arg: String
    when (detail) {
        is CodaDetail.Album -> { kind = "album"; arg = detail.key }
        is CodaDetail.Artist -> { kind = "artist"; arg = detail.name }
        is CodaDetail.ArtistAlbums -> { kind = "artistAlbums"; arg = detail.name }
        is CodaDetail.Playlist -> { kind = "playlist"; arg = detail.id }
        is CodaDetail.Smart -> { kind = "smart"; arg = detail.id }
        is CodaDetail.Genre -> { kind = "genre"; arg = detail.name }
        is CodaDetail.Folder -> { kind = "folder"; arg = detail.path }
        is CodaDetail.Mix -> { kind = "mix"; arg = detail.kind.name }
        is CodaDetail.Collection -> { kind = "collection"; arg = detail.kind.name }
        is CodaDetail.Stats -> { kind = "stats"; arg = "" }
        is CodaDetail.YearReport -> { kind = "yearReport"; arg = "" }
    }
    return "$kind|${Uri.encode(arg)}"
}

private fun decodeDetail(encoded: String): CodaDetail? {
    val cut = encoded.indexOf('|')
    if (cut < 0) return null
    val arg = Uri.decode(encoded.substring(cut + 1))
    return when (encoded.substring(0, cut)) {
        "album" -> CodaDetail.Album(arg)
        "artist" -> CodaDetail.Artist(arg)
        "artistAlbums" -> CodaDetail.ArtistAlbums(arg)
        "playlist" -> CodaDetail.Playlist(arg)
        "smart" -> CodaDetail.Smart(arg)
        "genre" -> CodaDetail.Genre(arg)
        "folder" -> CodaDetail.Folder(arg)
        "mix" -> MixKind.entries.firstOrNull { it.name == arg }?.let { CodaDetail.Mix(it) }
        "collection" -> CollectionKind.entries.firstOrNull { it.name == arg }?.let { CodaDetail.Collection(it) }
        "stats" -> CodaDetail.Stats
        "yearReport" -> CodaDetail.YearReport
        else -> null
    }
}

/**
 * The whole rebuilt app: tabs, pushed pages, overlays and bottom chrome.
 * [launchAction] is a launcher shortcut or widget action to carry out
 * (open the player, search, shuffle all); [onLaunchActionHandled] clears it.
 */
@Composable
fun CodaApp(
    player: PlayerController,
    launchAction: String? = null,
    onLaunchActionHandled: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val nav = CodaNavSession.nav
    val controller = remember(player) {
        CodaController(context.applicationContext, player, scope).apply {
            tab = CodaTab.entries.firstOrNull { it.name == nav.tab } ?: CodaTab.Home
            detailStack = nav.details.mapNotNull(::decodeDetail)
            showNowPlaying = nav.nowPlaying
            showSettings = nav.settings
        }
    }
    // Keep the session copy in step with the pages, for the next recreation of the screen.
    // The values are read here, in the app's own scope, so every change of tab, page or
    // layer recomposes the app and writes the new place into the session.
    val place = CodaNav(
        tab = controller.tab.name,
        details = controller.detailStack.map(::encodeDetail),
        nowPlaying = controller.showNowPlaying,
        settings = controller.showSettings,
    )
    SideEffect { CodaNavSession.nav = place }
    val colors = CodaTheme.colors

    // --- First launch: the welcome tour, before the tabs -------------------------
    var onboardingDone by remember { mutableStateOf(AppSettings.onboardingComplete(context)) }
    // Someone who just walked through the tour already had their chance to allow
    // access on its library page, so the permission prompt is not raised again at once.
    val cameFromOnboarding = remember { !onboardingDone }

    // --- Library loading and audio permission ------------------------------------
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        controller.hasPermission = granted
        controller.denied = !granted
        if (granted) controller.requestLibrary()
    }
    // READ_MEDIA_AUDIO on Android 13 and newer, READ_EXTERNAL_STORAGE on Android 12 and older.
    controller.requestPermission = { permissionLauncher.launch(MediaStoreSource.audioPermission) }
    // The update reminder asks for notification access through the root launcher, so the
    // system dialog stays up when the update prompt closes. Android 12 and older have
    // no notification permission: notifications are on unless the user turned them off.
    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    controller.requestNotificationPermission = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    // Start reading the library as soon as the app has access, so the pages are
    // already full when the welcome tour ends: no empty "No music yet" frame.
    LaunchedEffect(Unit) {
        if (MediaStoreSource.hasPermission(context) && controller.tracks.isEmpty() && !controller.loading) {
            controller.requestLibrary()
        }
    }
    // Once the tour is behind us: ask for missing access (only when the app was
    // opened past the tour), read the library, and run the update check. "What's new"
    // shows once after an update. The check runs quietly each time the app opens, and
    // a new version opens the update prompt with Update now and Remind me in 24 hours;
    // an update the user set aside stays visible in Settings only.
    LaunchedEffect(onboardingDone) {
        if (!onboardingDone) return@LaunchedEffect
        if (!MediaStoreSource.hasPermission(context) && !cameFromOnboarding) {
            controller.requestPermission()
        }
        controller.requestLibrary()
        UpdateManager.whatsNewOnLaunch(context)?.let { entry -> controller.sheet = CodaSheetState.WhatsNew(entry.version) }
        UpdateManager.checkOnLaunch(context) {
            if (controller.sheet == null) controller.sheet = CodaSheetState.SoftwareUpdate(fromLaunch = true)
        }
    }
    // Songs added, removed or changed on the phone show up without a manual refresh.
    val hasAudioAccess = controller.hasPermission
    DisposableEffect(onboardingDone, hasAudioAccess) {
        if (!onboardingDone || !hasAudioAccess) return@DisposableEffect onDispose {}
        val watcher = LibraryWatcher(context) { controller.refreshLibrarySoon() }
        watcher.start()
        onDispose { watcher.stop() }
    }
    // Launcher shortcuts and the home screen widget hand an action to the app.
    var pendingShuffleAll by remember { mutableStateOf(false) }
    LaunchedEffect(launchAction) {
        when (launchAction) {
            LaunchActions.OPEN_PLAYER -> if (player.currentTrack != null) {
                controller.showSettings = false
                controller.showSearch = false
                controller.sheet = null
                controller.showNowPlaying = true
            }
            LaunchActions.SEARCH -> controller.startSearch()
            LaunchActions.SHUFFLE_ALL -> pendingShuffleAll = true
        }
        if (launchAction != null) onLaunchActionHandled()
    }
    LaunchedEffect(pendingShuffleAll, controller.tracks, controller.hasPermission, controller.loading) {
        if (!pendingShuffleAll) return@LaunchedEffect
        if (controller.tracks.isNotEmpty()) {
            pendingShuffleAll = false
            controller.shuffle(controller.tracks)
        } else if (!controller.loading) {
            // The library is known (empty, or no access): an old shortcut tap must not
            // start shuffling later, once songs appear.
            pendingShuffleAll = false
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, onboardingDone) {
        // Set when the app leaves the screen, so the return to it reads the library again:
        // songs may have been added or removed while the app was in the background.
        var wasStopped = false
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) wasStopped = true
            if (event == Lifecycle.Event.ON_RESUME) {
                // An update that waited for the install permission carries on once it is granted.
                UpdateManager.onResume(context)
                // A 24-hour reminder that is due brings the update prompt back when the app comes to the front.
                UpdateManager.promptIfDue(context) {
                    if (controller.sheet == null) controller.sheet = CodaSheetState.SoftwareUpdate(fromLaunch = true)
                }
                // With automatic checks on, a check that is a day old runs again when the app comes to the front.
                if (onboardingDone) UpdateManager.checkOnForeground(context) {
                    if (controller.sheet == null) controller.sheet = CodaSheetState.SoftwareUpdate(fromLaunch = true)
                }
                val granted = MediaStoreSource.hasPermission(context)
                if (granted) {
                    controller.denied = false
                    if (!controller.hasPermission || controller.tracks.isEmpty()) {
                        controller.requestLibrary()
                    } else if (wasStopped) {
                        // Songs may have come or gone while the app was in the background.
                        controller.refreshLibrarySoon()
                    }
                } else if (controller.hasPermission || controller.tracks.isNotEmpty()) {
                    controller.hasPermission = false
                    controller.allTracks = emptyList()
                    controller.tracks = emptyList()
                    LibraryCache.tracks = emptyList()
                    LibraryCache.allTracks = emptyList()
                }
                wasStopped = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Root: the welcome tour, or the app pages. The tour drifts up and fades away
    // while the pages settle in beneath it, so the hand-over is one calm move.
    AnimatedContent(
        targetState = onboardingDone,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            (fadeIn(tween(CodaMotion.SLOW, delayMillis = 80, easing = CodaMotion.Ease)) +
                slideInVertically(tween(CodaMotion.SLOW + 80, delayMillis = 40, easing = CodaMotion.Ease)) { it / 48 })
                .togetherWith(
                    fadeOut(tween(CodaMotion.NORMAL + 40, easing = CodaMotion.Leave)) +
                        slideOutVertically(tween(CodaMotion.SLOW, easing = CodaMotion.Leave)) { -it / 36 },
                )
        },
        label = "root",
    ) { done ->
        if (!done) {
            OnboardingScreen(
                hasPermission = controller.hasPermission,
                requestPermission = { controller.requestPermission() },
                onDone = {
                    AppSettings.setOnboardingComplete(context, true)
                    onboardingDone = true
                },
            )
        } else {
            CodaPages(controller, player)
        }
    }
}

/**
 * The app pages and their layers: tabs, pushed pages, bottom chrome, overlays and
 * sheets, with the motion of the progress line, the awake screen, the bar icons
 * and Back that belong to them.
 */
@Composable
private fun CodaPages(controller: CodaController, player: PlayerController) {
    val colors = CodaTheme.colors
    // --- Keep the progress moving and the screen awake while music plays ---------
    val playing = player.isPlaying
    LaunchedEffect(playing) {
        while (playing) {
            player.refreshProgress()
            delay(250)
        }
    }
    val view = LocalView.current
    val keepAwake = AppSettings.keepScreenAwakeState && playing
    DisposableEffect(keepAwake) {
        view.keepScreenOn = keepAwake
        onDispose { view.keepScreenOn = false }
    }
    // Light status bar and gesture-bar icons on dark pages and in dark theme. The Now
    // Playing sheet reaches the status bar only late in its rise and leaves it early in
    // its fall, so the icons wait for it instead of flipping over the wrong background.
    val wantDarkStage = controller.showNowPlaying || colors.dark
    var darkStage by remember { mutableStateOf(wantDarkStage) }
    LaunchedEffect(wantDarkStage) {
        if (wantDarkStage == darkStage) return@LaunchedEffect
        if (!colors.dark) delay(if (wantDarkStage) 280 else 60)
        darkStage = wantDarkStage
    }
    DisposableEffect(darkStage) {
        val window = (view.context as? Activity)?.window
        if (window != null) {
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkStage
                isAppearanceLightNavigationBars = !darkStage
            }
        }
        onDispose {}
    }

    BackHandler(enabled = controller.canGoBack()) { controller.back() }

    // --- Layers: pages, bottom chrome, overlays, sheets --------------------------
    // The pages are recorded into one backdrop layer; the bottom chrome (tab bar and
    // mini player) is drawn after them and bends that layer. Overlays and sheets sit
    // outside the backdrop and get no glass.
    val backdrop = rememberRuneBackdrop()
    // While a layer covers the pages (search, settings, Now Playing, a sheet), screen
    // readers must not land on the controls behind it.
    // Finger-driven open and close motion between the mini player and the full player.
    // Progress is shared by the pill's upward drag, the player's downward drag and the
    // sheet drawing, so the player follows the finger and the motion can reverse midway.
    val morphMotion = rememberDragMotion()
    val morph = remember(morphMotion) { PlayerMorph(morphMotion, if (controller.showNowPlaying) 1f else 0f) }
    var morphStarted by remember { mutableStateOf(false) }
    LaunchedEffect(controller.showNowPlaying) {
        if (!morphStarted) {
            morphStarted = true
            return@LaunchedEffect
        }
        if (morph.dragging) return@LaunchedEffect
        if (controller.showNowPlaying) morph.open() else morph.close()
    }
    // The player layer stays composed while its sheet is on screen: open, or still sliding away.
    val playerShowing by remember(morph) {
        derivedStateOf { controller.showNowPlaying || morph.progress > 0f || morph.dragging }
    }
    val covered = controller.showSearch || controller.showSettings || playerShowing || controller.sheet != null
    val coveredModifier = if (covered) Modifier.semantics { hideFromAccessibility() } else Modifier
    // The bottom chrome stays composed under the player, so it can slide back as the player
    // closes. While the player is up or closing, the chrome leaves the semantics tree so
    // screen readers only reach the player, and the chrome takes no touch at the same time.
    val chromeCoveredModifier = if (playerShowing) Modifier.clearAndSetSemantics {} else coveredModifier
    // Search, Settings and Now Playing stay composed under an open sheet; hide them from
    // screen readers then too, so TalkBack cannot reach the controls behind the sheet.
    val sheetCoveredModifier = if (controller.sheet != null) Modifier.semantics { hideFromAccessibility() } else Modifier
    Box(Modifier.fillMaxSize().background(colors.background).onSizeChanged { morph.travelPx = it.height.toFloat() }) {
        // Pages: tabs cross-fade calmly; pushed pages drift in from the side.
        Box(Modifier.fillMaxSize().runeSource(backdrop).then(coveredModifier)) {
            AnimatedContent(
                targetState = controller.detailStack,
                modifier = Modifier.fillMaxSize(),
                // The stack's last page is the one on screen; a longer stack moves forward.
                contentKey = { it.lastOrNull() },
                transitionSpec = { CodaMotion.pageTransform(forward = targetState.size >= initialState.size) },
                label = "page",
            ) { stack ->
                val detail = stack.lastOrNull()
                if (detail == null) {
                    AnimatedContent(
                        targetState = controller.tab,
                        modifier = Modifier.fillMaxSize(),
                        transitionSpec = { CodaMotion.tabTransform() },
                        label = "tab",
                    ) { tab ->
                        when (tab) {
                            CodaTab.Home -> HomeScreen(controller)
                            CodaTab.Explore -> ExploreScreen(controller)
                            CodaTab.Library -> LibraryScreen(controller)
                        }
                    }
                } else {
                    when (detail) {
                        is CodaDetail.Album -> AlbumScreen(controller, detail.key)
                        is CodaDetail.Artist -> ArtistScreen(controller, detail.name)
                        is CodaDetail.ArtistAlbums -> ArtistAlbumsScreen(controller, detail.name)
                        is CodaDetail.Playlist -> PlaylistScreen(controller, detail.id)
                        is CodaDetail.Smart -> SmartPlaylistScreen(controller, detail.id)
                        is CodaDetail.Genre -> GenreScreen(controller, detail.name)
                        is CodaDetail.Folder -> FolderScreen(controller, detail.path)
                        is CodaDetail.Mix -> MixScreen(controller, detail.kind)
                        is CodaDetail.Collection -> CollectionScreen(controller, detail.kind)
                        is CodaDetail.Stats -> StatsScreen(controller)
                        is CodaDetail.YearReport -> YearReportScreen(controller)
                    }
                }
            }
        }

        // Bottom gradient scrim: scrolled page content fades into the page colour above the
        // navigation bar. It is drawn behind the floating chrome (so the tab bar and mini
        // player are never washed out) and above the navigation bar itself (so the bar stays
        // a clean, flat page colour). The Search and Settings layers carry the same scrim.
        BottomScrim(Modifier.align(Alignment.BottomCenter))

        val showChrome = !controller.showSearch && !controller.showSettings
        AnimatedVisibility(
            visible = showChrome && !controller.selecting,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .then(chromeCoveredModifier)
                .graphicsLayer {
                    // Like Mochy, the chrome fades and slides down over the first 60% of the
                    // player's rise, and comes back the same way as the player closes.
                    val p = morph.progress.coerceIn(0f, 1f)
                    alpha = 1f - (p / 0.6f).coerceIn(0f, 1f)
                    translationY = size.height * minOf(p, 0.6f)
                }
                // While the player is up or sliding back, the chrome never takes a touch.
                .pointerInput(morph) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (morph.progress > 0.01f && !morph.dragging) event.changes.forEach { it.consume() }
                        }
                    }
                },
            enter = CodaMotion.riseEnter(fraction = 3f),
            exit = CodaMotion.sinkExit(fraction = 3f),
        ) {
            CompositionLocalProvider(LocalGlassBackdrop provides backdrop) {
                BottomChrome(
                    player = player,
                    currentTab = controller.tab,
                    onSelectTab = {
                        controller.clearDetail()
                        controller.tab = it
                    },
                    onOpenPlayer = { controller.showNowPlaying = true },
                    morph = morph,
                )
            }
        }
        // While songs are picked, the selection bar takes the place of the tab bar and mini player.
        AnimatedVisibility(
            visible = showChrome && controller.selecting,
            modifier = Modifier.align(Alignment.BottomCenter).then(coveredModifier),
            enter = CodaMotion.riseEnter(fraction = 3f),
            exit = CodaMotion.sinkExit(fraction = 3f),
        ) {
            SelectionActionBar(controller)
        }

        AnimatedVisibility(
            visible = controller.showSearch,
            modifier = Modifier.then(sheetCoveredModifier),
            enter = CodaMotion.riseEnter(fraction = 20f),
            exit = CodaMotion.sinkExit(fraction = 28f, duration = 240),
        ) { SearchScreen(controller) }
        AnimatedVisibility(
            visible = controller.showSettings,
            modifier = Modifier.then(sheetCoveredModifier),
            enter = CodaMotion.slideInFrom(fraction = 10f),
            exit = CodaMotion.slideOutTo(fraction = 12f),
        ) { SettingsScreen(controller) }
        // The full-page layers carry the same bottom fade as the tabs.
        if (controller.showSearch || controller.showSettings) {
            BottomScrim(Modifier.align(Alignment.BottomCenter))
        }

        // The player sheet draws its own finger-driven motion (slide, rounded top corners,
        // soft shadow) from [morph], so no visibility wrapper adds a fade or slide of its own.
        if (playerShowing) {
            NowPlayingOverlay(controller, morph, Modifier.then(sheetCoveredModifier))
        }

        SheetLayer(controller, Modifier.align(Alignment.BottomCenter))
    }
}

/**
 * Bottom veil above the system navigation bar. Scrolled content stays visible: over
 * the last 44 dp it dims very slightly into the page colour, and the strip behind the
 * navigation bar keeps that same light veil. The bar and its icons stand out without a
 * hard fade cutting the content off. Nothing is drawn over the navigation bar's icons
 * or gesture pill.
 */
@Composable
private fun BottomScrim(modifier: Modifier = Modifier) {
    val colors = CodaTheme.colors
    // The deepest the veil gets, right above and behind the navigation bar. It stays
    // well under half, so the content under it reads as lightly dimmed, not hidden.
    val veil = 0.32f
    Column(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(
                    Brush.verticalGradient(
                        0f to colors.background.copy(alpha = 0f),
                        0.5f to colors.background.copy(alpha = veil * 0.35f),
                        1f to colors.background.copy(alpha = veil),
                    ),
                ),
        )
        // The same light veil behind the navigation bar (zero height when there is no bar).
        Spacer(Modifier.fillMaxWidth().background(colors.background.copy(alpha = veil)).navigationBarsPadding())
    }
}

/**
 * Modal sheets layer: a dim scrim fades in and out, and the panel slides up
 * from the bottom edge and away again. The scrim and the panel each keep
 * themselves composed for their exit, so no "last sheet" state is needed.
 */
@Composable
private fun SheetLayer(controller: CodaController, modifier: Modifier = Modifier) {
    // A tap on the scrim closes the sheet, so it carries the spoken action "Back".
    val closeLabel = localizedText("Back")
    AnimatedVisibility(
        visible = controller.sheet != null,
        enter = fadeIn(tween(220, easing = CodaMotion.Ease)),
        exit = fadeOut(tween(260, delayMillis = 40, easing = CodaMotion.Leave)),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = closeLabel, onClick = { controller.sheet = null }),
        )
    }
    // Pull of the grabber on the sheet panel, in px. A sheet closed by its handle is
    // already below the screen; its pull offset stays until the exit has finished, then
    // it is cleared for the next sheet.
    val drag = rememberDragMotion()
    LaunchedEffect(controller.sheet) {
        if (controller.sheet == null) {
            delay(340)
            if (controller.sheet == null) drag.jumpTo(0f)
        } else if (drag.value != 0f) {
            drag.stop()
            drag.jumpTo(0f)
        }
    }
    // Same contentKey: one sheet can hand over to another without a slide.
    // On close, the target is null and the old sheet stays composed for the exit.
    AnimatedContent(
        targetState = controller.sheet,
        modifier = modifier,
        contentKey = { it != null },
        transitionSpec = {
            (slideInVertically(tween(360, easing = CodaMotion.Ease)) { it } + fadeIn(tween(220, easing = CodaMotion.Ease))) togetherWith
                (slideOutVertically(tween(280, easing = CodaMotion.Leave)) { it } + fadeOut(tween(200, delayMillis = 40, easing = CodaMotion.Leave)))
        },
        label = "sheet",
    ) { state ->
        if (state != null) CodaSheets(controller, state, drag)
    }
}

/** All modal sheets: track menus, add-to-playlist, new playlist, sleep timer, playlist menu. */
@Composable
fun CodaSheets(controller: CodaController, state: CodaSheetState, drag: DragMotion = rememberDragMotion()) {
    CodaSheet(drag = drag, onDismiss = { controller.sheet = null }) {
        // One sheet can hand over to another (track menu to add-to-playlist): cross-fade the bodies.
        Crossfade(targetState = state, animationSpec = tween(180, easing = CodaMotion.Ease), label = "sheetBody") { current ->
            Column(Modifier.fillMaxWidth()) { SheetBody(controller, current) }
        }
    }
}

@Composable
private fun SheetBody(controller: CodaController, state: CodaSheetState) {
    val player = controller.player
    val context = controller.context
    val colors = CodaTheme.colors
    val scope = rememberCoroutineScope()
    when (state) {
        is CodaSheetState.TrackMenu -> {
            val track = state.track
            SheetTrackHeader(controller, track)
            SheetAction(CodaIcons.ArrowUp, "Play next") {
                player.playNext(track)
                controller.sheet = null
            }
            SheetAction(CodaIcons.AddToQueue, "Add to queue") {
                player.addToQueue(track)
                controller.sheet = null
            }
            SheetAction(CodaIcons.Plus, "Add to playlist") { controller.sheet = CodaSheetState.AddToPlaylist(listOf(track.id)) }
            val liked = track.id in controller.liked
            SheetAction(if (liked) CodaIcons.HeartOff else CodaIcons.Heart, if (liked) "Remove from Liked Songs" else "Add to Liked Songs") {
                controller.toggleLike(track)
                controller.sheet = null
            }
            SheetAction(CodaIcons.Album, "Go to album") { controller.sheet = null; controller.openAlbum(track) }
            SheetAction(CodaIcons.Artist, "Go to artist") { controller.sheet = null; controller.openArtist(track) }
            SheetAction(CodaIcons.Pencil, "Edit tags") { controller.sheet = CodaSheetState.TagEditor(track) }
            SheetAction(CodaIcons.Pencil, "Edit lyrics") { controller.sheet = CodaSheetState.LyricsEditor(track) }
            SheetAction(CodaIcons.Stats, "Song info") { controller.sheet = CodaSheetState.SongInfo(track) }
        }
        is CodaSheetState.NowPlayingMore -> {
            val track = state.track
            SheetTrackHeader(controller, track)
            SheetAction(CodaIcons.ArrowUp, "Play next") {
                player.playNext(track)
                controller.sheet = null
            }
            SheetAction(CodaIcons.AddToQueue, "Add to queue") {
                player.addToQueue(track)
                controller.sheet = null
            }
            SheetAction(CodaIcons.Plus, "Add to playlist") { controller.sheet = CodaSheetState.AddToPlaylist(listOf(track.id)) }
            SheetAction(CodaIcons.Moon, "Sleep timer") { controller.sheet = CodaSheetState.SleepTimer }
            // open() hides the player and remembers it, so Back from the page returns to the player.
            SheetAction(CodaIcons.Album, "Go to album") { controller.sheet = null; controller.openAlbum(track) }
            SheetAction(CodaIcons.Artist, "Go to artist") { controller.sheet = null; controller.openArtist(track) }
            SheetAction(CodaIcons.Pencil, "Edit tags") { controller.sheet = CodaSheetState.TagEditor(track) }
            SheetAction(CodaIcons.Pencil, "Edit lyrics") { controller.sheet = CodaSheetState.LyricsEditor(track) }
            // Copies the whole lyrics text; the lookup and the clipboard write run off the main thread.
            SheetAction(CodaIcons.Copy, "Copy lyrics") {
                scope.launch {
                    val text = withContext(Dispatchers.IO) { LyricsSource.load(context, track)?.plainText() }.orEmpty()
                    // The clipboard write and the Toast run on the main thread, whatever
                    // dispatcher resumed this coroutine.
                    withContext(Dispatchers.Main) {
                        val copied = text.isNotBlank() && copyLyricsText(context, text)
                        controller.sheet = null
                        val message = when {
                            text.isBlank() -> "No lyrics for this song"
                            copied -> "Lyrics copied"
                            else -> "Could not copy the lyrics"
                        }
                        Toast.makeText(context.applicationContext, localizedLabel(context, message), Toast.LENGTH_SHORT).show()
                    }
                }
            }
            SheetAction(CodaIcons.Stats, "Song info") { controller.sheet = CodaSheetState.SongInfo(track) }
        }
        is CodaSheetState.AddToPlaylist -> {
            val trackIds = state.trackIds
            Box(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, bottom = 8.dp)) {
                CodaText("Add to playlist", style = CodaType.SectionTitle)
            }
            val playlists = controller.playlists
            if (playlists.isEmpty()) {
                CodaText(
                    "No playlists yet",
                    style = CodaType.Secondary,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp),
                )
            }
            playlists.forEach { playlist ->
                SheetAction(CodaIcons.List, playlist.name, detail = "${playlist.trackIds.size} songs") { controller.addToPlaylist(trackIds, playlist) }
            }
            SheetAction(CodaIcons.Plus, "New playlist") { controller.sheet = CodaSheetState.NewPlaylist(trackIds) }
        }
        is CodaSheetState.NewPlaylist -> NewPlaylistSheet(controller, state.firstTrackIds)
        CodaSheetState.SleepTimer -> SleepTimerSheet(controller)
        is CodaSheetState.LyricsSettings -> LyricsSettingsSheet(controller, state.track)
        is CodaSheetState.LyricsEditor -> LyricsEditorSheet(controller, state.track)
        CodaSheetState.LyricsFolder -> LyricsFolderSheet(controller)
        CodaSheetState.AccentColor -> AccentSheet(controller)
        CodaSheetState.Language -> LanguageSheet(controller)
        CodaSheetState.EditProfile -> ProfileSheet(controller)
        CodaSheetState.PlaybackTools -> PlaybackToolsSheet(controller)
        CodaSheetState.HiddenFolders -> HiddenFoldersSheet(controller)
        CodaSheetState.AudioOutput -> AudioOutputSheet(controller)
        CodaSheetState.Backup -> BackupSheet(controller)
        CodaSheetState.Sound -> SoundSheet(controller)
        is CodaSheetState.EditPlaylist -> EditPlaylistSheet(controller, state.id)
        is CodaSheetState.SmartPlaylist -> SmartPlaylistSheet(controller, state.id)
        is CodaSheetState.SongInfo -> SongInfoSheet(controller, state.track)
        is CodaSheetState.TagEditor -> TagEditorSheet(controller, state.track)
        is CodaSheetState.SoftwareUpdate -> SoftwareUpdateSheet(controller, fromLaunch = state.fromLaunch)
        is CodaSheetState.WhatsNew -> WhatsNewSheet(controller, state.version)
        is CodaSheetState.AlbumMenu -> {
            val album = remember(state.key, controller.tracks, controller.parsing) {
                groupAlbums(controller.tracks, controller.parsing).firstOrNull { it.key == state.key }
            }
            val list = album?.tracks.orEmpty()
            Box(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, bottom = 8.dp)) {
                CodaText(album?.title ?: "Album", style = CodaType.SectionTitle, maxLines = 1)
            }
            SheetAction(CodaIcons.Shuffle, "Shuffle album") {
                controller.shuffle(list)
                controller.sheet = null
            }
            SheetAction(CodaIcons.ArrowUp, "Play next") {
                list.asReversed().forEach { player.playNext(it) }
                controller.sheet = null
            }
            SheetAction(CodaIcons.AddToQueue, "Add to queue") {
                list.forEach { player.addToQueue(it) }
                controller.sheet = null
            }
        }
        is CodaSheetState.PlaylistMenu -> {
            val playlist = state.playlist
            Box(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, bottom = 8.dp)) {
                CodaText(playlist.name, style = CodaType.SectionTitle, maxLines = 1)
            }
            val list = remember(playlist.trackIds, controller.tracks) {
                playlist.trackIds.mapNotNull { id -> controller.tracks.firstOrNull { it.id == id } }
            }
            SheetAction(CodaIcons.Play, "Play") {
                controller.playAll(list)
                controller.sheet = null
            }
            SheetAction(CodaIcons.Shuffle, "Shuffle") {
                controller.shuffle(list)
                controller.sheet = null
            }
            SheetAction(CodaIcons.AddToQueue, "Add to queue") {
                list.forEach { player.addToQueue(it) }
                controller.sheet = null
            }
            SheetAction(CodaIcons.Pencil, "Edit playlist") { controller.sheet = CodaSheetState.EditPlaylist(playlist.id) }
            SheetAction(CodaIcons.Trash, "Delete playlist", destructive = true) {
                PlaylistStore.delete(context, playlist.id)
                controller.sheet = null
                if ((controller.detail as? CodaDetail.Playlist)?.id == playlist.id) controller.backDetail()
            }
        }
    }
}

@Composable
private fun SheetTrackHeader(controller: CodaController, track: Track) {
    val art = rememberTrackArt(track, 128)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ArtworkImage(art, Modifier.size(46.dp), corner = 9.dp, seed = track.album.ifBlank { track.title }, glyph = CodaIcons.MusicNote, glyphSize = 18.dp)
        Column(Modifier.weight(1f)) {
            CodaText(track.title, style = CodaType.CardTitle, maxLines = 1)
            CodaText(trackSubtitle(track), style = CodaType.Secondary, color = CodaTheme.colors.textSecondary, maxLines = 1)
        }
    }
    Box(Modifier.height(8.dp))
}

@Composable
private fun NewPlaylistSheet(controller: CodaController, firstTrackIds: List<Long>) {
    var name by remember { mutableStateOf("") }
    Box(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, bottom = 10.dp)) {
        CodaText("New playlist", style = CodaType.SectionTitle)
    }
    CodaInput(
        value = name,
        onValueChange = { name = it },
        placeholder = "Playlist name",
        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp),
    )
    Box(Modifier.height(12.dp))
    PlayPill(
        text = "Create",
        onClick = {
            val clean = name.trim().ifEmpty { "New playlist" }
            val created = controller.createPlaylist(clean, firstTrackIds)
            if (firstTrackIds.isEmpty()) controller.open(CodaDetail.Playlist(created.id))
        },
        icon = null,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp),
    )
}
