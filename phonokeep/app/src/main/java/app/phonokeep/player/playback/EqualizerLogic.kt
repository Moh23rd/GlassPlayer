package app.phonokeep.player.playback

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Preset index that means "the listener's own band levels". */
const val EQ_PRESET_CUSTOM: Int = -1

/** Label for [EQ_PRESET_CUSTOM]. */
const val EQ_CUSTOM_LABEL: String = "Custom"

/** Preset index of the device's first preset ("Normal" on most phones). */
const val EQ_DEFAULT_PRESET: Int = 0

/** Band level limits in millibels, used when a device does not report its own. */
const val EQ_LEVEL_MIN_MB: Int = -1500
const val EQ_LEVEL_MAX_MB: Int = 1500

/** Equaliser band levels move in steps of 100 millibels (1 dB) when the user drags a slider. */
const val EQ_LEVEL_STEP_MB: Int = 100

/** Saved equaliser choices. */
data class EqualizerSettings(
    val enabled: Boolean = false,
    val preset: Int = EQ_DEFAULT_PRESET,
    val bandLevelsMb: List<Short> = emptyList(),
)

/** Keeps a preset index: -1 means Custom, anything lower also becomes Custom. */
fun sanitizeEqPreset(preset: Int): Int = if (preset < 0) EQ_PRESET_CUSTOM else preset

/** Clamps a band level to the device's range and returns it in millibels. */
fun sanitizeEqLevel(levelMb: Int, minMb: Int, maxMb: Int): Short {
    val low = minOf(minMb, maxMb)
    val high = maxOf(minMb, maxMb)
    return levelMb.coerceIn(low, high).toShort()
}

/** Snaps a millibel value to the nearest 1 dB (100 mB) step, inside the device's range. */
fun snapEqLevel(levelMb: Float, minMb: Int, maxMb: Int): Short {
    if (!levelMb.isFinite()) return sanitizeEqLevel(0, minMb, maxMb)
    val snapped = (levelMb / EQ_LEVEL_STEP_MB).roundToInt() * EQ_LEVEL_STEP_MB
    return sanitizeEqLevel(snapped, minMb, maxMb)
}

/** The number of slider stops between the lowest and highest band level at 1 dB steps. */
fun eqSliderSteps(minMb: Int, maxMb: Int): Int {
    val span = abs(maxMb - minMb)
    return ((span / EQ_LEVEL_STEP_MB) - 1).coerceAtLeast(0)
}

/** A millibel band level in dB: 300 -> 3.0. */
fun eqBandDb(levelMb: Int): Double = levelMb / 100.0

/** A band level as it reads in the equaliser: "0 dB", "+3.0 dB" or "-2.5 dB". */
fun eqBandDbLabel(levelMb: Int): String {
    val db = eqBandDb(levelMb)
    if (abs(db) < 0.05) return "0 dB"
    return String.format(Locale.US, "%+.1f dB", db)
}

/** A band centre frequency (or range edge) as it reads: "60 Hz", "910 Hz" or "14 kHz". */
fun eqFrequencyLabel(hz: Int): String = when {
    hz <= 0 -> ""
    hz < 1_000 -> "$hz Hz"
    hz % 1_000 == 0 -> "${hz / 1_000} kHz"
    else -> String.format(Locale.US, "%.1f kHz", hz / 1_000.0)
}

/** True when every band sits at 0 dB. */
fun eqIsFlat(levelsMb: List<Short>): Boolean = levelsMb.all { it == 0.toShort() }

/** True when the equaliser is on and at least one band is not flat, so a Now Playing dot marks it. */
fun eqIsActive(enabled: Boolean, levelsMb: List<Short>): Boolean =
    enabled && levelsMb.any { it != 0.toShort() }

/** The preset chip names: "Custom" first, then the device's own presets. */
fun eqPresetNames(devicePresetNames: List<String>): List<String> = listOf(EQ_CUSTOM_LABEL) + devicePresetNames

/** A preset index as it reads: "Custom" for -1, otherwise the device preset's name. */
fun eqPresetLabel(preset: Int, devicePresetNames: List<String>): String =
    if (preset == EQ_PRESET_CUSTOM) EQ_CUSTOM_LABEL else devicePresetNames.getOrNull(preset) ?: EQ_CUSTOM_LABEL

/** Saves band levels as text: "0,-150,200,...". */
fun encodeEqBands(levelsMb: List<Short>): String = levelsMb.joinToString(",")

/** Reads band levels written by [encodeEqBands]. Bad pieces are skipped. */
fun decodeEqBands(text: String?): List<Short> =
    text.orEmpty().split(',').mapNotNull { it.trim().toShortOrNull() }

/** The chip index in [eqPresetNames] for a saved [preset]: 0 is Custom, device preset i sits at i + 1. */
fun eqPresetChipIndex(preset: Int): Int {
    val clean = sanitizeEqPreset(preset)
    return if (clean == EQ_PRESET_CUSTOM) 0 else clean + 1
}

/** The preset index for a chip in [eqPresetNames]: chip 0 is Custom, any other chip is device preset (chip - 1). */
fun eqPresetForChip(chip: Int): Int = if (chip <= 0) EQ_PRESET_CUSTOM else chip - 1

/** One equaliser band step: [levelMb] moved by [steps] steps of 1 dB, snapped and clamped to the device range. */
fun eqSteppedLevel(levelMb: Int, steps: Int, minMb: Int, maxMb: Int): Short =
    snapEqLevel((levelMb + steps * EQ_LEVEL_STEP_MB).toFloat(), minMb, maxMb)
