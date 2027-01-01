package app.phonokeep.player.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phonokeep.player.data.Track
import app.phonokeep.player.library.groupAlbums
import app.phonokeep.player.library.groupArtists
import app.phonokeep.player.library.groupGenres
import app.phonokeep.player.settings.AppSettings
import app.phonokeep.player.stats.playsLabel
import app.phonokeep.player.stats.topSongs
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType
import app.phonokeep.player.ui.theme.sized

/** Tab 2 · Explore: search, genres, the song chart, mixes and shelves of albums and artists. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExploreScreen(controller: CodaController) {
    val tracks = controller.tracks
    val hasMini = controller.player.currentTrack != null
    val stats = controller.stats
    val parsing = controller.parsing
    PageScroll(bottomPad = chromeClearance(hasMini), onRefresh = { controller.refreshLibraryNow() }) {
        LargeTitle("Explore")
        SearchField(
            value = "",
            onValueChange = {},
            placeholder = "Songs, artists, albums, playlists",
            onTap = { controller.startSearch() },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            label = "Search",
        )
        if (tracks.isEmpty()) {
            LibraryEmptyState(controller)
            return@PageScroll
        }

        val genres = remember(tracks) { groupGenres(tracks) }
        if (genres.isNotEmpty()) {
            // Wrap the genre chips instead of cutting the last one at the screen edge.
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                genres.take(10).forEach { genre ->
                    CodaChip(genre.name, onClick = { controller.open(CodaDetail.Genre(genre.name)) })
                }
            }
        }

        val chart = remember(tracks, stats) {
            val ranked = topSongs(stats, tracks, 0L, Long.MAX_VALUE, 5)
            if (ranked.isNotEmpty()) ranked.map { it.track to it.plays }
            else tracks.take(5).map { it to 0 }
        }
        SectionHeader(title = "Top Songs", onClick = { controller.open(CodaDetail.Collection(CollectionKind.TopSongs)) })
        val chartTracks = chart.map { it.first }
        chart.forEachIndexed { index, (track, plays) ->
            ChartRow(
                index = index,
                track = track,
                plays = plays,
                isActive = controller.player.currentTrack?.id == track.id,
                onClick = { controller.play(track, chartTracks) },
                onLongClick = { controller.sheet = CodaSheetState.TrackMenu(track) },
            )
        }

        val likedIds = controller.liked
        val exclusions = AppSettings.mixExclusionsState
        val daily = remember(tracks, likedIds, stats, exclusions) { controller.dailyMixTracks() }
        val yours = remember(tracks, likedIds, stats, exclusions) { controller.yourMixTracks() }
        SectionHeader(title = "Made For You")
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1f)) {
                PlaylistCover(
                    art = rememberTrackArt(daily.firstOrNull(), 320),
                    seed = "daily-mix",
                    glyph = CodaIcons.Waveform,
                    badge = songsLabel(daily.size),
                    onClick = { controller.open(CodaDetail.Mix(MixKind.Daily)) },
                    title = "Daily Mix",
                    subtitle = "Fresh picks every day",
                )
            }
            Box(Modifier.weight(1f)) {
                PlaylistCover(
                    art = rememberTrackArt(yours.lastOrNull(), 320),
                    seed = "your-mix",
                    glyph = CodaIcons.Waves,
                    badge = songsLabel(yours.size),
                    onClick = { controller.open(CodaDetail.Mix(MixKind.Yours)) },
                    title = "Your Mix",
                    subtitle = "Your likes and plays",
                )
            }
        }
        Spacer(Modifier.height(4.dp))

        val albums = remember(tracks, parsing) { groupAlbums(tracks, parsing) }
        if (albums.isNotEmpty()) {
            SectionHeader(title = "Albums", onClick = { controller.open(CodaDetail.Collection(CollectionKind.Albums)) })
            ShelfRow {
                items(albums, key = { it.key }) { album ->
                    AlbumShelfCard(album, onClick = { controller.open(CodaDetail.Album(album.key)) }, width = 148.dp)
                }
            }
        }

        val artists = remember(tracks, parsing) { groupArtists(tracks, parsing) }
        if (artists.isNotEmpty()) {
            SectionHeader(title = "Artists", onClick = { controller.open(CodaDetail.Collection(CollectionKind.Artists)) })
            ShelfRow(spacing = 10.dp, contentPadding = PaddingValues(start = 13.dp, end = 20.dp)) {
                items(artists, key = { it.name }) { artist ->
                    ArtistBubble(artist.name, artist.tracks.firstOrNull(), onClick = { controller.open(CodaDetail.Artist(artist.name)) })
                }
            }
        }
    }
}

/**
 * Chart row: cover, title, "artist - album", and the rank (red for the top three) with
 * the play count. A tap plays the song with the chart; a press and hold opens its menu.
 */
@Composable
private fun ChartRow(index: Int, track: Track, plays: Int, isActive: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val colors = CodaTheme.colors
    val art = rememberTrackArt(track, 160)
    Row(
        modifier = Modifier.fillMaxWidth().height(64.dp).tap(onClick, onLongClick = onLongClick).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ArtworkImage(art, Modifier.size(48.dp), seed = track.album.ifBlank { track.title }, glyph = CodaIcons.MusicNote, glyphSize = 18.dp)
        Column(Modifier.weight(1f)) {
            CodaText(track.title, style = CodaType.TrackTitle, color = if (isActive) colors.accent else colors.text, maxLines = 1)
            CodaText(trackSubtitle(track), style = CodaType.Secondary, color = colors.textSecondary, maxLines = 1)
        }
        Column(horizontalAlignment = Alignment.End) {
            CodaText(
                "${index + 1}",
                style = CodaType.CardTitle.sized(18f),
                color = if (index < 3) colors.accent else colors.textSecondary,
            )
            if (plays > 0) {
                CodaText(playsLabel(plays), style = CodaType.Caption, color = colors.textSecondary, maxLines = 1)
            }
        }
    }
}
