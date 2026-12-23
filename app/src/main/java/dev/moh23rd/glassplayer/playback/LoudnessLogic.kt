package dev.moh23rd.glassplayer.playback

import dev.moh23rd.glassplayer.data.Track

/**
 * The local EBU R128 result for one song. [sizeBytes] and [modifiedSec] are
 * the file's size and change time when it was analysed, so a changed file is
 * analysed again instead of reusing an old result.
 */
data class AnalysedLoudness(
    val lufs: Double,
    val peak: Double,
    val sizeBytes: Long = 0L,
    val modifiedSec: Long = 0L,
)

/**
 * True when [analysed] still belongs to [track]: the file size and the
 * modification time agree whenever both sides know them. A zero on either
 * side counts as unknown.
 */
fun isAnalysisCurrent(track: Track, analysed: AnalysedLoudness): Boolean {
    if (analysed.sizeBytes != 0L && track.sizeBytes != 0L && analysed.sizeBytes != track.sizeBytes) return false
    if (analysed.modifiedSec != 0L && track.fileModifiedSec != 0L && analysed.modifiedSec != track.fileModifiedSec) return false
    return true
}

/** True when [track] has no saved analysis, or its file changed since it was analysed. */
fun needsLoudnessAnalysis(track: Track, analysed: AnalysedLoudness?): Boolean =
    analysed == null || !isAnalysisCurrent(track, analysed)

/**
 * Saves analysis results as text for SharedPreferences: one line per song,
 * `trackId,sizeBytes,modifiedSec,lufs,peak`.
 */
fun encodeAnalysedLoudness(results: Map<Long, AnalysedLoudness>): String =
    results.keys.sorted().joinToString("\n") { id ->
        val a = results.getValue(id)
        "${id},${a.sizeBytes},${a.modifiedSec},${a.lufs},${a.peak}"
    }

/** Reads results written by [encodeAnalysedLoudness]. Bad lines are skipped. */
fun decodeAnalysedLoudness(text: String?): Map<Long, AnalysedLoudness> {
    if (text.isNullOrBlank()) return emptyMap()
    val out = LinkedHashMap<Long, AnalysedLoudness>()
    for (raw in text.lineSequence()) {
        val line = raw.trim()
        if (line.isEmpty()) continue
        val parts = line.split(',')
        if (parts.size != 5) continue
        val id = parts[0].toLongOrNull() ?: continue
        val size = parts[1].toLongOrNull() ?: continue
        val modified = parts[2].toLongOrNull() ?: continue
        val lufs = parts[3].toDoubleOrNull() ?: continue
        val peak = parts[4].toDoubleOrNull() ?: continue
        if (!lufs.isFinite() || !peak.isFinite() || peak < 0.0) continue
        out[id] = AnalysedLoudness(lufs = lufs, peak = peak, sizeBytes = size, modifiedSec = modified)
    }
    return out
}
