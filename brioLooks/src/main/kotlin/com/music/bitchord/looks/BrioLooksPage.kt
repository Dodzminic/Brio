package com.music.bitchord.looks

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
import androidx.compose.ui.res.stringResource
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

/** The players of Brio's own that a phone or tablet offers beside the app's layouts. */
private val PLAYERS = listOf(DesktopPlayerStyle.CASSETTE, DesktopPlayerStyle.REEL_TO_REEL, DesktopPlayerStyle.TURNTABLE)

/**
 * Everything Brio adds to the player, on one page. Names of styles are names and stay as they are; what explains them is
 * in the listener's language. [onOpen] is given where there is a player to fill, and is called when something fills it.
 * Whoever shows the page scrolls it.
 */
@Composable
fun BrioLooksPage(modifier: Modifier = Modifier, onOpen: (() -> Unit)? = null) {
    val style by DesktopNowPlayingStyle.style.collectAsState()
    val words = DesktopLyricsLooks.looks.collectAsState().value.everywhere
    Column(modifier.padding(vertical = 8.dp), Arrangement.spacedBy(6.dp)) {
        Title(stringResource(R.string.brio_player))
        Choices(listOf(null) + PLAYERS, style.takeIf { it in PLAYERS }, { it?.label ?: stringResource(R.string.brio_standard) }) {
            DesktopNowPlayingStyle.set(it ?: DesktopPlayerStyle.CLASSIC, DesktopNowPlayingStyle.posterEdge.value)
        }
        when (style) {
            DesktopPlayerStyle.CASSETTE -> Choices(CassetteSkin.entries, DesktopAnalogSkins.cassette.collectAsState().value, { it.label }, onPick = DesktopAnalogSkins::setCassette)
            DesktopPlayerStyle.REEL_TO_REEL -> Choices(ReelSkin.entries, DesktopAnalogSkins.reel.collectAsState().value, { it.label }, onPick = DesktopAnalogSkins::setReel)
            DesktopPlayerStyle.TURNTABLE -> Choices(RecordSkin.entries, DesktopAnalogSkins.record.collectAsState().value, { it.label }) { DesktopAnalogSkins.setRecord(it) }
            else -> Unit
        }

        Title(stringResource(R.string.brio_machine))
        val device = machineOnStage()
        val machine = DesktopHardwareMode.machines.collectAsState().value.getValue(device)
        if (onOpen != null) Open(stringResource(R.string.brio_machine_open)) { stage.value = Stage.MACHINE; onOpen() }
        if (style == DesktopPlayerStyle.CASSETTE) Toggle(stringResource(R.string.brio_boombox), DesktopHardwareMode.boombox.collectAsState().value, DesktopHardwareMode::setBoombox)
        Choices(MachineLook.entries, machine.look, { it.label }) { DesktopHardwareMode.setMachine(device, machine.copy(look = it)) }
        if (machine.look == MachineLook.SIGNATURE) Choices(MachineFinish.entries, machine.finish, { it.label }) { DesktopHardwareMode.setMachine(device, machine.copy(finish = it)) }
        Toggle(stringResource(R.string.brio_machine_sounds), machine.sounds) { DesktopHardwareMode.setMachine(device, machine.copy(sounds = it)) }

        Title("Atmosphere")
        if (onOpen != null) Open(stringResource(R.string.brio_atmosphere_open)) { stage.value = Stage.ATMOSPHERE; onOpen() }
        SceneChoices(Atmosphere.scene.collectAsState().value, dark = false)

        Title(stringResource(R.string.brio_lyrics))
        fun set(change: LyricsChoice.() -> LyricsChoice) = DesktopLyricsLooks.set(DesktopLyricsLooks.looks.value.run { with(null, everywhere.change()) })
        Toggle("Lyrical", words.lyrical, about = stringResource(R.string.brio_lyrical_about)) { on -> set { copy(lyrical = on) } }
        if (words.lyrical) {
            Named(stringResource(R.string.brio_words_style)) { Choices(WordsMode.entries, words.look.mode, { it.label }) { v -> set { copy(look = look.copy(mode = v)) } } }
            Named(stringResource(R.string.brio_words_motion)) {
                Choices(WordMotion.entries, words.look.run { listOf(enter, act, leave).firstOrNull { it != WordMotion.NONE } ?: WordMotion.NONE }, { it.label }) { v -> set { copy(look = look.copy(enter = v, act = v, leave = v).sound()) } }
            }
            Named(stringResource(R.string.brio_words_font)) { Choices(BRIO_FACES, BRIO_FACES.firstOrNull { it.id == words.look.face }, { it.label }) { v -> set { copy(look = look.copy(face = v.id)) } } }
            Named(stringResource(R.string.brio_words_size)) { Choices(LyricsSize.entries, words.size, { it.label }) { v -> set { copy(size = v) } } }
            Named(stringResource(R.string.brio_words_height)) { Choices(LyricsHeight.entries, words.height, { it.label }) { v -> set { copy(height = v) } } }
        }
    }
}

/** What an atmosphere can be set to from a phone. shortcut: the PC's thirty sliders are not here; add them when somebody misses them. */
@Composable
internal fun SceneChoices(scene: AtmosphereScene, modifier: Modifier = Modifier, dark: Boolean = true) {
    val chosen by AtmospherePresets.chosen.collectAsState()
    Column(if (dark) modifier.verticalScroll(rememberScrollState()) else modifier) {
        Named(stringResource(R.string.brio_scene), dark) { Choices(FactoryScene.entries, AtmospherePresets.factory(chosen), { it.label }, dark) { AtmospherePresets.choose(it.label) } }
        Named(stringResource(R.string.brio_middle), dark) { Choices(Centerpiece.entries, scene.center, { it.label }, dark) { v -> Atmosphere.change { it.copy(center = v) } } }
        Named(stringResource(R.string.brio_lyrics), dark) { Choices(WordsPlace.entries, scene.words, { it.label }, dark) { v -> Atmosphere.change { it.copy(words = v) } } }
        Named(stringResource(R.string.brio_colors), dark) { Choices(Coloring.entries, scene.coloring, { it.label }, dark) { v -> Atmosphere.change { it.copy(coloring = v) } } }
    }
}

@Composable
private fun Title(text: String) = Text(text, Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp).semantics { heading() }, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

@Composable
private fun Named(name: String, dark: Boolean = false, content: @Composable () -> Unit) = Column {
    Text(name, Modifier.padding(horizontal = 20.dp), color = (if (dark) Color.White else MaterialTheme.colorScheme.onSurface).copy(alpha = 0.62f), style = MaterialTheme.typography.labelLarge)
    content()
}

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

@Composable
private fun Toggle(name: String, on: Boolean, onSet: (Boolean) -> Unit) = Toggle(name, on, null, onSet)

@Composable
private fun Toggle(name: String, on: Boolean, about: String?, onSet: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onSet).padding(horizontal = 20.dp, vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.weight(1f)) {
        Text(name, color = colors.onSurface, style = MaterialTheme.typography.bodyLarge)
        if (about != null) Text(about, color = colors.onSurface.copy(alpha = 0.62f), style = MaterialTheme.typography.bodySmall)
    }
    Switch(on, null, colors = SwitchDefaults.colors(checkedThumbColor = colors.surface, checkedTrackColor = colors.onSurface, uncheckedThumbColor = colors.onSurface.copy(alpha = 0.6f), uncheckedTrackColor = Color.Transparent, uncheckedBorderColor = colors.onSurface.copy(alpha = 0.4f)))
}

@Composable
private fun Open(name: String, onClick: () -> Unit) = Box(Modifier.padding(horizontal = 20.dp, vertical = 4.dp).fillMaxWidth().clip(CircleShape).background(MaterialTheme.colorScheme.onSurface).selectable(false, role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 48.dp), Alignment.Center) {
    Text(name, color = MaterialTheme.colorScheme.surface, style = MaterialTheme.typography.labelLarge)
}

/** Bass, mid and treble, with ready-made settings; "Neutral" among them is the way back. */
@Composable
fun BrioTone(levels: ToneLevels, enabled: Boolean, onChange: (ToneLevels) -> Unit, modifier: Modifier = Modifier) = Column(modifier, Arrangement.spacedBy(10.dp)) {
    val set: (ToneLevels) -> Unit = { if (enabled) onChange(it) }
    TonePlate(levels, listOf(stringResource(R.string.brio_tone_bass), stringResource(R.string.brio_tone_mid), stringResource(R.string.brio_tone_treble)), set) { name, up, can, onClick ->
        val label = stringResource(if (up) R.string.brio_tone_more else R.string.brio_tone_less, name)
        Box(Modifier.size(40.dp, 48.dp).clip(CircleShape).clickable(enabled && can, onClickLabel = label, role = Role.Button, onClick = onClick).semantics { contentDescription = label }, Alignment.Center) {
            Icon(if (up) Icons.Rounded.Add else Icons.Rounded.Remove, null, Modifier.size(20.dp), Color.White.copy(alpha = if (can) 0.85f else 0.3f))
        }
    }
    Choices(TonePreset.entries, TonePreset.entries.firstOrNull { it.levels == levels }, { preset ->
        stringResource(
            when (preset) {
                TonePreset.NEUTRAL -> R.string.brio_tone_neutral
                TonePreset.WARM -> R.string.brio_tone_warm
                TonePreset.BRIGHT -> R.string.brio_tone_bright
                TonePreset.VOICE -> R.string.brio_tone_voice
                TonePreset.QUIET -> R.string.brio_tone_quiet
                TonePreset.LESS_BOOM -> R.string.brio_tone_less_boom
            },
        )
    }) { set(it.levels) }
    Text(stringResource(R.string.brio_tone_about), Modifier.padding(horizontal = 4.dp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f), style = MaterialTheme.typography.bodySmall)
}
