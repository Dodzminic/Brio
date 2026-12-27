package com.music.bitchord.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import com.music.bitchord.playback.ToneControl
import com.music.bitchord.playback.ToneLevels
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** "+3.0 dB", with a true minus, and a plain 0 for neutral. */
internal fun toneDb(db: Float): String = if (db == 0f) "0 dB" else "%s%.1f dB".format(java.util.Locale.ROOT, if (db > 0) "+" else "\u2212", kotlin.math.abs(db))

/**
 * Three machined knobs on a graphite plate. [names] are bass, mid and treble; [nudge] draws the two small
 * buttons under a knob, up or down half a decibel, the way the platform draws its buttons.
 */
@Composable
internal fun TonePlate(
    levels: ToneLevels,
    names: List<String>,
    onChange: (ToneLevels) -> Unit,
    nudge: @Composable (name: String, up: Boolean, enabled: Boolean, onClick: () -> Unit) -> Unit,
) {
    fun set(now: ToneLevels) { if (now.clean() != levels) onChange(now) }
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(HardwareColors.metalLight, HardwareColors.metal, HardwareColors.metalDark)), Plate)
            .border(1.dp, Brush.verticalGradient(listOf(HardwareColors.edge, Color.Black.copy(alpha = 0.6f))), Plate)
            .padding(horizontal = 12.dp, vertical = 16.dp),
    ) {
        // Three equal shares at most: on a narrow phone the last knob would otherwise get only what is left.
        val share = maxWidth / 3
        val knob = (maxWidth / 3 - 20.dp).coerceIn(56.dp, 104.dp)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
            Knob(names[0], levels.bass, knob, share, nudge) { set(levels.copy(bass = it)) }
            Knob(names[1], levels.mid, knob, share, nudge) { set(levels.copy(mid = it)) }
            Knob(names[2], levels.treble, knob, share, nudge) { set(levels.copy(treble = it)) }
        }
    }
}

private val Plate = RoundedCornerShape(14.dp)

@Composable
private fun Knob(name: String, db: Float, size: Dp, share: Dp, nudge: @Composable (String, Boolean, Boolean, () -> Unit) -> Unit, onChange: (Float) -> Unit) {
    val range = ToneControl.RANGE_DB
    Column(Modifier.widthIn(min = size, max = share), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        Text(name, color = HardwareColors.label, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
        RotaryKnob(
            (db + range) / (2 * range), { onChange(ToneControl.clean(it * 2 * range - range)) }, name, toneDb(db), plain = true,
            Modifier.size(size), detents = (2 * range / ToneControl.STEP_DB).roundToInt(),
        ) { degrees, focused -> toneFace(degrees, focused) }
        Text(toneDb(db), color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
        Row(horizontalArrangement = Arrangement.spacedBy(if (share < 84.dp) 0.dp else 4.dp)) {
            nudge(name, false, db > -range) { onChange(ToneControl.clean(db - ToneControl.STEP_DB)) }
            nudge(name, true, db < range) { onChange(ToneControl.clean(db + ToneControl.STEP_DB)) }
        }
    }
}

/** The scale counts from the middle, as tone does: lit from 0 to where the pointer stands. */
private fun DrawScope.toneFace(degrees: Float, focused: Boolean) {
    val r = size.minDimension / 2
    val c = center
    fun at(turn: Float) = Math.toRadians(turn - 90.0).let { Offset(cos(it).toFloat(), sin(it).toFloat()) }
    for (i in -12..12) {
        val turn = i / 12f * KnobTravel.SWEEP_DEGREES / 2
        val on = i == 0 || turn in minOf(0f, degrees) - 0.5f..maxOf(0f, degrees) + 0.5f
        val long = i % 6 == 0
        drawLine(if (on) Color.White else HardwareColors.label.copy(alpha = 0.35f), c + at(turn) * (r * if (long) 0.86f else 0.9f), c + at(turn) * (r * 0.98f), r * if (long) 0.035f else 0.02f, StrokeCap.Round)
    }
    val body = r * 0.76f
    drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent), c + Offset(0f, r * 0.07f), body * 1.18f), body * 1.18f, c + Offset(0f, r * 0.07f))
    // The turned edge, then the cap: light falls across brushed metal in two bright wedges.
    drawCircle(Brush.verticalGradient(listOf(Color(0xFF8E8D92), Color(0xFF28272B)), c.y - body, c.y + body), body, c)
    val cap = body * 0.9f
    drawCircle(Brush.sweepGradient(listOf(Color(0xFF77767B), Color(0xFFD4D3D7), Color(0xFF7B7A7F), Color(0xFF525156), Color(0xFF77767B), Color(0xFFC6C5CA), Color(0xFF77767B), Color(0xFF55545A), Color(0xFF77767B)), c), cap, c)
    for (ring in 1..5) drawCircle(Color.Black.copy(alpha = 0.06f), cap * ring / 5.5f, c, style = Stroke(r * 0.008f))
    drawCircle(Color.White.copy(alpha = 0.25f), cap, c, style = Stroke(r * 0.012f))
    rotate(degrees, c) {
        drawLine(Color.Black.copy(alpha = 0.45f), Offset(c.x, c.y - cap * 0.9f), Offset(c.x, c.y - cap * 0.42f), r * 0.085f, StrokeCap.Round)
        drawLine(Color.White, Offset(c.x, c.y - cap * 0.88f), Offset(c.x, c.y - cap * 0.44f), r * 0.045f, StrokeCap.Round)
    }
    if (focused) drawCircle(Color.White, body * 1.06f, c, style = Stroke(r * 0.03f))
}
