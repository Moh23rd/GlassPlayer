package app.phonokeep.player.playlist

import app.phonokeep.player.data.Track

/**
 * The result of reading an import file and matching it against the local
 * library, ready for the app to create a playlist from [matched].
 *
 * [error] is set when the file could not be read as a playlist (for example an
 * empty file or a CSV without the Exportify header); [matched] is then empty.
 * When the file was read but no song matches the library, [error] is null and
 * [matched] is empty.
 */
data class PlaylistImportResult(
    val name: String,
    val queries: Int = 0,
    val matches: List<ImportMatch> = emptyList(),
    val matched: List<Track> = emptyList(),
    val summary: ImportSummary = ImportSummary(),
    val error: String? = null,
) {
    /** True when at least one song of the file is in the library. */
    val hasMatches: Boolean get() = matched.isNotEmpty()
}

/**
 * The playlist name for an import: the `#PLAYLIST:` line when the file has
 * one, else the file name without its folder and extension, else
 * "Imported playlist". The result is cleaned with [sanitizePlaylistName].
 */
fun importPlaylistName(text: String, fileName: String): String {
    val fromTag = m3uPlaylistName(text)?.takeIf { it.isNotBlank() }
    if (fromTag != null) return sanitizePlaylistName(fromTag)
    val stem = fileName.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.').trim()
    return sanitizePlaylistName(stem.ifEmpty { "Imported playlist" })
}

/**
 * Reads [text] from the picked file named [fileName] and matches it to
 * [tracks]:
 *
 * - M3U / M3U8 files (`.m3u`, `.m3u8`, or text with a `#EXTM3U` line) go
 *   through [parseM3u].
 * - CSV files (`.csv`, or a first line with a `Track Name` column) go through
 *   [parseExportifyCsv]; its error is passed on.
 * - Any other text is read as a list of "Artist - Title" lines through
 *   [parseArtistTitleList].
 *
 * The matches are the same as [matchImport] gives; [PlaylistImportResult.matched]
 * holds every clear match in file order (ambiguous and missing songs are left
 * for a review step).
 */
fun buildPlaylistImport(text: String, fileName: String, tracks: List<Track>): PlaylistImportResult {
    val clean = text.removePrefix("\uFEFF")
    val name = importPlaylistName(clean, fileName)
    val ext = fileName.substringAfterLast('.', "").substringAfterLast('\\').lowercase()
    val looksM3u = ext == "m3u" || ext == "m3u8" ||
        clean.lineSequence().any { it.trim().startsWith("#EXTM3U", ignoreCase = true) }
    val looksCsv = ext == "csv" ||
        clean.lineSequence().firstOrNull { it.isNotBlank() }?.contains("Track Name", ignoreCase = true) == true
    val queries: List<ImportQuery> = when {
        looksM3u -> parseM3u(clean)
        looksCsv -> {
            val csv = parseExportifyCsv(clean)
            if (csv.error != null) return PlaylistImportResult(name = name, error = csv.error)
            csv.queries
        }

        else -> parseArtistTitleList(clean)
    }
    if (queries.isEmpty()) {
        return PlaylistImportResult(name = name, error = "The file has no songs in it.")
    }
    val matches = matchImport(queries, tracks)
    return PlaylistImportResult(
        name = name,
        queries = queries.size,
        matches = matches,
        matched = resolveImport(matches),
        summary = importSummary(matches),
        error = null,
    )
}
