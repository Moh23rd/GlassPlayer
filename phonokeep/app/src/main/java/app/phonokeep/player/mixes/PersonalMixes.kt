package app.phonokeep.player.mixes

import android.content.Context
import app.phonokeep.player.data.Track
import app.phonokeep.player.stats.ListeningStats

/**
 * The personal mixes, shared by the app and the car/voice browse tree.
 *
 * Every mix is held steady for one rotation (see [mixRotationStart]) through
 * [MixStore], so the car shows the same songs as the app and they stay the
 * same all day. The app's controller and the media library service both call
 * these functions.
 */

/** One personal mix: its store key, its English title (localized for the browse tree) and its songs. */
data class PersonalMix(val key: String, val title: String, val tracks: List<Track>)

/** The rotation in force at [nowMillis] (it turns over once a day at [MIX_ROTATION_HOUR] local time). */
fun mixPeriod(nowMillis: Long = System.currentTimeMillis()): Long = mixRotationStart(nowMillis)

/** The songs of [tracks] that are not excluded and still in the library, by id. */
fun mixPool(tracks: List<Track>, exclusions: MixExclusions): Map<Long, Track> =
    tracks.filter { !isExcluded(it, exclusions) }.associateBy { it.id }

/**
 * One personal mix, held steady for the current rotation: the first call builds it and
 * saves its songs; later calls in the same rotation give back those same songs, minus
 * any the listener excluded or removed from the library. It is built again when the
 * rotation turns over or when nothing of the saved mix is left.
 */
fun rotatedMix(
    context: Context,
    key: String,
    tracks: List<Track>,
    exclusions: MixExclusions,
    nowMillis: Long = System.currentTimeMillis(),
    compute: () -> List<Track>,
): List<Track> {
    val period = mixRotationStart(nowMillis)
    val pool = mixPool(tracks, exclusions)
    val saved = MixStore.get(context, key, period)
    if (saved != null) {
        val kept = saved.split(',').mapNotNull { part -> pool[part.trim().toLongOrNull() ?: return@mapNotNull null] }
        if (kept.isNotEmpty()) return kept
    }
    val fresh = compute()
    MixStore.put(context, key, period, fresh.joinToString(",") { it.id.toString() })
    return fresh
}

/** Every personal mix in the order the car browse tree shows them, saved for the current rotation. */
fun personalMixes(
    context: Context,
    tracks: List<Track>,
    stats: ListeningStats,
    likedIds: Set<Long>,
    exclusions: MixExclusions,
    nowMillis: Long = System.currentTimeMillis(),
): List<PersonalMix> {
    fun mix(key: String, title: String, compute: () -> List<Track>): PersonalMix =
        PersonalMix(key, title, rotatedMix(context, key, tracks, exclusions, nowMillis, compute))
    return listOf(
        mix("daily", "Daily Mix") {
            dailyMix(tracks = tracks, stats = stats, likedIds = likedIds, exclusions = exclusions, limit = 30)
        },
        mix("yours", "Your Mix") {
            yourMix(tracks = tracks, stats = stats, likedIds = likedIds, exclusions = exclusions, limit = 30)
        },
        mix("onRepeat", "On Repeat") {
            onRepeatTracks(tracks, stats, likedIds, exclusions, limit = HABIT_MIX_SIZE)
        },
        mix("forgotten", "Back in Rotation") {
            backInRotationTracks(tracks, stats, likedIds, exclusions, limit = HABIT_MIX_SIZE)
        },
        mix("loved", "Loved for Good") {
            lovedTracks(tracks, stats, likedIds, exclusions, limit = HABIT_MIX_SIZE)
        },
        mix("fresh", "Fresh Picks") {
            freshPickTracks(tracks, stats, likedIds, exclusions, limit = HABIT_MIX_SIZE)
        },
        mix("recommended", "Recommended for You") {
            recommendedMix(tracks, stats, likedIds, exclusions, limit = RECOMMENDED_MIX_SIZE)
        },
    )
}
