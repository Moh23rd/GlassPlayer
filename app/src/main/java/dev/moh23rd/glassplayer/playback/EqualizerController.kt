package dev.moh23rd.glassplayer.playback

import android.content.Context
import android.media.audiofx.Equalizer
import android.os.Bundle
import dev.moh23rd.glassplayer.settings.AppSettings

/**
 * Runs the system equaliser inside PlaybackService.
 *
 * The player has two audio decks (for crossfades), each with its own audio
 * session. One [Equalizer] effect is attached to each session, and every
 * change is made on both, so the equaliser keeps working across a crossfade.
 * The effect is the platform's (`android.media.audiofx.Equalizer`): its bands
 * and presets come from the device. When a device has no equaliser the
 * controller publishes `available = false` and the UI explains that.
 *
 * The on/off state, the chosen preset and the band levels are saved in the
 * settings, so they survive a service restart. Choosing a preset replaces the
 * band levels with the device's values for it; moving a band switches to
 * "Custom" ([EQ_PRESET_CUSTOM]); reset puts every band at 0 dB.
 *
 * The state is published to [EqualizerSession] for the Now Playing sheet and
 * the Settings card. Commands arrive from the UI through the MediaSession
 * ([EqualizerCommands]).
 */
class EqualizerController(
    context: Context,
    sessionIdA: Int,
    sessionIdB: Int,
) {
    private val context = context.applicationContext
    private val effects = ArrayList<Equalizer>()

    private var ready = false
    private var available = false
    private var enabled = AppSettings.equalizerEnabled(this.context)
    private var preset = sanitizeEqPreset(AppSettings.equalizerPreset(this.context))
    private var devicePresetNames: List<String> = emptyList()
    private var bandLevels: List<Short> = emptyList()
    private var minLevel: Short = EQ_LEVEL_MIN_MB.toShort()
    private var maxLevel: Short = EQ_LEVEL_MAX_MB.toShort()
    private var bandCenterHz: List<Int> = emptyList()
    private var bandRangeHz: List<Pair<Int, Int>> = emptyList()

    init {
        setup(sessionIdA, sessionIdB)
    }

    /** Runs a command sent from the UI through the MediaSession. */
    fun handleCommand(action: String, args: Bundle) {
        when (action) {
            EqualizerCommands.ACTION_SET_ENABLED ->
                setEnabled(args.getBoolean(EqualizerCommands.EXTRA_ENABLED, enabled))
            EqualizerCommands.ACTION_SELECT_PRESET ->
                selectPreset(args.getInt(EqualizerCommands.EXTRA_PRESET, preset))
            EqualizerCommands.ACTION_SET_BAND ->
                setBand(
                    args.getInt(EqualizerCommands.EXTRA_BAND, -1),
                    args.getInt(EqualizerCommands.EXTRA_LEVEL_MB, 0),
                )
            EqualizerCommands.ACTION_RESET -> reset()
        }
    }

    /** Releases the effects when the service is destroyed. */
    fun release() {
        releaseEffects()
        ready = false
        available = false
        EqualizerSession.reset()
    }

    // --- Setup -----------------------------------------------------------------

    private fun setup(sessionIdA: Int, sessionIdB: Int) {
        ready = true
        val first = createEffect(sessionIdA)
        if (first == null) {
            available = false
            publish()
            return
        }
        effects.add(first)
        if (sessionIdB != sessionIdA) createEffect(sessionIdB)?.let { effects.add(it) }
        available = true
        val count = runCatching { first.numberOfBands.toInt() }.getOrDefault(0)
        if (count <= 0) {
            releaseEffects()
            available = false
            publish()
            return
        }
        val range = runCatching { first.bandLevelRange }.getOrNull()
        if (range != null && range.size >= 2) {
            minLevel = range[0]
            maxLevel = range[1]
        }
        devicePresetNames = runCatching {
            (0 until first.numberOfPresets.toInt()).map { index ->
                runCatching { first.getPresetName(index.toShort()) }.getOrDefault("Preset ${index + 1}")
            }
        }.getOrDefault(emptyList())
        bandCenterHz = (0 until count).map { index ->
            runCatching { first.getCenterFreq(index.toShort()) / 1000 }.getOrDefault(0)
        }
        bandRangeHz = (0 until count).map { index ->
            val rangeHz = runCatching { first.getBandFreqRange(index.toShort()) }.getOrNull()
            if (rangeHz != null && rangeHz.size >= 2) {
                (rangeHz[0] / 1000) to (rangeHz[1] / 1000)
            } else {
                0 to 0
            }
        }
        val savedBands = AppSettings.equalizerBands(context)
        val validPreset = preset in devicePresetNames.indices
        if (validPreset) {
            effects.forEach { effect -> runCatching { effect.usePreset(preset.toShort()) } }
        } else {
            preset = EQ_PRESET_CUSTOM
        }
        if (preset == EQ_PRESET_CUSTOM && savedBands.size == count) {
            effects.forEach { effect ->
                savedBands.forEachIndexed { index, level ->
                    runCatching {
                        effect.setBandLevel(
                            index.toShort(),
                            sanitizeEqLevel(level.toInt(), minLevel.toInt(), maxLevel.toInt()),
                        )
                    }
                }
            }
        }
        bandLevels = readBands(first, count)
        effects.forEach { effect -> runCatching { effect.enabled = enabled } }
        publish()
    }

    private fun createEffect(sessionId: Int): Equalizer? = runCatching {
        Equalizer(0, sessionId).also { effect -> runCatching { effect.enabled = enabled } }
    }.getOrNull()

    private fun readBands(effect: Equalizer, count: Int): List<Short> =
        (0 until count).map { index -> runCatching { effect.getBandLevel(index.toShort()) }.getOrDefault(0) }

    private fun releaseEffects() {
        effects.forEach { effect ->
            runCatching {
                effect.enabled = false
                effect.release()
            }
        }
        effects.clear()
    }

    // --- Commands ----------------------------------------------------------------

    private fun setEnabled(on: Boolean) {
        if (!available) return
        enabled = on
        effects.forEach { effect -> runCatching { effect.enabled = on } }
        save()
        publish()
    }

    private fun selectPreset(choice: Int) {
        if (!available) return
        val clean = sanitizeEqPreset(choice)
        if (clean == EQ_PRESET_CUSTOM) {
            preset = clean
            save()
            publish()
            return
        }
        if (clean !in devicePresetNames.indices) return
        effects.forEach { effect -> runCatching { effect.usePreset(clean.toShort()) } }
        preset = clean
        bandLevels = effects.firstOrNull()?.let { readBands(it, bandLevels.size) } ?: bandLevels
        save()
        publish()
    }

    private fun setBand(index: Int, levelMb: Int) {
        if (!available) return
        if (index !in bandLevels.indices) return
        val clamped = sanitizeEqLevel(levelMb, minLevel.toInt(), maxLevel.toInt())
        effects.forEach { effect -> runCatching { effect.setBandLevel(index.toShort(), clamped) } }
        preset = EQ_PRESET_CUSTOM
        bandLevels = bandLevels.toMutableList().also { it[index] = clamped }
        save()
        publish()
    }

    private fun reset() {
        if (!available) return
        val flat = sanitizeEqLevel(0, minLevel.toInt(), maxLevel.toInt())
        effects.forEach { effect ->
            bandLevels.indices.forEach { index ->
                runCatching { effect.setBandLevel(index.toShort(), flat) }
            }
        }
        preset = EQ_PRESET_CUSTOM
        bandLevels = List(bandLevels.size) { flat }
        save()
        publish()
    }

    private fun save() {
        AppSettings.setEqualizerEnabled(context, enabled)
        AppSettings.setEqualizerPreset(context, preset)
        AppSettings.setEqualizerBands(context, bandLevels)
    }

    private fun publish() {
        EqualizerSession.publish(
            EqualizerSnapshot(
                ready = ready,
                available = available,
                enabled = enabled,
                preset = preset,
                presetNames = devicePresetNames,
                bandLevelsMb = bandLevels,
                minLevelMb = minLevel,
                maxLevelMb = maxLevel,
                bandCenterHz = bandCenterHz,
                bandRangeHz = bandRangeHz,
            ),
        )
    }
}
