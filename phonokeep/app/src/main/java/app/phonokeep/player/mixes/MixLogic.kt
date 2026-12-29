package app.phonokeep.player.mixes

import app.phonokeep.player.data.Track
import app.phonokeep.player.stats.ListeningStats
import app.phonokeep.player.stats.TrackStat
import app.phonokeep.player.stats.playsLabel
import app.phonokeep.player.stats.smartMix
import app.phonokeep.player.stats.spreadByArtist
import java.net.URLDecoder
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.random.Random

/**
 * The rules behind Segment 12's mixes and radio. Everything here is plain
 * Kotlin, so it is unit tested on the JVM; the player, the screens and the
 * settings use it.
 *
 * - Exclusions: songs and albums left out of Daily Mix and Your Mix.
 * - Daily Mix: up to [DAILY_MIX_SIZE] songs built from likes and listening
 *   history, filled up with the rest of the library. The order is seeded by
 *   the day, so it stays the same all day and is refreshed the next day.
 * - Your Mix: up to [YOUR_MIX_SIZE] songs built the same way for the 3 x 3
 *   collage, with the same exclusions, but not tied to a day.
 * - Keep playing: adds a batch of similar songs when two or fewer songs are
 *   left after the current one.
 * - Radio: an endless local stream from a song, an artist or a genre: the
 *   queue starts with a batch of fitting songs and gets a new batch whenever
 *   it runs low, avoiding recent repeats.
 * - Why this song?: the plain reasons a song was picked.
 */

/** The most songs a Daily Mix holds. */
const val DAILY_MIX_SIZE = 40

/** The most songs Your Mix holds (four 3 x 3 collage pages). */
const val YOUR_MIX_SIZE = 36

/** The hour of the day (local time) at which the personal mixes pick their songs again. */
const val MIX_ROTATION_HOUR = 5

/**
 * The start of the mix rotation in force at [nowMillis]: the latest [MIX_ROTATION_HOUR]
 * o'clock local time that is not after [nowMillis]. Every personal mix (Daily Mix, Your
 * Mix, the habit mixes and the recommendations) keeps its songs from one rotation start to
 * the next, so it only changes once a day and the algorithm has time to learn. [zone]
 * defaults to the phone's time zone.
 */
fun mixRotationStart(nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
    val local = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDateTime()
    var start = local.toLocalDate().atTime(MIX_ROTATION_HOUR, 0)
    if (local.isBefore(start)) start = start.minusDays(1)
    return start.atZone(zone).toInstant().toEpochMilli()
}

/** A play in the last 14 days adds to a mix score. */
const val MIX_RECENT_SEC = 14L * 24L * 3600L

/** Keep playing tops the queue up when this many songs or fewer are left after the current one. */
const val KEEP_PLAYING_TRIGGER = 2

/** How many songs Keep playing adds at a time. */
const val KEEP_PLAYING_BATCH = 10

/** How many songs a radio queue starts with. */
const val RADIO_START_SIZE = 30

/** How many songs a radio batch adds when the queue runs low. */
const val RADIO_BATCH_SIZE = 15

/** Radio adds a new batch when this many songs or fewer are left after the current one. */
const val RADIO_TRIGGER = 3

/** Radio does not put a song back while it is among the last songs queued. */
const val RADIO_RECENT_WINDOW = 24

/** The fixed seed Your Mix uses so its collage stays the same between visits. */
private const val YOUR_MIX_SEED = 0x596F7572

/** Songs and albums left out of Daily Mix and Your Mix. Album names are stored trimmed in lower case. */
data class MixExclusions(
    val trackIds: Set<Long> = emptySet(),
    val albums: Set<String> = emptySet(),
) {
    val isEmpty: Boolean get() = trackIds.isEmpty() && albums.isEmpty()
}

/** The album key used by [MixExclusions]: trimmed and in lower case, or "" when the song has no album. */
fun mixAlbumKey(album: String): String = album.trim().lowercase(Locale.ROOT)

/** True when [track] is excluded by its own id or by its album. */
fun isExcluded(track: Track, exclusions: MixExclusions): Boolean {
    if (track.id in exclusions.trackIds) return true
    val album = mixAlbumKey(track.album)
    return album.isNotEmpty() && album in exclusions.albums
}

/** Writes [exclusions] as text for the app settings: "T|<id>" lines and "A|<album>" lines. */
fun encodeMixExclusions(exclusions: MixExclusions): String {
    val lines = ArrayList<String>()
    exclusions.trackIds.sorted().forEach { lines += "T|$it" }
    exclusions.albums
        .map { mixAlbumKey(it) }
        .filter { it.isNotEmpty() }
        .distinct()
        .sorted()
        .forEach { lines += "A|" + URLEncoder.encode(it, Charsets.UTF_8.name()) }
    return lines.joinToString("\n")
}

/** Reads the text written by [encodeMixExclusions]. Bad lines are skipped. */
fun decodeMixExclusions(text: String?): MixExclusions {
    if (text.isNullOrBlank()) return MixExclusions()
    val tracks = LinkedHashSet<Long>()
    val albums = LinkedHashSet<String>()
    text.lineSequence().forEach { line ->
        val parts = line.split('|', limit = 2)
        if (parts.size != 2) return@forEach
        when (parts[0].trim()) {
            "T" -> parts[1].trim().toLongOrNull()?.let { tracks += it }
            "A" -> runCatching { URLDecoder.decode(parts[1].trim(), Charsets.UTF_8.name()) }
                .getOrNull()
                ?.let { mixAlbumKey(it) }
                ?.takeIf { it.isNotEmpty() }
                ?.let { albums += it }
        }
    }
    return MixExclusions(trackIds = tracks, albums = albums)
}

/** The library songs that are not excluded, one per song id. */
fun availableForMixes(tracks: List<Track>, exclusions: MixExclusions): List<Track> =
    tracks.distinctBy { it.id }.filter { !isExcluded(it, exclusions) }

/**
 * The mix score of one song: 5 when liked, 3 per play, 2 per completion, 3
 * more when played in the last 14 days and minus 1 per skip. A never-played
 * song that is not liked scores 0.
 */
fun mixScore(stat: TrackStat?, liked: Boolean, nowSec: Long): Int {
    var score = if (liked) 5 else 0
    if (stat != null) {
        score += stat.plays * 3 + stat.completions * 2
        score -= stat.skips
        if (stat.lastPlayedAtSec > 0L && nowSec - stat.lastPlayedAtSec in 0..MIX_RECENT_SEC) score += 3
    }
    return score
}

/**
 * Builds a mix of up to [limit] songs from [tracks]: first the songs with a
 * positive [habitScore] (likes, listening history and the taste learned from
 * them, best first), then the rest of the library in an order drawn from
 * [random] so the mix changes when the seed changes. The result is then mixed
 * with the same [random] and spread so two songs by one artist sit next to
 * each other as little as possible.
 */
fun buildMix(
    tracks: List<Track>,
    stats: ListeningStats,
    likedIds: Set<Long>,
    exclusions: MixExclusions,
    nowSec: Long,
    random: Random,
    limit: Int,
): List<Track> {
    if (limit <= 0) return emptyList()
    val pool = availableForMixes(tracks, exclusions)
    if (pool.isEmpty()) return emptyList()
    val profile = tasteProfile(tracks, stats, likedIds, nowSec)
    val scored = pool.map { track ->
        track to habitScore(track, stats.tracks[track.id], track.id in likedIds, profile, nowSec)
    }
    val core = scored
        .filter { it.second > 0.0 }
        .sortedWith(
            compareByDescending<Pair<Track, Double>> { it.second }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.first.title }
                .thenBy { it.first.id },
        )
        .map { it.first }
    val fill = scored.filter { it.second <= 0.0 }.map { it.first }.shuffled(random)
    val chosen = ArrayList<Track>(minOf(limit, pool.size))
    for (track in core) {
        if (chosen.size >= limit) break
        chosen += track
    }
    for (track in fill) {
        if (chosen.size >= limit) break
        chosen += track
    }
    return spreadByArtist(chosen.shuffled(random))
}

/**
 * The Daily Mix for [day]: likes and listening history first, then the rest
 * of the library, up to [limit] songs. Excluded songs and albums stay out.
 * The same day, library, stats and likes always give the same mix; the next
 * day gives a fresh order and fresh picks from the rest of the library.
 */
fun dailyMix(
    tracks: List<Track>,
    stats: ListeningStats,
    likedIds: Set<Long>,
    exclusions: MixExclusions = MixExclusions(),
    day: LocalDate = LocalDate.now(),
    nowSec: Long = System.currentTimeMillis() / 1000L,
    limit: Int = DAILY_MIX_SIZE,
): List<Track> = buildMix(
    tracks = tracks,
    stats = stats,
    likedIds = likedIds,
    exclusions = exclusions,
    nowSec = nowSec,
    random = Random(day.toEpochDay()),
    limit = limit,
)

/**
 * Your Mix: likes and listening history first, then the rest of the library,
 * up to [limit] songs, with the same exclusions as the Daily Mix. Its order
 * does not depend on the day, so the collage keeps its songs between visits.
 */
fun yourMix(
    tracks: List<Track>,
    stats: ListeningStats,
    likedIds: Set<Long>,
    exclusions: MixExclusions = MixExclusions(),
    nowSec: Long = System.currentTimeMillis() / 1000L,
    limit: Int = YOUR_MIX_SIZE,
): List<Track> = buildMix(
    tracks = tracks,
    stats = stats,
    likedIds = likedIds,
    exclusions = exclusions,
    nowSec = nowSec,
    random = Random(YOUR_MIX_SEED),
    limit = limit,
)

// --- Similar songs, Keep playing and radio ------------------------------------

internal fun artistKey(name: String): String = name.trim().lowercase(Locale.ROOT)

internal fun genreKey(name: String): String = name.trim().lowercase(Locale.ROOT)

/**
 * How much [candidate] fits a seed with [seedArtist], [seedGenre] and
 * [seedAlbum]: same artist 3, same genre 2, same album 2, liked 1 and one
 * point per play up to 3.
 */
fun similarityScore(
    candidate: Track,
    seedArtist: String,
    seedGenre: String,
    seedAlbum: String,
    stat: TrackStat?,
    liked: Boolean,
): Int {
    var score = 0
    val artist = artistKey(candidate.artist)
    if (artist.isNotEmpty() && artist == seedArtist) score += 3
    val genre = genreKey(candidate.genre)
    if (genre.isNotEmpty() && genre == seedGenre) score += 2
    val album = mixAlbumKey(candidate.album)
    if (album.isNotEmpty() && album == seedAlbum) score += 2
    if (liked) score += 1
    if (stat != null) score += minOf(stat.plays, 3)
    return score
}

/** Songs similar to [seed], best first, without the seed itself and without excluded songs. */
fun similarTracks(
    seed: Track,
    tracks: List<Track>,
    stats: ListeningStats,
    likedIds: Set<Long> = emptySet(),
    exclusions: MixExclusions = MixExclusions(),
    limit: Int = 20,
    taste: TasteProfile? = null,
): List<Track> {
    if (limit <= 0) return emptyList()
    val seedArtist = artistKey(seed.artist)
    val seedGenre = genreKey(seed.genre)
    val seedAlbum = mixAlbumKey(seed.album)
    return availableForMixes(tracks, exclusions)
        .filter { it.id != seed.id }
        .map { candidate ->
            candidate to similarityScore(
                candidate = candidate,
                seedArtist = seedArtist,
                seedGenre = seedGenre,
                seedAlbum = seedAlbum,
                stat = stats.tracks[candidate.id],
                liked = candidate.id in likedIds,
            ) + affinityBonus(candidate, taste)
        }
        .sortedWith(
            compareByDescending<Pair<Track, Int>> { it.second }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.first.title }
                .thenBy { it.first.id },
        )
        .take(limit)
        .map { it.first }
}

/**
 * The songs Keep playing adds to [queue]. It does nothing while more than
 * [KEEP_PLAYING_TRIGGER] songs are left after [currentIndex]. When the queue
 * is near its end it picks up to [limit] library songs that are not already
 * queued and not excluded, scored by how well they fit the current song and
 * the two before it (same artist, genre and album, likes and plays), best
 * first and spread by artist so one artist does not repeat back to back.
 */
fun keepPlayingAdditions(
    queue: List<Track>,
    currentIndex: Int,
    library: List<Track>,
    stats: ListeningStats,
    likedIds: Set<Long> = emptySet(),
    exclusions: MixExclusions = MixExclusions(),
    limit: Int = KEEP_PLAYING_BATCH,
    taste: TasteProfile? = null,
): List<Track> {
    if (limit <= 0 || queue.isEmpty() || currentIndex !in queue.indices) return emptyList()
    val remaining = queue.size - 1 - currentIndex
    if (remaining > KEEP_PLAYING_TRIGGER) return emptyList()
    val queuedIds = queue.map { it.id }.toSet()
    val seeds = queue.subList(maxOf(0, currentIndex - 2), currentIndex + 1)
    val pool = library.distinctBy { it.id }
        .filter { it.id !in queuedIds && !isExcluded(it, exclusions) }
    if (pool.isEmpty()) return emptyList()
    val seedData = seeds.map { seed ->
        Triple(artistKey(seed.artist), genreKey(seed.genre), mixAlbumKey(seed.album))
    }
    val scored = pool.map { candidate ->
        val stat = stats.tracks[candidate.id]
        val liked = candidate.id in likedIds
        var score = 0
        for ((artist, genre, album) in seedData) {
            score += similarityScore(candidate, artist, genre, album, stat, liked)
        }
        score += affinityBonus(candidate, taste)
        candidate to score
    }
    val top = scored
        .sortedWith(
            compareByDescending<Pair<Track, Int>> { it.second }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.first.title }
                .thenBy { it.first.id },
        )
        .take(limit)
        .map { it.first }
    return spreadByArtist(top)
}

/** What started radio: a song, an artist or a genre. */
sealed interface RadioSeed {
    /** The name shown in the Why this song panel and the UI. */
    val label: String

    data class Song(val track: Track) : RadioSeed {
        override val label: String get() = "Radio from ${track.title.ifBlank { "this song" }}"
    }

    data class Artist(val artist: String) : RadioSeed {
        override val label: String get() = "${artist.trim().ifEmpty { "Artist" }} radio"
    }

    data class Genre(val genre: String) : RadioSeed {
        override val label: String get() = "${genre.trim().ifEmpty { "Genre" }} radio"
    }
}

/**
 * The radio pool for [seed], best first. Never includes the seed song itself.
 * Radio ignores mix exclusions. A song radio scores songs by
 * [similarityScore] to the seed song; an artist radio puts that artist's
 * songs first and then the most played and liked songs; a genre radio puts
 * that genre's songs first and then the most played and liked songs.
 */
fun radioRankedPool(
    seed: RadioSeed,
    tracks: List<Track>,
    stats: ListeningStats,
    likedIds: Set<Long> = emptySet(),
    taste: TasteProfile? = null,
): List<Track> {
    val seedTrackId = (seed as? RadioSeed.Song)?.track?.id
    val pool = tracks.distinctBy { it.id }.filter { it.id != seedTrackId }
    return pool.map { candidate ->
        val stat = stats.tracks[candidate.id]
        val liked = candidate.id in likedIds
        var score = when (seed) {
            is RadioSeed.Song -> similarityScore(
                candidate = candidate,
                seedArtist = artistKey(seed.track.artist),
                seedGenre = genreKey(seed.track.genre),
                seedAlbum = mixAlbumKey(seed.track.album),
                stat = stat,
                liked = liked,
            )

            is RadioSeed.Artist -> {
                val same = artistKey(seed.artist).isNotEmpty() && artistKey(candidate.artist) == artistKey(seed.artist)
                (if (same) 5 else 0) + minOf(stat?.plays ?: 0, 3) + (if (liked) 1 else 0)
            }

            is RadioSeed.Genre -> {
                val same = genreKey(seed.genre).isNotEmpty() && genreKey(candidate.genre) == genreKey(seed.genre)
                (if (same) 5 else 0) + minOf(stat?.plays ?: 0, 3) + (if (liked) 1 else 0)
            }
        }
        score += affinityBonus(candidate, taste)
        candidate to score
    }
        .sortedWith(
            compareByDescending<Pair<Track, Int>> { it.second }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.first.title }
                .thenBy { it.first.id },
        )
        .map { it.first }
}

/**
 * The first queue of a radio: the seed song (for a song radio) followed by up
 * to [limit] songs from the radio pool, drawn with [random] and spread by
 * artist. For an artist or genre radio the pool's best songs come first.
 */
fun radioQueue(
    seed: RadioSeed,
    tracks: List<Track>,
    stats: ListeningStats,
    likedIds: Set<Long> = emptySet(),
    random: Random = Random.Default,
    limit: Int = RADIO_START_SIZE,
    taste: TasteProfile? = null,
): List<Track> {
    if (limit <= 0) return emptyList()
    val ranked = radioRankedPool(seed, tracks, stats, likedIds, taste)
    val first = (seed as? RadioSeed.Song)?.track
    val restCount = if (first != null) (limit - 1).coerceAtLeast(0) else limit
    val rest = when (seed) {
        is RadioSeed.Song -> spreadByArtist(ranked.take(restCount).shuffled(random))
        is RadioSeed.Artist -> {
            // Keep the artist's own songs first, then spread the rest.
            val picked = ranked.take(restCount)
            val own = picked.filter { artistKey(it.artist) == artistKey(seed.artist) && artistKey(seed.artist).isNotEmpty() }
            val others = picked.filterNot { it in own }
            spreadByArtist(own.shuffled(random)) + spreadByArtist(others.shuffled(random))
        }
        is RadioSeed.Genre -> {
            val picked = ranked.take(restCount)
            val own = picked.filter { genreKey(it.genre) == genreKey(seed.genre) && genreKey(seed.genre).isNotEmpty() }
            val others = picked.filterNot { it in own }
            spreadByArtist(own.shuffled(random)) + spreadByArtist(others.shuffled(random))
        }
    }
    return if (first != null) listOf(first) + rest else rest
}

/**
 * The next radio batch of up to [limit] songs. It leaves out the songs in
 * [recentIds] (the last [RADIO_RECENT_WINDOW] are checked) so nothing repeats
 * soon; when the pool runs short it fills up with older pool songs other than
 * the very last song played. Songs are drawn with [random] and spread by
 * artist. Returns an empty list when the pool has nothing to add (for
 * example a library with only the seed song).
 */
fun nextRadioBatch(
    seed: RadioSeed,
    recentIds: List<Long>,
    tracks: List<Track>,
    stats: ListeningStats,
    likedIds: Set<Long> = emptySet(),
    random: Random = Random.Default,
    limit: Int = RADIO_BATCH_SIZE,
    upcomingIds: List<Long> = emptyList(),
    taste: TasteProfile? = null,
): List<Track> {
    if (limit <= 0) return emptyList()
    val ranked = radioRankedPool(seed, tracks, stats, likedIds, taste)
    if (ranked.isEmpty()) return emptyList()
    val recent = recentIds.takeLast(RADIO_RECENT_WINDOW).toSet()
    val last = recentIds.lastOrNull()
    val upcoming = upcomingIds.toSet()
    val fresh = ranked.filter { it.id !in recent && it.id !in upcoming }
    val chosen = ArrayList<Track>()
    fresh.shuffled(random).forEach { if (chosen.size < limit) chosen += it }
    if (chosen.size < limit) {
        val chosenIds = chosen.map { it.id }.toSet()
        // When the pool runs short, songs may come back after a while. The seed
        // song can come back too, so even a two-song library keeps playing.
        // Songs still waiting in the queue are never added a second time.
        val seedTrack = (seed as? RadioSeed.Song)?.track
        val filler = (ranked + listOfNotNull(seedTrack)).filter {
            it.id !in chosenIds && it.id != last && it.id !in upcoming
        }
        filler.shuffled(random).forEach { if (chosen.size < limit) chosen += it }
    }
    return spreadByArtist(chosen)
}

// --- Why this song? -----------------------------------------------------------

/** The kind of a reason in the Why this song panel; picks the icon. */
enum class WhyKind { Radio, Liked, Mix, Plays, History, Artist, Genre, Album, Library }

/** One plain reason a song was picked. */
data class WhyReason(val kind: WhyKind, val text: String)

/**
 * The reasons [track] is in the queue or was picked, in a fixed order: radio,
 * liked, the mixes it is in (or that it is excluded from them), plays,
 * recent listening, the artist, the genre and the album. The list always has
 * at least one reason: a song with no history gets "A song from your library".
 */
fun whyThisSong(
    track: Track,
    tracks: List<Track>,
    stats: ListeningStats,
    likedIds: Set<Long> = emptySet(),
    exclusions: MixExclusions = MixExclusions(),
    nowSec: Long = System.currentTimeMillis() / 1000L,
    radioLabel: String? = null,
    limit: Int = 8,
): List<WhyReason> {
    if (limit <= 0) return emptyList()
    val reasons = ArrayList<WhyReason>()
    val stat = stats.tracks[track.id]
    val artist = artistKey(track.artist)
    val genre = genreKey(track.genre)
    val album = mixAlbumKey(track.album)
    val played = tracks.distinctBy { it.id }.filter { it.id != track.id && (stats.tracks[it.id]?.plays ?: 0) > 0 }

    if (!radioLabel.isNullOrBlank()) {
        reasons += WhyReason(WhyKind.Radio, "Playing on $radioLabel")
    }
    if (track.id in likedIds) {
        reasons += WhyReason(WhyKind.Liked, "You liked this song")
    }
    if (isExcluded(track, exclusions)) {
        reasons += WhyReason(WhyKind.Mix, "Excluded from Daily Mix and Your Mix")
    } else if (dailyMix(tracks, stats, likedIds, exclusions, nowSec = nowSec).any { it.id == track.id }) {
        reasons += WhyReason(WhyKind.Mix, "In your Daily Mix for today")
    } else if (smartMix(tracks, stats, likedIds, nowSec).any { it.id == track.id }) {
        reasons += WhyReason(WhyKind.Mix, "In your Smart Mix")
    } else if (yourMix(tracks, stats, likedIds, exclusions, nowSec = nowSec).any { it.id == track.id }) {
        reasons += WhyReason(WhyKind.Mix, "In your collage mix")
    }
    if (stat != null && stat.plays > 0) {
        val text = buildString {
            append(playsLabel(stat.plays))
            if (stat.completions > 0) append(" · finished ${stat.completions} time${if (stat.completions == 1) "" else "s"}")
        }
        reasons += WhyReason(WhyKind.Plays, text)
    }
    if (stat != null && stat.lastPlayedAtSec > 0L && nowSec - stat.lastPlayedAtSec in 0..MIX_RECENT_SEC) {
        reasons += WhyReason(WhyKind.History, "You played it in the last 14 days")
    }
    val sameArtist = played
        .filter { artist.isNotEmpty() && artistKey(it.artist) == artist }
        .maxByOrNull { stats.tracks[it.id]?.lastPlayedAtSec ?: 0L }
    if (sameArtist != null) {
        reasons += WhyReason(WhyKind.Artist, "Same artist as ${sameArtist.title}")
    } else if (artist.isNotEmpty() && stat != null && stat.plays > 0) {
        reasons += WhyReason(WhyKind.Artist, "One of your top artists: ${track.artist.trim()}")
    }
    val sameGenre = played
        .filter { genre.isNotEmpty() && genreKey(it.genre) == genre }
        .maxByOrNull { stats.tracks[it.id]?.lastPlayedAtSec ?: 0L }
    if (sameGenre != null) {
        reasons += WhyReason(WhyKind.Genre, "Same genre as ${sameGenre.title}: ${track.genre.trim()}")
    }
    val sameAlbum = played
        .filter { album.isNotEmpty() && mixAlbumKey(it.album) == album }
        .maxByOrNull { stats.tracks[it.id]?.lastPlayedAtSec ?: 0L }
    if (sameAlbum != null) {
        reasons += WhyReason(WhyKind.Album, "From ${track.album.trim()}, which you played")
    }
    // A song with no personal signal (not liked, played, similar to a played
    // song, and so on) still gets a plain answer.
    if (reasons.none { it.kind != WhyKind.Mix && it.kind != WhyKind.Library }) {
        reasons += WhyReason(WhyKind.Library, "A song from your library")
    }
    return reasons.take(limit)
}
