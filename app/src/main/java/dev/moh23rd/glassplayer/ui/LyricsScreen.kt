package dev.moh23rd.glassplayer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.lyrics.Lyrics
import dev.moh23rd.glassplayer.lyrics.LyricsParser
import dev.moh23rd.glassplayer.library.LibraryCache
import dev.moh23rd.glassplayer.lyrics.LyricsSource
import dev.moh23rd.glassplayer.player.PlayerController
import dev.moh23rd.glassplayer.share.ShareCardKind
import dev.supergooey.materialglass.components.GlassHorizontalFloatingToolbar
import dev.supergooey.materialglass.components.GlassToolbarItem
import dev.supergooey.materialglass.glass.GlassScope
import kotlinx.coroutines.delay

/**
 * Lyrics for the current track, over the same blurred album art as Now Playing.
 *
 * The lyrics are read from the tags embedded in the audio file. When the file
 * has none, the `.lrc` file matched from the lyrics folder chosen in
 * Settings → Library → Lyrics files is used (see [LyricsSource]). Timed lines
 * (LRC) follow playback: the active line is bright and bold, the list scrolls
 * to keep it in view, and tapping a line seeks to it. Plain lyrics show as
 * left-aligned text. The share button in the top bar opens [ShareCardSheet] to
 * save a lyrics image (up to six lines around the active line) as a PNG.
 */
@Composable
fun LyricsScreen(controller: PlayerController, onBack: () -> Unit) {
    val track = controller.currentTrack ?: return
    val context = LocalContext.current
    var lyrics by remember(track.id) { mutableStateOf<Lyrics?>(null) }
    var loading by remember(track.id) { mutableStateOf(true) }
    var showShare by remember { mutableStateOf(false) }

    LaunchedEffect(track.id) {
        loading = true
        lyrics = LyricsSource.load(context, track)
        loading = false
    }

    // The player doesn't push its position; read it while this screen is visible.
    LaunchedEffect(controller) {
        while (true) {
            controller.refreshProgress()
            delay(200L)
        }
    }

    val shown = lyrics
    val active = if (shown?.synced == true) {
        LyricsParser.activeLineIndex(shown.lines, controller.positionMs)
    } else {
        null
    }
    val listState = rememberLazyListState()
    LaunchedEffect(active, shown) {
        if (active != null && shown?.synced == true) {
            listState.animateScrollToItem((active - 2).coerceAtLeast(0))
        }
    }

    GlassScope(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            AlbumBackdrop(track)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars),
            ) {
                // Room for the floating toolbar above.
                Spacer(Modifier.height(104.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.height(12.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    when {
                        loading -> CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.Center),
                            color = Color.White,
                        )

                        shown == null -> NoLyrics(modifier = Modifier.align(Alignment.Center))

                        else -> LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 48.dp),
                            verticalArrangement = Arrangement.spacedBy(if (shown.synced) 4.dp else 10.dp),
                        ) {
                            itemsIndexed(shown.lines) { index, line ->
                                val isActive = shown.synced && index == active
                                val time = line.timeMs
                                Text(
                                    text = line.text,
                                    style = if (isActive) {
                                        MaterialTheme.typography.titleLarge
                                    } else {
                                        MaterialTheme.typography.bodyLarge
                                    },
                                    color = when {
                                        !shown.synced -> Color.White.copy(alpha = 0.88f)
                                        isActive -> Color.White
                                        else -> Color.White.copy(alpha = 0.55f)
                                    },
                                    fontWeight = if (isActive) FontWeight.SemiBold else null,
                                    textAlign = if (shown.synced) TextAlign.Center else TextAlign.Start,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .then(
                                            if (time != null) {
                                                Modifier.clickable { controller.seekTo(time) }
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }

            // The top bar: back FAB and the title.
            GlassHorizontalFloatingToolbar(
                showFab = true,
                onFabClick = onBack,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 8.dp),
                fabIcon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        modifier = Modifier.fillMaxSize(),
                    )
                },
            ) {
                Text(
                    text = "Lyrics",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 20.dp, end = 4.dp),
                )
                GlassToolbarItem(
                    selected = false,
                    onClick = { showShare = true },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share lyrics card",
                    )
                }
            }
        }
    }

    if (showShare) {
        ShareCardSheet(
            tracks = LibraryCache.tracks,
            initialKind = ShareCardKind.Lyrics,
            track = track,
            onDismiss = { showShare = false },
        )
    }
}

@Composable
private fun NoLyrics(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Lyrics,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.72f),
            modifier = Modifier.size(64.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "No lyrics for this song",
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Glass Player reads lyrics embedded in the audio file, and .lrc files from the lyrics " +
                "folder you choose in Settings → Library → Lyrics files. This song has none.",
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = 0.75f),
            textAlign = TextAlign.Center,
        )
    }
}
