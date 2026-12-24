package dev.moh23rd.glassplayer.artwork

import java.io.File

/**
 * Deletes the oldest files in [dir] until their total size is at most
 * [limitBytes]. [keep] (a file name) is never deleted, so a file just written
 * stays even when it is the oldest. Returns how many files were deleted.
 * Plain java.io, so it runs on the JVM and is unit tested.
 */
fun pruneCacheFiles(dir: File, limitBytes: Long, keep: String? = null): Int {
    if (!dir.isDirectory) return 0
    val files = dir.listFiles()?.filter { it.isFile && it.name != keep }?.sortedBy { it.lastModified() } ?: return 0
    var total = files.sumOf { it.length() } + (keep?.let { name -> File(dir, name).takeIf { it.isFile }?.length() } ?: 0L)
    var deleted = 0
    for (file in files) {
        if (total <= limitBytes) break
        val size = file.length()
        if (file.delete()) {
            total -= size
            deleted++
        }
    }
    return deleted
}
