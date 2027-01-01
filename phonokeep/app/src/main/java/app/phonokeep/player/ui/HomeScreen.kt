package app.phonokeep.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phonokeep.player.data.Track
import app.phonokeep.player.library.AlbumGroup
import app.phonokeep.player.library.SortOrder
import app.phonokeep.player.library.albumKey
import app.phonokeep.player.library.groupAlbums
import app.phonokeep.player.library.groupArtists
import app.phonokeep.player.library.sortTracks
import app.phonokeep.player.mixes.ForgottenPick
import app.phonokeep.player.mixes.ForYouReason
import app.phonokeep.player.mixes.forgottenFavourites
import app.phonokeep.player.mixes.tasteProfile
import app.phonokeep.player.playlist.smartPlaylistTracks
import app.phonokeep.player.playlist.smartRuleSummary
import app.phonokeep.player.settings.AppSettings
import app.phonokeep.player.stats.recentlyPlayed
import app.phonokeep.player.stats.topSongs
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType
import app.phonokeep.player.ui.theme.sized

/** Top Picks poster: a tall cover with the title over a dark chin. Its art, fallback colours and glyph match the page it opens. */
private data class HomePick(
    val title: String,
    val subtitle: String,
    val track: Track?,
    val seed: String,
    val glyph: ImageVector,
    val glyphSize: Dp = 56.dp,
    /** True for the accent tile of the Liked cover (no cover art). */
    val accent: Boolean = false,
    val onClick: () -> Unit,
)

/** A square card in a Home shelf. */
private data class HomeCard(
    val title: String,
    val subtitle: String,
    val track: Track?,
    val seed: String,
    val glyph: ImageVector,
    val key: String = title,
    val onClick: () -> Unit,
)

/**
 * Tab 1 · Home, laid out like the Apple Music Home tab: the Home title with
 * the profile button, a Top Picks poster carousel, Recommended for You,
 * Recently Played (or the newest albums), Forgotten Favourites on its due days,
 * Made For You, Stations for You, Favorite Artists and Albums for You. Every
 * shelf that picks songs comes from the habit engine in mixes/Habits.kt.
 */
@Composable
fun HomeScreen(controller: CodaController) {
    val colors = CodaTheme.colors
    val tracks = controller.tracks
    val hasMini = controller.player.currentTrack != null
    PageScroll(bottomPad = chromeClearance(hasMini), onRefresh = { controller.refreshLibraryNow() }) {
        LargeTitle(
            title = "Home",
            trailing = {
                // The profile photo (or the default person silhouette). A tap goes
                // straight to Settings, where the photo, the name and everything else
                // are one tap away.
                ProfileAvatar(
                    size = 36.dp,
                    modifier = Modifier.tap({ controller.showSettings = true }, onClickLabel = "Settings"),
                )
            },
        )
        if (tracks.isEmpty()) {
            LibraryEmptyState(controller)
            return@PageScroll
        }

        val likedIds = controller.liked
        val stats = controller.stats
        val parsing = controller.parsing
        val exclusions = AppSettings.mixExclusionsState
        val profile = remember(tracks, likedIds, stats) { tasteProfile(tracks, stats, likedIds) }
        val forYou = remember(tracks, likedIds, stats, exclusions) { controller.forYouPicks() }
        val mixes = remember(tracks, likedIds, stats, exclusions) { controller.dailyMixTracks() }
        val yours = remember(tracks, likedIds, stats, exclusions) { controller.yourMixTracks() }
        val recent = remember(tracks, stats) { recentlyPlayed(stats, tracks, 12) }
        val albums = remember(tracks, parsing) { groupAlbums(tracks, parsing) }
        val artists = remember(tracks, parsing) { groupArtists(tracks, parsing) }
        // The chart and its fallbacks are the same list the Top Songs page shows, so the
        // poster on Home and the page it opens lead with the same song.
        val chart = remember(tracks, stats) {
            val ranked = topSongs(stats, tracks, 0L, Long.MAX_VALUE, 50).map { it.track }
            if (ranked.isNotEmpty()) ranked else sortTracks(tracks, SortOrder.Title)
        }
        val likedTracks = remember(tracks, likedIds) { tracks.filter { it.id in likedIds } }
        val smart = controller.smartPlaylists
        // Stats are a key too: a smart playlist can ask for songs played in the last days.
        val smartMixes = remember(smart, tracks, likedIds, stats) {
            val now = System.currentTimeMillis() / 1000L
            smart.map { sp ->
                HomeCard(
                    title = sp.name,
                    subtitle = smartRuleSummary(sp.rules),
                    track = smartPlaylistTracks(tracks, sp.rules, likedIds, now).firstOrNull(),
                    seed = sp.name,
                    glyph = CodaIcons.Shuffle,
                    key = "smart-${sp.id}",
                    onClick = { controller.open(CodaDetail.Smart(sp.id)) },
                )
            }
        }
        // Favourite artists and albums follow the learned taste first (recent listening weighs more than old plays).
        val favoriteArtists = remember(artists, stats, profile) {
            artists.sortedWith(
                compareByDescending<app.phonokeep.player.library.ArtistGroup> { profile.artistAffinity(it.name) }
                    .thenByDescending { artist -> artist.tracks.sumOf { stats.tracks[it.id]?.plays ?: 0 } }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
            )
        }
        val albumsByPlays = remember(albums, stats, profile) {
            albums.sortedWith(
                compareByDescending<AlbumGroup> { album -> profile.albumAffinity(album.title) }
                    .thenByDescending { album -> album.tracks.sumOf { stats.tracks[it.id]?.plays ?: 0 } }
                    .thenByDescending { album -> album.tracks.maxOfOrNull { it.dateAddedSec } ?: 0L },
            )
        }
        val recentAlbums = remember(albums) {
            albums.sortedByDescending { album -> album.tracks.maxOfOrNull { it.dateAddedSec } ?: 0L }
        }

        // --- Top Picks: tall poster cards, one full card with the next one peeking in. ---
        // Every poster shows the same cover (and the same fallback colours and glyph) as
        // its page: the Daily and Your Mix leads follow MixScreen, the album poster is
        // the album cover, Top Songs leads with the chart's first song as its page does,
        // and Liked Songs is the same accent tile the Liked Songs page shows.
        val picks = buildList {
            add(
                HomePick("Daily Mix", "Made for You", mixes.firstOrNull(), MixKind.Daily.title, CodaIcons.Waveform, glyphSize = 56.dp) {
                    controller.open(CodaDetail.Mix(MixKind.Daily))
                },
            )
            add(
                HomePick("Your Mix", "Your likes and plays", yours.lastOrNull(), MixKind.Yours.title, CodaIcons.Waves, glyphSize = 56.dp) {
                    controller.open(CodaDetail.Mix(MixKind.Yours))
                },
            )
            albumsByPlays.firstOrNull()?.let { album ->
                add(
                    HomePick(album.title, album.artist, album.cover, album.title, CodaIcons.Album, glyphSize = 64.dp) {
                        controller.open(CodaDetail.Album(album.key))
                    },
                )
            }
            add(
                HomePick("Top Songs", "Your most played", chart.firstOrNull(), CollectionKind.TopSongs.title, CodaIcons.Stats, glyphSize = 50.dp) {
                    controller.open(CodaDetail.Collection(CollectionKind.TopSongs))
                },
            )
            add(
                HomePick("Liked Songs", songsLabel(likedTracks.size), null, CollectionKind.Liked.title, CodaIcons.Heart, glyphSize = 72.dp, accent = true) {
                    controller.open(CodaDetail.Collection(CollectionKind.Liked))
                },
            )
        }
        SectionHeader(title = "Top Picks")
        ShelfRow(spacing = 14.dp) {
            items(picks, key = { it.title }) { pick -> TopPickCard(pick) }
        }

        // --- Recommended for You: songs picked by the habit engine; a card only says why
        // when the reason tells the listener something (fresh picks stay plain and quiet). ---
        if (forYou.isNotEmpty()) {
            val queue = remember(forYou) { forYou.map { it.track } }
            SectionHeader(title = "Recommended for You", onClick = { controller.open(CodaDetail.Mix(MixKind.Recommended)) })
            ShelfRow(spacing = 14.dp) {
                items(forYou, key = { it.track.id }) { pick ->
                    val glyph = when (pick.reason) {
                        ForYouReason.OnRepeat -> CodaIcons.Repeat
                        ForYouReason.BackInRotation -> CodaIcons.History
                        ForYouReason.Loved -> CodaIcons.Heart
                        ForYouReason.FreshPick -> CodaIcons.Star
                    }
                    ShelfCard(
                        title = pick.track.title,
                        subtitle = if (pick.reason == ForYouReason.FreshPick) "" else pick.reason.label,
                        art = rememberTrackArt(pick.track, 320),
                        seed = pick.track.album.ifBlank { pick.track.title },
                        glyph = glyph,
                        onClick = { controller.play(pick.track, queue) },
                        width = 148.dp,
                        corner = 14.dp,
                    )
                }
            }
        }

        // --- Recently Played: played songs, or the newest albums when nothing is played yet. ---
        if (recent.isNotEmpty()) {
            SectionHeader(title = "Recently Played")
            ShelfRow(spacing = 14.dp) {
                items(recent, key = { it.id }) { track ->
                    ShelfCard(
                        title = track.title,
                        subtitle = track.artist.ifBlank { "Unknown artist" },
                        art = rememberTrackArt(track, 320),
                        seed = track.album.ifBlank { track.title },
                        glyph = CodaIcons.MusicNote,
                        onClick = { controller.play(track, recent) },
                        width = 148.dp,
                        corner = 14.dp,
                    )
                }
            }
        } else if (recentAlbums.isNotEmpty()) {
            SectionHeader(title = "Recently Added")
            ShelfRow(spacing = 14.dp) {
                items(recentAlbums.take(10), key = { it.key }) { album ->
                    AlbumShelfCard(album, onClick = { controller.open(CodaDetail.Album(album.key)) }, width = 148.dp, corner = 14.dp)
                }
            }
        }

        // --- Forgotten Favourites: old favourites that have not been played for a long
        // time. The habit engine decides when the shelf is due and which songs and albums
        // it holds; on the other days it stays away. ---
        val forgotten = remember(tracks, likedIds, stats, exclusions) {
            forgottenFavourites(tracks, stats, likedIds, exclusions, nowSec = System.currentTimeMillis() / 1000L)
        }
        if (forgotten.isNotEmpty()) {
            // A song card plays the shelf in its own order; an album card opens the album.
            val queue = remember(forgotten) { forgotten.flatMap { it.tracks } }
            SectionHeader(title = "Forgotten Favourites")
            ShelfRow(spacing = 14.dp) {
                items(forgotten, key = { it.key }) { pick ->
                    when (pick) {
                        is ForgottenPick.Album -> {
                            // Use the album's own cover and page when the library still groups it.
                            val group = albums.firstOrNull { it.key == albumKey(pick.cover) }
                            if (group != null) {
                                ShelfCard(
                                    title = group.title,
                                    subtitle = group.artist,
                                    art = rememberTrackArt(group.cover, 320),
                                    seed = group.title,
                                    glyph = CodaIcons.Album,
                                    onClick = { controller.open(CodaDetail.Album(group.key)) },
                                    width = 148.dp,
                                    corner = 14.dp,
                                )
                            } else {
                                // The album is too small to have a page of its own: show its songs.
                                pick.songs.forEach { song ->
                                    ShelfCard(
                                        title = song.title,
                                        subtitle = song.artist.ifBlank { "Unknown artist" },
                                        art = rememberTrackArt(song, 320),
                                        seed = song.album.ifBlank { song.title },
                                        glyph = CodaIcons.History,
                                        onClick = { controller.play(song, queue) },
                                        width = 148.dp,
                                        corner = 14.dp,
                                    )
                                }
                            }
                        }

                        is ForgottenPick.Song -> ShelfCard(
                            title = pick.track.title,
                            subtitle = pick.track.artist.ifBlank { "Unknown artist" },
                            art = rememberTrackArt(pick.track, 320),
                            seed = pick.track.album.ifBlank { pick.track.title },
                            glyph = CodaIcons.History,
                            onClick = { controller.play(pick.track, queue) },
                            width = 148.dp,
                            corner = 14.dp,
                        )
                    }
                }
            }
        }

        // --- Made For You: the daily and personal mixes, the habit mixes and the smart playlists. ---
        // Each card carries the lead song (first of the mix, or last for Your Mix) and the
        // fallback colours of its mix page, so the card and the page always agree.
        val habitMixes = remember(tracks, likedIds, stats, exclusions) {
            listOf(MixKind.OnRepeat, MixKind.Forgotten, MixKind.Loved, MixKind.Fresh).associateWith { kind -> controller.mixTracks(kind) }
        }
        val madeForYou = buildList {
            add(
                HomeCard("Daily Mix", "Fresh picks every day", mixes.firstOrNull(), MixKind.Daily.title, CodaIcons.Waveform) {
                    controller.open(CodaDetail.Mix(MixKind.Daily))
                },
            )
            add(
                HomeCard("Your Mix", "Your likes and plays", yours.lastOrNull(), MixKind.Yours.title, CodaIcons.Waves) {
                    controller.open(CodaDetail.Mix(MixKind.Yours))
                },
            )
            add(
                HomeCard("On Repeat", "Played again and again", habitMixes[MixKind.OnRepeat]?.firstOrNull(), MixKind.OnRepeat.title, CodaIcons.Repeat) {
                    controller.open(CodaDetail.Mix(MixKind.OnRepeat))
                },
            )
            add(
                HomeCard("Back in Rotation", "Loved, not heard in a while", habitMixes[MixKind.Forgotten]?.firstOrNull(), MixKind.Forgotten.title, CodaIcons.History) {
                    controller.open(CodaDetail.Mix(MixKind.Forgotten))
                },
            )
            add(
                HomeCard("Loved for Good", "Finished again and again", habitMixes[MixKind.Loved]?.firstOrNull(), MixKind.Loved.title, CodaIcons.Heart) {
                    controller.open(CodaDetail.Mix(MixKind.Loved))
                },
            )
            add(
                HomeCard("Fresh Picks", "New songs from your artists", habitMixes[MixKind.Fresh]?.firstOrNull(), MixKind.Fresh.title, CodaIcons.Star) {
                    controller.open(CodaDetail.Mix(MixKind.Fresh))
                },
            )
            addAll(smartMixes)
        }
        SectionHeader(title = "Made For You")
        ShelfRow(spacing = 14.dp) {
            items(madeForYou, key = { "made-${it.key}" }) { card -> HomeSquareCard(card) }
        }

        // --- Stations for You: weighted shuffle of the library around the listener's taste. ---
        val stations = buildList {
            add(
                HomeCard("Your Station", "All your songs, around your taste", chart.firstOrNull(), "your-station", CodaIcons.Shuffle) {
                    controller.playAll(controller.personalStation(tracks))
                },
            )
            if (likedTracks.isNotEmpty()) {
                add(
                    HomeCard("Liked Station", "Liked songs, around your taste", likedTracks.firstOrNull(), "liked-station", CodaIcons.Heart) {
                        controller.playAll(controller.personalStation(likedTracks))
                    },
                )
            }
        }
        SectionHeader(title = "Stations for You")
        ShelfRow(spacing = 14.dp) {
            items(stations, key = { "station-${it.key}" }) { card -> HomeSquareCard(card) }
        }

        // --- Favorite Artists: played artists first, then the rest of the library. ---
        if (favoriteArtists.isNotEmpty()) {
            SectionHeader(title = "Favorite Artists")
            ShelfRow(spacing = 10.dp, contentPadding = PaddingValues(start = 13.dp, end = 20.dp)) {
                items(favoriteArtists, key = { it.name }) { artist ->
                    ArtistBubble(
                        name = artist.name,
                        track = artist.tracks.firstOrNull(),
                        onClick = { controller.open(CodaDetail.Artist(artist.name)) },
                    )
                }
            }
        }

        // --- Albums for You: the most played albums first. ---
        if (albumsByPlays.isNotEmpty()) {
            SectionHeader(title = "Albums for You")
            ShelfRow(spacing = 14.dp) {
                items(albumsByPlays.take(12), key = { it.key }) { album ->
                    AlbumShelfCard(album, onClick = { controller.open(CodaDetail.Album(album.key)) }, width = 148.dp, corner = 14.dp)
                }
            }
        }
    }
}

/** Big poster card of Top Picks: full-bleed cover, white title and subtitle over a dark chin. */
@Composable
private fun TopPickCard(pick: HomePick) {
    val colors = CodaTheme.colors
    val art = rememberTrackArt(pick.track, 480)
    Box(Modifier.size(width = 264.dp, height = 292.dp).clip(RoundedCornerShape(22.dp)).tap(pick.onClick)) {
        if (pick.accent) {
            // The Liked cover: the same accent tile with the white heart that the Liked Songs page shows.
            Box(
                Modifier.matchParentSize().background(Brush.linearGradient(listOf(colors.accent, colors.accentDeep))),
                contentAlignment = Alignment.Center,
            ) {
                CodaIcon(pick.glyph, Color.White, size = pick.glyphSize)
            }
        } else {
            ArtworkImage(
                art = art,
                modifier = Modifier.matchParentSize(),
                corner = 22.dp,
                seed = pick.seed,
                glyph = pick.glyph,
                glyphSize = pick.glyphSize,
            )
        }
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.50f to Color.Transparent,
                        0.72f to Color.Black.copy(alpha = 0.36f),
                        1f to Color.Black.copy(alpha = 0.82f),
                    ),
                ),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            CodaText(pick.title, style = CodaType.SectionTitle.sized(22f), color = Color.White, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            CodaText(pick.subtitle, style = CodaType.Secondary.sized(14f), color = Color.White.copy(alpha = 0.82f), maxLines = 1)
        }
    }
}

/** Square shelf card with the cover above the title and subtitle. */
@Composable
private fun HomeSquareCard(card: HomeCard) {
    val art = rememberTrackArt(card.track, 320)
    ShelfCard(
        title = card.title,
        subtitle = card.subtitle,
        art = art,
        seed = card.seed,
        glyph = card.glyph,
        onClick = card.onClick,
        width = 148.dp,
        corner = 14.dp,
    )
}
