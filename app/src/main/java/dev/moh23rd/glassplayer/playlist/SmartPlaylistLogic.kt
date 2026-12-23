package dev.moh23rd.glassplayer.playlist

import dev.moh23rd.glassplayer.data.Track
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

/** How a smart playlist orders the songs its rules find. */
enum class SmartSort(val label: String) {
    Title("Title"),
    Artist("Artist"),
    Recent("Recently added"),
    Longest("Longest"),
}

/**
 * The rules of a smart playlist. A blank text rule means "any"; 0 means "no
 * limit". [minDurationSec] and [maxDurationSec] bound the song length in
 * seconds, and [addedWithinDays] keeps songs added in the last N days.
 */
data class SmartRules(
    val artist: String = "",
    val genre: String = "",
    val album: String = "",
    val title: String = "",
    val likedOnly: Boolean = false,
    val minDurationSec: Int = 0,
    val maxDurationSec: Int = 0,
    val addedWithinDays: Int = 0,
    val limit: Int = 0,
    val sort: SmartSort = SmartSort.Title,
) {
    /** True when no rule narrows the library; the playlist then holds every song (up to the limit). */
    val isEmpty: Boolean
        get() = artist.isBlank() && genre.isBlank() && album.isBlank() && title.isBlank() &&
            !likedOnly && minDurationSec <= 0 && maxDurationSec <= 0 && addedWithinDays <= 0
}

/** A saved smart playlist: a name and the rules that pick and order its songs. */
data class SmartPlaylist(
    val id: String,
    val name: String,
    val rules: SmartRules = SmartRules(),
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

/** Cleans the rules: trimmed text, non-negative limits, and a maximum that is at least the minimum. */
fun sanitizeSmartRules(rules: SmartRules): SmartRules {
    val min = rules.minDurationSec.coerceAtLeast(0)
    val max = rules.maxDurationSec.coerceAtLeast(0)
    return rules.copy(
        artist = rules.artist.trim(),
        genre = rules.genre.trim(),
        album = rules.album.trim(),
        title = rules.title.trim(),
        minDurationSec = min,
        maxDurationSec = if (max in 1 until min) min else max,
        addedWithinDays = rules.addedWithinDays.coerceAtLeast(0),
        limit = rules.limit.coerceAtLeast(0),
    )
}

/** A new smart playlist. */
fun newSmartPlaylist(id: String, name: String, rules: SmartRules, nowMs: Long = 0L): SmartPlaylist = SmartPlaylist(
    id = id,
    name = sanitizePlaylistName(name),
    rules = sanitizeSmartRules(rules),
    createdAt = nowMs,
    updatedAt = nowMs,
)

/** Renames the smart playlist with [id]. */
fun renameSmartPlaylist(list: List<SmartPlaylist>, id: String, name: String, nowMs: Long = 0L): List<SmartPlaylist> {
    val clean = sanitizePlaylistName(name)
    var changed = false
    val result = list.map {
        if (it.id != id || it.name == clean) {
            it
        } else {
            changed = true
            it.copy(name = clean, updatedAt = nowMs)
        }
    }
    return if (changed) result else list
}

/** Replaces the rules of the smart playlist with [id]. */
fun updateSmartRules(list: List<SmartPlaylist>, id: String, rules: SmartRules, nowMs: Long = 0L): List<SmartPlaylist> {
    val clean = sanitizeSmartRules(rules)
    var changed = false
    val result = list.map {
        if (it.id != id || it.rules == clean) {
            it
        } else {
            changed = true
            it.copy(rules = clean, updatedAt = nowMs)
        }
    }
    return if (changed) result else list
}

/** Removes the smart playlist with [id]. */
fun deleteSmartPlaylist(list: List<SmartPlaylist>, id: String): List<SmartPlaylist> = list.filter { it.id != id }

// --- Rules ------------------------------------------------------------------

/**
 * True when [track] meets every filter in [rules]. The text rules match
 * anywhere in the tag, ignoring case. Liked songs are the ids in [likedIds].
 * [nowSec] is the current time in seconds since the epoch, used by
 * [SmartRules.addedWithinDays].
 */
fun matchesSmartRules(track: Track, rules: SmartRules, likedIds: Set<Long>, nowSec: Long): Boolean {
    val r = sanitizeSmartRules(rules)
    if (r.artist.isNotEmpty() && !track.artist.contains(r.artist, ignoreCase = true)) return false
    if (r.genre.isNotEmpty() && !track.genre.contains(r.genre, ignoreCase = true)) return false
    if (r.album.isNotEmpty() && !track.album.contains(r.album, ignoreCase = true)) return false
    if (r.title.isNotEmpty() && !track.title.contains(r.title, ignoreCase = true)) return false
    if (r.likedOnly && track.id !in likedIds) return false
    if (r.minDurationSec > 0 && track.durationMs < r.minDurationSec * 1000L) return false
    if (r.maxDurationSec > 0 && track.durationMs > r.maxDurationSec * 1000L) return false
    if (r.addedWithinDays > 0) {
        val cutoff = nowSec - r.addedWithinDays * 86_400L
        if (track.dateAddedSec <= 0L || track.dateAddedSec < cutoff) return false
    }
    return true
}

/**
 * The songs [rules] pick from [tracks], sorted by [SmartRules.sort], and cut
 * to [SmartRules.limit] when it is above zero.
 */
fun smartPlaylistTracks(
    tracks: List<Track>,
    rules: SmartRules,
    likedIds: Set<Long>,
    nowSec: Long,
): List<Track> {
    val r = sanitizeSmartRules(rules)
    val picked = tracks.filter { matchesSmartRules(it, r, likedIds, nowSec) }
    val sorted = when (r.sort) {
        SmartSort.Title -> picked.sortedWith(
            compareBy<Track, String>(String.CASE_INSENSITIVE_ORDER) { it.title }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.artist },
        )

        SmartSort.Artist -> picked.sortedWith(
            compareBy<Track, String>(String.CASE_INSENSITIVE_ORDER) { it.artist }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.album }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
        )

        SmartSort.Recent -> picked.sortedWith(
            compareByDescending<Track> { it.dateAddedSec }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
        )

        SmartSort.Longest -> picked.sortedWith(
            compareByDescending<Track> { it.durationMs }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
        )
    }
    return if (r.limit > 0) sorted.take(r.limit) else sorted
}

private fun minutesLabel(seconds: Int): String =
    if (seconds % 60 == 0) {
        (seconds / 60).toString()
    } else {
        String.format(Locale.US, "%.1f", seconds / 60.0)
    }

/**
 * A short description of [rules] for the smart playlist screen, for example
 * "Genre: Rock · Liked songs · 3–6 min · by Artist". With no rules it reads
 * "All songs".
 */
fun smartRuleSummary(rules: SmartRules): String {
    val r = sanitizeSmartRules(rules)
    val parts = ArrayList<String>()
    if (r.artist.isNotEmpty()) parts += "Artist: ${r.artist}"
    if (r.genre.isNotEmpty()) parts += "Genre: ${r.genre}"
    if (r.album.isNotEmpty()) parts += "Album: ${r.album}"
    if (r.title.isNotEmpty()) parts += "Title has \"${r.title}\""
    if (r.likedOnly) parts += "Liked songs"
    val min = r.minDurationSec
    val max = r.maxDurationSec
    when {
        min > 0 && max > 0 -> parts += "${minutesLabel(min)}–${minutesLabel(max)} min"
        min > 0 -> parts += "${minutesLabel(min)} min or longer"
        max > 0 -> parts += "${minutesLabel(max)} min or shorter"
    }
    if (r.addedWithinDays > 0) {
        parts += if (r.addedWithinDays == 1) "Added in the last day" else "Added in the last ${r.addedWithinDays} days"
    }
    if (r.limit > 0) parts += "Up to ${r.limit} songs"
    if (parts.isEmpty()) parts += "All songs"
    if (r.sort != SmartSort.Title) parts += "by ${r.sort.label}"
    return parts.joinToString(" · ")
}

// --- Saved smart playlists ----------------------------------------------------

private const val RECORD_START = "S"
private const val ABSENT = "-"

private fun enc(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

private fun dec(value: String): String =
    runCatching { URLDecoder.decode(value, Charsets.UTF_8.name()) }.getOrDefault(value)

/** Writes [list] as text (an "S" line per smart playlist, then key=value lines). */
fun encodeSmartPlaylists(list: List<SmartPlaylist>): String {
    if (list.isEmpty()) return ""
    val out = StringBuilder()
    for (smart in list) {
        val r = sanitizeSmartRules(smart.rules)
        out.append(RECORD_START).append('\n')
        out.append("id=").append(enc(smart.id)).append('\n')
        out.append("name=").append(enc(smart.name)).append('\n')
        out.append("artist=").append(if (r.artist.isEmpty()) ABSENT else enc(r.artist)).append('\n')
        out.append("genre=").append(if (r.genre.isEmpty()) ABSENT else enc(r.genre)).append('\n')
        out.append("album=").append(if (r.album.isEmpty()) ABSENT else enc(r.album)).append('\n')
        out.append("title=").append(if (r.title.isEmpty()) ABSENT else enc(r.title)).append('\n')
        out.append("liked=").append(if (r.likedOnly) 1 else 0).append('\n')
        out.append("min=").append(r.minDurationSec).append('\n')
        out.append("max=").append(r.maxDurationSec).append('\n')
        out.append("days=").append(r.addedWithinDays).append('\n')
        out.append("limit=").append(r.limit).append('\n')
        out.append("sort=").append(r.sort.name).append('\n')
        out.append("created=").append(smart.createdAt).append('\n')
        out.append("updated=").append(smart.updatedAt).append('\n')
    }
    return out.toString().trimEnd('\n')
}

/** Reads the text written by [encodeSmartPlaylists]. Broken records and lines are skipped. */
fun decodeSmartPlaylists(text: String?): List<SmartPlaylist> {
    if (text.isNullOrBlank()) return emptyList()
    val result = ArrayList<SmartPlaylist>()
    var inRecord = false
    var id: String? = null
    var name: String? = null
    var rules = SmartRules()
    var created = 0L
    var updated = 0L

    fun text(value: String): String = if (value == ABSENT) "" else dec(value)

    fun flush() {
        val recordId = id
        val recordName = name
        if (inRecord && !recordId.isNullOrBlank() && !recordName.isNullOrBlank()) {
            result += SmartPlaylist(
                id = recordId,
                name = dec(recordName),
                rules = sanitizeSmartRules(rules),
                createdAt = created,
                updatedAt = updated,
            )
        }
        inRecord = false
        id = null
        name = null
        rules = SmartRules()
        created = 0L
        updated = 0L
    }

    for (raw in text.split('\n')) {
        val line = raw.trimEnd('\r').trim()
        if (line.isEmpty()) continue
        if (line == RECORD_START) {
            flush()
            inRecord = true
            continue
        }
        if (!inRecord) continue
        val key = line.substringBefore('=', "")
        val value = line.substringAfter('=', "")
        when (key) {
            "id" -> id = dec(value)
            "name" -> name = dec(value)
            "artist" -> rules = rules.copy(artist = text(value))
            "genre" -> rules = rules.copy(genre = text(value))
            "album" -> rules = rules.copy(album = text(value))
            "title" -> rules = rules.copy(title = text(value))
            "liked" -> rules = rules.copy(likedOnly = value == "1")
            "min" -> rules = rules.copy(minDurationSec = value.toIntOrNull()?.coerceAtLeast(0) ?: 0)
            "max" -> rules = rules.copy(maxDurationSec = value.toIntOrNull()?.coerceAtLeast(0) ?: 0)
            "days" -> rules = rules.copy(addedWithinDays = value.toIntOrNull()?.coerceAtLeast(0) ?: 0)
            "limit" -> rules = rules.copy(limit = value.toIntOrNull()?.coerceAtLeast(0) ?: 0)
            "sort" -> rules = rules.copy(sort = SmartSort.entries.firstOrNull { it.name == value } ?: SmartSort.Title)
            "created" -> created = value.toLongOrNull() ?: 0L
            "updated" -> updated = value.toLongOrNull() ?: 0L
        }
    }
    flush()
    return result
}
