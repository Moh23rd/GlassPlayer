package app.phonokeep.player.playback

import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/** How ReplayGain sets each song's volume. */
enum class ReplayGainMode(val label: String) {
    /** No loudness change. */
    Off("Off"),

    /** Uses each song's own loudness value (its tag, or the local analysis). */
    Track("Track"),

    /** Uses the album's loudness value when the song has one, else the track value. */
    Album("Album"),
}

/** Loudness the local analysis aims for (ReplayGain 2.0 uses -18 LUFS). */
const val REPLAYGAIN_TARGET_LUFS = -18.0

const val DEFAULT_REPLAYGAIN_PREAMP_DB = 0.0
const val MIN_REPLAYGAIN_PREAMP_DB = -12.0
const val MAX_REPLAYGAIN_PREAMP_DB = 12.0
const val REPLAYGAIN_PREAMP_STEP_DB = 0.5

/** Quietest and loudest gain the app applies, in dB. */
const val MIN_REPLAYGAIN_GAIN_DB = -60.0
const val MAX_REPLAYGAIN_GAIN_DB = 24.0

/** Saved ReplayGain choices, read fresh for each song. */
data class ReplayGainSettings(
    val mode: ReplayGainMode = ReplayGainMode.Off,
    val preampDb: Double = DEFAULT_REPLAYGAIN_PREAMP_DB,
    val preventClipping: Boolean = true,
    val analyzeWhileCharging: Boolean = true,
)

/**
 * The loudness numbers for one song: the values from its tags (null when the
 * tag is missing) and the result of the local EBU R128 analysis, if any.
 */
data class LoudnessInfo(
    val trackGainDb: Double? = null,
    val albumGainDb: Double? = null,
    val trackPeak: Double? = null,
    val albumPeak: Double? = null,
    val analysedLufs: Double? = null,
    val analysedPeak: Double? = null,
)

/** Clamps [db] to -12..+12 dB and rounds it to the nearest 0.5 dB step. */
fun sanitizePreampDb(db: Double): Double {
    if (!db.isFinite()) return DEFAULT_REPLAYGAIN_PREAMP_DB
    val clamped = db.coerceIn(MIN_REPLAYGAIN_PREAMP_DB, MAX_REPLAYGAIN_PREAMP_DB)
    return (clamped / REPLAYGAIN_PREAMP_STEP_DB).roundToInt() * REPLAYGAIN_PREAMP_STEP_DB
}

/** A pre-amp value as it reads in Settings: "0 dB", "+3 dB" or "-1.5 dB". */
fun preampLabel(db: Double): String {
    val value = sanitizePreampDb(db)
    if (value == 0.0) return "0 dB"
    val number = if (value == value.toInt().toDouble()) {
        value.toInt().toString()
    } else {
        String.format(Locale.US, "%.1f", value)
    }
    return if (value > 0) "+$number dB" else "$number dB"
}

/**
 * Reads a ReplayGain gain value from tag text such as "-6.50 dB", "+3.2 dB"
 * or "-6,5". Returns null when there is no usable gain in -60..+60 dB.
 */
fun parseReplayGainDb(text: String?): Double? {
    if (text.isNullOrBlank()) return null
    val match = Regex("""-?\d+(?:[.,]\d+)?""").find(text) ?: return null
    val value = match.value.replace(',', '.').toDoubleOrNull() ?: return null
    if (!value.isFinite() || value < -60.0 || value > 60.0) return null
    return value
}

/**
 * Reads a ReplayGain peak value from tag text such as "0.988" or "1.02".
 * Returns null when the value is missing, not a number, or not above 0.
 */
fun parseReplayGainPeak(text: String?): Double? {
    if (text.isNullOrBlank()) return null
    val match = Regex("""\d+(?:[.,]\d+)?""").find(text) ?: return null
    val value = match.value.replace(',', '.').toDoubleOrNull() ?: return null
    if (!value.isFinite() || value <= 0.0 || value > 4.0) return null
    return value
}

/** The gain the local analysis asks for: the target loudness minus the measured loudness. */
fun analysedGainDb(lufs: Double?, targetLufs: Double = REPLAYGAIN_TARGET_LUFS): Double? {
    if (lufs == null || !lufs.isFinite() || lufs < -70.0 || lufs > 20.0) return null
    return targetLufs - lufs
}

/** Converts a gain in dB to a volume multiplier: 0 dB -> 1, -6.02 dB -> about 0.5. */
fun gainDbToLinear(db: Double): Float {
    if (!db.isFinite()) return 1f
    return 10.0.pow(db / 20.0).toFloat()
}

/**
 * The ReplayGain change for one song, in dB, with the pre-amp added.
 *
 * - [ReplayGainMode.Off] gives 0 dB.
 * - [ReplayGainMode.Track] uses the song's track gain tag; when it has none,
 *   the local loudness analysis is used ([LoudnessInfo.analysedLufs]).
 * - [ReplayGainMode.Album] uses the album gain tag; when it has none, it falls
 *   back to the track gain tag, then to the local analysis.
 *
 * With [ReplayGainSettings.preventClipping] on, the gain is lowered when the
 * song's peak (tag peak, or the peak from the local analysis) would go above
 * full scale: the gain then never asks for more than 1 / peak.
 */
fun replayGainFor(
    info: LoudnessInfo,
    settings: ReplayGainSettings,
    targetLufs: Double = REPLAYGAIN_TARGET_LUFS,
): Double {
    if (settings.mode == ReplayGainMode.Off) return 0.0
    val albumGain = if (settings.mode == ReplayGainMode.Album) {
        info.albumGainDb?.takeIf { it.isFinite() }
    } else {
        null
    }
    val trackGain = info.trackGainDb?.takeIf { it.isFinite() }
    val base = if (settings.mode == ReplayGainMode.Album) {
        albumGain ?: trackGain ?: analysedGainDb(info.analysedLufs, targetLufs)
    } else {
        trackGain ?: analysedGainDb(info.analysedLufs, targetLufs)
    }
    if (base == null) return 0.0
    var gain = base + sanitizePreampDb(settings.preampDb)
    if (settings.preventClipping) {
        val peak = when {
            albumGain != null -> info.albumPeak ?: info.trackPeak ?: info.analysedPeak
            trackGain != null -> info.trackPeak ?: info.analysedPeak
            else -> info.analysedPeak
        }
        if (peak != null && peak.isFinite() && peak > 0.0) {
            val allowed = -20.0 * log10(peak)
            if (gain > allowed) gain = allowed
        }
    }
    return gain.coerceIn(MIN_REPLAYGAIN_GAIN_DB, MAX_REPLAYGAIN_GAIN_DB)
}

/**
 * The volume multiplier for one song. 1.0 when ReplayGain is off or the song
 * has no loudness data.
 */
fun replayGainVolume(
    info: LoudnessInfo,
    settings: ReplayGainSettings,
    targetLufs: Double = REPLAYGAIN_TARGET_LUFS,
): Float = gainDbToLinear(replayGainFor(info, settings, targetLufs))

/** The pre-amp moved by [steps] steps of 0.5 dB, clamped to -12..+12 dB. */
fun steppedPreampDb(currentDb: Double, steps: Int): Double =
    sanitizePreampDb(sanitizePreampDb(currentDb) + steps * REPLAYGAIN_PREAMP_STEP_DB)
