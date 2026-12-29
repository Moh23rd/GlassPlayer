package app.phonokeep.player.player

import app.phonokeep.player.data.Track
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * The last queue saved for later: what was queued, which song was playing and
 * where, and the shuffle, repeat and circular queue choices. It is stored as
 * plain text in the settings and restored when the system media resume card, a
 * headset Play button or a Quick Settings tile asks for playback after the
 * service has gone away.
 */
data class QueueSnapshot(
    val items: List<Track>,
    val currentIndex: Int,
    val positionMs: Long,
    val shuffled: Boolean = false,
    val originalOrder: List<Track>? = null,
    val repeatMode: RepeatMode = RepeatMode.Off,
    val circularQueue: Boolean = false,
) {
    val current: Track? get() = items.getOrNull(currentIndex)
}

private const val SNAPSHOT_VERSION = "GPQ2"
private const val OLD_SNAPSHOT_VERSION = "GPQ1"
private const val HEADER_FIELDS = 7
private const val TRACK_FIELDS = 19
private const val OLD_TRACK_FIELDS = 15
private const val SEP = "\t"
private const val LINE = "\n"

/** The snapshot for [queue] at [positionMs], or null when the queue is empty. */
fun snapshotFromQueue(
    queue: QueueState,
    positionMs: Long,
    repeatMode: RepeatMode,
    circularQueue: Boolean,
): QueueSnapshot? {
    if (queue.isEmpty || queue.currentIndex !in queue.items.indices) return null
    return QueueSnapshot(
        items = queue.items,
        currentIndex = queue.currentIndex,
        positionMs = positionMs.coerceAtLeast(0L),
        shuffled = queue.shuffled,
        originalOrder = if (queue.shuffled) queue.originalOrder else null,
        repeatMode = repeatMode,
        circularQueue = circularQueue,
    )
}

/** The queue a saved snapshot describes, ready to load into the player. */
fun queueFromSnapshot(snapshot: QueueSnapshot): QueueState {
    if (snapshot.items.isEmpty()) return QueueState()
    return QueueState(
        items = snapshot.items,
        currentIndex = snapshot.currentIndex.coerceIn(0, snapshot.items.lastIndex),
        shuffled = snapshot.shuffled,
        originalOrder = if (snapshot.shuffled) snapshot.originalOrder else null,
    )
}

/** What [reconcileQueue] did to a restored queue. */
data class ReconciledQueue(
    val queue: QueueState,
    /** True when a song left the queue or took a new library copy. */
    val changed: Boolean,
    /** True when the saved current song is gone, so the new current song starts at 0 ms. */
    val currentDropped: Boolean,
)

/**
 * Brings a restored [queue] in line with the [library] that MediaStore has now.
 *
 * A saved song whose file is still there keeps its place and takes the library
 * copy: a file deleted and copied back gets a new MediaStore id and URI, and
 * the old saved URI would fail to play. The file is found by MediaStore id, by
 * URI, or, when the file was indexed again under a new id, by its folder and
 * file name. A saved song that is no longer in the library leaves the queue.
 * When the current song leaves, the next song that is still there becomes the
 * current song from its start; the last song before it takes over when none is
 * after it. When no song is left, the queue is empty.
 * [QueueState.originalOrder] follows the same rules.
 */
fun reconcileQueue(queue: QueueState, library: List<Track>): ReconciledQueue {
    if (queue.items.isEmpty() || library.isEmpty()) {
        return ReconciledQueue(queue, changed = false, currentDropped = false)
    }
    val finder = LibraryFinder(library)
    val items = ArrayList<Track>(queue.items.size)
    // Where each saved song went in the new queue, or -1 when it is gone.
    val newIndexForOld = IntArray(queue.items.size) { -1 }
    queue.items.forEachIndexed { index, saved ->
        val live = finder.find(saved) ?: return@forEachIndexed
        newIndexForOld[index] = items.size
        items += live
    }
    if (items.isEmpty()) {
        return ReconciledQueue(QueueState(), changed = true, currentDropped = true)
    }
    val oldCurrent = queue.currentIndex.coerceIn(0, queue.items.lastIndex)
    var newCurrent = newIndexForOld[oldCurrent]
    val currentDropped = newCurrent < 0
    if (currentDropped) {
        newCurrent = (oldCurrent until queue.items.size).firstNotNullOfOrNull { old ->
            newIndexForOld[old].takeIf { it >= 0 }
        } ?: (oldCurrent - 1 downTo 0).firstNotNullOfOrNull { old ->
            newIndexForOld[old].takeIf { it >= 0 }
        } ?: 0
    }
    val original = if (queue.shuffled) {
        queue.originalOrder?.mapNotNull(finder::find)?.ifEmpty { null }
    } else {
        null
    }
    val reconciled = QueueState(
        items = items,
        currentIndex = newCurrent,
        shuffled = queue.shuffled,
        originalOrder = original,
    )
    return ReconciledQueue(reconciled, changed = reconciled != queue, currentDropped = currentDropped)
}

/**
 * The library copies of [tracks] that still exist, in the same order. A song
 * whose file is gone is left out. An empty [library] changes nothing.
 */
fun reconcileTracksWithLibrary(tracks: List<Track>, library: List<Track>): List<Track> {
    if (tracks.isEmpty() || library.isEmpty()) return tracks
    val finder = LibraryFinder(library)
    return tracks.mapNotNull(finder::find)
}

/** A saved queue after the library check, ready to be loaded into the player. */
data class CheckedSnapshot(
    val queue: QueueState,
    /** Where playback starts in the current song, in ms. 0 when the saved current song is gone. */
    val positionMs: Long,
)

/**
 * The saved last queue checked against the [library] before a tile, Bluetooth
 * or the system starts it. It follows the same rules as the queue the app
 * restores: a saved song whose file is gone leaves the queue, and a saved song
 * whose file came back under a new MediaStore id takes the library copy, so the
 * player never tries to load a missing song. When the saved current song is
 * gone, the next song that is still there (else the one before) takes over from
 * 0 ms. Otherwise playback starts at the saved position, moved to 0 when it is
 * at or past the end of the song. An empty [library] (no permission, or the
 * load failed) keeps the saved queue and position as they are. [shuffled] is
 * true when the shuffle saved with the queue applies now (Persistent shuffle
 * on); the original order follows the library then. The queue is empty when no
 * saved song is left.
 */
fun checkSnapshotWithLibrary(
    snapshot: QueueSnapshot,
    library: List<Track>,
    shuffled: Boolean,
): CheckedSnapshot {
    val saved = queueFromSnapshot(snapshot)
    if (saved.isEmpty) return CheckedSnapshot(saved, 0L)
    val state = if (shuffled) {
        saved.copy(shuffled = true, originalOrder = saved.originalOrder ?: saved.items)
    } else {
        saved.copy(shuffled = false, originalOrder = null)
    }
    val reconciled = if (library.isEmpty()) {
        ReconciledQueue(state, changed = false, currentDropped = false)
    } else {
        reconcileQueue(state, library)
    }
    val queue = reconciled.queue
    val current = queue.current ?: return CheckedSnapshot(queue, 0L)
    val savedPosition = snapshot.positionMs.coerceAtLeast(0L)
    val position = when {
        reconciled.currentDropped -> 0L
        current.durationMs > 0L && savedPosition >= current.durationMs -> 0L
        else -> savedPosition
    }
    return CheckedSnapshot(queue, position)
}

/** Finds the library copy of a saved track: same id, same URI, or same file. */
private class LibraryFinder(library: List<Track>) {
    private val byId = library.associateBy { it.id }
    private val byUri = library.associateBy { it.uri }
    private val byFile = library
        .filter { it.folder.isNotBlank() && it.displayName.isNotBlank() }
        .groupBy { fileKey(it.folder, it.displayName) }

    fun find(saved: Track): Track? {
        byId[saved.id]?.let { return it }
        byUri[saved.uri]?.let { return it }
        if (saved.folder.isBlank() || saved.displayName.isBlank()) return null
        val sameFile = byFile[fileKey(saved.folder, saved.displayName)].orEmpty()
        if (sameFile.size == 1) return sameFile[0]
        // The same name can be indexed twice (two copies of one file): take the closest match.
        return sameFile.firstOrNull { it.title == saved.title && it.artist == saved.artist && it.durationMs == saved.durationMs }
            ?: sameFile.firstOrNull { it.title == saved.title && it.durationMs == saved.durationMs }
    }

    private fun fileKey(folder: String, displayName: String): String = "${folder.trimEnd('/')}/$displayName"
}

/**
 * Writes [snapshot] as text. An empty queue gives an empty string. Track lines
 * keep every field the player uses (URI, names, duration, tempo and ReplayGain
 * tags, file size and change time, plus genre, folder, track number and the
 * file name, so the audio badge knows the format after a restore). Snapshots in
 * the older GPQ1 layout are still read. The original order is kept as track ids
 * and rebuilt from the items.
 */
fun encodeQueueSnapshot(snapshot: QueueSnapshot): String {
    if (snapshot.items.isEmpty()) return ""
    val index = snapshot.currentIndex.coerceIn(0, snapshot.items.lastIndex)
    val position = snapshot.positionMs.coerceAtLeast(0L)
    val originalIds = snapshot.originalOrder?.map { it.id }?.joinToString(",").orEmpty()
    val header = listOf(
        SNAPSHOT_VERSION,
        index.toString(),
        position.toString(),
        if (snapshot.shuffled) "1" else "0",
        snapshot.repeatMode.name,
        if (snapshot.circularQueue) "1" else "0",
        originalIds,
    ).joinToString(SEP)
    val lines = ArrayList<String>(snapshot.items.size + 1)
    lines += header
    snapshot.items.forEach { track -> lines += encodeTrack(track) }
    return lines.joinToString(LINE)
}

/** Reads the text written by [encodeQueueSnapshot]. Returns null for missing or bad text. */
fun decodeQueueSnapshot(text: String?): QueueSnapshot? {
    if (text.isNullOrBlank()) return null
    val lines = text.split(LINE).filter { it.isNotEmpty() }
    if (lines.isEmpty()) return null
    val header = lines[0].split(SEP)
    if (header.size < HEADER_FIELDS || (header[0] != SNAPSHOT_VERSION && header[0] != OLD_SNAPSHOT_VERSION)) return null
    val index = header[1].toIntOrNull() ?: return null
    val position = header[2].toLongOrNull() ?: return null
    val shuffled = header[3] == "1"
    val repeat = RepeatMode.entries.firstOrNull { it.name == header[4] } ?: return null
    val circular = header[5] == "1"
    val originalIds = header[6].split(',').mapNotNull { piece -> piece.trim().toLongOrNull() }
    val items = lines.drop(1).mapNotNull { line -> decodeTrack(line) }
    if (items.isEmpty()) return null
    val byId = items.associateBy { it.id }
    val original = if (shuffled && originalIds.isNotEmpty()) {
        originalIds.mapNotNull { id -> byId[id] }
    } else {
        null
    }
    return QueueSnapshot(
        items = items,
        currentIndex = index.coerceIn(0, items.lastIndex),
        positionMs = position.coerceAtLeast(0L),
        shuffled = shuffled,
        originalOrder = original,
        repeatMode = repeat,
        circularQueue = circular,
    )
}

private fun encodeTrack(track: Track): String = listOf(
    "T",
    track.id.toString(),
    track.uri,
    track.title,
    track.artist,
    track.album,
    track.durationMs.toString(),
    track.dateAddedSec.toString(),
    track.bpm.toString(),
    track.sizeBytes.toString(),
    track.fileModifiedSec.toString(),
    track.rgTrackGainDb?.toString().orEmpty(),
    track.rgAlbumGainDb?.toString().orEmpty(),
    track.rgTrackPeak?.toString().orEmpty(),
    track.rgAlbumPeak?.toString().orEmpty(),
    track.genre,
    track.folder,
    track.trackNumber.toString(),
    track.displayName,
).joinToString(SEP) { field -> encodeField(field) }

private fun decodeTrack(line: String): Track? {
    val fields = line.split(SEP)
    if (fields.size != TRACK_FIELDS && fields.size != OLD_TRACK_FIELDS) return null
    val values = fields.map { field -> decodeField(field) }
    if (values[0] != "T") return null
    val id = values[1].toLongOrNull() ?: return null
    val uri = values[2].takeIf { it.isNotBlank() } ?: return null
    return Track(
        id = id,
        uri = uri,
        title = values[3].takeIf { it.isNotBlank() } ?: "Unknown title",
        artist = values[4].takeIf { it.isNotBlank() } ?: "Unknown artist",
        album = values[5],
        durationMs = values[6].toLongOrNull() ?: 0L,
        dateAddedSec = values[7].toLongOrNull() ?: 0L,
        bpm = values[8].toDoubleOrNull() ?: 0.0,
        sizeBytes = values[9].toLongOrNull() ?: 0L,
        fileModifiedSec = values[10].toLongOrNull() ?: 0L,
        rgTrackGainDb = values[11].takeIf { it.isNotEmpty() }?.toDoubleOrNull(),
        rgAlbumGainDb = values[12].takeIf { it.isNotEmpty() }?.toDoubleOrNull(),
        rgTrackPeak = values[13].takeIf { it.isNotEmpty() }?.toDoubleOrNull(),
        rgAlbumPeak = values[14].takeIf { it.isNotEmpty() }?.toDoubleOrNull(),
        // Added in GPQ2; older snapshots stop at the ReplayGain fields.
        genre = values.getOrNull(15).orEmpty(),
        folder = values.getOrNull(16).orEmpty(),
        trackNumber = values.getOrNull(17)?.toIntOrNull() ?: 0,
        displayName = values.getOrNull(18).orEmpty(),
    )
}

private fun encodeField(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

private fun decodeField(value: String): String =
    runCatching { URLDecoder.decode(value, Charsets.UTF_8.name()) }.getOrDefault(value)
