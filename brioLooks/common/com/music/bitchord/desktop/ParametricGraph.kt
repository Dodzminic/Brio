package com.music.bitchord.desktop

import kotlin.math.roundToLong
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.desktop.atmosphere.HAS_POINTER
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow

internal fun across(hz: Double): Float = (ln(hz / 20.0) / ln(1_000.0)).toFloat()

/** The combined curve, worked out from the same numbers the sound goes through. */
@Composable
internal fun ResponseGraph(
    tuning: ParametricTuning,
    rate: Int,
    chosen: Int?,
    onChoose: (Int) -> Unit,
    modifier: Modifier,
    /** Off for a curve that is not made of points to take hold of. */
    points: Boolean = true,
    onMove: (ParametricFilter, done: Boolean) -> Unit,
) {
    val curve = remember(tuning.filters, rate) {
        val active = tuning.filters.filter { it.enabled }.map { Section.of(it, rate) }
        FloatArray(CURVE_POINTS + 1) { at -> val hz = 20.0 * 1_000.0.pow(at.toDouble() / CURVE_POINTS); active.sumOf { it.db(hz, rate) }.toFloat() }
    }
    // Room for what is there, in steps of 6 dB, so the scale does not creep under a drag.
    val most = max(tuning.filters.maxOfOrNull { abs(it.gainDb) } ?: 0.0, curve.maxOf { it }.toDouble())
    val reach = (ceil(most / 6 + 0.2) * 6).coerceIn(12.0, 30.0).toFloat()
    val filters by rememberUpdatedState(if (points) tuning.filters else emptyList())
    val scale by rememberUpdatedState(reach)
    val picked by rememberUpdatedState(chosen)
    val move by rememberUpdatedState(onMove)
    val pick by rememberUpdatedState(onChoose)
    val ink = PanelInk
    val soft = DesktopSecondary
    val measurer = rememberTextMeasurer()

    fun place(f: ParametricFilter, size: Size) = Offset(across(f.hz) * size.width, size.height * (0.5f - (f.gainDb / (scale * 2)).toFloat()))

    Canvas(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(PanelInk.copy(alpha = 0.04f))
            .border(1.dp, PanelInk.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type != PointerEventType.Scroll) continue
                        val filter = filters.firstOrNull { it.id == picked } ?: continue
                        val turn = event.changes.first().scrollDelta.y
                        event.changes.forEach { it.consume() }
                        move(filter.copy(q = filter.q * 1.12.pow(-turn.toDouble())).clean(), true)
                    }
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val area = Size(size.width.toFloat(), size.height.toFloat())
                    val grabbed = filters.minByOrNull { (place(it, area) - down.position).getDistance() }
                        ?.takeIf { (place(it, area) - down.position).getDistance() < GRAB.toPx() } ?: return@awaitEachGesture
                    down.consume()
                    pick(grabbed.id)
                    var latest = grabbed
                    var moved = false
                    // Held to the pointer rather than a jump to it: a point is grabbed off its middle.
                    val offset = place(grabbed, area) - down.position
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        if (change.positionChanged()) {
                            change.consume()
                            val at = change.position + offset
                            val gain = (0.5 - at.y / area.height) * scale * 2
                            latest = grabbed.copy(
                                hz = 20.0 * 1_000.0.pow((at.x / area.width).coerceIn(0f, 1f).toDouble()),
                                gainDb = (gain * 10).roundToLong() / 10.0,
                            ).clean()
                            moved = true
                            move(latest, false)
                        }
                    }
                    if (moved) move(latest, true)
                }
            },
    ) {
        val style = TextStyle(color = soft, fontSize = 9.sp)
        for (hz in GRID_HZ) {
            val x = across(hz) * size.width
            drawLine(ink.copy(alpha = 0.07f), Offset(x, 0f), Offset(x, size.height))
            val label = measurer.measure(if (hz >= 1_000) "${(hz / 1_000).toInt()}k" else "${hz.toInt()}", style)
            if (x + label.size.width + 3 < size.width) drawText(label, topLeft = Offset(x + 3.dp.toPx(), size.height - label.size.height - 2))
        }
        val step = if (reach > 18) 12 else 6
        for (db in (-reach.toInt()..reach.toInt()).filter { it % step == 0 && abs(it) < reach }) {
            val y = size.height * (0.5f - db / (reach * 2))
            drawLine(ink.copy(alpha = if (db == 0) 0.25f else 0.07f), Offset(0f, y), Offset(size.width, y))
            drawText(measurer.measure(if (db > 0) "+$db" else "$db", style), topLeft = Offset(4.dp.toPx(), y + 1))
        }
        fun y(db: Float) = size.height * (0.5f - db / (reach * 2))
        val path = Path()
        curve.forEachIndexed { at, db -> (at * size.width / CURVE_POINTS).let { x -> if (at == 0) path.moveTo(x, y(db)) else path.lineTo(x, y(db)) } }
        val fill = Path().apply { addPath(path); lineTo(size.width, y(0f)); lineTo(0f, y(0f)); close() }
        drawPath(fill, ink.copy(alpha = 0.08f))
        drawPath(path, ink, style = Stroke(2.dp.toPx()))
        val preamp = tuning.effectivePreampDb(rate).toFloat()
        if (abs(preamp) > 0.05f) drawLine(ink.copy(alpha = 0.45f), Offset(0f, y(preamp)), Offset(size.width, y(preamp)), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f)))
        if (points) tuning.filters.forEachIndexed { at, f ->
            val centre = place(f, size)
            val on = f.id == chosen
            if (on) drawCircle(ink.copy(alpha = 0.2f), 15.dp.toPx(), centre)
            drawCircle(ink.copy(alpha = if (f.enabled) 1f else 0.35f), 9.dp.toPx(), centre)
            val label = measurer.measure("${at + 1}", TextStyle(color = paperFor(ink), fontSize = 10.sp, fontWeight = FontWeight.Bold))
            drawText(label, topLeft = centre - Offset(label.size.width / 2f, label.size.height / 2f))
        }
    }
}

/** What reads on top of [ink]: dark on light ink, light on dark. */
private fun paperFor(ink: androidx.compose.ui.graphics.Color) =
    if (ink.red + ink.green + ink.blue > 1.5f) androidx.compose.ui.graphics.Color(0xFF101114) else androidx.compose.ui.graphics.Color.White

/** How near a point has to be taken hold of: a finger covers more than a pointer. */
private val GRAB = if (HAS_POINTER) 22.dp else 34.dp
private const val CURVE_POINTS = 240
private val GRID_HZ = listOf(20.0, 50.0, 100.0, 200.0, 500.0, 1_000.0, 2_000.0, 5_000.0, 10_000.0)

/** Somewhere no filter is yet, so a new point does not hide under another. */
internal fun freeSpot(tuning: ParametricTuning): Double =
    listOf(1_000.0, 100.0, 4_000.0, 300.0, 10_000.0, 50.0, 2_000.0, 500.0, 7_000.0, 160.0)
        .firstOrNull { spot -> tuning.filters.none { kotlin.math.abs(kotlin.math.ln(it.hz / spot)) < 0.2 } } ?: 1_000.0
