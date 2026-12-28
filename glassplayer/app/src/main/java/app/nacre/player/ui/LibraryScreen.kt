package app.nacre.player.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nacre.player.data.Track
import app.nacre.player.library.AlbumGroup
import app.nacre.player.library.groupAlbums
import app.nacre.player.library.groupArtists
import app.nacre.player.playlist.playlistSubtitle
import app.nacre.player.playlist.playlistTracks
import app.nacre.player.playlist.smartPlaylistTracks
import app.nacre.player.settings.AppSettings
import app.nacre.player.settings.ProfileStore
import app.nacre.player.ui.theme.CodaTheme
import app.nacre.player.ui.theme.CodaType

private data class LibraryCell(
    val title: String,
    val subtitle: String,
    val glyph: ImageVector?,
    val badge: String?,
    val accent: Boolean,
    val track: Track?,
    val seed: String,
    val onClick: () -> Unit,
)

/** Tab 3 · Library: profile header, playlist grid, smart playlists, albums and artists. */
@Composable
fun LibraryScreen(controller: CodaController) {
    val colors = CodaTheme.colors
    val tracks = controller.tracks
    val parsing = controller.parsing
    val hasMini = controller.player.currentTrack != null
    val albums = remember(tracks, parsing) { groupAlbums(tracks, parsing) }
    val artists = remember(tracks, parsing) { groupArtists(tracks, parsing) }
    val playlists = controller.playlists
    val smart = controller.smartPlaylists
    val liked = controller.liked
    val stats = controller.stats
    val likedCount = remember(tracks, liked) { tracks.count { it.id in liked } }

    PageScroll(bottomPad = chromeClearance(hasMini)) {
        LargeTitle(
            title = "Library",
            trailing = {
                CircleButton(CodaIcons.Settings, onClick = { controller.showSettings = true }, contentDescription = "Settings", background = colors.surface)
            },
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // The profile block opens the profile editor: photo, name, or both.
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .tap({ controller.sheet = CodaSheetState.EditProfile }, onClickLabel = "Edit profile")
                    .padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ProfileAvatar(56.dp)
                Column(Modifier.weight(1f)) {
                    CodaText(ProfileStore.name.ifBlank { "Local Library" }, style = CodaType.CardTitle.copy(fontSize = 18.sp), maxLines = 1)
                    CodaText(
                        "${songsLabel(tracks.size)} · ${albumsLabel(albums.size)}",
                        style = CodaType.Secondary.copy(fontSize = 12.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CircleButton(CodaIcons.Clock, onClick = { controller.open(CodaDetail.Collection(CollectionKind.Recent)) }, contentDescription = "Recently Played", background = colors.surface, size = 34.dp, iconSize = 17.dp)
                CircleButton(CodaIcons.Heart, onClick = { controller.open(CodaDetail.Collection(CollectionKind.Liked)) }, contentDescription = "Liked Songs", background = colors.surface, size = 34.dp, iconSize = 17.dp)
                CircleButton(CodaIcons.List, onClick = { controller.open(CodaDetail.Collection(CollectionKind.AllSongs)) }, contentDescription = "Songs", background = colors.surface, size = 34.dp, iconSize = 17.dp)
                CircleButton(CodaIcons.Stats, onClick = { controller.open(CodaDetail.Stats) }, contentDescription = "Listening stats", background = colors.surface, size = 34.dp, iconSize = 17.dp)
            }
        }

        if (tracks.isEmpty()) {
            LibraryEmptyState(controller)
            return@PageScroll
        }

        val exclusions = AppSettings.mixExclusionsState
        val daily = remember(tracks, liked, stats, exclusions) { controller.dailyMixTracks() }
        val yours = remember(tracks, liked, stats, exclusions) { controller.yourMixTracks() }
        val cells = buildList {
            add(
                LibraryCell(
                    title = "Liked Songs",
                    subtitle = songsLabel(likedCount),
                    glyph = CodaIcons.Heart,
                    badge = songsLabel(likedCount),
                    accent = true,
                    track = null,
                    seed = "liked",
                    onClick = { controller.open(CodaDetail.Collection(CollectionKind.Liked)) },
                ),
            )
            add(
                LibraryCell(
                    title = "Daily Mix",
                    subtitle = "Fresh picks every day",
                    glyph = CodaIcons.Waveform,
                    badge = songsLabel(daily.size),
                    accent = false,
                    track = daily.firstOrNull(),
                    seed = "daily-mix",
                    onClick = { controller.open(CodaDetail.Mix(MixKind.Daily)) },
                ),
            )
            add(
                LibraryCell(
                    title = "Your Mix",
                    subtitle = "Your likes and plays",
                    glyph = CodaIcons.Waves,
                    badge = songsLabel(yours.size),
                    accent = false,
                    track = yours.lastOrNull(),
                    seed = "your-mix",
                    onClick = { controller.open(CodaDetail.Mix(MixKind.Yours)) },
                ),
            )
            playlists.forEach { playlist ->
                val list = playlistTracks(playlist, tracks)
                add(
                    LibraryCell(
                        title = playlist.name,
                        subtitle = playlistSubtitle(list),
                        glyph = CodaIcons.List,
                        badge = songsLabel(list.size),
                        accent = false,
                        track = list.firstOrNull(),
                        seed = playlist.name,
                        onClick = { controller.open(CodaDetail.Playlist(playlist.id)) },
                    ),
                )
            }
        }

        SectionHeader(
            title = "Playlists",
            onClick = { controller.open(CodaDetail.Collection(CollectionKind.Playlists)) },
            trailing = {
                CircleButton(
                    CodaIcons.Plus,
                    onClick = { controller.sheet = CodaSheetState.NewPlaylist(null) },
                    contentDescription = "New playlist",
                    background = colors.surface,
                    size = 32.dp,
                    iconSize = 17.dp,
                )
            },
        )
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            cells.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { cell ->
                        Box(Modifier.weight(1f)) {
                            PlaylistCover(
                                art = rememberTrackArt(cell.track, 320),
                                seed = cell.seed,
                                glyph = cell.glyph,
                                badge = cell.badge,
                                onClick = cell.onClick,
                                accentCover = cell.accent,
                                title = cell.title,
                                subtitle = cell.subtitle,
                            )
                        }
                    }
                    if (row.size == 1) Box(Modifier.weight(1f))
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        SectionHeader(
            title = "Smart Playlists",
            trailing = {
                CircleButton(
                    CodaIcons.Plus,
                    onClick = { controller.sheet = CodaSheetState.SmartPlaylist(null) },
                    contentDescription = "New smart playlist",
                    background = colors.surface,
                    size = 32.dp,
                    iconSize = 17.dp,
                )
            },
        )
        if (smart.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                smart.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { sp ->
                            Box(Modifier.weight(1f)) {
                                val list = remember(sp.rules, sp.name, tracks, liked) {
                                    smartPlaylistTracks(tracks, sp.rules, liked, System.currentTimeMillis() / 1000L)
                                }
                                PlaylistCover(
                                    art = rememberTrackArt(list.firstOrNull(), 320),
                                    seed = sp.name,
                                    glyph = CodaIcons.Shuffle,
                                    badge = songsLabel(list.size),
                                    onClick = { controller.open(CodaDetail.Smart(sp.id)) },
                                    title = sp.name,
                                    subtitle = songsLabel(list.size),
                                )
                            }
                        }
                        if (row.size == 1) Box(Modifier.weight(1f))
                    }
                }
            }
        }

        if (albums.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            SectionHeader(title = "Albums", onClick = { controller.open(CodaDetail.Collection(CollectionKind.Albums)) })
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                albums.take(4).chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { album ->
                            Box(Modifier.weight(1f)) {
                                AlbumGridCell(album, onClick = { controller.open(CodaDetail.Album(album.key)) })
                            }
                        }
                        if (row.size == 1) Box(Modifier.weight(1f))
                    }
                }
            }
        }

        if (artists.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            SectionHeader(title = "Artists", onClick = { controller.open(CodaDetail.Collection(CollectionKind.Artists)) })
            ShelfRow(spacing = 4.dp, contentPadding = PaddingValues(horizontal = 14.dp)) {
                items(artists, key = { it.name }) { artist ->
                    ArtistBubble(artist.name, artist.tracks.firstOrNull(), onClick = { controller.open(CodaDetail.Artist(artist.name)) })
                }
            }
        }
    }
}

/** Two-column grid cell for an album. */
@Composable
fun AlbumGridCell(album: AlbumGroup, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = CodaTheme.colors
    val art = rememberTrackArt(album.cover, 360)
    Column(modifier.fillMaxWidth().tap(onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            ArtworkImage(art, Modifier.fillMaxSize(), corner = 20.dp, seed = album.title, glyph = CodaIcons.Album, glyphSize = 44.dp)
        }
        Spacer(Modifier.height(8.dp))
        CodaText(album.title, style = CodaType.CardTitle, maxLines = 1, modifier = Modifier.padding(horizontal = 2.dp))
        Spacer(Modifier.height(2.dp))
        CodaText(album.artist, style = CodaType.Secondary.copy(fontSize = 13.sp), color = colors.textSecondary, maxLines = 1, modifier = Modifier.padding(horizontal = 2.dp))
        Spacer(Modifier.height(4.dp))
    }
}
