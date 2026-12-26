package app.nacre.player.system

import app.nacre.player.sleep.formatSleepRemaining

// --- Bluetooth auto-play -----------------------------------------------------

/** What starts when a Bluetooth audio device connects. */
enum class BluetoothAutoPlay { Off, LastQueue, LibraryShuffle, Playlist }

/** The Bluetooth auto-play choices in the order Settings shows them. */
val BLUETOOTH_AUTO_PLAY_OPTIONS: List<BluetoothAutoPlay> = BluetoothAutoPlay.entries

/** A Bluetooth auto-play choice as it reads in Settings. */
fun bluetoothAutoPlayLabel(option: BluetoothAutoPlay): String = when (option) {
    BluetoothAutoPlay.Off -> "Off"
    BluetoothAutoPlay.LastQueue -> "Last queue"
    BluetoothAutoPlay.LibraryShuffle -> "Library shuffle"
    BluetoothAutoPlay.Playlist -> "Playlist"
}

/** Reads a saved Bluetooth auto-play choice. Missing or unknown values mean Off. */
fun parseBluetoothAutoPlay(name: String?): BluetoothAutoPlay =
    BluetoothAutoPlay.entries.firstOrNull { it.name == name } ?: BluetoothAutoPlay.Off

/**
 * Whether a Bluetooth connection should start playback now. Playback starts on
 * a new Bluetooth audio connection while nothing is playing or about to play.
 * Last queue needs a queue (the current one or a saved one); Playlist needs a
 * chosen playlist with songs; Library shuffle only needs songs on the phone.
 */
fun shouldAutoPlayOnBluetoothConnect(
    option: BluetoothAutoPlay,
    bluetoothConnected: Boolean,
    playing: Boolean,
    playWhenReady: Boolean,
    hasQueue: Boolean,
    hasPlaylist: Boolean = true,
): Boolean = bluetoothConnected &&
    option != BluetoothAutoPlay.Off &&
    !playing &&
    !playWhenReady &&
    (option != BluetoothAutoPlay.LastQueue || hasQueue) &&
    (option != BluetoothAutoPlay.Playlist || hasPlaylist)

// --- Headset resume ----------------------------------------------------------

/** How long after a headset pause a reconnect still resumes playback. */
const val HEADSET_RESUME_WINDOW_MS = 5 * 60 * 1000L

/** Output types worn on the head or connected as a personal audio device. */
fun isHeadsetOutputType(type: Int): Boolean = when (type) {
    AudioOutputTypes.WIRED_HEADSET,
    AudioOutputTypes.WIRED_HEADPHONES,
    AudioOutputTypes.USB_HEADSET,
    AudioOutputTypes.BLUETOOTH_A2DP,
    AudioOutputTypes.BLUETOOTH_SCO,
    AudioOutputTypes.BLE_HEADSET,
    AudioOutputTypes.BLE_SPEAKER,
    AudioOutputTypes.HEARING_AID -> true
    else -> false
}

/** Output types that play over Bluetooth. */
fun isBluetoothOutputType(type: Int): Boolean = when (type) {
    AudioOutputTypes.BLUETOOTH_A2DP,
    AudioOutputTypes.BLUETOOTH_SCO,
    AudioOutputTypes.BLE_HEADSET,
    AudioOutputTypes.BLE_SPEAKER,
    AudioOutputTypes.HEARING_AID -> true
    else -> false
}

/** True when any connected output type is a headset (wired, USB or Bluetooth). */
fun hasHeadsetOutput(types: List<Int>): Boolean = types.any(::isHeadsetOutputType)

/** True when any connected output type plays over Bluetooth. */
fun hasBluetoothOutput(types: List<Int>): Boolean = types.any(::isBluetoothOutputType)

/** What happened to the audio outputs or to playback, as headset resume sees it. */
enum class HeadsetEvent {
    /** A headset output went away. */
    Disconnected,

    /** Playback paused because the audio became noisy (headphones unplugged). */
    NoisyPause,

    /** A headset output connected. */
    Connected,

    /** Playback started, so nothing is waiting to resume. */
    UserPlayed,

    /** Playback was paused on purpose. */
    UserPaused,

    /** The Headset resume setting was turned off. */
    Disabled,
}

/**
 * Headset resume memory: [awaiting] is true while playback is paused because a
 * headset went away, and [pausedAtMs] is when that pause started.
 */
data class HeadsetResumeState(
    val awaiting: Boolean = false,
    val pausedAtMs: Long = 0L,
)

/** The new state and whether playback should resume now. */
data class HeadsetResumeDecision(
    val state: HeadsetResumeState,
    val resume: Boolean,
)

/**
 * The headset resume rule. Headset resume plays again when a headset connects
 * back within [windowMs] of the pause that a headset disconnect caused, if the
 * option is on, there is something queued, and nothing is playing already.
 * A deliberate play or pause, or turning the option off, clears the memory.
 */
fun headsetResumeDecision(
    state: HeadsetResumeState,
    event: HeadsetEvent,
    resumeEnabled: Boolean,
    wasPlaying: Boolean = false,
    hasQueue: Boolean = false,
    playing: Boolean = false,
    playWhenReady: Boolean = false,
    nowMs: Long = 0L,
    windowMs: Long = HEADSET_RESUME_WINDOW_MS,
): HeadsetResumeDecision = when (event) {
    HeadsetEvent.Disconnected -> when {
        !resumeEnabled -> HeadsetResumeDecision(HeadsetResumeState(), false)
        wasPlaying && !state.awaiting -> HeadsetResumeDecision(HeadsetResumeState(true, nowMs), false)
        else -> HeadsetResumeDecision(state, false)
    }

    HeadsetEvent.NoisyPause ->
        if (resumeEnabled) {
            val since = if (state.awaiting) state.pausedAtMs else nowMs
            HeadsetResumeDecision(HeadsetResumeState(true, since), false)
        } else {
            HeadsetResumeDecision(HeadsetResumeState(), false)
        }

    HeadsetEvent.Connected -> {
        val cleared = HeadsetResumeState()
        if (!resumeEnabled || !state.awaiting) {
            HeadsetResumeDecision(cleared, false)
        } else {
            val withinWindow = nowMs >= state.pausedAtMs && nowMs - state.pausedAtMs <= windowMs
            val resume = hasQueue && !playing && !playWhenReady && withinWindow
            HeadsetResumeDecision(cleared, resume)
        }
    }

    HeadsetEvent.UserPlayed, HeadsetEvent.UserPaused, HeadsetEvent.Disabled ->
        HeadsetResumeDecision(HeadsetResumeState(), false)
}

// --- Rhythm haptics ----------------------------------------------------------

/** What the Rhythm haptics switch shows. */
enum class RhythmHapticsState { Unsupported, Off, On }

/** Rhythm haptics needs the phone's haptic generator; without it the switch is disabled. */
fun rhythmHapticsState(enabled: Boolean, available: Boolean): RhythmHapticsState = when {
    !available -> RhythmHapticsState.Unsupported
    enabled -> RhythmHapticsState.On
    else -> RhythmHapticsState.Off
}

// --- Quick Settings tiles ----------------------------------------------------

/** The sleep timer length a tap on the Sleep timer tile starts. */
const val SLEEP_TIMER_TILE_MINUTES = 30

/** What a Quick Settings tile shows: its label, subtitle and whether it is on. */
data class TileState(
    val label: String,
    val subtitle: String,
    val active: Boolean = false,
    val available: Boolean = true,
)

/** The Play music tile: active while music plays or starts; plays the last queue when nothing is queued. */
fun playMusicTileState(
    isPlaying: Boolean,
    playWhenReady: Boolean,
    hasQueue: Boolean,
    hasLastQueue: Boolean,
    ended: Boolean = false,
): TileState {
    val available = isPlaying || playWhenReady || hasQueue || hasLastQueue
    return when {
        ended -> TileState("Play music", "Paused", active = false)
        isPlaying -> TileState("Play music", "Playing", active = true)
        playWhenReady -> TileState("Play music", "Starting", active = true)
        !available -> TileState("Play music", "Nothing queued", active = false, available = false)
        hasQueue -> TileState("Play music", "Paused", active = false)
        else -> TileState("Play music", "Last queue paused", active = false)
    }
}

/** The Shuffle all tile: shuffles the phone's library with the saved shuffle rules. */
fun shuffleAllTileState(hasPermission: Boolean): TileState =
    if (hasPermission) {
        TileState("Shuffle all", "Shuffle your library")
    } else {
        TileState("Shuffle all", "Allow music access", available = false)
    }

/** The Last queue tile: plays the saved queue again. It needs a current song in that queue. */
fun lastQueueTileState(lastTrackTitle: String?): TileState =
    if (lastTrackTitle.isNullOrBlank()) {
        TileState("Last queue", "Nothing played yet", available = false)
    } else {
        TileState("Last queue", lastTrackTitle.trim())
    }

/** The Sleep timer tile: starts a 30 minute timer, or turns the running timer off. */
fun sleepTimerTileState(timerOn: Boolean, remainingMs: Long?): TileState =
    if (timerOn) {
        val left = if (remainingMs != null && remainingMs > 0L) " · ${formatSleepRemaining(remainingMs)} left" else ""
        TileState("Sleep timer", "On$left · tap to cancel", active = true)
    } else {
        TileState("Sleep timer", "Starts a ${SLEEP_TIMER_TILE_MINUTES} min timer", active = false)
    }
