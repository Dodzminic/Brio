package com.music.bitchord.desktop

import kotlin.math.roundToInt
import com.music.bitchord.ui.player.TurningMarks
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val deck = DesktopReelGeometry
private val wheelCenter = Offset(deck.OUTER_RADIUS, deck.OUTER_RADIUS)
private fun ReelPoint.offset() = Offset(x, y)

/** Fixed parts of the open transport share a coordinate system with the two wheel mounts. */
internal fun DrawScope.drawOpenReelTransport(plate: Boolean = true) {
    scale(size.width / deck.WIDTH, size.height / deck.HEIGHT, Offset.Zero) {
        if (plate) {
        for (i in 0..4) {
            drawRoundRect(Color.Black.copy(alpha = 0.055f), Offset(65f - i, 339f + i * 2),
                Size(590f + i * 2, 88f), CornerRadius(15f))
        }
        drawRoundRect(
            Brush.verticalGradient(listOf(Color(0xFF5F5D61), Color(0xFF302F34), Color(0xFF232226)), 332f, 431f),
            Offset(65f, 332f), Size(590f, 97f), CornerRadius(13f),
        )
        // Restrained brushed-metal grain follows the stationary mounting plate.
        for (y in 343..418 step 2) {
            drawLine(Color.White.copy(alpha = if (y % 6 == 0) 0.033f else 0.014f),
                Offset(80f, y.toFloat()), Offset(640f, y.toFloat()), 0.55f)
        }
        drawRoundRect(Color.White.copy(alpha = 0.35f), Offset(66f, 333f), Size(588f, 95f),
            CornerRadius(12f), style = Stroke(1.3f))
        drawRoundRect(Color.Black.copy(alpha = 0.54f), Offset(67f, 335f), Size(586f, 91f),
            CornerRadius(11f), style = Stroke(1.3f))
        for (x in listOf(81f, 639f)) for (y in listOf(347f, 414f)) drawDeckScrew(Offset(x, y))
        }

        for (hub in listOf(deck.leftHub, deck.rightHub)) drawDriveSpindle(hub.offset())
        for (guide in deck.guides) drawGuideRoller(guide.center.offset(), guide.radius)
        drawPlaybackHead()
        // Hardware Mode's machine has no mounting plate; a lit head cover sits on its own panel instead.
        if (!plate) drawHeadCover()
    }
}

/** A chrome head cover with two warm lamps behind its windows, as on the Hardware Mode reel deck. */
private fun DrawScope.drawHeadCover() {
    drawRoundRect(Color.Black.copy(alpha = 0.5f), Offset(282f, 374f), Size(156f, 58f), CornerRadius(10f))
    drawRoundRect(
        Brush.verticalGradient(listOf(Color(0xFFE3E1DD), Color(0xFF9A979B), Color(0xFF4E4C52), Color(0xFF8E8B90)), 370f, 428f),
        Offset(286f, 370f), Size(148f, 56f), CornerRadius(9f),
    )
    drawRoundRect(Color.White.copy(alpha = 0.45f), Offset(287f, 371f), Size(146f, 54f), CornerRadius(8f), style = Stroke(1f))
    for (x in listOf(296f, 424f)) drawDeckScrew(Offset(x, 398f))
    for (x in listOf(318f, 366f)) {
        drawRoundRect(Color(0xFF120E0A), Offset(x, 400f), Size(36f, 16f), CornerRadius(3f))
        drawRoundRect(
            Brush.radialGradient(listOf(Color(0xFFFFD58A), Color(0xFFE59A35), Color(0x00E59A35)), Offset(x + 18f, 408f), 20f),
            Offset(x + 2f, 402f), Size(32f, 12f), CornerRadius(2f),
        )
    }
}

private fun DrawScope.drawDeckScrew(center: Offset) {
    drawCircle(Color.Black.copy(alpha = 0.75f), 6.5f, center)
    drawCircle(Brush.linearGradient(listOf(Color(0xFF9F9C9E), Color(0xFF353438), Color(0xFF646267)),
        center - Offset(5f, 5f), center + Offset(5f, 5f)), 5.2f, center)
    rotate(35f, center) {
        drawLine(Color(0xFF242328), center - Offset(3f, 0f), center + Offset(3f, 0f), 1.4f, StrokeCap.Round)
    }
}

private fun DrawScope.drawDriveSpindle(center: Offset) {
    drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.67f), Color.Transparent),
        center + Offset(0f, 4f), 38f), 38f, center + Offset(0f, 4f))
    drawCircle(Brush.radialGradient(listOf(Color(0xFF85818A), Color(0xFF343339), Color(0xFF121116)),
        center - Offset(5f, 6f), 29f), 29f, center)
    drawCircle(Brush.sweepGradient(listOf(Color(0xFFDAD7D4), Color(0xFF59565C),
        Color(0xFFCCC9C8), Color(0xFF68666B), Color(0xFFDAD7D4)), center), 24f, center)
    drawCircle(Color(0xFF313036), 19f, center)
    drawCircle(Color.White.copy(alpha = 0.49f), 17f, center, style = Stroke(1f))
    for (i in 0 until 3) {
        val radians = i * 2 * PI / 3
        val direction = Offset(cos(radians).toFloat(), sin(radians).toFloat())
        drawCircle(Color(0xFF1B1B1F), 2.7f, center + direction * 21f)
    }
    // Machined spindle, visibly protruding when the reel is removed.
    drawRoundRect(
        Brush.horizontalGradient(listOf(Color(0xFF37363C), Color(0xFFE4E1DE), Color(0xFF807D83), Color(0xFF242328)),
            center.x - 6f, center.x + 6f),
        center + Offset(-6f, -18f), Size(12f, 28f), CornerRadius(3f),
    )
    drawOval(Brush.linearGradient(listOf(Color(0xFFF3F1EE), Color(0xFF68666D))),
        center + Offset(-6f, -21f), Size(12f, 7f))
    drawCircle(Color(0xFFADAAAF), 3.4f, center + Offset(0f, -17f))
}

private fun DrawScope.drawGuideRoller(center: Offset, radius: Float) {
    drawCircle(Color.Black.copy(alpha = 0.7f), radius + 4f, center + Offset(0f, 2.5f))
    drawCircle(Brush.sweepGradient(listOf(Color(0xFFD5D2D2), Color(0xFF3A383D), Color(0xFF97949A),
        Color(0xFF49474C), Color(0xFFD5D2D2)), center), radius, center)
    drawCircle(Color(0xFF28272D), radius * 0.74f, center)
    drawCircle(Brush.sweepGradient(listOf(Color(0xFFC2BEC2), Color(0xFF67646B), Color(0xFFE7E3DF),
        Color(0xFF5C595F), Color(0xFFC2BEC2)), center), radius * 0.62f, center)
    drawCircle(Color.White.copy(alpha = 0.47f), radius - 0.9f, center, style = Stroke(0.9f))
}

private fun DrawScope.drawPlaybackHead() {
    drawRoundRect(Color.Black.copy(alpha = 0.66f), Offset(318f, 363f), Size(84f, 48f), CornerRadius(7f))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF8B888D), Color(0xFF35333A), Color(0xFF1F1E23)),
        360f, 410f), Offset(321f, 361f), Size(78f, 49f), CornerRadius(6f))
    for (x in listOf(327f, 393f)) for (y in listOf(368f, 400f)) drawDeckScrew(Offset(x, y))
    drawRoundRect(
        Brush.verticalGradient(listOf(Color(0xFFE5E0DA), Color(0xFFAAA6AA), Color(0xFF77747A), Color(0xFFC3C0C2)),
            359f, 398f),
        Offset(337f, 359f), Size(46f, 39f), CornerRadius(4f),
    )
    for (y in 364..393 step 2) drawLine(Color.Black.copy(alpha = 0.055f), Offset(341f, y.toFloat()), Offset(379f, y.toFloat()), 0.45f)
    drawRoundRect(Color.White.copy(alpha = 0.53f), Offset(338f, 360f), Size(44f, 37f), CornerRadius(3f), style = Stroke(1f))
    // The tape runs along the lower pole piece, directly across the playback head.
    drawRoundRect(Color(0xFF19191D), Offset(341f, 399f), Size(38f, 9f), CornerRadius(2f))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFCECBCA), Color(0xFF5D5A60)), 403f, 409f),
        Offset(343f, 403f), Size(34f, 6f), CornerRadius(1.5f))
}

/** Retract toward the two reels, or thread from them back through the fixed rollers. */
internal fun DrawScope.drawOpenReelTape(radii: TapeRadii, pose: ReelMountPose, thread: Float, tape: DesktopTapeSimulation, fromSupply: Boolean = false, takeUp: Double = 0.0) {
    if (thread <= 0.001f) return
    val left = tape.normalizedRadius(radii.supply) * deck.FULL_PACK_RADIUS * pose.scale
    val right = tape.normalizedRadius(radii.takeUp) * deck.FULL_PACK_RADIUS * pose.scale
    val route = deck.tapeRoute(left, right, pose.lift * deck.OUTER_RADIUS * 2)
    val path = Path().apply {
        moveTo(route[0].start.x, route[0].start.y)
        lineTo(route[0].end.x, route[0].end.y)
        for (index in deck.guides.indices) {
            val guide = deck.guides[index]
            val start = reelAngle(guide.center, route[index].end)
            val end = reelAngle(guide.center, route[index + 1].start)
            val c = guide.center
            val r = guide.radius
            arcTo(Rect(c.x - r, c.y - r, c.x + r, c.y + r), start,
                shortestReelAngle(start, end), false)
            lineTo(route[index + 1].end.x, route[index + 1].end.y)
        }
    }
    val visiblePath = if (thread >= 0.999f) path else {
        val measure = PathMeasure().apply { setPath(path, false) }
        val length = measure.length * thread.coerceIn(0f, 1f)
        Path().apply {
            if (fromSupply) measure.getSegment(0f, length, this, true)
            else {
                measure.getSegment(0f, length / 2, this, true)
                measure.getSegment(measure.length - length / 2, measure.length, this, true)
            }
        }
    }
    scale(size.width / deck.WIDTH, size.height / deck.HEIGHT, Offset.Zero) {
        drawPath(visiblePath, Color.Black.copy(alpha = 0.47f), style = Stroke(5.7f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(visiblePath, Color(0xFF805037), style = Stroke(3.7f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(visiblePath, Color(0xFFBC8661).copy(alpha = 0.42f),
            style = Stroke(1.05f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        // Light and dark stretches of the oxide run along with the tape.
        val run = -(takeUp / 360 * TAPE_TURN).toFloat()
        for ((color, pattern) in listOf(Color(0xFFF2C79E).copy(alpha = 0.13f) to LIGHT_RUN, Color(0xFF2A150C).copy(alpha = 0.17f) to DARK_RUN)) {
            for (inset in softSteps(6f)) drawPath(visiblePath, color, style = Stroke(3.4f, pathEffect = PathEffect.dashPathEffect(shorter(pattern, inset), run - inset)))
        }
    }
}

private fun DrawScope.reelCoordinates(draw: DrawScope.() -> Unit) {
    val diameter = deck.OUTER_RADIUS * 2
    scale(size.width / diameter, size.height / diameter, Offset.Zero, draw)
}

/** Back flange, visible through the open spaces between the spokes. */
internal fun DrawScope.drawClearReelBack(tint: Color) = reelCoordinates {
    val c = wheelCenter
    val radius = deck.OUTER_RADIUS
    val clear = lerp(Color(0xFFABA5AD), tint, 0.28f)
    drawCircle(Brush.radialGradient(listOf(
        clear.copy(alpha = 0.045f), clear.copy(alpha = 0.06f), clear.copy(alpha = 0.17f)), c, radius),
        radius - 1, c)
    drawCircle(Color.Black.copy(alpha = 0.29f), radius - 6, c, style = Stroke(7f))
    drawCircle(clear.copy(alpha = 0.33f), radius - 6.5f, c, style = Stroke(1.2f))
}

/** Fine concentric magnetic tape layers change radius while the clear reel stays the same size. */
/**
 * How much tape one turn of the take-up reel moves, in the deck's units, and stretches of it that add up to a third of that.
 *
 * shortcut: a half-full reel is taken at every moment, since rotations wrap at a full turn; good for the eye, not for measuring.
 */
private const val TAPE_TURN = 603f
private val LIGHT_RUN = floatArrayOf(34f, 38f, 22f, 30f, 42f, 35f)
// Begins with an empty dash, so that the dark falls between the light.
private val DARK_RUN = floatArrayOf(0f, 35f, 34f, 27f, 24f, 81f)

/** How far each of the layers that fade a stretch in and out is drawn in from its ends, up to [most]. */
internal fun softSteps(most: Float) = List(4) { most * it / 3 }

/** The same pattern with [inset] taken off both ends of every stretch. Start it [inset] earlier. */
internal fun shorter(pattern: FloatArray, inset: Float) = FloatArray(pattern.size) { i ->
    if (i % 2 == 0) (pattern[i] - 2 * inset).coerceAtLeast(0f) else pattern[i] + pattern[i - 1] - (pattern[i - 1] - 2 * inset).coerceAtLeast(0f)
}

/** Three holes in the cap of a guide roller of [unit] radius in the deck's units, driven by the tape; [radius] is its size as drawn. */
internal fun DrawScope.rollerMarks(center: Offset, radius: Float, unit: Float, takeUp: Double) {
    // Whole thirds of a turn for each turn of the reel, so nothing jumps where its angle wraps.
    val thirds = (TAPE_TURN / (2 * PI * unit) * 3).roundToInt()
    rotate((-takeUp * thirds / 3 % 360).toFloat(), center) {
        for (i in 0 until 3) {
            val a = i * 2 * PI / 3
            val at = center + Offset(cos(a).toFloat(), sin(a).toFloat()) * radius * 0.92f
            drawCircle(Color.White.copy(alpha = 0.55f), radius * 0.25f, at + Offset(radius, radius) * 0.05f)
            drawCircle(Color(0xFF111114), radius * 0.22f, at)
        }
    }
}

internal fun DrawScope.drawOpenTapePack(radius: Float) = reelCoordinates {
    val c = wheelCenter
    val r = radius.coerceIn(1f, deck.FULL_PACK_RADIUS)
    drawCircle(Color.Black.copy(alpha = 0.25f), r + 2f, c)
    drawCircle(Brush.radialGradient(listOf(Color(0xFF382318), Color(0xFF69503B), Color(0xFF39271E)), c, r),
        r, c)
    var groove = 56f
    var index = 0
    while (groove < r) {
        drawCircle(Color(0xFFD2A47A).copy(alpha = if (index % 5 == 0) 0.21f else 0.085f),
            groove, c, style = Stroke(0.7f))
        groove += 1.35f
        index++
    }
    // Drawn on the turning reel, so it turns with it.
    with(TurningMarks.tape) { draw(c, 52f, r, 0f) }
    drawCircle(Color(0xFF291B16), r - 0.6f, c, style = Stroke(1.1f))
    drawCircle(Color(0xFFB18A6B).copy(alpha = 0.33f), r - 1.6f, c, style = Stroke(0.7f))
}

/** Clear acrylic flange with three molded, beveled spokes and a polished multi-layer rim. */
internal fun DrawScope.drawClearReelFront(tint: Color) = reelCoordinates {
    val c = wheelCenter
    val r = deck.OUTER_RADIUS
    val clear = lerp(Color(0xFFD8D1D9), tint, 0.23f)
    drawCircle(Brush.radialGradient(listOf(
        clear.copy(alpha = 0.005f), clear.copy(alpha = 0.025f), clear.copy(alpha = 0.10f)), c, r), r - 5, c)
    val spoke = Path().apply {
        moveTo(c.x - 27f, c.y - 51f)
        cubicTo(c.x - 35f, c.y - 78f, c.x - 53f, c.y - 116f, c.x - 56f, c.y - 140f)
        cubicTo(c.x - 57f, c.y - 152f, c.x - 43f, c.y - 152f, c.x - 32f, c.y - 153f)
        cubicTo(c.x - 10f, c.y - 157f, c.x + 12f, c.y - 157f, c.x + 32f, c.y - 153f)
        cubicTo(c.x + 43f, c.y - 152f, c.x + 57f, c.y - 152f, c.x + 56f, c.y - 140f)
        cubicTo(c.x + 53f, c.y - 116f, c.x + 35f, c.y - 78f, c.x + 27f, c.y - 51f)
        close()
    }
    for (index in 0 until 3) rotate(index * 120f + 30f, c) {
        drawPath(spoke, Color.Black.copy(alpha = 0.20f), style = Stroke(3f, join = StrokeJoin.Round))
        drawPath(spoke, Brush.horizontalGradient(listOf(
            clear.copy(alpha = 0.33f), clear.copy(alpha = 0.075f), Color(0xFF5F565F).copy(alpha = 0.19f),
            clear.copy(alpha = 0.26f)), c.x - 56f, c.x + 56f))
        drawPath(spoke, clear.copy(alpha = 0.46f), style = Stroke(1.05f, join = StrokeJoin.Round))
    }
    // Several concentric polished edges suggest real acrylic thickness and contact highlights.
    drawCircle(Brush.sweepGradient(listOf(clear.copy(alpha = 0.78f), clear.copy(alpha = 0.23f),
        clear.copy(alpha = 0.62f), clear.copy(alpha = 0.20f), clear.copy(alpha = 0.78f)), c),
        r - 1.8f, c, style = Stroke(2.4f))
    drawCircle(Color.Black.copy(alpha = 0.34f), r - 4.2f, c, style = Stroke(1.1f))
    drawCircle(clear.copy(alpha = 0.38f), r - 7f, c, style = Stroke(1.5f))
    drawArc(Color.White.copy(alpha = 0.51f), 198f, 91f, false, Offset(2.5f, 2.5f),
        Size(2 * r - 5, 2 * r - 5), style = Stroke(1.5f, cap = StrokeCap.Round))
    drawArc(clear.copy(alpha = 0.39f), 4f, 68f, false, Offset(5f, 5f),
        Size(2 * r - 10, 2 * r - 10), style = Stroke(1.4f, cap = StrokeCap.Round))
    drawCircle(Color.Black.copy(alpha = 0.51f), r * 0.405f, c, style = Stroke(5f))
}

internal fun DrawScope.drawOpenReelHub(tint: Color) = reelCoordinates {
    val c = wheelCenter
    val labelR = deck.OUTER_RADIUS * 0.4f
    val edge = lerp(Color(0xFFDFD9D6), tint, 0.18f)
    drawCircle(edge.copy(alpha = 0.68f), labelR, c, style = Stroke(1.7f))
    drawCircle(Color.Black.copy(alpha = 0.45f), 18f, c + Offset(0f, 2f))
    drawCircle(Brush.sweepGradient(listOf(Color(0xFFDDD9D7), Color(0xFF4C4B51),
        Color(0xFFABA8AB), Color(0xFF6B6970), Color(0xFFE5E1DD), Color(0xFFDDD9D7)), c), 16f, c)
    for (r in 5..15 step 2) drawCircle(Color.White.copy(alpha = 0.09f), r.toFloat(), c, style = Stroke(0.55f))
    drawCircle(Color.White.copy(alpha = 0.6f), 15.2f, c, style = Stroke(0.8f))
    drawCircle(Color(0xFF5A585E), 2.2f, c)
}
