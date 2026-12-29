package app.phonokeep.player.playlist

import app.phonokeep.player.data.Track
import app.phonokeep.player.library.songCountLabel
import app.phonokeep.player.playback.EQ_DEFAULT_PRESET
import app.phonokeep.player.playback.EqualizerSettings
import app.phonokeep.player.playback.decodeEqBands
import app.phonokeep.player.playback.encodeEqBands
import app.phonokeep.player.playback.sanitizeEqPreset
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

/** The name a new playlist gets when the listener leaves the name empty. */
const val DEFAULT_PLAYLIST_NAME = "New playlist"

/**
 * The cover colours offered for a playlist (ARGB values). A playlist without
 * one has no colour tint behind its collage.
 */
val PLAYLIST_COLORS: List<Int> = listOf(
    0xFFE57373.toInt(), // red
    0xFFF06292.toInt(), // pink
    0xFFBA68C8.toInt(), // purple
    0xFF7986CB.toInt(), // indigo
    0xFF64B5F6.toInt(), // blue
    0xFF4DB6AC.toInt(), // teal
    0xFF81C784.toInt(), // green
    0xFFFFB74D.toInt(), // orange
)

/**
 * One user playlist: its name, its songs in order, an optional cover colour
 * and an optional equaliser that is used while this playlist plays.
 *
 * [m3uUri] is the MediaStore URI of the M3U8 copy in Downloads, when the
 * playlist has one. The copy is rewritten whenever the playlist changes.
 */
data class Playlist(
    val id: String,
    val name: String,
    val trackIds: List<Long> = emptyList(),
    val coverColor: Int? = null,
    /** When set, this equaliser is used while the playlist plays instead of the app equaliser. */
    val eq: EqualizerSettings? = null,
    /** The M3U8 file linked to this playlist (its MediaStore URI), or "" when none. */
    val m3uUri: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    val songCount: Int get() = trackIds.size
}

// --- Names and edits ---------------------------------------------------------

/** A clean playlist name: trimmed, single spaces, and [DEFAULT_PLAYLIST_NAME] when blank. */
fun sanitizePlaylistName(name: String): String =
    name.trim().replace(Regex("\\s+"), " ").ifEmpty { DEFAULT_PLAYLIST_NAME }

/**
 * A name that no playlist uses yet: [name] when it is free, otherwise
 * "Name 2", "Name 3" and so on (compared ignoring case).
 */
fun uniquePlaylistName(name: String, existing: Collection<String>): String {
    val base = sanitizePlaylistName(name)
    val taken = existing.map { it.trim().lowercase(Locale.ROOT) }.toSet()
    if (base.lowercase(Locale.ROOT) !in taken) return base
    var number = 2
    while (true) {
        val candidate = "$base $number"
        if (candidate.lowercase(Locale.ROOT) !in taken) return candidate
        number++
    }
}

/** A new, empty playlist. */
fun newPlaylist(id: String, name: String, nowMs: Long = 0L, trackIds: List<Long> = emptyList()): Playlist = Playlist(
    id = id,
    name = sanitizePlaylistName(name),
    trackIds = trackIds.distinct(),
    createdAt = nowMs,
    updatedAt = nowMs,
)

/** Renames the playlist with [id]. Blank names fall back to [DEFAULT_PLAYLIST_NAME]. */
fun renamePlaylist(playlists: List<Playlist>, id: String, name: String, nowMs: Long = 0L): List<Playlist> {
    val clean = sanitizePlaylistName(name)
    var changed = false
    val result = playlists.map { playlist ->
        if (playlist.id != id || playlist.name == clean) {
            playlist
        } else {
            changed = true
            playlist.copy(name = clean, updatedAt = nowMs)
        }
    }
    return if (changed) result else playlists
}

/** Removes the playlist with [id] and returns the rest. */
fun deletePlaylist(playlists: List<Playlist>, id: String): List<Playlist> = playlists.filter { it.id != id }

/**
 * Appends [trackIds] to the playlist with [id], keeping their order and
 * skipping songs the playlist already has (and repeats inside [trackIds]).
 * Returns the same list when nothing was added.
 */
fun addTracksToPlaylist(
    playlists: List<Playlist>,
    id: String,
    trackIds: List<Long>,
    nowMs: Long = 0L,
): List<Playlist> {
    val playlist = playlists.firstOrNull { it.id == id } ?: return playlists
    val known = playlist.trackIds.toMutableSet()
    val added = ArrayList<Long>()
    for (trackId in trackIds) {
        if (known.add(trackId)) added += trackId
    }
    if (added.isEmpty()) return playlists
    return playlists.map {
        if (it.id == id) it.copy(trackIds = it.trackIds + added, updatedAt = nowMs) else it
    }
}

/** Removes the song at [index] (one entry, so a playlist can be trimmed in order). */
fun removeTrackAt(playlists: List<Playlist>, id: String, index: Int, nowMs: Long = 0L): List<Playlist> {
    val playlist = playlists.firstOrNull { it.id == id } ?: return playlists
    if (index !in playlist.trackIds.indices) return playlists
    val updated = playlist.trackIds.toMutableList().also { it.removeAt(index) }
    return playlists.map {
        if (it.id == id) it.copy(trackIds = updated, updatedAt = nowMs) else it
    }
}

/** Removes every song whose id is in [trackIds] from the playlist with [id]. */
fun removeTracksFromPlaylist(
    playlists: List<Playlist>,
    id: String,
    trackIds: Set<Long>,
    nowMs: Long = 0L,
): List<Playlist> {
    val playlist = playlists.firstOrNull { it.id == id } ?: return playlists
    if (trackIds.isEmpty()) return playlists
    val kept = playlist.trackIds.filter { it !in trackIds }
    if (kept.size == playlist.trackIds.size) return playlists
    return playlists.map {
        if (it.id == id) it.copy(trackIds = kept, updatedAt = nowMs) else it
    }
}

/**
 * Moves the song at [from] to the place [to] in the playlist with [id]. The
 * song lands at index [to] (one step up or down swaps it with its neighbour).
 * Out-of-range moves change nothing.
 */
fun moveTrackInPlaylist(playlists: List<Playlist>, id: String, from: Int, to: Int, nowMs: Long = 0L): List<Playlist> {
    val playlist = playlists.firstOrNull { it.id == id } ?: return playlists
    if (from !in playlist.trackIds.indices || to !in playlist.trackIds.indices || from == to) return playlists
    val moved = playlist.trackIds.toMutableList()
    val item = moved.removeAt(from)
    moved.add(to, item)
    return playlists.map {
        if (it.id == id) it.copy(trackIds = moved, updatedAt = nowMs) else it
    }
}

/**
 * Moves [trackId] next to [neighborId] in the playlist with [id], keeping the
 * same index meaning as [moveTrackInPlaylist]: [neighborId]'s original raw
 * index is the target index after removal. Missing songs between the two do
 * not change the visible move: moving down past a missing song and the next
 * visible song lands after that next visible song.
 */
fun moveTrackNextToNeighbor(
    playlists: List<Playlist>,
    id: String,
    trackId: Long,
    neighborId: Long,
    nowMs: Long = 0L,
): List<Playlist> {
    val playlist = playlists.firstOrNull { it.id == id } ?: return playlists
    val from = playlist.trackIds.indexOf(trackId)
    val to = playlist.trackIds.indexOf(neighborId)
    if (from < 0 || to < 0 || from == to) return playlists
    return moveTrackInPlaylist(playlists, id, from, to, nowMs)
}

/** Replaces the playlist with the same id as [updated] and stamps [nowMs]. */
fun updatePlaylist(playlists: List<Playlist>, updated: Playlist, nowMs: Long = 0L): List<Playlist> {
    val existing = playlists.firstOrNull { it.id == updated.id } ?: return playlists
    val stamped = updated.copy(updatedAt = nowMs)
    if (existing == stamped) return playlists
    return playlists.map { if (it.id == updated.id) stamped else it }
}

// --- Songs of a playlist ------------------------------------------------------

/** The playlist's songs from the library, in playlist order. Missing ids are skipped. */
fun playlistTracks(playlist: Playlist, library: List<Track>): List<Track> {
    if (playlist.trackIds.isEmpty() || library.isEmpty()) return emptyList()
    val byId = library.associateBy { it.id }
    return playlist.trackIds.mapNotNull { byId[it] }
}

/** The songs shown on the playlist's collage cover: the first [max] playable songs. */
fun playlistCoverTracks(playlist: Playlist, library: List<Track>, max: Int = 4): List<Track> =
    playlistTracks(playlist, library).take(max.coerceAtLeast(0))

/** "3 songs · 12 min" for a playlist's [tracks]. */
fun playlistSubtitle(tracks: List<Track>): String {
    val length = app.phonokeep.player.library.formatTotalDuration(tracks.sumOf { it.durationMs })
    return "${songCountLabel(tracks.size)} · $length"
}

// --- Saved playlists -----------------------------------------------------------

private const val RECORD_START = "P"
private const val ABSENT = "-"

private fun enc(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

private fun dec(value: String): String =
    runCatching { URLDecoder.decode(value, Charsets.UTF_8.name()) }.getOrDefault(value)

private fun encodeEqLine(eq: EqualizerSettings?): String =
    if (eq == null) {
        ABSENT
    } else {
        "${if (eq.enabled) 1 else 0};${eq.preset};${encodeEqBands(eq.bandLevelsMb)}"
    }

private fun decodeEqLine(value: String): EqualizerSettings? {
    if (value == ABSENT || value.isBlank()) return null
    val parts = value.split(';')
    if (parts.size < 2) return null
    return EqualizerSettings(
        enabled = parts[0].trim() == "1",
        preset = sanitizeEqPreset(parts[1].trim().toIntOrNull() ?: EQ_DEFAULT_PRESET),
        bandLevelsMb = decodeEqBands(parts.getOrNull(2)),
    )
}

/**
 * Writes [playlists] as text (one record per playlist: a "P" line, then
 * key=value lines, then one "track=<id>" line per song). Names, ids and the
 * M3U8 URI are URL-encoded, so any characters survive a round trip.
 */
fun encodePlaylists(playlists: List<Playlist>): String {
    if (playlists.isEmpty()) return ""
    val out = StringBuilder()
    for (playlist in playlists) {
        out.append(RECORD_START).append('\n')
        out.append("id=").append(enc(playlist.id)).append('\n')
        out.append("name=").append(enc(playlist.name)).append('\n')
        out.append("color=").append(playlist.coverColor?.toString() ?: ABSENT).append('\n')
        out.append("created=").append(playlist.createdAt).append('\n')
        out.append("updated=").append(playlist.updatedAt).append('\n')
        out.append("m3u=").append(if (playlist.m3uUri.isEmpty()) ABSENT else enc(playlist.m3uUri)).append('\n')
        out.append("eq=").append(encodeEqLine(playlist.eq)).append('\n')
        for (trackId in playlist.trackIds) {
            out.append("track=").append(trackId).append('\n')
        }
    }
    return out.toString().trimEnd('\n')
}

/** Reads the text written by [encodePlaylists]. Broken records and lines are skipped. */
fun decodePlaylists(text: String?): List<Playlist> {
    if (text.isNullOrBlank()) return emptyList()
    val result = ArrayList<Playlist>()
    var inRecord = false
    var id: String? = null
    var name: String? = null
    var color: Int? = null
    var created = 0L
    var updated = 0L
    var m3u = ""
    var eq: EqualizerSettings? = null
    var tracks = ArrayList<Long>()

    fun flush() {
        val recordId = id
        val recordName = name
        if (inRecord && !recordId.isNullOrBlank() && !recordName.isNullOrBlank()) {
            result += Playlist(
                id = recordId,
                name = dec(recordName),
                trackIds = tracks.distinct(),
                coverColor = color,
                eq = eq,
                m3uUri = m3u,
                createdAt = created,
                updatedAt = updated,
            )
        }
        inRecord = false
        id = null
        name = null
        color = null
        created = 0L
        updated = 0L
        m3u = ""
        eq = null
        tracks = ArrayList()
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
            "color" -> color = value.toIntOrNull()
            "created" -> created = value.toLongOrNull() ?: 0L
            "updated" -> updated = value.toLongOrNull() ?: 0L
            "m3u" -> m3u = if (value == ABSENT) "" else dec(value)
            "eq" -> eq = decodeEqLine(value)
            "track" -> value.toLongOrNull()?.let { tracks += it }
        }
    }
    flush()
    return result
}
