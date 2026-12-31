package app.phonokeep.player.settings

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import app.phonokeep.player.artwork.ArtworkSettings
import app.phonokeep.player.artwork.decodeArtworkSettings
import app.phonokeep.player.artwork.encodeArtworkSettings
import app.phonokeep.player.playback.CrossfadeConfig
import app.phonokeep.player.playback.EQ_DEFAULT_PRESET
import app.phonokeep.player.playback.EqualizerSettings
import app.phonokeep.player.playback.ReplayGainMode
import app.phonokeep.player.playback.ReplayGainSettings
import app.phonokeep.player.playback.CrossfadeCurve
import app.phonokeep.player.playback.CrossfadeRule
import app.phonokeep.player.playback.DEFAULT_CROSSFADE_CURVE
import app.phonokeep.player.playback.DEFAULT_CROSSFADE_MS
import app.phonokeep.player.playback.DEFAULT_PLAY_PAUSE_FADE_MS
import app.phonokeep.player.playback.DEFAULT_PLAYBACK_SPEED
import app.phonokeep.player.playback.PreviousButtonMode
import app.phonokeep.player.playback.decodeCrossfadeRules
import app.phonokeep.player.playback.decodeEqBands
import app.phonokeep.player.playback.encodeCrossfadeRules
import app.phonokeep.player.playback.encodeEqBands
import app.phonokeep.player.playback.sanitizeEqPreset
import app.phonokeep.player.playback.sanitizePreampDb
import app.phonokeep.player.playback.sanitizeCrossfadeMs
import app.phonokeep.player.playback.sanitizePlayPauseFadeMs
import app.phonokeep.player.playback.sanitizePlaybackSpeed
import app.phonokeep.player.library.ArtistParsing
import app.phonokeep.player.library.DEFAULT_ART_CACHE_LIMIT_MB
import app.phonokeep.player.library.LibraryFilter
import app.phonokeep.player.library.decodeFolderList
import app.phonokeep.player.library.decodeSearchHistory
import app.phonokeep.player.library.encodeFolderList
import app.phonokeep.player.library.encodeSearchHistory
import app.phonokeep.player.library.folderPathOf
import app.phonokeep.player.library.nextSearchHistory
import app.phonokeep.player.library.sanitizeArtCacheLimitMb
import app.phonokeep.player.library.sanitizeLibraryFilter
import app.phonokeep.player.player.RepeatMode
import app.phonokeep.player.player.ShuffleConfig
import app.phonokeep.player.player.ShuffleRules
import app.phonokeep.player.player.ShuffleScope
import app.phonokeep.player.player.QueueSnapshot
import app.phonokeep.player.player.decodeLongTrackPositions
import app.phonokeep.player.player.decodeQueueSnapshot
import app.phonokeep.player.player.decodeTrackIds
import app.phonokeep.player.player.encodeLongTrackPositions
import app.phonokeep.player.player.encodeQueueSnapshot
import app.phonokeep.player.player.encodeTrackIds
import app.phonokeep.player.lyrics.LyricsDisplaySettings
import app.phonokeep.player.lyrics.decodeLyricsSongDelays
import app.phonokeep.player.lyrics.encodeLyricsSongDelays
import app.phonokeep.player.lyrics.sanitizeLyricsDelayMs
import app.phonokeep.player.lyrics.sanitizeLyricsTextScale
import app.phonokeep.player.sleep.SavedSleepCountdown
import app.phonokeep.player.sleep.decodeSavedSleepCountdown
import app.phonokeep.player.sleep.encodeSavedSleepCountdown
import app.phonokeep.player.mixes.MixExclusions
import app.phonokeep.player.mixes.decodeMixExclusions
import app.phonokeep.player.mixes.encodeMixExclusions
import app.phonokeep.player.mixes.mixAlbumKey
import app.phonokeep.player.system.BluetoothAutoPlay
import app.phonokeep.player.system.parseBluetoothAutoPlay
import app.phonokeep.player.ui.theme.CodaAccent
import app.phonokeep.player.ui.theme.CodaThemeMode

/**
 * Saves the app's feature choices (playback, library, mixes, lyrics files,
 * stats, system integration) in SharedPreferences so they survive an app
 * restart. The values the player reacts to at once also live in Compose
 * state here; this writes and reads them.
 */
object AppSettings {
    internal const val PREFS_NAME = "phonokeep_settings"
    private const val KEY_SLEEP_FADE = "sleep_fade_out"
    private const val KEY_SLEEP_EXTEND_TO_END = "sleep_extend_to_end"
    private const val KEY_SLEEP_TIMER = "sleep_timer_countdown"
    private const val KEY_LYRICS_TEXT_SCALE = "lyrics_text_scale"
    private const val KEY_LYRICS_BOLD = "lyrics_bold"
    private const val KEY_LYRICS_CENTERED = "lyrics_centered"
    private const val KEY_LYRICS_DELAY_MS = "lyrics_delay_ms"
    private const val KEY_LYRICS_SONG_DELAYS = "lyrics_song_delays"
    private const val KEY_LYRICS_BACKDROP_BLUR = "lyrics_backdrop_blur"
    private const val KEY_LYRICS_FOLLOW = "lyrics_follow"
    private const val KEY_LYRICS_WORD_ANIMATION = "lyrics_word_animation"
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
    private const val KEY_HAPTIC_FEEDBACK = "haptic_feedback"
    private const val KEY_HEADSET_RESUME = "headset_resume"
    private const val KEY_BLUETOOTH_AUTOPLAY = "bluetooth_autoplay"
    private const val KEY_LAST_QUEUE = "last_queue"
    private const val KEY_LONG_TRACK_POSITIONS = "long_track_positions"
    private const val KEY_DIAGNOSTICS_LOG = "diagnostics_log"
    private const val KEY_EXCLUDED_FOLDERS = "excluded_folders"
    private const val KEY_SEARCH_HISTORY = "search_history"
    private const val KEY_PLAYLISTS = "playlists"
    private const val KEY_SMART_PLAYLISTS = "smart_playlists"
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
    private const val KEY_MIX_EXCLUSIONS = "mix_exclusions"
    private const val KEY_KEEP_PLAYING = "keep_playing"
    private const val KEY_IMPORTED_LYRICS = "imported_lyrics"
    private const val KEY_ARTWORK_SETTINGS = "artwork_settings"
    private const val KEY_ARTWORK_FOLDER_URI = "artwork_folder_uri"
    private const val KEY_ACCENT_COLOR = "accent_color"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_ONBOARDING_DONE = "onboarding_done"
    private const val KEY_AUDIO_BADGE = "audio_quality_badge"
    private const val KEY_AUTO_UPDATE_CHECK = "auto_update_check"

    /** In-process copy of the Keep screen awake switch, so the player screen reacts at once. */
    var keepScreenAwakeState by mutableStateOf(false)
        private set
    /** True when the player shows the audio quality badge (FLAC, MP3, ...) under the progress bar. */
    var audioBadgeState by mutableStateOf(true)
        private set
    /** True when the app may look for updates by itself when it opens and returns to the front. */
    var autoUpdateCheckState by mutableStateOf(true)
        private set
    /** Folders the listener hid from folder browsing (the folder and its subfolders). */
    var excludedFoldersState by mutableStateOf<Set<String>>(emptySet())
        private set

    /** Recent search queries, newest first. */
    var searchHistoryState by mutableStateOf<List<String>>(emptyList())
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

    /** True when Phonokeep records local listening stats. */
    var listeningStatsEnabledState by mutableStateOf(true)
        private set
    /** The songs and albums left out of Daily Mix and Your Mix. */
    var mixExclusionsState by mutableStateOf(MixExclusions())
        private set

    /** True when Keep playing tops the queue up with similar songs near its end. */
    var keepPlayingEnabledState by mutableStateOf(false)
        private set
    /** Where artwork comes from, whether low-RAM decoding is on, and the chosen artwork folder. */
    var artworkSettingsState by mutableStateOf(ArtworkSettings())
        private set
    /** The accent colour picked in Settings, so every page, switch and the tab bar recolours at once. */
    var accentColorState by mutableStateOf(CodaAccent.Red)
        private set

    /** The Theme picked in Settings, so every page switches between light and dark at once. */
    var themeModeState by mutableStateOf(CodaThemeMode.System)
        private set

    /** True when taps and gestures give a soft haptic tick (the Haptic feedback switch). */
    var hapticFeedbackState by mutableStateOf(true)
        private set

    /** The lyrics page look and timing, so the lyrics settings sheet changes the page at once. */
    var lyricsDisplayState by mutableStateOf(LyricsDisplaySettings())
        private set

    /** Extra lyric delay per song id, from the lyrics settings sheet. */
    var lyricsSongDelaysState by mutableStateOf<Map<Long, Int>>(emptyMap())
        private set

    /** Reads the saved choices into memory. Missing values keep the defaults. */
    fun load(context: Context) {
        val prefs = prefs(context)
        keepScreenAwakeState = prefs.getBoolean(KEY_KEEP_SCREEN_AWAKE, false)
        audioBadgeState = prefs.getBoolean(KEY_AUDIO_BADGE, true)
        autoUpdateCheckState = prefs.getBoolean(KEY_AUTO_UPDATE_CHECK, true)
        hapticFeedbackState = prefs.getBoolean(KEY_HAPTIC_FEEDBACK, true)
        excludedFoldersState = decodeFolderList(prefs.getString(KEY_EXCLUDED_FOLDERS, null))
        searchHistoryState = decodeSearchHistory(prefs.getString(KEY_SEARCH_HISTORY, null))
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
        val artworkFolder = prefs.getString(KEY_ARTWORK_FOLDER_URI, "").orEmpty()
        artworkSettingsState = decodeArtworkSettings(prefs.getString(KEY_ARTWORK_SETTINGS, null))
            .copy(artworkFolderUri = artworkFolder)
        lrcAutoScanState = prefs.getBoolean(KEY_LRC_AUTO_SCAN, true)
        lrcFolderUriState = prefs.getString(KEY_LRC_FOLDER_URI, "").orEmpty()
        listeningStatsEnabledState = prefs.getBoolean(KEY_LISTENING_STATS_ON, true)
        mixExclusionsState = decodeMixExclusions(prefs.getString(KEY_MIX_EXCLUSIONS, null))
        keepPlayingEnabledState = prefs.getBoolean(KEY_KEEP_PLAYING, false)
        accentColorState = CodaAccent.fromName(prefs.getString(KEY_ACCENT_COLOR, null))
        themeModeState = CodaThemeMode.fromName(prefs.getString(KEY_THEME_MODE, null))
        lyricsDisplayState = LyricsDisplaySettings(
            textScale = sanitizeLyricsTextScale(prefs.getFloat(KEY_LYRICS_TEXT_SCALE, 1f)),
            bold = prefs.getBoolean(KEY_LYRICS_BOLD, true),
            centered = prefs.getBoolean(KEY_LYRICS_CENTERED, false),
            delayMs = sanitizeLyricsDelayMs(prefs.getInt(KEY_LYRICS_DELAY_MS, 0)),
            backdropBlur = prefs.getBoolean(KEY_LYRICS_BACKDROP_BLUR, true),
            follow = prefs.getBoolean(KEY_LYRICS_FOLLOW, true),
            wordAnimation = prefs.getBoolean(KEY_LYRICS_WORD_ANIMATION, true),
        )
        lyricsSongDelaysState = decodeLyricsSongDelays(prefs.getString(KEY_LYRICS_SONG_DELAYS, null))
    }

    /** Saves the Theme choice and repaints the app at once. */
    fun setThemeMode(context: Context, mode: CodaThemeMode) {
        if (mode == themeModeState) return
        themeModeState = mode
        prefs(context).edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    /** The accent colour picked in Settings (Red when none is saved). */
    fun accentColor(context: Context): CodaAccent =
        CodaAccent.fromName(prefs(context).getString(KEY_ACCENT_COLOR, null))

    /** Saves the accent colour and recolours the app at once. */
    fun setAccentColor(context: Context, accent: CodaAccent) {
        if (accent == accentColorState) return
        accentColorState = accent
        prefs(context).edit().putString(KEY_ACCENT_COLOR, accent.name).apply()
    }

    /** Saves the artwork sources, low-RAM decoding and the chosen artwork folder. */
    fun setArtworkSettings(context: Context, settings: ArtworkSettings) {
        if (settings == artworkSettingsState) return
        artworkSettingsState = settings
        prefs(context).edit().apply {
            putString(KEY_ARTWORK_SETTINGS, encodeArtworkSettings(settings))
            putString(KEY_ARTWORK_FOLDER_URI, settings.artworkFolderUri)
        }.apply()
    }

    /** Saves the SAF folder used for folder cover files and local artist images. */
    fun setArtworkFolderUri(context: Context, uri: String) {
        setArtworkSettings(context, artworkSettingsState.copy(artworkFolderUri = uri))
    }
    /** Whether a countdown sleep timer fades the volume out before pausing. */
    fun sleepFadeOut(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SLEEP_FADE, true)

    fun setSleepFadeOut(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SLEEP_FADE, enabled).apply()
    }

    /**
     * Whether a new countdown keeps the music playing to the end of the current
     * song when it runs out. The sleep timer sheet and the tile start with it.
     */
    fun sleepExtendToEnd(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SLEEP_EXTEND_TO_END, false)

    fun setSleepExtendToEnd(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SLEEP_EXTEND_TO_END, enabled).apply()
    }

    /**
     * The sleep timer countdown saved so it outlives PlaybackService, or null
     * when no countdown is saved. The tile reads it when the service is not
     * running and the next service restores it.
     */
    fun sleepTimerCountdown(context: Context): SavedSleepCountdown? =
        decodeSavedSleepCountdown(prefs(context).getString(KEY_SLEEP_TIMER, null))

    fun setSleepTimerCountdown(context: Context, saved: SavedSleepCountdown?) {
        prefs(context).edit().apply {
            if (saved == null) remove(KEY_SLEEP_TIMER) else putString(KEY_SLEEP_TIMER, encodeSavedSleepCountdown(saved))
        }.apply()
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

    fun setHapticFeedback(context: Context, enabled: Boolean) {
        hapticFeedbackState = enabled
        prefs(context).edit().putBoolean(KEY_HAPTIC_FEEDBACK, enabled).apply()
    }

    /** True when the app may look for updates by itself when it opens and returns to the front. */
    fun autoUpdateCheck(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_UPDATE_CHECK, true)

    /** Turns automatic update checks on or off and saves the choice; backups include it. */
    fun setAutoUpdateCheck(context: Context, enabled: Boolean) {
        autoUpdateCheckState = enabled
        prefs(context).edit { putBoolean(KEY_AUTO_UPDATE_CHECK, enabled) }
    }

    /** Shows or hides the audio quality badge under the player's progress bar. */
    fun setAudioBadge(context: Context, enabled: Boolean) {
        audioBadgeState = enabled
        prefs(context).edit().putBoolean(KEY_AUDIO_BADGE, enabled).apply()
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

    /** Saved playback positions of long tracks, by track id (see LongTrackLogic). */
    fun longTrackPositions(context: Context): Map<Long, Long> =
        decodeLongTrackPositions(prefs(context).getString(KEY_LONG_TRACK_POSITIONS, null))

    fun setLongTrackPositions(context: Context, positions: Map<Long, Long>) {
        val text = encodeLongTrackPositions(positions)
        prefs(context).edit().apply {
            if (text.isEmpty()) remove(KEY_LONG_TRACK_POSITIONS) else putString(KEY_LONG_TRACK_POSITIONS, text)
        }.apply()
    }

    /** The saved local diagnostics log as text (see DiagnosticsLogic). */
    fun diagnosticsLog(context: Context): String? =
        prefs(context).getString(KEY_DIAGNOSTICS_LOG, null)

    /** Saves the local diagnostics log; "" removes it. */
    fun setDiagnosticsLog(context: Context, text: String) {
        prefs(context).edit().apply {
            if (text.isEmpty()) remove(KEY_DIAGNOSTICS_LOG) else putString(KEY_DIAGNOSTICS_LOG, text)
        }.apply()
    }

    /** Hides a folder (and its subfolders) from folder browsing and saves the choice. */
    fun excludeFolder(context: Context, path: String) {
        excludeFolders(context, listOf(path))
    }

    /** Hides every folder in [paths] (and their subfolders) from folder browsing and saves the choice once. */
    fun excludeFolders(context: Context, paths: Collection<String>) {
        val added = paths.map { folderPathOf(it) }.filter { it.isNotEmpty() && it !in excludedFoldersState }
        if (added.isEmpty()) return
        excludedFoldersState = excludedFoldersState + added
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

    // --- Listening stats ---------------------------------------------------------------

    /** True when Phonokeep records local listening stats. */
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

    // --- Mixes and Keep playing -----------------------------------------------------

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

    /** Turns Keep playing on or off and saves the choice. */
    fun setKeepPlayingEnabled(context: Context, enabled: Boolean) {
        if (enabled == keepPlayingEnabledState) return
        keepPlayingEnabledState = enabled
        prefs(context).edit().putBoolean(KEY_KEEP_PLAYING, enabled).apply()
    }
    // --- Lyrics display, importing and editing -------------------------------------

    /** Saves the lyrics look and timing and changes the lyrics page at once. */
    fun setLyricsDisplay(context: Context, settings: LyricsDisplaySettings) {
        val clean = settings.copy(
            textScale = sanitizeLyricsTextScale(settings.textScale),
            delayMs = sanitizeLyricsDelayMs(settings.delayMs),
        )
        lyricsDisplayState = clean
        prefs(context).edit().apply {
            putFloat(KEY_LYRICS_TEXT_SCALE, clean.textScale)
            putBoolean(KEY_LYRICS_BOLD, clean.bold)
            putBoolean(KEY_LYRICS_CENTERED, clean.centered)
            putInt(KEY_LYRICS_DELAY_MS, clean.delayMs)
            putBoolean(KEY_LYRICS_BACKDROP_BLUR, clean.backdropBlur)
            putBoolean(KEY_LYRICS_FOLLOW, clean.follow)
            putBoolean(KEY_LYRICS_WORD_ANIMATION, clean.wordAnimation)
        }.apply()
    }

    /** The extra lyric delay saved for one song, in milliseconds (0 when there is none). */
    fun lyricsSongDelay(trackId: Long): Int = lyricsSongDelaysState[trackId] ?: 0

    /** Saves the extra lyric delay of one song; zero removes it. */
    fun setLyricsSongDelay(context: Context, trackId: Long, delayMs: Int) {
        val clean = sanitizeLyricsDelayMs(delayMs)
        val next = lyricsSongDelaysState.toMutableMap().apply {
            if (clean == 0) remove(trackId) else put(trackId, clean)
        }
        lyricsSongDelaysState = next
        prefs(context).edit().putString(KEY_LYRICS_SONG_DELAYS, encodeLyricsSongDelays(next)).apply()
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
     * the local diagnostics log, likes (restored separately by matching song
     * details) and the data groups that have their own backup sections
     * (playlists, lyrics, transitions and stats).
     */
    val backupExcludedKeys: Set<String> = setOf(
        KEY_LAST_QUEUE,
        KEY_LONG_TRACK_POSITIONS,
        KEY_DIAGNOSTICS_LOG,
        KEY_SLEEP_TIMER,
        KEY_ANALYSED_LOUDNESS,
        KEY_LIKED_TRACKS,
        KEY_SHUFFLE_ENABLED,
        KEY_SHUFFLE_ORIGINAL_ORDER,
        KEY_PLAYLISTS,
        KEY_SMART_PLAYLISTS,
        KEY_LISTENING_STATS,
        KEY_IMPORTED_LYRICS,
        KEY_CROSSFADE_RULES,
    )

    /** True once the welcome tour was finished or skipped on this device. */
    fun onboardingComplete(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ONBOARDING_DONE, false)

    /** Remembers that the welcome tour is done, so it does not show again. */
    fun setOnboardingComplete(context: Context, complete: Boolean) {
        prefs(context).edit().putBoolean(KEY_ONBOARDING_DONE, complete).apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
