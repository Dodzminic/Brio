package com.music.bitchord.looks

import com.music.bitchord.sharedui.resources.brio_tone_warm
import com.music.bitchord.sharedui.resources.brio_tone_voice
import com.music.bitchord.sharedui.resources.brio_tone_treble
import com.music.bitchord.sharedui.resources.brio_tone_quiet
import com.music.bitchord.sharedui.resources.brio_tone_neutral
import com.music.bitchord.sharedui.resources.brio_tone_more
import com.music.bitchord.sharedui.resources.brio_tone_mid
import com.music.bitchord.sharedui.resources.brio_tone_less_boom
import com.music.bitchord.sharedui.resources.brio_tone_less
import com.music.bitchord.sharedui.resources.brio_tone_bright
import com.music.bitchord.sharedui.resources.brio_tone_bass
import com.music.bitchord.sharedui.resources.brio_tone_about
import com.music.bitchord.sharedui.resources.Res
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.CassetteSkin
import com.music.bitchord.desktop.DesktopAnalogSkins
import com.music.bitchord.desktop.DesktopHardwareMode
import com.music.bitchord.desktop.DesktopLyricsLooks
import com.music.bitchord.desktop.DesktopNowPlayingStyle
import com.music.bitchord.desktop.DesktopPlayerStyle
import com.music.bitchord.desktop.LyricsChoice
import com.music.bitchord.desktop.LyricsHeight
import com.music.bitchord.desktop.LyricsSize
import com.music.bitchord.desktop.MachineFinish
import com.music.bitchord.desktop.MachineLook
import com.music.bitchord.desktop.RecordSkin
import com.music.bitchord.desktop.ReelSkin
import com.music.bitchord.desktop.TonePlate
import com.music.bitchord.desktop.atmosphere.Atmosphere
import com.music.bitchord.desktop.atmosphere.AtmospherePresets
import com.music.bitchord.desktop.atmosphere.AtmosphereScene
import com.music.bitchord.desktop.atmosphere.BRIO_FACES
import com.music.bitchord.desktop.atmosphere.Centerpiece
import com.music.bitchord.desktop.atmosphere.Coloring
import com.music.bitchord.desktop.atmosphere.FactoryScene
import com.music.bitchord.desktop.atmosphere.WordMotion
import com.music.bitchord.desktop.atmosphere.WordsMode
import com.music.bitchord.desktop.atmosphere.WordsPlace
import com.music.bitchord.playback.ToneLevels
import com.music.bitchord.playback.TonePreset

@Composable
private fun <T> Choices(all: List<T>, chosen: T?, label: @Composable (T) -> String, dark: Boolean = false, onPick: (T) -> Unit) = Row(
    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(6.dp),
) {
    val ink = if (dark) Color.White else MaterialTheme.colorScheme.onSurface
    val paper = if (dark) Color.Black else MaterialTheme.colorScheme.surface
    all.forEach { one ->
        val on = one == chosen
        // Forty-eight tall to the finger, thirty-six to the eye.
        Box(Modifier.selectable(on, role = Role.RadioButton) { onPick(one) }.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp), Alignment.Center) {
            Text(
                label(one), Modifier.clip(CircleShape).background(if (on) ink else Color.Transparent).border(1.dp, ink.copy(alpha = if (on) 0f else 0.24f), CircleShape).padding(horizontal = 14.dp, vertical = 8.dp),
                color = if (on) paper else ink, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

/** Bass, mid and treble, with ready-made settings; "Neutral" among them is the way back. */
@Composable
fun BrioTone(levels: ToneLevels, enabled: Boolean, onChange: (ToneLevels) -> Unit, modifier: Modifier = Modifier) = Column(modifier, Arrangement.spacedBy(10.dp)) {
    val set: (ToneLevels) -> Unit = { if (enabled) onChange(it) }
    TonePlate(levels, listOf(stringResource(Res.string.brio_tone_bass), stringResource(Res.string.brio_tone_mid), stringResource(Res.string.brio_tone_treble)), set) { name, up, can, onClick ->
        val label = stringResource(if (up) Res.string.brio_tone_more else Res.string.brio_tone_less, name)
        Box(Modifier.size(40.dp, 48.dp).clip(CircleShape).clickable(enabled && can, onClickLabel = label, role = Role.Button, onClick = onClick).semantics { contentDescription = label }, Alignment.Center) {
            Icon(if (up) Icons.Rounded.Add else Icons.Rounded.Remove, null, Modifier.size(20.dp), Color.White.copy(alpha = if (can) 0.85f else 0.3f))
        }
    }
    Choices(TonePreset.entries, TonePreset.entries.firstOrNull { it.levels == levels }, { preset ->
        stringResource(
            when (preset) {
                TonePreset.NEUTRAL -> Res.string.brio_tone_neutral
                TonePreset.WARM -> Res.string.brio_tone_warm
                TonePreset.BRIGHT -> Res.string.brio_tone_bright
                TonePreset.VOICE -> Res.string.brio_tone_voice
                TonePreset.QUIET -> Res.string.brio_tone_quiet
                TonePreset.LESS_BOOM -> Res.string.brio_tone_less_boom
            },
        )
    }) { set(it.levels) }
    Text(stringResource(Res.string.brio_tone_about), Modifier.padding(horizontal = 4.dp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f), style = MaterialTheme.typography.bodySmall)
}
