package dev.moh23rd.glassplayer.backup

import dev.moh23rd.glassplayer.bookmarks.Bookmark
import dev.moh23rd.glassplayer.bookmarks.decodeBookmarks
import dev.moh23rd.glassplayer.bookmarks.encodeBookmarks
import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.lyrics.decodeImportedLyrics
import dev.moh23rd.glassplayer.lyrics.encodeImportedLyrics
import dev.moh23rd.glassplayer.playback.CrossfadeRule
import dev.moh23rd.glassplayer.playback.decodeCrossfadeRules
import dev.moh23rd.glassplayer.playback.encodeCrossfadeRules
import dev.moh23rd.glassplayer.playlist.Playlist
import dev.moh23rd.glassplayer.playlist.SmartPlaylist
import dev.moh23rd.glassplayer.playlist.decodePlaylists
import dev.moh23rd.glassplayer.playlist.decodeSmartPlaylists
import dev.moh23rd.glassplayer.playlist.encodePlaylists
import dev.moh23rd.glassplayer.playlist.encodeSmartPlaylists
import dev.moh23rd.glassplayer.stats.ListeningStats
import dev.moh23rd.glassplayer.stats.decodeListeningStats
import dev.moh23rd.glassplayer.stats.encodeListeningStats
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pure Segment 18 backup and restore logic: the backup document, its plain and
 * passphrase-protected file forms, validation, grouped warnings, matching
 * liked songs by title, artist and album, and restore history. No Android
 * types and no network code, so all of it runs in JVM unit tests;
 * [BackupStore] reads and writes the phone's data.
 */

/** The format marker of a plain backup file. */
const val BACKUP_FORMAT = "glass-player-backup"

/** The format marker of a passphrase-protected backup file. */
const val BACKUP_PROTECTED_FORMAT = "glass-player-backup-protected"

/** The backup format version written and read by this app. */
const val BACKUP_VERSION = 1

/** How many restore history entries are kept, newest first. */
const val MAX_RESTORE_HISTORY = 20

/** The maximum length of the source name kept in a restore history entry. */
const val MAX_RESTORE_SOURCE_LENGTH = 160

private val BACKUP_FILE_TIME: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.US)

/** The suggested file name for an exported backup, for example `glass-player-backup-20261224-153000.json`. */
fun backupFileName(nowMs: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String =
    "glass-player-backup-" + BACKUP_FILE_TIME.withZone(zone).format(Instant.ofEpochMilli(nowMs)) + ".json"

/** The saved preference values of the main settings file, kept by type so they restore exactly. */
data class PreferenceBuckets(
    val strings: Map<String, String> = emptyMap(),
    val ints: Map<String, Int> = emptyMap(),
    val longs: Map<String, Long> = emptyMap(),
    val floats: Map<String, Float> = emptyMap(),
    val booleans: Map<String, Boolean> = emptyMap(),
) {
    /** How many values the buckets hold. */
    val size: Int get() = strings.size + ints.size + longs.size + floats.size + booleans.size
}

/** The preference part of a backup: the main settings plus the look, experimental, widget and language choices. */
data class BackupPreferences(
    val settings: PreferenceBuckets = PreferenceBuckets(),
    val ux: String = "",
    val experimental: String = "",
    val widgets: String = "",
    val language: String = "",
) {
    /** The number of saved preference values and non-empty extra sections shown in restore history. */
    val restoredValueCount: Int
        get() = settings.size + listOf(ux, experimental, widgets, language).count { it.isNotEmpty() }
}

/**
 * One liked song in a backup. [title], [artist] and [album] are what restore
 * matches against the local library; [trackId] is the song id at export time
 * and is only kept for reference.
 */
data class FavouriteRef(
    val trackId: Long = 0L,
    val title: String,
    val artist: String,
    val album: String,
)

/** Everything a backup file holds. */
data class BackupDocument(
    val createdAtSec: Long = 0L,
    val appVersion: String = "",
    val preferences: BackupPreferences = BackupPreferences(),
    val playlists: List<Playlist> = emptyList(),
    val smartPlaylists: List<SmartPlaylist> = emptyList(),
    val favourites: List<FavouriteRef> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),
    val lyrics: Map<Long, String> = emptyMap(),
    val transitions: List<CrossfadeRule> = emptyList(),
    val stats: ListeningStats = ListeningStats(),
)

/** What went wrong while opening a backup file. */
enum class BackupError {
    /** The file is not readable JSON in the backup shape. */
    InvalidFormat,

    /** The file is JSON but not a Glass Player backup. */
    NotBackup,

    /** The backup was made by another (newer) backup format version. */
    UnsupportedVersion,

    /** The backup is protected and no passphrase was given. */
    PassphraseRequired,

    /** The passphrase is wrong or the protected backup was changed or damaged. */
    WrongPassphraseOrDamaged,
}

/** A backup file that could not be opened; [error] says why. */
class BackupException(val error: BackupError, cause: Throwable? = null) : Exception(error.name, cause)

/** A short English message for [BackupError]. */
fun backupErrorMessage(error: BackupError): String = when (error) {
    BackupError.InvalidFormat -> "This file is not a valid Glass Player backup."
    BackupError.NotBackup -> "This file is not a Glass Player backup."
    BackupError.UnsupportedVersion -> "This backup uses a format version this app cannot read."
    BackupError.PassphraseRequired -> "This backup is protected. Enter its passphrase and import it again."
    BackupError.WrongPassphraseOrDamaged -> "The passphrase is wrong or the backup file is damaged."
}

/** The groups shown in restore warnings. */
enum class BackupCategory(val label: String) {
    Preferences("Preferences"),
    Playlists("Playlists"),
    Favourites("Favourites"),
    Bookmarks("Bookmarks"),
    Lyrics("Lyrics"),
    Transitions("Transitions"),
    Stats("Stats"),
}

/** What a restore warning is about. The category comes from [backupCategoryOf]. */
enum class BackupWarningCode {
    PreferencesSkipped,
    PlaylistInvalidEntries,
    PlaylistDuplicates,
    PlaylistMissingTracks,
    LikedInvalidEntries,
    LikedMissingDetails,
    LikedUnmatched,
    BookmarkInvalidEntries,
    BookmarkMissingTracks,
    LyricsInvalidEntries,
    LyricsMissingTracks,
    TransitionInvalidEntries,
    TransitionMissingTracks,
    StatsInvalidEntries,
    StatsMissingTracks,
}

/** One grouped warning: [count] items of [code] were skipped or need attention. */
data class BackupWarning(val code: BackupWarningCode, val count: Int) {
    val category: BackupCategory get() = backupCategoryOf(code)
}

/** The warnings of one [category], in code order. */
data class BackupWarningGroup(val category: BackupCategory, val warnings: List<BackupWarning>)

/** The category a warning code belongs to. */
fun backupCategoryOf(code: BackupWarningCode): BackupCategory = when (code) {
    BackupWarningCode.PreferencesSkipped -> BackupCategory.Preferences
    BackupWarningCode.PlaylistInvalidEntries,
    BackupWarningCode.PlaylistDuplicates,
    BackupWarningCode.PlaylistMissingTracks,
    -> BackupCategory.Playlists
    BackupWarningCode.LikedInvalidEntries,
    BackupWarningCode.LikedMissingDetails,
    BackupWarningCode.LikedUnmatched,
    -> BackupCategory.Favourites
    BackupWarningCode.BookmarkInvalidEntries,
    BackupWarningCode.BookmarkMissingTracks,
    -> BackupCategory.Bookmarks
    BackupWarningCode.LyricsInvalidEntries,
    BackupWarningCode.LyricsMissingTracks,
    -> BackupCategory.Lyrics
    BackupWarningCode.TransitionInvalidEntries,
    BackupWarningCode.TransitionMissingTracks,
    -> BackupCategory.Transitions
    BackupWarningCode.StatsInvalidEntries,
    BackupWarningCode.StatsMissingTracks,
    -> BackupCategory.Stats
}

/** The English text for one grouped warning. */
fun backupWarningText(code: BackupWarningCode, count: Int): String = when (code) {
    BackupWarningCode.PreferencesSkipped -> "Preference values skipped: $count"
    BackupWarningCode.PlaylistInvalidEntries -> "Playlist records skipped: $count"
    BackupWarningCode.PlaylistDuplicates -> "Duplicate playlists skipped: $count"
    BackupWarningCode.PlaylistMissingTracks -> "Playlist songs not in your library: $count"
    BackupWarningCode.LikedInvalidEntries -> "Liked song entries skipped: $count"
    BackupWarningCode.LikedMissingDetails -> "Liked songs without a title or artist: $count"
    BackupWarningCode.LikedUnmatched -> "Liked songs not found in your library: $count"
    BackupWarningCode.BookmarkInvalidEntries -> "Bookmark records skipped: $count"
    BackupWarningCode.BookmarkMissingTracks -> "Bookmarked songs not in your library: $count"
    BackupWarningCode.LyricsInvalidEntries -> "Lyric records skipped: $count"
    BackupWarningCode.LyricsMissingTracks -> "Lyrics for songs not in your library: $count"
    BackupWarningCode.TransitionInvalidEntries -> "Transition records skipped: $count"
    BackupWarningCode.TransitionMissingTracks -> "Transitions for songs not in your library: $count"
    BackupWarningCode.StatsInvalidEntries -> "Stat records skipped: $count"
    BackupWarningCode.StatsMissingTracks -> "Song stats for songs not in your library: $count"
}

/** The number of items in each group that a restore puts back. */
data class RestoreCounts(
    val preferences: Int = 0,
    val playlists: Int = 0,
    val favourites: Int = 0,
    val bookmarks: Int = 0,
    val lyrics: Int = 0,
    val transitions: Int = 0,
    val stats: Int = 0,
)

/** A one-line English summary of [RestoreCounts], used in restore history and result text. */
fun restoreCountsSummary(counts: RestoreCounts): String =
    "Preferences ${counts.preferences} · Playlists ${counts.playlists} · Likes ${counts.favourites} · " +
        "Bookmarks ${counts.bookmarks} · Lyrics ${counts.lyrics} · Transitions ${counts.transitions} · " +
        "Stats ${counts.stats}"

/** The result of opening and checking a backup against the current library, ready to preview and restore. */
data class BackupAnalysis(
    val document: BackupDocument,
    val encrypted: Boolean,
    val matchedLikedIds: Set<Long>,
    val warnings: List<BackupWarning>,
    val counts: RestoreCounts,
) {
    /** The total number of skipped or missing items across all warnings. */
    val warningCount: Int get() = warnings.filter { it.count > 0 }.sumOf { it.count }
}

/** The songs a backup's likes match in the local library. */
data class LikeMatch(
    val matchedIds: Set<Long>,
    val matchedEntries: Int,
    val unmatchedEntries: Int,
    val missingDetailsEntries: Int,
)

/**
 * The buckets of saved preferences from [all] (a SharedPreferences snapshot),
 * leaving out [excludedKeys] and values that are not one of the saved types.
 */
fun preferenceBuckets(all: Map<String, *>, excludedKeys: Set<String> = emptySet()): PreferenceBuckets {
    val strings = LinkedHashMap<String, String>()
    val ints = LinkedHashMap<String, Int>()
    val longs = LinkedHashMap<String, Long>()
    val floats = LinkedHashMap<String, Float>()
    val booleans = LinkedHashMap<String, Boolean>()
    for ((key, value) in all) {
        if (key in excludedKeys) continue
        when (value) {
            is String -> strings[key] = value
            is Int -> ints[key] = value
            is Long -> longs[key] = value
            is Float -> if (value.isFinite()) floats[key] = value
            is Boolean -> booleans[key] = value
            else -> Unit
        }
    }
    return PreferenceBuckets(
        strings = strings.toSortedMap(),
        ints = ints.toSortedMap(),
        longs = longs.toSortedMap(),
        floats = floats.toSortedMap(),
        booleans = booleans.toSortedMap(),
    )
}

/**
 * The liked songs of a backup: for every id in [likedIds] the song's title,
 * artist and album from [library]. An id that is not in the library is kept
 * with blank details, so restore can report it instead of losing it silently.
 */
fun favouriteRefs(likedIds: Set<Long>, library: List<Track>): List<FavouriteRef> {
    val byId = library.associateBy { it.id }
    return likedIds.sorted().map { id ->
        val track = byId[id]
        if (track == null) {
            FavouriteRef(trackId = id, title = "", artist = "", album = "")
        } else {
            FavouriteRef(trackId = id, title = track.title, artist = track.artist, album = track.album)
        }
    }
}

private fun matchPart(text: String): String =
    text.trim().replace(Regex("\\s+"), " ").lowercase(Locale.ROOT)

/** The title, artist and album match key for likes: compared without case or extra spaces. */
fun songMatchKey(title: String, artist: String, album: String): String =
    matchPart(title) + "\u0000" + matchPart(artist) + "\u0000" + matchPart(album)

/**
 * Matches a backup's liked songs to [library] by title, artist and album.
 * Every local song with the same three values is liked (so duplicates are all
 * hearted). A favourite without a title or artist has no usable details; one
 * with details but no local match is counted as unmatched.
 */
fun matchLikedSongs(favourites: List<FavouriteRef>, library: List<Track>): LikeMatch {
    val byKey = HashMap<String, MutableList<Long>>()
    for (track in library) {
        byKey.getOrPut(songMatchKey(track.title, track.artist, track.album)) { ArrayList() }.add(track.id)
    }
    val matchedIds = LinkedHashSet<Long>()
    var matched = 0
    var unmatched = 0
    var missing = 0
    for (favourite in favourites) {
        if (favourite.title.isBlank() || favourite.artist.isBlank()) {
            missing++
            continue
        }
        val found = byKey[songMatchKey(favourite.title, favourite.artist, favourite.album)]
        if (found.isNullOrEmpty()) {
            unmatched++
        } else {
            matched++
            matchedIds.addAll(found)
        }
    }
    return LikeMatch(
        matchedIds = matchedIds,
        matchedEntries = matched,
        unmatchedEntries = unmatched,
        missingDetailsEntries = missing,
    )
}

/** Builds a backup document from the app's current data; likes are stored with their song details. */
fun buildBackupDocument(
    nowSec: Long,
    appVersion: String,
    preferences: BackupPreferences,
    playlists: List<Playlist>,
    smartPlaylists: List<SmartPlaylist>,
    likedIds: Set<Long>,
    library: List<Track>,
    bookmarks: List<Bookmark>,
    lyrics: Map<Long, String>,
    transitions: List<CrossfadeRule>,
    stats: ListeningStats,
): BackupDocument = BackupDocument(
    createdAtSec = nowSec.coerceAtLeast(0L),
    appVersion = appVersion,
    preferences = preferences,
    playlists = playlists,
    smartPlaylists = smartPlaylists,
    favourites = favouriteRefs(likedIds, library),
    bookmarks = bookmarks,
    lyrics = lyrics,
    transitions = transitions,
    stats = stats,
)

// --- Writing the backup file -----------------------------------------------------

private fun objectOf(vararg pairs: Pair<String, JsonValue>): JsonValue.Obj {
    val values = LinkedHashMap<String, JsonValue>()
    pairs.forEach { (key, value) -> values[key] = value }
    return JsonValue.Obj(values)
}

private fun number(value: Long): JsonValue.Num = JsonValue.Num(value.toString())

private fun bucketsToJson(buckets: PreferenceBuckets): JsonValue.Obj = objectOf(
    "strings" to JsonValue.Obj(
        LinkedHashMap(buckets.strings.toSortedMap().mapValues { JsonValue.Str(it.value) }),
    ),
    "ints" to JsonValue.Obj(
        LinkedHashMap(buckets.ints.toSortedMap().mapValues { number(it.value.toLong()) }),
    ),
    "longs" to JsonValue.Obj(
        LinkedHashMap(buckets.longs.toSortedMap().mapValues { number(it.value) }),
    ),
    "floats" to JsonValue.Obj(
        LinkedHashMap(
            buckets.floats.filterValues { it.isFinite() }.toSortedMap().mapValues { JsonValue.Num(it.value.toString()) },
        ),
    ),
    "booleans" to JsonValue.Obj(
        LinkedHashMap(buckets.booleans.toSortedMap().mapValues { JsonValue.Bool(it.value) }),
    ),
)

private fun documentToJson(document: BackupDocument): JsonValue.Obj {
    val preferences = document.preferences
    return objectOf(
        "format" to JsonValue.Str(BACKUP_FORMAT),
        "version" to number(BACKUP_VERSION.toLong()),
        "createdAtSec" to number(document.createdAtSec.coerceAtLeast(0L)),
        "appVersion" to JsonValue.Str(document.appVersion),
        "preferences" to objectOf(
            "settings" to bucketsToJson(preferences.settings),
            "ux" to JsonValue.Str(preferences.ux),
            "experimental" to JsonValue.Str(preferences.experimental),
            "widgets" to JsonValue.Str(preferences.widgets),
            "language" to JsonValue.Str(preferences.language),
        ),
        "playlists" to objectOf(
            "regular" to JsonValue.Str(encodePlaylists(document.playlists)),
            "smart" to JsonValue.Str(encodeSmartPlaylists(document.smartPlaylists)),
        ),
        "favourites" to JsonValue.Arr(
            document.favourites.map { favourite ->
                objectOf(
                    "trackId" to number(favourite.trackId.coerceAtLeast(0L)),
                    "title" to JsonValue.Str(favourite.title),
                    "artist" to JsonValue.Str(favourite.artist),
                    "album" to JsonValue.Str(favourite.album),
                )
            },
        ),
        "bookmarks" to JsonValue.Str(encodeBookmarks(document.bookmarks)),
        "lyrics" to JsonValue.Str(encodeImportedLyrics(document.lyrics)),
        "transitions" to JsonValue.Str(encodeCrossfadeRules(document.transitions)),
        "stats" to JsonValue.Str(encodeListeningStats(document.stats)),
    )
}

/** Writes [document] as plain, readable JSON text. */
fun encodeBackupText(document: BackupDocument): String = formatJson(documentToJson(document))

/**
 * Writes [document] as a passphrase-protected backup: the plain backup JSON is
 * encrypted with AES-256-GCM under a key derived from [passphrase], and the
 * outer JSON holds only the salt, IV, iteration count and ciphertext.
 */
fun encodeProtectedBackupText(
    document: BackupDocument,
    passphrase: String,
    random: SecureRandom = SecureRandom(),
    iterations: Int = BACKUP_KDF_ITERATIONS,
): String {
    val payload = encryptBackupPayload(encodeBackupText(document), passphrase, random, iterations)
    return formatJson(
        objectOf(
            "format" to JsonValue.Str(BACKUP_PROTECTED_FORMAT),
            "version" to number(BACKUP_VERSION.toLong()),
            "cipher" to JsonValue.Str(BACKUP_CIPHER_NAME),
            "kdf" to JsonValue.Str(BACKUP_KDF_NAME),
            "iterations" to number(payload.iterations.toLong()),
            "salt" to JsonValue.Str(payload.saltBase64),
            "iv" to JsonValue.Str(payload.ivBase64),
            "data" to JsonValue.Str(payload.dataBase64),
        ),
    )
}

// --- Opening and checking the backup file ----------------------------------------

private fun JsonValue.Obj.textOrNull(key: String): String? = (values[key] as? JsonValue.Str)?.value

private fun JsonValue.Obj.intOrNull(key: String): Int? = (values[key] as? JsonValue.Num)?.toIntOrNull()

private data class DecodedBackup(
    val document: BackupDocument,
    val warnings: List<BackupWarning>,
    val encrypted: Boolean,
)

private fun parseBackupObject(text: String): JsonValue.Obj {
    val value = try {
        parseJson(text)
    } catch (e: JsonParseException) {
        throw BackupException(BackupError.InvalidFormat, e)
    }
    return value as? JsonValue.Obj ?: throw BackupException(BackupError.InvalidFormat)
}

private fun unprotectBackupText(root: JsonValue.Obj, passphrase: String): String {
    if (root.textOrNull("cipher") != BACKUP_CIPHER_NAME || root.textOrNull("kdf") != BACKUP_KDF_NAME) {
        throw BackupException(BackupError.InvalidFormat)
    }
    val iterations = root.intOrNull("iterations") ?: throw BackupException(BackupError.InvalidFormat)
    val salt = root.textOrNull("salt") ?: throw BackupException(BackupError.InvalidFormat)
    val iv = root.textOrNull("iv") ?: throw BackupException(BackupError.InvalidFormat)
    val data = root.textOrNull("data") ?: throw BackupException(BackupError.InvalidFormat)
    val payload = EncryptedPayload(saltBase64 = salt, ivBase64 = iv, dataBase64 = data, iterations = iterations)
    if (sanitizeEncryptedPayload(payload) == null) throw BackupException(BackupError.InvalidFormat)
    return try {
        decryptBackupPayload(payload, passphrase)
    } catch (e: GeneralSecurityException) {
        throw BackupException(BackupError.WrongPassphraseOrDamaged, e)
    } catch (e: IllegalArgumentException) {
        throw BackupException(BackupError.InvalidFormat, e)
    }
}

/**
 * Opens [text] (plain or protected), checks its format and version, and
 * analyses it against [library]. Pass [passphrase] for a protected backup;
 * it is ignored for a plain backup. Throws [BackupException] when the file
 * cannot be read.
 */
fun analyzeBackupText(text: String, passphrase: String?, library: List<Track>): BackupAnalysis {
    val root = parseBackupObject(text)
    val format = root.textOrNull("format") ?: throw BackupException(BackupError.NotBackup)
    val decoded = when (format) {
        BACKUP_FORMAT -> decodePlainBackup(root, encrypted = false)
        BACKUP_PROTECTED_FORMAT -> {
            val version = root.intOrNull("version") ?: throw BackupException(BackupError.InvalidFormat)
            if (version != BACKUP_VERSION) throw BackupException(BackupError.UnsupportedVersion)
            if (passphrase.isNullOrEmpty()) throw BackupException(BackupError.PassphraseRequired)
            val plainText = unprotectBackupText(root, passphrase)
            val innerRoot = parseBackupObject(plainText)
            if (innerRoot.textOrNull("format") != BACKUP_FORMAT) throw BackupException(BackupError.InvalidFormat)
            decodePlainBackup(innerRoot, encrypted = true)
        }
        else -> throw BackupException(BackupError.NotBackup)
    }
    return analyzeDocument(decoded.document, decoded.warnings, decoded.encrypted, library)
}

private fun decodePlainBackup(root: JsonValue.Obj, encrypted: Boolean): DecodedBackup {
    val version = root.intOrNull("version") ?: throw BackupException(BackupError.InvalidFormat)
    if (version != BACKUP_VERSION) throw BackupException(BackupError.UnsupportedVersion)
    val warnings = ArrayList<BackupWarning>()
    val createdAtSec = (root.values["createdAtSec"] as? JsonValue.Num)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    val appVersion = root.textOrNull("appVersion") ?: ""
    val preferencesObj = root.values["preferences"] as? JsonValue.Obj
        ?: throw BackupException(BackupError.InvalidFormat)
    val preferences = decodePreferences(preferencesObj, warnings)

    val playlistsObj = root.values["playlists"] as? JsonValue.Obj
        ?: throw BackupException(BackupError.InvalidFormat)
    val regularText = playlistsObj.textOrNull("regular") ?: throw BackupException(BackupError.InvalidFormat)
    val smartText = playlistsObj.textOrNull("smart") ?: throw BackupException(BackupError.InvalidFormat)
    val decodedRegular = decodePlaylists(regularText)
    val decodedSmart = decodeSmartPlaylists(smartText)
    val playlists = decodedRegular.distinctBy { it.id }
    val smartPlaylists = decodedSmart.distinctBy { it.id }
    addWarning(warnings, BackupWarningCode.PlaylistDuplicates, (decodedRegular.size - playlists.size) + (decodedSmart.size - smartPlaylists.size))
    val invalidPlaylistRecords = (countRecordLines(regularText, "P") - decodedRegular.size).coerceAtLeast(0) +
        (countRecordLines(smartText, "S") - decodedSmart.size).coerceAtLeast(0)
    addWarning(warnings, BackupWarningCode.PlaylistInvalidEntries, invalidPlaylistRecords)

    val favouritesValue = root.values["favourites"] ?: throw BackupException(BackupError.InvalidFormat)
    val favourites = decodeFavourites(favouritesValue, warnings)

    val bookmarksText = root.textOrNull("bookmarks") ?: throw BackupException(BackupError.InvalidFormat)
    val lyricsText = root.textOrNull("lyrics") ?: throw BackupException(BackupError.InvalidFormat)
    val transitionsText = root.textOrNull("transitions") ?: throw BackupException(BackupError.InvalidFormat)
    val statsText = root.textOrNull("stats") ?: throw BackupException(BackupError.InvalidFormat)
    val bookmarks = decodeBookmarks(bookmarksText)
    val lyrics = decodeImportedLyrics(lyricsText)
    val transitions = decodeCrossfadeRules(transitionsText)
    val stats = decodeListeningStats(statsText)
    addWarning(warnings, BackupWarningCode.BookmarkInvalidEntries, (nonBlankLines(bookmarksText) - bookmarks.size).coerceAtLeast(0))
    addWarning(warnings, BackupWarningCode.LyricsInvalidEntries, (nonBlankLines(lyricsText) - lyrics.size).coerceAtLeast(0))
    addWarning(warnings, BackupWarningCode.TransitionInvalidEntries, (nonBlankLines(transitionsText) - transitions.size).coerceAtLeast(0))
    addWarning(warnings, BackupWarningCode.StatsInvalidEntries, invalidStatsLines(statsText, stats))

    val document = BackupDocument(
        createdAtSec = createdAtSec,
        appVersion = appVersion,
        preferences = preferences,
        playlists = playlists,
        smartPlaylists = smartPlaylists,
        favourites = favourites,
        bookmarks = bookmarks,
        lyrics = lyrics,
        transitions = transitions,
        stats = stats,
    )
    return DecodedBackup(document = document, warnings = warnings, encrypted = encrypted)
}

private fun decodePreferences(obj: JsonValue.Obj, warnings: MutableList<BackupWarning>): BackupPreferences {
    val settingsObj = obj.values["settings"] as? JsonValue.Obj ?: throw BackupException(BackupError.InvalidFormat)
    var skipped = 0

    fun stringBucket(name: String): Map<String, String> {
        val bucket = settingsObj.values[name]
        if (bucket == null || bucket is JsonValue.Null) return emptyMap()
        if (bucket !is JsonValue.Obj) {
            skipped++
            return emptyMap()
        }
        val result = LinkedHashMap<String, String>()
        for ((key, value) in bucket.values) {
            if (value is JsonValue.Str) result[key] = value.value else skipped++
        }
        return result
    }

    fun intBucket(name: String): Map<String, Int> {
        val bucket = settingsObj.values[name]
        if (bucket == null || bucket is JsonValue.Null) return emptyMap()
        if (bucket !is JsonValue.Obj) {
            skipped++
            return emptyMap()
        }
        val result = LinkedHashMap<String, Int>()
        for ((key, value) in bucket.values) {
            val number = (value as? JsonValue.Num)?.toIntOrNull()
            if (number != null) result[key] = number else skipped++
        }
        return result
    }

    fun longBucket(name: String): Map<String, Long> {
        val bucket = settingsObj.values[name]
        if (bucket == null || bucket is JsonValue.Null) return emptyMap()
        if (bucket !is JsonValue.Obj) {
            skipped++
            return emptyMap()
        }
        val result = LinkedHashMap<String, Long>()
        for ((key, value) in bucket.values) {
            val number = (value as? JsonValue.Num)?.toLongOrNull()
            if (number != null) result[key] = number else skipped++
        }
        return result
    }

    fun floatBucket(name: String): Map<String, Float> {
        val bucket = settingsObj.values[name]
        if (bucket == null || bucket is JsonValue.Null) return emptyMap()
        if (bucket !is JsonValue.Obj) {
            skipped++
            return emptyMap()
        }
        val result = LinkedHashMap<String, Float>()
        for ((key, value) in bucket.values) {
            val number = (value as? JsonValue.Num)?.toFloatOrNull()
            if (number != null) result[key] = number else skipped++
        }
        return result
    }

    fun boolBucket(name: String): Map<String, Boolean> {
        val bucket = settingsObj.values[name]
        if (bucket == null || bucket is JsonValue.Null) return emptyMap()
        if (bucket !is JsonValue.Obj) {
            skipped++
            return emptyMap()
        }
        val result = LinkedHashMap<String, Boolean>()
        for ((key, value) in bucket.values) {
            val flag = (value as? JsonValue.Bool)?.value
            if (flag != null) result[key] = flag else skipped++
        }
        return result
    }

    fun extraText(name: String): String {
        val value = obj.values[name] ?: return ""
        return when (value) {
            is JsonValue.Str -> value.value
            JsonValue.Null -> ""
            else -> {
                skipped++
                ""
            }
        }
    }

    val settings = PreferenceBuckets(
        strings = stringBucket("strings"),
        ints = intBucket("ints"),
        longs = longBucket("longs"),
        floats = floatBucket("floats"),
        booleans = boolBucket("booleans"),
    )
    val preferences = BackupPreferences(
        settings = settings,
        ux = extraText("ux"),
        experimental = extraText("experimental"),
        widgets = extraText("widgets"),
        language = extraText("language"),
    )
    addWarning(warnings, BackupWarningCode.PreferencesSkipped, skipped)
    return preferences
}

private fun decodeFavourites(value: JsonValue, warnings: MutableList<BackupWarning>): List<FavouriteRef> {
    if (value !is JsonValue.Arr) throw BackupException(BackupError.InvalidFormat)
    val favourites = ArrayList<FavouriteRef>()
    var invalid = 0
    for (item in value.values) {
        if (item !is JsonValue.Obj) {
            invalid++
            continue
        }
        val title = (item.values["title"] as? JsonValue.Str)?.value
        val artist = (item.values["artist"] as? JsonValue.Str)?.value
        val album = (item.values["album"] as? JsonValue.Str)?.value
        if (title == null || artist == null || album == null) {
            invalid++
            continue
        }
        val trackId = (item.values["trackId"] as? JsonValue.Num)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        favourites.add(FavouriteRef(trackId = trackId, title = title, artist = artist, album = album))
    }
    addWarning(warnings, BackupWarningCode.LikedInvalidEntries, invalid)
    return favourites
}

private fun addWarning(warnings: MutableList<BackupWarning>, code: BackupWarningCode, count: Int) {
    if (count > 0) warnings.add(BackupWarning(code = code, count = count))
}

private fun nonBlankLines(text: String): Int = if (text.isBlank()) 0 else text.lineSequence().count { it.isNotBlank() }

private fun countRecordLines(text: String, marker: String): Int =
    if (text.isBlank()) 0 else text.lineSequence().count { it.trim() == marker }

private fun invalidStatsLines(text: String, stats: ListeningStats): Int {
    if (text.isBlank()) return 0
    val lines = text.lineSequence().filter { it.isNotBlank() }.toList()
    val header = if (lines.firstOrNull()?.trim() == "v1") 1 else 0
    val valid = header + stats.tracks.size + stats.events.size
    return (lines.size - valid).coerceAtLeast(0)
}

/** Checks a decoded backup against [library] and groups every missing or skipped item as a warning. */
private fun analyzeDocument(
    document: BackupDocument,
    decodeWarnings: List<BackupWarning>,
    encrypted: Boolean,
    library: List<Track>,
): BackupAnalysis {
    val warnings = decodeWarnings.toMutableList()
    val libraryIds = library.map { it.id }.toSet()

    val likeMatch = matchLikedSongs(document.favourites, library)
    addWarning(warnings, BackupWarningCode.LikedMissingDetails, likeMatch.missingDetailsEntries)
    addWarning(warnings, BackupWarningCode.LikedUnmatched, likeMatch.unmatchedEntries)

    val missingPlaylistSongs = document.playlists.sumOf { playlist ->
        playlist.trackIds.count { it !in libraryIds }
    }
    addWarning(warnings, BackupWarningCode.PlaylistMissingTracks, missingPlaylistSongs)

    val missingBookmarkSongs = document.bookmarks.map { it.trackId }.filter { it !in libraryIds }.distinct().size
    addWarning(warnings, BackupWarningCode.BookmarkMissingTracks, missingBookmarkSongs)

    val missingLyrics = document.lyrics.keys.count { it !in libraryIds }
    addWarning(warnings, BackupWarningCode.LyricsMissingTracks, missingLyrics)

    val missingTransitions = document.transitions.count { it.fromId !in libraryIds || it.toId !in libraryIds }
    addWarning(warnings, BackupWarningCode.TransitionMissingTracks, missingTransitions)

    val statIds = document.stats.tracks.keys + document.stats.events.map { it.trackId }
    addWarning(warnings, BackupWarningCode.StatsMissingTracks, statIds.count { it !in libraryIds })

    val counts = RestoreCounts(
        preferences = document.preferences.restoredValueCount,
        playlists = document.playlists.size + document.smartPlaylists.size,
        favourites = likeMatch.matchedIds.size,
        bookmarks = document.bookmarks.size,
        lyrics = document.lyrics.size,
        transitions = document.transitions.size,
        stats = document.stats.tracks.size,
    )
    return BackupAnalysis(
        document = document,
        encrypted = encrypted,
        matchedLikedIds = likeMatch.matchedIds,
        warnings = warnings,
        counts = counts,
    )
}

/** Groups [warnings] by category, adding counts of the same code and dropping empty groups, in display order. */
fun groupedWarnings(warnings: List<BackupWarning>): List<BackupWarningGroup> {
    val merged = LinkedHashMap<BackupWarningCode, Int>()
    warnings.filter { it.count > 0 }
        .sortedBy { it.code.ordinal }
        .forEach { warning -> merged[warning.code] = (merged[warning.code] ?: 0) + warning.count }
    val byCategory = LinkedHashMap<BackupCategory, MutableList<BackupWarning>>()
    for ((code, count) in merged) {
        val category = backupCategoryOf(code)
        byCategory.getOrPut(category) { ArrayList() }.add(BackupWarning(code, count))
    }
    return byCategory.entries
        .sortedBy { it.key.ordinal }
        .map { BackupWarningGroup(category = it.key, warnings = it.value) }
}

// --- Restore history -------------------------------------------------------------

/** One finished restore, saved locally for the restore history list. */
data class RestoreHistoryEntry(
    val atSec: Long,
    val source: String,
    val encrypted: Boolean,
    val counts: RestoreCounts,
    val warningCount: Int,
)

/** Puts [entry] at the front of [entries] and keeps at most [limit] entries. */
fun addRestoreHistory(
    entries: List<RestoreHistoryEntry>,
    entry: RestoreHistoryEntry,
    limit: Int = MAX_RESTORE_HISTORY,
): List<RestoreHistoryEntry> = (listOf(entry) + entries).take(limit.coerceAtLeast(1))

private fun countsToJson(counts: RestoreCounts): JsonValue.Obj = objectOf(
    "preferences" to number(counts.preferences.coerceAtLeast(0).toLong()),
    "playlists" to number(counts.playlists.coerceAtLeast(0).toLong()),
    "favourites" to number(counts.favourites.coerceAtLeast(0).toLong()),
    "bookmarks" to number(counts.bookmarks.coerceAtLeast(0).toLong()),
    "lyrics" to number(counts.lyrics.coerceAtLeast(0).toLong()),
    "transitions" to number(counts.transitions.coerceAtLeast(0).toLong()),
    "stats" to number(counts.stats.coerceAtLeast(0).toLong()),
)

private fun decodeCounts(obj: JsonValue.Obj): RestoreCounts {
    fun count(key: String): Int = (obj.values[key] as? JsonValue.Num)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
    return RestoreCounts(
        preferences = count("preferences"),
        playlists = count("playlists"),
        favourites = count("favourites"),
        bookmarks = count("bookmarks"),
        lyrics = count("lyrics"),
        transitions = count("transitions"),
        stats = count("stats"),
    )
}

/** Writes [entries] as JSON text for the restore history preference. */
fun encodeRestoreHistory(entries: List<RestoreHistoryEntry>): String = formatJson(
    JsonValue.Arr(
        entries.map { entry ->
            objectOf(
                "atSec" to number(entry.atSec.coerceAtLeast(0L)),
                "source" to JsonValue.Str(entry.source),
                "encrypted" to JsonValue.Bool(entry.encrypted),
                "warningCount" to number(entry.warningCount.coerceAtLeast(0).toLong()),
                "counts" to countsToJson(entry.counts),
            )
        },
    ),
)

/** Reads history written by [encodeRestoreHistory]; bad text or broken entries are skipped. */
fun decodeRestoreHistory(text: String?): List<RestoreHistoryEntry> {
    if (text.isNullOrBlank()) return emptyList()
    val root = try {
        parseJson(text)
    } catch (e: JsonParseException) {
        return emptyList()
    }
    val array = root as? JsonValue.Arr ?: return emptyList()
    val result = ArrayList<RestoreHistoryEntry>()
    for (item in array.values) {
        if (item !is JsonValue.Obj) continue
        val atSec = (item.values["atSec"] as? JsonValue.Num)?.toLongOrNull()?.takeIf { it >= 0L } ?: continue
        val source = (item.values["source"] as? JsonValue.Str)?.value ?: continue
        val encrypted = (item.values["encrypted"] as? JsonValue.Bool)?.value ?: false
        val warningCount = (item.values["warningCount"] as? JsonValue.Num)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val counts = (item.values["counts"] as? JsonValue.Obj)?.let { decodeCounts(it) } ?: RestoreCounts()
        result.add(
            RestoreHistoryEntry(
                atSec = atSec,
                source = source,
                encrypted = encrypted,
                counts = counts,
                warningCount = warningCount,
            ),
        )
    }
    return result
}
