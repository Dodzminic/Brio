package com.music.bitchord.desktop

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/** The two packs share a constant cross-sectional area of tape. Dimensions are in millimetres. */
internal class DesktopTapeSimulation(
    private val hubRadius: Double = 10.0,
    private val fullRadius: Double = 23.0,
    private val tapeSpeed: Double = 47.6,
) {
    private val area = fullRadius * fullRadius - hubRadius * hubRadius

    fun progress(value: Float, durationMs: Long): Float =
        if (durationMs <= 0 || !value.isFinite()) 0f else value.coerceIn(0f, 1f)

    fun radii(progress: Float, durationMs: Long): TapeRadii {
        val p = progress(progress, durationMs)
        return TapeRadii(
            sqrt(hubRadius * hubRadius + (1 - p) * area),
            sqrt(hubRadius * hubRadius + p * area),
        )
    }

    /**
     * Integrate linear tape travel divided by the changing radius. The phase comes from the
     * actual reported progress, so it can also run backwards when the listener seeks.
     */
    fun rotationDelta(from: Float, to: Float, durationMs: Long): TapeRotation {
        if (durationMs <= 0L) return TapeRotation(0.0, 0.0)
        val a = radii(from, durationMs)
        val b = radii(to, durationMs)
        val scale = 2.0 * tapeSpeed * (durationMs / 1000.0) / area * 180.0 / PI
        return TapeRotation((a.supply - b.supply) * scale, (b.takeUp - a.takeUp) * scale)
    }

    fun normalizedRadius(radius: Double): Float = (radius / fullRadius).toFloat()
}

internal data class TapeRadii(val supply: Double, val takeUp: Double)
internal data class TapeRotation(val supply: Double, val takeUp: Double)

/** How quickly a reel answers the tape, per second. Metal ones take about half a second to run up and to stop. */
internal const val PLASTIC_REEL_EASING = 24.0
internal const val METAL_REEL_EASING = 8.0

/** A short visual settling motion follows the sampled playhead without advancing its tape packs. */
internal class TapeReelMotion(
    private val simulation: DesktopTapeSimulation,
    initial: Float,
    private val easing: Double = PLASTIC_REEL_EASING,
) {
    private var previous = initial
    private var supplyTarget = 0.0
    private var takeUpTarget = 0.0
    private var supply = 0.0
    private var takeUp = 0.0

    fun sample(fraction: Float, durationMs: Long, seconds: Double): TapeRotation {
        val p = simulation.progress(fraction, durationMs)
        val delta = simulation.rotationDelta(previous, p, durationMs)
        previous = p
        // A several-minute jump transfers the tape immediately and shows a short winding motion.
        supplyTarget += delta.supply.coerceIn(-180.0, 180.0)
        takeUpTarget += delta.takeUp.coerceIn(-180.0, 180.0)
        val share = 1.0 - exp(-seconds.coerceIn(0.0, 0.1) * easing)
        supply += (supplyTarget - supply) * share
        takeUp += (takeUpTarget - takeUp) * share
        if (abs(supplyTarget - supply) < 0.05) supply = supplyTarget
        if (abs(takeUpTarget - takeUp) < 0.05) takeUp = takeUpTarget
        return TapeRotation(supply % 360.0, takeUp % 360.0)
    }

    fun settle(fraction: Float, durationMs: Long) {
        rebase(fraction, durationMs)
        supply = supplyTarget
        takeUp = takeUpTarget
    }

    /** Stop extrapolation without making a stationary reel turn backwards. */
    fun rebase(fraction: Float, durationMs: Long) {
        previous = simulation.progress(fraction, durationMs)
    }

    fun adoptRotation(rotation: TapeRotation, fraction: Float, durationMs: Long) {
        rebase(fraction, durationMs)
        supply = rotation.supply
        takeUp = rotation.takeUp
        supplyTarget = supply
        takeUpTarget = takeUp
    }
}
