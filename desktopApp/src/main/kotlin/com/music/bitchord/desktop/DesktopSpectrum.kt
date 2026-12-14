package com.music.bitchord.desktop

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The music's spectrum for the player's visualizer (the Pulse style's rim), measured from the blocks
 * the engine hands the speakers. Costs nothing while no visualizer is on screen.
 *
 * shortcut: measured when a block is written, a buffer's length (~100 ms) ahead of what is heard;
 * shift by the sink's latency if the bars ever look early.
 */
internal object DesktopSpectrum {
    private const val SIZE = 1024
    private const val BANDS = 24
    private const val MIN_HZ = 40.0
    private const val MAX_HZ = 16_000.0

    @Volatile var active = false
        set(value) {
            if (field != value) DesktopTrackLog.log("visualizer: ${if (value) "on" else "off"}")
            field = value
        }

    private val ring = FloatArray(SIZE)
    private var ringAt = 0
    private val re = DoubleArray(SIZE)
    private val im = DoubleArray(SIZE)
    private val window = DoubleArray(SIZE) { 0.5 - 0.5 * cos(2 * PI * it / (SIZE - 1)) }
    private val bands = FloatArray(BANDS)
    private val raw = FloatArray(BANDS)
    private var ceiling = 0.05f
    private var lastFftNs = 0L
    private val lock = Any()

    /** Called with each block on its way to the speakers. */
    fun feed(samples: FloatArray, count: Int, channels: Int, sampleRate: Int) {
        if (!active || count <= 0 || channels <= 0 || sampleRate <= 0) return
        synchronized(lock) {
            var i = 0
            while (i + channels <= count) {
                var sum = 0f
                for (c in 0 until channels) sum += samples[i + c]
                ring[ringAt] = sum / channels
                ringAt = (ringAt + 1) % SIZE
                i += channels
            }
            val now = System.nanoTime()
            if (now - lastFftNs < 16_000_000L) return
            lastFftNs = now
            analyse(sampleRate)
        }
    }

    /** Copies the latest bars (0..1) into [out]; false when off or silent. */
    fun read(out: FloatArray): Boolean = synchronized(lock) {
        if (!active) return false
        var loud = false
        for (i in out.indices) {
            val v = bands[(i * BANDS / out.size.coerceAtLeast(1)).coerceAtMost(BANDS - 1)]
            out[i] = v
            if (v > 0.01f) loud = true
        }
        loud
    }

    private fun analyse(sampleRate: Int) {
        for (i in 0 until SIZE) {
            re[i] = ring[(ringAt + i) % SIZE] * window[i]
            im[i] = 0.0
        }
        fft(re, im)
        val binHz = sampleRate.toDouble() / SIZE
        val span = ln(MAX_HZ / MIN_HZ)
        for (b in 0 until BANDS) {
            val from = MIN_HZ * Math.E.pow(span * b / BANDS)
            val to = MIN_HZ * Math.E.pow(span * (b + 1) / BANDS)
            val lo = (from / binHz).toInt().coerceIn(1, SIZE / 2 - 1)
            val hi = max(lo + 1, (to / binHz).toInt().coerceIn(1, SIZE / 2))
            var peak = 0.0
            for (k in lo until hi) peak = max(peak, sqrt(re[k] * re[k] + im[k] * im[k]))
            // dB over a 60 dB range, tilted up toward the treble, which real music carries far less of.
            val db = 20 * log10(peak / (SIZE / 4) + 1e-9) + 12.0 * b / BANDS
            raw[b] = ((db + 60) / 60).toFloat().coerceIn(0f, 1f)
        }
        // Scaled to the song's own recent peak (falling back over ~3 s), so a quiet track moves as
        // much as a loud one; the power curve keeps the gaps between bars visible.
        ceiling = max(raw.max(), ceiling * 0.995f).coerceAtLeast(0.05f)
        for (b in 0 until BANDS) bands[b] = (raw[b] / ceiling).coerceIn(0f, 1f).pow(1.6f)
    }

    /** In-place radix-2 FFT. */
    internal fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val angle = -2 * PI / len
            val wr = cos(angle); val wi = sin(angle)
            var i = 0
            while (i < n) {
                var cr = 1.0; var ci = 0.0
                for (k in 0 until len / 2) {
                    val ar = re[i + k + len / 2] * cr - im[i + k + len / 2] * ci
                    val ai = re[i + k + len / 2] * ci + im[i + k + len / 2] * cr
                    re[i + k + len / 2] = re[i + k] - ar; im[i + k + len / 2] = im[i + k] - ai
                    re[i + k] += ar; im[i + k] += ai
                    val nr = cr * wr - ci * wi; ci = cr * wi + ci * wr; cr = nr
                }
                i += len
            }
            len = len shl 1
        }
    }
}
