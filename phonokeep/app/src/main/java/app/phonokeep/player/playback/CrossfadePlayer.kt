package app.phonokeep.player.playback

import android.app.ActivityManager
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioAttributes as PlatformAudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import app.phonokeep.player.player.RepeatMode
import app.phonokeep.player.player.TrackMediaItem
import app.phonokeep.player.player.nextIndex
import app.phonokeep.player.player.previousIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * The player that sits under PlayPauseFadePlayer and the MediaSession. It owns
 * two ExoPlayer decks behind one logical Player, so a song can crossfade into
 * the next one while the session, the notification and the lock screen still
 * see a single player.
 *
 * Normal playback runs on the active deck with the whole queue as one
 * playlist, so gapless playback is unchanged. Near the end of a song the
 * watcher looks for a crossfade (the Settings switch and length, a saved rule
 * for that exact ordered song pair, or the smart crossfade when both songs'
 * tempo tags match) and prepares the next song on the other deck. When the fade starts, the incoming deck becomes the session
 * deck: it plays from the start and ramps up while the outgoing deck ramps
 * down and is parked when the fade ends. The watcher reports the change to
 * listeners with a normal auto media-item transition, a position
 * discontinuity and the new metadata, so the notification switches to the new
 * song at the start of the fade.
 *
 * Manual skips, seeks and queue edits end any fade at once (the incoming song
 * stays the current one) and drop any preload, so every control keeps
 * answering. Short songs and songs with unknown lengths play without a fade.
 * Repeat one loops the same song without a crossfade. The Next and Previous
 * buttons from the notification, the lock screen and the headphones go
 * through [seekToNext] and [seekToPrevious] here, which apply the saved
 * Previous button choice and auto-play on skip. Skip silence is set on both
 * decks through [setSkipSilenceEnabled], and [crossfadesSuspended] lets the
 * A-B repeat loop hold crossfades back. Each song's volume is set by a
 * ReplayGain gain inside the deck's audio sink ([ReplayGainAudioProcessor]),
 * read through [replayGainFor] so quiet songs can be made louder as well as
 * loud ones quieter; the deck volume still carries the session volume, audio
 * focus ducking, crossfade gain and the play/pause and sleep fades.
 *
 * Audio focus is handled here for both decks, because two ExoPlayers that
 * both request focus would interrupt each other: play requests focus, a
 * transient loss pauses and resumes on gain, can-duck lowers the volume to
 * 20%, and a permanent loss pauses. Headphone unplug still pauses the active
 * deck through ExoPlayer's becoming-noisy handling. The sleep timer's
 * pause-at-end hold is exposed as [holdAtEndOfMediaItems]; while it is set no
 * crossfade starts.
 */
@OptIn(UnstableApi::class)
class CrossfadePlayer(
    context: Context,
    private val scope: CoroutineScope,
    private val config: () -> CrossfadeConfig,
    private val toolsConfig: () -> PlaybackToolsConfig = { PlaybackToolsConfig() },
    private val replayGainFor: (MediaItem?) -> Float = { 1f },
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) : DelegatingPlayer() {

    /** The audio session of the first deck; PlaybackService attaches an equaliser effect to it. */
    val deckAAudioSessionId: Int = newAudioSessionId(context)

    /** The audio session of the second deck; PlaybackService attaches an equaliser effect to it. */
    val deckBAudioSessionId: Int = newAudioSessionId(context)

    private val gainA = ReplayGainAudioProcessor()
    private val gainB = ReplayGainAudioProcessor()
    private val deckA: ExoPlayer = buildDeck(context, deckAAudioSessionId, gainA)
    private val deckB: ExoPlayer = buildDeck(context, deckBAudioSessionId, gainB)
    private var activeDeck: ExoPlayer = deckA

    private val listeners = LinkedHashSet<Player.Listener>()
    private var logicalVolume = 1f
    private var duckFactor = 1f
    private var gainMediaId: String? = null
    private var gainCheckedAtMs = 0L

    private var fade: Fade? = null
    private var preload: Preload? = null
    private var watchedIndex = -1
    private var skipIndex = -1
    private var holdAtEnd = false
    private var skipSilence = false
    private var crossfadeSuspended = false
    private var released = false
    private var cachedConfig: CrossfadeConfig? = null
    private var cachedConfigAtMs = 0L

    private val audioManager: AudioManager = context.applicationContext.getSystemService(AudioManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change -> handleFocusChange(change) }
    private val focusRequest: AudioFocusRequest by lazy { buildFocusRequest() }
    private var hasFocus = false
    private var focusLostTransiently = false
    private var pausedForTransientLoss = false
    private var focusRetryAtMs = 0L
    private var focusWaitStartMs = -1L
    private var foregroundWaitStartMs = -1L

    /**
     * True while [PlayPauseFadePlayer] reports a pause even though the raw deck
     * is still fading out. Crossfade starts and skip auto-play use this logical
     * state, not the raw deck's playWhenReady.
     */
    var isLogicallyPaused: () -> Boolean = { false }

    private val gainListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (!released && fade == null) refreshSongGain(force = true)
        }
    }

    private val ticker: Job = scope.launch {
        while (isActive) {
            delay(TICK_MS)
            tick()
        }
    }

    init {
        deckA.addListener(gainListener)
        deckB.addListener(gainListener)
    }

    /**
     * While true the active deck pauses at the end of each song instead of
     * moving on (the sleep timer's "stop at end of track"). No crossfade
     * starts while it is set.
     */
    var holdAtEndOfMediaItems: Boolean
        get() = holdAtEnd
        set(value) {
            if (holdAtEnd == value) return
            holdAtEnd = value
            if (released) return
            if (value) {
                if (fade != null) endFadeEarly()
                if (preload != null) cancelPreload()
            }
            activeDeck.pauseAtEndOfMediaItems = value
            otherDeck().pauseAtEndOfMediaItems = false
        }

    /**
     * While true no crossfade starts and any preload or fade is dropped. The
     * A-B repeat loop in the playback tools uses this so it can loop a part
     * near the end of a song.
     */
    var crossfadesSuspended: Boolean
        get() = crossfadeSuspended
        set(value) {
            if (crossfadeSuspended == value) return
            crossfadeSuspended = value
            if (released) return
            if (value) {
                if (fade != null) endFadeEarly()
                if (preload != null) cancelPreload()
            }
        }

    /**
     * How a skip starts playback when auto-play on skip is on. PlaybackService
     * points this at the play/pause fade player, so playback starts with the
     * chosen fade like any other play. On its own it plays the deck directly.
     */
    var startPlaybackAction: () -> Unit = { play() }

    override fun delegate(): Player = activeDeck

    private fun otherDeck(): ExoPlayer = if (activeDeck === deckA) deckB else deckA

    // --- Listeners -------------------------------------------------------------

    override fun addListener(listener: Player.Listener) {
        if (released) return
        if (listeners.add(listener)) activeDeck.addListener(listener)
    }

    override fun removeListener(listener: Player.Listener) {
        if (!listeners.remove(listener)) return
        if (released) return
        activeDeck.removeListener(listener)
        otherDeck().removeListener(listener)
    }

    // --- Play and pause --------------------------------------------------------

    override fun play() = setPlayWhenReady(true)

    override fun pause() = setPlayWhenReady(false)

    override fun setPlayWhenReady(playWhenReady: Boolean) {
        if (released) return
        if (playWhenReady) {
            resume()
        } else {
            // An explicit pause also cancels a pending auto-resume after a
            // transient focus loss.
            pausedForTransientLoss = false
            pauseNow()
        }
    }

    private fun resume() {
        pausedForTransientLoss = false
        activeDeck.play()
        if (activeDeck.playbackState != Player.STATE_IDLE && !hasFocus) {
            // Focus can be refused while the app is in the background, for
            // example when a Quick Settings tile starts playback. Keep the play
            // state so the media foreground service and its notification start,
            // and ask for focus again on the next ticks. The sound stays off
            // (see applyVolumes) until focus is granted.
            focusWaitStartMs = -1L
            foregroundWaitStartMs = -1L
            focusRetryAtMs = 0L
            requestFocus()
        }
        applyVolumes()
    }

    private fun pauseNow() {
        focusWaitStartMs = -1L
        foregroundWaitStartMs = -1L
        focusRetryAtMs = 0L
        if (fade != null) endFadeEarly()
        if (preload != null) cancelPreload()
        activeDeck.pause()
        applyVolumes()
    }

    override fun prepare() {
        if (released) return
        activeDeck.prepare()
    }

    override fun stop() {
        if (released) return
        focusWaitStartMs = -1L
        foregroundWaitStartMs = -1L
        focusRetryAtMs = 0L
        fade = null
        preload = null
        watchReset()
        abandonFocus()
        // A fade that was running held the old deck at the end of its song; the
        // hold belongs to the outgoing deck only.
        activeDeck.pauseAtEndOfMediaItems = holdAtEnd
        otherDeck().pauseAtEndOfMediaItems = false
        activeDeck.stop()
        otherDeck().stop()
        otherDeck().clearMediaItems()
        applyVolumes()
    }

    override fun release() {
        if (released) return
        released = true
        ticker.cancel()
        fade = null
        preload = null
        abandonFocus()
        listeners.clear()
        deckA.release()
        deckB.release()
    }

    // --- Volume ------------------------------------------------------------------

    override fun getVolume(): Float = logicalVolume

    override fun setVolume(volume: Float) {
        logicalVolume = volume.coerceIn(0f, 1f)
        applyVolumes()
    }

    override fun mute() = setVolume(0f)

    override fun unmute() {
        if (logicalVolume == 0f) setVolume(1f)
    }

    /**
     * Applies the session volume, the audio-focus duck and the crossfade
     * curve to the engine volumes of the decks. Outside a fade the active deck
     * gets the full gain and the other deck is silent.
     */
    private fun applyVolumes() {
        if (released) return
        val current = fade
        // Without audio focus nothing is heard: the deck can hold the play state
        // (so the foreground service starts) while the focus request is retried.
        val base = if (hasFocus || pausedForTransientLoss) {
            (logicalVolume * duckFactor).coerceIn(0f, 1f)
        } else {
            0f
        }
        if (current != null) {
            current.oldDeck.volume = (base * current.outGain).coerceIn(0f, 1f)
            current.newDeck.volume = (base * current.inGain).coerceIn(0f, 1f)
        } else {
            activeDeck.volume = base
            otherDeck().volume = 0f
        }
    }

    /** The ReplayGain processor of [deck]. */
    private fun gainProcessorFor(deck: ExoPlayer): ReplayGainAudioProcessor =
        if (deck === deckA) gainA else gainB

    /**
     * Sets the ReplayGain gain for the song on the active deck's audio
     * processor. It is read again about once a second, so a change in
     * Settings or a new loudness result reaches the song that is playing, and
     * at once when the song changes or a fade hands over to the other deck.
     */
    private fun refreshSongGain(force: Boolean) {
        if (released) return
        val item = activeDeck.currentMediaItem
        val id = item?.mediaId ?: ""
        val now = clock()
        if (!force && id == gainMediaId && now >= gainCheckedAtMs && now - gainCheckedAtMs < GAIN_REFRESH_MS) return
        gainMediaId = id
        gainCheckedAtMs = now
        val raw = runCatching { replayGainFor(item) }.getOrDefault(1f)
        val gain = if (raw.isFinite()) raw.coerceIn(0f, MAX_REPLAYGAIN_LINEAR) else 1f
        val processor = gainProcessorFor(activeDeck)
        if (processor.gain != gain) processor.gain = gain
    }

    // --- Playlist and modes -----------------------------------------------------

    override fun setMediaItems(mediaItems: List<MediaItem>) {
        beforeManualChange()
        super.setMediaItems(mediaItems)
        afterManualChange()
    }

    override fun setMediaItems(mediaItems: List<MediaItem>, resetPosition: Boolean) {
        beforeManualChange()
        super.setMediaItems(mediaItems, resetPosition)
        afterManualChange()
    }

    override fun setMediaItems(mediaItems: List<MediaItem>, startIndex: Int, startPositionMs: Long) {
        beforeManualChange()
        super.setMediaItems(mediaItems, startIndex, startPositionMs)
        afterManualChange()
    }

    override fun setMediaItem(mediaItem: MediaItem) {
        beforeManualChange()
        super.setMediaItem(mediaItem)
        afterManualChange()
    }

    override fun setMediaItem(mediaItem: MediaItem, startPositionMs: Long) {
        beforeManualChange()
        super.setMediaItem(mediaItem, startPositionMs)
        afterManualChange()
    }

    override fun setMediaItem(mediaItem: MediaItem, resetPosition: Boolean) {
        beforeManualChange()
        super.setMediaItem(mediaItem, resetPosition)
        afterManualChange()
    }

    override fun addMediaItem(mediaItem: MediaItem) {
        beforeManualChange()
        super.addMediaItem(mediaItem)
        afterManualChange()
    }

    override fun addMediaItem(index: Int, mediaItem: MediaItem) {
        beforeManualChange()
        super.addMediaItem(index, mediaItem)
        afterManualChange()
    }

    override fun addMediaItems(mediaItems: List<MediaItem>) {
        beforeManualChange()
        super.addMediaItems(mediaItems)
        afterManualChange()
    }

    override fun addMediaItems(index: Int, mediaItems: List<MediaItem>) {
        beforeManualChange()
        super.addMediaItems(index, mediaItems)
        afterManualChange()
    }

    override fun moveMediaItem(currentIndex: Int, newIndex: Int) {
        beforeManualChange()
        super.moveMediaItem(currentIndex, newIndex)
        afterManualChange()
    }

    override fun moveMediaItems(fromIndex: Int, toIndex: Int, newIndex: Int) {
        beforeManualChange()
        super.moveMediaItems(fromIndex, toIndex, newIndex)
        afterManualChange()
    }

    override fun replaceMediaItem(index: Int, mediaItem: MediaItem) {
        beforeManualChange()
        super.replaceMediaItem(index, mediaItem)
        afterManualChange()
    }

    override fun replaceMediaItems(fromIndex: Int, toIndex: Int, mediaItems: List<MediaItem>) {
        beforeManualChange()
        super.replaceMediaItems(fromIndex, toIndex, mediaItems)
        afterManualChange()
    }

    override fun removeMediaItem(index: Int) {
        beforeManualChange()
        super.removeMediaItem(index)
        afterManualChange()
    }

    override fun removeMediaItems(fromIndex: Int, toIndex: Int) {
        beforeManualChange()
        super.removeMediaItems(fromIndex, toIndex)
        afterManualChange()
    }

    override fun clearMediaItems() {
        beforeManualChange()
        super.clearMediaItems()
        afterManualChange()
    }

    override fun setRepeatMode(repeatMode: Int) {
        if (released) return
        activeDeck.repeatMode = repeatMode
        otherDeck().repeatMode = repeatMode
    }

    override fun setShuffleModeEnabled(shuffleModeEnabled: Boolean) {
        if (released) return
        if (activeDeck.shuffleModeEnabled == shuffleModeEnabled) return
        beforeManualChange()
        activeDeck.shuffleModeEnabled = shuffleModeEnabled
        otherDeck().shuffleModeEnabled = shuffleModeEnabled
        afterManualChange()
    }

    override fun setPlaybackParameters(playbackParameters: androidx.media3.common.PlaybackParameters) {
        if (released) return
        activeDeck.playbackParameters = playbackParameters
        // During a fade the other deck is the outgoing song finishing its
        // tail; a change meant for the new song must not change it.
        if (fade == null) otherDeck().playbackParameters = playbackParameters
    }

    override fun setPlaybackSpeed(speed: Float) {
        if (released) return
        activeDeck.setPlaybackSpeed(speed)
        if (fade == null) otherDeck().setPlaybackSpeed(speed)
    }

    override fun setAudioAttributes(audioAttributes: AudioAttributes, handleAudioFocus: Boolean) {
        if (released) return
        // Focus is handled for both decks here, never by an ExoPlayer itself.
        activeDeck.setAudioAttributes(audioAttributes, false)
        otherDeck().setAudioAttributes(audioAttributes, false)
    }

    // --- Playback tools -----------------------------------------------------------

    /** Turns ExoPlayer's skip silence on or off on both decks. */
    fun setSkipSilenceEnabled(enabled: Boolean) {
        skipSilence = enabled
        if (released) return
        deckA.setSkipSilenceEnabled(enabled)
        deckB.setSkipSilenceEnabled(enabled)
    }

    /**
     * Asks both decks to send their audio to [device] (the output picker in
     * the app), or lets the phone route audio again when it is null. This only
     * affects this app's sound; Android decides the final route and may ignore
     * the hint for some outputs.
     */
    fun setPreferredAudioOutput(device: AudioDeviceInfo?) {
        if (released) return
        runCatching { deckA.setPreferredAudioDevice(device) }
        runCatching { deckB.setPreferredAudioDevice(device) }
    }

    /** Whether skip silence is on. */
    fun isSkipSilenceEnabled(): Boolean = skipSilence

    // --- Skipping and seeking ---------------------------------------------------

    override fun seekToDefaultPosition() {
        beforeManualChange()
        super.seekToDefaultPosition()
        afterManualChange()
    }

    override fun seekToDefaultPosition(mediaItemIndex: Int) {
        beforeManualChange()
        super.seekToDefaultPosition(mediaItemIndex)
        afterManualChange()
    }

    override fun seekTo(positionMs: Long) {
        beforeManualChange()
        super.seekTo(positionMs)
        afterManualChange()
    }

    override fun seekTo(mediaItemIndex: Int, positionMs: Long) {
        beforeManualChange()
        super.seekTo(mediaItemIndex, positionMs)
        afterManualChange()
    }

    /**
     * Seeks the current song to [positionMs] without ending a running
     * crossfade. The long-track keeper uses it to resume a long track that is
     * fading in, so the fade runs to its usual end. Outside a fade this is the
     * same as [seekTo].
     */
    fun seekInFade(positionMs: Long) {
        if (released) return
        if (fade == null) {
            seekTo(positionMs)
            return
        }
        activeDeck.seekTo(positionMs)
    }

    override fun seekBack() {
        beforeManualChange()
        super.seekBack()
        afterManualChange()
    }

    override fun seekForward() {
        beforeManualChange()
        super.seekForward()
        afterManualChange()
    }

    // Next and Previous as buttons: from the app, the notification, the lock
    // screen and the headphones. They move through the queue the same way the
    // app's own buttons do.

    /**
     * The Next button: moves to the next song, wrapping at the end when repeat
     * or the circular queue is on, and starts playback when auto-play on skip
     * is on and the player is paused.
     */
    override fun seekToNext() = skipNext()

    override fun seekToNextMediaItem() = skipNext()

    /**
     * The Previous button: restarts the current song when the Previous button
     * setting says so, otherwise goes back a song; and starts playback when
     * auto-play on skip is on and the player is paused.
     */
    override fun seekToPrevious() = skipPrevious(fromButton = true)

    /** Moves to the previous song, without the restart-first behaviour of the Previous button. */
    override fun seekToPreviousMediaItem() = skipPrevious(fromButton = false)

    private fun skipNext() {
        if (released) return
        val active = activeDeck
        val count = active.mediaItemCount
        val index = active.currentMediaItemIndex
        if (index !in 0 until count) return
        if (active.shuffleModeEnabled) {
            val next = active.nextMediaItemIndex
            if (next == C.INDEX_UNSET || next == index) return
            seekTo(next, 0L)
        } else {
            val target = nextIndex(index, count, repeatModeOf(active), auto = false) ?: return
            seekTo(target, 0L)
        }
        playAfterSkip()
    }

    private fun skipPrevious(fromButton: Boolean) {
        if (released) return
        val active = activeDeck
        val count = active.mediaItemCount
        val index = active.currentMediaItemIndex
        if (index !in 0 until count) return
        val position = active.currentPosition.coerceAtLeast(0L)
        val mode = toolsConfig().previousButtonMode
        val restart = fromButton && previousAction(mode, position) == PreviousAction.RestartTrack
        if (restart) {
            seekTo(index, 0L)
            playAfterSkip()
            return
        }
        val target = if (active.shuffleModeEnabled) {
            val previous = active.previousMediaItemIndex
            if (previous == C.INDEX_UNSET || previous == index) index else previous
        } else {
            previousIndex(index, count, repeatModeOf(active)) ?: index
        }
        seekTo(target, 0L)
        playAfterSkip()
    }

    /** Starts playback after a skip when auto-play on skip is on or playback already runs. */
    private fun playAfterSkip() {
        if (released) return
        val tools = toolsConfig()
        val paused = !activeDeck.playWhenReady || isLogicallyPaused()
        if (!shouldPlayAfterSkip(tools.autoPlayOnSkip, !paused)) return
        if (paused) startPlaybackAction()
    }

    private fun repeatModeOf(deck: ExoPlayer): RepeatMode = when (deck.repeatMode) {
        Player.REPEAT_MODE_ONE -> RepeatMode.One
        Player.REPEAT_MODE_ALL -> RepeatMode.All
        else -> RepeatMode.Off
    }

    /**
     * Drops a running fade and any preload before a manual change. A running
     * fade ends in favour of the incoming song, which is already the logical
     * current song.
     */
    private fun beforeManualChange() {
        if (released) return
        if (fade != null) endFadeEarly()
        if (preload != null) cancelPreload()
        skipIndex = -1
    }

    private fun afterManualChange() {
        skipIndex = -1
        refreshSongGain(force = true)
    }

    private fun watchReset() {
        watchedIndex = -1
        skipIndex = -1
    }

    // --- The watcher -------------------------------------------------------------

    private fun tick() {
        if (released) return
        refreshSongGain(force = false)
        val active = activeDeck
        if (fade != null) {
            advanceFade()
            return
        }
        if (active.playbackState == Player.STATE_IDLE) return
        if (holdAtEnd) {
            if (preload != null) cancelPreload()
            return
        }
        if (crossfadeSuspended) {
            if (preload != null) cancelPreload()
            return
        }
        // A play command can arrive before prepare, or while the app is still in
        // the background: ask for focus once the active deck has something to
        // play, and keep asking while it is refused. Retries stay quick for the
        // first few seconds and while the app is in the foreground, so the
        // foreground service that starts with playback can let the next request
        // through. Once the app has been in the foreground for the whole quick
        // window and focus is still refused (for example during a phone call),
        // playback pauses instead of sitting silently in the playing state. In
        // the background the retries slow down and the wait goes on.
        if (active.playWhenReady && !hasFocus && !pausedForTransientLoss) {
            val now = clock()
            if (focusWaitStartMs < 0L) focusWaitStartMs = now
            val waitedMs = (now - focusWaitStartMs).coerceAtLeast(0L)
            val foregroundMs = if (isAppInForeground()) {
                if (foregroundWaitStartMs < 0L) foregroundWaitStartMs = now
                (now - foregroundWaitStartMs).coerceAtLeast(0L)
            } else {
                foregroundWaitStartMs = -1L
                null
            }
            if (now >= focusRetryAtMs) {
                requestFocus()
                if (!hasFocus) focusRetryAtMs = now + focusRetryDelayMs(waitedMs, appInForeground = foregroundMs != null)
            }
            if (!hasFocus && shouldPauseWithoutFocus(foregroundMs)) {
                // Focus is refused in the foreground: pause, so the app does not
                // sit silently in the playing state. The next Play tries again.
                pauseNow()
                return
            }
            applyVolumes()
            if (!hasFocus) return
        }
        val count = active.mediaItemCount
        val index = active.currentMediaItemIndex
        if (index !in 0 until count) {
            if (preload != null) cancelPreload()
            return
        }
        if (index != watchedIndex) {
            watchedIndex = index
            skipIndex = -1
            if (preload != null) cancelPreload()
        }
        if (!active.isPlaying || isLogicallyPaused()) return
        if (preload == null && index == skipIndex) return
        val duration = active.duration
        if (duration == C.TIME_UNSET || duration <= 0L) {
            if (preload != null) cancelPreload()
            return
        }
        val remaining = duration - active.currentPosition.coerceAtLeast(0L)
        val target = nextCrossfadeIndex(active)
        if (target == null) {
            if (preload != null) cancelPreload()
            return
        }
        val fromItem = active.currentMediaItem
        val fromId = fromItem?.mediaId?.toLongOrNull()
        val toItem = active.getMediaItemAt(target)
        val toId = toItem.mediaId.toLongOrNull()
        if (fromId == null || toId == null) {
            if (preload != null) cancelPreload()
            return
        }
        // Both tracks ride in the media items' extras, including their tempo
        // tags (0.0 when the file has none).
        val fromTrack = fromItem?.let { TrackMediaItem.toTrack(it) }
        val toTrack = TrackMediaItem.toTrack(toItem)
        val toDurationMs = toTrack?.durationMs ?: 0L
        val decision = crossfadeDecision(
            fromId = fromId,
            toId = toId,
            fromDurationMs = duration,
            toDurationMs = toDurationMs,
            config = currentConfig(),
            fromBpm = fromTrack?.bpm ?: 0.0,
            toBpm = toTrack?.bpm ?: 0.0,
        )
        if (decision.durationMs <= 0) {
            if (preload != null) cancelPreload()
            return
        }
        val planned = preload
        if (planned == null) {
            if (index == skipIndex) return
            if (remaining <= decision.durationMs + PRELOAD_LEAD_MS) {
                if (startPreload(target)) {
                    preload = Preload(
                        toIndex = target,
                        fromIndex = index,
                        durationMs = decision.durationMs.toLong(),
                        curve = decision.curve,
                        deck = otherDeck(),
                    )
                } else {
                    skipIndex = index
                }
            }
            return
        }
        // A preload exists. Drop it if the song, the target or the settings
        // changed, or if playback moved back out of the fade window.
        if (planned.toIndex != target || planned.fromIndex != index ||
            planned.durationMs != decision.durationMs.toLong() || planned.curve != decision.curve
        ) {
            cancelPreload()
            return
        }
        if (remaining > planned.durationMs + PRELOAD_LEAD_MS + SEEK_BACK_MARGIN_MS) {
            cancelPreload()
            return
        }
        if (remaining <= planned.durationMs) {
            val incoming = planned.deck
            if (remaining < START_FADE_FLOOR_MS) {
                cancelPreload()
                skipIndex = index
                return
            }
            if (incoming.playbackState == Player.STATE_READY) {
                startFade(active, planned, remaining)
            } else if (remaining <= ABANDON_FADE_MS) {
                // The incoming deck never got ready: let the active deck
                // carry on and play the next song gaplessly.
                cancelPreload()
                skipIndex = index
            }
        }
    }

    /**
     * The Settings values for a transition. The watcher runs many times a
     * second, so the saved values are re-read about once a second and when
     * the clock jumps back.
     */
    private fun currentConfig(): CrossfadeConfig {
        val now = clock()
        val cached = cachedConfig
        if (cached != null && now >= cachedConfigAtMs && now - cachedConfigAtMs < CONFIG_REFRESH_MS) {
            return cached
        }
        val fresh = config()
        cachedConfig = fresh
        cachedConfigAtMs = now
        return fresh
    }

    /**
     * The next song when the active song ends by itself, or null when there is
     * no crossfade target. Repeat one loops the same song, so it returns null.
     */
    private fun nextCrossfadeIndex(active: ExoPlayer): Int? {
        val count = active.mediaItemCount
        val index = active.currentMediaItemIndex
        if (index !in 0 until count) return null
        if (active.shuffleModeEnabled) {
            val next = active.nextMediaItemIndex
            return if (next == C.INDEX_UNSET || next == index) null else next
        }
        return autoNextIndex(index, count, repeatModeOf(active))
    }

    private fun startPreload(toIndex: Int): Boolean {
        val source = activeDeck
        val other = otherDeck()
        val count = source.mediaItemCount
        if (toIndex !in 0 until count) return false
        return try {
            other.stop()
            val items = ArrayList<MediaItem>(count)
            for (i in 0 until count) items.add(source.getMediaItemAt(i))
            other.setMediaItems(items, toIndex, 0L)
            other.repeatMode = source.repeatMode
            other.shuffleModeEnabled = false
            other.playbackParameters = source.playbackParameters
            other.pauseAtEndOfMediaItems = false
            other.volume = 0f
            other.prepare()
            other.playWhenReady = false
            // Keep the source's shuffle setting without moving off the
            // prepared song. (The app shuffles the queue itself, so this is
            // normally false on both decks.)
            other.shuffleModeEnabled = source.shuffleModeEnabled
            true
        } catch (e: RuntimeException) {
            false
        }
    }

    private fun cancelPreload() {
        preload = null
        if (fade == null) parkOther()
    }

    /**
     * Stops and empties the deck that is not the active one. After a fade it
     * holds the finished outgoing song; before a fade it holds a dropped
     * preload.
     */
    private fun parkOther() {
        val other = otherDeck()
        other.stop()
        other.clearMediaItems()
        other.pauseAtEndOfMediaItems = false
        other.volume = 0f
    }

    // --- The fade ------------------------------------------------------------------

    /**
     * Starts the crossfade: the incoming deck begins playing the next song at
     * once and becomes the session deck, while the outgoing deck keeps playing
     * its tail at a falling volume.
     */
    private fun startFade(old: ExoPlayer, planned: Preload, remainingMs: Long) {
        val incoming = planned.deck
        val durationMs = minOf(planned.durationMs, remainingMs).coerceAtLeast(MIN_START_FADE_MS)
        preload = null

        val oldIndex = old.currentMediaItemIndex
        val oldItem = old.currentMediaItem
        val oldPosition = old.currentPosition.coerceAtLeast(0L)

        incoming.pauseAtEndOfMediaItems = false
        incoming.volume = 0f
        incoming.play()
        // Hold the outgoing deck at the end of its own song for the length of
        // the fade. Its list still holds the songs after it (and repeat may be
        // on), so without the hold it would move on to the next song or loop
        // when its tail runs out, and the fade would go on with both decks
        // playing the next song at different places.
        old.pauseAtEndOfMediaItems = true

        val currentListeners = listeners.toList()
        for (listener in currentListeners) {
            old.removeListener(listener)
            incoming.addListener(listener)
        }
        activeDeck = incoming
        refreshSongGain(force = true)
        fade = Fade(
            oldDeck = old,
            newDeck = incoming,
            startMs = clock(),
            durationMs = durationMs,
            oldIndex = oldIndex,
            oldStartPositionMs = oldPosition,
            oldEndPositionMs = oldPosition + durationMs,
            curve = planned.curve,
        )
        watchedIndex = planned.toIndex
        skipIndex = -1
        applyVolumes()

        val newItem = incoming.currentMediaItem
        val newIndex = incoming.currentMediaItemIndex
        val newPosition = incoming.currentPosition.coerceAtLeast(0L)
        val oldInfo = positionInfo(old, oldItem, oldIndex, oldPosition)
        val newInfo = positionInfo(incoming, newItem, newIndex, newPosition)
        for (listener in currentListeners) {
            listener.onMediaItemTransition(newItem, Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
            listener.onPositionDiscontinuity(oldInfo, newInfo, Player.DISCONTINUITY_REASON_AUTO_TRANSITION)
            val metadata: MediaMetadata? = newItem?.mediaMetadata
            if (metadata != null) listener.onMediaMetadataChanged(metadata)
        }
    }

    private fun advanceFade() {
        val current = fade ?: return
        val old = current.oldDeck
        val incoming = current.newDeck
        val elapsed = (clock() - current.startMs).coerceAtLeast(0L)
        val oldEnded = old.playbackState == Player.STATE_ENDED || old.playbackState == Player.STATE_IDLE
        val progress = if (oldEnded) {
            1f
        } else if (current.oldEndPositionMs > current.oldStartPositionMs) {
            crossfadeProgress(
                startPositionMs = current.oldStartPositionMs,
                endPositionMs = current.oldEndPositionMs,
                positionMs = old.currentPosition.coerceAtLeast(0L),
            )
        } else {
            (elapsed.toFloat() / current.durationMs.toFloat()).coerceIn(0f, 1f)
        }
        current.outGain = crossfadeGain(current.curve, progress, incoming = false)
        current.inGain = crossfadeGain(current.curve, progress, incoming = true)
        applyVolumes()
        val incomingStopped = !incoming.playWhenReady ||
            incoming.playbackState == Player.STATE_IDLE ||
            incoming.playbackState == Player.STATE_ENDED
        val finished = crossfadeShouldEnd(
            elapsedMs = elapsed,
            durationMs = current.durationMs,
            progress = progress,
            oldEnded = oldEnded,
            oldStillPlaying = old.playWhenReady,
            oldOnSameSong = old.currentMediaItemIndex == current.oldIndex,
            incomingStopped = incomingStopped,
        )
        if (finished) endFadeEarly()
    }

    /**
     * Ends a fade at once. The incoming deck is already the active deck, so
     * it simply stays at full volume; the outgoing deck is silenced and parked.
     */
    private fun endFadeEarly() {
        val current = fade ?: return
        fade = null
        current.outGain = 0f
        current.inGain = 1f
        current.oldDeck.volume = 0f
        current.oldDeck.pauseAtEndOfMediaItems = false
        current.oldDeck.stop()
        current.oldDeck.clearMediaItems()
        current.oldDeck.volume = 0f
        applyVolumes()
    }

    // --- Audio focus ---------------------------------------------------------------

    private fun buildFocusRequest(): AudioFocusRequest =
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                PlatformAudioAttributes.Builder()
                    .setUsage(PlatformAudioAttributes.USAGE_MEDIA)
                    .setContentType(PlatformAudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAcceptsDelayedFocusGain(false)
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener(focusListener, mainHandler)
            .build()

    private fun requestFocus(): Boolean {
        if (hasFocus && !focusLostTransiently) return true
        val result = audioManager.requestAudioFocus(focusRequest)
        val granted = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED ||
            result == AudioManager.AUDIOFOCUS_REQUEST_DELAYED
        if (granted) {
            hasFocus = true
            focusLostTransiently = false
            focusWaitStartMs = -1L
            foregroundWaitStartMs = -1L
            focusRetryAtMs = 0L
        }
        return granted
    }

    /**
     * True while the app counts as being in the foreground: its screen is
     * showing or a foreground service (the playing music service) runs. Audio
     * focus can be refused while the app is still in the background; a refusal
     * after that is real, for example during a phone call.
     */
    private fun isAppInForeground(): Boolean {
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        return info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE
    }

    private fun abandonFocus() {
        if (hasFocus) {
            runCatching { audioManager.abandonAudioFocusRequest(focusRequest) }
        }
        hasFocus = false
        focusLostTransiently = false
        pausedForTransientLoss = false
        duckFactor = 1f
    }

    private fun handleFocusChange(change: Int) {
        if (released) return
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasFocus = true
                focusLostTransiently = false
                duckFactor = 1f
                val resume = pausedForTransientLoss
                pausedForTransientLoss = false
                applyVolumes()
                if (resume && !activeDeck.playWhenReady) activeDeck.play()
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                abandonFocus()
                pauseNow()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                focusLostTransiently = true
                duckFactor = 1f
                if (activeDeck.playWhenReady || fade != null) {
                    pausedForTransientLoss = true
                    pauseNow()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                duckFactor = DUCK_FACTOR
                applyVolumes()
            }
        }
    }

    // --- Helpers ---------------------------------------------------------------------

    private fun positionInfo(deck: ExoPlayer, item: MediaItem?, index: Int, positionMs: Long): Player.PositionInfo {
        val safeIndex = index.coerceAtLeast(0)
        val timeline = deck.currentTimeline
        var windowUid: Any? = null
        var periodUid: Any? = null
        var periodIndex = safeIndex
        if (!timeline.isEmpty && safeIndex < timeline.windowCount) {
            val window = timeline.getWindow(safeIndex, Timeline.Window())
            windowUid = window.uid
            periodIndex = window.firstPeriodIndex.coerceAtLeast(0)
            if (periodIndex < timeline.periodCount) {
                periodUid = timeline.getPeriod(periodIndex, Timeline.Period()).uid
            }
        }
        val position = positionMs.coerceAtLeast(0L)
        return Player.PositionInfo(
            windowUid,
            safeIndex,
            item,
            periodUid,
            periodIndex,
            position,
            position,
            C.INDEX_UNSET,
            C.INDEX_UNSET,
        )
    }

    private fun buildDeck(
        context: Context,
        audioSessionId: Int,
        gainProcessor: ReplayGainAudioProcessor,
    ): ExoPlayer {
        val appContext = context.applicationContext
        val deck = ExoPlayer.Builder(appContext, ReplayGainRenderersFactory(appContext, gainProcessor))
            .setAudioAttributes(deckAudioAttributes(), /* handleAudioFocus = */ false)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        if (audioSessionId > 0) deck.setAudioSessionId(audioSessionId)
        return deck
    }

    /** A new audio session id for a deck, so the equaliser can attach to it. */
    private fun newAudioSessionId(context: Context): Int {
        val generated = runCatching {
            context.applicationContext.getSystemService(AudioManager::class.java)?.generateAudioSessionId()
        }.getOrNull()
        return if (generated != null && generated > 0) {
            generated
        } else {
            (System.nanoTime() and 0xFFFFF).toInt().coerceAtLeast(1)
        }
    }

    private data class Preload(
        val toIndex: Int,
        val fromIndex: Int,
        val durationMs: Long,
        val curve: CrossfadeCurve,
        val deck: ExoPlayer,
    )

    private class Fade(
        val oldDeck: ExoPlayer,
        val newDeck: ExoPlayer,
        val startMs: Long,
        val durationMs: Long,
        val oldIndex: Int,
        val oldStartPositionMs: Long,
        val oldEndPositionMs: Long,
        val curve: CrossfadeCurve,
        var outGain: Float = 1f,
        var inGain: Float = 0f,
    )

    private companion object {
        /** How often the watcher checks the playing deck. */
        const val TICK_MS = 40L

        /** Prepare the next song this long before its fade would start. */
        const val PRELOAD_LEAD_MS = 3_000L

        /** Drop a preload when playback moved this far back out of the fade window. */
        const val SEEK_BACK_MARGIN_MS = 3_000L

        /** Never start a fade with less time than this left on the song. */
        const val START_FADE_FLOOR_MS = 250L

        /** If the incoming deck is still not ready with this much left, skip the fade. */
        const val ABANDON_FADE_MS = 1_000L

        /** A fade that starts late still lasts at least this long. */
        const val MIN_START_FADE_MS = 300L

        /** Volume used while another app ducks us. */
        const val DUCK_FACTOR = 0.2f

        /** How long the cached Settings values are used before they are read again. */
        const val CONFIG_REFRESH_MS = 1_000L

        /** How long a song's ReplayGain gain is kept before it is read again. */
        const val GAIN_REFRESH_MS = 1_000L

        /** The largest ReplayGain multiplier accepted (about +24 dB). */
        const val MAX_REPLAYGAIN_LINEAR = 16f
    }
}

/** The audio attributes of both decks: music played as media. */
internal fun deckAudioAttributes(): AudioAttributes =
    AudioAttributes.Builder()
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .setUsage(C.USAGE_MEDIA)
        .build()
