package com.music.bitchord.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import com.music.bitchord.ui.components.LocalMotionPace
import com.music.bitchord.ui.components.pacedFrame
import com.music.bitchord.ui.rememberIsForeground
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** One meter's moving parts: the needle and the peak light. */
@Stable
internal class VuChannel {
    var needle by mutableFloatStateOf(0f)
    var light by mutableFloatStateOf(0f)
    var state = NeedleState(0f, 0f)
}

@Stable
internal class VuNeedles {
    val left = VuChannel()
    val right = VuChannel()
}

/**
 * Needles that follow the real left and right levels while [playing], and swing back to rest when
 * paused or hidden. The frame loop stops once both are still; Performance mode updates at 20 Hz.
 */
@Composable
internal fun rememberVuNeedles(playing: Boolean, plain: Boolean): VuNeedles {
    val needles = remember { VuNeedles() }
    val visible = rememberIsForeground()
    val listening = playing && visible
    DisposableEffect(listening) {
        if (listening) DesktopVuMeter.acquire()
        onDispose { if (listening) DesktopVuMeter.release() }
    }
    val pace = LocalMotionPace.current.machineNanos
    LaunchedEffect(listening, plain, pace) {
        var last = 0L
        fun step(now: Long): Boolean {
            val dt = if (last == 0L) 1.0 / 60 else (now - last) / 1e9
            last = now
            val reading = if (listening) DesktopVuMeter.read(System.nanoTime()) else VuReading(0f, 0f, false, false)
            needles.left.advance(reading.left, reading.leftPeak, dt)
            needles.right.advance(reading.right, reading.rightPeak, dt)
            return listening || !needles.left.atRest() || !needles.right.atRest()
        }
        do {
            val moving = if (plain) {
                delay(50)
                step(System.nanoTime())
            } else {
                pacedFrame(pace, ::step)
            }
        } while (moving)
    }
    return needles
}

private fun VuChannel.advance(target: Float, peak: Boolean, dt: Double) {
    state = VuBallistics.swing(state, target, dt)
    needle = state.position
    light = VuBallistics.fadeLight(light, peak, dt)
}

private fun VuChannel.atRest(): Boolean {
    val still = state.position < 0.002f && kotlin.math.abs(state.velocity) < 0.01f && light < 0.01f
    if (still) {
        state = NeedleState(0f, 0f)
        needle = 0f
        light = 0f
    }
    return still
}

private val scaleMarks = listOf(-20.0, -15.0, -10.0, -7.0, -5.0, -3.0, -2.0, -1.0, 0.0, 1.0, 2.0, 3.0)
private val scaleLabels = mapOf(
    -20.0 to "20", -10.0 to "10", -7.0 to "7", -5.0 to "5", -3.0 to "3", -1.0 to "1",
    0.0 to "0", 1.0 to "1", 2.0 to "2", 3.0 to "3",
)
private const val SWEEP_DEGREES = 88f
private val ink = Color(0xFF2B1D10)
private val red = Color(0xFFB3261E)

/** An amber-lit moving-coil meter: chrome bezel, printed scale, needle, peak light and glass. */
@Composable
internal fun VuMeterDial(channel: VuChannel, plain: Boolean, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val bezel = h * 0.075f
        val corner = CornerRadius(h * 0.07f)
        // Chrome bezel with a dark inner step.
        drawRoundRect(Color(0xFF060607), Offset.Zero, size, corner)
        drawRoundRect(
            Brush.verticalGradient(listOf(Color(0xFF9D9CA0), Color(0xFF3A393D), Color(0xFF6F6E73), Color(0xFF242326))),
            Offset(h * 0.012f, h * 0.012f), Size(w - h * 0.024f, h - h * 0.024f), corner, style = Stroke(h * 0.022f),
        )
        val face = Offset(bezel, bezel)
        val faceSize = Size(w - bezel * 2, h - bezel * 2)
        val faceCorner = CornerRadius(h * 0.04f)
        // The lamp sits low behind the scale: brightest above the pivot, falling off to the corners.
        drawRoundRect(Color(0xFFC98632), face, faceSize, faceCorner)
        drawRoundRect(
            Brush.radialGradient(
                listOf(Color(0xFFFFF4D2), Color(0xFFFBDC97), Color(0xFFF0B75C), Color(0xFFC98632)),
                Offset(w / 2, h * 0.70f), faceSize.width * 0.62f,
            ),
            face, faceSize, faceCorner,
        )
        clipRect(face.x, face.y, face.x + faceSize.width, face.y + faceSize.height) {
            val pivot = Offset(w / 2, h * 1.0f)
            val radius = h * 0.56f
            fun angleFor(t: Float) = ((-90f - SWEEP_DEGREES / 2 + SWEEP_DEGREES * t) * PI / 180).toFloat()
            fun pointAt(t: Float, r: Float): Offset {
                val a = angleFor(t)
                return pivot + Offset(cos(a) * r, sin(a) * r)
            }
            val zero = VuBallistics.travel(0.0)
            // The printed arc, thick and red above 0 VU.
            var t = 0f
            while (t < 1f) {
                val next = (t + 0.01f).coerceAtMost(1f)
                val hot = t >= zero
                drawLine(if (hot) red else ink, pointAt(t, radius), pointAt(next, radius),
                    if (hot) h * 0.03f else h * 0.011f)
                t = next
            }
            for (vu in scaleMarks) {
                val p = VuBallistics.travel(vu)
                val major = scaleLabels.containsKey(vu)
                drawLine(if (vu > 0) red else ink, pointAt(p, radius),
                    pointAt(p, radius + h * (if (major) 0.085f else 0.05f)), h * (if (major) 0.014f else 0.010f))
                scaleLabels[vu]?.let { label(measurer, it, if (vu > 0) red else ink, pointAt(p, radius + h * 0.14f), h * 0.10f) }
            }
            label(measurer, "−", ink, pointAt(-0.04f, radius + h * 0.02f), h * 0.12f)
            label(measurer, "+", red, pointAt(1.05f, radius + h * 0.02f), h * 0.12f)
            label(measurer, "VU", ink, Offset(w / 2, h * 0.64f), h * 0.15f, bold = true)
            // Needle, its shadow on the face, and the counterweighted pivot.
            val travel = channel.needle
            val tip = pointAt(travel, radius + h * 0.09f)
            val tail = pointAt(travel, h * 0.20f)
            if (!plain) drawLine(Color.Black.copy(alpha = 0.16f), tail + Offset(h * 0.035f, h * 0.02f),
                tip + Offset(h * 0.035f, h * 0.025f), h * 0.02f, StrokeCap.Round)
            drawLine(Color(0xFF141210), tail, tip, h * 0.013f, StrokeCap.Round)
            drawLine(red, pointAt(travel, radius + h * 0.02f), tip, h * 0.011f, StrokeCap.Round)
        }
        // Pivot housing across the foot of the face.
        drawRoundRect(
            Brush.verticalGradient(listOf(Color(0xFF2C2B2E), Color(0xFF0E0E10)), h * 0.80f, h - bezel),
            Offset(w * 0.30f, h * 0.80f), Size(w * 0.40f, h * 0.2f - bezel), CornerRadius(h * 0.05f, h * 0.05f),
        )
        peakLight(channel.light, Offset(face.x + faceSize.width - h * 0.10f, face.y + faceSize.height - h * 0.10f), h * 0.035f, plain)
        // An inner shadow where the face meets the bezel, then a curved glass reflection.
        drawRoundRect(Color.Black.copy(alpha = 0.35f), face, faceSize, faceCorner, style = Stroke(h * 0.02f))
        if (!plain) {
            drawRoundRect(
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.04f), Color.Transparent),
                    face.y, face.y + faceSize.height * 0.42f),
                face, Size(faceSize.width, faceSize.height * 0.42f), faceCorner,
            )
            drawArc(Color.White.copy(alpha = 0.10f), 195f, 60f, false, Offset(face.x + w * 0.05f, face.y + h * 0.04f),
                Size(faceSize.width * 0.9f, faceSize.height * 1.4f), style = Stroke(h * 0.02f, cap = StrokeCap.Round))
        }
    }
}

private fun DrawScope.label(measurer: TextMeasurer, text: String, color: Color, centre: Offset, px: Float, bold: Boolean = false) {
    val layout = measurer.measure(text, TextStyle(color = color, fontSize = px.toSp(),
        fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold))
    drawText(layout, topLeft = centre - Offset(layout.size.width / 2f, layout.size.height / 2f))
}

/** A small red lamp that flashes on a real peak and fades. */
internal fun DrawScope.peakLight(level: Float, centre: Offset, r: Float, plain: Boolean) {
    drawCircle(Color(0xFF1A0606), r * 1.35f, centre)
    drawCircle(Color(0xFF4A1210), r, centre)
    if (level > 0.01f) {
        if (!plain) drawCircle(Brush.radialGradient(listOf(Color(0xFFFF5A3C).copy(alpha = 0.55f * level), Color.Transparent), centre, r * 4f), r * 4f, centre)
        drawCircle(Color(0xFFFF3B24).copy(alpha = level), r, centre)
        drawCircle(Color(0xFFFFD2C4).copy(alpha = level * 0.8f), r * 0.4f, centre - Offset(r * 0.2f, r * 0.2f))
    }
}
