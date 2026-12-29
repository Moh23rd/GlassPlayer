package app.phonokeep.player.lyrics

import app.phonokeep.player.data.Track
import java.net.URLDecoder
import java.util.Locale

/** One `.lrc` or `.ttml` file found in the chosen lyrics folder. [path] is its document URI text. */
data class LyricsFile(val name: String, val path: String, val text: String)

/** What one scan of a lyrics folder found. */
data class LyricsMatchResult(
    val matches: Map<Long, String>,
    val matchedFiles: Int,
    val files: Int,
) {
    val matchedSongs: Int get() = matches.size
}

// "01 - ", "01. ", "1." or "01 " at the start of a file name: a track number before the title.
private val TRACK_NUMBER_PREFIX = Regex("^\\s*\\d{1,3}(?:\\s*[-_)]\\s*|\\.\\s+|\\.(?=\\S)|\\s+)")
private val APOSTROPHE = Regex("['\u2019]")
private val NON_WORD = Regex("[^\\p{L}\\p{N}]+")

/** The file name of a lyrics file without its folder and `.lrc` or `.ttml` extension. */
fun lyricsFileStem(fileName: String): String {
    val base = fileName.substringAfterLast('/').substringAfterLast('\\').trim()
    val stem = when {
        base.endsWith(".lrc", ignoreCase = true) -> base.dropLast(4)
        base.endsWith(".ttml", ignoreCase = true) -> base.dropLast(5)
        else -> base
    }
    return stem.trim()
}

/**
 * The comparison key of a title or file name: lowercase letters and digits
 * separated by single spaces, so "Don't Stop!" and "dont stop" match.
 */
fun normaliseLyricsKey(text: String): String =
    text.lowercase(Locale.ROOT)
        .replace(APOSTROPHE, "")
        .replace(NON_WORD, " ")
        .trim()

/**
 * The names a track's lyrics file may have: "Title", "Artist - Title" and
 * "Title - Artist". The artist forms are left out when the song has no artist.
 */
fun lyricsKeysFor(title: String, artist: String): List<String> {
    val keys = mutableListOf<String>()
    val titleKey = normaliseLyricsKey(title)
    if (titleKey.isNotEmpty()) keys += titleKey
    val knownArtist = artist.trim().takeUnless { it.isEmpty() || it.equals("Unknown artist", ignoreCase = true) }
    if (knownArtist != null && titleKey.isNotEmpty()) {
        keys += normaliseLyricsKey("$knownArtist - $title")
        keys += normaliseLyricsKey("$title - $knownArtist")
    }
    return keys.distinct()
}

/** The keys of a lyrics file name: the plain stem and the stem without a leading track number. */
fun lyricsFileKeys(fileName: String): List<String> {
    val stem = lyricsFileStem(fileName)
    val withoutNumber = stem.replace(TRACK_NUMBER_PREFIX, "").trim()
    return listOf(stem, withoutNumber)
        .map(::normaliseLyricsKey)
        .filter { it.isNotEmpty() }
        .distinct()
}

/**
 * Matches `.lrc` and `.ttml` [files] to library [tracks] by name: a file
 * called "Title.lrc", "Artist - Title.ttml" or "Title - Artist.lrc" (with or
 * without a leading track number) belongs to the song with that title and
 * artist. Returns the first matching file's text per song id and how many
 * files and songs matched.
 */
fun matchLyricsFiles(files: List<LyricsFile>, tracks: List<Track>): LyricsMatchResult {
    val byKey = HashMap<String, Pair<String, String>>()
    for (file in files) {
        for (key in lyricsFileKeys(file.name)) {
            byKey.putIfAbsent(key, file.name to file.text)
        }
    }
    val matches = LinkedHashMap<Long, String>()
    val matchedFiles = HashSet<String>()
    for (track in tracks) {
        val hit = lyricsKeysFor(track.title, track.artist)
            .firstNotNullOfOrNull { key -> byKey[key] } ?: continue
        matches[track.id] = hit.second
        matchedFiles += hit.first
    }
    return LyricsMatchResult(matches = matches, matchedFiles = matchedFiles.size, files = files.size)
}

/** A readable name for a chosen lyrics folder URI (the part after the volume, for example "Music/Lyrics"). */
fun lyricsFolderLabel(uriText: String): String {
    if (uriText.isBlank()) return ""
    val decoded = runCatching { URLDecoder.decode(uriText, "UTF-8") }.getOrDefault(uriText)
    val tail = if ("/document/" in decoded) {
        decoded.substringAfterLast("/document/")
    } else {
        decoded.substringAfterLast("/tree/", "")
    }
    val path = tail.substringAfter(':', tail).trim('/')
    return path.ifEmpty { "Chosen folder" }
}
