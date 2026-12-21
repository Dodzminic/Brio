package com.music.bitchord.desktop

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Whether a better copy is the recording already playing, and how the one becomes the other.
 *
 * Two catalogues agree on a title and a length and can still hold different edits, or the same one
 * with a longer lead-in. Joined on the clock alone, that is heard as a skip or a repeat, so the
 * decoded audio itself is compared before a copy may take over in the middle of a song.
 */
internal object DesktopUpgradeJoin {
    /** How long the two copies overlap. */
    const val BLEND_MS = 400

    /** How far apart two catalogues' lead-ins are looked for. */
    const val MAX_LAG_US = 1_500_000L

    /** How much music is compared. */
    const val WINDOW_US = 2_000_000L

    /** The same recording, decoded from Opus and from FLAC, scores well above this; another take far below. */
    private const val SAME_RECORDING = 0.85f
    private const val UNRELATED = 0.2f

    /** Peaks this close to the best are the same bar repeated; the nearest one is taken. */
    private const val TIE = 0.01f

    /** Compared at this rate: the band every codec keeps intact, and cheap to search. */
    private const val RATE = 4_000

    /** A sampled score this far below the best may still belong to the highest peak. */
    private const val WORTH_READING = 0.6f
    private const val SINC_REACH = 16
    /** A thousandth of a sample at [RATE]: a quarter of a microsecond. */
    private const val PEAK_STEP = 0.001

    /** What the rate converter's first output frames lack of their history. */
    private const val SETTLE = 32
    private const val SILENT_RMS = 1e-4
    private const val LEVEL_TOLERANCE_DB = 0.5f
    private const val MAX_LEVEL_DB = 12f

    /**
     * [offsetUs]: how much later the same moment sits in the copy. [levelDb]: what the copy needs to
     * sound as loud as the one playing. [likeness]: 1 is identical, 0 unrelated or silent.
     */
    class Match(val offsetUs: Long, val levelDb: Float, val likeness: Float) {
        val sameRecording: Boolean get() = likeness >= SAME_RECORDING

        /** Neither: a quiet opening, where hiss and the encoder's own noise weigh as much as the music. */
        val unsure: Boolean get() = !sameRecording && likeness >= UNRELATED
    }

    /**
     * Finds [playing] (mono, [WINDOW_US] from some moment) inside [copy] (mono, the same moment with
     * [MAX_LAG_US] more either side).
     */
    fun compare(playing: FloatArray, playingRate: Int, copy: FloatArray, copyRate: Int): Match {
        val a = band(playing, playingRate)
        val b = band(copy, copyRate)
        val length = a.size - SETTLE
        val lags = b.size - a.size
        val none = Match(0L, 0f, 0f)
        if (length <= 0 || lags <= 2) return none
        var energyA = 0.0
        for (i in 0 until length) energyA += a[SETTLE + i].toDouble() * a[SETTLE + i]
        if (sqrt(energyA / length) < SILENT_RMS) return none

        val scores = FloatArray(lags)
        val energies = DoubleArray(lags)
        var energyB = 0.0
        for (i in 0 until length) energyB += b[SETTLE + i].toDouble() * b[SETTLE + i]
        for (lag in 0 until lags) {
            var dot = 0f
            for (i in 0 until length) dot += a[SETTLE + i] * b[SETTLE + lag + i]
            energies[lag] = energyB
            scores[lag] = if (energyB > 0.0) (dot / sqrt(energyA * energyB)).toFloat() else 0f
            val gone = b[SETTLE + lag].toDouble()
            val next = b[SETTLE + lag + length].toDouble()
            energyB = (energyB + next * next - gone * gone).coerceAtLeast(0.0)
        }
        // A lag between two samples scores low on both, so every likely peak is read between them.
        val floor = scores.max() * WORTH_READING
        val peaks = (1 until lags - 1)
            .filter { scores[it] >= floor && scores[it] >= scores[it - 1] && scores[it] >= scores[it + 1] }
            .map { peakNear(scores, it) }
        val best = peaks.maxOfOrNull { it.second } ?: return none
        val centre = MAX_LAG_US * RATE / 1_000_000.0
        val (at, likeness) = peaks.filter { it.second >= best - TIE }.minBy { abs(it.first - centre) }
        val level = (10 * log10(energyA / energies[at.toInt()])).toFloat().coerceIn(-MAX_LEVEL_DB, MAX_LEVEL_DB)
        return Match(
            offsetUs = Math.round(at * 1_000_000 / RATE) - MAX_LAG_US,
            // The same master at the same level is left alone rather than scaled by a rounding error.
            levelDb = if (abs(level) < LEVEL_TOLERANCE_DB) 0f else level,
            likeness = likeness,
        )
    }

    /**
     * Where [scores] peaks around [near], and how high. The scores of band-limited music are
     * band-limited too, so the curve between them is known exactly, not guessed.
     */
    private fun peakNear(scores: FloatArray, near: Int): Pair<Double, Float> {
        fun read(at: Double): Double {
            val first = floor(at).toInt() - SINC_REACH + 1
            var sum = 0.0
            for (i in maxOf(first, 0)..minOf(first + 2 * SINC_REACH - 1, scores.size - 1)) {
                val x = at - i
                val sinc = if (abs(x) < 1e-9) 1.0 else sin(PI * x) / (PI * x)
                sum += scores[i] * sinc * (0.5 + 0.5 * cos(PI * x / SINC_REACH))
            }
            return sum
        }
        var at = near.toDouble()
        var value = scores[near].toDouble()
        var step = 0.5
        while (step > PEAK_STEP) {
            for (next in doubleArrayOf(at - step, at + step)) {
                val there = read(next)
                if (there > value) {
                    at = next
                    value = there
                }
            }
            step /= 2
        }
        return at to value.toFloat()
    }

    /** [mono] at [RATE], tilted up so a bass line alone cannot make two songs look alike. */
    private fun band(mono: FloatArray, rate: Int): FloatArray {
        val converter = DesktopRateConverter(rate, RATE, 1)
        val low = converter.process(mono, mono.size).copyOf(converter.outputCount)
        for (i in low.indices.reversed()) low[i] -= if (i > 0) low[i - 1] else 0f
        return low
    }

    /**
     * The last of the old copy, [tail], fading out under the first of the new one. The weights add up
     * to one, not to equal power: aligned copies are the same waveform, and an equal-power blend of
     * those is 3 dB too loud in the middle.
     */
    class Blend(private val tail: FloatArray, private val channels: Int) {
        private val frames = tail.size / channels
        private var done = 0
        val finished: Boolean get() = done >= frames

        fun mix(samples: FloatArray, count: Int) {
            val todo = minOf(count / channels, frames - done)
            for (frame in 0 until todo) {
                val old = 0.5f * (1f + cos(PI * (done + frame + 0.5) / frames).toFloat())
                for (channel in 0 until channels) {
                    val at = frame * channels + channel
                    samples[at] = samples[at] * (1f - old) + tail[(done + frame) * channels + channel] * old
                }
            }
            done += todo.coerceAtLeast(0)
        }
    }
}
