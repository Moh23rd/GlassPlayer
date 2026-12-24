package dev.moh23rd.glassplayer.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.library.LibraryCache
import dev.moh23rd.glassplayer.lyrics.ExternalLyricsStore
import dev.moh23rd.glassplayer.lyrics.ImportedLyricsStore
import dev.moh23rd.glassplayer.lyrics.LyricLine
import dev.moh23rd.glassplayer.lyrics.Lyrics
import dev.moh23rd.glassplayer.lyrics.LyricsDisplaySettings
import dev.moh23rd.glassplayer.lyrics.LyricsFolderScanner
import dev.moh23rd.glassplayer.lyrics.LyricsHighlightStyle
import dev.moh23rd.glassplayer.lyrics.LyricsParser
import dev.moh23rd.glassplayer.lyrics.LyricsSource
import dev.moh23rd.glassplayer.player.PlayerController
import dev.moh23rd.glassplayer.settings.AppSettings
import dev.moh23rd.glassplayer.share.ShareCardKind
import dev.supergooey.materialglass.components.GlassHorizontalFloatingToolbar
import dev.supergooey.materialglass.components.GlassToolbarItem
import dev.supergooey.materialglass.glass.GlassScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Lyrics for the current track, over the same blurred album art as Now Playing.
 *
 * The lyrics come from [LyricsSource]: text imported or edited on this phone
 * first, then the lyrics embedded in the audio file's tags, then the `.lrc`
 * or `.ttml` file matched from the lyrics folder chosen in Settings → Library
 * → Lyrics files. Server lyrics and online lookups stay off.
 *
 * Display (Settings → Appearance → Lyrics): timed lines follow playback and
 * the active line is bright and bold, glows or takes the theme colour; word
 * timings from TTML or enhanced LRC fill the words in as they are sung (with
 * an optional glow); duet lines from two singers sit on the left and right;
 * background vocals show smaller and dimmer; lines far from the active line
 * blur out; the font size and all of these are saved choices. Tapping a line
 * seeks to it. In immersive mode the controls hide while a song plays after
 * the chosen delay; tap the lyrics to show them again.
 *
 * The top bar has the edit button (opens [LyricsEditorSheet]: import, edit
 * text and timings, sync offset, search, copy, reset, save) and the share
 * button (opens [ShareCardSheet] for a lyrics image). When a song has no
 * lyrics, the screen offers to import a local file or search the chosen
 * lyrics folder. Tapping a line seeks to it.
 */
@Composable
fun LyricsScreen(controller: PlayerController, onBack: () -> Unit) {
    val track = controller.currentTrack ?: return
    val context = LocalContext.current
    val notify = rememberNotifier()
    val scope = rememberCoroutineScope()
    ImportedLyricsStore.ensureLoaded(context)
    val imported = ImportedLyricsStore.lyrics[track.id]
    val settings = AppSettings.lyricsDisplayState
    val folderUri = AppSettings.lrcFolderUriState

    var lyrics by remember(track.id) { mutableStateOf<Lyrics?>(null) }
    var loading by remember(track.id) { mutableStateOf(true) }
    var showShare by remember { mutableStateOf(false) }
    var showEditor by remember { mutableStateOf(false) }
    var reloadTick by remember(track.id) { mutableIntStateOf(0) }
    var scanningFolder by remember { mutableStateOf(false) }
    var controlsVisible by remember(track.id) { mutableStateOf(true) }

    LaunchedEffect(track.id, imported, reloadTick) {
        loading = true
        lyrics = LyricsSource.load(context, track)
        loading = false
    }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = readLyricsDocument(context, uri)?.trim()
                if (raw.isNullOrEmpty() || LyricsParser.parse(raw) == null) {
                    notify("No lyrics found in that file")
                } else {
                    ImportedLyricsStore.save(context, track.id, raw)
                    notify("Lyrics imported")
                }
            }
        }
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
    val lineIndexes = remember(shown, settings.backgroundVocals) {
        shown?.lines?.indices?.filter { !shown.lines[it].background || settings.backgroundVocals }.orEmpty()
    }
    val listState = rememberLazyListState()
    LaunchedEffect(active, shown, settings.backgroundVocals) {
        val position = active?.let { lineIndexes.indexOf(it) } ?: -1
        if (position >= 0 && shown?.synced == true) {
            listState.animateScrollToItem((position - 2).coerceAtLeast(0))
        }
    }

    // Immersive mode: hide the controls while a song plays, after the chosen delay.
    LaunchedEffect(settings.immersiveMode, settings.autoHideDelaySec, controller.isPlaying, controlsVisible, track.id) {
        if (settings.immersiveMode && controlsVisible && controller.isPlaying && settings.autoHideDelaySec > 0) {
            delay(settings.autoHideDelaySec * 1000L)
            controlsVisible = false
        }
    }
    val chromeVisible = !settings.immersiveMode || controlsVisible

    val searchFolder: () -> Unit = {
        if (folderUri.isNotBlank() && !scanningFolder) {
            scope.launch {
                scanningFolder = true
                val matched = LyricsFolderScanner.scan(context, folderUri, LibraryCache.tracks)
                scanningFolder = false
                reloadTick++
                if (!ExternalLyricsStore.scanned) {
                    notify("Could not read the lyrics folder")
                } else if (matched == 0) {
                    notify("No lyrics file matched a song")
                }
            }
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
                // Room for the floating toolbar above; less when immersive mode hides it.
                Spacer(Modifier.height(if (chromeVisible) 104.dp else 28.dp))

                AnimatedVisibility(visible = chromeVisible) {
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
                        if (imported != null) {
                            Text(
                                text = "Imported or edited lyrics",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.62f),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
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

                        shown == null -> NoLyrics(
                            hasFolder = folderUri.isNotBlank(),
                            searching = scanningFolder,
                            onImport = { importer.launch(arrayOf("*/*")) },
                            onSearchFolder = searchFolder,
                            modifier = Modifier.align(Alignment.Center),
                        )

                        else -> {
                            val agents = shown.agents
                            val duet = settings.duetLayout && shown.synced && agents.size >= 2
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = 24.dp,
                                    end = 24.dp,
                                    top = 16.dp,
                                    bottom = 48.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(if (shown.synced) 4.dp else 10.dp),
                            ) {
                                itemsIndexed(lineIndexes, key = { _, original -> original }) { _, original ->
                                    val line = shown.lines[original]
                                    LyricsLineRow(
                                        line = line,
                                        originalIndex = original,
                                        activeIndex = active,
                                        synced = shown.synced,
                                        wordSynced = shown.wordSynced,
                                        duet = duet,
                                        agents = agents,
                                        positionMs = controller.positionMs,
                                        settings = settings,
                                        controlsHidden = settings.immersiveMode && !controlsVisible,
                                        onTap = {
                                            if (settings.immersiveMode && !controlsVisible) {
                                                controlsVisible = true
                                            } else if (line.timeMs != null) {
                                                controller.seekTo(line.timeMs)
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (settings.immersiveMode && !controlsVisible) {
                Text(
                    text = "Tap the lyrics to show the controls",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.55f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(bottom = 20.dp),
                )
            }

            // The top bar: back FAB, title, edit and share.
            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                GlassHorizontalFloatingToolbar(
                    showFab = true,
                    onFabClick = onBack,
                    modifier = Modifier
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
                        modifier = Modifier.padding(start = 20.dp, end = 2.dp),
                    )
                    GlassToolbarItem(
                        selected = false,
                        onClick = { showEditor = true },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit lyrics",
                        )
                    }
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
    }

    if (showEditor) {
        LyricsEditorSheet(
            controller = controller,
            track = track,
            onDismiss = { showEditor = false },
        )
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

/** One lyric line with the display settings applied: highlight, words, duet side, background, blur. */
@Composable
private fun LyricsLineRow(
    line: LyricLine,
    originalIndex: Int,
    activeIndex: Int?,
    synced: Boolean,
    wordSynced: Boolean,
    duet: Boolean,
    agents: List<String>,
    positionMs: Long,
    settings: LyricsDisplaySettings,
    controlsHidden: Boolean,
    onTap: () -> Unit,
) {
    val isActive = synced && originalIndex == activeIndex
    val isBackground = line.background
    val accent = MaterialTheme.colorScheme.primary
    val highlightColor = when (settings.highlightStyle) {
        LyricsHighlightStyle.Accent -> lerp(Color.White, accent, 0.55f)
        else -> Color.White
    }
    val lineGlow = settings.highlightStyle == LyricsHighlightStyle.Glow
    val wordIndex = if (isActive && wordSynced && line.words.isNotEmpty()) {
        LyricsParser.activeWordIndex(line, positionMs)
    } else {
        null
    }
    val wordsHighlighted = isActive && settings.wordHighlight && line.words.isNotEmpty() && wordIndex != null
    val text = lyricAnnotatedText(
        line = line,
        active = isActive,
        wordIndex = wordIndex,
        wordHighlight = settings.wordHighlight,
        wordGlow = settings.wordGlow,
        activeGlow = lineGlow,
        highlightColor = highlightColor,
    )
    val scale = settings.fontSize.scale
    val baseStyle = when {
        isActive -> MaterialTheme.typography.titleLarge
        isBackground -> MaterialTheme.typography.bodyMedium
        else -> MaterialTheme.typography.bodyLarge
    }
    val style = baseStyle.copy(
        fontSize = baseStyle.fontSize * scale,
        shadow = if (isActive && !wordsHighlighted && (lineGlow || (settings.wordHighlight && line.words.isNotEmpty()))) {
            Shadow(color = highlightColor.copy(alpha = 0.9f), blurRadius = 18f)
        } else {
            null
        },
    )
    val color = when {
        !synced -> Color.White.copy(alpha = if (isBackground) 0.6f else 0.88f)
        isActive && wordsHighlighted -> Color.White.copy(alpha = 0.66f)
        isActive -> highlightColor
        isBackground -> Color.White.copy(alpha = 0.38f)
        else -> Color.White.copy(alpha = 0.55f)
    }
    val textAlign = when {
        !synced -> TextAlign.Start
        isBackground -> TextAlign.Center
        !duet -> TextAlign.Center
        else -> when (agents.indexOf(line.agent)) {
            0 -> TextAlign.Start
            1 -> TextAlign.End
            else -> TextAlign.Center
        }
    }

    val distance = if (synced && activeIndex != null) abs(originalIndex - activeIndex) else 0
    val blurTarget = if (settings.animatedBlur && synced && activeIndex != null && distance > 1) {
        minOf(distance - 1, 3) * 1.1f
    } else {
        0f
    }
    val blurRadius by animateDpAsState(targetValue = blurTarget.dp, label = "lyricsBlur")

    Text(
        text = text,
        style = style,
        color = color,
        fontWeight = if (isActive) FontWeight.SemiBold else null,
        fontStyle = if (isBackground) FontStyle.Italic else null,
        textAlign = textAlign,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(if (blurRadius > 0.dp) Modifier.blur(blurRadius) else Modifier)
            .clickable(onClick = onTap)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    )
}

/**
 * The line text with word-by-word styling. On the active line of a word-timed
 * lyric, every word already sung is bright and bold (and glows when glow is
 * on); the word being sung gets the stronger glow. Untimed lines just show
 * their text.
 */
private fun lyricAnnotatedText(
    line: LyricLine,
    active: Boolean,
    wordIndex: Int?,
    wordHighlight: Boolean,
    wordGlow: Boolean,
    activeGlow: Boolean,
    highlightColor: Color,
): AnnotatedString {
    if (!active || !wordHighlight || line.words.isEmpty() || wordIndex == null) {
        return AnnotatedString(line.text)
    }
    val body = line.text
    val spans = mutableListOf<AnnotatedString.Range<SpanStyle>>()
    var from = 0
    line.words.forEachIndexed { index, word ->
        if (word.text.isEmpty()) return@forEachIndexed
        val found = body.indexOf(word.text, from).takeIf { it >= 0 } ?: body.indexOf(word.text)
        if (found < 0) return@forEachIndexed
        val end = (found + word.text.length).coerceAtMost(body.length)
        from = end
        if (index <= wordIndex) {
            val current = index == wordIndex
            val glow = wordGlow || activeGlow
            val style = SpanStyle(
                color = highlightColor,
                fontWeight = FontWeight.SemiBold,
                shadow = if (glow) {
                    Shadow(
                        color = highlightColor.copy(alpha = 0.9f),
                        blurRadius = if (current) 24f else 12f,
                    )
                } else {
                    null
                },
            )
            spans += AnnotatedString.Range(style, found, end)
        }
    }
    return AnnotatedString(text = body, spanStyles = spans)
}

@Composable
private fun NoLyrics(
    hasFolder: Boolean,
    searching: Boolean,
    onImport: () -> Unit,
    onSearchFolder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 28.dp),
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
            text = "Glass Player reads lyrics embedded in the audio file, .lrc and .ttml files from your lyrics " +
                "folder, and text you import or edit. Server lyrics and online lookups stay off: nothing leaves " +
                "your phone.",
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = 0.75f),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onImport) {
            Text("Import lyrics file")
        }
        Spacer(Modifier.height(8.dp))
        FilledTonalButton(onClick = onSearchFolder, enabled = hasFolder && !searching) {
            Text(if (searching) "Searching lyrics folder…" else "Search lyrics folder")
        }
        if (!hasFolder) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Choose a lyrics folder in Settings → Library → Lyrics files to search it.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.68f),
                textAlign = TextAlign.Center,
            )
        }
    }
}
