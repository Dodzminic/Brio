package com.music.bitchord.ui.player

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The uneven sheen of a pressed record or of wound tape. Both are perfect rings, so without it nothing tells that
 * they turn. Each streak is a place round the ring, half its width and how strongly it shows; below nothing is darker.
 */
class TurningMarks(light: Color, dark: Color) {
    /** Colour stops round the ring, starting and ending at nothing. */
    val stops: List<Pair<Float, Color>> = STREAKS.flatMap { (at, half, strength) ->
        val ink = if (strength > 0) light.copy(alpha = light.alpha * strength) else dark.copy(alpha = dark.alpha * -strength)
        listOf(at - half to ink.copy(alpha = 0f), at to ink, at + half to ink.copy(alpha = 0f))
    }
    private val brush = Brush.sweepGradient(*stops.toTypedArray(), center = Offset.Zero)

    /** The ring between [inner] and [outer], turned [degrees] clockwise. */
    fun DrawScope.draw(center: Offset, inner: Float, outer: Float, degrees: Float, alpha: Float = 1f) {
        if (outer <= inner || alpha <= 0f) return
        translate(center.x, center.y) {
            rotate(degrees, Offset.Zero) { drawCircle(brush, (inner + outer) / 2, Offset.Zero, alpha, Stroke(outer - inner)) }
        }
    }

    companion object {
        // Before the two below, which are made from it.
        private val STREAKS = listOf(
            Triple(0.040f, 0.030f, 1f), Triple(0.105f, 0.022f, -0.8f), Triple(0.170f, 0.012f, 0.55f), Triple(0.262f, 0.045f, -1f),
            Triple(0.345f, 0.020f, 0.8f), Triple(0.400f, 0.014f, -0.5f), Triple(0.478f, 0.040f, 0.65f), Triple(0.560f, 0.018f, -0.9f),
            Triple(0.615f, 0.010f, 1f), Triple(0.700f, 0.050f, -0.6f), Triple(0.790f, 0.028f, 0.9f), Triple(0.862f, 0.020f, -1f),
            Triple(0.935f, 0.035f, 0.5f),
        )

        val vinyl = TurningMarks(Color.White.copy(alpha = 0.17f), Color.Black.copy(alpha = 0.42f))
        val tape = TurningMarks(Color(0xFFE9B88F).copy(alpha = 0.30f), Color.Black.copy(alpha = 0.42f))
    }
}

private const val STROBE_DOTS = 72
private val strobe = List(STROBE_DOTS) { (it * 2 * PI / STROBE_DOTS).let { a -> Offset(cos(a).toFloat(), sin(a).toFloat()) } }

/** The strobe dots milled into a platter's rim, turned [degrees] clockwise; the light on them comes from the upper left. */
internal fun DrawScope.strobeDots(center: Offset, radius: Float, dot: Float, degrees: Float) {
    fun ring(shift: Offset, color: Color, width: Float) = translate(center.x + shift.x, center.y + shift.y) {
        rotate(degrees, Offset.Zero) { drawPoints(strobe.map { it * radius }, PointMode.Points, color, width, StrokeCap.Round) }
    }
    ring(Offset(dot, dot) * 0.16f, Color.White.copy(alpha = 0.75f), dot)
    ring(Offset.Zero, Color(0xFF19191C), dot * 0.92f)
}
