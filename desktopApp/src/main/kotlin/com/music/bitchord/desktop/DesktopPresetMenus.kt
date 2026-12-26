package com.music.bitchord.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.refined.BrioMenu
import com.music.bitchord.desktop.refined.BrioMenuEntry
import com.music.bitchord.desktop.refined.BrioTooltip
import com.music.bitchord.desktop.refined.DesktopAlert
import com.music.bitchord.desktop.refined.DialogAction

internal const val PRESET_ABOUT = "A preset changes only the equalizer"
internal const val PROFILE_ABOUT = "A profile keeps the equalizer, effects, leveling and output together"

/** Something of the listener's own about to go, asked about first. */
internal class Removal(val name: String, val act: () -> Unit)

@Composable
internal fun RemovalQuestion(removal: Removal, onDismiss: () -> Unit) = DesktopAlert(
    onDismissRequest = onDismiss,
    title = { Text("Delete ${removal.name}?") },
    text = { Text("This cannot be undone. The sound stays as it is now.") },
    confirmButton = { DialogAction(DesktopStrings["delete", "Delete"], { removal.act(); onDismiss() }, primary = true) },
    dismissButton = { DialogAction(DesktopStrings["d_cancel", "Cancel"], onDismiss) },
)

/** The listener's own presets, from the ten bands, the filters and, where [manual] can be shown, the Manual tab. */
@Composable
internal fun ownPresets(manual: Boolean): List<OwnPreset> {
    val eq = DesktopEqualizerSettings
    val saved by eq.savedTunings.collectAsState()
    val curves by eq.saved.collectAsState()
    val mode by eq.mode.collectAsState()
    val bands by eq.bands.collectAsState()
    val graphic by eq.graphic.collectAsState()
    val tuning by eq.tuning.collectAsState()
    val live = when (mode) { DesktopEqualizerMode.GRAPHIC -> graphic; DesktopEqualizerMode.PARAMETRIC -> tuning; else -> null }
    val on = live?.let { presetOf(it, saved) }
    return saved.map { kept ->
        OwnPreset(kept.name, if (GraphicEq.owns(kept)) "Graphic" else "Parametric", kept === on, { choosePreset(kept) }, { eq.deleteTuning(kept) }) { eq.duplicateTuning(kept) }
    } + if (!manual) emptyList() else curves.map { kept ->
        OwnPreset(kept.name, "Manual", mode == DesktopEqualizerMode.MANUAL && kept.bands == bands, { eq.applyPreset(kept); eq.setMode(DesktopEqualizerMode.MANUAL) }, { eq.deletePreset(kept.name) }, null)
    }
}

internal fun choosePreset(preset: ParametricTuning) {
    DesktopEqualizerSettings.recall(preset)
    DesktopConsole.chosen.value = null
}

/** The tuning in charge and the preset it is, for a menu's ticks; null in the two modes without filters. */
@Composable
internal fun livePreset(): Pair<ParametricTuning, ParametricTuning?>? {
    val mode by DesktopEqualizerSettings.mode.collectAsState()
    val graphic by DesktopEqualizerSettings.graphic.collectAsState()
    val tuning by DesktopEqualizerSettings.tuning.collectAsState()
    val saved by DesktopEqualizerSettings.savedTunings.collectAsState()
    val live = when (mode) { DesktopEqualizerMode.GRAPHIC -> graphic; DesktopEqualizerMode.PARAMETRIC -> tuning; else -> return null }
    return live to presetOf(live, saved)
}

/** Modern's preset and profile menus; the console's keys open the same choices. */
@Composable
internal fun PresetAndProfileRow(modifier: Modifier, presets: Boolean) = Row(modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    if (presets) PresetMenuButton(Modifier.weight(1f, fill = false))
    ProfileMenuButton(Modifier.weight(1f, fill = false))
}

@Composable
private fun PresetMenuButton(modifier: Modifier) {
    val enabled by DesktopEqualizerSettings.enabled.collectAsState()
    val saved by DesktopEqualizerSettings.savedTunings.collectAsState()
    val now = livePreset()
    val own = ownPresets(manual = true)
    var naming by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Removal?>(null) }
    val title = now?.let { presetTitle(it.first, saved) } ?: own.firstOrNull { it.on }?.name ?: "None"
    MenuButton("Preset", title, PRESET_ABOUT, enabled, modifier) {
        add(BrioMenuEntry.Item("Factory Presets", submenu = FactoryPreset.entries.map { preset ->
            BrioMenuEntry.Item(preset.label, selected = preset.tuning === now?.second, about = preset.about) { choosePreset(preset.tuning) }
        }))
        add(BrioMenuEntry.Item("My Presets", value = own.size.toString(), enabled = own.isNotEmpty(), submenu = own.map { preset ->
            BrioMenuEntry.Item(preset.name, value = preset.kind, selected = preset.on, onClick = preset.use)
        }))
        add(BrioMenuEntry.Divider)
        now?.second?.let { kept -> add(BrioMenuEntry.Item("Duplicate ${kept.name}", about = "A copy of your own to change") { DesktopEqualizerSettings.duplicateTuning(kept) }) }
        if (now != null) add(BrioMenuEntry.Item("Save as…") { naming = true })
        if (own.isNotEmpty()) add(BrioMenuEntry.Item("Delete a preset", destructive = true, submenu = own.map { preset ->
            BrioMenuEntry.Item(preset.name, value = preset.kind, destructive = true) { removing = Removal(preset.name, preset.delete) }
        }))
        add(BrioMenuEntry.Header(PRESET_ABOUT))
    }
    if (naming && now != null) NameDialog("Save preset", ownPresetName(now.first.name, saved.map { it.name }), { naming = false }) { DesktopEqualizerSettings.saveTuning(it) }
    removing?.let { RemovalQuestion(it) { removing = null } }
}

@Composable
private fun ProfileMenuButton(modifier: Modifier) {
    val profiles by DesktopListeningProfiles.all.collectAsState()
    val now = soundNow()
    var naming by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Removal?>(null) }
    MenuButton("Profile", profiles.firstOrNull { it.sound.matches(now) }?.name ?: "None", PROFILE_ABOUT, true, modifier) {
        add(BrioMenuEntry.Item("My Profiles", value = profiles.size.toString(), enabled = profiles.isNotEmpty(), submenu = profiles.map { profile ->
            BrioMenuEntry.Item(profile.name, value = profile.deviceName.orEmpty(), selected = profile.sound.matches(now), about = profile.sound.summary()) { DesktopListeningProfiles.apply(profile) }
        }))
        templates(profiles)
        add(BrioMenuEntry.Divider)
        add(BrioMenuEntry.Item("Save the current settings…") { naming = true })
        if (profiles.isNotEmpty()) add(BrioMenuEntry.Item("Delete a profile", destructive = true, submenu = profiles.map { profile ->
            BrioMenuEntry.Item(profile.name, destructive = true) { removing = Removal(profile.name) { DesktopListeningProfiles.remove(profile) } }
        }))
        add(BrioMenuEntry.Header(PROFILE_ABOUT))
    }
    if (naming) NameDialog("New profile", "", { naming = false }) { DesktopListeningProfiles.create(it) }
    removing?.let { RemovalQuestion(it) { removing = null } }
}

private fun MutableList<BrioMenuEntry>.templates(profiles: List<ListeningProfile>) {
    val left = DesktopListeningProfiles.templatesLeft(profiles)
    if (left.isNotEmpty()) add(BrioMenuEntry.Item("Start from a template", submenu = left.map { template ->
        BrioMenuEntry.Item(template.label, about = template.about) { DesktopListeningProfiles.start(template) }
    }))
}

@Composable
private fun MenuButton(what: String, value: String, about: String, enabled: Boolean, modifier: Modifier, entries: MutableList<BrioMenuEntry>.() -> Unit) =
    MenuButton(what, value, about, enabled, modifier) { open, onClose -> BrioMenu(open, onClose, buildList(entries), minWidth = 250.dp) }

/** The Analog face's way to its faders' motion, which has the console's own menu. */
@Composable
internal fun MotionMenuButton() {
    val motion by DesktopConsole.motion.collectAsState()
    MenuButton("Fader motion", motion.label, "How the faders move. Only the picture, never the sound", true, Modifier) { open, onClose -> ConsoleMenu("motion", open, onClose, {}, {}, {}) }
}

@Composable
@JvmName("MenuButtonWithMenu")
private fun MenuButton(what: String, value: String, about: String, enabled: Boolean, modifier: Modifier, menu: @Composable (Boolean, () -> Unit) -> Unit) = Box(modifier) {
    var open by remember { mutableStateOf(false) }
    BrioTooltip(about) {
        Row(
            Modifier.clip(RoundedCornerShape(10.dp)).background(PanelInk.copy(alpha = 0.08f)).clickable(enabled = enabled) { open = true }.padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val ink = PanelInk.copy(alpha = if (enabled) 1f else 0.38f)
            Text(what, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
            Text(value, Modifier.weight(1f, fill = false).padding(start = 8.dp).widthIn(max = 190.dp), ink, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Rounded.ExpandMore, null, Modifier.padding(start = 4.dp).size(18.dp), DesktopSecondary)
        }
    }
    menu(open) { open = false }
}

/** Every preset of the listener's own in one place, to use, copy or delete. */
@Composable
internal fun EqualizerPresetSettings() {
    val own = ownPresets(manual = true)
    val pure by DesktopPureMode.active.collectAsState()
    var open by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<Removal?>(null) }
    own.forEach { preset ->
        val id = "${preset.kind} ${preset.name}"
        SettingsNavigationRow(preset.name, listOfNotNull("Chosen".takeIf { preset.on }, "${preset.kind} equalizer").joinToString(" · ")) { open = if (open == id) null else id }
        if (open == id) FlowRow(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            DialogAction("Use", preset.use, !preset.on && !pure, primary = true)
            preset.duplicate?.let { DialogAction("Duplicate", it) }
            DialogAction("Delete", { removing = Removal(preset.name, preset.delete) })
        }
    }
    AudioSetting(
        if (own.isEmpty()) "No presets of your own yet" else "About presets",
        "$PRESET_ABOUT. Save or duplicate one from the Preset menu on the equalizer. Factory presets are always there and cannot be deleted.",
    ) {}
    removing?.let { RemovalQuestion(it) { removing = null } }
}

/** "Start from a template", for the settings page. */
@Composable
internal fun TemplateButton() {
    val profiles by DesktopListeningProfiles.all.collectAsState()
    val left = DesktopListeningProfiles.templatesLeft(profiles)
    var open by remember { mutableStateOf(false) }
    if (left.isNotEmpty()) Box {
        DialogAction("Start from a template", { open = true })
        BrioMenu(open, { open = false }, left.map { template -> BrioMenuEntry.Item(template.label, about = template.about) { DesktopListeningProfiles.start(template) } }, minWidth = 270.dp)
    }
}
