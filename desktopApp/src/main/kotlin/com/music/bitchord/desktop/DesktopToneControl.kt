package com.music.bitchord.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.refined.BrioButton
import com.music.bitchord.desktop.refined.BrioDropdown
import com.music.bitchord.desktop.refined.brioChoices
import com.music.bitchord.desktop.refined.brioClick
import com.music.bitchord.playback.ToneControl
import com.music.bitchord.playback.ToneLevels
import com.music.bitchord.playback.TonePreset
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** "+3.0 dB", with a true minus, and a plain 0 for neutral. */
internal fun toneDb(db: Float): String = if (db == 0f) "0 dB" else "%s%.1f dB".format(java.util.Locale.ROOT, if (db > 0) "+" else "\u2212", kotlin.math.abs(db))

internal fun toneText(levels: ToneLevels): String =
    "${DesktopStrings["d_bass", "Bass"]} ${toneDb(levels.bass)}, ${DesktopStrings["d_mid", "Mid"].lowercase()} ${toneDb(levels.mid)}, ${DesktopStrings["d_treble", "Treble"].lowercase()} ${toneDb(levels.treble)}"

/** Three machined knobs on a graphite plate. They set the tone; whether it plays is the switch of whoever shows them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ToneKnobs(modifier: Modifier = Modifier) {
    val levels by DesktopEqualizerSettings.tone.collectAsState()
    val pure by DesktopPureMode.active.collectAsState()
    fun set(now: ToneLevels) { if (now.clean() != levels) DesktopEqualizerSettings.setTone(now) }
    Column(modifier, Arrangement.spacedBy(12.dp)) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(HardwareColors.metalLight, HardwareColors.metal, HardwareColors.metalDark)), Plate)
                .border(1.dp, Brush.verticalGradient(listOf(HardwareColors.edge, Color.Black.copy(alpha = 0.6f))), Plate)
                .padding(horizontal = 12.dp, vertical = 16.dp),
        ) {
            val knob = (maxWidth / 3 - 20.dp).coerceIn(56.dp, 104.dp)
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                Knob(DesktopStrings["d_bass", "Bass"], levels.bass, knob) { set(levels.copy(bass = it)) }
                Knob(DesktopStrings["d_mid", "Mid"], levels.mid, knob) { set(levels.copy(mid = it)) }
                Knob(DesktopStrings["d_treble", "Treble"], levels.treble, knob) { set(levels.copy(treble = it)) }
            }
        }
        FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            val preset = TonePreset.entries.firstOrNull { it.levels == levels }
            BrioDropdown(
                preset?.let(::presetName) ?: DesktopStrings["d_tone_own", "Your own"],
                brioChoices(TonePreset.entries, preset, ::presetName) { set(it.levels) }, alignEnd = false,
            )
            BrioButton(DesktopStrings["d_tone_reset", "Set to neutral"], { set(ToneLevels.NEUTRAL) }, icon = Icons.Rounded.Restore, enabled = !levels.neutral)
        }
        Text(
            if (pure) DesktopStrings["d_tone_pure", "Pure Mode is on, so nothing here is applied."]
            else DesktopStrings["d_tone_about", "Plays instead of the equalizer's other tabs, never on top of them. A boost first turns the whole song down by as much, so nothing distorts."],
            color = DesktopSecondary, style = MaterialTheme.typography.bodySmall,
        )
    }
}

private val Plate = RoundedCornerShape(14.dp)

private fun presetName(preset: TonePreset) = DesktopStrings["d_tone_${preset.name.lowercase()}", preset.label]

@Composable
private fun Knob(name: String, db: Float, size: androidx.compose.ui.unit.Dp, onChange: (Float) -> Unit) {
    val range = ToneControl.RANGE_DB
    Column(Modifier.widthIn(min = size), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        Text(name, color = HardwareColors.label, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
        RotaryKnob(
            (db + range) / (2 * range), { onChange(ToneControl.clean(it * 2 * range - range)) }, name, toneDb(db), plain = true,
            Modifier.size(size), detents = (2 * range / ToneControl.STEP_DB).roundToInt(),
        ) { degrees, focused -> toneFace(degrees, focused) }
        Text(toneDb(db), color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Nudge(Icons.Rounded.Remove, DesktopStrings["d_less", "Less %s"].format(name.lowercase()), db > -range) { onChange(ToneControl.clean(db - ToneControl.STEP_DB)) }
            Nudge(Icons.Rounded.Add, DesktopStrings["d_more_of", "More %s"].format(name.lowercase()), db < range) { onChange(ToneControl.clean(db + ToneControl.STEP_DB)) }
        }
    }
}

/** Half a decibel at a time, for a finger or for an exact value. */
@Composable
private fun Nudge(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) = Icon(
    icon, null, tint = Color.White.copy(alpha = if (enabled) 0.85f else 0.3f),
    modifier = Modifier.semantics { contentDescription = label }.brioClick(RoundedCornerShape(8.dp), enabled = enabled, onClick = onClick).padding(8.dp).size(18.dp),
)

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
