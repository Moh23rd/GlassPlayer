package dev.moh23rd.glassplayer.mixes

import dev.moh23rd.glassplayer.data.Track

/**
 * The rules of the Your Mix collage (Segment 12): the tile shapes, the
 * motion, the spacing, the auto-rotate and how the songs are split into
 * pages. Plain Kotlin, so it is unit tested on the JVM; the collage screen
 * draws the shapes and animates the tiles.
 */

/** The shape of a collage tile. Twelve shapes are offered. */
enum class CollageShape(val label: String) {
    Circle("Circle"),
    RoundedSquare("Rounded square"),
    SoftSquare("Soft square"),
    Squircle("Squircle"),
    Diamond("Diamond"),
    Hexagon("Hexagon"),
    Pill("Pill"),
    Arch("Arch"),
    Leaf("Leaf"),
    Star("Star"),
    Blob("Blob"),
    Flower("Flower"),
}

/**
 * How the collage tiles move. Still holds them in place, Gentle sways them
 * slowly and Lively sways them faster and further.
 */
enum class CollageMotion(val label: String, val periodMs: Int, val scaleAmount: Float, val rotationDegrees: Float) {
    Still("Still", 0, 0f, 0f),
    Gentle("Gentle", 5200, 0.03f, 0.8f),
    Lively("Lively", 2600, 0.07f, 3.5f),
}

/** The gap between collage tiles. */
enum class CollageSpacing(val label: String, val gapDp: Int) {
    Compact("Compact", 4),
    Balanced("Balanced", 10),
    Airy("Airy", 18),
}

/** Songs on one collage page: a 3 x 3 grid. */
const val COLLAGE_PAGE_SIZE = 9

/** How long auto-rotate waits before it turns to the next collage page. */
const val COLLAGE_ROTATE_MS = 6000L

/** The saved Your Mix collage choices. */
data class CollageSettings(
    val shape: CollageShape = CollageShape.RoundedSquare,
    val motion: CollageMotion = CollageMotion.Gentle,
    val spacing: CollageSpacing = CollageSpacing.Balanced,
    val autoRotate: Boolean = true,
)

/** Writes [settings] as text for the app settings, for example "Circle|Gentle|Balanced|true". */
fun encodeCollageSettings(settings: CollageSettings): String =
    "${settings.shape.name}|${settings.motion.name}|${settings.spacing.name}|${settings.autoRotate}"

/** Reads the text written by [encodeCollageSettings]. Missing or unknown parts keep their defaults. */
fun decodeCollageSettings(text: String?): CollageSettings {
    if (text.isNullOrBlank()) return CollageSettings()
    val parts = text.split('|')
    val defaults = CollageSettings()
    return CollageSettings(
        shape = CollageShape.entries.firstOrNull { it.name == parts.getOrNull(0)?.trim() } ?: defaults.shape,
        motion = CollageMotion.entries.firstOrNull { it.name == parts.getOrNull(1)?.trim() } ?: defaults.motion,
        spacing = CollageSpacing.entries.firstOrNull { it.name == parts.getOrNull(2)?.trim() } ?: defaults.spacing,
        autoRotate = parts.getOrNull(3)?.trim()?.toBooleanStrictOrNull() ?: defaults.autoRotate,
    )
}

/** Splits [tracks] into collage pages of [pageSize] songs (9 by default). */
fun collagePages(tracks: List<Track>, pageSize: Int = COLLAGE_PAGE_SIZE): List<List<Track>> {
    if (tracks.isEmpty() || pageSize <= 0) return emptyList()
    return tracks.chunked(pageSize)
}

/** How many collage pages [trackCount] songs fill. */
fun collagePageCount(trackCount: Int, pageSize: Int = COLLAGE_PAGE_SIZE): Int {
    if (trackCount <= 0 || pageSize <= 0) return 0
    return (trackCount + pageSize - 1) / pageSize
}

/** The page auto-rotate turns to from [current] over [pageCount] pages; it wraps back to the first page. */
fun nextCollagePage(current: Int, pageCount: Int): Int {
    if (pageCount <= 1) return 0
    return ((current.coerceAtLeast(0) % pageCount) + 1) % pageCount
}

/** The page that holds the song at [trackIndex] of the mix. */
fun collagePageOfTrack(trackIndex: Int, pageSize: Int = COLLAGE_PAGE_SIZE): Int {
    if (trackIndex < 0 || pageSize <= 0) return 0
    return trackIndex / pageSize
}
