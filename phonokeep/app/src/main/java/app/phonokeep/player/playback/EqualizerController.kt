package app.phonokeep.player.playback

import android.content.Context
import android.media.audiofx.Equalizer
import android.os.Bundle
import app.phonokeep.player.settings.AppSettings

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
 * The on/off state, the chosen preset and the band levels of the app
 * equaliser are saved in the settings, so they survive a service restart.
 * Choosing a preset replaces the band levels with the device's values for it;
 * moving a band switches to "Custom" ([EQ_PRESET_CUSTOM]); reset puts every
 * band at 0 dB.
 *
 * A playlist can carry its own equaliser. While such a playlist plays, the
 * app sends it as an **override** ([setOverride]): the effects follow the
 * playlist's settings instead of the app equaliser, and the snapshot names the
 * playlist ([EqualizerSnapshot.overrideName]). Clearing the override (or
 * playing from anywhere else) returns to the saved app equaliser. Changing
 * any control while an override is active takes the override's values over
 * as the app equaliser first, so the sound stays the same and the change
 * applies at once.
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

    /** The saved app equaliser settings (what the controls edit). */
    private var base = AppSettings.equalizerSettings(this.context)

    /** The playlist equaliser in use right now, or null when the app equaliser plays. */
    private var override: EqualizerSettings? = null
    private var overrideName: String? = null

    private var devicePresetNames: List<String> = emptyList()
    private var minLevel: Short = EQ_LEVEL_MIN_MB.toShort()
    private var maxLevel: Short = EQ_LEVEL_MAX_MB.toShort()
    private var bandCenterHz: List<Int> = emptyList()
    private var bandRangeHz: List<Pair<Int, Int>> = emptyList()
    private var presetBandLevels: List<List<Short>> = emptyList()
    private var bandCount = 0

    // What the effects play now: the override while one is active, else base.
    private var enabled = false
    private var preset = sanitizeEqPreset(base.preset)
    private var bandLevels: List<Short> = base.bandLevelsMb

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
            EqualizerCommands.ACTION_SET_OVERRIDE -> handleOverrideCommand(args)
        }
    }

    /**
     * Uses [settings] (a playlist's own equaliser) instead of the app
     * equaliser, or returns to the app equaliser when [settings] is null.
     * [name] is the playlist name shown in the controls while the override
     * is active. The override is not saved: it lasts while the playlist plays.
     */
    fun setOverride(settings: EqualizerSettings?, name: String? = null) {
        override = settings
        overrideName = if (settings != null) name?.takeIf { it.isNotBlank() } else null
        val active = settings ?: base
        if (available) {
            apply(active)
        } else {
            enabled = active.enabled
            preset = sanitizeEqPreset(active.preset)
            bandLevels = active.bandLevelsMb
        }
        publish()
    }

    /** Reloads the saved app equaliser and clears any playlist override (after a backup restore). */
    fun reloadFromSettings() {
        base = AppSettings.equalizerSettings(context)
        override = null
        overrideName = null
        val active = base
        if (available) {
            apply(active)
        } else {
            enabled = active.enabled
            preset = sanitizeEqPreset(active.preset)
            bandLevels = active.bandLevelsMb
        }
        publish()
    }

    /** Releases the effects when the service is destroyed. */
    fun release() {
        releaseEffects()
        override = null
        overrideName = null
        ready = false
        available = false
        EqualizerSession.reset()
    }

    // --- Setup -----------------------------------------------------------------

    private fun setup(sessionIdA: Int, sessionIdB: Int) {
        ready = true
        base = AppSettings.equalizerSettings(context)
        enabled = base.enabled
        preset = sanitizeEqPreset(base.preset)
        bandLevels = base.bandLevelsMb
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
        bandCount = count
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
        // Read each device preset's bands once so the playlist equaliser sheet
        // can show them. The active curve is re-applied right after.
        presetBandLevels = devicePresetNames.indices.map { index ->
            effects.forEach { effect -> runCatching { effect.usePreset(index.toShort()) } }
            effects.firstOrNull()?.let { readBands(it, count) } ?: emptyList()
        }
        apply(override ?: base)
        publish()
    }

    private fun createEffect(sessionId: Int): Equalizer? = runCatching {
        Equalizer(0, sessionId).also { effect -> runCatching { effect.enabled = base.enabled } }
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

    /**
     * Makes both effects follow [eq]: its preset when the device knows that
     * preset (the device's band values for the preset are read back), else
     * Custom with [EqualizerSettings.bandLevelsMb] applied band by band.
     */
    private fun apply(eq: EqualizerSettings) {
        val count = bandCount
        val wanted = sanitizeEqPreset(eq.preset)
        val validPreset = wanted != EQ_PRESET_CUSTOM && wanted in devicePresetNames.indices
        if (validPreset) {
            effects.forEach { effect -> runCatching { effect.usePreset(wanted.toShort()) } }
            preset = wanted
            bandLevels = effects.firstOrNull()?.let { readBands(it, count) } ?: eq.bandLevelsMb
        } else {
            preset = EQ_PRESET_CUSTOM
            val levels: List<Short> = if (eq.bandLevelsMb.size == count) {
                eq.bandLevelsMb.map { sanitizeEqLevel(it.toInt(), minLevel.toInt(), maxLevel.toInt()) }
            } else {
                List(count) { 0.toShort() }
            }
            effects.forEach { effect ->
                levels.forEachIndexed { index, level ->
                    runCatching { effect.setBandLevel(index.toShort(), level) }
                }
            }
            bandLevels = effects.firstOrNull()?.let { readBands(it, count) } ?: levels
        }
        enabled = eq.enabled
        effects.forEach { effect -> runCatching { effect.enabled = eq.enabled } }
    }

    // --- Commands ----------------------------------------------------------------

    private fun handleOverrideCommand(args: Bundle) {
        val present = args.getBoolean(EqualizerCommands.EXTRA_OVERRIDE_PRESENT, false)
        if (!present) {
            setOverride(null, null)
            return
        }
        val settings = EqualizerSettings(
            enabled = args.getBoolean(EqualizerCommands.EXTRA_ENABLED, true),
            preset = sanitizeEqPreset(args.getInt(EqualizerCommands.EXTRA_PRESET, EQ_DEFAULT_PRESET)),
            bandLevelsMb = decodeEqBands(args.getString(EqualizerCommands.EXTRA_OVERRIDE_BANDS)),
        )
        val name = args.getString(EqualizerCommands.EXTRA_OVERRIDE_NAME)
        setOverride(settings, name)
    }

    /**
     * When a playlist equaliser is active and the listener changes a control,
     * the override's values become the app equaliser first, so clearing the
     * override does not jump to a different curve. The change then applies.
     */
    private fun promoteOverride() {
        val current = override ?: return
        base = current
        override = null
        overrideName = null
    }

    private fun setEnabled(on: Boolean) {
        if (!available) return
        promoteOverride()
        enabled = on
        effects.forEach { effect -> runCatching { effect.enabled = on } }
        save()
        publish()
    }

    private fun selectPreset(choice: Int) {
        if (!available) return
        val clean = sanitizeEqPreset(choice)
        if (clean != EQ_PRESET_CUSTOM && clean !in devicePresetNames.indices) return
        promoteOverride()
        if (clean == EQ_PRESET_CUSTOM) {
            preset = clean
            save()
            publish()
            return
        }
        effects.forEach { effect -> runCatching { effect.usePreset(clean.toShort()) } }
        preset = clean
        bandLevels = effects.firstOrNull()?.let { readBands(it, bandCount) } ?: bandLevels
        save()
        publish()
    }

    private fun setBand(index: Int, levelMb: Int) {
        if (!available) return
        if (index !in bandLevels.indices) return
        promoteOverride()
        val clamped = sanitizeEqLevel(levelMb, minLevel.toInt(), maxLevel.toInt())
        effects.forEach { effect -> runCatching { effect.setBandLevel(index.toShort(), clamped) } }
        preset = EQ_PRESET_CUSTOM
        bandLevels = bandLevels.toMutableList().also { it[index] = clamped }
        save()
        publish()
    }

    private fun reset() {
        if (!available) return
        promoteOverride()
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
        base = EqualizerSettings(enabled = enabled, preset = preset, bandLevelsMb = bandLevels)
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
                overrideName = overrideName,
                presetBandLevels = presetBandLevels,
            ),
        )
    }
}
