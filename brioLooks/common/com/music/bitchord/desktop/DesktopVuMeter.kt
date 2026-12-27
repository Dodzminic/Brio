package com.music.bitchord.desktop

import com.music.bitchord.nanoTime
import kotlin.concurrent.Volatile
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.decrementAndFetch
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

/** What the meters read from one moment of music: needle travel and whether each side peaked. */
internal data class VuReading(val left: Float, val right: Float, val leftPeak: Boolean, val rightPeak: Boolean)

/**
 * Left and right levels of the music, for the Deck skins' VU meters. Read from the blocks the
 * engine already hands the speakers, the same place [DesktopSpectrum] listens; nothing about the
 * audio changes. Costs nothing while no meter is on screen.
 *
 * shortcut: measured when a block is written, a buffer's length (~100 ms) ahead of what is heard;
 * shift by the sink's latency if the needles ever look early.
 */
internal object DesktopVuMeter {
    @OptIn(ExperimentalAtomicApi::class)
    private val users = AtomicInt(0)
    @Volatile private var on = false
    @Volatile private var leftSquare = 0f
    @Volatile private var rightSquare = 0f
    @Volatile private var leftPeak = 0f
    @Volatile private var rightPeak = 0f
    @Volatile private var stampNs = 0L

    @OptIn(ExperimentalAtomicApi::class)
    fun acquire() {
        if (users.incrementAndFetch() == 1) on = true
    }

    @OptIn(ExperimentalAtomicApi::class)
    fun release() {
        if (users.decrementAndFetch() <= 0) {
            users.store(0)
            on = false
            leftSquare = 0f
            rightSquare = 0f
            leftPeak = 0f
            rightPeak = 0f
        }
    }

    /** Called with each block on its way to the speakers. Mono feeds both meters the same level. */
    fun feed(samples: FloatArray, count: Int, channels: Int) {
        if (!on || count <= 0 || channels <= 0) return
        var left = 0.0
        var right = 0.0
        var peakL = 0f
        var peakR = 0f
        var frames = 0
        var i = 0
        while (i + channels <= count) {
            val l = samples[i]
            val r = if (channels > 1) samples[i + 1] else l
            left += l * l
            right += r * r
            peakL = maxOf(peakL, abs(l))
            peakR = maxOf(peakR, abs(r))
            frames++
            i += channels
        }
        if (frames == 0) return
        leftSquare = (left / frames).toFloat()
        rightSquare = (right / frames).toFloat()
        leftPeak = peakL
        rightPeak = peakR
        stampNs = nanoTime()
    }

    /** The latest reading; at rest when nothing has been heard lately. */
    fun read(nowNs: Long): VuReading {
        if (!on || nowNs - stampNs > STALE_NS) return VuReading(0f, 0f, false, false)
        return VuReading(
            VuBallistics.position(leftSquare), VuBallistics.position(rightSquare),
            leftPeak >= VuBallistics.PEAK_LEVEL, rightPeak >= VuBallistics.PEAK_LEVEL,
        )
    }

    private const val STALE_NS = 250_000_000L
}

/** A moving-coil needle: where it is and how fast it is swinging. */
internal data class NeedleState(val position: Float, val velocity: Float)

/** A VU meter's scale and needle physics, kept apart so the arithmetic can be tested. */
internal object VuBallistics {
    /** 0 VU sits at −18 dBFS RMS, the usual digital alignment. */
    const val REFERENCE_DBFS = -18.0
    const val MIN_VU = -20.0
    const val MAX_VU = 3.0

    /** The peak light comes on for samples within 1 dB of full scale. */
    val PEAK_LEVEL = 10.0.pow(-1.0 / 20).toFloat()

    /**
     * A lightly damped spring: the needle reaches a step in about 300 ms, overshoots by about
     * 1.5% and settles, as a VU movement does. Damping below 1 is what gives it the bounce.
     */
    const val NATURAL_FREQUENCY = 16.0
    const val DAMPING = 0.80

    private val minVolts = 10.0.pow(MIN_VU / 20)
    private val maxVolts = 10.0.pow(MAX_VU / 20)

    /** Needle travel for a VU reading: the scale is linear in voltage, as on a real meter. */
    fun travel(vu: Double): Float {
        val volts = 10.0.pow(vu.coerceIn(MIN_VU, MAX_VU) / 20)
        return ((volts - minVolts) / (maxVolts - minVolts)).toFloat().coerceIn(0f, 1f)
    }

    /** Needle travel for a block's mean square. Silence rests the needle at the left stop. */
    fun position(meanSquare: Float): Float {
        if (meanSquare <= 1e-10f) return 0f
        val dbfs = 20 * log10(sqrt(meanSquare.toDouble()))
        return travel(dbfs - REFERENCE_DBFS)
    }

    /** [dt] seconds of needle swing towards [target], in small steps so a slow frame stays stable. */
    fun swing(state: NeedleState, target: Float, dt: Double): NeedleState {
        var x = state.position.toDouble()
        var v = state.velocity.toDouble()
        var left = dt.coerceIn(0.0, 0.25)
        while (left > 0) {
            val h = minOf(left, 0.004)
            val a = NATURAL_FREQUENCY * NATURAL_FREQUENCY * (target - x) - 2 * DAMPING * NATURAL_FREQUENCY * v
            v += a * h
            x += v * h
            // The pin stops just past both ends of the scale.
            if (x < -0.02) { x = -0.02; v = 0.0 }
            if (x > 1.06) { x = 1.06; v = 0.0 }
            left -= h
        }
        return NeedleState(x.toFloat(), v.toFloat())
    }

    /** The peak light fades over about 250 ms once the peak has passed. */
    fun fadeLight(current: Float, lit: Boolean, dt: Double): Float =
        if (lit) 1f else (current * exp(-dt / 0.09)).toFloat()
}
