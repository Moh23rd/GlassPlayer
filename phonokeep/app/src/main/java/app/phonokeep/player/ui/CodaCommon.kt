package app.phonokeep.player.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.phonokeep.player.Brand
import app.phonokeep.player.data.Track
import app.phonokeep.player.library.AlbumGroup
import app.phonokeep.player.library.ArtistGroup
import app.phonokeep.player.ui.theme.CodaTheme
import app.phonokeep.player.ui.theme.CodaType
import app.phonokeep.player.ui.theme.sized

/**
 * A vertically scrolling page. It draws edge-to-edge and adds a progressive
 * blur under the status bar once the content scrolls up.
 *
 * @param edgeTint colour of the blur wash; pass [Color.Transparent] on pages
 * with a tinted backdrop so only the blur shows.
 */
@Composable
fun PageScroll(
    bottomPad: Dp,
    modifier: Modifier = Modifier,
    edgeTint: Color = CodaTheme.colors.background,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    val top = statusBarHeight()
    ScrollEdgeBlur(
        visible = scroll.value > 0,
        bandHeight = top + 22.dp,
        modifier = modifier,
        tint = edgeTint,
    ) {
        // On tablets and wide screens the page keeps a comfortable reading width in the middle.
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().fillMaxHeight().verticalScroll(scroll)) {
                Spacer(Modifier.height(top))
                content()
                Spacer(Modifier.height(bottomPad))
            }
        }
    }
}

/** Round-square cover card used in horizontal shelves (albums, playlists, artists). */
@Composable
fun ShelfCard(
    title: String,
    subtitle: String,
    art: ImageBitmap?,
    seed: String,
    glyph: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 150.dp,
    corner: Dp = 18.dp,
) {
    val colors = CodaTheme.colors
    Column(modifier.width(width).tap(onClick)) {
        Box(Modifier.width(width).aspectRatio(1f)) {
            ArtworkImage(art, Modifier.fillMaxSize(), corner = corner, seed = seed, glyph = glyph, glyphSize = 42.dp)
        }
        Spacer(Modifier.height(8.dp))
        CodaText(title, style = CodaType.CardTitle.sized(16f), maxLines = 1)
        // The second line always takes its space, so every card of a row is the same height
        // even when an album has no artist name: the row height then never changes while it
        // scrolls, and the shelves below stay still.
        Spacer(Modifier.height(2.dp))
        CodaText(subtitle.ifEmpty { " " }, style = CodaType.Secondary.sized(13f), color = colors.textSecondary, maxLines = 1)
    }
}

/** Album cover card with its own cover art. */
@Composable
fun AlbumShelfCard(album: AlbumGroup, onClick: () -> Unit, modifier: Modifier = Modifier, width: Dp = 150.dp, corner: Dp = 18.dp) {
    val art = rememberTrackArt(album.cover, 320)
    ShelfCard(album.title, album.artist, art, album.title, CodaIcons.Album, onClick, modifier, width, corner)
}

/** Width of one artist cell in an artist shelf. */
val ArtistCellWidth = 98.dp

/** Diameter of the round artist portrait at the top of a cell. */
private val ArtistBubbleSize = 84.dp

/**
 * Round artist portrait with the name below. Every cell has the same fixed size (the name
 * line keeps its own room at every font size), so an artist shelf is always the same
 * height, whichever artists are on screen, and the page below never jumps while it scrolls.
 */
@Composable
fun ArtistBubble(name: String, track: Track?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val art = rememberArtistArt(name, track, 256)
    val density = LocalDensity.current
    val nameStyle = CodaType.Secondary.sized(13f)
    // Text room for one line plus a little air, so taller fallback fonts still fit.
    val nameRoom = with(density) { nameStyle.lineHeight.toDp() } + 4.dp
    Column(
        modifier = modifier.width(ArtistCellWidth).height(ArtistBubbleSize + 6.dp + nameRoom).tap(onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(ArtistBubbleSize).clip(CircleShape)) {
            ArtworkImage(art, Modifier.fillMaxSize(), shape = CircleShape, seed = name, glyph = CodaIcons.User, glyphSize = 30.dp)
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(nameRoom), contentAlignment = Alignment.Center) {
            CodaText(name, style = nameStyle, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** A playlist-style cover card: blurred cover, icon overlay and count badge (like Coda's collections). */
@Composable
fun PlaylistCover(
    art: ImageBitmap?,
    seed: String,
    glyph: ImageVector?,
    badge: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentCover: Boolean = false,
    title: String? = null,
    subtitle: String? = null,
) {
    val colors = CodaTheme.colors
    // Only the cover is clipped: clipping the whole column would round the
    // corners of the text lines under it and cut the first letters.
    Column(modifier.tap(onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            if (accentCover) {
                Box(
                    Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)).background(
                        Brush.linearGradient(listOf(colors.accent, colors.accentDeep)),
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (glyph != null) CodaIcon(glyph, Color.White, size = 54.dp)
                }
            } else {
                ArtworkImage(art, Modifier.fillMaxSize(), corner = 20.dp, seed = seed, glyph = glyph, glyphSize = 46.dp)
            }
            if (badge != null) {
                Row(
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.40f)).padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CodaIcon(CodaIcons.Play, Color.White, size = 11.dp)
                    CodaText(badge, style = CodaType.Badge, color = Color.White, maxLines = 1)
                }
            }
        }
        if (title != null) {
            Spacer(Modifier.height(8.dp))
            CodaText(title, style = CodaType.CardTitle, maxLines = 1, modifier = Modifier.padding(horizontal = 2.dp))
            if (!subtitle.isNullOrEmpty()) {
                Spacer(Modifier.height(2.dp))
                CodaText(subtitle, style = CodaType.Secondary.sized(13f), color = colors.textSecondary, maxLines = 1, modifier = Modifier.padding(horizontal = 2.dp))
            }
        }
    }
}

/**
 * Round avatar: the listener's profile photo when one is set, else the default
 * character profile (a white person silhouette on the accent gradient circle).
 * The silhouette fills the circle and is clipped by it, so it reads as a profile
 * picture at every size from the 24 dp playlist line up to the 96 dp profile sheet.
 */
@Composable
fun ProfileAvatar(size: Dp = 56.dp, modifier: Modifier = Modifier) {
    val colors = CodaTheme.colors
    val photo = rememberProfilePhoto(256)
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(
            Brush.linearGradient(listOf(colors.accent.copy(alpha = 0.95f), colors.accentDeep)),
        ),
        contentAlignment = Alignment.Center,
    ) {
        if (photo != null) {
            Image(
                bitmap = photo,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            CodaIcon(CodaIcons.UserFill, Color.White.copy(alpha = 0.92f), size = size)
        }
    }
}

/** Library loading, permission and empty states. */
@Composable
fun LibraryEmptyState(controller: CodaController, modifier: Modifier = Modifier) {
    val colors = CodaTheme.colors
    when {
        !controller.hasPermission -> EmptyState(
            icon = CodaIcons.Waveform,
            title = "Your music, offline",
            subtitle = "Allow access to audio files so ${Brand.NAME} can build your library on this phone.",
            modifier = modifier,
            action = { PlayPill("Allow access", onClick = { controller.requestPermission() }) },
        )
        controller.loading -> EmptyState(
            icon = CodaIcons.Waveform,
            title = "Reading your library…",
            subtitle = "Looking for audio files on this phone.",
            modifier = modifier,
        )
        else -> EmptyState(
            icon = CodaIcons.MusicNote,
            title = "No music yet",
            subtitle = "Add audio files to your phone, then tap Refresh library.",
            modifier = modifier,
            action = { PillButton("Refresh library", onClick = { controller.requestLibrary() }, icon = CodaIcons.History) },
        )
    }
    if (controller.denied && !controller.hasPermission) {
        CodaText(
            "You can turn on music access in Android Settings › Apps › ${Brand.NAME} › Permissions.",
            style = CodaType.Caption,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 36.dp),
        )
    }
}

/** Round-robin merge of several song lists, without duplicates. */
fun interleave(groups: List<List<Track>>, limit: Int, excluding: Set<Long> = emptySet()): List<Track> {
    if (limit <= 0) return emptyList()
    val seen = excluding.toMutableSet()
    val result = ArrayList<Track>()
    val longest = groups.maxOfOrNull { it.size } ?: 0
    for (i in 0 until longest) {
        for (group in groups) {
            val track = group.getOrNull(i) ?: continue
            if (seen.add(track.id)) result.add(track)
            if (result.size >= limit) return result
        }
    }
    return result
}

/** "N songs" label. */
fun songsLabel(count: Int): String = if (count == 1) "1 song" else "$count songs"

/** "N albums" label. */
fun albumsLabel(count: Int): String = if (count == 1) "1 album" else "$count albums"
