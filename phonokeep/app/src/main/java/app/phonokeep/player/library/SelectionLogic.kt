package app.phonokeep.player.library

import app.phonokeep.player.data.Track

// --- Multi-select: picking many songs for one batch action -------------------

/**
 * Picks or unpicks [id] in the picked-song set. A new pick goes to the end, so
 * batch actions keep the order the user tapped the songs in.
 */
fun toggleSelected(ids: Set<Long>, id: Long): Set<Long> =
    if (id in ids) ids - id else ids + id

/** True when every song of [visibleIds] is picked. An empty list is never "all selected". */
fun allSelected(ids: Set<Long>, visibleIds: Collection<Long>): Boolean =
    visibleIds.isNotEmpty() && visibleIds.all { it in ids }

/** The picked songs in pick order, with only the songs still in [tracks]. */
fun selectedTracks(tracks: List<Track>, ids: Set<Long>): List<Track> {
    val byId = tracks.associateBy { it.id }
    return ids.mapNotNull { byId[it] }
}

/** True when a batch like turns the songs on: at least one picked song is not liked yet. */
fun batchLikeValue(tracks: List<Track>, likedIds: Set<Long>): Boolean =
    tracks.any { it.id !in likedIds }

/**
 * The folders a batch "Hide folder" action hides: the folder of every picked
 * song, without repeats. Songs stored at the storage root have no folder and
 * are left out.
 */
fun foldersToHide(tracks: List<Track>): Set<String> =
    tracks.map { folderPathOf(it.folder) }.filter { it.isNotEmpty() }.toSet()

/**
 * Rows of the Hidden folders sheet: one row per folder that holds songs, plus
 * any saved hidden folder that holds none now, sorted by folder path. Each row
 * is the folder path and its song count (0 for a saved folder with no songs).
 * A folder hidden by the batch action keeps its song count too.
 */
fun hiddenFolderRows(tracks: List<Track>, excluded: Set<String>): List<Pair<String, Int>> {
    val counts = tracks
        .map { folderPathOf(it.folder) }
        .filter { it.isNotEmpty() }
        .groupingBy { it }
        .eachCount()
    val saved = excluded.associateWith { 0 }
    return (saved + counts).toList().sortedBy { it.first.lowercase() }
}
