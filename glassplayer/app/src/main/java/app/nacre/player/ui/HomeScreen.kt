package app.nacre.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nacre.player.data.Track
import app.nacre.player.library.AlbumGroup
import app.nacre.player.library.groupAlbums
import app.nacre.player.library.groupArtists
import app.nacre.player.playlist.smartPlaylistTracks
import app.nacre.player.playlist.smartRuleSummary
import app.nacre.player.settings.AppSettings
import app.nacre.player.stats.recentlyPlayed
import app.nacre.player.stats.topSongs
import app.nacre.player.ui.theme.CodaTheme
import app.nacre.player.ui.theme.CodaType

/** Top Picks poster: a tall cover with the title over a dark chin. */
private data class HomePick(
    val title: String,
    val subtitle: String,
    val track: Track?,
    val seed: String,
    val glyph: ImageVector,
    val onClick: () -> Unit,
)

/** A square card in a Home shelf. */
private data class HomeCard(
    val title: String,
    val subtitle: String,
    val track: Track?,
    val seed: String,
    val glyph: ImageVector,
    val onClick: () -> Unit,
)

/**
 * Tab 1 · Home, laid out like the Apple Music Home tab: the Home title with
 * the profile button, a Top Picks poster carousel, Recently Played (or the
 * newest albums), Made For You, Stations for You, Favorite Artists and
 * Albums for You.
 */
@Composable
fun HomeScreen(controller: CodaController) {
    val colors = CodaTheme.colors
    val tracks = controller.tracks
    val hasMini = controller.player.currentTrack != null
    PageScroll(bottomPad = chromeClearance(hasMini)) {
        LargeTitle(
            title = "Home",
            trailing = {
                Box(
                    modifier = Modifier.size(36.dp).clip(CircleShape).background(colors.surface).tap { controller.showSettings = true },
                    contentAlignment = Alignment.Center,
                ) {
                    CodaIcon(CodaIcons.User, colors.textSecondary, size = 20.dp, contentDescription = "Settings")
                }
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
        val mixes = remember(tracks, likedIds, stats, exclusions) { controller.dailyMixTracks() }
        val yours = remember(tracks, likedIds, stats, exclusions) { controller.yourMixTracks() }
        val recent = remember(tracks, stats) { recentlyPlayed(stats, tracks, 12) }
        val albums = remember(tracks, parsing) { groupAlbums(tracks, parsing) }
        val artists = remember(tracks, parsing) { groupArtists(tracks, parsing) }
        val chart = remember(tracks, stats) {
            val ranked = topSongs(stats, tracks, 0L, Long.MAX_VALUE, 10).map { it.track }
            if (ranked.isNotEmpty()) ranked else tracks.take(10)
        }
        val likedTracks = remember(tracks, likedIds) { tracks.filter { it.id in likedIds } }
        val smart = controller.smartPlaylists
        val smartMixes = remember(smart, tracks, likedIds) {
            val now = System.currentTimeMillis() / 1000L
            smart.map { sp ->
                HomeCard(
                    title = sp.name,
                    subtitle = smartRuleSummary(sp.rules),
                    track = smartPlaylistTracks(tracks, sp.rules, likedIds, now).firstOrNull(),
                    seed = sp.name,
                    glyph = CodaIcons.Shuffle,
                    onClick = { controller.open(CodaDetail.Smart(sp.id)) },
                )
            }
        }
        val favoriteArtists = remember(artists, stats) {
            artists.sortedByDescending { artist -> artist.tracks.sumOf { stats.tracks[it.id]?.plays ?: 0 } }
        }
        val albumsByPlays = remember(albums, stats) {
            albums.sortedWith(
                compareByDescending<AlbumGroup> { album -> album.tracks.sumOf { stats.tracks[it.id]?.plays ?: 0 } }
                    .thenByDescending { album -> album.tracks.maxOfOrNull { it.dateAddedSec } ?: 0L },
            )
        }
        val recentAlbums = remember(albums) {
            albums.sortedByDescending { album -> album.tracks.maxOfOrNull { it.dateAddedSec } ?: 0L }
        }

        // --- Top Picks: tall poster cards, one full card with the next one peeking in. ---
        val picks = buildList {
            add(
                HomePick("Daily Mix", "Made for You", mixes.firstOrNull(), "daily-mix", CodaIcons.Waveform) {
                    controller.open(CodaDetail.Mix(MixKind.Daily))
                },
            )
            add(
                HomePick("Your Mix", "Your likes and plays", yours.lastOrNull(), "your-mix", CodaIcons.Waves) {
                    controller.open(CodaDetail.Mix(MixKind.Yours))
                },
            )
            albumsByPlays.firstOrNull()?.let { album ->
                add(
                    HomePick(album.title, album.artist, album.cover, album.title, CodaIcons.Album) {
                        controller.open(CodaDetail.Album(album.key))
                    },
                )
            }
            add(
                HomePick("Top Songs", "Your most played", chart.firstOrNull(), "top-songs", CodaIcons.Stats) {
                    controller.open(CodaDetail.Collection(CollectionKind.TopSongs))
                },
            )
            add(
                HomePick("Liked Songs", songsLabel(likedTracks.size), null, "liked", CodaIcons.Heart) {
                    controller.open(CodaDetail.Collection(CollectionKind.Liked))
                },
            )
        }
        SectionHeader(title = "Top Picks")
        ShelfRow(spacing = 14.dp) {
            items(picks) { pick -> TopPickCard(pick) }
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

        // --- Made For You: the daily and personal mixes plus the smart playlists. ---
        val madeForYou = buildList {
            add(
                HomeCard("Daily Mix", "Fresh picks every day", mixes.firstOrNull(), "daily-mix", CodaIcons.Waveform) {
                    controller.open(CodaDetail.Mix(MixKind.Daily))
                },
            )
            add(
                HomeCard("Your Mix", "Your likes and plays", yours.lastOrNull(), "your-mix", CodaIcons.Waves) {
                    controller.open(CodaDetail.Mix(MixKind.Yours))
                },
            )
            addAll(smartMixes)
        }
        SectionHeader(title = "Made For You")
        ShelfRow(spacing = 14.dp) {
            items(madeForYou) { card -> HomeSquareCard(card) }
        }

        // --- Stations for You: shuffle mixes of the library. ---
        val stations = buildList {
            add(
                HomeCard("Your Station", "All your songs, shuffled", chart.firstOrNull(), "your-station", CodaIcons.Shuffle) {
                    controller.shuffle(tracks)
                },
            )
            if (likedTracks.isNotEmpty()) {
                add(
                    HomeCard("Liked Station", "Liked songs, shuffled", likedTracks.firstOrNull(), "liked-station", CodaIcons.Heart) {
                        controller.shuffle(likedTracks)
                    },
                )
            }
        }
        SectionHeader(title = "Stations for You")
        ShelfRow(spacing = 14.dp) {
            items(stations) { card -> HomeSquareCard(card) }
        }

        // --- Favorite Artists: played artists first, then the rest of the library. ---
        if (favoriteArtists.isNotEmpty()) {
            SectionHeader(title = "Favorite Artists")
            ShelfRow(spacing = 4.dp, contentPadding = PaddingValues(horizontal = 14.dp)) {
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
    val art = rememberTrackArt(pick.track, 480)
    Box(Modifier.size(width = 264.dp, height = 292.dp).clip(RoundedCornerShape(22.dp)).tap(pick.onClick)) {
        ArtworkImage(
            art = art,
            modifier = Modifier.matchParentSize(),
            corner = 22.dp,
            seed = pick.seed,
            glyph = pick.glyph,
            glyphSize = 64.dp,
        )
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
            CodaText(pick.title, style = CodaType.SectionTitle.copy(fontSize = 22.sp), color = Color.White, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            CodaText(pick.subtitle, style = CodaType.Secondary.copy(fontSize = 14.sp), color = Color.White.copy(alpha = 0.82f), maxLines = 1)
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
