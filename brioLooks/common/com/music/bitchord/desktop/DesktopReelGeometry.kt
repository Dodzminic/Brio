package com.music.bitchord.desktop

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

internal data class ReelPoint(val x: Float, val y: Float) {
    operator fun plus(other: ReelPoint) = ReelPoint(x + other.x, y + other.y)
    operator fun minus(other: ReelPoint) = ReelPoint(x - other.x, y - other.y)
    operator fun times(value: Float) = ReelPoint(x * value, y * value)
    fun length() = hypot(x, y)
}

internal data class ReelCircle(val center: ReelPoint, val radius: Float)
internal data class TapeTangent(val start: ReelPoint, val end: ReelPoint)

/** All coordinates share the same fixed 720 x 440 deck, including the removable wheels. */
internal object DesktopReelGeometry {
    const val WIDTH = 720f
    const val HEIGHT = 440f
    const val OUTER_RADIUS = 161f
    const val FULL_PACK_RADIUS = 144f
    val leftHub = ReelPoint(181f, 176f)
    val rightHub = ReelPoint(539f, 176f)
    val guides = listOf(
        ReelCircle(ReelPoint(170f, 369f), 10f),
        ReelCircle(ReelPoint(274f, 393f), 15f),
        ReelCircle(ReelPoint(446f, 393f), 15f),
        ReelCircle(ReelPoint(550f, 369f), 10f),
    )

    /** The contact normal is perpendicular to the common external tangent of both circles. */
    fun externalTangent(a: ReelCircle, b: ReelCircle, side: Int): TapeTangent {
        val distance = b.center - a.center
        val length = distance.length()
        require(length > absRadiusDifference(a, b))
        val axis = distance * (1f / length)
        val along = (a.radius - b.radius) / length
        val perpendicular = ReelPoint(-axis.y, axis.x)
        val normal = axis * along + perpendicular * (side * sqrt((1f - along * along).coerceAtLeast(0f)))
        return TapeTangent(a.center + normal * a.radius, b.center + normal * b.radius)
    }

    private fun absRadiusDifference(a: ReelCircle, b: ReelCircle) =
        kotlin.math.abs(a.radius - b.radius)

    /** Five tangent spans in physical tape-travel order, with the four rollers between them. */
    fun tapeRoute(supplyRadius: Float, takeUpRadius: Float, lift: Float = 0f): List<TapeTangent> {
        val left = ReelCircle(leftHub + ReelPoint(0f, lift), supplyRadius)
        val right = ReelCircle(rightHub + ReelPoint(0f, lift), takeUpRadius)
        return listOf(
            externalTangent(left, guides.first(), 1),
            externalTangent(guides[0], guides[1], 1),
            externalTangent(guides[1], guides[2], 1),
            externalTangent(guides[2], guides[3], 1),
            externalTangent(guides.last(), right, 1),
        )
    }
}

internal fun reelAngle(center: ReelPoint, point: ReelPoint): Float =
    (atan2(point.y - center.y, point.x - center.x) * 180 / PI).toFloat()

internal fun shortestReelAngle(from: Float, to: Float): Float =
    (to - from + 540f).mod(360f) - 180f

/** Forward tape travel is counterclockwise on both reels; a full turn is at most one minute. */
internal fun reelSeekDelta(degrees: Float, durationMs: Long): Float {
    if (durationMs <= 0L || !degrees.isFinite()) return 0f
    return -degrees / 360f * (60_000f / durationMs).coerceAtMost(1f)
}
