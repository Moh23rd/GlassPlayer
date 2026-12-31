package app.phonokeep.player.data

import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * Reads at most [maxBytes] bytes from this stream, or fewer when the stream
 * ends first. Works on every Android version; `InputStream.readNBytes` needs
 * Android 13.
 */
fun InputStream.readAtMost(maxBytes: Int): ByteArray {
    if (maxBytes <= 0) return ByteArray(0)
    val out = ByteArrayOutputStream(minOf(maxBytes, 16 * 1024))
    val buffer = ByteArray(8 * 1024)
    var remaining = maxBytes
    while (remaining > 0) {
        val read = read(buffer, 0, minOf(buffer.size, remaining))
        if (read < 0) break
        out.write(buffer, 0, read)
        remaining -= read
    }
    return out.toByteArray()
}
