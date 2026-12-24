package dev.moh23rd.glassplayer

import dev.moh23rd.glassplayer.data.Track
import dev.moh23rd.glassplayer.mixes.RadioSeed
import dev.moh23rd.glassplayer.ux.AudioFileInfo
import dev.moh23rd.glassplayer.ux.DEFAULT_NOW_PLAYING_ACTIONS
import dev.moh23rd.glassplayer.ux.HapticKind
import dev.moh23rd.glassplayer.ux.InterfaceScale
import dev.moh23rd.glassplayer.ux.MiniPlayerProgressStyle
import dev.moh23rd.glassplayer.ux.NavBarCorner
import dev.moh23rd.glassplayer.ux.NavLayout
import dev.moh23rd.glassplayer.ux.NowPlayingAction
import dev.moh23rd.glassplayer.ux.PlayPauseShape
import dev.moh23rd.glassplayer.ux.RowSwipeAction
import dev.moh23rd.glassplayer.ux.SeekBarStyle
import dev.moh23rd.glassplayer.ux.SkipDirection
import dev.moh23rd.glassplayer.ux.SongTapAction
import dev.moh23rd.glassplayer.ux.UxSettings
import dev.moh23rd.glassplayer.ux.WaveformBuilder
import dev.moh23rd.glassplayer.ux.albumCarouselAlbums
import dev.moh23rd.glassplayer.ux.bitDepthLabel
import dev.moh23rd.glassplayer.ux.bitrateLabel
import dev.moh23rd.glassplayer.ux.carouselPageFor
import dev.moh23rd.glassplayer.ux.channelsLabel
import dev.moh23rd.glassplayer.ux.codecLabel
import dev.moh23rd.glassplayer.ux.decodeUxSettings
import dev.moh23rd.glassplayer.ux.encodeUxSettings
import dev.moh23rd.glassplayer.ux.fallbackWaveform
import dev.moh23rd.glassplayer.ux.fileInfoRows
import dev.moh23rd.glassplayer.ux.filePathLabel
import dev.moh23rd.glassplayer.ux.fileSizeLabel
import dev.moh23rd.glassplayer.ux.isOtherAlbumPage
import dev.moh23rd.glassplayer.ux.isSplitLayout
import dev.moh23rd.glassplayer.ux.moveNowPlayingAction
import dev.moh23rd.glassplayer.ux.outputChipLabel
import dev.moh23rd.glassplayer.ux.qualityLabel
import dev.moh23rd.glassplayer.ux.resolveNavLayout
import dev.moh23rd.glassplayer.ux.rowSwipeAction
import dev.moh23rd.glassplayer.ux.sampleRateLabel
import dev.moh23rd.glassplayer.ux.sanitizeActionOrder
import dev.moh23rd.glassplayer.ux.sanitizeUxSettings
import dev.moh23rd.glassplayer.ux.seekAfterDoubleTap
import dev.moh23rd.glassplayer.ux.seekStepLabel
import dev.moh23rd.glassplayer.ux.segmentedFill
import dev.moh23rd.glassplayer.ux.shownNowPlayingActions
import dev.moh23rd.glassplayer.ux.sidebarWidthDp
import dev.moh23rd.glassplayer.ux.smoothCornerDp
import dev.moh23rd.glassplayer.ux.sourceChipLabel
import dev.moh23rd.glassplayer.ux.swipeSkipDirection
import dev.moh23rd.glassplayer.ux.waveformBars
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/** Segment 15: Now Playing and app-wide UI polish, gestures and layouts. */
class UxSegment15Test {

    private fun track(
        id: Long,
        title: String,
        artist: String = "Artist",
        album: String = "Album",
        folder: String = "Music",
        sizeBytes: Long = 4_000_000L,
    ) = Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = title,
        artist = artist,
        album = album,
        durationMs = 180_000L,
        dateAddedSec = 1_700_000_000L + id,
        folder = folder,
        sizeBytes = sizeBytes,
    )

    // --- Settings defaults, encode and decode ---------------------------------

    @Test
    fun defaultSettingsAreSensible() {
        val s = UxSettings()
        assertEquals(SeekBarStyle.Wavy, s.seekBarStyle)
        assertEquals(MiniPlayerProgressStyle.Line, s.miniPlayerProgress)
        assertEquals(PlayPauseShape.Pill, s.playPauseShape)
        assertFalse(s.playPauseSpin)
        assertTrue(s.albumCarousel)
        assertEquals(DEFAULT_NOW_PLAYING_ACTIONS, s.actionOrder)
        assertTrue(s.hiddenActions.isEmpty())
        assertTrue(s.haptics)
        assertEquals(SongTapAction.PlayNow, s.songTapAction)
        assertTrue(s.swipeRowToQueue)
        assertTrue(s.swipeRowToPlayNext)
        assertTrue(s.swipeMiniPlayer)
        assertTrue(s.tapBackgroundToClose)
        assertTrue(s.doubleTapSeek)
        assertEquals(NavLayout.Auto, s.navLayout)
        assertFalse(s.compactMode)
        assertEquals(InterfaceScale.Default, s.interfaceScale)
        assertEquals(NavBarCorner.Large, s.navBarCorner)
        assertTrue(s.smoothCorners)
        assertFalse(s.showScrollbar)
        assertTrue(s.systemFont)
    }

    @Test
    fun encodeDecodeRoundTripKeepsEveryField() {
        val custom = UxSettings(
            seekBarStyle = SeekBarStyle.Waveform,
            miniPlayerProgress = MiniPlayerProgressStyle.Dots,
            playPauseShape = PlayPauseShape.Squircle,
            playPauseSpin = true,
            albumCarousel = false,
            actionOrder = listOf(NowPlayingAction.Repeat, NowPlayingAction.Shuffle) + DEFAULT_NOW_PLAYING_ACTIONS,
            hiddenActions = setOf(NowPlayingAction.Speed, NowPlayingAction.ABRepeat),
            haptics = false,
            songTapAction = SongTapAction.Ask,
            swipeRowToQueue = false,
            swipeRowToPlayNext = true,
            swipeMiniPlayer = false,
            tapBackgroundToClose = false,
            doubleTapSeek = false,
            navLayout = NavLayout.NavigationRail,
            compactMode = true,
            interfaceScale = InterfaceScale.Large,
            navBarCorner = NavBarCorner.Medium,
            smoothCorners = false,
            showScrollbar = true,
            systemFont = false,
        )
        val decoded = decodeUxSettings(encodeUxSettings(custom))
        assertEquals(custom.withoutOrder(), decoded.withoutOrder())
        assertEquals(NowPlayingAction.Repeat, decoded.actionOrder.first())
        assertEquals(NowPlayingAction.Shuffle, decoded.actionOrder[1])
        assertEquals(custom.actionOrder.distinct(), decoded.actionOrder)
        assertEquals(custom.hiddenActions, decoded.hiddenActions)
    }

    private fun UxSettings.withoutOrder(): UxSettings = copy(actionOrder = emptyList())

    @Test
    fun decodeBlankOrNullReturnsDefaults() {
        assertEquals(UxSettings(), decodeUxSettings(null))
        assertEquals(UxSettings(), decodeUxSettings(""))
        assertEquals(UxSettings(), decodeUxSettings("   "))
    }

    @Test
    fun decodeIgnoresUnknownValuesAndKeepsDefaults() {
        val decoded = decodeUxSettings("seek=Nope;mini=Dots;nav=Rocket;scale=Huge;tap=Dance;spin=maybe;broken;carousel=0")
        assertEquals(SeekBarStyle.Wavy, decoded.seekBarStyle)
        assertEquals(MiniPlayerProgressStyle.Dots, decoded.miniPlayerProgress)
        assertEquals(NavLayout.Auto, decoded.navLayout)
        assertEquals(InterfaceScale.Default, decoded.interfaceScale)
        assertEquals(SongTapAction.PlayNow, decoded.songTapAction)
        assertEquals(UxSettings().playPauseSpin, decoded.playPauseSpin)
        assertFalse(decoded.albumCarousel)
        assertEquals(DEFAULT_NOW_PLAYING_ACTIONS, decoded.actionOrder)
    }

    @Test
    fun decodePartialTextKeepsOtherDefaults() {
        val decoded = decodeUxSettings("seek=Flat;font=0")
        assertEquals(SeekBarStyle.Flat, decoded.seekBarStyle)
        assertFalse(decoded.systemFont)
        assertEquals(MiniPlayerProgressStyle.Line, decoded.miniPlayerProgress)
        assertTrue(decoded.haptics)
        assertEquals(NavLayout.Auto, decoded.navLayout)
    }

    @Test
    fun decodeOrderAlwaysCoversEveryActionOnce() {
        val decoded = decodeUxSettings("actions=Repeat,Bogus,Repeat,Lyrics")
        assertEquals(NowPlayingAction.Repeat, decoded.actionOrder.first())
        assertEquals(NowPlayingAction.Lyrics, decoded.actionOrder[1])
        assertEquals(NowPlayingAction.entries.size, decoded.actionOrder.size)
        assertEquals(NowPlayingAction.entries.toSet(), decoded.actionOrder.toSet())
    }

    @Test
    fun decodeEmptyOrderFallsBackToDefault() {
        val decoded = decodeUxSettings("actions=")
        assertEquals(DEFAULT_NOW_PLAYING_ACTIONS, decoded.actionOrder)
    }

    @Test
    fun sanitizeActionOrderDedupesAndAppendsMissing() {
        val clean = sanitizeActionOrder(
            listOf(NowPlayingAction.Output, NowPlayingAction.Shuffle, NowPlayingAction.Output),
        )
        assertEquals(NowPlayingAction.Output, clean.first())
        assertEquals(NowPlayingAction.Shuffle, clean[1])
        assertEquals(NowPlayingAction.entries.size, clean.size)
        assertEquals(NowPlayingAction.entries.toSet(), clean.toSet())
    }

    @Test
    fun sanitizeSettingsDropsUnknownHiddenActionsAndKeepsOrderValid() {
        val clean = sanitizeUxSettings(
            UxSettings(
                actionOrder = listOf(NowPlayingAction.Lyrics, NowPlayingAction.Lyrics),
                hiddenActions = setOf(NowPlayingAction.Lyrics, NowPlayingAction.Equalizer),
            ),
        )
        assertEquals(NowPlayingAction.entries.size, clean.actionOrder.size)
        assertFalse(NowPlayingAction.Lyrics in shownNowPlayingActions(clean))
        assertFalse(NowPlayingAction.Equalizer in shownNowPlayingActions(clean))
        assertTrue(NowPlayingAction.Shuffle in shownNowPlayingActions(clean))
    }

    @Test
    fun moveNowPlayingActionMovesUpAndDownWithinBounds() {
        val start = listOf(NowPlayingAction.Shuffle, NowPlayingAction.Repeat, NowPlayingAction.Lyrics) +
            DEFAULT_NOW_PLAYING_ACTIONS.filterNot { it == NowPlayingAction.Shuffle || it == NowPlayingAction.Repeat || it == NowPlayingAction.Lyrics }
        val movedUp = moveNowPlayingAction(start, NowPlayingAction.Repeat, up = true)
        assertEquals(NowPlayingAction.Repeat, movedUp[0])
        assertEquals(NowPlayingAction.Shuffle, movedUp[1])
        val movedDown = moveNowPlayingAction(start, NowPlayingAction.Shuffle, up = false)
        assertEquals(NowPlayingAction.Repeat, movedDown[0])
        assertEquals(NowPlayingAction.Shuffle, movedDown[1])
        assertEquals(start, moveNowPlayingAction(start, NowPlayingAction.Shuffle, up = true))
        val last = start.last()
        assertEquals(start, moveNowPlayingAction(start, last, up = false))
        assertEquals(start.size, movedUp.size)
    }

    @Test
    fun shownActionsFollowOrderAndHideSelection() {
        val actions = listOf(NowPlayingAction.Output, NowPlayingAction.Lyrics, NowPlayingAction.Shuffle) +
            DEFAULT_NOW_PLAYING_ACTIONS.filterNot {
                it == NowPlayingAction.Output || it == NowPlayingAction.Lyrics || it == NowPlayingAction.Shuffle
            }
        val settings = UxSettings(actionOrder = actions, hiddenActions = setOf(NowPlayingAction.Shuffle))
        val shown = shownNowPlayingActions(settings)
        assertEquals(NowPlayingAction.Output, shown.first())
        assertEquals(NowPlayingAction.Lyrics, shown[1])
        assertEquals(NowPlayingAction.entries.size - 1, shown.size)
        assertFalse(NowPlayingAction.Shuffle in shown)
    }

    // --- Labels ---------------------------------------------------------------

    @Test
    fun enumLabelsAndScalesAreFilledIn() {
        assertTrue(PlayPauseShape.entries.all { it.label.isNotBlank() })
        assertEquals(3, PlayPauseShape.entries.size)
        assertEquals(4, MiniPlayerProgressStyle.entries.size)
        assertEquals(3, SeekBarStyle.entries.size)
        assertEquals(4, InterfaceScale.entries.size)
        assertTrue(InterfaceScale.entries.zipWithNext().all { (a, b) -> a.scale < b.scale })
        assertEquals(1.0f, InterfaceScale.Default.scale)
        assertTrue(NavBarCorner.entries.zipWithNext().all { (a, b) -> a.radiusDp < b.radiusDp })
        assertEquals(0f, NavBarCorner.Square.radiusDp)
        assertTrue(SongTapAction.entries.all { it.label.isNotBlank() && it.body.isNotBlank() })
        assertTrue(HapticKind.entries.isNotEmpty())
    }

    // --- Album carousel -------------------------------------------------------

    @Test
    fun carouselGroupsAlbumsIgnoringCaseAndSortsByTitle() {
        val tracks = listOf(
            track(1, "One", artist = "Beta", album = "Zebra"),
            track(2, "Two", artist = "Alpha", album = "apple"),
            track(3, "Three", artist = "Beta", album = "Zebra"),
            track(4, "Four", artist = "Alpha", album = "Apple"),
        )
        val albums = albumCarouselAlbums(tracks, tracks[0])
        assertEquals(2, albums.size)
        assertEquals("apple", albums[0].title)
        assertEquals("Zebra", albums[1].title)
        assertEquals(2, albums[0].tracks.size)
        assertEquals(2, albums[1].tracks.size)
        assertEquals("Alpha", albums[0].artist)
    }

    @Test
    fun carouselPutsTheSongCoverOnTheCurrentAlbum() {
        val tracks = listOf(
            track(1, "One", album = "Same"),
            track(2, "Two", album = "same"),
            track(3, "Three", album = "Other"),
        )
        val albums = albumCarouselAlbums(tracks, tracks[1])
        val same = albums.first { it.title == "Same" }
        assertEquals(2, same.tracks.size)
        assertEquals(2L, same.cover.id)
    }

    @Test
    fun carouselUsesUnknownAlbumForBlankNames() {
        val albums = albumCarouselAlbums(listOf(track(1, "One", album = "  ")), null)
        assertEquals(1, albums.size)
        assertEquals("Unknown album", albums.single().title)
        assertEquals("Unknown artist", albumCarouselAlbums(listOf(track(2, "Two", artist = "", album = "X")), null).single().artist)
    }

    @Test
    fun carouselAddsCurrentTrackWhenItIsNotInLibraryList() {
        val library = listOf(track(1, "One", album = "A"), track(2, "Two", album = "B"))
        val outside = track(9, "Nine", album = "Outside")
        val albums = albumCarouselAlbums(library, outside)
        assertEquals(3, albums.size)
        assertTrue(albums.any { it.key == "outside" && it.tracks.single().id == 9L })
    }

    @Test
    fun carouselDoesNotDuplicateCurrentTrackAlreadyInLibrary() {
        val library = listOf(track(1, "One", album = "A"), track(2, "Two", album = "A"))
        val albums = albumCarouselAlbums(library, library[0])
        assertEquals(1, albums.size)
        assertEquals(2, albums.single().tracks.size)
    }

    @Test
    fun carouselHandlesEmptyInput() {
        assertTrue(albumCarouselAlbums(emptyList(), null).isEmpty())
        assertTrue(albumCarouselAlbums(emptyList(), track(5, "Five", album = "Only")).size == 1)
    }

    @Test
    fun carouselPageFindsTheCurrentAlbumAndFallsBackToZero() {
        val tracks = listOf(
            track(1, "One", album = "Alpha"),
            track(2, "Two", album = "Beta"),
            track(3, "Three", album = "Gamma"),
        )
        val albums = albumCarouselAlbums(tracks, tracks[0])
        assertEquals(0, carouselPageFor(albums, tracks[0]))
        assertEquals(1, carouselPageFor(albums, tracks[1]))
        assertEquals(2, carouselPageFor(albums, tracks[2]))
        assertEquals(0, carouselPageFor(albums, track(9, "Nine", album = "Missing")))
        assertEquals(0, carouselPageFor(albums, null))
        assertEquals(0, carouselPageFor(emptyList(), tracks[0]))
    }

    @Test
    fun carouselKnowsWhenAPageIsAnotherAlbum() {
        val current = track(1, "One", album = "Alpha")
        val tracks = listOf(current, track(2, "Two", album = "Beta"))
        val albums = albumCarouselAlbums(tracks, current)
        assertFalse(isOtherAlbumPage(albums[0], current))
        assertTrue(isOtherAlbumPage(albums[1], current))
        assertFalse(isOtherAlbumPage(null, current))
    }

    // --- Gestures -------------------------------------------------------------

    @Test
    fun swipeSkipDirectionUsesThresholdOnBothSides() {
        assertEquals(SkipDirection.Next, swipeSkipDirection(-200f, 150f))
        assertEquals(SkipDirection.Previous, swipeSkipDirection(200f, 150f))
        assertEquals(SkipDirection.None, swipeSkipDirection(149f, 150f))
        assertEquals(SkipDirection.None, swipeSkipDirection(-149f, 150f))
        assertEquals(SkipDirection.None, swipeSkipDirection(-150f, 150f))
        assertEquals(SkipDirection.None, swipeSkipDirection(0f, 0f))
    }

    @Test
    fun rowSwipeActionHonoursThresholdAndToggles() {
        assertEquals(RowSwipeAction.AddToQueue, rowSwipeAction(-120f, 80f, allowAddToQueue = true, allowPlayNext = true))
        assertEquals(RowSwipeAction.PlayNext, rowSwipeAction(120f, 80f, allowAddToQueue = true, allowPlayNext = true))
        assertEquals(RowSwipeAction.None, rowSwipeAction(-120f, 80f, allowAddToQueue = false, allowPlayNext = true))
        assertEquals(RowSwipeAction.None, rowSwipeAction(120f, 80f, allowAddToQueue = true, allowPlayNext = false))
        assertEquals(RowSwipeAction.None, rowSwipeAction(70f, 80f, allowAddToQueue = true, allowPlayNext = true))
        assertEquals(RowSwipeAction.None, rowSwipeAction(-70f, 80f, allowAddToQueue = true, allowPlayNext = true))
    }

    @Test
    fun doubleTapSeekStepsTenSecondsAndClamps() {
        assertEquals(40_000L, seekAfterDoubleTap(0.25f, 50_000L, 180_000L))
        assertEquals(60_000L, seekAfterDoubleTap(0.75f, 50_000L, 180_000L))
        assertEquals(0L, seekAfterDoubleTap(0.2f, 4_000L, 180_000L))
        assertEquals(180_000L, seekAfterDoubleTap(0.8f, 175_000L, 180_000L))
        assertEquals(0L, seekAfterDoubleTap(0.8f, 10_000L, 0L))
        assertEquals(25_000L, seekAfterDoubleTap(0.5f, 20_000L, 180_000L, stepMs = 5_000L))
    }

    @Test
    fun doubleTapSeekHintShowsSeconds() {
        assertEquals("+10 s", seekStepLabel(20_000L, 30_000L))
        assertEquals("−10 s", seekStepLabel(20_000L, 10_000L))
        assertEquals("", seekStepLabel(20_000L, 20_000L))
        assertEquals("", seekStepLabel(20_000L, 20_400L))
    }

    // --- Layout ---------------------------------------------------------------

    @Test
    fun resolveNavLayoutAutoPicksByWidth() {
        assertEquals(NavLayout.BottomBar, resolveNavLayout(NavLayout.Auto, 411f))
        assertEquals(NavLayout.BottomBar, resolveNavLayout(NavLayout.Auto, 599f))
        assertEquals(NavLayout.NavigationRail, resolveNavLayout(NavLayout.Auto, 600f))
        assertEquals(NavLayout.NavigationRail, resolveNavLayout(NavLayout.Auto, 839f))
        assertEquals(NavLayout.Sidebar, resolveNavLayout(NavLayout.Auto, 840f))
        assertEquals(NavLayout.Sidebar, resolveNavLayout(NavLayout.Auto, 1280f))
    }

    @Test
    fun resolveNavLayoutKeepsExplicitChoicesWhenTheyFit() {
        assertEquals(NavLayout.BottomBar, resolveNavLayout(NavLayout.BottomBar, 1280f))
        assertEquals(NavLayout.NavigationRail, resolveNavLayout(NavLayout.NavigationRail, 1280f))
        assertEquals(NavLayout.Sidebar, resolveNavLayout(NavLayout.Sidebar, 900f))
        assertEquals(NavLayout.BottomBar, resolveNavLayout(NavLayout.Sidebar, 411f))
        assertEquals(NavLayout.NavigationRail, resolveNavLayout(NavLayout.NavigationRail, 411f))
    }

    @Test
    fun splitLayoutOnlyOnWideScreens() {
        assertFalse(isSplitLayout(411f))
        assertFalse(isSplitLayout(839f))
        assertTrue(isSplitLayout(840f))
        assertTrue(isSplitLayout(1000f))
    }

    @Test
    fun sidebarWidthStaysWithinLimits() {
        assertTrue(sidebarWidthDp(600f) in 220f..300f)
        assertEquals(220f, sidebarWidthDp(600f))
        assertTrue(sidebarWidthDp(840f) in 220f..300f)
        assertEquals(300f, sidebarWidthDp(1280f))
    }

    @Test
    fun smoothCornersAddsRadiusOnlyWhenOn() {
        assertEquals(40f, smoothCornerDp(32f, smooth = true))
        assertEquals(32f, smoothCornerDp(32f, smooth = false))
        assertEquals(0f, smoothCornerDp(0f, smooth = true))
    }

    @Test
    fun segmentedFillSplitsProgressEvenly() {
        assertEquals(0f, segmentedFill(0f, 0, 4))
        assertEquals(0.5f, segmentedFill(0.125f, 0, 4))
        assertEquals(0f, segmentedFill(0.125f, 1, 4))
        assertEquals(1f, segmentedFill(0.6f, 1, 4))
        assertEquals(1f, segmentedFill(1f, 3, 4))
        assertEquals(1f, segmentedFill(1.5f, 3, 4))
        assertEquals(0f, segmentedFill(0.5f, -1, 4))
        assertEquals(0f, segmentedFill(0.5f, 4, 4))
        assertEquals(0f, segmentedFill(0.5f, 0, 0))
    }

    // --- Chips ----------------------------------------------------------------

    @Test
    fun sourceChipShowsRadioOrLibrary() {
        val t = track(1, "Song", artist = "Band")
        assertEquals("Library", sourceChipLabel(null))
        assertEquals("Radio from Song", sourceChipLabel(RadioSeed.Song(t)))
        assertEquals("Band radio", sourceChipLabel(RadioSeed.Artist("Band")))
        assertEquals("Jazz radio", sourceChipLabel(RadioSeed.Genre("Jazz")))
    }

    @Test
    fun outputChipShowsActiveOutputOrFallback() {
        assertEquals("Pixel Buds", outputChipLabel("Pixel Buds", ready = true))
        assertEquals("Phone speaker", outputChipLabel(null, ready = true))
        assertEquals("Phone speaker", outputChipLabel("  ", ready = true))
        assertEquals("Audio output", outputChipLabel(null, ready = false))
        assertEquals("USB audio", outputChipLabel(null, "USB audio", ready = true))
        assertEquals("Pixel Buds", outputChipLabel("Pixel Buds", "Pixel Buds Pro", ready = true))
    }

    // --- File info ------------------------------------------------------------

    @Test
    fun codecLabelMapsCommonMimeTypes() {
        assertEquals("MP3", codecLabel("audio/mpeg"))
        assertEquals("MP3", codecLabel("audio/mp3"))
        assertEquals("FLAC", codecLabel("audio/flac"))
        assertEquals("AAC", codecLabel("audio/mp4a-latm"))
        assertEquals("AAC", codecLabel("audio/mp4"))
        assertEquals("Opus", codecLabel("audio/opus"))
        assertEquals("Vorbis", codecLabel("audio/vorbis"))
        assertEquals("PCM", codecLabel("audio/raw"))
        assertEquals("ALAC", codecLabel("audio/alac"))
        assertEquals("WMA", codecLabel("audio/x-ms-wma"))
        assertEquals("Audio", codecLabel(null))
        assertEquals("Audio", codecLabel("video/mp4"))
        assertEquals("FLAC", codecLabel("AUDIO/FLAC"))
    }

    @Test
    fun formatLabelsCoverCommonValues() {
        assertEquals("16-bit", bitDepthLabel(16))
        assertEquals("24-bit", bitDepthLabel(24))
        assertEquals("", bitDepthLabel(0))
        assertEquals("320 kbps", bitrateLabel(320))
        assertEquals("", bitrateLabel(0))
        assertEquals("44.1 kHz", sampleRateLabel(44_100))
        assertEquals("48 kHz", sampleRateLabel(48_000))
        assertEquals("96 kHz", sampleRateLabel(96_000))
        assertEquals("22.1 kHz", sampleRateLabel(22_050))
        assertEquals("", sampleRateLabel(0))
        assertEquals("Mono", channelsLabel(1))
        assertEquals("Stereo", channelsLabel(2))
        assertEquals("5.1 surround", channelsLabel(6))
        assertEquals("7.1 surround", channelsLabel(8))
        assertEquals("4 channels", channelsLabel(4))
        assertEquals("", channelsLabel(0))
        assertEquals("512 B", fileSizeLabel(512))
        assertEquals("1.0 KB", fileSizeLabel(1024))
        assertEquals("4.2 MB", fileSizeLabel(4_400_000))
        assertEquals("1.00 GB", fileSizeLabel(1024L * 1024L * 1024L))
        assertEquals("", fileSizeLabel(0))
    }

    @Test
    fun qualityLabelPrefersBitDepthForLosslessAndBitrateForLossy() {
        assertEquals("FLAC · 16-bit", qualityLabel(AudioFileInfo(mime = "audio/flac", bitDepth = 16, bitrateKbps = 900, sampleRateHz = 44_100)))
        assertEquals("FLAC", qualityLabel(AudioFileInfo(mime = "audio/flac", sampleRateHz = 44_100)))
        assertEquals("MP3 · 320 kbps", qualityLabel(AudioFileInfo(mime = "audio/mpeg", bitrateKbps = 320, sampleRateHz = 44_100)))
        assertEquals("AAC · 256 kbps", qualityLabel(AudioFileInfo(mime = "audio/mp4a-latm", bitrateKbps = 256)))
        assertEquals("PCM · 24-bit", qualityLabel(AudioFileInfo(mime = "audio/raw", bitDepth = 24, bitrateKbps = 2304)))
        assertEquals("44.1 kHz", qualityLabel(AudioFileInfo(sampleRateHz = 44_100)))
        assertEquals("", qualityLabel(AudioFileInfo()))
        assertEquals("", qualityLabel(null))
    }

    @Test
    fun filePathJoinsFolderAndFileName() {
        val t = track(1, "Title", folder = "Music/Album")
        assertEquals("Music/Album/song.flac", filePathLabel(t, AudioFileInfo(fileName = "song.flac")))
        assertEquals("Music/Album/Title", filePathLabel(t, null))
        assertEquals("song.flac", filePathLabel(track(2, "T", folder = ""), AudioFileInfo(fileName = "song.flac")))
        assertEquals("song.flac", filePathLabel(track(3, "T", folder = "/"), AudioFileInfo(fileName = "song.flac")))
        assertEquals("Music/Album/Title", filePathLabel(t, AudioFileInfo(fileName = "  ")))
    }

    @Test
    fun fileInfoRowsListAllFieldsWithFallbacks() {
        val t = track(1, "Song", artist = "Band", album = "Record", folder = "Music", sizeBytes = 4_400_000L)
        val info = AudioFileInfo(
            mime = "audio/flac",
            bitrateKbps = 850,
            sampleRateHz = 44_100,
            bitDepth = 16,
            channels = 2,
            fileName = "song.flac",
            sizeBytes = 4_400_000L,
        )
        val rows = fileInfoRows(t, info).toMap()
        assertTrue(rows.getValue("Codec").startsWith("FLAC"))
        assertTrue(rows.getValue("Codec").contains("audio/flac"))
        assertEquals("850 kbps", rows["Bitrate"])
        assertEquals("44.1 kHz", rows["Sample rate"])
        assertEquals("16-bit", rows["Bit depth"])
        assertEquals("Stereo", rows["Channels"])
        assertEquals("4.2 MB", rows["File size"])
        assertEquals("Music/song.flac", rows["Path"])
        assertEquals("Song", rows["Title"])
        assertEquals("Band", rows["Artist"])
        assertEquals("Record", rows["Album"])

        val sparse = fileInfoRows(t, AudioFileInfo()).toMap()
        assertEquals("Audio", sparse.getValue("Codec").take(5))
        assertEquals("Not reported", sparse["Bitrate"])
        assertEquals("Not reported", sparse["Sample rate"])
        assertEquals("Not reported", sparse["Bit depth"])
        assertEquals("Not reported", sparse["Channels"])
        assertEquals("4.2 MB", sparse["File size"])
        assertEquals("Music/Song", sparse["Path"])

        val missing = fileInfoRows(t, null).toMap()
        assertEquals("Not reported", missing["Codec"])
        assertEquals("Music/Song", missing["Path"])
        assertTrue(missing.keys.containsAll(listOf("Codec", "Bitrate", "Sample rate", "Bit depth", "Channels", "File size", "Path")))
    }

    // --- Waveform -------------------------------------------------------------

    @Test
    fun waveformBuilderNormalisesAndKeepsMinimumBar() {
        val builder = WaveformBuilder(barCount = 4, totalFrames = 8)
        for (i in 0 until 8) builder.addFrame(0f)
        assertTrue(builder.done)
        assertEquals(8L, builder.frames)
        val silent = builder.build()
        assertEquals(4, silent.size)
        assertTrue(silent.all { abs(it - WaveformBuilder.MIN_BAR) < 0.0001f })

        val loud = WaveformBuilder(barCount = 4, totalFrames = 8)
        repeat(2) { loud.addFrame(0.1f) }
        repeat(2) { loud.addFrame(0.5f) }
        repeat(2) { loud.addFrame(0.25f) }
        repeat(2) { loud.addFrame(1f) }
        val bars = loud.build()
        assertEquals(0.1f, bars[0], 0.001f)
        assertEquals(0.5f, bars[1], 0.001f)
        assertEquals(0.25f, bars[2], 0.001f)
        assertEquals(1f, bars[3], 0.0001f)
    }

    @Test
    fun waveformBuilderIgnoresFramesBeyondTotal() {
        val builder = WaveformBuilder(barCount = 2, totalFrames = 2)
        builder.addFrame(0.5f)
        builder.addFrame(0.5f)
        builder.addFrame(1f)
        assertEquals(2L, builder.frames)
        val bars = builder.build()
        assertEquals(2, bars.size)
        assertEquals(1f, bars[0], 0.0001f)
        assertEquals(1f, bars[1], 0.0001f)
    }

    @Test
    fun waveformBuilderHandlesEmptyOrOddInput() {
        assertTrue(WaveformBuilder(0, 100).build().isEmpty())
        val empty = WaveformBuilder(3, 0)
        empty.addFrame(0.4f)
        assertEquals(0L, empty.frames)
        assertTrue(empty.build().all { abs(it - WaveformBuilder.MIN_BAR) < 0.0001f })
    }

    @Test
    fun waveformBarsDecodes16BitMonoAndAveragesStereo() {
        fun pcm(vararg samples: Short): ByteArray {
            val buffer = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            samples.forEach { buffer.putShort(it) }
            return buffer.array()
        }
        val mono = waveformBars(pcm(0, 16384, -32768, 32767), channels = 1, barCount = 2)
        assertEquals(2, mono.size)
        assertTrue(mono.all { it in WaveformBuilder.MIN_BAR..1f })
        assertEquals(1f, mono.maxOrNull()!!, 0.0001f)
        assertNotEquals(mono[0], mono[1])

        val stereo = waveformBars(pcm(16384, 16384, -16384, -16384, 16384, -16384), channels = 2, barCount = 3)
        assertEquals(3, stereo.size)
        assertTrue(stereo.all { it in WaveformBuilder.MIN_BAR..1f })
        assertEquals(1f, stereo[0], 0.0001f)
        assertEquals(1f, stereo[1], 0.0001f)
        assertEquals(WaveformBuilder.MIN_BAR, stereo[2], 0.0001f)
    }

    @Test
    fun waveformBarsHandlesEmptyInput() {
        val bars = waveformBars(ByteArray(0), channels = 2, barCount = 5)
        assertEquals(5, bars.size)
        assertTrue(bars.all { it == WaveformBuilder.MIN_BAR })
        assertTrue(waveformBars(ByteArray(10), channels = 2, barCount = 0).isEmpty())
    }

    @Test
    fun fallbackWaveformIsDeterministicAndInRange() {
        val first = fallbackWaveform(seed = 42L)
        val second = fallbackWaveform(seed = 42L)
        val other = fallbackWaveform(seed = 43L)
        assertTrue(first.contentEquals(second))
        assertFalse(first.contentEquals(other))
        assertEquals(48, first.size)
        assertTrue(first.all { it in 0.12f..1f })
        assertTrue(fallbackWaveform(seed = 1L, barCount = 0).isEmpty())
    }
}
