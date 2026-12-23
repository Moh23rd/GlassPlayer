package dev.moh23rd.glassplayer.playlist

import dev.moh23rd.glassplayer.data.Track
import java.util.Locale

/**
 * Importing playlists from other apps: M3U / M3U8 files, Exportify CSV files
 * and a pasted "Artist - Title" list. Everything here is pure Kotlin, so the
 * parsers and the matching to library songs are unit tested on the JVM.
 *
 * Matching runs in three steps: an exact file URI match (M3U files written by
 * Glass Player carry the song's URI), then song title, then artist. When the
 * title fits several songs (or only songs by another artist), the match is
 * "ambiguous" and the listener picks one in the review step; songs with no
 * match are "missing" and are skipped.
 */

/** One song wanted by an import, from an M3U entry, a CSV row or a pasted line. */
data class ImportQuery(
    val artist: String = "",
    val title: String = "",
    val location: String = "",
    val durationSec: Int = 0,
) {
    /** "Artist - Title", or just the title when the artist is unknown. */
    val label: String get() = if (artist.isBlank()) title else "$artist - $title"
}

/** How one wanted song matched the library. */
enum class MatchStatus { Matched, Ambiguous, Missing }

/**
 * The match for one [query]. [track] is set when the match is clear;
 * [candidates] holds the songs to choose from when it is ambiguous.
 */
data class ImportMatch(
    val query: ImportQuery,
    val status: MatchStatus,
    val track: Track? = null,
    val candidates: List<Track> = emptyList(),
)

// --- Shared text helpers -------------------------------------------------------

private val dashSeparator = Regex("\\s+[-–—]\\s+")
private val trackNumberPrefix = Regex("^\\d{1,3}(?:\\s*[-._–—)]\\s*|\\s+)")

/**
 * Splits "Artist - Title" at the first dash separator (" - ", " – " or " — "),
 * or at a tab. Without a separator the whole text is the title and the artist
 * is blank.
 */
fun splitArtistTitle(text: String): Pair<String, String> {
    val t = text.trim()
    val match = dashSeparator.find(t)
    if (match != null) {
        val artist = t.substring(0, match.range.first).trim()
        val title = t.substring(match.range.last + 1).trim()
        if (artist.isNotEmpty() && title.isNotEmpty()) return artist to title
    }
    val tab = t.indexOf('\t')
    if (tab > 0) {
        val artist = t.substring(0, tab).trim()
        val title = t.substring(tab + 1).trim()
        if (title.isNotEmpty()) return artist to title
    }
    return "" to t
}

/**
 * The song title guessed from a file location: the file name without its
 * folder, extension and leading track number ("Music/Alpha/01 - Sunrise.mp3"
 * gives "Sunrise").
 */
fun fileNameStem(location: String): String {
    val clean = location.substringBefore('?').substringBefore('#')
    val name = clean.substringAfterLast('/').substringAfterLast('\\')
    // Keep '+' as it is; URLDecoder would turn it into a space.
    val decoded = runCatching {
        java.net.URLDecoder.decode(name.replace("+", "%2B"), Charsets.UTF_8.name())
    }.getOrDefault(name)
    val dot = decoded.lastIndexOf('.')
    val withoutExt = if (dot > 0) decoded.substring(0, dot) else decoded
    val stripped = withoutExt.replace(trackNumberPrefix, "").trim()
    return stripped.ifEmpty { withoutExt.trim() }
}

/** The folder part of a file location, with forward slashes and no trailing slash. */
private fun folderHint(location: String): String =
    location.replace('\\', '/').substringBefore('?').substringBefore('#').substringBeforeLast('/', "").trimEnd('/')

// --- M3U / M3U8 -----------------------------------------------------------------

/** The playlist name in an M3U file's `#PLAYLIST:` line, or null when it has none. */
fun m3uPlaylistName(text: String?): String? {
    if (text == null) return null
    for (raw in text.removePrefix("\uFEFF").split('\n')) {
        val line = raw.trimEnd('\r').trim()
        if (line.isEmpty()) continue
        if (line.startsWith("#PLAYLIST:", ignoreCase = true)) {
            return line.substringAfter(':').trim().ifEmpty { null }
        }
        if (!line.startsWith("#")) break
    }
    return null
}

/**
 * Reads an M3U / M3U8 file into import queries. `#EXTINF:<seconds>,<info>`
 * lines give the length and "Artist - Title"; a plain location line without
 * `#EXTINF` takes its title from the file name. Comments and blank lines are
 * skipped, and Windows backslashes work.
 */
fun parseM3u(text: String): List<ImportQuery> {
    val queries = ArrayList<ImportQuery>()
    var pendingArtist = ""
    var pendingTitle = ""
    var pendingSeconds = 0
    var hasPending = false

    fun emit(rawLocation: String) {
        val location = rawLocation.trim()
        if (location.isEmpty()) return
        val title = if (hasPending) pendingTitle.ifBlank { fileNameStem(location) } else fileNameStem(location)
        val artist = if (hasPending) pendingArtist else ""
        queries += ImportQuery(
            artist = artist,
            title = title,
            location = location,
            durationSec = pendingSeconds,
        )
        pendingArtist = ""
        pendingTitle = ""
        pendingSeconds = 0
        hasPending = false
    }

    for (raw in text.removePrefix("\uFEFF").split('\n')) {
        val line = raw.trimEnd('\r').trim()
        if (line.isEmpty()) continue
        when {
            line.startsWith("#EXTINF:", ignoreCase = true) -> {
                val body = line.substringAfter(':')
                val comma = body.indexOf(',')
                val seconds = if (comma >= 0) body.substring(0, comma).trim().toIntOrNull() ?: 0 else 0
                val info = if (comma >= 0) body.substring(comma + 1).trim() else ""
                val (artist, title) = splitArtistTitle(info)
                pendingArtist = artist
                pendingTitle = title
                pendingSeconds = seconds.coerceAtLeast(0)
                hasPending = true
            }

            line.startsWith("#") -> Unit
            else -> emit(line)
        }
    }
    return queries
}

/**
 * Writes [tracks] as an M3U8 playlist text: `#EXTM3U`, `#PLAYLIST:<name>`,
 * then `#EXTINF:<seconds>,<artist> - <title>` and the song's location
 * (its URI by default) for every song.
 */
fun encodeM3u(
    playlistName: String,
    tracks: List<Track>,
    location: (Track) -> String = { it.uri },
): String {
    val out = StringBuilder()
    out.append("#EXTM3U\n")
    val name = playlistName.trim().replace('\n', ' ')
    if (name.isNotEmpty()) out.append("#PLAYLIST:").append(name).append('\n')
    for (track in tracks) {
        val seconds = ((track.durationMs.coerceAtLeast(0L) + 500L) / 1000L).toInt()
        val label = if (track.artist.isBlank()) track.title else "${track.artist} - ${track.title}"
        out.append("#EXTINF:").append(seconds).append(',')
            .append(label.replace('\n', ' ')).append('\n')
        out.append(location(track).replace('\n', ' ')).append('\n')
    }
    return out.toString()
}

// --- CSV (Exportify) -------------------------------------------------------------

/** One CSV row of cells. */
private fun isBlankRow(row: List<String>): Boolean = row.all { it.isBlank() }

/**
 * Parses CSV text into rows of cells, following RFC 4180: cells in quotes may
 * hold commas, newlines and doubled quotes (""). A byte-order mark, CRLF line
 * ends and blank lines are handled.
 */
fun parseCsv(text: String): List<List<String>> {
    val input = text.removePrefix("\uFEFF")
    val rows = ArrayList<List<String>>()
    var row = ArrayList<String>()
    val cell = StringBuilder()
    var inQuotes = false
    var cellStarted = false
    var i = 0

    fun endRow() {
        row.add(cell.toString())
        cell.setLength(0)
        cellStarted = false
        if (!isBlankRow(row)) rows.add(row)
        row = ArrayList()
    }

    while (i < input.length) {
        val c = input[i]
        if (inQuotes) {
            if (c == '"') {
                if (i + 1 < input.length && input[i + 1] == '"') {
                    cell.append('"')
                    i += 2
                    continue
                }
                inQuotes = false
            } else {
                cell.append(c)
            }
            i++
            continue
        }
        when (c) {
            '"' -> {
                inQuotes = true
                cellStarted = true
            }

            ',' -> {
                row.add(cell.toString())
                cell.setLength(0)
                cellStarted = true
            }

            '\r', '\n' -> {
                if (c == '\r' && i + 1 < input.length && input[i + 1] == '\n') i++
                endRow()
            }

            else -> {
                cell.append(c)
                cellStarted = true
            }
        }
        i++
    }
    if (cellStarted || cell.isNotEmpty() || row.isNotEmpty()) endRow()
    return rows
}

/** What an Exportify CSV file gave: the wanted songs, or why it could not be read. */
data class CsvImportResult(
    val queries: List<ImportQuery> = emptyList(),
    val error: String? = null,
)

/**
 * Reads an Exportify playlist CSV. The header row must have a "Track Name"
 * column; "Artist Name(s)" gives the artist (the first artist when there are
 * several) and "Duration (ms)" the length when present. Any other column
 * order works, and extra columns are ignored.
 */
fun parseExportifyCsv(text: String): CsvImportResult {
    val rows = parseCsv(text)
    if (rows.isEmpty()) return CsvImportResult(error = "The CSV file is empty.")
    val header = rows.first()
    val titleIndex = header.indexOfFirst { it.trim().equals("Track Name", ignoreCase = true) }
    if (titleIndex < 0) {
        return CsvImportResult(
            error = "This CSV has no \"Track Name\" column. Export the playlist from Exportify and try again.",
        )
    }
    val artistIndex = header.indexOfFirst {
        val h = it.trim().lowercase(Locale.ROOT)
        h == "artist name(s)" || h == "artist name" || h == "artist"
    }
    val durationIndex = header.indexOfFirst { it.trim().equals("Duration (ms)", ignoreCase = true) }
    val queries = ArrayList<ImportQuery>()
    for (row in rows.drop(1)) {
        val title = row.getOrNull(titleIndex)?.trim().orEmpty()
        if (title.isEmpty()) continue
        val artist = row.getOrNull(artistIndex)?.trim().orEmpty().substringBefore(',').trim()
        val ms = row.getOrNull(durationIndex)?.trim()?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        queries += ImportQuery(artist = artist, title = title, durationSec = (ms / 1000L).toInt())
    }
    if (queries.isEmpty()) return CsvImportResult(error = "The CSV file has no songs in it.")
    return CsvImportResult(queries = queries)
}

// --- Pasted "Artist - Title" list ---------------------------------------------------

/**
 * Reads a pasted list, one song per line: "Artist - Title" (or with an en or
 * em dash, or a tab between them). Lines without a separator are taken as the
 * title alone, and blank lines and lines starting with "#" are skipped.
 */
fun parseArtistTitleList(text: String): List<ImportQuery> {
    val queries = ArrayList<ImportQuery>()
    for (raw in text.removePrefix("\uFEFF").split('\n')) {
        val line = raw.trimEnd('\r').trim()
        if (line.isEmpty() || line.startsWith("#")) continue
        val (artist, title) = splitArtistTitle(line)
        if (title.isNotBlank()) queries += ImportQuery(artist = artist, title = title)
    }
    return queries
}

// --- Matching -----------------------------------------------------------------------

private fun norm(value: String): String = value.trim().lowercase(Locale.ROOT)

/** True when the song's artist fits the wanted artist: equal, or one name contains the other. */
private fun artistMatches(trackArtist: String, want: String): Boolean {
    val a = norm(trackArtist)
    val b = norm(want)
    if (a == b) return true
    if (a.isEmpty() || b.isEmpty()) return false
    return a.contains(b) || b.contains(a)
}

/** Keeps the candidates whose folder fits the location's folder, when any do. */
private fun narrowByFolder(candidates: List<Track>, location: String): List<Track> {
    val hint = folderHint(location).lowercase(Locale.ROOT)
    if (hint.isEmpty()) return candidates
    val narrowed = candidates.filter { track ->
        val folder = norm(track.folder)
        folder.isNotEmpty() && (hint == folder || hint.endsWith("/$folder"))
    }
    return narrowed.ifEmpty { candidates }
}

private fun matchOne(query: ImportQuery, tracks: List<Track>): ImportMatch {
    val location = query.location.trim()
    if (location.isNotEmpty()) {
        tracks.firstOrNull { it.uri == location }?.let { return ImportMatch(query, MatchStatus.Matched, it) }
    }
    var titleKey = norm(query.title)
    if (titleKey.isEmpty() && location.isNotEmpty()) titleKey = norm(fileNameStem(location))
    if (titleKey.isEmpty()) return ImportMatch(query, MatchStatus.Missing)
    val byTitle = tracks.filter { norm(it.title) == titleKey }
    if (byTitle.isEmpty()) return ImportMatch(query, MatchStatus.Missing)

    val wantedArtist = query.artist.trim()
    val pool = if (wantedArtist.isEmpty()) byTitle else byTitle.filter { artistMatches(it.artist, wantedArtist) }
    if (pool.isEmpty()) {
        // The title exists, but only by another artist: let the listener pick.
        return ImportMatch(query, MatchStatus.Ambiguous, candidates = byTitle)
    }
    val narrowed = if (location.isNotEmpty()) narrowByFolder(pool, location) else pool
    return if (narrowed.size == 1) {
        ImportMatch(query, MatchStatus.Matched, narrowed.first())
    } else {
        ImportMatch(query, MatchStatus.Ambiguous, candidates = narrowed)
    }
}

/**
 * Matches every query to the library [tracks]. Each entry is Matched,
 * Ambiguous (with the candidates to pick from) or Missing.
 */
fun matchImport(queries: List<ImportQuery>, tracks: List<Track>): List<ImportMatch> =
    queries.map { matchOne(it, tracks) }

/**
 * The songs to add after the review step: every clear match, plus the chosen
 * candidate for each ambiguous match (keyed by the match's index in
 * [matches]). Missing songs and ambiguous rows without a choice are skipped.
 * The order follows the import list.
 */
fun resolveImport(matches: List<ImportMatch>, choices: Map<Int, Long> = emptyMap()): List<Track> {
    val result = ArrayList<Track>()
    matches.forEachIndexed { index, match ->
        when (match.status) {
            MatchStatus.Matched -> match.track?.let { result += it }
            MatchStatus.Ambiguous -> {
                val chosenId = choices[index]
                if (chosenId != null) match.candidates.firstOrNull { it.id == chosenId }?.let { result += it }
            }

            MatchStatus.Missing -> Unit
        }
    }
    return result
}

/** How many matches are clear, waiting for a choice, or missing. */
data class ImportSummary(val matched: Int = 0, val ambiguous: Int = 0, val missing: Int = 0)

/** Counts the matches by status. */
fun importSummary(matches: List<ImportMatch>): ImportSummary = ImportSummary(
    matched = matches.count { it.status == MatchStatus.Matched },
    ambiguous = matches.count { it.status == MatchStatus.Ambiguous },
    missing = matches.count { it.status == MatchStatus.Missing },
)
