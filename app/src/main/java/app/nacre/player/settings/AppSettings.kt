package app.nacre.player.settings

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.materialkolor.PaletteStyle
import app.nacre.player.artwork.AppIcon
import app.nacre.player.artwork.ArtPaletteEntry
import app.nacre.player.artwork.ArtworkSettings
import app.nacre.player.artwork.NowPlayingSettings
import app.nacre.player.artwork.PaletteAccuracy
import app.nacre.player.artwork.ThemePreset
import app.nacre.player.artwork.decodeArtPaletteCache
import app.nacre.player.artwork.decodeArtworkSettings
import app.nacre.player.artwork.decodeNowPlayingSettings
import app.nacre.player.artwork.encodeArtPaletteCache
import app.nacre.player.artwork.encodeArtworkSettings
import app.nacre.player.artwork.encodeNowPlayingSettings
import app.nacre.player.playback.CrossfadeConfig
import app.nacre.player.playback.EQ_DEFAULT_PRESET
import app.nacre.player.playback.EqualizerSettings
import app.nacre.player.playback.ReplayGainMode
import app.nacre.player.playback.ReplayGainSettings
import app.nacre.player.playback.CrossfadeCurve
import app.nacre.player.playback.CrossfadeRule
import app.nacre.player.playback.DEFAULT_CROSSFADE_CURVE
import app.nacre.player.playback.DEFAULT_CROSSFADE_MS
import app.nacre.player.playback.DEFAULT_PLAY_PAUSE_FADE_MS
import app.nacre.player.playback.DEFAULT_PLAYBACK_SPEED
import app.nacre.player.playback.PreviousButtonMode
import app.nacre.player.playback.decodeCrossfadeRules
import app.nacre.player.playback.decodeEqBands
import app.nacre.player.playback.encodeCrossfadeRules
import app.nacre.player.playback.encodeEqBands
import app.nacre.player.playback.sanitizeEqPreset
import app.nacre.player.playback.sanitizePreampDb
import app.nacre.player.playback.sanitizeCrossfadeMs
import app.nacre.player.playback.sanitizePlayPauseFadeMs
import app.nacre.player.playback.sanitizePlaybackSpeed
import app.nacre.player.library.ArtistParsing
import app.nacre.player.library.DEFAULT_ART_CACHE_LIMIT_MB
import app.nacre.player.library.LibraryFilter
import app.nacre.player.library.decodeFolderList
import app.nacre.player.library.decodeSearchHistory
import app.nacre.player.library.encodeFolderList
import app.nacre.player.library.encodeSearchHistory
import app.nacre.player.library.folderPathOf
import app.nacre.player.library.nextSearchHistory
import app.nacre.player.library.sanitizeArtCacheLimitMb
import app.nacre.player.library.sanitizeLibraryFilter
import app.nacre.player.lyrics.LyricsDisplaySettings
import app.nacre.player.lyrics.decodeLyricsDisplaySettings
import app.nacre.player.lyrics.encodeLyricsDisplaySettings
import app.nacre.player.lyrics.sanitizeLyricsDisplaySettings
import app.nacre.player.player.RepeatMode
import app.nacre.player.player.ShuffleConfig
import app.nacre.player.player.ShuffleRules
import app.nacre.player.player.ShuffleScope
import app.nacre.player.player.QueueSnapshot
import app.nacre.player.player.decodeQueueSnapshot
import app.nacre.player.player.decodeTrackIds
import app.nacre.player.player.encodeQueueSnapshot
import app.nacre.player.player.encodeTrackIds
import app.nacre.player.shell.AppTab
import app.nacre.player.shell.DEFAULT_TABS
import app.nacre.player.shell.decodeDefaultTab
import app.nacre.player.shell.decodeTabs
import app.nacre.player.shell.encodeTabs
import app.nacre.player.shell.resolveDefaultTab
import app.nacre.player.shell.withMovedTab
import app.nacre.player.shell.withTabVisible
import app.nacre.player.stats.HomeCard
import app.nacre.player.stats.HomeCards
import app.nacre.player.stats.decodeHomeCards
import app.nacre.player.stats.encodeHomeCards
import app.nacre.player.mixes.CollageSettings
import app.nacre.player.mixes.MixExclusions
import app.nacre.player.mixes.decodeCollageSettings
import app.nacre.player.mixes.decodeMixExclusions
import app.nacre.player.mixes.encodeCollageSettings
import app.nacre.player.mixes.encodeMixExclusions
import app.nacre.player.mixes.mixAlbumKey
import app.nacre.player.share.ShareCardSize
import app.nacre.player.share.ShareCardStyle
import app.nacre.player.system.BluetoothAutoPlay
import app.nacre.player.system.parseBluetoothAutoPlay
import dev.supergooey.materialglass.ui.theme.Seeds
import dev.supergooey.materialglass.ui.theme.ThemeMode
import dev.supergooey.materialglass.ui.theme.ThemeSettings
import dev.supergooey.materialglass.ui.theme.decodeThemeMode

/**
 * Saves the theme choices (dark mode, seed colour, palette style) in
 * SharedPreferences so they survive an app restart. The values themselves
 * live in [ThemeSettings]; this only writes and reads them.
 */
object AppSettings {
    internal const val PREFS_NAME = "nacre_settings"
    private const val KEY_DARK = "dark"
    private const val KEY_SEED = "seed_index"
    private const val KEY_STYLE = "palette_style"
    private const val KEY_SLEEP_FADE = "sleep_fade_out"
    private const val KEY_PLAY_PAUSE_FADE_MS = "play_pause_fade_ms"
    private const val KEY_CIRCULAR_QUEUE = "circular_queue"
    private const val KEY_REPEAT_MODE = "repeat_mode"
    private const val KEY_CROSSFADE_ENABLED = "crossfade_enabled"
    private const val KEY_CROSSFADE_MS = "crossfade_ms"
    private const val KEY_CROSSFADE_CURVE = "crossfade_curve"
    private const val KEY_CROSSFADE_RULES = "crossfade_rules"
    private const val KEY_SMART_CROSSFADE = "smart_crossfade"
    private const val KEY_SKIP_SILENCE = "skip_silence"
    private const val KEY_PLAYBACK_SPEED = "playback_speed"
    private const val KEY_PREVIOUS_BUTTON = "previous_button_mode"
    private const val KEY_AUTO_PLAY_ON_SKIP = "auto_play_on_skip"
    private const val KEY_QUEUE_HISTORY = "queue_history"
    private const val KEY_SHUFFLE_ENABLED = "shuffle_enabled"
    private const val KEY_SHUFFLE_SCOPE = "shuffle_scope"
    private const val KEY_SHUFFLE_FAVOR_LIKED = "shuffle_favor_liked"
    private const val KEY_SHUFFLE_SPREAD_ARTISTS = "shuffle_spread_artists"
    private const val KEY_SHUFFLE_PERSISTENT = "shuffle_persistent"
    private const val KEY_SHUFFLE_ORIGINAL_ORDER = "shuffle_original_order"
    private const val KEY_LIKED_TRACKS = "liked_tracks"
    private const val KEY_REPLAYGAIN_MODE = "replaygain_mode"
    private const val KEY_REPLAYGAIN_PREAMP = "replaygain_preamp_db"
    private const val KEY_REPLAYGAIN_CLIPPING = "replaygain_prevent_clipping"
    private const val KEY_ANALYZE_WHILE_CHARGING = "replaygain_analyze_charging"
    private const val KEY_ANALYSED_LOUDNESS = "analysed_loudness"
    private const val KEY_EQUALIZER_ENABLED = "equalizer_enabled"
    private const val KEY_EQUALIZER_PRESET = "equalizer_preset"
    private const val KEY_EQUALIZER_BANDS = "equalizer_bands"
    private const val KEY_KEEP_SCREEN_AWAKE = "keep_screen_awake"
    private const val KEY_RHYTHM_HAPTICS = "rhythm_haptics"
    private const val KEY_HEADSET_RESUME = "headset_resume"
    private const val KEY_BLUETOOTH_AUTOPLAY = "bluetooth_autoplay"
    private const val KEY_LAST_QUEUE = "last_queue"
    private const val KEY_TABS = "shell_tabs"
    private const val KEY_DEFAULT_TAB = "shell_default_tab"
    private const val KEY_SIDEBAR_SHORTCUTS = "shell_sidebar_shortcuts"
    private const val KEY_EXCLUDED_FOLDERS = "excluded_folders"
    private const val KEY_SEARCH_HISTORY = "search_history"
    private const val KEY_PLAYLISTS = "playlists"
    private const val KEY_SMART_PLAYLISTS = "smart_playlists"
    private const val KEY_PLAYLISTS_GRID = "playlists_grid_view"
    private const val KEY_M3U_SYNC = "playlists_m3u_sync"
    private const val KEY_BLUETOOTH_PLAYLIST = "bluetooth_playlist_id"
    private const val KEY_LIBRARY_MIN_DURATION = "library_min_duration_sec"
    private const val KEY_LIBRARY_MIN_ALBUM_TRACKS = "library_min_album_tracks"
    private const val KEY_LIBRARY_MIN_ARTIST_TRACKS = "library_min_artist_tracks"
    private const val KEY_ARTIST_SPLIT = "artist_parsing_split"
    private const val KEY_ARTIST_FEATURED = "artist_parsing_featured"
    private const val KEY_ARTIST_ALBUM_GROUPING = "artist_parsing_album_grouping"
    private const val KEY_ART_CACHE_LIMIT_MB = "art_cache_limit_mb"
    private const val KEY_LRC_AUTO_SCAN = "lrc_auto_scan"
    private const val KEY_LRC_FOLDER_URI = "lrc_folder_uri"
    private const val KEY_LISTENING_STATS = "listening_stats"
    private const val KEY_LISTENING_STATS_ON = "listening_stats_on"
    private const val KEY_BOOKMARKS = "bookmarks"
    private const val KEY_HOME_CARDS_HIDDEN = "home_cards_hidden"
    private const val KEY_MIX_EXCLUSIONS = "mix_exclusions"
    private const val KEY_COLLAGE_SETTINGS = "collage_settings"
    private const val KEY_KEEP_PLAYING = "keep_playing"
    private const val KEY_SHARE_CARD_STYLE = "share_card_style"
    private const val KEY_SHARE_CARD_SIZE = "share_card_size"
    private const val KEY_LYRICS_DISPLAY = "lyrics_display"
    private const val KEY_IMPORTED_LYRICS = "imported_lyrics"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_SEED_ARGB = "seed_argb"
    private const val KEY_DYNAMIC_COLOR = "dynamic_color"
    private const val KEY_AMOLED = "amoled_black"
    private const val KEY_ART_APP_COLOURS = "art_app_colours"
    private const val KEY_PALETTE_ACCURACY = "palette_accuracy"
    private const val KEY_NOW_PLAYING = "now_playing_settings"
    private const val KEY_ARTWORK_SETTINGS = "artwork_settings"
    private const val KEY_ARTWORK_FOLDER_URI = "artwork_folder_uri"
    private const val KEY_ART_PALETTE_CACHE = "art_palette_cache"
    private const val KEY_APP_ICON = "app_icon"

    /** In-process copy of the Keep screen awake switch, so the player screen reacts at once. */
    var keepScreenAwakeState by mutableStateOf(false)
        private set

    /** The visible bottom tabs, in their order. Compose state, so the shell and Settings agree. */
    var visibleTabsState by mutableStateOf(DEFAULT_TABS)
        private set

    /** The tab that opens when the app starts. Always one of [visibleTabsState]. */
    var defaultTabState by mutableStateOf(AppTab.Home)
        private set

    /** Whether the top corner of each tab shows the sidebar shortcuts button. */
    var sidebarShortcutsState by mutableStateOf(true)
        private set

    /** Folders the listener hid from folder browsing (the folder and its subfolders). */
    var excludedFoldersState by mutableStateOf<Set<String>>(emptySet())
        private set

    /** Recent search queries, newest first. */
    var searchHistoryState by mutableStateOf<List<String>>(emptyList())
        private set

    /** True when the Playlists section shows a grid of covers; false shows rows. */
    var playlistsGridViewState by mutableStateOf(false)
        private set

    /** True when every playlist keeps an M3U8 copy in Downloads and updates it on change. */
    var m3uSyncState by mutableStateOf(false)
        private set

    /** The playlist Bluetooth auto-play starts, when its option is chosen. */
    var bluetoothPlaylistIdState by mutableStateOf("")
        private set

    /** The Library filters that hide short songs and small albums or artists. */
    var libraryFilterState by mutableStateOf(LibraryFilter())
        private set

    /** How artist names are read in the Library, Search and Home. */
    var artistParsingState by mutableStateOf(ArtistParsing())
        private set

    /** The album-art disk cache limit, in MB. */
    var artCacheLimitMbState by mutableIntStateOf(DEFAULT_ART_CACHE_LIMIT_MB)
        private set

    /** True when the chosen lyrics folder is scanned for .lrc files when the library loads. */
    var lrcAutoScanState by mutableStateOf(true)
        private set

    /** The SAF folder tree URI the listener chose for external .lrc files, or "". */
    var lrcFolderUriState by mutableStateOf("")
        private set

    /** True when Nacre records local listening stats. */
    var listeningStatsEnabledState by mutableStateOf(true)
        private set

    /** The Home cards that are turned on or off in Settings → Appearance → Home. */
    var homeCardsState by mutableStateOf(HomeCards())
        private set

    /** The songs and albums left out of Daily Mix and Your Mix. */
    var mixExclusionsState by mutableStateOf(MixExclusions())
        private set

    /** The Your Mix collage choices: shape, motion, spacing and auto-rotate. */
    var collageSettingsState by mutableStateOf(CollageSettings())
        private set

    /** True when Keep playing tops the queue up with similar songs near its end. */
    var keepPlayingEnabledState by mutableStateOf(false)
        private set

    /** The style a new share card starts with. */
    var shareCardStyleState by mutableStateOf(ShareCardStyle.Classic)
        private set

    /** The size a new share card starts with. */
    var shareCardSizeState by mutableStateOf(ShareCardSize.Portrait)
        private set

    /** How lyrics look on the Lyrics screen: font size, highlight, duet, blur and immersive mode. */
    var lyricsDisplayState by mutableStateOf(LyricsDisplaySettings())
        private set

    /** How Now Playing paints its background and whether blur is on. */
    var nowPlayingSettingsState by mutableStateOf(NowPlayingSettings())
        private set

    /** Where artwork comes from, whether low-RAM decoding is on, and the chosen artwork folder. */
    var artworkSettingsState by mutableStateOf(ArtworkSettings())
        private set

    /** True when the palette is extracted with the High accuracy setting. */
    var paletteAccuracyState by mutableStateOf(PaletteAccuracy.Standard)
        private set

    /** Saved cover-art palettes, newest first (the art-theme cache). */
    var artPaletteEntriesState by mutableStateOf<List<ArtPaletteEntry>>(emptyList())
        private set

    /** The chosen launcher icon. */
    var appIconState by mutableStateOf(AppIcon.Default)
        private set

    /** The palette styles offered in Settings, with plain names. */
    val styles: List<Pair<PaletteStyle, String>> = listOf(
        PaletteStyle.TonalSpot to "Calm",
        PaletteStyle.Expressive to "Expressive",
        PaletteStyle.Vibrant to "Vibrant",
        PaletteStyle.Monochrome to "Mono",
    )

    /** Reads the saved choices into [ThemeSettings]. Missing values keep the defaults. */
    fun load(context: Context) {
        ProfileStore.load(context)
        val prefs = prefs(context)
        ThemeSettings.mode = decodeThemeMode(prefs.getString(KEY_THEME_MODE, null))
            ?: if (prefs.getBoolean(KEY_DARK, ThemeSettings.dark)) ThemeMode.Dark else ThemeMode.System
        ThemeSettings.dark = ThemeSettings.mode == ThemeMode.Dark
        val seedIndex = prefs.getInt(KEY_SEED, Seeds.indexOf(ThemeSettings.seed))
        val seedArgb = prefs.getInt(KEY_SEED_ARGB, Int.MIN_VALUE)
        // Seeds[0] is the null "wallpaper colours" choice, so assign directly
        // instead of skipping null with ?.let.
        ThemeSettings.seed = if (seedArgb != Int.MIN_VALUE) {
            Color(seedArgb)
        } else {
            Seeds.getOrNull(seedIndex.coerceIn(0, (Seeds.size - 1).coerceAtLeast(0)))
        }
        ThemeSettings.dynamicColor = prefs.getBoolean(KEY_DYNAMIC_COLOR, false)
        ThemeSettings.amoled = prefs.getBoolean(KEY_AMOLED, false)
        ThemeSettings.useArtworkColours = prefs.getBoolean(KEY_ART_APP_COLOURS, false)
        paletteAccuracyState = PaletteAccuracy.entries.firstOrNull {
            it.name == prefs.getString(KEY_PALETTE_ACCURACY, null)
        } ?: PaletteAccuracy.Standard
        nowPlayingSettingsState = decodeNowPlayingSettings(prefs.getString(KEY_NOW_PLAYING, null))
        val artworkFolder = prefs.getString(KEY_ARTWORK_FOLDER_URI, "").orEmpty()
        artworkSettingsState = decodeArtworkSettings(prefs.getString(KEY_ARTWORK_SETTINGS, null))
            .copy(artworkFolderUri = artworkFolder)
        artPaletteEntriesState = decodeArtPaletteCache(prefs.getString(KEY_ART_PALETTE_CACHE, null))
        appIconState = AppIcon.entries.firstOrNull {
            it.name == prefs.getString(KEY_APP_ICON, null)
        } ?: AppIcon.Default
        val styleName = prefs.getString(KEY_STYLE, null)
        PaletteStyle.entries.firstOrNull { it.name == styleName }?.let { ThemeSettings.style = it }
        keepScreenAwakeState = prefs.getBoolean(KEY_KEEP_SCREEN_AWAKE, false)
        visibleTabsState = decodeTabs(prefs.getString(KEY_TABS, null))
        defaultTabState = resolveDefaultTab(decodeDefaultTab(prefs.getString(KEY_DEFAULT_TAB, null)), visibleTabsState)
        sidebarShortcutsState = prefs.getBoolean(KEY_SIDEBAR_SHORTCUTS, true)
        excludedFoldersState = decodeFolderList(prefs.getString(KEY_EXCLUDED_FOLDERS, null))
        searchHistoryState = decodeSearchHistory(prefs.getString(KEY_SEARCH_HISTORY, null))
        playlistsGridViewState = prefs.getBoolean(KEY_PLAYLISTS_GRID, false)
        m3uSyncState = prefs.getBoolean(KEY_M3U_SYNC, false)
        bluetoothPlaylistIdState = prefs.getString(KEY_BLUETOOTH_PLAYLIST, "").orEmpty()
        libraryFilterState = sanitizeLibraryFilter(
            LibraryFilter(
                minDurationSec = prefs.getInt(KEY_LIBRARY_MIN_DURATION, 0),
                minAlbumTracks = prefs.getInt(KEY_LIBRARY_MIN_ALBUM_TRACKS, 0),
                minArtistTracks = prefs.getInt(KEY_LIBRARY_MIN_ARTIST_TRACKS, 0),
            ),
        )
        artistParsingState = ArtistParsing(
            splitSeparators = prefs.getBoolean(KEY_ARTIST_SPLIT, false),
            featuredFromTitle = prefs.getBoolean(KEY_ARTIST_FEATURED, false),
            albumArtistGrouping = prefs.getBoolean(KEY_ARTIST_ALBUM_GROUPING, false),
        )
        artCacheLimitMbState = sanitizeArtCacheLimitMb(
            prefs.getInt(KEY_ART_CACHE_LIMIT_MB, DEFAULT_ART_CACHE_LIMIT_MB),
        )
        lrcAutoScanState = prefs.getBoolean(KEY_LRC_AUTO_SCAN, true)
        lrcFolderUriState = prefs.getString(KEY_LRC_FOLDER_URI, "").orEmpty()
        listeningStatsEnabledState = prefs.getBoolean(KEY_LISTENING_STATS_ON, true)
        homeCardsState = decodeHomeCards(prefs.getString(KEY_HOME_CARDS_HIDDEN, null))
        mixExclusionsState = decodeMixExclusions(prefs.getString(KEY_MIX_EXCLUSIONS, null))
        collageSettingsState = decodeCollageSettings(prefs.getString(KEY_COLLAGE_SETTINGS, null))
        keepPlayingEnabledState = prefs.getBoolean(KEY_KEEP_PLAYING, false)
        shareCardStyleState = ShareCardStyle.entries.firstOrNull {
            it.name == prefs.getString(KEY_SHARE_CARD_STYLE, null)
        } ?: ShareCardStyle.Classic
        shareCardSizeState = ShareCardSize.entries.firstOrNull {
            it.name == prefs.getString(KEY_SHARE_CARD_SIZE, null)
        } ?: ShareCardSize.Portrait
        lyricsDisplayState = decodeLyricsDisplaySettings(prefs.getString(KEY_LYRICS_DISPLAY, null))
    }

    /** Light, dark or follow the system theme. */
    fun setThemeMode(context: Context, mode: ThemeMode) {
        ThemeSettings.mode = mode
        ThemeSettings.dark = mode == ThemeMode.Dark
        prefs(context).edit()
            .putString(KEY_THEME_MODE, mode.name)
            .putBoolean(KEY_DARK, mode == ThemeMode.Dark)
            .apply()
    }

    fun setDark(context: Context, dark: Boolean) {
        setThemeMode(context, if (dark) ThemeMode.Dark else ThemeMode.Light)
    }

    fun setSeed(context: Context, seed: Color?) {
        ThemeSettings.seed = seed
        prefs(context).edit().apply {
            putInt(KEY_SEED, Seeds.indexOf(seed))
            if (seed == null) remove(KEY_SEED_ARGB) else putInt(KEY_SEED_ARGB, seed.toArgb())
        }.apply()
    }

    fun setStyle(context: Context, style: PaletteStyle) {
        ThemeSettings.style = style
        prefs(context).edit().putString(KEY_STYLE, style.name).apply()
    }

    /** Uses the wallpaper's colours instead of the seed colour. */
    fun setDynamicColor(context: Context, enabled: Boolean) {
        ThemeSettings.dynamicColor = enabled
        prefs(context).edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
    }

    /** True black surfaces in the dark theme, for AMOLED screens. */
    fun setAmoled(context: Context, enabled: Boolean) {
        ThemeSettings.amoled = enabled
        prefs(context).edit().putBoolean(KEY_AMOLED, enabled).apply()
    }

    /** Takes the app colours from the current song's cover art. */
    fun setUseArtworkColours(context: Context, enabled: Boolean) {
        ThemeSettings.useArtworkColours = enabled
        prefs(context).edit().putBoolean(KEY_ART_APP_COLOURS, enabled).apply()
    }

    /** Applies a preset: its seed colour and palette style, with dynamic colour and cover-art colours off. */
    fun applyThemePreset(context: Context, preset: ThemePreset) {
        val seed = Color(preset.seedArgb)
        ThemeSettings.seed = seed
        ThemeSettings.style = preset.style
        ThemeSettings.dynamicColor = false
        ThemeSettings.useArtworkColours = false
        prefs(context).edit()
            .putInt(KEY_SEED, Seeds.indexOf(seed))
            .putInt(KEY_SEED_ARGB, seed.toArgb())
            .putString(KEY_STYLE, preset.style.name)
            .putBoolean(KEY_DYNAMIC_COLOR, false)
            .putBoolean(KEY_ART_APP_COLOURS, false)
            .apply()
    }

    /** Saves the palette extraction accuracy. Changing it clears the cached palettes. */
    fun setPaletteAccuracy(context: Context, accuracy: PaletteAccuracy) {
        if (accuracy == paletteAccuracyState) return
        paletteAccuracyState = accuracy
        prefs(context).edit().putString(KEY_PALETTE_ACCURACY, accuracy.name).apply()
        if (artPaletteEntriesState.isNotEmpty()) {
            artPaletteEntriesState = emptyList()
            prefs(context).edit().remove(KEY_ART_PALETTE_CACHE).apply()
        }
    }

    /** Saves the Now Playing background and blur choices. */
    fun setNowPlayingSettings(context: Context, settings: NowPlayingSettings) {
        if (settings == nowPlayingSettingsState) return
        nowPlayingSettingsState = settings
        prefs(context).edit().putString(KEY_NOW_PLAYING, encodeNowPlayingSettings(settings)).apply()
    }

    /** Saves the artwork sources, low-RAM decoding and the chosen artwork folder. */
    fun setArtworkSettings(context: Context, settings: ArtworkSettings) {
        if (settings == artworkSettingsState) return
        val previous = artworkSettingsState
        artworkSettingsState = settings
        val artworkChanged = previous.embedded != settings.embedded ||
            previous.folderCovers != settings.folderCovers ||
            previous.artistImages != settings.artistImages ||
            previous.artworkFolderUri != settings.artworkFolderUri
        prefs(context).edit().apply {
            putString(KEY_ARTWORK_SETTINGS, encodeArtworkSettings(settings))
            putString(KEY_ARTWORK_FOLDER_URI, settings.artworkFolderUri)
            if (artworkChanged) remove(KEY_ART_PALETTE_CACHE)
        }.apply()
        if (artworkChanged && artPaletteEntriesState.isNotEmpty()) {
            artPaletteEntriesState = emptyList()
        }
    }

    /** Saves the SAF folder used for folder cover files and local artist images. */
    fun setArtworkFolderUri(context: Context, uri: String) {
        setArtworkSettings(context, artworkSettingsState.copy(artworkFolderUri = uri))
    }

    /** Saves the art-theme palette cache ("" stores nothing). */
    fun setArtPaletteEntries(context: Context, entries: List<ArtPaletteEntry>) {
        if (entries == artPaletteEntriesState) return
        artPaletteEntriesState = entries
        prefs(context).edit().apply {
            if (entries.isEmpty()) remove(KEY_ART_PALETTE_CACHE)
            else putString(KEY_ART_PALETTE_CACHE, encodeArtPaletteCache(entries))
        }.apply()
    }

    /** Saves the chosen launcher icon. */
    fun setAppIcon(context: Context, icon: AppIcon) {
        if (icon == appIconState) return
        appIconState = icon
        prefs(context).edit().putString(KEY_APP_ICON, icon.name).apply()
    }

    /** Whether a countdown sleep timer fades the volume out before pausing. */
    fun sleepFadeOut(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SLEEP_FADE, true)

    fun setSleepFadeOut(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SLEEP_FADE, enabled).apply()
    }

    /** How long the play/pause volume fade lasts, in milliseconds. Zero turns it off. */
    fun playPauseFadeMs(context: Context): Int = sanitizePlayPauseFadeMs(
        prefs(context).getInt(KEY_PLAY_PAUSE_FADE_MS, DEFAULT_PLAY_PAUSE_FADE_MS),
    )

    fun setPlayPauseFadeMs(context: Context, ms: Int) {
        prefs(context).edit().putInt(KEY_PLAY_PAUSE_FADE_MS, sanitizePlayPauseFadeMs(ms)).apply()
    }

    /** Whether the queue wraps from the last song back to the first with repeat off. */
    fun circularQueue(context: Context): Boolean =
        prefs(context).getBoolean(KEY_CIRCULAR_QUEUE, false)

    fun setCircularQueue(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_CIRCULAR_QUEUE, enabled).apply()
    }

    /** The repeat choice on the repeat button. Missing or unknown values mean Off. */
    fun repeatMode(context: Context): RepeatMode {
        val name = prefs(context).getString(KEY_REPEAT_MODE, null)
        return RepeatMode.entries.firstOrNull { it.name == name } ?: RepeatMode.Off
    }

    fun setRepeatMode(context: Context, mode: RepeatMode) {
        prefs(context).edit().putString(KEY_REPEAT_MODE, mode.name).apply()
    }

    /** Whether each song crossfades into the next one by default. */
    fun crossfadeEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_CROSSFADE_ENABLED, false)

    fun setCrossfadeEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_CROSSFADE_ENABLED, enabled).apply()
    }

    /** How long the default crossfade lasts, in milliseconds (1 to 12 seconds). */
    fun crossfadeMs(context: Context): Int = sanitizeCrossfadeMs(
        prefs(context).getInt(KEY_CROSSFADE_MS, DEFAULT_CROSSFADE_MS),
    )

    fun setCrossfadeMs(context: Context, ms: Int) {
        prefs(context).edit().putInt(KEY_CROSSFADE_MS, sanitizeCrossfadeMs(ms)).apply()
    }

    /** The curve used by the default crossfade and by pair rules without their own curve. */
    fun crossfadeCurve(context: Context): CrossfadeCurve {
        val name = prefs(context).getString(KEY_CROSSFADE_CURVE, null)
        return CrossfadeCurve.entries.firstOrNull { it.name == name } ?: DEFAULT_CROSSFADE_CURVE
    }

    fun setCrossfadeCurve(context: Context, curve: CrossfadeCurve) {
        prefs(context).edit().putString(KEY_CROSSFADE_CURVE, curve.name).apply()
    }

    /** Whether songs with matching tempo tags crossfade on whole bars with a smooth curve. */
    fun smartCrossfadeEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SMART_CROSSFADE, false)

    fun setSmartCrossfadeEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SMART_CROSSFADE, enabled).apply()
    }

    /** Whether ExoPlayer jumps over silent parts of a song while it plays. */
    fun skipSilenceEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SKIP_SILENCE, false)

    fun setSkipSilenceEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SKIP_SILENCE, enabled).apply()
    }

    /** The playback speed for songs without their own speed, in 0.05x steps from 0.25x to 3x. */
    fun playbackSpeed(context: Context): Float =
        sanitizePlaybackSpeed(prefs(context).getFloat(KEY_PLAYBACK_SPEED, DEFAULT_PLAYBACK_SPEED))

    fun setPlaybackSpeed(context: Context, speed: Float) {
        prefs(context).edit().putFloat(KEY_PLAYBACK_SPEED, sanitizePlaybackSpeed(speed)).apply()
    }

    /** How the Previous button behaves. Missing or unknown values mean Restart track. */
    fun previousButtonMode(context: Context): PreviousButtonMode {
        val name = prefs(context).getString(KEY_PREVIOUS_BUTTON, null)
        return PreviousButtonMode.entries.firstOrNull { it.name == name } ?: PreviousButtonMode.RestartTrack
    }

    fun setPreviousButtonMode(context: Context, mode: PreviousButtonMode) {
        prefs(context).edit().putString(KEY_PREVIOUS_BUTTON, mode.name).apply()
    }

    /** Whether pressing next or previous while paused starts playback. */
    fun autoPlayOnSkip(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_PLAY_ON_SKIP, true)

    fun setAutoPlayOnSkip(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_PLAY_ON_SKIP, enabled).apply()
    }

    /** Whether the Queue screen shows the songs played before the current one. */
    fun queueHistoryEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_QUEUE_HISTORY, false)

    fun setQueueHistoryEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_QUEUE_HISTORY, enabled).apply()
    }

    /** Whether shuffle was on. Only kept while Persistent shuffle is on. */
    fun shuffleEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHUFFLE_ENABLED, false)

    fun setShuffleEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHUFFLE_ENABLED, enabled).apply()
    }

    /** What shuffle mixes when it is turned on. Missing or unknown values mean Current queue. */
    fun shuffleScope(context: Context): ShuffleScope {
        val name = prefs(context).getString(KEY_SHUFFLE_SCOPE, null)
        return ShuffleScope.entries.firstOrNull { it.name == name } ?: ShuffleScope.CurrentQueue
    }

    fun setShuffleScope(context: Context, scope: ShuffleScope) {
        prefs(context).edit().putString(KEY_SHUFFLE_SCOPE, scope.name).apply()
    }

    /** Whether liked songs come earlier and more often when the queue is shuffled. */
    fun shuffleFavorLiked(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHUFFLE_FAVOR_LIKED, false)

    fun setShuffleFavorLiked(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHUFFLE_FAVOR_LIKED, enabled).apply()
    }

    /** Whether two songs by the same artist are kept apart in the shuffle. */
    fun shuffleSpreadArtists(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHUFFLE_SPREAD_ARTISTS, false)

    fun setShuffleSpreadArtists(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHUFFLE_SPREAD_ARTISTS, enabled).apply()
    }

    /** Whether shuffle on/off and the original queue order survive an app or service restart. */
    fun shufflePersistent(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHUFFLE_PERSISTENT, true)

    fun setShufflePersistent(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHUFFLE_PERSISTENT, enabled).apply()
    }

    /** The track ids of the queue in its order before shuffle was turned on. */
    fun shuffleOriginalOrder(context: Context): List<Long> =
        decodeTrackIds(prefs(context).getString(KEY_SHUFFLE_ORIGINAL_ORDER, null))

    fun setShuffleOriginalOrder(context: Context, ids: List<Long>) {
        prefs(context).edit().putString(KEY_SHUFFLE_ORIGINAL_ORDER, encodeTrackIds(ids)).apply()
    }

    /** Forgets the saved shuffle switch and original order, for when Persistent shuffle is turned off. */
    fun clearShuffleState(context: Context) {
        prefs(context).edit()
            .remove(KEY_SHUFFLE_ENABLED)
            .remove(KEY_SHUFFLE_ORIGINAL_ORDER)
            .apply()
    }

    /** The shuffle rules saved in Settings. */
    fun shuffleRules(context: Context): ShuffleRules = ShuffleRules(
        favorLiked = shuffleFavorLiked(context),
        spreadArtists = shuffleSpreadArtists(context),
    )

    /** The saved shuffle choices, read fresh when shuffle is turned on. */
    fun shuffleConfig(context: Context): ShuffleConfig {
        val persistent = shufflePersistent(context)
        return ShuffleConfig(
            enabled = persistent && shuffleEnabled(context),
            scope = shuffleScope(context),
            rules = shuffleRules(context),
            persistent = persistent,
        )
    }

    /** The ids of the liked (hearted) songs. */
    fun likedTrackIds(context: Context): Set<Long> =
        decodeTrackIds(prefs(context).getString(KEY_LIKED_TRACKS, null)).toSet()

    fun setLikedTrackIds(context: Context, ids: Set<Long>) {
        prefs(context).edit().putString(KEY_LIKED_TRACKS, encodeTrackIds(ids.sorted())).apply()
    }

    /** How ReplayGain sets each song's volume. Missing or unknown values mean Off. */
    fun replayGainMode(context: Context): ReplayGainMode {
        val name = prefs(context).getString(KEY_REPLAYGAIN_MODE, null)
        return ReplayGainMode.entries.firstOrNull { it.name == name } ?: ReplayGainMode.Off
    }

    fun setReplayGainMode(context: Context, mode: ReplayGainMode) {
        prefs(context).edit().putString(KEY_REPLAYGAIN_MODE, mode.name).apply()
    }

    /** The ReplayGain pre-amp in dB, from -12 to +12 in 0.5 dB steps. */
    fun replayGainPreampDb(context: Context): Double =
        sanitizePreampDb(prefs(context).getFloat(KEY_REPLAYGAIN_PREAMP, 0f).toDouble())

    fun setReplayGainPreampDb(context: Context, db: Double) {
        prefs(context).edit().putFloat(KEY_REPLAYGAIN_PREAMP, sanitizePreampDb(db).toFloat()).apply()
    }

    /** Whether ReplayGain lowers the gain when a song's peak would go above full scale. */
    fun replayGainPreventClipping(context: Context): Boolean =
        prefs(context).getBoolean(KEY_REPLAYGAIN_CLIPPING, true)

    fun setReplayGainPreventClipping(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_REPLAYGAIN_CLIPPING, enabled).apply()
    }

    /** Whether songs without loudness data are analysed locally while the phone charges. */
    fun analyzeWhileCharging(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ANALYZE_WHILE_CHARGING, true)

    fun setAnalyzeWhileCharging(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ANALYZE_WHILE_CHARGING, enabled).apply()
    }

    /** Everything ReplayGain needs for one song, read fresh as songs change. */
    fun replayGainSettings(context: Context): ReplayGainSettings = ReplayGainSettings(
        mode = replayGainMode(context),
        preampDb = replayGainPreampDb(context),
        preventClipping = replayGainPreventClipping(context),
        analyzeWhileCharging = analyzeWhileCharging(context),
    )

    /** The saved local loudness analysis results as text (see encodeAnalysedLoudness). */
    fun analysedLoudness(context: Context): String =
        prefs(context).getString(KEY_ANALYSED_LOUDNESS, "").orEmpty()

    fun setAnalysedLoudness(context: Context, text: String) {
        prefs(context).edit().putString(KEY_ANALYSED_LOUDNESS, text).apply()
    }

    /** Whether the system equaliser is on. */
    fun equalizerEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_EQUALIZER_ENABLED, false)

    fun setEqualizerEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_EQUALIZER_ENABLED, enabled).apply()
    }

    /** The chosen equaliser preset: -1 for Custom, otherwise a device preset index. */
    fun equalizerPreset(context: Context): Int =
        sanitizeEqPreset(prefs(context).getInt(KEY_EQUALIZER_PRESET, EQ_DEFAULT_PRESET))

    fun setEqualizerPreset(context: Context, preset: Int) {
        prefs(context).edit().putInt(KEY_EQUALIZER_PRESET, sanitizeEqPreset(preset)).apply()
    }

    /** The equaliser band levels in millibels, as saved by the equaliser controller. */
    fun equalizerBands(context: Context): List<Short> =
        decodeEqBands(prefs(context).getString(KEY_EQUALIZER_BANDS, null))

    fun setEqualizerBands(context: Context, levelsMb: List<Short>) {
        prefs(context).edit().putString(KEY_EQUALIZER_BANDS, encodeEqBands(levelsMb)).apply()
    }

    /** The saved equaliser choices. */
    fun equalizerSettings(context: Context): EqualizerSettings = EqualizerSettings(
        enabled = equalizerEnabled(context),
        preset = equalizerPreset(context),
        bandLevelsMb = equalizerBands(context),
    )

    /** The saved custom transitions for chosen song pairs, in the order they were added. */
    fun crossfadeRules(context: Context): List<CrossfadeRule> =
        decodeCrossfadeRules(prefs(context).getString(KEY_CROSSFADE_RULES, "").orEmpty())

    fun setCrossfadeRules(context: Context, rules: List<CrossfadeRule>) {
        prefs(context).edit().putString(KEY_CROSSFADE_RULES, encodeCrossfadeRules(rules)).apply()
    }

    /** Everything a crossfade decision needs, read fresh for each transition. */
    fun crossfadeConfig(context: Context): CrossfadeConfig = CrossfadeConfig(
        enabled = crossfadeEnabled(context),
        durationMs = crossfadeMs(context),
        curve = crossfadeCurve(context),
        rules = crossfadeRules(context),
        smartEnabled = smartCrossfadeEnabled(context),
    )

    /** Whether the screen stays on while music plays. */
    fun keepScreenAwake(context: Context): Boolean =
        prefs(context).getBoolean(KEY_KEEP_SCREEN_AWAKE, false)

    fun setKeepScreenAwake(context: Context, enabled: Boolean) {
        keepScreenAwakeState = enabled
        prefs(context).edit().putBoolean(KEY_KEEP_SCREEN_AWAKE, enabled).apply()
    }

    /** Whether rhythm haptics follows the music through the phone's haptic motor. */
    fun rhythmHaptics(context: Context): Boolean =
        prefs(context).getBoolean(KEY_RHYTHM_HAPTICS, false)

    fun setRhythmHaptics(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_RHYTHM_HAPTICS, enabled).apply()
    }

    /** Whether playback resumes when a headset connects again after a headset pause (on by default). */
    fun headsetResume(context: Context): Boolean =
        prefs(context).getBoolean(KEY_HEADSET_RESUME, true)

    fun setHeadsetResume(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_HEADSET_RESUME, enabled).apply()
    }

    /** What starts when a Bluetooth audio device connects. Missing or unknown values mean Off. */
    fun bluetoothAutoPlay(context: Context): BluetoothAutoPlay =
        parseBluetoothAutoPlay(prefs(context).getString(KEY_BLUETOOTH_AUTOPLAY, null))

    fun setBluetoothAutoPlay(context: Context, option: BluetoothAutoPlay) {
        prefs(context).edit().putString(KEY_BLUETOOTH_AUTOPLAY, option.name).apply()
    }

    /** The last saved queue for playback resumption and the Last queue tile, or null when there is none. */
    fun lastQueue(context: Context): QueueSnapshot? =
        decodeQueueSnapshot(prefs(context).getString(KEY_LAST_QUEUE, null))

    fun setLastQueue(context: Context, snapshot: QueueSnapshot?) {
        val text = snapshot?.let { encodeQueueSnapshot(it) }.orEmpty()
        prefs(context).edit().apply {
            if (text.isEmpty()) remove(KEY_LAST_QUEUE) else putString(KEY_LAST_QUEUE, text)
        }.apply()
    }

    /** Forgets the saved last queue (the queue was cleared). */
    fun clearLastQueue(context: Context) {
        prefs(context).edit().remove(KEY_LAST_QUEUE).apply()
    }

    /** Shows or hides a bottom tab and saves the visible tabs. The last visible tab stays visible. */
    fun setTabVisible(context: Context, tab: AppTab, visible: Boolean) {
        val updated = withTabVisible(visibleTabsState, tab, visible)
        if (updated == visibleTabsState) return
        visibleTabsState = updated
        defaultTabState = resolveDefaultTab(defaultTabState, updated)
        prefs(context).edit()
            .putString(KEY_TABS, encodeTabs(updated))
            .putString(KEY_DEFAULT_TAB, defaultTabState.name)
            .apply()
    }

    /** Moves a visible tab one place up (towards the start) or down and saves the order. */
    fun moveVisibleTab(context: Context, tab: AppTab, up: Boolean) {
        val updated = withMovedTab(visibleTabsState, tab, up)
        if (updated == visibleTabsState) return
        visibleTabsState = updated
        prefs(context).edit().putString(KEY_TABS, encodeTabs(updated)).apply()
    }

    /** Chooses the tab that opens when the app starts. A hidden tab falls back to the first visible tab. */
    fun setDefaultTab(context: Context, tab: AppTab) {
        val resolved = resolveDefaultTab(tab, visibleTabsState)
        if (resolved == defaultTabState) return
        defaultTabState = resolved
        prefs(context).edit().putString(KEY_DEFAULT_TAB, resolved.name).apply()
    }

    /** Turns the sidebar shortcuts button in the tab headers on or off and saves the choice. */
    fun setSidebarShortcuts(context: Context, enabled: Boolean) {
        sidebarShortcutsState = enabled
        prefs(context).edit().putBoolean(KEY_SIDEBAR_SHORTCUTS, enabled).apply()
    }

    /** Hides a folder (and its subfolders) from folder browsing and saves the choice. */
    fun excludeFolder(context: Context, path: String) {
        val folder = folderPathOf(path)
        if (folder.isEmpty() || folder in excludedFoldersState) return
        excludedFoldersState = excludedFoldersState + folder
        prefs(context).edit().putString(KEY_EXCLUDED_FOLDERS, encodeFolderList(excludedFoldersState)).apply()
    }

    /** Shows a hidden folder in folder browsing again and saves the choice. */
    fun includeFolder(context: Context, path: String) {
        val folder = folderPathOf(path)
        if (folder !in excludedFoldersState) return
        excludedFoldersState = excludedFoldersState - folder
        prefs(context).edit().putString(KEY_EXCLUDED_FOLDERS, encodeFolderList(excludedFoldersState)).apply()
    }

    /** Adds a query to the recent searches (newest first, no duplicates) and saves it. */
    fun addSearchHistory(context: Context, query: String) {
        val updated = nextSearchHistory(searchHistoryState, query)
        if (updated == searchHistoryState) return
        searchHistoryState = updated
        prefs(context).edit().putString(KEY_SEARCH_HISTORY, encodeSearchHistory(updated)).apply()
    }

    /** Forgets the recent searches. */
    fun clearSearchHistory(context: Context) {
        if (searchHistoryState.isEmpty()) return
        searchHistoryState = emptyList()
        prefs(context).edit().remove(KEY_SEARCH_HISTORY).apply()
    }

    /** The saved playlists as text (see encodePlaylists). */
    fun playlistsText(context: Context): String =
        prefs(context).getString(KEY_PLAYLISTS, "").orEmpty()

    fun setPlaylistsText(context: Context, text: String) {
        prefs(context).edit().putString(KEY_PLAYLISTS, text).apply()
    }

    /** The saved smart playlists as text (see encodeSmartPlaylists). */
    fun smartPlaylistsText(context: Context): String =
        prefs(context).getString(KEY_SMART_PLAYLISTS, "").orEmpty()

    fun setSmartPlaylistsText(context: Context, text: String) {
        prefs(context).edit().putString(KEY_SMART_PLAYLISTS, text).apply()
    }

    /** Switches the Playlists section between a grid of covers and a list of rows and saves the choice. */
    fun setPlaylistsGridView(context: Context, grid: Boolean) {
        playlistsGridViewState = grid
        prefs(context).edit().putBoolean(KEY_PLAYLISTS_GRID, grid).apply()
    }

    /** Turns M3U8 copies in Downloads on or off and saves the choice. */
    fun setM3uSync(context: Context, enabled: Boolean) {
        m3uSyncState = enabled
        prefs(context).edit().putBoolean(KEY_M3U_SYNC, enabled).apply()
    }

    /** The playlist id saved for Bluetooth auto-play, read straight from preferences for the service. */
    fun bluetoothPlaylistId(context: Context): String =
        prefs(context).getString(KEY_BLUETOOTH_PLAYLIST, "").orEmpty().trim()

    /** Saves the playlist that Bluetooth auto-play starts (its id, or "" for none). */
    fun setBluetoothPlaylistId(context: Context, id: String) {
        bluetoothPlaylistIdState = id.trim()
        prefs(context).edit().putString(KEY_BLUETOOTH_PLAYLIST, id.trim()).apply()
    }

    /** Saves the Library filters (song length, songs per album and songs per artist). */
    fun setLibraryFilter(context: Context, filter: LibraryFilter) {
        val clean = sanitizeLibraryFilter(filter)
        if (clean == libraryFilterState) return
        libraryFilterState = clean
        prefs(context).edit()
            .putInt(KEY_LIBRARY_MIN_DURATION, clean.minDurationSec)
            .putInt(KEY_LIBRARY_MIN_ALBUM_TRACKS, clean.minAlbumTracks)
            .putInt(KEY_LIBRARY_MIN_ARTIST_TRACKS, clean.minArtistTracks)
            .apply()
    }

    /** Saves the artist parsing switches (separators, featured artists and album-artist grouping). */
    fun setArtistParsing(context: Context, parsing: ArtistParsing) {
        if (parsing == artistParsingState) return
        artistParsingState = parsing
        prefs(context).edit()
            .putBoolean(KEY_ARTIST_SPLIT, parsing.splitSeparators)
            .putBoolean(KEY_ARTIST_FEATURED, parsing.featuredFromTitle)
            .putBoolean(KEY_ARTIST_ALBUM_GROUPING, parsing.albumArtistGrouping)
            .apply()
    }

    /** The saved album-art cache limit, in MB. */
    fun artCacheLimitMb(context: Context): Int =
        sanitizeArtCacheLimitMb(prefs(context).getInt(KEY_ART_CACHE_LIMIT_MB, DEFAULT_ART_CACHE_LIMIT_MB))

    fun setArtCacheLimitMb(context: Context, mb: Int) {
        val clean = sanitizeArtCacheLimitMb(mb)
        artCacheLimitMbState = clean
        prefs(context).edit().putInt(KEY_ART_CACHE_LIMIT_MB, clean).apply()
    }

    /** Turns the automatic scan of the chosen lyrics folder on or off and saves the choice. */
    fun setLrcAutoScan(context: Context, enabled: Boolean) {
        lrcAutoScanState = enabled
        prefs(context).edit().putBoolean(KEY_LRC_AUTO_SCAN, enabled).apply()
    }

    /** Saves the chosen lyrics folder tree URI ("" for none). */
    fun setLrcFolderUri(context: Context, uri: String) {
        val clean = uri.trim()
        lrcFolderUriState = clean
        prefs(context).edit().putString(KEY_LRC_FOLDER_URI, clean).apply()
    }

    // --- Listening stats, bookmarks and Home cards ---------------------------------

    /** True when Nacre records local listening stats. */
    fun listeningStatsEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_LISTENING_STATS_ON, true)

    /** Turns recording on or off and saves the choice. Saved stats are kept when it is off. */
    fun setListeningStatsEnabled(context: Context, enabled: Boolean) {
        listeningStatsEnabledState = enabled
        prefs(context).edit().putBoolean(KEY_LISTENING_STATS_ON, enabled).apply()
    }

    /** The saved listening stats as text (see encodeListeningStats). */
    fun listeningStatsText(context: Context): String =
        prefs(context).getString(KEY_LISTENING_STATS, "").orEmpty()

    /** Saves the listening stats text ("" clears them). */
    fun setListeningStatsText(context: Context, text: String) {
        prefs(context).edit().putString(KEY_LISTENING_STATS, text).apply()
    }

    /** The saved audio bookmarks as text (see encodeBookmarks). */
    fun bookmarksText(context: Context): String =
        prefs(context).getString(KEY_BOOKMARKS, "").orEmpty()

    /** Saves the audio bookmarks text ("" deletes them all). */
    fun setBookmarksText(context: Context, text: String) {
        prefs(context).edit().putString(KEY_BOOKMARKS, text).apply()
    }

    /** Shows or hides one Home card and saves the choice. */
    fun setHomeCardVisible(context: Context, card: HomeCard, visible: Boolean) {
        val updated = homeCardsState.with(card, visible)
        if (updated == homeCardsState) return
        homeCardsState = updated
        prefs(context).edit().putString(KEY_HOME_CARDS_HIDDEN, encodeHomeCards(updated)).apply()
    }

    // --- Mixes, Keep playing, Your Mix collage and share cards ---------------------

    /** Leaves [trackId] out of Daily Mix and Your Mix ([excluded] true) or puts it back, and saves. */
    fun setMixTrackExcluded(context: Context, trackId: Long, excluded: Boolean) {
        val ids = if (excluded) mixExclusionsState.trackIds + trackId else mixExclusionsState.trackIds - trackId
        val updated = mixExclusionsState.copy(trackIds = ids)
        if (updated == mixExclusionsState) return
        mixExclusionsState = updated
        prefs(context).edit().putString(KEY_MIX_EXCLUSIONS, encodeMixExclusions(updated)).apply()
    }

    /** Leaves [album] out of Daily Mix and Your Mix ([excluded] true) or puts it back, and saves. */
    fun setMixAlbumExcluded(context: Context, album: String, excluded: Boolean) {
        val key = mixAlbumKey(album)
        if (key.isEmpty()) return
        val albums = if (excluded) mixExclusionsState.albums + key else mixExclusionsState.albums - key
        val updated = mixExclusionsState.copy(albums = albums)
        if (updated == mixExclusionsState) return
        mixExclusionsState = updated
        prefs(context).edit().putString(KEY_MIX_EXCLUSIONS, encodeMixExclusions(updated)).apply()
    }

    /** Forgets every song and album exclusion. */
    fun clearMixExclusions(context: Context) {
        if (mixExclusionsState.isEmpty) return
        mixExclusionsState = MixExclusions()
        prefs(context).edit().remove(KEY_MIX_EXCLUSIONS).apply()
    }

    /** Saves the Your Mix collage choices (shape, motion, spacing and auto-rotate). */
    fun setCollageSettings(context: Context, settings: CollageSettings) {
        if (settings == collageSettingsState) return
        collageSettingsState = settings
        prefs(context).edit().putString(KEY_COLLAGE_SETTINGS, encodeCollageSettings(settings)).apply()
    }

    /** Turns Keep playing on or off and saves the choice. */
    fun setKeepPlayingEnabled(context: Context, enabled: Boolean) {
        if (enabled == keepPlayingEnabledState) return
        keepPlayingEnabledState = enabled
        prefs(context).edit().putBoolean(KEY_KEEP_PLAYING, enabled).apply()
    }

    /** Saves the style a new share card starts with. */
    fun setShareCardStyle(context: Context, style: ShareCardStyle) {
        if (style == shareCardStyleState) return
        shareCardStyleState = style
        prefs(context).edit().putString(KEY_SHARE_CARD_STYLE, style.name).apply()
    }

    /** Saves the size a new share card starts with. */
    fun setShareCardSize(context: Context, size: ShareCardSize) {
        if (size == shareCardSizeState) return
        shareCardSizeState = size
        prefs(context).edit().putString(KEY_SHARE_CARD_SIZE, size.name).apply()
    }

    // --- Lyrics display, importing and editing -------------------------------------

    /** Saves the lyrics display choices (font size, highlight style, word highlight, duet, blur, immersive). */
    fun setLyricsDisplay(context: Context, settings: LyricsDisplaySettings) {
        val clean = sanitizeLyricsDisplaySettings(settings)
        if (clean == lyricsDisplayState) return
        lyricsDisplayState = clean
        prefs(context).edit().putString(KEY_LYRICS_DISPLAY, encodeLyricsDisplaySettings(clean)).apply()
    }

    /** The saved imported or edited lyrics as text (see encodeImportedLyrics). */
    fun importedLyricsText(context: Context): String =
        prefs(context).getString(KEY_IMPORTED_LYRICS, "").orEmpty()

    /** Saves the imported or edited lyrics text; "" removes them all. */
    fun setImportedLyricsText(context: Context, text: String) {
        prefs(context).edit().apply {
            if (text.isEmpty()) remove(KEY_IMPORTED_LYRICS) else putString(KEY_IMPORTED_LYRICS, text)
        }.apply()
    }

    /**
     * Preference keys that backups leave out: caches, playback session state,
     * likes (restored separately by matching song details) and the data groups
     * that have their own backup sections (playlists, bookmarks, lyrics,
     * transitions and stats).
     */
    val backupExcludedKeys: Set<String> = setOf(
        KEY_LAST_QUEUE,
        KEY_ART_PALETTE_CACHE,
        KEY_ANALYSED_LOUDNESS,
        KEY_LIKED_TRACKS,
        KEY_SHUFFLE_ENABLED,
        KEY_SHUFFLE_ORIGINAL_ORDER,
        KEY_PLAYLISTS,
        KEY_SMART_PLAYLISTS,
        KEY_LISTENING_STATS,
        KEY_BOOKMARKS,
        KEY_IMPORTED_LYRICS,
        KEY_CROSSFADE_RULES,
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
