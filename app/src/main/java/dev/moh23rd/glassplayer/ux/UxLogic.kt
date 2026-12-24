package dev.moh23rd.glassplayer.ux

import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.mixes.RadioSeed
import java.util.Locale

/**
 * Pure Segment 15 logic: Now Playing and app-wide look, gesture and layout
 * settings, the album carousel, swipe decisions and navigation layout rules.
 * No Android types, so all of it runs in JVM unit tests.
 */

/** The three seek bar looks on Now Playing. */
enum class SeekBarStyle(val label: String) {
    Wavy("Wavy"),
    Waveform("Waveform"),
    Flat("Flat"),
}

/** The four mini-player progress line looks. */
enum class MiniPlayerProgressStyle(val label: String) {
    Line("Line"),
    Wave("Wave"),
    Segmented("Segmented"),
    Dots("Dots"),
}

/** The three play/pause backing shapes. */
enum class PlayPauseShape(val label: String) {
    Circle("Circle"),
    Squircle("Squircle"),
    Pill("Pill"),
}

/** What a tap on a song row does. */
enum class SongTapAction(val label: String, val body: String) {
    PlayNow("Play now", "Play the song and open Now Playing."),
    PlayNext("Play next", "Put the song right after the current one."),
    AddToQueue("Add to queue", "Put the song at the end of the queue."),
    Ask("Ask each time", "Show the three choices on every song tap."),
}

/** The haptic feedback strengths used by gestures. */
enum class HapticKind { Tick, Confirm, Gesture }

/** How the app shows its main sections on this screen size. */
enum class NavLayout(val label: String) {
    Auto("Auto"),
    BottomBar("Bottom bar"),
    NavigationRail("Navigation rail"),
    Sidebar("Sidebar"),
}

/** Interface scale choices from Settings -> Appearance -> Layout. */
enum class InterfaceScale(val label: String, val scale: Float) {
    Small("Small", 0.88f),
    Default("Default", 1.0f),
    Large("Large", 1.12f),
    ExtraLarge("Extra large", 1.24f),
}

/** Corner radius choices for the bottom bar dock, rail and sidebar. */
enum class NavBarCorner(val label: String, val radiusDp: Float) {
    Square("Square", 0f),
    Small("Small", 12f),
    Medium("Medium", 20f),
    Large("Large", 28f),
}

/** The actions on the Now Playing button rows that can be reordered and hidden. */
enum class NowPlayingAction(val label: String) {
    Shuffle("Shuffle"),
    Repeat("Repeat"),
    Lyrics("Lyrics"),
    Bookmarks("Bookmarks"),
    SleepTimer("Sleep timer"),
    Speed("Playback speed"),
    ABRepeat("A-B repeat"),
    Equalizer("Equaliser"),
    Output("Audio output"),
}

/** Every Now Playing action in its default order. */
val DEFAULT_NOW_PLAYING_ACTIONS: List<NowPlayingAction> = NowPlayingAction.entries.toList()

/** All Segment 15 preferences in one value, stored as one text value. */
data class UxSettings(
    val seekBarStyle: SeekBarStyle = SeekBarStyle.Wavy,
    val miniPlayerProgress: MiniPlayerProgressStyle = MiniPlayerProgressStyle.Line,
    val playPauseShape: PlayPauseShape = PlayPauseShape.Pill,
    val playPauseSpin: Boolean = false,
    val albumCarousel: Boolean = true,
    val actionOrder: List<NowPlayingAction> = DEFAULT_NOW_PLAYING_ACTIONS,
    val hiddenActions: Set<NowPlayingAction> = emptySet(),
    val haptics: Boolean = true,
    val songTapAction: SongTapAction = SongTapAction.PlayNow,
    val swipeRowToQueue: Boolean = true,
    val swipeRowToPlayNext: Boolean = true,
    val swipeMiniPlayer: Boolean = true,
    val tapBackgroundToClose: Boolean = true,
    val doubleTapSeek: Boolean = true,
    val navLayout: NavLayout = NavLayout.Auto,
    val compactMode: Boolean = false,
    val interfaceScale: InterfaceScale = InterfaceScale.Default,
    val navBarCorner: NavBarCorner = NavBarCorner.Large,
    val smoothCorners: Boolean = true,
    val showScrollbar: Boolean = false,
    val systemFont: Boolean = true,
)

/**
 * Returns [order] without duplicates and with every missing action added at
 * the end, so a saved order from an older version always covers all actions.
 */
fun sanitizeActionOrder(order: List<NowPlayingAction>): List<NowPlayingAction> {
    val seen = LinkedHashSet<NowPlayingAction>()
    order.forEach { seen += it }
    DEFAULT_NOW_PLAYING_ACTIONS.forEach { seen += it }
    return seen.toList()
}

/** The actions shown on Now Playing, in the user's order, without hidden ones. */
fun shownNowPlayingActions(settings: UxSettings): List<NowPlayingAction> =
    sanitizeActionOrder(settings.actionOrder).filter { it !in settings.hiddenActions }

/** Fixes an order list so it is safe to use and save. */
fun sanitizeUxSettings(settings: UxSettings): UxSettings = settings.copy(
    actionOrder = sanitizeActionOrder(settings.actionOrder.sanitizeList()),
    hiddenActions = settings.hiddenActions.filter { it in NowPlayingAction.entries }.toSet(),
    playPauseSpin = settings.playPauseSpin,
)

private fun List<NowPlayingAction>.sanitizeList(): List<NowPlayingAction> = this

/**
 * Moves [action] one place up (towards the start) or down in the saved order.
 * Does nothing when [action] is missing or already at the edge.
 */
fun moveNowPlayingAction(
    order: List<NowPlayingAction>,
    action: NowPlayingAction,
    up: Boolean,
): List<NowPlayingAction> {
    val clean = sanitizeActionOrder(order).toMutableList()
    val index = clean.indexOf(action)
    if (index < 0) return clean
    val target = if (up) index - 1 else index + 1
    if (target !in clean.indices) return clean
    val item = clean.removeAt(index)
    clean.add(target, item)
    return clean
}

/** One album page in the Now Playing album carousel. */
data class CarouselAlbum(
    val key: String,
    val title: String,
    val artist: String,
    val tracks: List<Track>,
    val cover: Track,
)

private fun carouselAlbumTitle(track: Track): String = track.album.trim().ifEmpty { "Unknown album" }

private fun carouselAlbumKey(track: Track): String = carouselAlbumTitle(track).lowercase(Locale.ROOT)

/**
 * Builds the album carousel pages from the library. Albums are grouped by
 * name ignoring case and sorted by title. When [current] is not in [tracks]
 * (for example a queue song from another folder) its album is added too.
 */
fun albumCarouselAlbums(tracks: List<Track>, current: Track?): List<CarouselAlbum> {
    val source = if (current != null && tracks.none { it.id == current.id }) tracks + current else tracks
    if (source.isEmpty()) return emptyList()
    val groups = LinkedHashMap<String, MutableList<Track>>()
    source.forEach { track ->
        groups.getOrPut(carouselAlbumKey(track)) { mutableListOf() } += track
    }
    return groups.map { (key, list) ->
        val first = list.first()
        CarouselAlbum(
            key = key,
            title = carouselAlbumTitle(first),
            artist = first.artist.trim().ifEmpty { "Unknown artist" },
            tracks = list,
            cover = list.firstOrNull { it.id == current?.id } ?: first,
        )
    }.sortedWith(
        compareBy<CarouselAlbum> { it.title.lowercase(Locale.ROOT).removePrefix("the ") }
            .thenBy { it.artist.lowercase(Locale.ROOT) },
    )
}

/** The carousel page that shows the album of [track], or 0 when there is none. */
fun carouselPageFor(albums: List<CarouselAlbum>, track: Track?): Int {
    if (albums.isEmpty() || track == null) return 0
    val key = carouselAlbumKey(track)
    return albums.indexOfFirst { it.key == key }.coerceAtLeast(0)
}

/** True when the carousel page [album] is not the album of [track]. */
fun isOtherAlbumPage(album: CarouselAlbum?, track: Track): Boolean =
    album != null && album.key != carouselAlbumKey(track)

/** Which way a horizontal swipe on the mini-player goes. */
enum class SkipDirection { None, Next, Previous }

/** Left swipe goes to the next song, right swipe goes to the previous one. */
fun swipeSkipDirection(totalDx: Float, thresholdPx: Float): SkipDirection {
    val threshold = thresholdPx.coerceAtLeast(1f)
    return when {
        totalDx < -threshold -> SkipDirection.Next
        totalDx > threshold -> SkipDirection.Previous
        else -> SkipDirection.None
    }
}

/** What a horizontal swipe on a song row does. */
enum class RowSwipeAction { None, AddToQueue, PlayNext }

/** Left swipe adds to the queue, right swipe plays next. */
fun rowSwipeAction(
    totalDx: Float,
    thresholdPx: Float,
    allowAddToQueue: Boolean,
    allowPlayNext: Boolean,
): RowSwipeAction {
    val threshold = thresholdPx.coerceAtLeast(1f)
    return when {
        totalDx < -threshold && allowAddToQueue -> RowSwipeAction.AddToQueue
        totalDx > threshold && allowPlayNext -> RowSwipeAction.PlayNext
        else -> RowSwipeAction.None
    }
}

/** Chooses the navigation layout that fits the screen width. */
fun resolveNavLayout(mode: NavLayout, widthDp: Float): NavLayout = when (mode) {
    NavLayout.Auto -> when {
        widthDp >= 840f -> NavLayout.Sidebar
        widthDp >= 600f -> NavLayout.NavigationRail
        else -> NavLayout.BottomBar
    }
    NavLayout.Sidebar -> if (widthDp >= 600f) NavLayout.Sidebar else NavLayout.BottomBar
    NavLayout.NavigationRail, NavLayout.BottomBar -> mode
}

/** Wide tablets and unfolded foldables show Now Playing beside the current page. */
fun isSplitLayout(widthDp: Float): Boolean = widthDp >= 840f

/** Sidebar width in dp for a given screen width. */
fun sidebarWidthDp(widthDp: Float): Float = (widthDp * 0.32f).coerceIn(220f, 300f)

/** Extra radius added when smooth, rounded corners are on. */
fun smoothCornerDp(baseDp: Float, smooth: Boolean): Float = if (smooth) baseDp * 1.25f else baseDp

/** How much of segment [index] of [count] is filled for [progress] in 0..1. */
fun segmentedFill(progress: Float, index: Int, count: Int): Float {
    if (count <= 0 || index !in 0 until count) return 0f
    val scaled = progress.coerceIn(0f, 1f) * count
    return (scaled - index).coerceIn(0f, 1f)
}

/** The source chip text: radio seed when radio plays, the library otherwise. */
fun sourceChipLabel(seed: RadioSeed?): String = when (seed) {
    null -> "Library"
    is RadioSeed.Song -> seed.label
    is RadioSeed.Artist -> seed.label
    is RadioSeed.Genre -> seed.label
}

/** The output chip text from the current audio output state. */
fun outputChipLabel(activeName: String?, ready: Boolean): String = when {
    !activeName.isNullOrBlank() -> activeName
    ready -> "Phone speaker"
    else -> "Audio output"
}

/** Joins the Short and Long output names into the label on the output chip. */
fun outputChipLabel(shortName: String?, longName: String?, ready: Boolean): String = when {
    !shortName.isNullOrBlank() -> shortName
    !longName.isNullOrBlank() -> longName
    ready -> "Phone speaker"
    else -> "Audio output"
}

private const val SETTINGS_SEPARATOR = ';'
private const val VALUE_SEPARATOR = '='
private const val LIST_SEPARATOR = ','

/** Encodes [settings] as one text value for SharedPreferences. */
fun encodeUxSettings(settings: UxSettings): String {
    val clean = sanitizeUxSettings(settings)
    val values = listOf(
        "seek" to clean.seekBarStyle.name,
        "mini" to clean.miniPlayerProgress.name,
        "shape" to clean.playPauseShape.name,
        "spin" to boolFlag(clean.playPauseSpin),
        "carousel" to boolFlag(clean.albumCarousel),
        "actions" to clean.actionOrder.joinToString(LIST_SEPARATOR.toString()) { it.name },
        "hidden" to clean.hiddenActions.joinToString(LIST_SEPARATOR.toString()) { it.name },
        "haptics" to boolFlag(clean.haptics),
        "tap" to clean.songTapAction.name,
        "rowQueue" to boolFlag(clean.swipeRowToQueue),
        "rowNext" to boolFlag(clean.swipeRowToPlayNext),
        "miniSwipe" to boolFlag(clean.swipeMiniPlayer),
        "bgClose" to boolFlag(clean.tapBackgroundToClose),
        "dblTap" to boolFlag(clean.doubleTapSeek),
        "nav" to clean.navLayout.name,
        "compact" to boolFlag(clean.compactMode),
        "scale" to clean.interfaceScale.name,
        "corner" to clean.navBarCorner.name,
        "smooth" to boolFlag(clean.smoothCorners),
        "scroll" to boolFlag(clean.showScrollbar),
        "font" to boolFlag(clean.systemFont),
    )
    return values.joinToString(SETTINGS_SEPARATOR.toString()) { "${it.first}$VALUE_SEPARATOR${it.second}" }
}

/** Decodes text from [encodeUxSettings]; unknown or broken values fall back to defaults. */
fun decodeUxSettings(text: String?): UxSettings {
    val defaults = UxSettings()
    if (text.isNullOrBlank()) return defaults
    val map = HashMap<String, String>()
    text.split(SETTINGS_SEPARATOR).forEach { part ->
        val at = part.indexOf(VALUE_SEPARATOR)
        if (at > 0) map[part.substring(0, at)] = part.substring(at + 1)
    }
    fun flag(key: String, fallback: Boolean): Boolean = when (map[key]) {
        "1" -> true
        "0" -> false
        else -> fallback
    }
    fun <T : Enum<T>> enumValue(key: String, values: Array<T>, fallback: T): T =
        values.firstOrNull { it.name == map[key] } ?: fallback
    val order = map["actions"]
        ?.split(LIST_SEPARATOR)
        ?.mapNotNull { name -> NowPlayingAction.entries.firstOrNull { it.name == name } }
        ?.takeIf { it.isNotEmpty() }
        ?: defaults.actionOrder
    val hidden = map["hidden"]
        ?.split(LIST_SEPARATOR)
        ?.mapNotNull { name -> NowPlayingAction.entries.firstOrNull { it.name == name } }
        ?.toSet()
        ?: defaults.hiddenActions
    return sanitizeUxSettings(
        UxSettings(
            seekBarStyle = enumValue("seek", SeekBarStyle.entries.toTypedArray(), defaults.seekBarStyle),
            miniPlayerProgress = enumValue("mini", MiniPlayerProgressStyle.entries.toTypedArray(), defaults.miniPlayerProgress),
            playPauseShape = enumValue("shape", PlayPauseShape.entries.toTypedArray(), defaults.playPauseShape),
            playPauseSpin = flag("spin", defaults.playPauseSpin),
            albumCarousel = flag("carousel", defaults.albumCarousel),
            actionOrder = order,
            hiddenActions = hidden,
            haptics = flag("haptics", defaults.haptics),
            songTapAction = enumValue("tap", SongTapAction.entries.toTypedArray(), defaults.songTapAction),
            swipeRowToQueue = flag("rowQueue", defaults.swipeRowToQueue),
            swipeRowToPlayNext = flag("rowNext", defaults.swipeRowToPlayNext),
            swipeMiniPlayer = flag("miniSwipe", defaults.swipeMiniPlayer),
            tapBackgroundToClose = flag("bgClose", defaults.tapBackgroundToClose),
            doubleTapSeek = flag("dblTap", defaults.doubleTapSeek),
            navLayout = enumValue("nav", NavLayout.entries.toTypedArray(), defaults.navLayout),
            compactMode = flag("compact", defaults.compactMode),
            interfaceScale = enumValue("scale", InterfaceScale.entries.toTypedArray(), defaults.interfaceScale),
            navBarCorner = enumValue("corner", NavBarCorner.entries.toTypedArray(), defaults.navBarCorner),
            smoothCorners = flag("smooth", defaults.smoothCorners),
            showScrollbar = flag("scroll", defaults.showScrollbar),
            systemFont = flag("font", defaults.systemFont),
        ),
    )
}

private fun boolFlag(value: Boolean): String = if (value) "1" else "0"
