package app.phonokeep.player.mixes

import app.phonokeep.player.data.Track
import app.phonokeep.player.stats.ListenEvent
import app.phonokeep.player.stats.ListenOutcome
import app.phonokeep.player.stats.ListeningStats
import app.phonokeep.player.stats.TrackStat
import app.phonokeep.player.stats.spreadByArtist
import kotlin.math.pow
import kotlin.random.Random

/**
 * The listening-habit engine behind the personal mixes, the Home
 * "Recommended for You" row, the personal stations and the radio.
 *
 * Everything here is plain Kotlin and unit tested on the JVM. The rules:
 *
 * - [tasteProfile] learns from the listening history and likes. Every listen
 *   adds to or takes from a song's affinity: a full listen counts most, a
 *   partial play a little less, a skip takes a little away. Older listens
 *   lose weight with a 14-day half-life, so the profile follows what the
 *   listener plays now, not only what they played months ago. Likes add a
 *   fixed bonus. The profile also sums the positive affinities by artist,
 *   genre and album, so songs that were never played still get a score when
 *   they come from an artist or genre the listener loves.
 * - [habitScore] ranks a song for Daily Mix and Your Mix from that profile.
 * - [forYouTracks] picks the Home recommendations, each with the plain
 *   reason it was picked: on repeat lately, back in rotation, one you love,
 *   or a fresh pick from an artist you like.
 * - [onRepeatTracks], [backInRotationTracks], [lovedTracks],
 *   [freshPickTracks] and [recommendedMix] feed the other mixes.
 * - [forgottenFavourites] picks the Home "Forgotten Favourites" shelf: old
 *   favourites that have not been played for a long time, shown now and then.
 * - [tasteStation] shuffles the library with weights from the profile, so
 *   loved songs come up more often while every song can still play.
 * - [affinityBonus] adds the profile's small bonus to similar songs, Keep
 *   playing and radio.
 */

/** A listen's weight is halved every 14 days. */
const val HABIT_HALF_LIFE_DAYS = 14.0

/** Repeats are counted inside the last 14 days. */
const val ON_REPEAT_WINDOW_SEC = 14L * 24L * 3600L

/** Plays in the repeat window from which a song is "on repeat". */
const val ON_REPEAT_MIN_PLAYS = 3

/** A song not played for this many days can be "back in rotation" again. */
const val FORGOTTEN_DAYS = 21

/** A song not played for this many days is "back in rotation" when it has weaker signals. */
const val BACK_SOON_DAYS = 7

/** The number of songs in the Home "Recommended for You" row. */
const val FOR_YOU_SIZE = 12

/** The most songs the "Recommended for You" mix holds. */
const val RECOMMENDED_MIX_SIZE = 30

/** The most songs the smaller habit mixes hold. */
const val HABIT_MIX_SIZE = 30

private const val LIKE_AFFINITY = 1.5
private const val DAY_SEC = 86_400L

/** How the listener feels about one song, learned from the history and likes. */
data class TrackTaste(
    val trackId: Long,
    /** Decayed weight of the song in your taste: above 0 when you like it, below 0 when you keep skipping it. */
    val affinity: Double,
    /** Plays (skips left out) inside the last [ON_REPEAT_WINDOW_SEC]. */
    val recentPlays: Int,
    /** Full listens inside the last [ON_REPEAT_WINDOW_SEC]. */
    val recentCompletions: Int,
    /** Whole days since the last play, or null when the song was never played. */
    val daysSincePlay: Int?,
    val liked: Boolean,
)

/**
 * The learned listener profile: the taste of each song and the share of the
 * listener's positive taste that goes to each artist, genre and album. The
 * maps for artists, genres and albums use the same trimmed lower-case keys as
 * [mixAlbumKey] and hold values from 0 to 1, where 1 is the favourite.
 */
data class TasteProfile(
    val tracks: Map<Long, TrackTaste> = emptyMap(),
    val artists: Map<String, Double> = emptyMap(),
    val genres: Map<String, Double> = emptyMap(),
    val albums: Map<String, Double> = emptyMap(),
) {
    fun tasteOf(trackId: Long): TrackTaste? = tracks[trackId]

    fun artistAffinity(name: String): Double = artists[artistKey(name)] ?: 0.0

    fun genreAffinity(name: String): Double = genres[genreKey(name)] ?: 0.0

    fun albumAffinity(name: String): Double = albums[mixAlbumKey(name)] ?: 0.0

    /** True when nothing was played or liked yet. */
    val isEmpty: Boolean
        get() = tracks.isEmpty() && artists.isEmpty() && genres.isEmpty() && albums.isEmpty()
}

/**
 * Learns the [TasteProfile] of a listener from [tracks], the listening
 * [stats] and the [likedIds] at time [nowSec].
 */
fun tasteProfile(
    tracks: List<Track>,
    stats: ListeningStats,
    likedIds: Set<Long> = emptySet(),
    nowSec: Long = System.currentTimeMillis() / 1000L,
): TasteProfile {
    val byId = tracks.distinctBy { it.id }.associateBy { it.id }
    val eventsById = HashMap<Long, MutableList<ListenEvent>>()
    for (event in stats.events) eventsById.getOrPut(event.trackId) { ArrayList() }.add(event)
    val ids = LinkedHashSet<Long>()
    ids += stats.tracks.keys
    ids += likedIds
    ids += stats.events.map { it.trackId }
    if (ids.isEmpty()) return TasteProfile()

    val taste = LinkedHashMap<Long, TrackTaste>(ids.size)
    val artistSums = HashMap<String, Double>()
    val genreSums = HashMap<String, Double>()
    val albumSums = HashMap<String, Double>()
    for (id in ids) {
        val stat = stats.tracks[id]
        val events = eventsById[id].orEmpty()
        var affinity = 0.0
        var recentPlays = 0
        var recentCompletions = 0
        var eventPlays = 0
        var eventCompletions = 0
        var eventSkips = 0
        for (event in events) {
            val ageSec = (nowSec - event.atSec).coerceAtLeast(0L)
            val decay = 0.5.pow(ageSec / DAY_SEC.toDouble() / HABIT_HALF_LIFE_DAYS)
            affinity += when (event.outcome) {
                ListenOutcome.Completed -> 1.0
                ListenOutcome.Played -> 0.6
                ListenOutcome.Skipped -> -0.5
            } * decay
            when (event.outcome) {
                ListenOutcome.Completed -> { eventCompletions++; eventPlays++ }
                ListenOutcome.Played -> eventPlays++
                ListenOutcome.Skipped -> eventSkips++
            }
            if (ageSec < ON_REPEAT_WINDOW_SEC) {
                when (event.outcome) {
                    ListenOutcome.Completed -> { recentPlays++; recentCompletions++ }
                    ListenOutcome.Played -> recentPlays++
                    ListenOutcome.Skipped -> Unit
                }
            }
        }
        // Older listens that fell out of the event history still count a little.
        val oldPlays = ((stat?.plays ?: 0) - eventPlays).coerceAtLeast(0)
        val oldCompletions = ((stat?.completions ?: 0) - eventCompletions).coerceAtLeast(0)
        val oldSkips = ((stat?.skips ?: 0) - eventSkips).coerceAtLeast(0)
        affinity += oldPlays * 0.05 + oldCompletions * 0.05 - oldSkips * 0.02
        val liked = id in likedIds
        if (liked) affinity += LIKE_AFFINITY
        val lastPlayed = stat?.lastPlayedAtSec ?: 0L
        val days = if (lastPlayed > 0L) ((nowSec - lastPlayed).coerceAtLeast(0L) / DAY_SEC).toInt() else null
        taste[id] = TrackTaste(
            trackId = id,
            affinity = affinity,
            recentPlays = recentPlays,
            recentCompletions = recentCompletions,
            daysSincePlay = days,
            liked = liked,
        )
        val meta = byId[id]
        if (meta != null && affinity > 0.0) {
            val artist = artistKey(meta.artist)
            if (artist.isNotEmpty()) artistSums[artist] = (artistSums[artist] ?: 0.0) + affinity
            val genre = genreKey(meta.genre)
            if (genre.isNotEmpty()) genreSums[genre] = (genreSums[genre] ?: 0.0) + affinity
            val album = mixAlbumKey(meta.album)
            if (album.isNotEmpty()) albumSums[album] = (albumSums[album] ?: 0.0) + affinity
        }
    }
    return TasteProfile(
        tracks = taste,
        artists = normalizeShares(artistSums),
        genres = normalizeShares(genreSums),
        albums = normalizeShares(albumSums),
    )
}

/** Scales the sums so the favourite sits at 1.0 and the rest keep their share. */
private fun normalizeShares(sums: Map<String, Double>): Map<String, Double> {
    val max = sums.values.maxOrNull() ?: 0.0
    if (max <= 0.0) return emptyMap()
    return sums.mapValues { (_, value) -> (value / max).coerceIn(0.0, 1.0) }
}

/**
 * The habit score of a song for Daily Mix and Your Mix: the plain [mixScore]
 * (likes, plays, completions, skips, recent listening) plus what the taste
 * profile knows:
 * - the song's own decayed affinity and a bonus for the plays in the last
 *   two weeks,
 * - for a played song, up to 4, 2 and 1.5 points for the share of your taste
 *   that goes to its artist, genre and album, and a drop for songs skipped
 *   more often than played,
 * - for a never-played song, a discovery bonus (up to 2.5 for the artist and
 *   1.5 for the genre) when it comes from an artist or genre you love.
 */
fun habitScore(
    track: Track,
    stat: TrackStat?,
    liked: Boolean,
    profile: TasteProfile,
    nowSec: Long,
): Double {
    var score = mixScore(stat, liked, nowSec).toDouble()
    val taste = profile.tasteOf(track.id)
    if (taste != null) {
        score += taste.affinity.coerceIn(-3.0, 6.0)
        if (taste.recentPlays > 0) score += 1.5 * taste.recentPlays.coerceAtMost(5)
    }
    val artist = profile.artistAffinity(track.artist)
    val genre = profile.genreAffinity(track.genre)
    val album = profile.albumAffinity(track.album)
    val played = stat != null && (stat.plays > 0 || stat.completions > 0)
    if (played) {
        score += 4.0 * artist + 2.0 * genre + 1.5 * album
        if (stat != null && stat.skips > 0 && stat.skips * 2 >= stat.plays) score -= 2.0 * stat.skips
    } else if (artist > 0.0 || genre > 0.0) {
        score += 2.5 * artist + 1.5 * genre
    }
    return score
}

/**
 * Extra points a song gets from the taste profile in similar songs, Keep
 * playing and radio: up to 3 for a top artist, 2 for a top genre and 1 for a
 * top album. A null profile adds nothing.
 */
fun affinityBonus(track: Track, profile: TasteProfile?): Int {
    if (profile == null) return 0
    return (3.0 * profile.artistAffinity(track.artist) +
        2.0 * profile.genreAffinity(track.genre) +
        1.0 * profile.albumAffinity(track.album)).toInt()
}

/** Why a song is in the Recommended for You row, with the short label shown on its card. */
enum class ForYouReason(val label: String) {
    OnRepeat("On repeat lately"),
    BackInRotation("Back in your rotation"),
    Loved("One you love"),
    FreshPick("Fresh pick for you"),
}

/** One recommended song and the reason it was picked. */
data class ForYouPick(val track: Track, val reason: ForYouReason, val score: Double)

/** The order the reasons take turns in the Recommended row: welcome-backs first. */
private val FOR_YOU_ORDER = listOf(
    ForYouReason.BackInRotation,
    ForYouReason.OnRepeat,
    ForYouReason.Loved,
    ForYouReason.FreshPick,
)

/** Sorts one reason's picks: best score first, then title and id for a stable order. */
private val PICK_ORDER = compareByDescending<ForYouPick> { it.score }
    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.track.title }
    .thenBy { it.track.id }

/**
 * Sorts every song of [pool] into at most one reason bucket. A song can be
 * on repeat, back in rotation, loved for good or a fresh pick; songs without
 * a signal are left out.
 */
private fun categorize(
    pool: List<Track>,
    stats: ListeningStats,
    profile: TasteProfile,
): Map<ForYouReason, List<ForYouPick>> {
    val buckets = HashMap<ForYouReason, MutableList<ForYouPick>>()
    for (track in pool) {
        val stat = stats.tracks[track.id]
        val taste = profile.tasteOf(track.id)
        val liked = taste?.liked ?: false
        val recentPlays = taste?.recentPlays ?: 0
        val recentCompletions = taste?.recentCompletions ?: 0
        val days = taste?.daysSincePlay
        val affinity = taste?.affinity ?: 0.0
        val artist = profile.artistAffinity(track.artist)
        val genre = profile.genreAffinity(track.genre)
        val plays = stat?.plays ?: 0
        val completions = stat?.completions ?: 0
        val skips = stat?.skips ?: 0
        val pick = when {
            recentPlays >= ON_REPEAT_MIN_PLAYS ->
                ForYouPick(track, ForYouReason.OnRepeat, recentPlays + recentCompletions * 0.5 + affinity.coerceAtLeast(0.0) * 0.5)

            days != null && days >= FORGOTTEN_DAYS && (liked || affinity >= 0.8 || completions >= 2 || plays >= 3) ->
                ForYouPick(track, ForYouReason.BackInRotation, affinity.coerceAtLeast(0.5) * (1.0 + days / 30.0))

            (completions >= 2 || plays >= 4 || (liked && completions >= 1)) && completions * 2 >= skips ->
                ForYouPick(track, ForYouReason.Loved, completions * 1.5 + plays * 0.5 - skips * 0.5 + affinity.coerceAtLeast(0.0) * 0.5)

            plays == 0 && skips == 0 && (artist > 0.0 || genre > 0.0) ->
                ForYouPick(track, ForYouReason.FreshPick, 2.0 * artist + 1.5 * genre)

            else -> null
        }
        if (pick != null) buckets.getOrPut(pick.reason) { ArrayList() }.add(pick)
    }
    return buckets.mapValues { (_, list) -> list.sortedWith(PICK_ORDER) }
}

/**
 * The Home "Recommended for You" picks: up to [limit] songs, each with the
 * reason it was picked. The four reasons take turns (a song back in rotation
 * or on repeat, then one you love, then a fresh pick), best first in each
 * group. Excluded songs and albums stay out. When the history is still thin
 * the row fills up with the songs you have not played the longest, labelled
 * as fresh picks, so the row is never empty while the library has songs.
 */
fun forYouTracks(
    tracks: List<Track>,
    stats: ListeningStats,
    likedIds: Set<Long> = emptySet(),
    exclusions: MixExclusions = MixExclusions(),
    nowSec: Long = System.currentTimeMillis() / 1000L,
    limit: Int = FOR_YOU_SIZE,
): List<ForYouPick> {
    if (limit <= 0) return emptyList()
    val pool = availableForMixes(tracks, exclusions)
    if (pool.isEmpty()) return emptyList()
    val profile = tasteProfile(tracks, stats, likedIds, nowSec)
    val buckets = categorize(pool, stats, profile)
    val queues = FOR_YOU_ORDER.map { reason -> (buckets[reason] ?: emptyList()).toMutableList() }
    val picked = ArrayList<ForYouPick>(minOf(limit, pool.size))
    val used = HashSet<Long>()
    var added = true
    while (picked.size < limit && added) {
        added = false
        for (queue in queues) {
            if (picked.size >= limit) break
            while (queue.isNotEmpty()) {
                val next = queue.removeAt(0)
                if (used.add(next.track.id)) {
                    picked += next
                    added = true
                    break
                }
            }
        }
    }
    if (picked.size < limit) {
        val filler = pool.filter { it.id !in used }
            .sortedWith(
                compareBy<Track> { stats.tracks[it.id]?.lastPlayedAtSec ?: 0L }
                    .thenByDescending { it.dateAddedSec }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
                    .thenBy { it.id },
            )
        for (track in filler) {
            if (picked.size >= limit) break
            picked += ForYouPick(track, ForYouReason.FreshPick, 0.0)
            used += track.id
        }
    }
    return picked
}

/** The "Recommended for You" mix: the Home picks and the songs behind them, up to [limit], spread by artist. */
fun recommendedMix(
    tracks: List<Track>,
    stats: ListeningStats,
    likedIds: Set<Long> = emptySet(),
    exclusions: MixExclusions = MixExclusions(),
    nowSec: Long = System.currentTimeMillis() / 1000L,
    limit: Int = RECOMMENDED_MIX_SIZE,
): List<Track> = spreadByArtist(forYouTracks(tracks, stats, likedIds, exclusions, nowSec, limit).map { it.track })

/** The songs you keep playing again: [ON_REPEAT_MIN_PLAYS] plays or more in the last 14 days, then the rest of your recent repeats. */
fun onRepeatTracks(
    tracks: List<Track>,
    stats: ListeningStats,
    likedIds: Set<Long> = emptySet(),
    exclusions: MixExclusions = MixExclusions(),
    nowSec: Long = System.currentTimeMillis() / 1000L,
    limit: Int = HABIT_MIX_SIZE,
): List<Track> {
    if (limit <= 0) return emptyList()
    val pool = availableForMixes(tracks, exclusions)
    if (pool.isEmpty()) return emptyList()
    val profile = tasteProfile(tracks, stats, likedIds, nowSec)
    val buckets = categorize(pool, stats, profile)
    val picked = (buckets[ForYouReason.OnRepeat] ?: emptyList()).map { it.track }.toMutableList()
    val used = picked.map { it.id }.toMutableSet()
    val warm = pool
        .filter { it.id !in used && (profile.tasteOf(it.id)?.recentPlays ?: 0) >= 2 }
        .sortedWith(
            compareByDescending<Track> { profile.tasteOf(it.id)?.recentPlays ?: 0 }
                .thenByDescending { stats.tracks[it.id]?.lastPlayedAtSec ?: 0L }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
                .thenBy { it.id },
        )
    for (track in warm) {
        if (picked.size >= limit) break
        if (used.add(track.id)) picked += track
    }
    return spreadByArtist(picked.take(limit))
}

/** The songs you loved and have not heard in a while: not played for [FORGOTTEN_DAYS] days, then songs not played for [BACK_SOON_DAYS] days. */
fun backInRotationTracks(
    tracks: List<Track>,
    stats: ListeningStats,
    likedIds: Set<Long> = emptySet(),
    exclusions: MixExclusions = MixExclusions(),
    nowSec: Long = System.currentTimeMillis() / 1000L,
    limit: Int = HABIT_MIX_SIZE,
): List<Track> {
    if (limit <= 0) return emptyList()
    val pool = availableForMixes(tracks, exclusions)
    if (pool.isEmpty()) return emptyList()
    val profile = tasteProfile(tracks, stats, likedIds, nowSec)
    val buckets = categorize(pool, stats, profile)
    val picked = (buckets[ForYouReason.BackInRotation] ?: emptyList()).map { it.track }.toMutableList()
    val used = picked.map { it.id }.toMutableSet()
    val newer = pool
        .filter { track ->
            val taste = profile.tasteOf(track.id)
            track.id !in used && taste != null && (taste.daysSincePlay ?: 0) >= BACK_SOON_DAYS
        }
        .sortedWith(
            compareByDescending<Track> { profile.tasteOf(it.id)?.daysSincePlay ?: 0 }
                .thenByDescending { profile.tasteOf(it.id)?.affinity ?: 0.0 }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
                .thenBy { it.id },
        )
    for (track in newer) {
        if (picked.size >= limit) break
        if (used.add(track.id)) picked += track
    }
    return spreadByArtist(picked.take(limit))
}

/** The songs you love listening to again and again: finished at least twice, or played four times or more, without many skips. */
fun lovedTracks(
    tracks: List<Track>,
    stats: ListeningStats,
    likedIds: Set<Long> = emptySet(),
    exclusions: MixExclusions = MixExclusions(),
    nowSec: Long = System.currentTimeMillis() / 1000L,
    limit: Int = HABIT_MIX_SIZE,
): List<Track> {
    if (limit <= 0) return emptyList()
    val pool = availableForMixes(tracks, exclusions)
    if (pool.isEmpty()) return emptyList()
    val profile = tasteProfile(tracks, stats, likedIds, nowSec)
    val buckets = categorize(pool, stats, profile)
    return spreadByArtist((buckets[ForYouReason.Loved] ?: emptyList()).take(limit).map { it.track })
}

/** Songs from artists and genres you love that you have not played yet; with no history yet, the newest songs of the library. */
fun freshPickTracks(
    tracks: List<Track>,
    stats: ListeningStats,
    likedIds: Set<Long> = emptySet(),
    exclusions: MixExclusions = MixExclusions(),
    nowSec: Long = System.currentTimeMillis() / 1000L,
    limit: Int = HABIT_MIX_SIZE,
): List<Track> {
    if (limit <= 0) return emptyList()
    val pool = availableForMixes(tracks, exclusions)
    if (pool.isEmpty()) return emptyList()
    val profile = tasteProfile(tracks, stats, likedIds, nowSec)
    val buckets = categorize(pool, stats, profile)
    val picked = (buckets[ForYouReason.FreshPick] ?: emptyList()).map { it.track }.toMutableList()
    val used = picked.map { it.id }.toMutableSet()
    val unplayed = pool
        .filter { it.id !in used && (stats.tracks[it.id]?.plays ?: 0) == 0 && (stats.tracks[it.id]?.skips ?: 0) == 0 }
        .sortedWith(
            compareByDescending<Track> { it.dateAddedSec }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
                .thenBy { it.id },
        )
    for (track in unplayed) {
        if (picked.size >= limit) break
        if (used.add(track.id)) picked += track
    }
    return spreadByArtist(picked.take(limit))
}

// --- Forgotten Favourites -------------------------------------------------------

/** Days without a play after which a favourite counts as forgotten. */
const val FORGOTTEN_FAVOURITE_DAYS = 30

/** The most songs Forgotten Favourites looks at before it groups them into cards. */
const val FORGOTTEN_SONG_POOL = 32

/** Forgotten Favourites shows on one day out of every this many days, not every day. */
const val FORGOTTEN_FEATURE_PERIOD_DAYS = 3

/** The fewest cards the Forgotten Favourites shelf needs before it shows up. */
const val FORGOTTEN_MIN_CARDS = 3

/** The most cards the Forgotten Favourites shelf holds. */
const val FORGOTTEN_CARDS_LIMIT = 8

/** Forgotten songs of one album that turn the album into a single album card. */
const val FORGOTTEN_ALBUM_MIN_SONGS = 2

/** The most songs one album card stands for. */
const val FORGOTTEN_ALBUM_MAX_SONGS = 4

/** One card of the Home "Forgotten Favourites" shelf: a song or an album old favourites come from. */
sealed interface ForgottenPick {
    /** Stable key for lists. */
    val key: String

    /** The songs the card stands for, best first. */
    val tracks: List<Track>

    data class Song(val track: Track, val score: Double) : ForgottenPick {
        override val key: String get() = "forgotten-song-${track.id}"
        override val tracks: List<Track> get() = listOf(track)
    }

    data class Album(val title: String, val artist: String, val cover: Track, val songs: List<Track>, val score: Double) : ForgottenPick {
        override val key: String get() = "forgotten-album-${mixAlbumKey(title)}"
        override val tracks: List<Track> get() = songs
    }
}

/**
 * True on the days the Forgotten Favourites shelf is due: one day out of every
 * [FORGOTTEN_FEATURE_PERIOD_DAYS], so it turns up now and then instead of every
 * day. [nowSec] is a Unix time in seconds.
 */
fun showsForgottenFavourites(nowSec: Long): Boolean =
    Math.floorMod(nowSec, FORGOTTEN_FEATURE_PERIOD_DAYS * DAY_SEC) < DAY_SEC

/**
 * The songs the listener used to love and has not played for a long time, best
 * first. A song counts when it has not been played for at least
 * [FORGOTTEN_FAVOURITE_DAYS] days, was a favourite (liked, finished at least
 * twice, or played four times or more), still has a positive affinity and has
 * fewer skips than plays and completions together. Its score is how much it
 * was loved (completions, plays and the like bonus, minus skips) times how
 * long it has been away. Excluded songs and albums stay out; the order is
 * spread by artist.
 */
fun forgottenFavouriteSongs(
    tracks: List<Track>,
    stats: ListeningStats,
    likedIds: Set<Long> = emptySet(),
    exclusions: MixExclusions = MixExclusions(),
    nowSec: Long = System.currentTimeMillis() / 1000L,
    limit: Int = FORGOTTEN_SONG_POOL,
): List<Pair<Track, Double>> {
    if (limit <= 0) return emptyList()
    val pool = availableForMixes(tracks, exclusions)
    if (pool.isEmpty()) return emptyList()
    val profile = tasteProfile(tracks, stats, likedIds, nowSec)
    val scored = ArrayList<Pair<Track, Double>>()
    for (track in pool) {
        val stat = stats.tracks[track.id] ?: continue
        val taste = profile.tasteOf(track.id) ?: continue
        val days = taste.daysSincePlay ?: continue
        if (days < FORGOTTEN_FAVOURITE_DAYS) continue
        if (taste.recentPlays > 0) continue
        val plays = stat.plays.coerceAtLeast(0)
        val completions = stat.completions.coerceAtLeast(0)
        val skips = stat.skips.coerceAtLeast(0)
        val favourite = taste.liked || completions >= 2 || plays >= 4
        if (!favourite) continue
        if (taste.affinity <= 0.0) continue
        if (skips * 2 >= plays + completions) continue
        val loved = completions * 1.0 + plays * 0.4 - skips * 0.5 + (if (taste.liked) LIKE_AFFINITY else 0.0)
        if (loved <= 0.0) continue
        val score = loved * (1.0 + days / 30.0)
        scored += track to score
    }
    if (scored.isEmpty()) return emptyList()
    val scoreById = scored.associate { (track, score) -> track.id to score }
    val ranked = scored
        .sortedWith(
            compareByDescending<Pair<Track, Double>> { it.second }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.first.title }
                .thenBy { it.first.id },
        )
        .map { it.first }
    return spreadByArtist(ranked).take(limit).map { track -> track to scoreById.getValue(track.id) }
}

/**
 * The Home "Forgotten Favourites" shelf, as cards: songs the listener used to
 * love and has not played for a long time. When at least
 * [FORGOTTEN_ALBUM_MIN_SONGS] picks come from the same album they turn into one
 * album card (holding up to [FORGOTTEN_ALBUM_MAX_SONGS] of its songs), placed
 * where its best song sits; the other picks stay song cards. Up to [limit]
 * cards. The shelf is due only on the days of [showsForgottenFavourites], and
 * it stays away when fewer than [FORGOTTEN_MIN_CARDS] cards come together.
 */
fun forgottenFavourites(
    tracks: List<Track>,
    stats: ListeningStats,
    likedIds: Set<Long> = emptySet(),
    exclusions: MixExclusions = MixExclusions(),
    nowSec: Long = System.currentTimeMillis() / 1000L,
    limit: Int = FORGOTTEN_CARDS_LIMIT,
): List<ForgottenPick> {
    if (limit <= 0 || !showsForgottenFavourites(nowSec)) return emptyList()
    val songs = forgottenFavouriteSongs(
        tracks = tracks,
        stats = stats,
        likedIds = likedIds,
        exclusions = exclusions,
        nowSec = nowSec,
        limit = maxOf(FORGOTTEN_SONG_POOL, limit * FORGOTTEN_ALBUM_MAX_SONGS),
    )
    if (songs.isEmpty()) return emptyList()
    // Albums with enough forgotten songs become one card each.
    val groups = songs
        .filter { mixAlbumKey(it.first.album).isNotEmpty() }
        .groupBy { mixAlbumKey(it.first.album) }
    val albumCards = HashMap<String, ForgottenPick.Album>()
    for ((album, list) in groups) {
        if (list.size < FORGOTTEN_ALBUM_MIN_SONGS) continue
        val top = list.first()
        albumCards[album] = ForgottenPick.Album(
            title = top.first.album.trim(),
            artist = top.first.artist.trim(),
            cover = top.first,
            songs = list.take(FORGOTTEN_ALBUM_MAX_SONGS).map { it.first },
            score = top.second,
        )
    }
    val cards = ArrayList<ForgottenPick>()
    val placed = HashSet<String>()
    for ((track, score) in songs) {
        if (cards.size >= limit) break
        val album = mixAlbumKey(track.album)
        val card = albumCards[album]
        if (card != null) {
            if (placed.add(album)) cards += card
        } else {
            cards += ForgottenPick.Song(track, score)
        }
    }
    return if (cards.size >= FORGOTTEN_MIN_CARDS) cards else emptyList()
}

/** The weight of one song in [tasteStation]: loved songs weigh more, skipped songs less, everything stays possible. */
private fun stationWeight(track: Track, profile: TasteProfile): Double {
    val taste = profile.tasteOf(track.id)
    val own = ((taste?.affinity ?: 0.0) / 3.0).coerceIn(-1.0, 1.5)
    var weight = 1.0 +
        2.0 * own +
        1.5 * profile.artistAffinity(track.artist) +
        0.8 * profile.genreAffinity(track.genre) +
        0.5 * profile.albumAffinity(track.album)
    if (taste != null) weight += 0.4 * taste.recentPlays.coerceAtMost(4)
    return weight.coerceAtLeast(0.15)
}

/**
 * A weighted shuffle for the personal stations: every song plays once, but
 * songs and artists the listener loves come up earlier and more often in the
 * first spots, and songs they keep skipping move back. The order is drawn
 * from [random], so each station session is different.
 */
fun tasteStation(
    tracks: List<Track>,
    stats: ListeningStats,
    likedIds: Set<Long> = emptySet(),
    random: Random = Random.Default,
    limit: Int = Int.MAX_VALUE,
    nowSec: Long = System.currentTimeMillis() / 1000L,
): List<Track> {
    val pool = tracks.distinctBy { it.id }
    if (pool.isEmpty() || limit <= 0) return emptyList()
    val profile = tasteProfile(pool, stats, likedIds, nowSec)
    val remaining = pool.map { it to stationWeight(it, profile) }.toMutableList()
    var total = remaining.sumOf { it.second }
    val out = ArrayList<Track>(minOf(limit, pool.size))
    val want = minOf(limit, pool.size)
    while (out.size < want && remaining.isNotEmpty()) {
        var roll = random.nextDouble() * total
        var index = remaining.lastIndex
        for (i in remaining.indices) {
            roll -= remaining[i].second
            if (roll < 0.0) {
                index = i
                break
            }
        }
        val picked = remaining[index]
        out += picked.first
        total -= picked.second
        // Swap-remove: the order of the pool does not matter for the next draw.
        val last = remaining.removeAt(remaining.lastIndex)
        if (index != remaining.size) remaining[index] = last
    }
    return spreadByArtist(out)
}
