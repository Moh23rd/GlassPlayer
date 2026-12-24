package dev.moh23rd.glassplayer.artwork

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * How much work palette extraction does. Standard groups pixels into 4 bits
 * per channel, High into 5 bits, and samples more pixels. Both run on the
 * JVM, so they are plain Kotlin and unit tested.
 */
enum class PaletteAccuracy(val bits: Int, val maxSamples: Int, val label: String) {
    Standard(4, 4096, "Standard"),
    High(5, 16384, "High"),
}

/** Five colours pulled from cover art, as ARGB ints. */
data class ArtPalette(
    val dominant: Int,
    val vibrant: Int,
    val muted: Int,
    val light: Int,
    val dark: Int,
) {
    /** The colour that seeds the theme: the vibrant one, or the dominant one. */
    val seed: Int get() = vibrant
}

/** The fallback palette, used when a cover has no usable pixels: the app's blue. */
val DEFAULT_ART_PALETTE = ArtPalette(
    dominant = 0xFF3F6FD8.toInt(),
    vibrant = 0xFF3F6FD8.toInt(),
    muted = 0xFF7C86A8.toInt(),
    light = 0xFFD6E2FF.toInt(),
    dark = 0xFF0E1B3A.toInt(),
)

/** One cached palette: [key] is the song's content URI, [modified] its file change time. */
data class ArtPaletteEntry(val key: String, val modified: Long, val palette: ArtPalette)

/** The most palettes the cache keeps. The oldest entries drop off first. */
const val MAX_CACHED_ART_PALETTES: Int = 200

private class Bucket {
    var count = 0
    var sumR = 0L
    var sumG = 0L
    var sumB = 0L

    fun avgR(): Int = (sumR / count).toInt()
    fun avgG(): Int = (sumG / count).toInt()
    fun avgB(): Int = (sumB / count).toInt()
}

/**
 * Pulls a small palette from ARGB [pixels]. Transparent pixels are ignored.
 * The palette is deterministic: the same pixels always give the same colours.
 * An empty or fully transparent input gives [DEFAULT_ART_PALETTE].
 */
fun extractPalette(pixels: IntArray, accuracy: PaletteAccuracy = PaletteAccuracy.Standard): ArtPalette {
    val levels = 1 shl accuracy.bits
    val shift = 8 - accuracy.bits
    val buckets = arrayOfNulls<Bucket>(levels * levels * levels)
    val step = max(1, ceil(pixels.size.toDouble() / accuracy.maxSamples).toInt())
    var i = 0
    while (i < pixels.size) {
        val c = pixels[i]
        i += step
        if (((c ushr 24) and 0xFF) < 128) continue
        val r = (c ushr 16) and 0xFF
        val g = (c ushr 8) and 0xFF
        val b = c and 0xFF
        val index = ((r ushr shift) shl (accuracy.bits * 2)) or ((g ushr shift) sl accuracy.bits) or (b ushr shift)
    }
}
