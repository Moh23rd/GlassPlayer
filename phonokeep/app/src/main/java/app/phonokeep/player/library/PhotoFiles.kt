package app.phonokeep.player.library

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

/**
 * Writes the picture at [uri] into [target] as a centre-cropped square JPEG,
 * with its longest side at most [maxSide] pixels. Photos show in a circle or a
 * square frame, so the centre square is enough. Returns true when it was saved.
 */
internal fun writeSquarePhoto(resolver: ContentResolver, uri: Uri, target: File, maxSide: Int): Boolean {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return false
    val side = minOf(decoded.width, decoded.height)
    if (side <= 0) {
        decoded.recycle()
        return false
    }
    val square = Bitmap.createBitmap(decoded, (decoded.width - side) / 2, (decoded.height - side) / 2, side, side)
    val saved = runCatching {
        FileOutputStream(target).use { out -> square.compress(Bitmap.CompressFormat.JPEG, 90, out) }
    }.getOrDefault(false)
    if (square !== decoded) square.recycle()
    decoded.recycle()
    if (!saved) target.delete()
    return saved
}
