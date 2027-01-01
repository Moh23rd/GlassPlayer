package app.phonokeep.player.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phonokeep.player.data.Track
import app.phonokeep.player.library.AlbumGroup
import app.phonokeep.player.library.buildFolderTree
import app.phonokeep.player.library.folderSummary
import app.phonokeep.player.library.formatTotalDuration
import app.phonokeep.player.library.groupAlbums
import app.phonokeep.player.library.groupArtists
import app.phonokeep.player.playlist.playlistTracks
import app.phonokeep.player.playlist.smartPlaylistTracks
import app.phonokeep.player.playlist.smartRuleSummary
import app.phonokeep.player.settings.AppSettings
import app.phonokeep.player.settings.ProfileStore
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType
import app.phonokeep.player.ui.theme.sized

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

/** Tab 3 · Library: profile header, quick links, playlist grid, smart playlists, albums, artists and folders. */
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

    PageScroll(bottomPad = chromeClearance(hasMini), onRefresh = { controller.refreshLibraryNow() }) {
        LargeTitle(
            title = "Library",
            trailing = {
                CircleButton(CodaIcons.Settings, onClick = { controller.showSettings = true }, contentDescription = "Settings", background = colors.surface)
            },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 4.dp)
                .clip(RoundedCornerShape(14.dp))
                .tap({ controller.sheet = CodaSheetState.EditProfile }, onClickLabel = "Edit profile")
                .padding(end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ProfileAvatar(56.dp)
            Column(Modifier.weight(1f)) {
                CodaText(ProfileStore.name.ifBlank { "Local Library" }, style = CodaType.CardTitle.sized(19f), maxLines = 1)
                CodaText(
                    "${songsLabel(tracks.size)} · ${albumsLabel(albums.size)}",
                    style = CodaType.Secondary,
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }
        }
        // Quick links in their own row: each one is a labelled 44 dp target, so the
        // profile name and the counts above keep the full width and never cut off.
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            QuickLink(CodaIcons.Clock, "Recently Played", "Recent", Modifier.weight(1f)) { controller.open(CodaDetail.Collection(CollectionKind.Recent)) }
            QuickLink(CodaIcons.Heart, "Liked Songs", "Liked", Modifier.weight(1f)) { controller.open(CodaDetail.Collection(CollectionKind.Liked)) }
            QuickLink(CodaIcons.List, "Songs", "Songs", Modifier.weight(1f)) { controller.open(CodaDetail.Collection(CollectionKind.AllSongs)) }
            QuickLink(CodaIcons.Folder, "Folders", "Folders", Modifier.weight(1f)) { controller.open(CodaDetail.Folder("")) }
            QuickLink(CodaIcons.Stats, "Listening stats", "Stats", Modifier.weight(1f)) { controller.open(CodaDetail.Stats) }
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
                    subtitle = "Your liked tracks",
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
                // The count sits in the badge on the cover, so the line below gives the length.
                val length = if (list.isEmpty()) "No songs yet" else formatTotalDuration(list.sumOf { it.durationMs })
                add(
                    LibraryCell(
                        title = playlist.name,
                        subtitle = length,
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
                    onClick = { controller.sheet = CodaSheetState.NewPlaylist(emptyList()) },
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
        Spacer(Modifier.height(4.dp))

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
                                    // The count sits in the badge on the cover; the line below tells what the rules pick.
                                    subtitle = smartRuleSummary(sp.rules),
                                )
                            }
                        }
                        if (row.size == 1) Box(Modifier.weight(1f))
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        if (albums.isNotEmpty()) {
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
            SectionHeader(title = "Artists", onClick = { controller.open(CodaDetail.Collection(CollectionKind.Artists)) })
            ShelfRow(spacing = 10.dp, contentPadding = PaddingValues(start = 13.dp, end = 20.dp)) {
                items(artists, key = { it.name }) { artist ->
                    ArtistBubble(artist.name, artist.tracks.firstOrNull(), onClick = { controller.open(CodaDetail.Artist(artist.name)) })
                }
            }
        }

        val folderTree = remember(tracks) { buildFolderTree(tracks) }
        if (folderTree.folders.isNotEmpty()) {
            SectionHeader(title = "Folders", onClick = { controller.open(CodaDetail.Folder("")) })
            ShelfRow(spacing = 12.dp, contentPadding = PaddingValues(start = 16.dp, end = 20.dp)) {
                items(folderTree.folders, key = { it.path }) { folder ->
                    ShelfCard(
                        title = folder.name,
                        subtitle = folderSummary(folder),
                        art = rememberTrackArt(folder.cover, 320),
                        seed = folder.name,
                        glyph = CodaIcons.Folder,
                        onClick = { controller.open(CodaDetail.Folder(folder.path)) },
                    )
                }
            }
        }
    }
}

/**
 * One quick link of the Library header: an accent icon in a soft circle over a short
 * label. [description] is the full name of the destination for screen readers (the
 * visible label stays short so four links fit on one line).
 */
@Composable
private fun QuickLink(icon: ImageVector, description: String, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = CodaTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .semantics { contentDescription = description }
            .tap(onClick)
            .padding(top = 6.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(colors.surface), contentAlignment = Alignment.Center) {
            CodaIcon(icon, colors.accent, size = 20.dp)
        }
        CodaText(label, style = CodaType.Caption.copy(fontWeight = FontWeight.Medium), color = colors.text, maxLines = 1)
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
        CodaText(album.artist, style = CodaType.Secondary.sized(13f), color = colors.textSecondary, maxLines = 1, modifier = Modifier.padding(horizontal = 2.dp))
        Spacer(Modifier.height(4.dp))
    }
}
