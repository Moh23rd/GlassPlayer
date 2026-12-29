package app.phonokeep.player

import app.phonokeep.player.data.Track
import app.phonokeep.player.mixes.ForgottenPick
import app.phonokeep.player.mixes.ForYouReason
import app.phonokeep.player.mixes.MixExclusions
import app.phonokeep.player.mixes.RadioSeed
import app.phonokeep.player.mixes.TasteProfile
import app.phonokeep.player.mixes.affinityBonus
import app.phonokeep.player.mixes.backInRotationTracks
import app.phonokeep.player.mixes.dailyMix
import app.phonokeep.player.mixes.forYouTracks
import app.phonokeep.player.mixes.forgottenFavouriteSongs
import app.phonokeep.player.mixes.forgottenFavourites
import app.phonokeep.player.mixes.freshPickTracks
import app.phonokeep.player.mixes.habitScore
import app.phonokeep.player.mixes.keepPlayingAdditions
import app.phonokeep.player.mixes.lovedTracks
import app.phonokeep.player.mixes.onRepeatTracks
import app.phonokeep.player.mixes.radioRankedPool
import app.phonokeep.player.mixes.recommendedMix
import app.phonokeep.player.mixes.showsForgottenFavourites
import app.phonokeep.player.mixes.similarTracks
import app.phonokeep.player.mixes.tasteProfile
import app.phonokeep.player.mixes.tasteStation
import app.phonokeep.player.stats.ListeningStats
import app.phonokeep.player.stats.TrackStat
import app.phonokeep.player.stats.recordListen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

class HabitsTest {
    private val day = 86_400L
    private val now = 1_800_000_000L
    private val today = LocalDate.of(2026, 12, 28)

    private fun track(
        id: Long,
        title: String = "Song $id",
        artist: String = "Artist $id",
        album: String = "Album $id",
        genre: String = "",
        durationMs: Long = 180_000,
        dateAddedSec: Long = 1_000,
    ) = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        dateAddedSec = dateAddedSec,
        genre = genre,
    )

    private fun sampleTracks() = listOf(
        track(1, "Star Song", artist = "Star", album = "Album 1", genre = "Rock"),
        track(2, "Mid Song", artist = "Mid", album = "Album 2", genre = "Jazz"),
        track(3, "Third Song", artist = "Third", album = "Album 3", genre = "Pop"),
        track(4, "Fourth Song", artist = "Fourth", album = "Album 4", genre = "Blues"),
        track(5, "Fifth Song", artist = "Fifth", album = "Album 5", genre = "Folk"),
    )

    private fun ListeningStats.complete(id: Long, atSec: Long, durationMs: Long = 180_000) =
        recordListen(this, id, atSec, durationMs, durationMs, auto = true)

    private fun ListeningStats.partial(id: Long, atSec: Long, heardMs: Long = 90_000, durationMs: Long = 180_000) =
        recordListen(this, id, atSec, heardMs, durationMs, auto = false)

    private fun ListeningStats.skip(id: Long, atSec: Long, heardMs: Long = 5_000, durationMs: Long = 180_000) =
        recordListen(this, id, atSec, heardMs, durationMs, auto = false)

    // --- Taste profile -------------------------------------------------------------

    @Test
    fun tasteProfile_emptyHistoryIsEmpty() {
        val profile = tasteProfile(listOf(track(1)), ListeningStats(), emptySet(), now)
        assertTrue(profile.isEmpty)
        assertNull(profile.tasteOf(1))
        assertEquals(0.0, profile.artistAffinity("Artist 1"), 0.0)
        assertEquals(0.0, profile.genreAffinity("Rock"), 0.0)
        assertEquals(0.0, profile.albumAffinity("Album 1"), 0.0)
        assertEquals(0, affinityBonus(track(1), null))
        assertEquals(0, affinityBonus(track(1), profile))
    }

    @Test
    fun tasteProfile_weighsCompletionsPlaysSkipsAndLikes() {
        val tracks = sampleTracks()
        var stats = ListeningStats()
        stats = stats.complete(1, now - 100)
        stats = stats.complete(1, now - 200)
        stats = stats.partial(2, now - 100)
        stats = stats.skip(3, now - 100)
        val profile = tasteProfile(tracks, stats, likedIds = setOf(4L), nowSec = now)
        assertFalse(profile.isEmpty)
        assertEquals(2.0, profile.tasteOf(1)!!.affinity, 1e-3)
        assertEquals(0.6, profile.tasteOf(2)!!.affinity, 1e-3)
        assertEquals(-0.5, profile.tasteOf(3)!!.affinity, 1e-3)
        // Liked but never played: a like is worth 1.5.
        assertEquals(1.5, profile.tasteOf(4)!!.affinity, 1e-3)
        assertTrue(profile.tasteOf(4)!!.liked)
        assertNull(profile.tasteOf(4)!!.daysSincePlay)
        assertEquals(0, profile.tasteOf(1)!!.daysSincePlay)
        // Affinities are summed by artist, genre and album and normalised to the favourite.
        assertEquals(1.0, profile.artistAffinity("Star"), 1e-3)
        assertEquals(0.3, profile.artistAffinity("Mid"), 1e-3)
        assertEquals(0.0, profile.artistAffinity("Third"), 1e-3)
        assertEquals(1.0, profile.genreAffinity("Rock"), 1e-3)
        assertEquals(0.3, profile.genreAffinity("Jazz"), 1e-3)
        assertEquals(0.0, profile.genreAffinity("Pop"), 1e-9)
    }

    @Test
    fun tasteProfile_oldListensLoseWeightEveryHalfLife() {
        val tracks = sampleTracks()
        var stats = ListeningStats()
        stats = stats.complete(1, now - 14 * day)
        stats = stats.complete(2, now - 42 * day)
        stats = stats.complete(3, now - 100 * day)
        val profile = tasteProfile(tracks, stats, nowSec = now)
        assertEquals(0.5, profile.tasteOf(1)!!.affinity, 1e-6)
        assertEquals(0.125, profile.tasteOf(2)!!.affinity, 1e-6)
        assertEquals(Math.pow(0.5, 100.0 / 14.0), profile.tasteOf(3)!!.affinity, 1e-6)
        // The recent window does not count these listens as repeats.
        assertEquals(0, profile.tasteOf(1)!!.recentPlays)
        assertEquals(42, profile.tasteOf(2)!!.daysSincePlay)
        // The newest listen is the strongest, so the artist sums follow recency.
        assertTrue(profile.artistAffinity("Mid") < profile.artistAffinity("Star"))
    }

    @Test
    fun tasteProfile_likedButUnplayedSongAddsItsArtistAndGenre() {
        val tracks = sampleTracks()
        val profile = tasteProfile(tracks, ListeningStats(), likedIds = setOf(2L), nowSec = now)
        assertEquals(1.0, profile.artistAffinity("Mid"), 1e-9)
        assertEquals(1.0, profile.genreAffinity("Jazz"), 1e-9)
        assertEquals(1.0, profile.albumAffinity("Album 2"), 1e-9)
    }

    @Test
    fun tasteProfile_countsRepeatsInsideTheWindowOnly() {
        val tracks = sampleTracks()
        var stats = ListeningStats()
        stats = stats.complete(1, now - 1 * day)
        stats = stats.complete(1, now - 13 * day)
        stats = stats.partial(1, now - 20 * day)
        stats = stats.skip(1, now - 2 * day)
        val taste = tasteProfile(tracks, stats, nowSec = now).tasteOf(1)!!
        assertEquals(2, taste.recentPlays)
        assertEquals(2, taste.recentCompletions)
        assertTrue(taste.affinity > 0.0)
    }

    @Test
    fun tasteProfile_olderTotalsBeyondTheEventHistoryStillCountALittle() {
        val tracks = sampleTracks()
        val stats = ListeningStats(
            tracks = mapOf(
                1L to TrackStat(trackId = 1, plays = 10, completions = 10, lastPlayedAtSec = now - 90 * day),
                3L to TrackStat(trackId = 3, skips = 6),
            ),
            events = emptyList(),
        )
        val profile = tasteProfile(tracks, stats, nowSec = now)
        assertEquals(1.0, profile.tasteOf(1)!!.affinity, 1e-9)
        assertEquals(-0.12, profile.tasteOf(3)!!.affinity, 1e-9)
        assertEquals(90, profile.tasteOf(1)!!.daysSincePlay)
        assertEquals(0, profile.tasteOf(1)!!.recentPlays)
        assertEquals(1.0, profile.artistAffinity("Star"), 1e-9)
    }

    // --- Habit score ----------------------------------------------------------------

    @Test
    fun habitScore_givesUnplayedSongsFromLovedArtistsADiscoveryBonus() {
        val tracks = sampleTracks()
        var stats = ListeningStats()
        repeat(3) { stats = stats.complete(1, now - 100L * (it + 1)) }
        val profile = tasteProfile(tracks, stats, nowSec = now)
        val starUnplayed = habitScore(track(5, artist = "Star", album = "New", genre = "Jazz"), stats.tracks[5], liked = false, profile, now)
        val otherUnplayed = habitScore(track(6, artist = "Other", album = "New", genre = "Jazz"), stats.tracks[6], liked = false, profile, now)
        assertTrue(starUnplayed > 0.0)
        assertEquals(0.0, otherUnplayed, 1e-9)
        // A song of the same genre gets a smaller bonus than the same artist.
        val sameGenre = habitScore(track(7, artist = "Other", album = "New", genre = "Rock"), stats.tracks[7], liked = false, profile, now)
        assertTrue(sameGenre > otherUnplayed && sameGenre < starUnplayed)
    }

    @Test
    fun habitScore_dropsSongsSkippedMoreOftenThanPlayed() {
        val profile = TasteProfile()
        val skippedALot = TrackStat(trackId = 1, plays = 1, skips = 2)
        val clean = TrackStat(trackId = 1, plays = 1)
        val a = habitScore(track(1), skippedALot, liked = false, profile, now)
        val b = habitScore(track(1), clean, liked = false, profile, now)
        assertTrue(a < b - 3.0)
        val skipOnly = habitScore(track(1), TrackStat(trackId = 1, skips = 3), liked = false, profile, now)
        assertTrue(skipOnly < 0.0)
    }

    @Test
    fun affinityBonus_rewardsTopArtistGenreAndAlbum() {
        val tracks = sampleTracks()
        var stats = ListeningStats()
        stats = stats.complete(1, now - 100)
        stats = stats.complete(2, now - 100)
        stats = stats.complete(2, now - 200)
        val profile = tasteProfile(tracks, stats, nowSec = now)
        // Mid is the top artist now; Star is a top genre (Rock); Album 2 is the top album.
        assertEquals(3, affinityBonus(track(9, artist = "Mid", album = "Other", genre = "Pop"), profile))
        assertTrue(affinityBonus(track(9, artist = "Mid", album = "Album 2", genre = "Rock"), profile) > 3)
        assertEquals(0, affinityBonus(track(9, artist = "Nobody", album = "Nothing", genre = "None"), profile))
    }

    @Test
    fun dailyMix_bringsUnplayedSongsOfALovedArtistIntoTheTop() {
        val tracks = listOf(
            track(1, "Star One", artist = "Star", album = "Star Album"),
            track(2, "Star Two", artist = "Star", album = "Star Album"),
            track(3, "Star Three", artist = "Star", album = "Star Album"),
        ) + (4L..12L).map { track(it, artist = "Artist $it", album = "Album $it") }
        var stats = ListeningStats()
        repeat(3) { stats = stats.complete(1, now - 3600L * (it + 1)) }
        stats = stats.complete(2, now - 7200)
        val mix = dailyMix(tracks, stats, emptySet(), day = today, nowSec = now, limit = 5)
        assertEquals(5, mix.size)
        assertTrue(mix.containsAll(tracks.take(3)))
        // The order is still mixed and spread by artist.
        for (i in 1 until mix.size) {
            assertFalse(mix[i].artist == "Star" && mix[i - 1].artist == "Star" && mix.drop(i).any { it.artist != "Star" })
        }
    }

    // --- Recommended for You ----------------------------------------------------------

    /** One song for each reason, plus an unrelated unplayed song: ids 1..5. */
    private fun pickLibrary(): List<Track> = listOf(
        track(1, "Repeat", artist = "Repeat Artist", album = "Alb1", genre = "Pop"),
        track(2, "Oldie", artist = "Old Artist", album = "Alb2", genre = "Rock"),
        track(3, "Beloved", artist = "Beloved Artist", album = "Alb3", genre = "Jazz"),
        track(4, "Fresh", artist = "Repeat Artist", album = "Alb4", genre = "Pop"),
        track(5, "Stranger", artist = "Nobody", album = "Alb5", genre = "Classical"),
    )

    private fun pickStats(): ListeningStats {
        var stats = ListeningStats()
        // On repeat: 4 plays inside the last 14 days.
        for (i in 0 until 4) stats = stats.complete(1, now - (i + 1) * day)
        // Back in rotation: finished twice, 45 days ago.
        stats = stats.complete(2, now - 45 * day)
        stats = stats.complete(2, now - 46 * day)
        // Loved: finished twice a few days ago.
        stats = stats.complete(3, now - 3 * day)
        stats = stats.complete(3, now - 5 * day)
        return stats
    }

    @Test
    fun forYouTracks_labelsEachReasonAndTakesTurns() {
        val picks = forYouTracks(pickLibrary(), pickStats(), emptySet(), nowSec = now, limit = 4)
        assertEquals(4, picks.size)
        assertEquals(listOf(2L, 1L, 3L, 4L), picks.map { it.track.id })
        assertEquals(
            listOf(ForYouReason.BackInRotation, ForYouReason.OnRepeat, ForYouReason.Loved, ForYouReason.FreshPick),
            picks.map { it.reason },
        )
        assertEquals("On repeat lately", ForYouReason.OnRepeat.label)
        assertEquals("Back in your rotation", ForYouReason.BackInRotation.label)
        assertEquals("One you love", ForYouReason.Loved.label)
        assertEquals("Fresh pick for you", ForYouReason.FreshPick.label)
        // The stranger is left out while the four real reasons fill the row.
        assertTrue(picks.none { it.track.id == 5L })
    }

    @Test
    fun forYouTracks_roundRobinGivesEveryReasonTheSameShare() {
        val tracks = listOf(
            track(1, "Old A", artist = "A1"),
            track(2, "Old B", artist = "A2"),
            track(3, "Repeat A", artist = "B1"),
            track(4, "Repeat B", artist = "B2"),
            track(5, "Loved A", artist = "C1"),
            track(6, "Loved B", artist = "C2"),
        )
        var stats = ListeningStats()
        stats = stats.complete(1, now - 50 * day)
        stats = stats.complete(1, now - 51 * day)
        stats = stats.complete(2, now - 60 * day)
        stats = stats.complete(2, now - 61 * day)
        for (i in 0 until 5) stats = stats.complete(3, now - (i + 1) * day)
        for (i in 0 until 3) stats = stats.complete(4, now - (i + 1) * day)
        stats = stats.complete(5, now - 2 * day)
        stats = stats.complete(5, now - 4 * day)
        stats = stats.complete(6, now - 3 * day)
        stats = stats.complete(6, now - 5 * day)
        val picks = forYouTracks(tracks, stats, emptySet(), nowSec = now, limit = 6)
        // One from every reason, then the second round in the same order.
        assertEquals(
            listOf(ForYouReason.BackInRotation, ForYouReason.OnRepeat, ForYouReason.Loved),
            picks.take(3).map { it.reason },
        )
        assertEquals(
            listOf(ForYouReason.BackInRotation, ForYouReason.OnRepeat, ForYouReason.Loved),
            picks.drop(3).map { it.reason },
        )
        assertEquals(6, picks.map { it.track.id }.distinct().size)
        // The best of each reason comes first: 5 plays before 3, 60 days before 50.
        assertEquals(3L, picks[1].track.id)
        assertEquals(2L, picks[0].track.id)
    }

    @Test
    fun forYouTracks_respectsExclusionsLimitsAndEmptyInput() {
        val tracks = pickLibrary()
        val library = tracks + tracks.map { it.copy(id = 100 + it.id, title = it.title + " copy", dateAddedSec = 500) }
        val exclusions = MixExclusions(trackIds = setOf(1L, 101L), albums = setOf("alb3"))
        val picks = forYouTracks(library, pickStats(), emptySet(), exclusions, now, limit = 10)
        // Saved by id: 1 and its copy. Saved by album: 3 and its copy.
        assertTrue(picks.none { it.track.id == 1L || it.track.id == 101L || it.track.id == 3L || it.track.id == 103L })
        assertTrue(picks.none { it.track.album == "Alb3" })
        assertEquals(6, picks.size)
        assertEquals(6, picks.map { it.track.id }.distinct().size)
        assertTrue(forYouTracks(emptyList(), pickStats(), nowSec = now).isEmpty())
        assertTrue(forYouTracks(tracks, pickStats(), nowSec = now, limit = 0).isEmpty())
        assertEquals(2, forYouTracks(tracks, pickStats(), nowSec = now, limit = 2).size)
        assertTrue(forYouTracks(tracks, pickStats(), exclusions = MixExclusions(trackIds = tracks.map { it.id }.toSet()), nowSec = now).isEmpty())
    }

    @Test
    fun forYouTracks_fallsBackToTheLongestUnplayedSongs() {
        val tracks = listOf(
            track(1, dateAddedSec = 1_000),
            track(2, dateAddedSec = 5_000),
            track(3, dateAddedSec = 3_000),
            track(4, dateAddedSec = 4_000),
            track(5, dateAddedSec = 2_000),
        )
        // No history at all: newest first, all labelled as fresh picks.
        val cold = forYouTracks(tracks, ListeningStats(), emptySet(), nowSec = now, limit = 3)
        assertEquals(listOf(2L, 4L, 3L), cold.map { it.track.id })
        assertTrue(cold.all { it.reason == ForYouReason.FreshPick })
        // With some history, the songs played longest ago come before the ones played yesterday.
        var stats = ListeningStats()
        stats = stats.complete(2, now - 2 * day)
        stats = stats.complete(4, now - 20 * day)
        val warm = forYouTracks(tracks, stats, emptySet(), nowSec = now, limit = 10)
        assertEquals(5, warm.size)
        val fresh = warm.filter { it.reason == ForYouReason.FreshPick }.map { it.track.id }
        assertEquals(listOf(3L, 5L, 1L, 4L, 2L), fresh)
    }

    @Test
    fun recommendedMix_spreadsArtistsAndKeepsTheLimit() {
        val tracks = (1L..20L).map { track(it, artist = "Artist ${it % 4}", dateAddedSec = 1_000L + it) }
        val mix = recommendedMix(tracks, ListeningStats(), emptySet(), nowSec = now, limit = 8)
        assertEquals(8, mix.size)
        assertEquals(8, mix.map { it.id }.distinct().size)
        assertTrue(recommendedMix(tracks, ListeningStats(), nowSec = now, limit = 0).isEmpty())
        assertTrue(recommendedMix(emptyList(), ListeningStats(), nowSec = now).isEmpty())
    }

    // --- The habit mixes --------------------------------------------------------------

    @Test
    fun onRepeatTracks_putsTheMostRepeatedFirstThenWarmSongs() {
        val tracks = (1L..6L).map { track(it, artist = "Artist $it") }
        var stats = ListeningStats()
        for (i in 0 until 5) stats = stats.complete(2, now - (i + 1) * 3600)
        for (i in 0 until 3) stats = stats.complete(3, now - (i + 1) * 3600)
        stats = stats.complete(4, now - day)
        stats = stats.complete(4, now - 2 * day)
        stats = stats.complete(1, now - day) // one play: not a repeat
        val all = onRepeatTracks(tracks, stats, emptySet(), nowSec = now)
        assertEquals(listOf(2L, 3L, 4L), all.map { it.id })
        assertEquals(listOf(2L, 3L), onRepeatTracks(tracks, stats, emptySet(), nowSec = now, limit = 2).map { it.id })
        assertTrue(onRepeatTracks(tracks, ListeningStats(), nowSec = now).isEmpty())
        assertTrue(onRepeatTracks(tracks, stats, nowSec = now, limit = 0).isEmpty())
    }

    @Test
    fun backInRotationTracks_findsOldFavouritesThenOlderPlays() {
        val tracks = (1L..5L).map { track(it, artist = "Artist $it") }
        var stats = ListeningStats()
        stats = stats.complete(1, now - day) // still in rotation
        stats = stats.complete(2, now - 45 * day)
        stats = stats.complete(2, now - 46 * day) // old favourite
        stats = stats.complete(3, now - 30 * day) // liked & played, 30 days ago
        stats = stats.complete(4, now - 10 * day) // not played for a while, weaker signal
        val liked = setOf(3L)
        val mix = backInRotationTracks(tracks, stats, liked, nowSec = now)
        assertEquals(setOf(2L, 3L), mix.take(2).map { it.id }.toSet())
        assertEquals(4L, mix[2].id)
        assertFalse(mix.any { it.id == 1L })
        // Song 5 was never played: not "back", only the three old-enough played songs.
        assertEquals(3, mix.size)
        assertFalse(mix.any { it.id == 5L })
        assertEquals(2, backInRotationTracks(tracks, stats, liked, nowSec = now, limit = 2).size)
        assertTrue(backInRotationTracks(tracks, ListeningStats(), nowSec = now).isEmpty())
    }

    @Test
    fun lovedTracks_needsRepeatedListensAndFewSkips() {
        val tracks = (1L..5L).map { track(it, artist = "Artist $it") }
        var stats = ListeningStats()
        stats = stats.complete(1, now - day) // one completion, not liked: not loved yet
        stats = stats.complete(2, now - day)
        stats = stats.complete(2, now - 2 * day) // finished twice
        repeat(4) { stats = stats.partial(3, now - (23 - it) * day) } // played four times, a while ago
        stats = stats.skip(4, now - day)
        stats = stats.skip(4, now - 2 * day)
        stats = stats.skip(4, now - 3 * day)
        stats = stats.complete(4, now - 4 * day) // finished once but skipped more: out
        stats = stats.complete(5, now - day) // finished once and liked: loved
        val mix = lovedTracks(tracks, stats, likedIds = setOf(5L), nowSec = now)
        assertEquals(setOf(2L, 3L, 5L), mix.map { it.id }.toSet())
        assertFalse(mix.any { it.id == 1L || it.id == 4L })
        assertTrue(lovedTracks(tracks, ListeningStats(), nowSec = now).isEmpty())
        assertTrue(lovedTracks(tracks, stats, setOf(5L), nowSec = now, limit = 0).isEmpty())
    }

    @Test
    fun freshPickTracks_prefersArtistsYouLoveAndSkipsPlayedSongs() {
        val tracks = listOf(
            track(1, "Played Star", artist = "Star", genre = "Rock"),
            track(2, "New Star", artist = "Star", genre = "Rock"),
            track(3, "New Rock", artist = "Other", genre = "Rock"),
            track(4, "New Jazz", artist = "Third", genre = "Jazz"),
            track(5, "Skipped Star", artist = "Star", genre = "Rock"),
        )
        var stats = ListeningStats()
        stats = stats.complete(1, now - 100)
        stats = stats.complete(1, now - 200)
        stats = stats.skip(5, now - 100)
        val mix = freshPickTracks(tracks, stats, emptySet(), nowSec = now)
        assertEquals(listOf(2L, 3L, 4L), mix.map { it.id })
        assertFalse(mix.any { it.id == 1L || it.id == 5L })
        // With no history, the newest songs are the fresh picks.
        val cold = listOf(track(1, dateAddedSec = 1_000), track(2, dateAddedSec = 3_000), track(3, dateAddedSec = 2_000))
        assertEquals(listOf(2L, 3L, 1L), freshPickTracks(cold, ListeningStats(), nowSec = now).map { it.id })
        assertTrue(freshPickTracks(tracks, stats, nowSec = now, limit = 0).isEmpty())
    }

    // --- Stations, similar songs, Keep playing and radio -------------------------------

    @Test
    fun tasteStation_playsEverySongOnceAndBringsFavouritesForward() {
        val tracks = (1L..6L).map { track(it, artist = "Artist $it") }
        var stats = ListeningStats()
        for (i in 0 until 4) stats = stats.complete(1, now - (i + 1) * 3600)
        for (i in 0 until 3) stats = stats.skip(6, now - (i + 1) * 3600)
        val liked = setOf(1L)
        var firstPlace = 0
        var lastPlace = 0
        var totalPositionOfOne = 0
        repeat(60) { seed ->
            val order = tasteStation(tracks, stats, liked, random = Random(seed), nowSec = now)
            assertEquals(6, order.size)
            assertEquals(tracks.map { it.id }.toSet(), order.map { it.id }.toSet())
            if (order.first().id == 1L) firstPlace++
            if (order.last().id == 6L) lastPlace++
            totalPositionOfOne += order.indexOfFirst { it.id == 1L }
        }
        // The favourite starts the station most of the time and sits near the front on average.
        assertTrue("favourite started only $firstPlace of 60", firstPlace >= 25)
        assertTrue("skipped song ended $lastPlace of 60", lastPlace >= 15)
        assertTrue("favourite average position ${totalPositionOfOne / 60.0}", totalPositionOfOne / 60.0 < 2.0)
        // Limit and empty input.
        assertEquals(3, tasteStation(tracks, stats, liked, random = Random(1), limit = 3, nowSec = now).size)
        assertTrue(tasteStation(emptyList(), stats, liked, nowSec = now).isEmpty())
        assertTrue(tasteStation(tracks, stats, liked, limit = 0, nowSec = now).isEmpty())
    }

    @Test
    fun similarTracks_radioAndKeepPlayingFollowTheProfile() {
        val seed = track(100, "Seed", artist = "Seed Artist", album = "Seed Album", genre = "Folk")
        val candidates = listOf(
            track(1, "Alpha", artist = "Nobody", album = "Alb1", genre = "Folk"),
            track(2, "Bravo", artist = "Nobody", album = "Alb2", genre = "Folk"),
            track(3, "Charlie", artist = "Star", album = "Alb3", genre = "Pop"),
            track(4, "Delta", artist = "Star", album = "Alb4", genre = "Pop"),
        )
        var stats = ListeningStats()
        stats = stats.complete(3, now - 100)
        stats = stats.complete(3, now - 200)
        stats = stats.complete(4, now - 300)
        val profile = tasteProfile(candidates, stats, emptySet(), now)
        // Without the profile, Alpha and Bravo tie on genre and come first by title.
        val plain = similarTracks(seed, candidates, stats, limit = 2)
        assertEquals(listOf(1L, 2L), plain.map { it.id })
        // With the profile, the loved artist's songs get the artist, genre and album bonus and lead.
        val personal = similarTracks(seed, candidates, stats, limit = 2, taste = profile)
        assertEquals(listOf(3L, 4L), personal.map { it.id })
        // Radio from the seed prefers the loved artist too.
        val radioPlain = radioRankedPool(RadioSeed.Song(seed), candidates, stats).map { it.id }
        val radioPersonal = radioRankedPool(RadioSeed.Song(seed), candidates, stats, taste = profile).map { it.id }
        assertEquals(listOf(1L, 2L, 3L, 4L), radioPlain)
        assertEquals(listOf(3L, 4L, 1L, 2L), radioPersonal)
        // Keep playing adds the loved artist's songs to the batch.
        val library = listOf(seed) + candidates + (5L..14L).map { track(it, title = "Extra $it", artist = "Extra $it", genre = "Folk") }
        val added = keepPlayingAdditions(listOf(seed), 0, library, stats, limit = 5, taste = profile)
        assertTrue(added.any { it.id == 3L })
    }

    // --- Forgotten Favourites -----------------------------------------------------------

    @Test
    fun showsForgottenFavourites_oneDayInThree() {
        // The cycle starts at the epoch: day 0, 3, 6 and so on are due days.
        val cycleStart = (now / (3 * day)) * (3 * day)
        assertTrue(showsForgottenFavourites(cycleStart))
        assertTrue(showsForgottenFavourites(cycleStart + 12 * 3600))
        assertFalse(showsForgottenFavourites(cycleStart + day))
        assertFalse(showsForgottenFavourites(cycleStart + 2 * day - 1))
        assertTrue(showsForgottenFavourites(cycleStart + 3 * day))
        // The shelf is due on ten days out of thirty, never two days in a row.
        var due = 0
        var previous = false
        for (d in 0 until 30) {
            val shows = showsForgottenFavourites(cycleStart + d * day)
            if (shows) due++
            assertFalse(shows && previous)
            previous = shows
        }
        assertEquals(10, due)
    }

    /** Old favourites on songs 1, 2, 3 and 5 of [sampleTracks], plus songs that must stay out. */
    private fun forgottenLibrary(): List<Track> = sampleTracks() + listOf(
        track(6, "Three Plays Old", artist = "Six"),
        track(7, "Skipped Often", artist = "Seven"),
        track(8, "Liked Never Played", artist = "Eight"),
        track(9, "Young Favourite", artist = "Nine"),
    )

    private fun forgottenStats(): ListeningStats {
        var stats = ListeningStats()
        // 1: liked and finished twice, 60 days ago.
        stats = stats.complete(1, now - 60 * day)
        stats = stats.complete(1, now - 61 * day)
        // 2: finished twice, 35 days ago (last play 35 days back).
        stats = stats.complete(2, now - 35 * day)
        stats = stats.complete(2, now - 36 * day)
        // 3: liked, finished once, 45 days ago: the like makes it a favourite.
        stats = stats.complete(3, now - 45 * day)
        // 4: played three times, not liked: never a real favourite.
        repeat(3) { stats = stats.partial(4, now - (50 - it) * day) }
        // 5: finished four times, 40 days ago (last play 40 days back).
        repeat(4) { stats = stats.complete(5, now - (40 + it) * day) }
        // 6: played three times: not enough without a like.
        repeat(3) { stats = stats.partial(6, now - (31 + it) * day) }
        // 7: liked and finished twice, but skipped as often as played.
        stats = stats.complete(7, now - 40 * day)
        stats = stats.complete(7, now - 41 * day)
        stats = stats.skip(7, now - 20 * day)
        stats = stats.skip(7, now - 21 * day)
        // 8: liked but never played: nothing to be away from. 9: finished twice, 10 days ago.
        stats = stats.complete(9, now - 10 * day)
        stats = stats.complete(9, now - 11 * day)
        return stats
    }

    private val forgottenLikes = setOf(1L, 3L, 7L, 8L)

    @Test
    fun forgottenFavouriteSongs_keepsOldFavouritesAndDropsTheRest() {
        val tracks = forgottenLibrary()
        val stats = forgottenStats()
        val songs = forgottenFavouriteSongs(tracks, stats, forgottenLikes, nowSec = now)
        // 5 was finished most and 1 was loved for longer: both lead. Then 3 (liked) and 2.
        assertEquals(listOf(5L, 1L, 3L, 2L), songs.map { it.first.id })
        // The score weighs how much it was loved by how long it has been away (43 days since the last listen).
        assertEquals((4.0 + 4 * 0.4) * (1.0 + 43.0 / 30.0), songs.first().second, 1e-6)
        assertTrue(songs.zipWithNext().all { (a, b) -> a.second >= b.second })
        // 4, 6, 7, 8 and 9 stay out: weak signal, too many skips, never played or still young.
        assertTrue(songs.none { it.first.id in setOf(4L, 6L, 7L, 8L, 9L) })
        // Excluded songs and albums stay out too.
        val excluded = forgottenFavouriteSongs(tracks, stats, forgottenLikes, MixExclusions(trackIds = setOf(5L), albums = setOf("album 2")), now)
        assertEquals(listOf(1L, 3L), excluded.map { it.first.id })
        // No history, a zero limit or an empty library give nothing.
        assertTrue(forgottenFavouriteSongs(tracks, ListeningStats(), forgottenLikes, nowSec = now).isEmpty())
        assertTrue(forgottenFavouriteSongs(tracks, stats, forgottenLikes, nowSec = now, limit = 0).isEmpty())
        assertTrue(forgottenFavouriteSongs(emptyList(), stats, forgottenLikes, nowSec = now).isEmpty())
    }

    @Test
    fun forgottenFavourites_groupsAnAlbumsSongsIntoOneAlbumCard() {
        // Songs 1 and 2 are two forgotten songs of the band Old Band's "Old Album".
        val tracks = listOf(
            track(1, "Ten Years", artist = "Old Band", album = "Old Album"),
            track(2, "Nine Years", artist = "Old Band", album = "Old Album"),
            track(3, "Longest Away", artist = "Artist 3", album = "Album 3"),
            track(4, "Forgotten", artist = "Artist 4", album = "Album 4"),
            track(5, "Almost Out", artist = "Artist 5", album = "Album 5"),
            track(6, "New Song", artist = "Artist 6", album = "Album 6"),
        )
        var stats = ListeningStats()
        // 1 and 2: liked and finished twice, 60 days ago, so they form one album card.
        listOf(1L, 2L).forEach { id ->
            stats = stats.complete(id, now - 60 * day)
            stats = stats.complete(id, now - 61 * day)
        }
        // 3 was loved the longest ago, so it leads the shelf; 4 and 5 are older favourites too.
        stats = stats.complete(3, now - 90 * day)
        stats = stats.complete(3, now - 91 * day)
        stats = stats.complete(4, now - 45 * day)
        stats = stats.complete(4, now - 46 * day)
        stats = stats.complete(5, now - 31 * day)
        stats = stats.complete(5, now - 32 * day)
        stats = stats.complete(6, now - 2 * day)
        val due = (now / (3 * day)) * (3 * day) + 100
        val cards = forgottenFavourites(tracks, stats, emptySet(), nowSec = due)
        assertEquals(4, cards.size)
        assertEquals(3L, (cards[0] as ForgottenPick.Song).track.id)
        val album = cards[1] as ForgottenPick.Album
        assertEquals("Old Album", album.title)
        assertEquals("Old Band", album.artist)
        // The album card takes the cover of its best ranked song and lists the songs best first.
        assertEquals(2L, album.cover.id)
        assertEquals(listOf(2L, 1L), album.songs.map { it.id })
        assertEquals(listOf(2L, 1L), album.tracks.map { it.id })
        assertEquals("forgotten-album-old album", album.key)
        assertEquals("forgotten-song-3", cards[0].key)
        assertEquals(4L, (cards[2] as ForgottenPick.Song).track.id)
        assertEquals(5L, (cards[3] as ForgottenPick.Song).track.id)
        // The shelf is due only on its days: the next day it stays away.
        assertTrue(forgottenFavourites(tracks, stats, emptySet(), nowSec = due + day).isEmpty())
        // With the album excluded its two songs drop out and the rest stay as song cards.
        val withoutAlbum = forgottenFavourites(tracks, stats, emptySet(), MixExclusions(albums = setOf("old album")), due)
        assertEquals(listOf(3L, 4L, 5L), withoutAlbum.map { (it as ForgottenPick.Song).track.id })
    }

    @Test
    fun forgottenFavourites_staysAwayWithTooFewCards() {
        val tracks = forgottenLibrary()
        val stats = forgottenStats()
        val due = (now / (3 * day)) * (3 * day) + 100
        // Only songs 1 and 2 are left: two cards are not enough for a shelf.
        val few = forgottenFavouriteSongs(tracks, stats, forgottenLikes, nowSec = due).filter { it.first.id == 1L || it.first.id == 2L }.map { it.first }
        val smallLibrary = few.distinctBy { it.album }
        assertTrue(forgottenFavourites(smallLibrary, stats, forgottenLikes, nowSec = due).isEmpty())
        // No history or no library: nothing.
        assertTrue(forgottenFavourites(tracks, ListeningStats(), forgottenLikes, nowSec = due).isEmpty())
        assertTrue(forgottenFavourites(emptyList(), stats, forgottenLikes, nowSec = due).isEmpty())
        // A limit below the smallest shelf keeps it away; a full limit fills the shelf.
        assertTrue(forgottenFavourites(tracks, stats, forgottenLikes, nowSec = due, limit = 2).isEmpty())
        assertEquals(4, forgottenFavourites(tracks, stats, forgottenLikes, nowSec = due, limit = 10).size)
    }
}
