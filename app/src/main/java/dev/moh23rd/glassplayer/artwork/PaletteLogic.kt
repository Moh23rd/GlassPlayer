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
    val mask = levels - 1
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
        val index = ((r ushr shift) shl (accuracy.bits * 2)) or ((g ushr shift) shl accuracy.bits) or (b ushr shift)
        val bucket = buckets[index] ?: Bucket().also { buckets[index] = it }
        bucket.count++
        bucket.sumR += r
        bucket.sumG += g
        bucket.sumB += b
    }
    val used = buckets.filterNotNull()
    if (used.isEmpty()) return DEFAULT_ART_PALETTE

    fun rgb(bucket: Bucket): IntArray = intArrayOf(bucket.avgR(), bucket.avgG(), bucket.avgB())

    val dominant = used.maxByOrNull { it.count }!!
    val dominantRgb = rgb(dominant)

    var bestVibrant: Bucket? = null
    var bestVibrantScore = -1.0
    var bestMuted: Bucket? = null
    var bestMutedScore = -1.0
    for (bucket in used) {
        val (r, g, b) = Triple(bucket.avgR(), bucket.avgG(), bucket.avgB())
        val (h, s, v) = hsv(r, g, b)
        @Suppress("UNUSED_VARIABLE") val hue = h
        val weight = bucket.count.toDouble().pow(0.35)
        val vibrantScore = if (s >= 0.25 && v in 0.25..0.95) s * weight else -1.0
        if (vibrantScore > bestVibrantScore) {
            bestVibrantScore = vibrantScore
            bestVibrant = bucket
        }
        val mutedScore = if (s <= 0.45 && v in 0.20..0.92) ((1.0 - s) * 0.7 + (1.0 - abs(v - 0.55)) * 0.3) * weight else -1.0
        if (mutedScore > bestMutedScore) {
            bestMutedScore = mutedScore
            bestMuted = bucket
        }
    }

    val light = used.filter { vOf(it) >= 0.62 }.maxByOrNull { it.count }
    val dark = used.filter { vOf(it) <= 0.42 }.minByOrNull { vOf(it) }

    val vibrantRgb = bestVibrant?.let { rgb(it) } ?: dominantRgb
    val mutedRgb = bestMuted?.let { rgb(it) } ?: blendRgb(dominantRgb, intArrayOf(128, 128, 128), 0.45f)
    val lightRgb = light?.let { rgb(it) } ?: blendRgb(dominantRgb, intArrayOf(255, 255, 255), 0.65f)
    val darkRgb = dark?.let { rgb(it) } ?: blendRgb(dominantRgb, intArrayOf(0, 0, 0), 0.65f)

    return ArtPalette(
        dominant = argb(dominantRgb),
        vibrant = argb(vibrantRgb),
        muted = argb(mutedRgb),
        light = argb(lightRgb),
        dark = argb(darkRgb),
    )
}

private fun vOf(bucket: Bucket): Double = max(bucket.avgR(), max(bucket.avgG(), bucket.avgB())) / 255.0

private fun hsv(r: Int, g: Int, b: Int): Triple<Double, Double, Double> {
    val rf = r / 255.0
    val gf = g / 255.0
    val bf = b / 255.0
    val mx = max(rf, max(gf, bf))
    val mn = min(rf, min(gf, bf))
    val delta = mx - mn
    val hue = when {
        delta == 0.0 -> 0.0
        mx == rf -> 60.0 * (((gf - bf) / delta) % 6.0)
        mx == gf -> 60.0 * (((bf - rf) / delta) + 2.0)
        else -> 60.0 * (((rf - gf) / delta) + 4.0)
    }.let { if (it < 0) it + 360.0 else it }
    val sat = if (mx == 0.0) 0.0 else delta / mx
    return Triple(hue, sat, mx)
}

private fun argb(rgb: IntArray): Int =
    (0xFF shl 24) or (rgb[0].coerceIn(0, 255) shl 16) or (rgb[1].coerceIn(0, 255) shl 8) or rgb[2].coerceIn(0, 255)

private fun blendRgb(a: IntArray, b: IntArray, fraction: Float): IntArray =
    IntArray(3) { index -> (a[index] + (b[index] - a[index]) * fraction).roundToInt().coerceIn(0, 255) }

/** Blends the ARGB colour [from] towards [to] by [fraction] (0 keeps [from], 1 gives [to]). */
fun blendArgb(from: Int, to: Int, fraction: Float): Int {
    val f = fraction.coerceIn(0f, 1f)
    val a = ((from ushr 24) and 0xFF) + ((((to ushr 24) and 0xFF) - ((from ushr 24) and 0xFF)) * f)
    val r = ((from ushr 16) and 0xFF) + ((((to ushr 16) and 0xFF) - ((from ushr 16) and 0xFF)) * f)
    val g = ((from ushr 8) and 0xFF) + ((((to ushr 8) and 0xFF) - ((from ushr 8) and 0xFF)) * f)
    val b = (from and 0xFF) + (((to and 0xFF) - (from and 0xFF)) * f)
    return (a.roundToInt().coerceIn(0, 255) shl 24) or
        (r.roundToInt().coerceIn(0, 255) shl 16) or
        (g.roundToInt().coerceIn(0, 255) shl 8) or
        b.roundToInt().coerceIn(0, 255)
}

/**
 * Three dark colours for a cover-colour background, top to bottom, built from
 * [palette]. They stay dark enough that white text and glass controls read on
 * top, in the light and the dark theme.
 */
fun artGradient(palette: ArtPalette, dark: Boolean): List<Int> {
    val top = blendArgb(palette.dominant, 0xFF000000.toInt(), if (dark) 0.50f else 0.42f)
    val middle = blendArgb(palette.vibrant, 0xFF000000.toInt(), if (dark) 0.62f else 0.55f)
    val bottom = blendArgb(palette.muted, 0xFF000000.toInt(), if (dark) 0.70f else 0.64f)
    return listOf(top, middle, bottom)
}

/** Encodes a palette as five hex ARGB values, for the cache. */
fun encodeArtPalette(palette: ArtPalette): String =
    listOf(palette.dominant, palette.vibrant, palette.muted, palette.light, palette.dark)
        .joinToString(",") { Integer.toHexString(it) }

/** Reads a palette written by [encodeArtPalette], or null when the text is bad. */
fun decodeArtPalette(text: String?): ArtPalette? {
    val parts = text?.split(',')?.map { it.trim() } ?: return null
    if (parts.size != 5) return null
    val values = parts.map { part ->
        part.toLongOrNull(16)?.takeIf { it in 0..0xFFFFFFFFL }?.toInt() ?: return null
    }
    return ArtPalette(values[0], values[1], values[2], values[3], values[4])
}

/** Encodes the palette cache, newest entry first, one entry per line. */
fun encodeArtPaletteCache(entries: List<ArtPaletteEntry>): String =
    entries.joinToString("\n") { entry ->
        val key = entry.key.replace("|", "%7C").replace("\n", "")
        "$key|${entry.modified}|${encodeArtPalette(entry.palette)}"
    }

/** Reads the palette cache written by [encodeArtPaletteCache]. Bad lines are skipped. */
fun decodeArtPaletteCache(text: String?): List<ArtPaletteEntry> {
    if (text.isNullOrBlank()) return emptyList()
    val entries = mutableListOf<ArtPaletteEntry>()
    for (line in text.lineSequence()) {
        val parts = line.split('|')
        if (parts.size != 3) continue
        val key = parts[0].replace("%7C", "|")
        val modified = parts[1].toLongOrNull() ?: continue
        val palette = decodeArtPalette(parts[2]) ?: continue
        if (key.isNotEmpty()) entries += ArtPaletteEntry(key, modified, palette)
    }
    return entries.take(MAX_CACHED_ART_PALETTES)
}

/** The cached palette for [key], or null when it is missing or the file changed since. */
fun findArtPalette(entries: List<ArtPaletteEntry>, key: String, modified: Long): ArtPalette? =
    entries.firstOrNull { it.key == key && it.modified == modified }?.palette

/**
 * Puts [palette] at the front of [entries] for [key], replacing an older entry
 * for the same song, and keeps at most [maxEntries]. The result is newest first.
 */
fun withArtPalette(
    entries: List<ArtPaletteEntry>,
    key: String,
    modified: Long,
    palette: ArtPalette,
    maxEntries: Int = MAX_CACHED_ART_PALETTES,
): List<ArtPaletteEntry> {
    if (key.isEmpty() || maxEntries <= 0) return entries.take(maxEntries.coerceAtLeast(0))
    val rest = entries.filterNot { it.key == key }
    return (listOf(ArtPaletteEntry(key, modified, palette)) + rest).take(maxEntries)
}
