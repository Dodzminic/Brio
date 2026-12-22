package com.music.bitchord.desktop

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/** What a whole song measured. Levels are linear peaks; null where there was too little sound to say. */
internal data class Loudness(val lufs: Double?, val rangeLu: Double?, val samplePeak: Double, val truePeak: Double) {
    /** How far the loudest moment stands above the average: small for heavily limited music. */
    val peakToLoudness: Double? get() = lufs?.let { db(truePeak) - it }

    companion object {
        fun db(level: Double): Double = if (level <= 0) Double.NEGATIVE_INFINITY else 20 * log10(level)
    }
}

/**
 * Loudness as ITU-R BS.1770 and EBU R 128 define it: K-weighted energy with the two gates, the
 * loudness range of EBU Tech 3342, and true peak from four times oversampling. Stereo in, as played.
 */
internal class LoudnessMeter(private val sampleRate: Int) {
    private class Biquad(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double)

    private val shelf: Biquad
    private val highPass: Biquad

    init {
        // The standard gives the filters at 48 kHz only; these are the analogue ones behind them.
        var k = tan(PI * 1681.974450955533 / sampleRate)
        var q = 0.7071752369554196
        val vh = 10.0.pow(3.999843853973347 / 20)
        val vb = vh.pow(0.4996667741545416)
        var a0 = 1 + k / q + k * k
        shelf = Biquad((vh + vb * k / q + k * k) / a0, 2 * (k * k - vh) / a0, (vh - vb * k / q + k * k) / a0, 2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0)
        k = tan(PI * 38.13547087602444 / sampleRate)
        q = 0.5003270373238773
        a0 = 1 + k / q + k * k
        highPass = Biquad(1.0, -2.0, 1.0, 2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0)
    }

    private val state = DoubleArray(8)
    private val step = (sampleRate / 10.0).roundToInt().coerceAtLeast(1)
    private var inStep = 0
    private var energy = 0.0

    /** Mean square of each tenth of a second, both sides added. */
    private var tenths = DoubleArray(600)
    private var count = 0

    private var samplePeak = 0f
    private var truePeak = 0f
    private val factor = if (sampleRate < 88_000) 4 else if (sampleRate < 176_000) 2 else 1
    private val phases = Array(factor - 1) { p ->
        FloatArray(TAPS) { t ->
            val x = t - (TAPS / 2 - 1) - (p + 1.0) / factor
            val sinc = if (abs(x) < 1e-9) 1.0 else sin(PI * x) / (PI * x)
            (sinc * (0.5 + 0.5 * cos(PI * x / (TAPS / 2)))).toFloat()
        }.also { taps -> val sum = taps.sum(); for (i in taps.indices) taps[i] /= sum }
    }
    /** The last samples of each side, written twice so the filter can read straight on. */
    private val past = Array(2) { FloatArray(TAPS * 2) }
    private var at = 0

    /** [count] interleaved stereo samples. */
    fun feed(samples: FloatArray, count: Int) {
        var i = 0
        while (i + 1 < count) {
            for (side in 0..1) {
                val x = samples[i + side]
                val y = weigh(x.toDouble(), side * 4)
                energy += y * y
                samplePeak = max(samplePeak, abs(x))
                past[side][at] = x
                past[side][at + TAPS] = x
            }
            at = (at + 1) % TAPS
            for (taps in phases) for (side in 0..1) {
                var sum = 0f
                val from = past[side]
                for (t in 0 until TAPS) sum += taps[t] * from[at + TAPS - 1 - t]
                truePeak = max(truePeak, abs(sum))
            }
            if (++inStep == step) {
                if (this.count == tenths.size) tenths = tenths.copyOf(tenths.size * 2)
                tenths[this.count++] = energy / step
                energy = 0.0
                inStep = 0
            }
            i += 2
        }
        for (s in state.indices) if (abs(state[s]) < 1e-20) state[s] = 0.0
    }

    private fun weigh(x: Double, s: Int): Double {
        val v = x - shelf.a1 * state[s] - shelf.a2 * state[s + 1]
        val y = shelf.b0 * v + shelf.b1 * state[s] + shelf.b2 * state[s + 1]
        state[s + 1] = state[s]
        state[s] = v
        val w = y - highPass.a1 * state[s + 2] - highPass.a2 * state[s + 3]
        val out = w - 2 * state[s + 2] + state[s + 3]
        state[s + 3] = state[s + 2]
        state[s + 2] = w
        return out
    }

    /** The mean over each stretch of [length] tenths, moving on by one. */
    private fun windows(length: Int): List<Double> {
        if (count < length) return emptyList()
        var sum = 0.0
        val out = ArrayList<Double>(count - length + 1)
        for (i in 0 until count) {
            sum += tenths[i]
            if (i >= length) sum -= tenths[i - length]
            if (i >= length - 1) out += max(0.0, sum / length)
        }
        return out
    }

    fun result(): Loudness {
        val loud = windows(4).filter { lufs(it) > -70 }
        val integrated = loud.takeIf { it.isNotEmpty() }?.let { heard ->
            val gate = lufs(heard.average()) - 10
            lufs(heard.filter { lufs(it) > gate }.average())
        }
        val short = windows(30).filter { lufs(it) > -70 }
        val range = short.takeIf { it.isNotEmpty() }?.let { heard ->
            val gate = lufs(heard.average()) - 20
            val kept = heard.map(::lufs).filter { it > gate }.sorted()
            fun percentile(p: Double) = kept[((kept.size - 1) * p).roundToInt()]
            percentile(0.95) - percentile(0.10)
        }
        return Loudness(integrated, range, samplePeak.toDouble(), max(samplePeak, truePeak).toDouble())
    }

    /** The last 0.4 seconds, for a live reading. Null in silence. */
    fun momentary(): Double? {
        if (count < 4) return null
        val now = (count - 4 until count).sumOf { tenths[it] } / 4
        return lufs(now).takeIf { it > -70 }
    }

    /** Forgets everything but the last moments, so a live meter never grows. */
    fun trim() {
        if (count < 1_200) return
        tenths.copyInto(tenths, 0, count - 30, count)
        count = 30
    }

    private fun lufs(energy: Double) = if (energy <= 0) Double.NEGATIVE_INFINITY else -0.691 + 10 * log10(energy)

    private companion object {
        const val TAPS = 24
    }
}
