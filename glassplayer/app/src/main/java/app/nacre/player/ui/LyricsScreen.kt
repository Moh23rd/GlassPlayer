package app.nacre.player.ui

import app.nacre.player.ui.icons.Lucide as Icons

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nacre.player.library.LibraryCache
import app.nacre.player.lyrics.ExternalLyricsStore
import app.nacre.player.lyrics.ImportedLyricsStore
import app.nacre.player.lyrics.LyricLine
import app.nacre.player.lyrics.Lyrics
import app.nacre.player.lyrics.LyricsDisplaySettings
import app.nacre.player.lyrics.LyricsFolderScanner
import app.nacre.player.lyrics.LyricsHighlightStyle
import app.nacre.player.lyrics.LyricsParser
import app.nacre.player.lyrics.LyricsSource
import app.nacre.player.player.PlayerController
import app.nacre.player.settings.AppSettings
import app.nacre.player.share.ShareCardKind
import app.nacre.player.ux.HapticKind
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
 * The layout matches Now Playing: a glass back button and a "•••" button at
 * the top (the same menu, plus "Edit lyrics", which opens
 * [LyricsEditorSheet], and the lyrics share card), the artist and scrolling
 * title, the lyrics, and the same seek line, Previous / Play/Pause / Next
 * row and bottom dock. In immersive mode the top bar, the title, the seek
 * line, the transport and the dock all hide while a song plays; a tap on
 * the lyrics brings them back. A song with no lyrics offers to import a
 * local file or search the chosen lyrics folder. Tapping a line seeks to it.
 */
@Composable
fun LyricsScreen(
    controller: PlayerController,
    onBack: () -> Unit,
    onOpenArtist: ((String) -> Unit)? = null,
) {
    val track = controller.currentTrack ?: return
    val context = LocalContext.current
    val notify = rememberNotifier()
    val scope = rememberCoroutineScope()
    ImportedLyricsStore.ensureLoaded(context)
    val imported = ImportedLyricsStore.lyrics[track.id]
    val settings = AppSettings.lyricsDisplayState
    val folderUri = AppSettings.lrcFolderUriState
    val reduced = rememberReducedMotion()

    var lyrics by remember(track.id) { mutableStateOf<Lyrics?>(null) }
    var loading by remember(track.id) { mutableStateOf(true) }
    var reloadTick by remember(track.id) { mutableIntStateOf(0) }
    var scanningFolder by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    val revealRecorder = remember { MutableInteractionSource() }

    // The same artwork colours and tool states as Now Playing: the blurred
    // backdrop, transport, dock, top bar, menu and sheets all read them.
    val colours = rememberNowPlayingColours(track)
    val state = rememberNowControlState(controller, track)
    val overlays = rememberNowOverlays()
    val menuAnchor = remember { NowMenuAnchor() }
    val haptics = rememberAppHaptics()

    // Back closes the menu or the sheet first; with none open, the shell's own
    // back handler returns to Now Playing.
    BackHandler(enabled = overlays.anyOpen) { overlays.closeTop() }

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
    LaunchedEffect(track.id) {
        listState.scrollToItem(0)
    }
    LaunchedEffect(active, shown, settings.backgroundVocals) {
        val position = active?.let { lineIndexes.indexOf(it) } ?: -1
        if (position >= 0 && shown?.synced == true) {
            val target = (position - 2).coerceAtLeast(0)
            if (reduced) listState.scrollToItem(target) else listState.animateScrollToItem(target)
        }
    }

    // Immersive mode: hide the controls while a song plays, after the chosen delay.
    LaunchedEffect(settings.immersiveMode, settings.autoHideDelaySec, controller.isPlaying, controlsVisible, track.id) {
        if (settings.immersiveMode && controlsVisible && controller.isPlaying && settings.autoHideDelaySec > 0) {
            delay(settings.autoHideDelaySec * 1000L)
            controlsVisible = false
        }
    }
    // A new song brings the controls back, unless a sheet is open over them:
    // glass draws in the order its nodes attach, so chrome that attaches
    // while a sheet is open would draw over the sheet.
    LaunchedEffect(track.id) {
        if (!overlays.anyOpen) controlsVisible = true
    }
    val chromeVisible = !settings.immersiveMode || controlsVisible
    val chromeEnter = fadeIn(NacreTween.enter(reduced))
    val chromeExit = fadeOut(NacreTween.exit(reduced))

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
        val host = remember(this, colours) { GlassSheetHost(this, colours) }
        CompositionLocalProvider(LocalGlassSheetHost provides host) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { menuAnchor.onRootPositioned(it) },
        ) {
            // The artwork, blurred deeply so the lyrics stay easy to read.
            NowBlurredBackdrop(track = track, colours = colours)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars),
            ) {
                // Top bar: the glass back button and the "•••" button, tinted
                // with the artwork like the play pill, the menu and the
                // sheets. Hidden in immersive mode.
                AnimatedVisibility(visible = chromeVisible, enter = chromeEnter, exit = chromeExit) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NowGlassIconButton(
                            colours = colours,
                            onClick = onBack,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                modifier = Modifier.size(NacreIconSize.medium),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Box(
                            modifier = Modifier.onGloballyPositioned { menuAnchor.onButtonPositioned(it) },
                        ) {
                            NowGlassIconButton(
                                colours = colours,
                                onClick = { overlays.menu = true },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreHorizontal,
                                    contentDescription = "More actions",
                                    modifier = Modifier.size(NacreIconSize.medium),
                                )
                            }
                        }
                    }
                }

                // Artist and bold scrolling title, aligned like Now Playing.
                AnimatedVisibility(visible = chromeVisible, enter = chromeEnter, exit = chromeExit) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    ) {
                        if (onOpenArtist != null) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { onOpenArtist(track.artist) }
                                    .padding(end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.82f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ChevronRight,
                                    contentDescription = "Open artist",
                                    tint = Color.White.copy(alpha = 0.62f),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        } else {
                            Text(
                                text = track.artist,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.74f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        MarqueeText(
                            text = track.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (imported != null) {
                            Text(
                                text = "Imported or edited lyrics",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.62f),
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))

                // With the controls hidden, a tap anywhere on the lyrics area
                // (empty space, the hint, or a no-lyrics message) brings them back.
                val revealTap = if (settings.immersiveMode && !controlsVisible) {
                    Modifier.clickable(
                        interactionSource = revealRecorder,
                        indication = null,
                    ) { controlsVisible = true }
                } else {
                    Modifier
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .then(revealTap),
                ) {
                    when {
                        loading -> NacreLoading(
                            message = "Finding lyrics…",
                            tint = Color.White,
                            modifier = Modifier.align(Alignment.Center),
                        )

                        shown == null -> NoLyrics(
                            hasFolder = folderUri.isNotBlank(),
                            searching = scanningFolder,
                            onImport = { importer.launch(arrayOf("*/*")) },
                            onSearchFolder = searchFolder,
                            modifier = Modifier.fillMaxSize(),
                        )

                        else -> {
                            val agents = shown.agents
                            val duet = settings.duetLayout && shown.synced && agents.size >= 2
                            Box(modifier = Modifier.fillMaxSize()) {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(
                                        start = 24.dp,
                                        end = 24.dp,
                                        top = 12.dp,
                                        bottom = 16.dp,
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
                            // Softens the lyric line that scrolls past the bottom
                            // of the list, so it fades out instead of being cut at
                            // the seek bar. It leaves with the controls.
                            androidx.compose.animation.AnimatedVisibility(
                                visible = chromeVisible,
                                enter = chromeEnter,
                                exit = chromeExit,
                                modifier = Modifier.align(Alignment.BottomCenter),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color.Transparent, colours.base.copy(alpha = 0.85f)),
                                            ),
                                        ),
                                )
                            }
                            }
                        }
                    }
                }

                // The bottom controls, the same as Now Playing: the seek line
                // with its times, Previous, Play/Pause and Next over the glass
                // dock. Every control on this screen, the ellipsis, the title
                // and the seek line included, hides in immersive mode.
                AnimatedVisibility(visible = chromeVisible, enter = chromeEnter, exit = chromeExit) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(Modifier.height(8.dp))
                        NowSeekBar(
                            positionMs = controller.positionMs,
                            durationMs = controller.durationMs,
                            onSeekFraction = { fraction ->
                                controller.seekToFraction(fraction)
                                haptics(HapticKind.Tick)
                            },
                        )
                        Spacer(Modifier.height(22.dp))
                        NowTransport(
                            playing = controller.isPlaying,
                            colours = colours,
                            onPrevious = {
                                haptics(HapticKind.Tick)
                                controller.previous()
                            },
                            onPlayPause = {
                                haptics(HapticKind.Tick)
                                controller.togglePlayPause()
                            },
                            onNext = {
                                haptics(HapticKind.Tick)
                                controller.next()
                            },
                        )
                        Spacer(Modifier.height(22.dp))
                        NowDock(
                            colours = colours,
                            speedActive = state.speedChanged,
                            outputActive = state.outputPinned,
                            sleepActive = state.sleepTimerActive,
                            lyricsActive = true,
                            onSpeed = { overlays.speed = true },
                            onLyrics = onBack,
                            onOutput = { overlays.output = true },
                            onQueue = { overlays.queue = true },
                            onSleep = { overlays.sleepTimer = true },
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }

            // The hint fades in only after the controls have gone, so the two
            // never draw over each other.
            AnimatedVisibility(
                visible = settings.immersiveMode && !controlsVisible,
                enter = fadeIn(
                    tween(
                        durationMillis = NacreTime.Short,
                        delayMillis = if (reduced) 0 else NacreTime.Short,
                    ),
                ),
                exit = fadeOut(NacreTween.exit(reduced)),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Text(
                    text = "Tap the lyrics to show the controls",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.55f),
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(bottom = 20.dp),
                )
            }

            NowMenu(
                overlays = overlays,
                state = state,
                colours = colours,
                anchor = menuAnchor.rect,
                controller = controller,
                haptics = haptics,
                onEditLyrics = { overlays.lyricsEditor = true },
            )

            // The frosted sheets live in this screen's glass scope too; the
            // share sheet starts on the lyrics card.
            NowSheets(
                overlays = overlays,
                controller = controller,
                track = track,
                shareKind = ShareCardKind.Lyrics,
                activeLyricLine = active,
            )
        }
        }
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
        isBackground && !isActive -> MaterialTheme.typography.bodyMedium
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
    val targetColor = when {
        !synced -> Color.White.copy(alpha = if (isBackground) 0.6f else 0.88f)
        isActive && wordsHighlighted -> Color.White.copy(alpha = 0.66f)
        isActive -> highlightColor
        isBackground -> Color.White.copy(alpha = 0.38f)
        else -> Color.White.copy(alpha = 0.55f)
    }
    val reduced = rememberReducedMotion()
    val color by animateColorAsState(
        targetValue = targetColor,
        animationSpec = NacreTween.colour(reduced),
        label = "lyricsColor",
    )
    // The active line lifts to the title size with a soft spring instead of
    // jumping there. Every synced line keeps the same slot height, so a line
    // change is a smooth swell and never a layout jump.
    val titleEmphasis = MaterialTheme.typography.titleLarge.fontSize.value /
        MaterialTheme.typography.bodyLarge.fontSize.value
    val emphasis by animateFloatAsState(
        targetValue = if (isActive) titleEmphasis.coerceAtLeast(1f) else 1f,
        animationSpec = NacreSpring.gentle(reduced),
        label = "lyricsEmphasis",
    )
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
    val blurRadius by animateDpAsState(
        targetValue = blurTarget.dp,
        animationSpec = NacreTween.blend(reduced),
        label = "lyricsBlur",
    )

    Text(
        text = text,
        style = style,
        color = color,
        fontWeight = if (isActive) FontWeight.SemiBold else null,
        fontStyle = if (isBackground && !isActive) FontStyle.Italic else null,
        textAlign = textAlign,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .graphicsLayer {
                scaleX = emphasis
                scaleY = emphasis
            }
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
    Box(
        modifier = modifier
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(Color.White.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lyrics,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(NacreIconSize.hero),
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = "No lyrics for this song",
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Nacre reads lyrics embedded in the audio file, .lrc and .ttml files from your lyrics " +
                    "folder, and text you import or edit. Server lyrics and online lookups stay off: nothing leaves " +
                    "your phone.",
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.80f),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))
            Button(onClick = onImport, shape = RoundedCornerShape(12.dp)) {
                Text("Import lyrics file", maxLines = 2, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(10.dp))
            FilledTonalButton(
                onClick = onSearchFolder,
                enabled = hasFolder && !searching,
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(
                    text = if (searching) "Searching lyrics folder…" else "Search lyrics folder",
                    maxLines = 2,
                    textAlign = TextAlign.Center,
                )
            }
            if (!hasFolder) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Choose a lyrics folder in Settings → Library → Lyrics files to search it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.74f),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
