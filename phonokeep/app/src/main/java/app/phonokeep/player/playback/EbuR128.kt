package app.phonokeep.player.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.tan

/**
 * Measures the integrated loudness of PCM audio as EBU R128 / ITU-R BS.1770
 * describes it, plus the highest sample peak.
 *
 * Feed interleaved float samples with [addSamples]. Each channel goes through
 * the K-weighting filter (a +4 dB high shelf around 1.68 kHz and a high-pass
 * around 38 Hz). The filtered power is averaged in 400 ms blocks that overlap
 * by 75% (a new block every 100 ms). The integrated loudness is the mean of
 * the blocks that pass the -70 LUFS absolute gate and the relative gate
 * (10 LU below the ungated mean), using -0.691 + 10 log10(energy).
 *
 * The math is plain Kotlin, so the meter is unit tested on the JVM. The
 * decoder that feeds it lives in [LoudnessAnalyzer].
 */
/**
 * ITU-R BS.1770 channel weights in the order of the Android audio channel
 * mask bits. LFE is left out; surround channels get +1.5 dB (1.41 power).
 */
fun bs1770ChannelWeights(channelMask: Int, fallbackChannels: Int): DoubleArray {
    val bits = intArrayOf(0x4, 0x8, 0x10, 0x20, 0x40, 0x80, 0x100, 0x200, 0x400, 0x800, 0x1000)
    val weights = doubleArrayOf(1.0, 1.0, 1.0, 0.0, 1.41, 1.41, 1.0, 1.0, 1.0, 1.41, 1.41)
    if (channelMask != 0) {
        val masked = ArrayList<Double>(11)
        for (i in bits.indices) {
            if (channelMask and bits[i] != 0) masked.add(weights[i])
        }
        if (masked.size == fallbackChannels) return masked.toDoubleArray()
    }
    return when (fallbackChannels) {
        1 -> doubleArrayOf(1.0)
        2 -> doubleArrayOf(1.0, 1.0)
        3 -> doubleArrayOf(1.0, 1.0, 1.0)
        4 -> doubleArrayOf(1.0, 1.0, 1.41, 1.41)
        5 -> doubleArrayOf(1.0, 1.0, 1.0, 1.41, 1.41)
        6 -> doubleArrayOf(1.0, 1.0, 1.0, 0.0, 1.41, 1.41)
        7 -> doubleArrayOf(1.0, 1.0, 1.0, 0.0, 1.41, 1.41, 1.0)
        8 -> doubleArrayOf(1.0, 1.0, 1.0, 0.0, 1.41, 1.41, 1.41, 1.41)
        else -> DoubleArray(fallbackChannels) { 1.0 }
    }
}

class EbuR128Meter(
    val sampleRate: Int,
    val channels: Int,
    private val channelWeights: DoubleArray = bs1770ChannelWeights(0, channels),
) {
    init {
        require(sampleRate > 0) { "sampleRate must be positive" }
        require(channels in 1..8) { "channels must be 1..8" }
        require(channelWeights.size == channels) { "one weight per channel is required" }
    }

    /** Highest absolute sample value seen so far (0..1 for normal audio). */
    var peak: Double = 0.0
        private set

    /** Number of audio frames (samples per channel) fed so far. */
    var frames: Long = 0L
        private set

    private val hopSize = (sampleRate / 10).coerceAtLeast(1)
    private val shelf = BiquadCoefficients.highShelf(sampleRate)
    private val highPass = BiquadCoefficients.highPass(sampleRate)
    private val shelfState = BiquadState(channels)
    private val highPassState = BiquadState(channels)
    private val hops = ArrayList<Double>()
    private var hopSum = 0.0
    private var hopFrames = 0

    /**
     * Adds [frameCount] frames of interleaved samples (channel 0, channel 1,
     * ...). [samples] must hold at least frameCount * [channels] values.
     */
    fun addSamples(samples: FloatArray, frameCount: Int) {
        if (frameCount <= 0) return
        var index = 0
        for (frame in 0 until frameCount) {
            var energy = 0.0
            for (channel in 0 until channels) {
                val x = samples[index++].toDouble()
                if (!x.isFinite()) continue
                val ax = abs(x)
                if (ax > peak) peak = ax
                val y = shelfState.process(channel, shelf, x)
                val z = highPassState.process(channel, highPass, y)
                energy += channelWeights[channel] * z * z
            }
            hopSum += energy
            hopFrames++
            frames++
            if (hopFrames == hopSize) {
                hops.add(hopSum / hopSize)
                hopSum = 0.0
                hopFrames = 0
            }
        }
    }

    /**
     * The integrated loudness in LUFS, or null when there are fewer than four
     * hops (400 ms) or every block is below the -70 LUFS absolute gate.
     */
    fun integratedLufs(): Double? {
        if (hops.size < HOPS_PER_BLOCK) return null
        val blocks = ArrayList<Double>(hops.size - HOPS_PER_BLOCK + 1)
        for (start in 0..hops.size - HOPS_PER_BLOCK) {
            var sum = 0.0
            for (k in 0 until HOPS_PER_BLOCK) sum += hops[start + k]
            blocks.add(sum / HOPS_PER_BLOCK)
        }
        val aboveAbsolute = blocks.filter { it > 0.0 && loudnessOf(it) > ABSOLUTE_GATE_LUFS }
        if (aboveAbsolute.isEmpty()) return null
        val relativeGate = loudnessOf(aboveAbsolute.average()) + RELATIVE_GATE_OFFSET_LUFS
        val gated = aboveAbsolute.filter { loudnessOf(it) > relativeGate }
        if (gated.isEmpty()) return null
        return loudnessOf(gated.average())
    }

    private fun loudnessOf(energy: Double): Double = -0.691 + 10.0 * log10(energy)

    private class BiquadState(channels: Int) {
        private val x1 = DoubleArray(channels)
        private val x2 = DoubleArray(channels)
        private val y1 = DoubleArray(channels)
        private val y2 = DoubleArray(channels)

        fun process(channel: Int, c: BiquadCoefficients, x: Double): Double {
            val y = c.b0 * x + c.b1 * x1[channel] + c.b2 * x2[channel] -
                c.a1 * y1[channel] - c.a2 * y2[channel]
            x2[channel] = x1[channel]
            x1[channel] = x
            y2[channel] = y1[channel]
            y1[channel] = y
            return y
        }
    }

    private data class BiquadCoefficients(
        val b0: Double,
        val b1: Double,
        val b2: Double,
        val a1: Double,
        val a2: Double,
    ) {
        companion object {
            /** Stage 1 of K-weighting: a +4 dB high shelf around 1.68 kHz. */
            fun highShelf(rate: Int): BiquadCoefficients {
                val k = tan(PI * 1681.974450955533 / rate)
                val vh = 10.0.pow(3.999843853973347 / 20.0)
                val vb = vh.pow(0.4996667741545416)
                val q = 0.7071752369554196
                val a0 = 1.0 + k / q + k * k
                return BiquadCoefficients(
                    b0 = (vh + vb * k / q + k * k) / a0,
                    b1 = 2.0 * (k * k - vh) / a0,
                    b2 = (vh - vb * k / q + k * k) / a0,
                    a1 = 2.0 * (k * k - 1.0) / a0,
                    a2 = (1.0 - k / q + k * k) / a0,
                )
            }

            /** Stage 2 of K-weighting: a high-pass around 38 Hz. */
            fun highPass(rate: Int): BiquadCoefficients {
                val k = tan(PI * 38.13547087602444 / rate)
                val q = 0.5003270373238773
                val a0 = 1.0 + k / q + k * k
                return BiquadCoefficients(
                    b0 = 1.0 / a0,
                    b1 = -2.0 / a0,
                    b2 = 1.0 / a0,
                    a1 = 2.0 * (k * k - 1.0) / a0,
                    a2 = (1.0 - k / q + k * k) / a0,
                )
            }
        }
    }

    private companion object {
        /** 400 ms blocks built from four 100 ms hops. */
        const val HOPS_PER_BLOCK = 4
        const val ABSOLUTE_GATE_LUFS = -70.0
        const val RELATIVE_GATE_OFFSET_LUFS = -10.0
    }
}
