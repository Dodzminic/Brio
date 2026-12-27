package com.music.bitchord.desktop

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import kotlin.random.Random

/** The finish of a three-spoke metal reel: Reference silver, Heritage champagne, Master Deck graphite. */
internal class ReelMetal(val light: Color, val base: Color, val dark: Color, val edge: Color)

internal val referenceMetal = ReelMetal(Color(0xFFF2F3F5), Color(0xFFC3C5C9), Color(0xFF7E8086), Color(0xFFE9EAEC))
internal val heritageMetal = ReelMetal(Color(0xFFF6E9CB), Color(0xFFD5BE92), Color(0xFF9C8257), Color(0xFFF1E1BD))
internal val masterMetal = ReelMetal(Color(0xFF85858B), Color(0xFF4B4B50), Color(0xFF25252A), Color(0xFF9A9AA0))

private val reelGeometry = DesktopReelGeometry
private val reelCentre = Offset(reelGeometry.OUTER_RADIUS, reelGeometry.OUTER_RADIUS)

private fun DrawScope.inReel(draw: DrawScope.() -> Unit) {
    val diameter = reelGeometry.OUTER_RADIUS * 2
    scale(size.width / diameter, size.height / diameter, Offset.Zero, draw)
}

/** Three wide windows between the spokes, through which the wound tape shows. */
private val reelWindows: Path = Path().apply {
    val c = reelCentre
    val outer = reelGeometry.OUTER_RADIUS * 0.86f
    val inner = reelGeometry.OUTER_RADIUS * 0.44f
    for (i in 0 until 3) {
        val start = i * 120f - 90f + 22f
        val sweep = 76f
        arcTo(Rect(c.x - outer, c.y - outer, c.x + outer, c.y + outer), start, sweep, true)
        arcTo(Rect(c.x - inner, c.y - inner, c.x + inner, c.y + inner), start + sweep, -sweep, false)
        close()
    }
}

/** The rear flange, seen through the windows beyond the tape. */
internal fun DrawScope.drawMetalReelBack(metal: ReelMetal) = inReel {
    val r = reelGeometry.OUTER_RADIUS
    drawCircle(Brush.radialGradient(listOf(metal.dark, metal.base.copy(alpha = 0.9f), metal.dark), reelCentre, r), r - 1f, reelCentre)
    drawCircle(Color.Black.copy(alpha = 0.35f), r - 6f, reelCentre, style = Stroke(6f))
}

/** The front flange: spun metal with fine circular brushing, the windows cut through it. */
internal fun DrawScope.drawMetalReelFront(metal: ReelMetal, plain: Boolean) = inReel {
    val c = reelCentre
    val r = reelGeometry.OUTER_RADIUS
    clipPath(reelWindows, ClipOp.Difference) {
        // Spun metal catches light in opposite quadrants.
        drawCircle(Brush.sweepGradient(listOf(metal.light, metal.dark, metal.base, metal.light, metal.dark, metal.base, metal.light), c), r - 1f, c)
        if (!plain) {
            val random = Random(23)
            var ring = r * 0.2f
            while (ring < r - 2f) {
                drawCircle((if (random.nextBoolean()) Color.White else Color.Black).copy(alpha = 0.05f * random.nextFloat()), ring, c, style = Stroke(0.7f))
                ring += 1.2f + random.nextFloat()
            }
        }
        drawCircle(Color.Black.copy(alpha = 0.25f), r * 0.44f, c, style = Stroke(4f))
    }
    // Bevelled window edges: shadow on the inside, a bright lip on the cut.
    drawPath(reelWindows, Color.Black.copy(alpha = 0.45f), style = Stroke(3f, join = StrokeJoin.Round))
    drawPath(reelWindows, metal.edge.copy(alpha = 0.55f), style = Stroke(1f, join = StrokeJoin.Round))
    drawCircle(metal.edge.copy(alpha = 0.8f), r - 1.8f, c, style = Stroke(2.2f))
    drawCircle(Color.Black.copy(alpha = 0.4f), r - 4.5f, c, style = Stroke(1.2f))
    if (!plain) drawArc(Color.White.copy(alpha = 0.45f), 200f, 80f, false, Offset(3f, 3f),
        androidx.compose.ui.geometry.Size(2 * r - 6, 2 * r - 6), style = Stroke(1.6f))
}

/** A machined centre cap with the spindle hole, over the label. */
internal fun DrawScope.drawMetalReelHub(metal: ReelMetal) = inReel {
    val c = reelCentre
    drawCircle(Color.Black.copy(alpha = 0.45f), 15f, c + Offset(0f, 2f))
    drawCircle(Brush.sweepGradient(listOf(metal.light, metal.dark, metal.light, metal.base, metal.light), c), 13f, c)
    drawCircle(Color.White.copy(alpha = 0.5f), 12.5f, c, style = Stroke(0.8f))
    drawCircle(Color(0xFF2A2A2E), 3f, c)
}
