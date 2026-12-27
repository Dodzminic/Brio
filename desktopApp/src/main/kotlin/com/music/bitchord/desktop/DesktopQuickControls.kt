package com.music.bitchord.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.DesktopEqualizerSettings.Shaper
import com.music.bitchord.desktop.atmosphere.Atmosphere
import com.music.bitchord.desktop.atmosphere.AtmospherePlace
import com.music.bitchord.desktop.atmosphere.AtmospherePresets
import com.music.bitchord.desktop.atmosphere.FactoryScene
import com.music.bitchord.desktop.atmosphere.LightChips
import com.music.bitchord.desktop.refined.BrioButton
import com.music.bitchord.desktop.refined.BrioDropdown
import com.music.bitchord.desktop.refined.BrioIconButton
import com.music.bitchord.desktop.refined.BrioTabs
import com.music.bitchord.desktop.refined.LocalBrioTokens
import com.music.bitchord.desktop.refined.PlayerDress
import com.music.bitchord.desktop.refined.StudioCaption
import com.music.bitchord.desktop.refined.StudioNote
import com.music.bitchord.desktop.refined.StudioSwitch
import com.music.bitchord.desktop.refined.brioChoices
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.components.brioVerticalScroll
import kotlinx.coroutines.flow.MutableStateFlow

/** The panel beside the player: its look, its sound, its lyrics and Atmosphere, all of them the settings Brio has elsewhere. */
internal object DesktopQuickControls {
    val open = MutableStateFlow(false)

    /** True when there was a panel to close. */
    fun close(): Boolean = open.value.also { open.value = false }
}

@Composable
internal fun QuickControls(artwork: String?, onOutput: () -> Unit, onPipeline: () -> Unit, modifier: Modifier = Modifier) {
    val open by DesktopQuickControls.open.collectAsState()
    val still = LocalReduceMotion.current
    // It belongs to the player: with the player put away, it is not waiting behind it.
    DisposableEffect(Unit) { onDispose { DesktopQuickControls.close() } }
    AnimatedVisibility(
        open, modifier,
        enter = if (still) fadeIn(tween(0)) else slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(200)),
        exit = if (still) fadeOut(tween(0)) else slideOutHorizontally(tween(220)) { it } + fadeOut(tween(200)),
    ) { PlayerDress { QuickPanel(artwork, onOutput, onPipeline) } }
}

@Composable
internal fun QuickPanel(artwork: String?, onOutput: () -> Unit, onPipeline: () -> Unit, first: Int = 0) {
    val tokens = LocalBrioTokens.current
    val focus = remember { FocusRequester() }
    var tab by rememberSaveable { mutableStateOf(first) }
    var scope by rememberSaveable { mutableStateOf(LyricsScope.ALL) }
    val name = DesktopStrings["d_quick_controls", "Quick controls"]
    val tabs = listOf(
        DesktopStrings["d_quick_player", "Player"], DesktopStrings["d_quick_sound", "Sound"], DesktopStrings["d_quick_lyrics", "Lyrics"], "Atmosphere",
    )
    // Tab goes on from here rather than from the button behind the menu that opened it.
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(
        Modifier
            .padding(top = 44.dp, bottom = 16.dp, start = 16.dp, end = 16.dp)
            .widthIn(max = 432.dp)
            .fillMaxWidth()
            .fillMaxHeight()
            .semantics { paneTitle = name }
            .clip(tokens.shapeLarge)
            // Clicks stay on it instead of reaching the player underneath.
            .clickable(remember { MutableInteractionSource() }, null) {}
            .background(tokens.ground.copy(alpha = 0.96f))
            .border(1.dp, tokens.edge, tokens.shapeLarge)
            .focusRequester(focus).focusable().focusGroup()
            .padding(start = 20.dp, end = 8.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f), color = tokens.text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            BrioIconButton(Icons.Rounded.Close, DesktopStrings["d_quick_close", "Close quick controls"], { DesktopQuickControls.close() })
        }
        BrioTabs(tabs, tab, { tab = it }, Modifier.padding(end = 12.dp, bottom = 12.dp))
        key(tab) {
            Column(Modifier.fillMaxWidth().weight(1f).brioVerticalScroll().padding(end = 12.dp)) {
                when (tab) {
                    0 -> LivePlayerSettings(artwork)
                    1 -> Sound(onOutput, onPipeline)
                    2 -> LiveLyricsSettings(scope) { scope = it }
                    else -> Scene()
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Sound(onOutput: () -> Unit, onPipeline: () -> Unit) {
    val enabled by DesktopEqualizerSettings.enabled.collectAsState()
    val mode by DesktopEqualizerSettings.mode.collectAsState()
    val pure by DesktopPureMode.active.collectAsState()
    val now = DesktopEqualizerSettings.shaper(enabled, mode)
    StudioCaption(DesktopStrings["d_quick_shaping", "Sound shaping"])
    Choice(Shaper.entries, now, {
        when (it) {
            Shaper.OFF -> DesktopStrings["off", "Off"]
            Shaper.TONE -> DesktopStrings["d_tone_control", "Tone control"]
            Shaper.EQUALIZER -> DesktopStrings["equalizer", "Equalizer"]
        }
    }, onChoose = DesktopEqualizerSettings::use)
    if (pure && now != Shaper.OFF) StudioNote(DesktopStrings["d_tone_pure", "Pure Mode is on, so nothing here is applied."])
    Spacer(Modifier.height(12.dp))
    when (now) {
        Shaper.OFF -> StudioNote(DesktopStrings["d_quick_off", "Nothing here changes the sound."])
        Shaper.TONE -> ToneKnobs(Modifier.fillMaxWidth())
        Shaper.EQUALIZER -> StudioNote("${DesktopStrings["equalizer", "Equalizer"]}: ${DesktopEqualizerState()}")
    }
    Spacer(Modifier.height(10.dp))
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        DesktopPlayerHost.openEqualizer?.let { BrioButton(DesktopStrings["d_quick_equalizer", "Open the equalizer"], it) }
    }
    Spacer(Modifier.height(18.dp))
    val device by DesktopAudioDevices.selected.collectAsState()
    StudioCaption(DesktopStrings["pipeline_output_device", "Output device"])
    Text(remember(device) { DesktopAudioDevices.label() }, Modifier.padding(bottom = 10.dp), color = LocalBrioTokens.current.text, style = MaterialTheme.typography.bodyMedium)
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        BrioButton(DesktopStrings["audio_output", "Audio output"], onOutput)
        BrioButton(DesktopStrings["d_fidelity_and_pipeline", "Fidelity & audio pipeline"], onPipeline)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Scene() {
    val scene by Atmosphere.scene.collectAsState()
    val chosen by AtmospherePresets.chosen.collectAsState()
    val own by AtmospherePresets.own.collectAsState()
    val names = remember(own) { FactoryScene.entries.map { it.label } + own.map { it.name } }
    fun open(place: AtmospherePlace) { DesktopQuickControls.close(); Atmosphere.place.value = place }
    StudioCaption("Scene")
    BrioDropdown(chosen.ifBlank { "Your own" }, brioChoices(names, chosen, { it }, AtmospherePresets::choose), alignEnd = false)
    Spacer(Modifier.height(14.dp))
    StudioCaption("Lights")
    LightChips(scene, Atmosphere::change)
    StudioSwitch("Midnight mode", "Dimmer and slower, for a dark room", scene.midnight) { on -> Atmosphere.change { it.copy(midnight = on) } }
    Spacer(Modifier.height(12.dp))
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        BrioButton("Open Atmosphere", { open(AtmospherePlace.HERE) }, primary = true)
        BrioButton("In its own window", { open(AtmospherePlace.WINDOW) })
    }
    StudioNote("Everything else about a scene is beside it once it is open.")
}
