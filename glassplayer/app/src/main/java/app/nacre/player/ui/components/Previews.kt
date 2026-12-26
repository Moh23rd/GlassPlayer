package app.nacre.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.nacre.player.ui.design.NacreSpace
import app.nacre.player.ui.design.NacreTheme
import app.nacre.player.ui.design.ProvideNacreTheme
import app.nacre.player.ui.icons.GenIcons

/**
 * Previews for the rebuilt components (spec phase 1): compile-time examples
 * that show every component in its light or dark form with real tokens. They
 * are not reachable in the app.
 */

@Composable
private fun PreviewNacreTheme(dark: Boolean, content: @Composable () -> Unit) {
    val scheme = if (dark) {
        darkColorScheme(background = Color.Black, surface = Color.Black)
    } else {
        lightColorScheme(background = Color.White, surface = Color.White)
    }
    MaterialTheme(colorScheme = scheme) {
        ProvideNacreTheme(dark = dark, amoled = false, content = content)
    }
}

@Preview(name = "Rows light", widthDp = 360, heightDp = 640)
@Composable
private fun AmRowsPreviewLight() {
    PreviewRows(dark = false)
}

@Preview(name = "Rows dark", widthDp = 360, heightDp = 640)
@Composable
private fun AmRowsPreviewDark() {
    PreviewRows(dark = true)
}

@Composable
private fun PreviewRows(dark: Boolean) {
    PreviewNacreTheme(dark = dark) {
        val colors = NacreTheme.colors
        Box(modifier = Modifier.fillMaxSize().background(colors.bg)) {
            Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                AmLargeTitleHeader(
                    title = "Songs",
                    eyebrow = "LIBRARY",
                    subtitle = "312 songs · 21 hours",
                    modifier = Modifier.padding(horizontal = NacreSpace.screenH, vertical = NacreSpace.s),
                )
                AmSongRow(
                    title = "Nacre Theme",
                    artist = "Beta Plus",
                    album = "Test Album",
                    duration = "3:42",
                    isCurrent = true,
                    isPlaying = true,
                    isExplicit = true,
                    isLiked = true,
                    onClick = {},
                    onMoreClick = {},
                )
                AmSongRow(
                    title = "Midnight Drive",
                    artist = "Alpha",
                    album = "Night Mix",
                    duration = "4:05",
                    index = 2,
                    showArtwork = false,
                    onClick = {},
                    onMoreClick = {},
                )
                Spacer(Modifier.height(NacreSpace.l))
                AmGroupCard(
                    header = "Playback",
                    footer = "Applies to all songs.",
                    modifier = Modifier.padding(horizontal = NacreSpace.screenH),
                ) {
                    AmListRow(title = "Crossfade", value = "6 s", showChevron = true, onClick = {})
                    AmGroupDivider()
                    AmListRow(title = "Gapless playback", trailing = { AmSwitch(checked = true, onCheckedChange = {}) })
                    AmGroupDivider()
                    AmListRow(
                        title = "Equaliser",
                        icon = GenIcons.Rounded.Equalizer,
                        iconTint = Color(0xFF2FB865),
                        showChevron = true,
                        onClick = {},
                    )
                }
                Spacer(Modifier.height(NacreSpace.xl))
                AmSectionHeader(
                    title = "Made for You",
                    actionLabel = "See All",
                    onAction = {},
                    modifier = Modifier.padding(horizontal = NacreSpace.screenH),
                )
                Spacer(Modifier.height(NacreSpace.l))
            }
        }
    }
}

@Preview(name = "Top bar and buttons", widthDp = 360, heightDp = 640)
@Composable
private fun AmTopBarPreview() {
    PreviewNacreTheme(dark = true) {
        val colors = NacreTheme.colors
        Box(modifier = Modifier.fillMaxSize().background(colors.bg)) {
            AmGlassScope(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    AmTopBar(
                        title = "Album",
                        collapsed = true,
                        onBack = {},
                        actions = {
                            AmGlassIconButton(
                                icon = GenIcons.Rounded.Share,
                                contentDescription = "Share",
                                onClick = {},
                            )
                        },
                    )
                    Column(modifier = Modifier.padding(NacreSpace.l)) {
                        AmPlaySplit(onPlay = {}, onShuffle = {}, onMore = {})
                        Spacer(Modifier.height(NacreSpace.l))
                        Row(horizontalArrangement = Arrangement.spacedBy(NacreSpace.s)) {
                            AmButton(text = "Filled", onClick = {})
                            AmButton(text = "Tinted", onClick = {}, kind = AmButtonKind.Tinted)
                            AmButton(text = "Plain", onClick = {}, kind = AmButtonKind.Plain)
                        }
                        Spacer(Modifier.height(NacreSpace.m))
                        Row(horizontalArrangement = Arrangement.spacedBy(NacreSpace.s)) {
                            AmChip(text = "All", selected = true, onClick = {})
                            AmChip(text = "Songs", selected = false, onClick = {})
                        }
                    }
                }
            }
        }
    }
}

@Preview(name = "Inputs and playback", widthDp = 360, heightDp = 640)
@Composable
private fun AmInputsAndPlaybackPreview() {
    PreviewNacreTheme(dark = true) {
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF15151A))) {
            AmGlassScope(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(NacreSpace.l),
                    verticalArrangement = Arrangement.spacedBy(NacreSpace.l),
                ) {
                    AmSearchField(query = "beta", onQueryChange = {}, placeholder = "Search songs")
                    AmSegmented(options = listOf("Week", "Month", "Year"), selectedIndex = 1, onSelect = {})
                    AmSlider(value = 0.4f, onValueChange = {}, description = "Volume")
                    Spacer(Modifier.height(NacreSpace.xl))
                    AmScrubber(
                        position = 0.35f,
                        onSeek = {},
                        elapsed = "1:12",
                        remaining = "-2:05",
                        onStage = true,
                    )
                    Spacer(Modifier.height(NacreSpace.s))
                    AmTransport(isPlaying = true, onPlayPause = {}, onPrevious = {}, onNext = {})
                    Spacer(Modifier.height(NacreSpace.xl))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(NacreSpace.l),
                    ) {
                        AmBars()
                        AmBars(animating = false)
                        AmProgressLine(
                            progress = 0.6f,
                            modifier = Modifier.width(120.dp),
                            track = Color.White.copy(alpha = 0.2f),
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "Sheet", widthDp = 360, heightDp = 640)
@Composable
private fun AmSheetPreview() {
    PreviewNacreTheme(dark = true) {
        Box(modifier = Modifier.fillMaxSize().background(NacreTheme.colors.bg)) {
            AmGlassScope(modifier = Modifier.fillMaxSize()) {
                AmSheet(onDismissRequest = {}, detent = AmSheetDetent.Medium) {
                    AmSheetHeader(
                        title = "Sleep Timer",
                        subtitle = "Stops playback when the time ends",
                        onClose = {},
                    )
                    AmSheetActionRow(
                        label = "15 minutes",
                        onClick = {},
                        icon = GenIcons.Rounded.Bedtime,
                        trailingText = "On",
                    )
                    AmSheetActionRow(label = "30 minutes", onClick = {}, icon = GenIcons.Rounded.Bedtime)
                    AmGroupDivider()
                    AmSheetActionRow(
                        label = "Cancel timer",
                        onClick = {},
                        icon = GenIcons.Rounded.Close,
                        destructive = true,
                        showChevron = false,
                    )
                }
            }
        }
    }
}

@Preview(name = "Context menu", widthDp = 360, heightDp = 640)
@Composable
private fun AmContextMenuPreview() {
    PreviewNacreTheme(dark = true) {
        Box(modifier = Modifier.fillMaxSize().background(NacreTheme.colors.bg)) {
            AmGlassScope(modifier = Modifier.fillMaxSize()) {
                AmContextMenu(
                    visible = true,
                    onDismissRequest = {},
                    items = listOf(
                        AmContextItem(label = "Play Next", icon = GenIcons.Rounded.PlaylistAdd, onClick = {}, group = 0),
                        AmContextItem(label = "Add to Queue", icon = GenIcons.Rounded.ListMusic, onClick = {}, group = 0),
                        AmContextItem(label = "Like", icon = GenIcons.Rounded.FavoriteBorder, onClick = {}, group = 1),
                        AmContextItem(label = "Share", icon = GenIcons.Rounded.Share, onClick = {}, group = 1),
                        AmContextItem(label = "Remove", icon = GenIcons.Rounded.DeleteOutline, onClick = {}, destructive = true, group = 2),
                    ),
                    header = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(NacreSpace.m),
                        ) {
                            AmArtwork(bitmap = null, modifier = Modifier.size(40.dp), cornerRadius = 6.dp)
                            Column {
                                Text("Nacre Theme", style = NacreTheme.type.subheadEmphasized, color = NacreTheme.colors.label)
                                Text("Beta Plus", style = NacreTheme.type.footnote, color = NacreTheme.colors.label2)
                            }
                        }
                    },
                )
            }
        }
    }
}

@Preview(name = "Tiles light", widthDp = 360, heightDp = 720)
@Composable
private fun AmTilesPreview() {
    PreviewNacreTheme(dark = false) {
        Box(modifier = Modifier.fillMaxSize().background(NacreTheme.colors.bg)) {
            Column(modifier = Modifier.fillMaxSize()) {
                AmSectionHeader(
                    title = "Recently Added",
                    actionLabel = "See All",
                    onAction = {},
                    modifier = Modifier.padding(horizontal = NacreSpace.screenH, vertical = NacreSpace.m),
                )
                AmCarousel {
                    items(count = 4) { index ->
                        AmArtworkTile(
                            title = "Album $index",
                            subtitle = "Artist $index",
                            size = 152.dp,
                            isCurrent = index == 0,
                            onClick = {},
                        )
                    }
                }
                Spacer(Modifier.height(NacreSpace.l))
                AmGrid(modifier = Modifier.height(230.dp)) {
                    items(count = 2) { index ->
                        AmArtworkTile(title = "Grid album $index", subtitle = "Artist", onClick = {})
                    }
                }
                Spacer(Modifier.height(NacreSpace.l))
                AmEmptyState(
                    icon = GenIcons.Rounded.LibraryMusic,
                    title = "No results",
                    message = "Check the spelling or try a different word.",
                    modifier = Modifier.weight(1f),
                )
                AmSnackbarHost(
                    message = AmSnackbarMessage("Added to Liked Songs", actionLabel = "Undo"),
                    onDismiss = {},
                    modifier = Modifier.fillMaxWidth().padding(bottom = NacreSpace.l),
                )
            }
        }
    }
}
