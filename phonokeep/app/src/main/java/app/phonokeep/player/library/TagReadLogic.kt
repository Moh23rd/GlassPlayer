package app.phonokeep.player.library

import app.phonokeep.player.data.Track

/**
 * The tempo and ReplayGain values read from one song's file tags, saved with
 * the file's size and change time at the read. A later library load reuses
 * these values while the file matches, so each file is opened once instead of
 * on every load.
 */
data class CachedTagReads(
    val sizeBytes: Long = 0L,
    val modifiedSec: Long = 0L,
    val bpm: Double = 0.0,
    val rgTrackGainDb: Double? = null,
    val rgAlbumGainDb: Double? = null,
    val rgTrackPeak: Double? = null,
    val rgAlbumPeak: Double? = null,
)

/**
 * True when [cached] still belongs to [track]: the file size and the change
 * time agree whenever both sides know them. A zero on either side counts as
 * unknown, the same rule the loudness analysis uses.
 */
fun isTagReadsCurrent(track: Track, cached: CachedTagReads): Boolean {
    if (cached.sizeBytes != 0L && track.sizeBytes != 0L && cached.sizeBytes != track.sizeBytes) return false
    if (cached.modifiedSec != 0L && track.fileModifiedSec != 0L && cached.modifiedSec != track.fileModifiedSec) return false
    return true
}

/** The cache entry for [track] with the tag values read from its file. */
fun tagReadsFor(track: Track, bpm: Double, rg: ReplayGainTags): CachedTagReads = CachedTagReads(
    sizeBytes = track.sizeBytes,
    modifiedSec = track.fileModifiedSec,
    bpm = if (bpm.isFinite() && bpm > 0.0) bpm else 0.0,
    rgTrackGainDb = rg.trackGainDb,
    rgAlbumGainDb = rg.albumGainDb,
    rgTrackPeak = rg.trackPeak,
    rgAlbumPeak = rg.albumPeak,
)

/** [this] song with the tempo and ReplayGain values saved in [cached]. */
fun Track.withCachedTagReads(cached: CachedTagReads): Track = copy(
    bpm = cached.bpm,
    rgTrackGainDb = cached.rgTrackGainDb,
    rgAlbumGainDb = cached.rgAlbumGainDb,
    rgTrackPeak = cached.rgTrackPeak,
    rgAlbumPeak = cached.rgAlbumPeak,
)

/** The songs with their tempo and ReplayGain values, and the cache entries to keep for them. */
data class TagReadsResult(
    val tracks: List<Track>,
    val entries: Map<Long, CachedTagReads>,
)

/**
 * Applies the saved [saved] reads to [tracks]. A song whose saved read still
 * matches its file keeps the saved values; every other song is read with
 * [read]. A song whose read gives null (the file could not be opened) is left
 * without tag values and is not saved, so the next load tries again. Songs
 * that are not in [tracks] are left out of [TagReadsResult.entries], so a song
 * that left the library leaves the cache.
 */
fun applyCachedTagReads(
    tracks: List<Track>,
    saved: Map<Long, CachedTagReads>,
    read: (Track) -> CachedTagReads?,
): TagReadsResult {
    val entries = HashMap<Long, CachedTagReads>(tracks.size)
    val loaded = tracks.map { track ->
        val cached = saved[track.id]?.takeIf { isTagReadsCurrent(track, it) }
        val reads = cached ?: read(track)
        if (reads == null) {
            track
        } else {
            entries[track.id] = reads
            track.withCachedTagReads(reads)
        }
    }
    return TagReadsResult(loaded, entries)
}

/**
 * Saves cache entries as text for a file: one line per song,
 * `id,sizeBytes,modifiedSec,bpm,rgTrackGainDb,rgAlbumGainDb,rgTrackPeak,rgAlbumPeak`.
 * A missing ReplayGain value is an empty field. The ids are sorted, so the
 * same entries always give the same text.
 */
fun encodeTagReads(entries: Map<Long, CachedTagReads>): String =
    entries.keys.sorted().joinToString("\n") { id ->
        val entry = entries.getValue(id)
        listOf(
            id.toString(),
            entry.sizeBytes.toString(),
            entry.modifiedSec.toString(),
            finiteTagNumber(entry.bpm) ?: "0",
            finiteTagNumber(entry.rgTrackGainDb).orEmpty(),
            finiteTagNumber(entry.rgAlbumGainDb).orEmpty(),
            finiteTagNumber(entry.rgTrackPeak).orEmpty(),
            finiteTagNumber(entry.rgAlbumPeak).orEmpty(),
        ).joinToString(",")
    }

/** Reads entries written by [encodeTagReads]. Bad lines and bad numbers are skipped. */
fun decodeTagReads(text: String?): Map<Long, CachedTagReads> {
    if (text.isNullOrBlank()) return emptyMap()
    val out = LinkedHashMap<Long, CachedTagReads>()
    for (raw in text.lineSequence()) {
        val line = raw.trim()
        if (line.isEmpty()) continue
        val parts = line.split(',')
        if (parts.size != 8) continue
        val id = parts[0].toLongOrNull() ?: continue
        val size = parts[1].toLongOrNull() ?: continue
        val modified = parts[2].toLongOrNull() ?: continue
        val bpm = parts[3].toDoubleOrNull() ?: continue
        if (!bpm.isFinite() || bpm < 0.0) continue
        val numbers = ArrayList<Double?>(4)
        var bad = false
        for (index in 4..7) {
            val part = parts[index]
            if (part.isEmpty()) {
                numbers.add(null)
                continue
            }
            val value = part.toDoubleOrNull()
            if (value == null || !value.isFinite()) {
                bad = true
                break
            }
            numbers.add(value)
        }
        if (bad) continue
        out[id] = CachedTagReads(
            sizeBytes = size,
            modifiedSec = modified,
            bpm = bpm,
            rgTrackGainDb = numbers[0],
            rgAlbumGainDb = numbers[1],
            rgTrackPeak = numbers[2],
            rgAlbumPeak = numbers[3],
        )
    }
    return out
}

private fun finiteTagNumber(value: Double?): String? =
    if (value != null && value.isFinite()) value.toString() else null
