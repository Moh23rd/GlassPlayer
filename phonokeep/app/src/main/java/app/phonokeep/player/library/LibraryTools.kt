package app.phonokeep.player.library

import app.phonokeep.player.data.Track
import java.util.Locale

/**
 * Library filters: hide songs that are shorter than a chosen length, and
 * songs on albums or by artists with fewer than a chosen number of songs.
 * Zero means Off for each filter.
 */
data class LibraryFilter(
    val minDurationSec: Int = 0,
    val minAlbumTracks: Int = 0,
    val minArtistTracks: Int = 0,
) {
    /** True when at least one filter is on. */
    val isActive: Boolean get() = minDurationSec > 0 || minAlbumTracks > 0 || minArtistTracks > 0
}

/** The choices offered for the minimum song length, in seconds. */
val MIN_DURATION_OPTIONS_SEC: List<Int> = listOf(0, 30, 60, 120, 300)

/** The choices offered for the minimum number of songs per album and per artist. */
val MIN_TRACK_OPTIONS: List<Int> = listOf(0, 2, 3, 5)

/** The filter with each value snapped to the nearest offered choice below it. */
fun sanitizeLibraryFilter(filter: LibraryFilter): LibraryFilter = LibraryFilter(
    minDurationSec = nearestFilterOption(filter.minDurationSec, MIN_DURATION_OPTIONS_SEC),
    minAlbumTracks = nearestFilterOption(filter.minAlbumTracks, MIN_TRACK_OPTIONS),
    minArtistTracks = nearestFilterOption(filter.minArtistTracks, MIN_TRACK_OPTIONS),
)

private fun nearestFilterOption(value: Int, options: List<Int>): Int =
    options.lastOrNull { it <= value } ?: 0

/** The label of a minimum song length choice: "Off", "30 s", "1 min", "5 min". */
fun minDurationLabel(sec: Int): String = when {
    sec <= 0 -> "Off"
    sec < 60 -> "$sec s"
    sec % 60 == 0 -> "${sec / 60} min"
    else -> "${sec / 60} min ${sec % 60} s"
}

/** The label of a minimum song count choice: "Off", "2 songs". */
fun minTracksLabel(count: Int): String = when {
    count <= 0 -> "Off"
    count == 1 -> "1 song"
    else -> "$count songs"
}

/** One line that says what the filter hides, or "Off" when it is not active. */
fun libraryFilterSummary(filter: LibraryFilter): String {
    val clean = sanitizeLibraryFilter(filter)
    if (!clean.isActive) return "Off"
    val parts = buildList {
        if (clean.minDurationSec > 0) add("songs under ${minDurationLabel(clean.minDurationSec)}")
        if (clean.minAlbumTracks > 0) add("albums with fewer than ${minTracksLabel(clean.minAlbumTracks)}")
        if (clean.minArtistTracks > 0) add("artists with fewer than ${minTracksLabel(clean.minArtistTracks)}")
    }
    return "Hides " + parts.joinToString(", ")
}

/**
 * Keeps the songs that pass [filter]. The steps run in order, and each counts
 * the songs left by the step before it: first the song length, then the
 * number of songs left in each album, then the number of songs left by each
 * artist. The song order is kept.
 */
fun applyLibraryFilters(
    tracks: List<Track>,
    filter: LibraryFilter,
    parsing: ArtistParsing = ArtistParsing(),
): List<Track> {
    val clean = sanitizeLibraryFilter(filter)
    if (!clean.isActive || tracks.isEmpty()) return tracks
    var kept = tracks
    if (clean.minDurationSec > 0) {
        val minMs = clean.minDurationSec * 1000L
        kept = kept.filter { it.durationMs >= minMs }
    }
    if (clean.minAlbumTracks > 0) {
        val counts = kept.groupingBy { albumGroupingKey(it, parsing) }.eachCount()
        kept = kept.filter { (counts[albumGroupingKey(it, parsing)] ?: 0) >= clean.minAlbumTracks }
    }
    if (clean.minArtistTracks > 0) {
        val namesById = kept.associate { track -> track.id to artistKeysFor(track, parsing) }
        val counts = HashMap<String, Int>()
        for (keys in namesById.values) {
            for (key in keys) counts[key] = (counts[key] ?: 0) + 1
        }
        kept = kept.filter { track ->
            namesById[track.id].orEmpty().any { key -> (counts[key] ?: 0) >= clean.minArtistTracks }
        }
    }
    return kept
}

private fun artistFilterKey(track: Track): String = artistName(track).lowercase(Locale.ROOT)

/** The displayed artist keys for a song under [parsing], each counted once. */
private fun artistKeysFor(track: Track, parsing: ArtistParsing): List<String> =
    artistNamesFor(track, parsing)
        .map { it.lowercase(Locale.ROOT) }
        .distinct()
        .ifEmpty { listOf(artistFilterKey(track)) }

/** How many songs [filter] hides from [tracks]. */
fun hiddenByFilterCount(
    tracks: List<Track>,
    filter: LibraryFilter,
    parsing: ArtistParsing = ArtistParsing(),
): Int = tracks.size - applyLibraryFilters(tracks, filter, parsing).size

// --- Duplicate songs ----------------------------------------------------------

/** Two songs with the same title count as duplicates when their lengths are this close (in milliseconds). */
const val DUPLICATE_DURATION_TOLERANCE_MS = 2_000L

/**
 * Songs that are likely copies of each other. [tracks] holds the copies with
 * the suggested keeper first. [reason] says why they were grouped.
 */
data class DuplicateGroup(
    val key: String,
    val title: String,
    val reason: String,
    val tracks: List<Track>,
)

/** The title reduced to lowercase letters and digits separated by single spaces, for comparing titles. */
fun normaliseTitleForDuplicate(title: String): String =
    title.lowercase(Locale.ROOT)
        .replace(Regex("['\u2019]"), "")
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()

/**
 * Finds groups of songs that share a normalised title (ignoring case and
 * punctuation) and either have the same artist or are within
 * [DUPLICATE_DURATION_TOLERANCE_MS] of each other in length. A group is
 * built transitively: a copy of a copy joins the same group. Groups are
 * sorted by title; the tracks in a group put the suggested keeper first.
 */
fun duplicateGroups(tracks: List<Track>): List<DuplicateGroup> {
    val entries = tracks.mapNotNull { track ->
        val key = normaliseTitleForDuplicate(track.title)
        if (key.isEmpty()) null else key to track
    }
    val parent = HashMap<Long, Long>()
    for ((_, track) in entries) parent.putIfAbsent(track.id, track.id)

    fun find(id: Long): Long {
        var root = id
        while (true) {
            val next = parent[root]
            if (next == null || next == root) break
            root = next
        }
        var current = id
        while (current != root) {
            val next = parent[current] ?: break
            parent[current] = root
            current = next
        }
        return root
    }

    fun union(a: Long, b: Long) {
        val rootA = find(a)
        val rootB = find(b)
        if (rootA != rootB) parent[rootA] = rootB
    }

    for ((_, list) in entries.groupBy({ it.first }, { it.second })) {
        if (list.size < 2) continue
        for (i in list.indices) {
            for (j in i + 1 until list.size) {
                val a = list[i]
                val b = list[j]
                val sameArtist = artistFilterKey(a) == artistFilterKey(b)
                val closeLength = kotlin.math.abs(a.durationMs - b.durationMs) <= DUPLICATE_DURATION_TOLERANCE_MS
                if (sameArtist || closeLength) union(a.id, b.id)
            }
        }
    }

    return entries.map { it.second }
        .groupBy { find(it.id) }
        .values
        .filter { it.size >= 2 }
        .map { list ->
            val sorted = list.sortedWith(compareByDescending<Track> { it.sizeBytes }.thenBy { it.id })
            val keeper = sorted.first()
            val sameArtist = list.all { artistFilterKey(it) == artistFilterKey(keeper) }
            DuplicateGroup(
                key = normaliseTitleForDuplicate(keeper.title),
                title = mostCommonTitle(list),
                reason = if (sameArtist) "Same title and artist" else "Same title and close length",
                tracks = sorted,
            )
        }
        .sortedWith(
            compareBy<DuplicateGroup, String>(String.CASE_INSENSITIVE_ORDER) { it.title }
                .thenBy { it.tracks.first().id },
        )
}

private fun mostCommonTitle(tracks: List<Track>): String =
    tracks.groupingBy { it.title.trim() }.eachCount().entries
        .sortedWith(
            compareByDescending<Map.Entry<String, Int>> { it.value }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.key },
        )
        .first()
        .key

/** The copy to keep: the largest file, or the one with the lowest id on a tie. */
fun suggestedKeeper(group: DuplicateGroup): Track =
    group.tracks.sortedWith(compareByDescending<Track> { it.sizeBytes }.thenBy { it.id }).first()

/** The copies to remove from [group] when the copy with [keepId] is kept. */
fun duplicatesToRemove(group: DuplicateGroup, keepId: Long): List<Track> =
    group.tracks.filter { it.id != keepId }

/** A one-line count for the Settings card: "No duplicates found", "1 duplicate group · 2 songs". */
fun duplicateGroupsSummary(groups: List<DuplicateGroup>): String {
    if (groups.isEmpty()) return "No duplicate songs found"
    val songs = groups.sumOf { it.tracks.size }
    val label = if (groups.size == 1) "1 duplicate group" else "${groups.size} duplicate groups"
    return "$label · ${songCountLabel(songs)}"
}

// --- Album-art cache ----------------------------------------------------------

/** The album-art cache limits offered in Settings, in MB. */
val ART_CACHE_LIMIT_OPTIONS_MB: List<Int> = listOf(100, 250, 500, 1000)

/** The album-art cache limit used until the listener picks another one, in MB. */
const val DEFAULT_ART_CACHE_LIMIT_MB: Int = 250

/** The cache limit snapped to an offered choice (the nearest choice below it, or the smallest). */
fun sanitizeArtCacheLimitMb(mb: Int): Int =
    ART_CACHE_LIMIT_OPTIONS_MB.lastOrNull { it <= mb } ?: ART_CACHE_LIMIT_OPTIONS_MB.first()

/** The label of a cache limit: "250 MB", "1 GB". */
fun artCacheLimitLabel(mb: Int): String =
    if (mb >= 1000 && mb % 1000 == 0) "${mb / 1000} GB" else "$mb MB"

/** A cache size in bytes as short text: "512 B", "14 KB", "12.5 MB", "1.2 GB". */
fun formatCacheSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> String.format(Locale.ROOT, "%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    bytes >= 1024L * 1024L -> String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.ROOT, "%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}
