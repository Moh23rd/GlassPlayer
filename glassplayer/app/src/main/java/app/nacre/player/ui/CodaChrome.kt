package app.nacre.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nacre.player.data.Track
import app.nacre.player.library.formatTime
import app.nacre.player.player.PlayerController
import app.nacre.player.ui.theme.CodaTheme
import app.nacre.player.ui.theme.CodaType

/** The three bottom tabs. */
enum class CodaTab(val label: String, val icon: ImageVector) {
    Home("Recommended", CodaIcons.Home),
    Explore("Explore", CodaIcons.Explore),
    Library("Library", CodaIcons.Library),
}

/** "artist - album" line under a song title. */
fun trackSubtitle(track: Track): String {
    val artist = track.artist.trim()
    val album = track.album.trim()
    return when {
        artist.isNotEmpty() && album.isNotEmpty() -> "$artist - $album"
        artist.isNotEmpty() -> artist
        else -> album
    }
}

/** Bottom space a scrolling page needs to clear the floating mini player and tab bar. */
@Composable
fun chromeClearance(hasMiniPlayer: Boolean): Dp = if (hasMiniPlayer) 158.dp else 100.dp

/**
 * One song row: optional rank number or cover, title, "artist - album" line and
 * the duration. Used by the home lists, collection pages and search results.
 */
@Composable
fun TrackRow(
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int? = null,
    showArtwork: Boolean = true,
    dense: Boolean = false,
    subtitle: String? = null,
    isActive: Boolean = false,
    onMore: (() -> Unit)? = null,
    durationColor: Color = CodaTheme.colors.textSecondary,
) {
    val colors = CodaTheme.colors
    val rowHeight = if (dense) 56.dp else 64.dp
    val artSize = if (dense) 44.dp else 48.dp
    val art = if (showArtwork) rememberTrackArt(track, 160) else null
    Row(
        modifier = modifier.fillMaxWidth().height(rowHeight).tap(onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (index != null) {
            CodaText(
                text = "${index + 1}",
                modifier = Modifier.width(24.dp),
                style = CodaType.Body,
                color = if (isActive) colors.accent else colors.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
        if (showArtwork) {
            ArtworkImage(
                art = art,
                modifier = Modifier.size(artSize),
                corner = 8.dp,
                seed = track.album.ifBlank { track.title },
                glyph = CodaIcons.MusicNote,
                glyphSize = 18.dp,
            )
        }
        Column(Modifier.weight(1f)) {
            CodaText(track.title, style = CodaType.TrackTitle, color = if (isActive) colors.accent else colors.text, maxLines = 1)
            val sub = subtitle ?: trackSubtitle(track)
            if (sub.isNotEmpty()) CodaText(sub, style = CodaType.Secondary, color = colors.textSecondary, maxLines = 1)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            if (onMore != null) {
                Box(Modifier.size(30.dp).clip(CircleShape).tap(onMore), contentAlignment = Alignment.Center) {
                    CodaIcon(CodaIcons.More, colors.textSecondary, size = 18.dp)
                }
            }
            CodaText(formatTime(track.durationMs), style = CodaType.Secondary.copy(fontSize = 13.sp), color = durationColor, maxLines = 1)
        }
    }
}

/** Floating mini player: cover, title and the three main controls. Tap to open Now Playing. */
@Composable
fun MiniPlayer(player: PlayerController, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val colors = CodaTheme.colors
    val track = player.currentTrack ?: return
    val art = rememberTrackArt(track, 128)
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .shadow(14.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.25f))
            .clip(shape)
            .background(colors.floatingBar)
            .tap(onOpen)
            .padding(start = 6.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ArtworkImage(art, Modifier.size(44.dp), corner = 10.dp, seed = track.album.ifBlank { track.title }, glyph = CodaIcons.MusicNote, glyphSize = 18.dp)
        Column(Modifier.weight(1f)) {
            CodaText(track.title, style = CodaType.CardTitle.copy(fontSize = 15.sp), maxLines = 1)
            CodaText(track.artist.ifBlank { "Nacre" }, style = CodaType.Secondary.copy(fontSize = 13.sp), color = colors.textSecondary, maxLines = 1)
        }
        MiniPlayerButton(CodaIcons.Previous, onClick = { player.previous() })
        Box(Modifier.size(34.dp).clip(CircleShape).tap { player.togglePlayPause() }, contentAlignment = Alignment.Center) {
            CodaIcon(if (player.isPlaying) CodaIcons.Pause else CodaIcons.Play, colors.text, size = 24.dp)
        }
        MiniPlayerButton(CodaIcons.Next, onClick = { player.next() })
    }
}

@Composable
private fun MiniPlayerButton(icon: ImageVector, onClick: () -> Unit) {
    Box(Modifier.size(34.dp).clip(CircleShape).tap(onClick), contentAlignment = Alignment.Center) {
        CodaIcon(icon, CodaTheme.colors.text, size = 19.dp)
    }
}

/** Floating pill tab bar with a soft oval highlight on the selected tab. */
@Composable
fun CodaTabBar(current: CodaTab, onSelect: (CodaTab) -> Unit, modifier: Modifier = Modifier) {
    val colors = CodaTheme.colors
    val shape = RoundedCornerShape(34.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(62.dp)
            .shadow(14.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.22f), spotColor = Color.Black.copy(alpha = 0.22f))
            .clip(shape)
            .background(colors.floatingBar)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CodaTab.entries.forEach { tab ->
            val selected = tab == current
            Box(
                modifier = Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(26.dp)).background(if (selected) colors.accentSoft else Color.Transparent).tap { onSelect(tab) },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    CodaIcon(tab.icon, if (selected) colors.accent else colors.floatingInactive, size = 22.dp)
                    CodaText(tab.label, style = CodaType.TabLabel, color = if (selected) colors.accent else colors.floatingInactive, maxLines = 1)
                }
            }
        }
    }
}

/** Bottom chrome stack: mini player above the tab bar. */
@Composable
fun BottomChrome(
    player: PlayerController,
    currentTab: CodaTab,
    onSelectTab: (CodaTab) -> Unit,
    onOpenPlayer: () -> Unit,
    modifier: Modifier = Modifier,
    showTabs: Boolean = true,
) {
    Column(
        modifier = modifier.fillMaxWidth().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (player.currentTrack != null) {
            MiniPlayer(player, onOpenPlayer)
        }
        if (showTabs) {
            CodaTabBar(currentTab, onSelectTab, Modifier.padding(horizontal = 4.dp))
        }
    }
}

/** Round back button used in pushed detail pages. */
@Composable
fun BackButton(onBack: () -> Unit, modifier: Modifier = Modifier, background: Color? = null, tint: Color = CodaTheme.colors.accent) {
    Box(
        modifier = modifier.size(38.dp).clip(CircleShape).then(if (background != null) Modifier.background(background) else Modifier).tap(onBack),
        contentAlignment = Alignment.Center,
    ) {
        CodaIcon(CodaIcons.ChevronLeft, tint, size = 26.dp)
    }
}

/** Large page title line (iOS large title) with an optional trailing button. */
@Composable
fun LargeTitle(title: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        CodaText(title, style = CodaType.PageTitle, modifier = Modifier.weight(1f), maxLines = 1)
        if (trailing != null) trailing()
    }
}

/** Small square cover card (album, playlist, mix) with two text lines below. */
@Composable
fun CoverCard(
    title: String,
    subtitle: String,
    seed: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    art: androidx.compose.ui.graphics.ImageBitmap? = null,
    glyph: ImageVector? = null,
    glyphSize: Dp = 44.dp,
    badge: String? = null,
    badgeIcon: ImageVector = CodaIcons.Play,
    badgeColor: Color = Color.White,
    background: Color = Color.Transparent,
) {
    val colors = CodaTheme.colors
    Column(modifier.clip(RoundedCornerShape(22.dp)).then(if (background != Color.Transparent) Modifier.background(background) else Modifier).tap(onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            ArtworkImage(art, Modifier.fillMaxSize(), corner = 22.dp, seed = seed, glyph = glyph, glyphSize = glyphSize)
            if (badge != null) {
                Row(
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.42f)).padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CodaIcon(badgeIcon, badgeColor, size = 11.dp)
                    CodaText(badge, style = CodaType.Badge, color = badgeColor, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        CodaText(title, style = CodaType.CardTitle, maxLines = 1, modifier = Modifier.padding(horizontal = 2.dp))
        if (subtitle.isNotEmpty()) {
            Spacer(Modifier.height(2.dp))
            CodaText(subtitle, style = CodaType.Secondary.copy(fontSize = 13.sp), color = colors.textSecondary, maxLines = 1, modifier = Modifier.padding(horizontal = 2.dp))
        }
        Spacer(Modifier.height(4.dp))
    }
}
