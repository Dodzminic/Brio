package com.music.bitchord.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.refined.BrioButton
import com.music.bitchord.desktop.refined.BrioDropdown
import com.music.bitchord.desktop.refined.brioChoices
import com.music.bitchord.desktop.refined.brioClick
import com.music.bitchord.playback.ToneLevels
import com.music.bitchord.playback.TonePreset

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
        TonePlate(
            levels, listOf(DesktopStrings["d_bass", "Bass"], DesktopStrings["d_mid", "Mid"], DesktopStrings["d_treble", "Treble"]),
            DesktopEqualizerSettings::setTone,
        ) { name, up, enabled, onClick ->
            Nudge(if (up) Icons.Rounded.Add else Icons.Rounded.Remove, (if (up) DesktopStrings["d_more_of", "More %s"] else DesktopStrings["d_less", "Less %s"]).format(name.lowercase()), enabled, onClick)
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

private fun presetName(preset: TonePreset) = DesktopStrings["d_tone_${preset.name.lowercase()}", preset.label]

/** Half a decibel at a time, for a finger or for an exact value. */
@Composable
private fun Nudge(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) = Icon(
    icon, null, tint = Color.White.copy(alpha = if (enabled) 0.85f else 0.3f),
    modifier = Modifier.semantics { contentDescription = label }.brioClick(RoundedCornerShape(8.dp), enabled = enabled, onClick = onClick).padding(8.dp).size(18.dp),
)
