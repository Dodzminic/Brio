package com.music.bitchord.desktop

import com.music.bitchord.nanoTime
import kotlin.concurrent.Volatile
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.decrementAndFetch
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * How strongly each side of the music plays between 20 and 150 Hz, for the boombox's speaker cones. It reads the
 * same blocks as [DesktopVuMeter] and never writes to them, so what is heard is untouched. Costs nothing while no cone is
 * on screen.
 *
 * shortcut: like the meters, a buffer's length ahead of what is heard; shift both by the sink's latency if it ever shows.
 */
internal object DesktopBassMeter {
    @OptIn(ExperimentalAtomicApi::class)
    private val users = AtomicInt(0)
    @Volatile private var on = false
    @Volatile private var levelL = 0f
    @Volatile private var levelR = 0f
    @Volatile private var stampNs = 0L

    // The filters' own state: only the audio thread touches it.
    private var rate = 0
    private val low = DoubleArray(5)
    private val high = DoubleArray(5)
    private val memory = Array(2) { DoubleArray(4) }
    private val envelope = DoubleArray(2)
    private var fall = 0.0

    @OptIn(ExperimentalAtomicApi::class)
    fun acquire() {
        if (users.incrementAndFetch() == 1) on = true
    }

    @OptIn(ExperimentalAtomicApi::class)
    fun release() {
        if (users.decrementAndFetch() <= 0) {
            users.store(0)
            on = false
            levelL = 0f
            levelR = 0f
        }
    }

    /** Called with each block on its way to the speakers. Mono moves both cones alike. */
    fun feed(samples: FloatArray, count: Int, channels: Int, sampleRate: Int) {
        if (!on || count <= 0 || channels <= 0 || sampleRate < 1_000) return
        val now = nanoTime()
        if (sampleRate != rate || now - stampNs > STALE_NS) tune(sampleRate)
        val sides = minOf(channels, 2)
        for (side in 0 until sides) {
            val m = memory[side]
            var peak = envelope[side]
            var i = side
            while (i < count) {
                val x = samples[i].toDouble()
                val band = low[0] * x + m[0]
                m[0] = low[1] * x - low[3] * band + m[1]
                m[1] = low[2] * x - low[4] * band
                val y = high[0] * band + m[2]
                m[2] = high[1] * band - high[3] * y + m[3]
                m[3] = high[2] * band - high[4] * y
                peak = maxOf(abs(y), peak * fall)
                i += channels
            }
            envelope[side] = if (peak.isFinite()) peak else { m.fill(0.0); 0.0 }
        }
        levelL = envelope[0].toFloat()
        levelR = envelope[sides - 1].toFloat()
        stampNs = now
    }

    /** The latest amplitude of the bass, left and right, 1 for a full-scale tone; nothing when nothing was heard lately. */
    fun left(nowNs: Long) = if (!on || nowNs - stampNs > STALE_NS) 0f else levelL
    fun right(nowNs: Long) = if (!on || nowNs - stampNs > STALE_NS) 0f else levelR

    /** Second-order Butterworth filters at both ends of the band, and an envelope that holds on over one slow wave. */
    private fun tune(sampleRate: Int) {
        rate = sampleRate
        fun design(into: DoubleArray, hz: Double, pass: Int) {
            val w = 2 * PI * hz / sampleRate
            val alpha = sin(w) / sqrt(2.0)
            val a0 = 1 + alpha
            val side = if (pass > 0) 1 - cos(w) else 1 + cos(w)
            into[0] = side / 2 / a0
            into[1] = pass * side / a0
            into[2] = side / 2 / a0
            into[3] = -2 * cos(w) / a0
            into[4] = (1 - alpha) / a0
        }
        design(low, 150.0, 1)
        design(high, 20.0, -1)
        memory.forEach { it.fill(0.0) }
        envelope.fill(0.0)
        fall = exp(-1.0 / (0.06 * sampleRate))
    }

    private const val STALE_NS = 250_000_000L
}

/** How a cone follows the bass, kept apart so the arithmetic can be tested. */
internal object ConeMotion {
    private const val ATTACK = 0.018
    private const val RELEASE = 0.085
    /** What a loud high tone still leaves behind the filters: a cone must not lean on it. */
    private const val QUIET = 0.02f

    /** Where the cone belongs, 0 at rest and 1 all the way out, for an amplitude and the listener's own [excursion] in percent. */
    fun target(amplitude: Float, excursion: Int): Float =
        (((amplitude - QUIET) / (0.5f - QUIET)).coerceIn(0f, 1f).pow(0.7f) * excursion / 100f).coerceIn(0f, 1f)

    /** [dt] seconds closer to [target]: quickly out, softly back. */
    fun follow(at: Float, target: Float, dt: Double): Float {
        val next = target + (at - target) * exp(-dt.coerceIn(0.0, 0.25) / if (target > at) ATTACK else RELEASE).toFloat()
        return if (target == 0f && next < 0.002f) 0f else next
    }
}
