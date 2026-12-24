package dev.moh23rd.glassplayer.info

import dev.moh23rd.glassplayer.ux.WAVEFORM_BAR_COUNT

/**
 * Pure Segment 17 experimental settings: the two opt-in switches, their saved
 * text form and the bar count of the high-detail waveform.
 */
data class ExperimentalSettings(
    /** Draw twice as many bars on the Waveform seek bar. */
    val highDetailWaveform: Boolean = false,
    /** Record local app timings and counts for the performance panel. */
    val performanceRecorder: Boolean = false,
)

/** The high-detail Waveform seek bar uses twice the standard bar count. */
const val HIGH_DETAIL_WAVEFORM_BARS: Int = WAVEFORM_BAR_COUNT * 2

/** Fixes experimental settings so they are safe to use and save. */
fun sanitizeExperimentalSettings(settings: ExperimentalSettings): ExperimentalSettings = settings

private fun experimentalFlag(on: Boolean): String = if (on) "1" else "0"

/** Saves experimental settings as one line of text: `waveform=1;recorder=0`. */
fun encodeExperimentalSettings(settings: ExperimentalSettings): String {
    val clean = sanitizeExperimentalSettings(settings)
    return "waveform=${experimentalFlag(clean.highDetailWaveform)};" +
        "recorder=${experimentalFlag(clean.performanceRecorder)}"
}

/** Reads experimental settings; missing or bad parts keep the defaults. */
fun decodeExperimentalSettings(text: String?): ExperimentalSettings {
    val defaults = ExperimentalSettings()
    if (text.isNullOrBlank()) return defaults
    val values = HashMap<String, String>()
    for (part in text.split(';')) {
        val at = part.indexOf('=')
        if (at > 0) values[part.substring(0, at).trim()] = part.substring(at + 1).trim()
    }
    fun read(key: String, fallback: Boolean): Boolean = when (values[key]?.lowercase()) {
        "1", "true" -> true
        "0", "false" -> false
        else -> fallback
    }
    return sanitizeExperimentalSettings(
        ExperimentalSettings(
            highDetailWaveform = read("waveform", defaults.highDetailWaveform),
            performanceRecorder = read("recorder", defaults.performanceRecorder),
        ),
    )
}

/** The number of waveform bars for the chosen setting: 48 standard or 96 high detail. */
fun waveformBarCount(settings: ExperimentalSettings): Int =
    if (settings.highDetailWaveform) HIGH_DETAIL_WAVEFORM_BARS else WAVEFORM_BAR_COUNT
