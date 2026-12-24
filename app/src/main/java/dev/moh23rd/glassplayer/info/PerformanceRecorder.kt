package dev.moh23rd.glassplayer.info

import java.util.Locale

/**
 * Pure Segment 17 performance recorder: local timings and counters, a report
 * text to copy, and the switch that turns recording on. It keeps everything in
 * memory and nothing leaves the phone.
 */

/** The timed app operations shown in the performance recorder panel. */
enum class PerfMetric(val key: String, val label: String) {
    AppStart("app_start", "App start"),
    LibraryLoad("library_load", "Library load"),
    ArtworkLoad("artwork_load", "Artwork load"),
    PaletteLoad("palette_load", "Cover palette"),
}

/** Counter names used in the performance report. */
object PerfCounter {
    const val ArtworkLoaded = "artwork_loaded"
    const val PaletteComputed = "palette_computed"
    const val PaletteCacheHit = "palette_cache_hit"
    const val LibraryLoads = "library_loads"
}

/** The timing statistics for one operation. All times are milliseconds. */
data class TimingStat(
    val count: Int,
    val totalMs: Double,
    val minMs: Double,
    val maxMs: Double,
    val lastMs: Double,
) {
    val avgMs: Double get() = if (count == 0) 0.0 else totalMs / count
}

/** A snapshot of the recorded timings and counters. */
data class PerformanceSnapshot(
    val timings: Map<String, TimingStat> = emptyMap(),
    val counters: Map<String, Long> = emptyMap(),
) {
    val isEmpty: Boolean get() = timings.isEmpty() && counters.isEmpty()
}

private class TimingAccumulator {
    var count = 0
    var total = 0.0
    var min = Double.MAX_VALUE
    var max = 0.0
    var last = 0.0

    fun add(ms: Double) {
        count += 1
        total += ms
        if (ms < min) min = ms
        if (ms > max) max = ms
        last = ms
    }

    fun snapshot(): TimingStat = TimingStat(
        count = count,
        totalMs = total,
        minMs = if (count == 0) 0.0 else min,
        maxMs = max,
        lastMs = last,
    )
}

object PerformanceRecorder {
    private val lock = Any()
    private val timings = LinkedHashMap<String, TimingAccumulator>()
    private val counters = LinkedHashMap<String, Long>()

    /** True while recording is on. No data is kept when it is off. */
    @Volatile
    var enabled: Boolean = false
        private set

    /** Turns recording on or off. Turning it off keeps the data already recorded. */
    fun setEnabled(on: Boolean) {
        enabled = on
    }

    /** Records one timing in milliseconds. Bad values are ignored. */
    fun record(name: String, ms: Double) {
        if (!enabled || name.isBlank() || !ms.isFinite() || ms < 0.0) return
        synchronized(lock) {
            val accumulator = timings.getOrPut(name) { TimingAccumulator() }
            accumulator.add(ms)
        }
    }

    /** Records one timing for [metric] in milliseconds. */
    fun record(metric: PerfMetric, ms: Double) = record(metric.key, ms)

    /** Adds [by] to a counter. Zero changes are ignored. */
    fun increment(name: String, by: Long = 1L) {
        if (!enabled || name.isBlank() || by == 0L) return
        synchronized(lock) {
            counters[name] = (counters[name] ?: 0L) + by
        }
    }

    /** A copy of the current timings and counters. */
    fun snapshot(): PerformanceSnapshot = synchronized(lock) {
        PerformanceSnapshot(
            timings = timings.mapValues { it.value.snapshot() },
            counters = counters.toMap(),
        )
    }

    /** Forgets every timing and counter. The on/off switch stays as it is. */
    fun reset() {
        synchronized(lock) {
            timings.clear()
            counters.clear()
        }
    }

    /** Runs [block] and records its time under [metric] while recording is on. */
    inline fun <T> timed(metric: PerfMetric, block: () -> T): T {
        if (!enabled) return block()
        val started = System.nanoTime()
        try {
            return block()
        } finally {
            record(metric, (System.nanoTime() - started) / 1_000_000.0)
        }
    }

    /** Formats milliseconds with one decimal place in the neutral style. */
    fun formatMs(ms: Double): String = String.format(Locale.US, "%.1f", ms)

    /** A plain text report of [snapshot], for copying to the clipboard. */
    fun formatReport(snapshot: PerformanceSnapshot = snapshot()): String = buildString {
        appendLine("Glass Player performance report")
        if (snapshot.isEmpty) {
            appendLine("No data recorded.")
            return@buildString
        }
        if (snapshot.timings.isNotEmpty()) {
            appendLine("Timings:")
            snapshot.timings.forEach { (name, stat) ->
                appendLine(
                    "$name: runs=${stat.count} avg=${formatMs(stat.avgMs)} ms " +
                        "min=${formatMs(stat.minMs)} ms max=${formatMs(stat.maxMs)} ms " +
                        "last=${formatMs(stat.lastMs)} ms",
                )
            }
        }
        if (snapshot.counters.isNotEmpty()) {
            appendLine("Counters:")
            snapshot.counters.forEach { (name, value) -> appendLine("$name=$value") }
        }
    }.trimEnd()
}
