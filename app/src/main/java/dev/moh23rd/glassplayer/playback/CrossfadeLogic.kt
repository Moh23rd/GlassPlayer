package dev.moh23rd.glassplayer.playback

import dev.moh23rd.glassplayer.player.RepeatMode
import java.util.Base64
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The crossfade length used until the listener picks another one. */
const val DEFAULT_CROSSFADE_MS = 3_000

/** The shortest crossfade the app accepts. */
const val MIN_CROSSFADE_MS = 1_000

/** The longest crossfade the app accepts. */
const val MAX_CROSSFADE_MS = 12_000

/** The crossfade lengths offered in Settings, in milliseconds. */
val CROSSFADE_OPTIONS_MS: List<Int> = listOf(1_000, 2_000, 3_000, 4_000, 5_000, 6_000, 8_000, 10_000, 12_000)

/** The fade curve used until the listener picks another one. */
val DEFAULT_CROSSFADE_CURVE: CrossfadeCurve = CrossfadeCurve.EqualPower

/** How many custom song-pair rules are kept. The oldest is dropped past this. */
const val MAX_CROSSFADE_RULES = 100

/** How the two songs' volumes move during a crossfade. */
enum class CrossfadeCurve(val label: String) {
    /** Both volumes move in a straight line. */
    Linear("Linear"),

    /** Sine and cosine curves, so the combined power stays even. */
    EqualPower("Equal power"),

    /** A gentle S-curve that starts and ends softly. */
    Smooth("Smooth"),
}

/**
 * A custom transition from one song into another.
 *
 * [durationMs] of 0 means "No crossfade": the pair plays gaplessly even when
 * crossfade is on. [curve] of null uses the curve chosen in Settings.
 */
data class CrossfadeRule(
    val fromId: Long,
    val toId: Long,
    val fromTitle: String,
    val toTitle: String,
    val durationMs: Int,
    val curve: CrossfadeCurve? = null,
)

/** The crossfade settings and pair rules, read fresh for each transition. */
data class CrossfadeConfig(
    val enabled: Boolean = false,
    val durationMs: Int = DEFAULT_CROSSFADE_MS,
    val curve: CrossfadeCurve = DEFAULT_CROSSFADE_CURVE,
    val rules: List<CrossfadeRule> = emptyList(),
)

/** What a transition should do: [durationMs] of 0 means no crossfade. */
data class CrossfadeDecision(
    val durationMs: Int,
    val curve: CrossfadeCurve,
)

/** Clamps a saved or typed crossfade length to 1 through 12 seconds. */
fun sanitizeCrossfadeMs(ms: Int): Int = ms.coerceIn(MIN_CROSSFADE_MS, MAX_CROSSFADE_MS)

/** A pair rule may also say "No crossfade" (0); anything else is clamped to the normal range. */
fun sanitizeRuleDuration(ms: Int): Int = if (ms <= 0) 0 else sanitizeCrossfadeMs(ms)

/** How a crossfade length reads in Settings: "3 s" or "12 s". */
fun crossfadeDurationLabel(ms: Int): String {
    val value = sanitizeCrossfadeMs(ms)
    return if (value % 1_000 == 0) "${value / 1_000} s" else "$value ms"
}

/**
 * The volume gain of one side of a crossfade at [progress] (0 at the start to
 * 1 at the end). [incoming] picks the fading-in song; false picks the fading
 * out song. Both sides are 0..1 and the endpoints are exact: 0/1 at the start
 * and 1/0 at the end.
 */
fun crossfadeGain(curve: CrossfadeCurve, progress: Float, incoming: Boolean): Float {
    val p = progress.coerceIn(0f, 1f)
    return when (curve) {
        CrossfadeCurve.Linear -> if (incoming) p else 1f - p
        CrossfadeCurve.EqualPower -> {
            val angle = p * (PI / 2.0)
            val gain = if (incoming) sin(angle) else cos(angle)
            gain.toFloat().coerceIn(0f, 1f)
        }
        CrossfadeCurve.Smooth -> {
            val s = p * p * (3f - 2f * p)
            if (incoming) s else 1f - s
        }
    }
}

/**
 * Fits a wanted crossfade length to the two songs. A crossfade starts no
 * earlier than the middle of the outgoing song and fades in no longer than
 * half of the incoming song, so short tracks still play and never get eaten
 * by the fade. If less than the shortest crossfade fits, there is no fade.
 */
fun fitCrossfadeMs(requestedMs: Int, fromDurationMs: Long, toDurationMs: Long): Int {
    if (requestedMs <= 0) return 0
    if (fromDurationMs <= 0L || toDurationMs <= 0L) return 0
    val maxFit = minOf(fromDurationMs / 2, toDurationMs / 2, MAX_CROSSFADE_MS.toLong())
    val fit = minOf(requestedMs.toLong(), maxFit).toInt()
    return if (fit >= MIN_CROSSFADE_MS) fit else 0
}

/** The rule for the ordered pair, if one is saved. */
fun findCrossfadeRule(rules: List<CrossfadeRule>, fromId: Long, toId: Long): CrossfadeRule? =
    rules.firstOrNull { it.fromId == fromId && it.toId == toId }

/**
 * Decides what happens when [fromId] ends by itself and [toId] follows.
 *
 * A saved pair rule always wins: it can force a crossfade even when the main
 * switch is off, change its length and curve, or turn the crossfade off for
 * that pair. Without a rule, the main switch and settings apply. The result
 * is then fitted to the two song lengths.
 */
fun crossfadeDecision(
    fromId: Long,
    toId: Long,
    fromDurationMs: Long,
    toDurationMs: Long,
    config: CrossfadeConfig,
): CrossfadeDecision {
    val baseCurve = config.curve
    if (fromId == toId) return CrossfadeDecision(0, baseCurve)
    val rule = findCrossfadeRule(config.rules, fromId, toId)
    val requestedMs: Int
    val curve: CrossfadeCurve
    if (rule != null) {
        requestedMs = if (rule.durationMs <= 0) 0 else sanitizeCrossfadeMs(rule.durationMs)
        curve = rule.curve ?: baseCurve
    } else {
        if (!config.enabled) return CrossfadeDecision(0, baseCurve)
        requestedMs = sanitizeCrossfadeMs(config.durationMs)
        curve = baseCurve
    }
    if (requestedMs <= 0) return CrossfadeDecision(0, curve)
    return CrossfadeDecision(fitCrossfadeMs(requestedMs, fromDurationMs, toDurationMs), curve)
}

/**
 * The song that plays next when the current one ends by itself, or null when
 * playback stops (or loops the same song with repeat one, which is not a
 * crossfade). Works on playlist indices: [RepeatMode.All] wraps to the first
 * song, which also covers the circular queue because it raises repeat off to
 * repeat all in the player.
 */
fun autoNextIndex(currentIndex: Int, itemCount: Int, repeat: RepeatMode): Int? {
    if (itemCount <= 0 || currentIndex !in 0 until itemCount) return null
    if (repeat == RepeatMode.One) return null
    if (currentIndex < itemCount - 1) return currentIndex + 1
    return if (repeat == RepeatMode.All && itemCount > 1) 0 else null
}

/** Adds [rule] or replaces the rule with the same pair. A song cannot pair with itself. */
fun addOrUpdateCrossfadeRule(rules: List<CrossfadeRule>, rule: CrossfadeRule): List<CrossfadeRule> {
    if (rule.fromId == rule.toId) return rules
    val clean = rule.copy(
        fromTitle = rule.fromTitle.trim().ifEmpty { "Unknown title" },
        toTitle = rule.toTitle.trim().ifEmpty { "Unknown title" },
        durationMs = sanitizeRuleDuration(rule.durationMs),
    )
    val index = rules.indexOfFirst { it.fromId == clean.fromId && it.toId == clean.toId }
    if (index >= 0) {
        return rules.toMutableList().apply { set(index, clean) }
    }
    if (rules.size >= MAX_CROSSFADE_RULES) {
        return rules.drop(rules.size - MAX_CROSSFADE_RULES + 1) + clean
    }
    return rules + clean
}

/** Removes the rule for the ordered pair, if there is one. */
fun removeCrossfadeRule(rules: List<CrossfadeRule>, fromId: Long, toId: Long): List<CrossfadeRule> =
    rules.filterNot { it.fromId == fromId && it.toId == toId }

private const val RULE_VERSION = "1"

private fun encodeTitle(text: String): String =
    Base64.getEncoder().encodeToString(text.toByteArray(Charsets.UTF_8))

private fun decodeTitle(part: String): String? = try {
    if (part.isEmpty()) "" else String(Base64.getDecoder().decode(part), Charsets.UTF_8)
} catch (e: IllegalArgumentException) {
    null
}

/**
 * Saves pair rules as text for SharedPreferences. One rule per line:
 * `1|fromId|toId|durationMs|curveOrDash|base64(fromTitle)|base64(toTitle)`.
 * Titles are Base64 so any character, including line breaks, round-trips.
 */
fun encodeCrossfadeRules(rules: List<CrossfadeRule>): String =
    rules.joinToString("\n") { rule ->
        listOf(
            RULE_VERSION,
            rule.fromId.toString(),
            rule.toId.toString(),
            sanitizeRuleDuration(rule.durationMs).toString(),
            rule.curve?.name ?: "-",
            encodeTitle(rule.fromTitle),
            encodeTitle(rule.toTitle),
        ).joinToString("|")
    }

/** Reads rules written by [encodeCrossfadeRules]. Bad lines are skipped. */
fun decodeCrossfadeRules(text: String): List<CrossfadeRule> {
    if (text.isBlank()) return emptyList()
    val rules = ArrayList<CrossfadeRule>()
    val seen = HashSet<Pair<Long, Long>>()
    for (raw in text.lineSequence()) {
        val line = raw.trim()
        if (line.isEmpty()) continue
        val parts = line.split('|')
        if (parts.size != 7 || parts[0] != RULE_VERSION) continue
        val fromId = parts[1].toLongOrNull() ?: continue
        val toId = parts[2].toLongOrNull() ?: continue
        if (fromId == toId) continue
        val rawDuration = parts[3].toIntOrNull() ?: continue
        val curve = if (parts[4] == "-") {
            null
        } else {
            CrossfadeCurve.entries.firstOrNull { it.name == parts[4] } ?: continue
        }
        val fromTitle = decodeTitle(parts[5]) ?: continue
        val toTitle = decodeTitle(parts[6]) ?: continue
        if (!seen.add(fromId to toId)) continue
        rules.add(
            CrossfadeRule(
                fromId = fromId,
                toId = toId,
                fromTitle = fromTitle,
                toTitle = toTitle,
                durationMs = sanitizeRuleDuration(rawDuration),
                curve = curve,
            ),
        )
        if (rules.size >= MAX_CROSSFADE_RULES) break
    }
    return rules
}
