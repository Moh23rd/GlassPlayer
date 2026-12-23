package dev.moh23rd.glassplayer.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Audio outputs, headset resume, Bluetooth auto-play, rhythm haptics and tile rules. */
class SystemLogicTest {

    private fun device(
        id: Int,
        type: Int,
        name: String = "",
        address: String = "",
    ) = OutputDevice(id = id, type = type, name = name, address = address, kind = audioOutputKind(type))

    private fun paused(atMs: Long = 1_000L) = HeadsetResumeState(awaiting = true, pausedAtMs = atMs)

    // --- Audio outputs ---------------------------------------------------------

    @Test
    fun outputKindsMapFromDeviceTypes() {
        assertEquals(AudioOutputKind.PhoneSpeaker, audioOutputKind(AudioOutputTypes.BUILTIN_SPEAKER))
        assertEquals(AudioOutputKind.PhoneSpeaker, audioOutputKind(AudioOutputTypes.BUILTIN_EARPIECE))
        assertEquals(AudioOutputKind.Wired, audioOutputKind(AudioOutputTypes.WIRED_HEADPHONES))
        assertEquals(AudioOutputKind.Wired, audioOutputKind(AudioOutputTypes.WIRED_HEADSET))
        assertEquals(AudioOutputKind.Wired, audioOutputKind(AudioOutputTypes.AUX_LINE))
        assertEquals(AudioOutputKind.Usb, audioOutputKind(AudioOutputTypes.USB_HEADSET))
        assertEquals(AudioOutputKind.Usb, audioOutputKind(AudioOutputTypes.USB_DEVICE))
        assertEquals(AudioOutputKind.Usb, audioOutputKind(AudioOutputTypes.DOCK))
        assertEquals(AudioOutputKind.Bluetooth, audioOutputKind(AudioOutputTypes.BLUETOOTH_A2DP))
        assertEquals(AudioOutputKind.Bluetooth, audioOutputKind(AudioOutputTypes.BLE_HEADSET))
        assertEquals(AudioOutputKind.Bluetooth, audioOutputKind(AudioOutputTypes.BLE_SPEAKER))
        assertEquals(AudioOutputKind.HearingAid, audioOutputKind(AudioOutputTypes.HEARING_AID))
        assertEquals(AudioOutputKind.Other, audioOutputKind(999))
    }

    @Test
    fun onlyMediaOutputsAreListed() {
        assertTrue(isMediaOutputType(AudioOutputTypes.BUILTIN_SPEAKER))
        assertTrue(isMediaOutputType(AudioOutputTypes.WIRED_HEADPHONES))
        assertTrue(isMediaOutputType(AudioOutputTypes.USB_HEADSET))
        assertTrue(isMediaOutputType(AudioOutputTypes.BLUETOOTH_A2DP))
        assertTrue(isMediaOutputType(AudioOutputTypes.BLE_SPEAKER))
        assertTrue(isMediaOutputType(AudioOutputTypes.HEARING_AID))
        assertFalse(isMediaOutputType(AudioOutputTypes.BLUETOOTH_SCO))
        assertFalse(isMediaOutputType(0))
        assertFalse(isMediaOutputType(15))
        assertFalse(isMediaOutputType(999))
    }

    @Test
    fun outputNamesAndKindLabelsArePlainWords() {
        assertEquals("This phone", outputDisplayName(device(1, AudioOutputTypes.BUILTIN_SPEAKER, name = "Phone speaker")))
        assertEquals("Pixel Buds", outputDisplayName(device(2, AudioOutputTypes.BLUETOOTH_A2DP, name = " Pixel Buds ")))
        assertEquals("Wired headphones", outputDisplayName(device(3, AudioOutputTypes.WIRED_HEADPHONES)))
        assertEquals("USB audio", outputDisplayName(device(4, AudioOutputTypes.USB_HEADSET, name = "   ")))
        assertEquals("Bluetooth", outputDisplayName(device(5, AudioOutputTypes.BLE_SPEAKER)))
        assertEquals("Hearing aid", outputDisplayName(device(6, AudioOutputTypes.HEARING_AID)))
        assertEquals("Audio device", outputDisplayName(device(7, 999)))
        assertEquals("This phone", outputKindLabel(AudioOutputKind.PhoneSpeaker))
        assertEquals("Wired headphones", outputKindLabel(AudioOutputKind.Wired))
        assertEquals("USB audio", outputKindLabel(AudioOutputKind.Usb))
        assertEquals("Bluetooth", outputKindLabel(AudioOutputKind.Bluetooth))
        assertEquals("Hearing aid", outputKindLabel(AudioOutputKind.HearingAid))
        assertEquals("Audio device", outputKindLabel(AudioOutputKind.Other))
    }

    @Test
    fun priorityPutsBluetoothAheadOfUsbWiredAndSpeaker() {
        assertTrue(outputPriority(AudioOutputKind.Bluetooth) > outputPriority(AudioOutputKind.Usb))
        assertTrue(outputPriority(AudioOutputKind.Usb) > outputPriority(AudioOutputKind.Wired))
        assertTrue(outputPriority(AudioOutputKind.Wired) > outputPriority(AudioOutputKind.PhoneSpeaker))
        assertEquals(outputPriority(AudioOutputKind.Bluetooth), outputPriority(AudioOutputKind.HearingAid))
        assertTrue(outputPriority(AudioOutputKind.Other) > outputPriority(AudioOutputKind.PhoneSpeaker))
    }

    @Test
    fun bluetoothProfilesOnOneAddressCountAsOneOutput() {
        val a2dp = device(1, AudioOutputTypes.BLUETOOTH_A2DP, name = "Pixel Buds", address = "AA:BB:CC")
        val le = device(2, AudioOutputTypes.BLE_HEADSET, name = "Pixel Buds", address = "AA:BB:CC")
        assertTrue(sameOutputEndpoint(a2dp, le))
        assertEquals(1, distinctOutputs(listOf(a2dp, le)).size)
        assertEquals(1, distinctOutputs(listOf(a2dp, le)).first().id)

        val speaker = device(3, AudioOutputTypes.BUILTIN_SPEAKER, name = "Phone speaker")
        val otherSpeaker = device(4, AudioOutputTypes.BUILTIN_SPEAKER, name = "Other speaker")
        assertFalse(sameOutputEndpoint(speaker, otherSpeaker))
        assertEquals(3, distinctOutputs(listOf(a2dp, speaker, otherSpeaker)).size)
    }

    @Test
    fun activeOutputPrefersTheChosenOutputThenThePhoneRouteThenPriority() {
        val speaker = device(1, AudioOutputTypes.BUILTIN_SPEAKER, name = "Phone speaker")
        val wired = device(2, AudioOutputTypes.WIRED_HEADPHONES, name = "Wired")
        val bt = device(3, AudioOutputTypes.BLUETOOTH_A2DP, name = "Pixel Buds", address = "AA")
        val all = listOf(speaker, wired, bt)

        assertEquals(1, chooseActiveOutput(all, preferredId = 1, systemRoute = wired)?.id)
        assertEquals(2, chooseActiveOutput(all, preferredId = 99, systemRoute = wired)?.id)
        assertEquals(2, chooseActiveOutput(all, preferredId = null, systemRoute = wired)?.id)
        assertEquals(3, chooseActiveOutput(all, preferredId = null, systemRoute = null)?.id)
        assertEquals(2, chooseActiveOutput(listOf(speaker, wired), preferredId = null, systemRoute = null)?.id)
        assertEquals(1, chooseActiveOutput(listOf(speaker), preferredId = null, systemRoute = null)?.id)
        assertNull(chooseActiveOutput(emptyList(), preferredId = 1, systemRoute = null))
    }

    @Test
    fun choosingThePhoneRouteClearsThePreference() {
        val speaker = device(1, AudioOutputTypes.BUILTIN_SPEAKER, name = "Phone speaker")
        val bt = device(3, AudioOutputTypes.BLUETOOTH_A2DP, name = "Pixel Buds", address = "AA")
        assertNull(preferredOutputAfterChoice(null, bt))
        assertNull(preferredOutputAfterChoice(bt, bt))
        assertEquals(1, preferredOutputAfterChoice(speaker, bt))
        assertEquals(1, preferredOutputAfterChoice(speaker, null))
        assertEquals(3, preferredOutputAfterChoice(bt, null))
    }

    // --- Headset resume ----------------------------------------------------------

    @Test
    fun headsetOutputTypesCoverWiredUsbAndBluetooth() {
        assertTrue(isHeadsetOutputType(AudioOutputTypes.WIRED_HEADPHONES))
        assertTrue(isHeadsetOutputType(AudioOutputTypes.USB_HEADSET))
        assertTrue(isHeadsetOutputType(AudioOutputTypes.BLUETOOTH_A2DP))
        assertTrue(isHeadsetOutputType(AudioOutputTypes.BLE_HEADSET))
        assertTrue(isHeadsetOutputType(AudioOutputTypes.HEARING_AID))
        assertFalse(isHeadsetOutputType(AudioOutputTypes.BUILTIN_SPEAKER))
        assertFalse(isHeadsetOutputType(AudioOutputTypes.HDMI))
        assertTrue(hasHeadsetOutput(listOf(AudioOutputTypes.BUILTIN_SPEAKER, AudioOutputTypes.WIRED_HEADSET)))
        assertFalse(hasHeadsetOutput(listOf(AudioOutputTypes.BUILTIN_SPEAKER)))
        assertTrue(isBluetoothOutputType(AudioOutputTypes.BLUETOOTH_A2DP))
        assertTrue(isBluetoothOutputType(AudioOutputTypes.BLE_SPEAKER))
        assertFalse(isBluetoothOutputType(AudioOutputTypes.WIRED_HEADSET))
        assertTrue(hasBluetoothOutput(listOf(AudioOutputTypes.BLUETOOTH_A2DP)))
        assertFalse(hasBluetoothOutput(listOf(AudioOutputTypes.WIRED_HEADSET, AudioOutputTypes.BUILTIN_SPEAKER)))
    }

    @Test
    fun disconnectWhilePlayingWaitsFiveMinutesForTheHeadsetToReturn() {
        val disconnect = headsetResumeDecision(
            state = HeadsetResumeState(),
            event = HeadsetEvent.Disconnected,
            resumeEnabled = true,
            wasPlaying = true,
            nowMs = 1_000L,
        )
        assertEquals(HeadsetResumeState(true, 1_000L), disconnect.state)
        assertFalse(disconnect.resume)

        val back = headsetResumeDecision(
            state = disconnect.state,
            event = HeadsetEvent.Connected,
            resumeEnabled = true,
            hasQueue = true,
            nowMs = 1_000L + HEADSET_RESUME_WINDOW_MS,
        )
        assertTrue(back.resume)
        assertEquals(HeadsetResumeState(), back.state)
    }

    @Test
    fun noisyPauseCountsAsAHeadsetPause() {
        val pause = headsetResumeDecision(HeadsetResumeState(), HeadsetEvent.NoisyPause, resumeEnabled = true, nowMs = 2_000L)
        assertEquals(HeadsetResumeState(true, 2_000L), pause.state)
        val again = headsetResumeDecision(pause.state, HeadsetEvent.NoisyPause, resumeEnabled = true, nowMs = 2_500L)
        assertEquals(HeadsetResumeState(true, 2_000L), again.state)
        val back = headsetResumeDecision(paused(2_000L), HeadsetEvent.Connected, resumeEnabled = true, hasQueue = true, nowMs = 3_000L)
        assertTrue(back.resume)
    }

    @Test
    fun headsetResumeDoesNothingWhenOffExpiredOrBusy() {
        val disabled = headsetResumeDecision(paused(), HeadsetEvent.Connected, resumeEnabled = false, hasQueue = true, nowMs = 2_000L)
        assertFalse(disabled.resume)
        assertEquals(HeadsetResumeState(), disabled.state)

        val expired = headsetResumeDecision(
            paused(),
            HeadsetEvent.Connected,
            resumeEnabled = true,
            hasQueue = true,
            nowMs = 1_000L + HEADSET_RESUME_WINDOW_MS + 1,
        )
        assertFalse(expired.resume)
        assertEquals(HeadsetResumeState(), expired.state)

        assertFalse(headsetResumeDecision(paused(), HeadsetEvent.Connected, resumeEnabled = true, hasQueue = false, nowMs = 2_000L).resume)
        assertFalse(headsetResumeDecision(paused(), HeadsetEvent.Connected, resumeEnabled = true, hasQueue = true, playing = true, nowMs = 2_000L).resume)
        assertFalse(headsetResumeDecision(paused(), HeadsetEvent.Connected, resumeEnabled = true, hasQueue = true, playWhenReady = true, nowMs = 2_000L).resume)

        val tooEarly = headsetResumeDecision(paused(), HeadsetEvent.Connected, resumeEnabled = true, hasQueue = true, nowMs = 500L)
        assertFalse(tooEarly.resume)
        assertEquals(HeadsetResumeState(), tooEarly.state)

        val never = headsetResumeDecision(HeadsetResumeState(), HeadsetEvent.Connected, resumeEnabled = true, hasQueue = true, nowMs = 2_000L)
        assertFalse(never.resume)
    }

    @Test
    fun disconnectAndNoisyPauseWithoutResumeEnabledAreIgnored() {
        val first = headsetResumeDecision(HeadsetResumeState(), HeadsetEvent.Disconnected, resumeEnabled = false, wasPlaying = true, nowMs = 1_000L)
        assertEquals(HeadsetResumeState(), first.state)
        val second = headsetResumeDecision(HeadsetResumeState(), HeadsetEvent.NoisyPause, resumeEnabled = false, nowMs = 1_000L)
        assertEquals(HeadsetResumeState(), second.state)
        val quiet = headsetResumeDecision(HeadsetResumeState(), HeadsetEvent.Disconnected, resumeEnabled = true, wasPlaying = false, nowMs = 1_000L)
        assertEquals(HeadsetResumeState(), quiet.state)
    }

    @Test
    fun aSecondDisconnectKeepsTheFirstPauseTime() {
        val first = headsetResumeDecision(HeadsetResumeState(), HeadsetEvent.Disconnected, resumeEnabled = true, wasPlaying = true, nowMs = 1_000L)
        val noisy = headsetResumeDecision(first.state, HeadsetEvent.NoisyPause, resumeEnabled = true, nowMs = 1_500L)
        assertEquals(HeadsetResumeState(true, 1_000L), noisy.state)
        val second = headsetResumeDecision(first.state, HeadsetEvent.Disconnected, resumeEnabled = true, wasPlaying = true, nowMs = 9_000L)
        assertEquals(HeadsetResumeState(true, 1_000L), second.state)
    }

    @Test
    fun userPlayPauseAndTurningTheSettingOffClearTheMemory() {
        for (event in listOf(HeadsetEvent.UserPlayed, HeadsetEvent.UserPaused, HeadsetEvent.Disabled)) {
            val decision = headsetResumeDecision(paused(), event, resumeEnabled = true, hasQueue = true, nowMs = 2_000L)
            assertEquals(HeadsetResumeState(), decision.state)
            assertFalse(decision.resume)
        }
    }

    @Test
    fun afterResumeTheNextConnectDoesNotPlayAgain() {
        val back = headsetResumeDecision(paused(), HeadsetEvent.Connected, resumeEnabled = true, hasQueue = true, nowMs = 2_000L)
        assertTrue(back.resume)
        val again = headsetResumeDecision(back.state, HeadsetEvent.Connected, resumeEnabled = true, hasQueue = true, nowMs = 3_000L)
        assertFalse(again.resume)
    }

    // --- Bluetooth auto-play -----------------------------------------------------

    @Test
    fun bluetoothAutoPlayLabelsAndParsing() {
        assertEquals(
            listOf(BluetoothAutoPlay.Off, BluetoothAutoPlay.LastQueue, BluetoothAutoPlay.LibraryShuffle, BluetoothAutoPlay.Playlist),
            BLUETOOTH_AUTO_PLAY_OPTIONS,
        )
        assertEquals("Off", bluetoothAutoPlayLabel(BluetoothAutoPlay.Off))
        assertEquals("Last queue", bluetoothAutoPlayLabel(BluetoothAutoPlay.LastQueue))
        assertEquals("Library shuffle", bluetoothAutoPlayLabel(BluetoothAutoPlay.LibraryShuffle))
        assertEquals("Playlist", bluetoothAutoPlayLabel(BluetoothAutoPlay.Playlist))
        assertEquals(BluetoothAutoPlay.LastQueue, parseBluetoothAutoPlay("LastQueue"))
        assertEquals(BluetoothAutoPlay.LibraryShuffle, parseBluetoothAutoPlay("LibraryShuffle"))
        assertEquals(BluetoothAutoPlay.Playlist, parseBluetoothAutoPlay("Playlist"))
        assertEquals(BluetoothAutoPlay.Off, parseBluetoothAutoPlay("Off"))
        assertEquals(BluetoothAutoPlay.Off, parseBluetoothAutoPlay(null))
        assertEquals(BluetoothAutoPlay.Off, parseBluetoothAutoPlay("Radio"))
    }

    @Test
    fun bluetoothAutoPlayStartsOnlyOnAConnectionWhileIdle() {
        assertTrue(shouldAutoPlayOnBluetoothConnect(BluetoothAutoPlay.LastQueue, bluetoothConnected = true, playing = false, playWhenReady = false, hasQueue = true))
        assertTrue(shouldAutoPlayOnBluetoothConnect(BluetoothAutoPlay.LibraryShuffle, bluetoothConnected = true, playing = false, playWhenReady = false, hasQueue = false))
        assertFalse(shouldAutoPlayOnBluetoothConnect(BluetoothAutoPlay.Off, bluetoothConnected = true, playing = false, playWhenReady = false, hasQueue = true))
        assertFalse(shouldAutoPlayOnBluetoothConnect(BluetoothAutoPlay.LastQueue, bluetoothConnected = false, playing = false, playWhenReady = false, hasQueue = true))
        assertFalse(shouldAutoPlayOnBluetoothConnect(BluetoothAutoPlay.LastQueue, bluetoothConnected = true, playing = false, playWhenReady = false, hasQueue = false))
        assertFalse(shouldAutoPlayOnBluetoothConnect(BluetoothAutoPlay.LibraryShuffle, bluetoothConnected = true, playing = true, playWhenReady = true, hasQueue = false))
        assertFalse(shouldAutoPlayOnBluetoothConnect(BluetoothAutoPlay.LibraryShuffle, bluetoothConnected = true, playing = false, playWhenReady = true, hasQueue = true))
        assertTrue(shouldAutoPlayOnBluetoothConnect(BluetoothAutoPlay.Playlist, bluetoothConnected = true, playing = false, playWhenReady = false, hasQueue = false, hasPlaylist = true))
        assertFalse(shouldAutoPlayOnBluetoothConnect(BluetoothAutoPlay.Playlist, bluetoothConnected = true, playing = false, playWhenReady = false, hasQueue = true, hasPlaylist = false))
        assertFalse(shouldAutoPlayOnBluetoothConnect(BluetoothAutoPlay.Playlist, bluetoothConnected = false, playing = false, playWhenReady = false, hasQueue = false, hasPlaylist = true))
        assertFalse(shouldAutoPlayOnBluetoothConnect(BluetoothAutoPlay.Playlist, bluetoothConnected = true, playing = true, playWhenReady = true, hasQueue = false, hasPlaylist = true))
    }

    // --- Rhythm haptics ----------------------------------------------------------

    @Test
    fun rhythmHapticsNeedsAPhoneThatSupportsIt() {
        assertEquals(RhythmHapticsState.Unsupported, rhythmHapticsState(enabled = true, available = false))
        assertEquals(RhythmHapticsState.Unsupported, rhythmHapticsState(enabled = false, available = false))
        assertEquals(RhythmHapticsState.Off, rhythmHapticsState(enabled = false, available = true))
        assertEquals(RhythmHapticsState.On, rhythmHapticsState(enabled = true, available = true))
    }

    // --- Quick Settings tiles ----------------------------------------------------

    @Test
    fun playMusicTileShowsPlayingPausedAndNothingQueued() {
        val playing = playMusicTileState(isPlaying = true, playWhenReady = true, hasQueue = true, hasLastQueue = true)
        assertEquals("Play music", playing.label)
        assertEquals("Playing", playing.subtitle)
        assertTrue(playing.active)
        assertTrue(playing.available)

        val starting = playMusicTileState(isPlaying = false, playWhenReady = true, hasQueue = true, hasLastQueue = false)
        assertTrue(starting.active)
        assertEquals("Starting", starting.subtitle)

        val paused = playMusicTileState(isPlaying = false, playWhenReady = false, hasQueue = true, hasLastQueue = true)
        assertEquals("Paused", paused.subtitle)
        assertFalse(paused.active)
        assertTrue(paused.available)

        val saved = playMusicTileState(isPlaying = false, playWhenReady = false, hasQueue = false, hasLastQueue = true)
        assertEquals("Last queue paused", saved.subtitle)
        assertTrue(saved.available)

        val none = playMusicTileState(isPlaying = false, playWhenReady = false, hasQueue = false, hasLastQueue = false)
        assertEquals("Nothing queued", none.subtitle)
        assertFalse(none.available)
        assertFalse(none.active)
    }

    @Test
    fun shuffleAllTileNeedsMusicAccess() {
        val allowed = shuffleAllTileState(hasPermission = true)
        assertEquals("Shuffle all", allowed.label)
        assertTrue(allowed.available)
        assertFalse(allowed.active)
        val denied = shuffleAllTileState(hasPermission = false)
        assertFalse(denied.available)
        assertEquals("Allow music access", denied.subtitle)
    }

    @Test
    fun lastQueueTileShowsTheSavedSongOrIsUnavailable() {
        val none = lastQueueTileState(null)
        assertFalse(none.available)
        assertEquals("Nothing played yet", none.subtitle)
        assertFalse(lastQueueTileState("").available)
        assertFalse(lastQueueTileState("   ").available)
        val ready = lastQueueTileState("  Midnight City  ")
        assertEquals("Last queue", ready.label)
        assertEquals("Midnight City", ready.subtitle)
        assertTrue(ready.available)
        assertFalse(ready.active)
    }

    @Test
    fun sleepTimerTileStartsThirtyMinutesOrCancels() {
        assertEquals(30, SLEEP_TIMER_TILE_MINUTES)
        val off = sleepTimerTileState(timerOn = false, remainingMs = null)
        assertEquals("Sleep timer", off.label)
        assertEquals("Starts a 30 min timer", off.subtitle)
        assertFalse(off.active)
        assertTrue(off.available)

        val on = sleepTimerTileState(timerOn = true, remainingMs = 29 * 60_000L + 30_000L)
        assertTrue(on.active)
        assertEquals("On · 29:30 left · tap to cancel", on.subtitle)

        val onNoTime = sleepTimerTileState(timerOn = true, remainingMs = null)
        assertTrue(onNoTime.active)
        assertEquals("On · tap to cancel", onNoTime.subtitle)
    }
}
