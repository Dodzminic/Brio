package com.music.bitchord.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.refined.BrioMenu
import com.music.bitchord.desktop.refined.BrioMenuEntry
import com.music.bitchord.desktop.refined.BrioMenuEntry.Divider
import com.music.bitchord.desktop.refined.BrioMenuEntry.Header
import com.music.bitchord.desktop.refined.BrioMenuEntry.Item
import com.music.bitchord.desktop.refined.BrioMenuEntry.Note
import com.music.bitchord.desktop.refined.brioChoices
import com.music.bitchord.ui.components.LocalReduceMotion

/** A console key's menu: Brio's own, as a small panel of the same equipment. */
@Composable
internal fun ConsoleMenu(name: String, open: Boolean, onClose: () -> Unit, onNote: (String) -> Unit, onRemove: (Removal) -> Unit, onNewProfile: () -> Unit) =
    BrioMenu(open, onClose, minWidth = 240.dp, hardware = true) {
        when (name) {
            "finish" -> finishEntries()
            "motion" -> motionEntries()
            "type" -> typeEntries()
            "presets" -> presetEntries(onNote, onRemove)
            else -> profileEntries(onRemove, onNewProfile)
        }
    }

@Composable
private fun finishEntries(): List<BrioMenuEntry> {
    val finish by DesktopConsole.finish.collectAsState()
    val sounds by DesktopConsole.sounds.collectAsState()
    return listOf(Header("Finish")) +
        MachineFinish.entries.map { Item(it.label, selected = it == finish, end = { Swatch(it) }) { DesktopConsole.setFinish(it) } } +
        Divider + Item("Key sounds", value = if (sounds) "On" else "Off", selected = sounds, keepOpen = true) { DesktopConsole.setSounds(!sounds) }
}

@Composable
private fun motionEntries(): List<BrioMenuEntry> {
    val motion by DesktopConsole.motion.collectAsState()
    val feel by DesktopConsole.feel.collectAsState()
    val plain by DesktopAppearanceSettings.performanceMode.collectAsState()
    fun slider(label: String, value: Float, change: MotionFeel.(Float) -> MotionFeel) = BrioMenuEntry.Slider(
        label, "$label of the fader motion", value, motion != FaderMotion.AUTHENTIC, { DesktopConsole.setFeel(DesktopConsole.feel.value, save = true) },
    ) { DesktopConsole.setFeel(DesktopConsole.feel.value.change(it), save = false) }
    // Stays open: the sliders belong to the choice.
    return listOf(Header("Fader motion")) +
        FaderMotion.entries.map { Item(it.label, about = it.about, selected = it == motion, keepOpen = true) { DesktopConsole.setMotion(it) } } +
        slider("Intensity", feel.intensity) { copy(intensity = it) } +
        slider("Speed", feel.speed) { copy(speed = it) } +
        slider("Smoothness", feel.smoothness) { copy(smoothness = it) } +
        Note(if (plain) "Resting while Efficiency is on." else if (LocalReduceMotion.current) "Resting while animations are off." else "Only the picture moves. The numbers, the curve and the sound stay as you set them.")
}

@Composable
private fun typeEntries(): List<BrioMenuEntry> {
    val tuning by DesktopEqualizerSettings.tuning.collectAsState()
    val chosen by DesktopConsole.chosen.collectAsState()
    val filter = tuning.filters.firstOrNull { it.id == chosen }
    return listOf(Header("Filter type")) + brioChoices(ParametricKind.entries, filter?.kind, { it.label }) { kind -> filter?.let { DesktopConsole.change(it.copy(kind = kind), save = true) } }
}

@Composable
private fun presetEntries(onNote: (String) -> Unit, onRemove: (Removal) -> Unit): List<BrioMenuEntry> {
    val own = ownPresets(manual = false)
    val now = livePreset()?.second
    return buildList {
        add(Header("Presets"))
        add(Item("Factory Presets", value = "${FactoryPreset.entries.size}", selected = FactoryPreset.entries.any { it.tuning === now }, submenu = FactoryPreset.entries.map { preset ->
            Item(preset.label, selected = preset.tuning === now, about = preset.about) { choosePreset(preset.tuning) }
        }))
        add(Item("My Presets", value = "${own.size}", selected = own.any { it.on }, enabled = own.isNotEmpty(), submenu = own.map { Item(it.name, value = it.kind, selected = it.on, onClick = it.use) }))
        add(Divider)
        add(Item(now?.let { "Duplicate ${it.name}" } ?: "Duplicate", enabled = now != null, about = "A copy of your own to change") { now?.let { onNote("Copied as ${DesktopEqualizerSettings.duplicateTuning(it)}") } })
        if (own.isNotEmpty()) add(Item("Delete a preset", submenu = own.map { Item(it.name, value = it.kind) { onRemove(Removal(it.name, it.delete)) } }))
        add(Note(PRESET_ABOUT))
    }
}

@Composable
private fun profileEntries(onRemove: (Removal) -> Unit, onNewProfile: () -> Unit): List<BrioMenuEntry> {
    val profiles by DesktopListeningProfiles.all.collectAsState()
    val now = remember { DesktopListeningProfiles.now() }
    val templates = DesktopListeningProfiles.templatesLeft(profiles)
    return buildList {
        add(Header("My Profiles"))
        if (profiles.isEmpty()) add(Item("Nothing saved yet", enabled = false))
        profiles.forEach { profile -> add(Item(profile.name, value = profile.deviceName.orEmpty(), selected = profile.sound.matches(now)) { DesktopListeningProfiles.apply(profile) }) }
        add(Divider)
        if (templates.isNotEmpty()) add(Item("Start from a template", value = "${templates.size}", submenu = templates.map { Item(it.label, about = it.about) { DesktopListeningProfiles.start(it) } }))
        add(Item("Save the current settings…", onClick = onNewProfile))
        if (profiles.isNotEmpty()) add(Item("Delete a profile", submenu = profiles.map { profile -> Item(profile.name) { onRemove(Removal(profile.name) { DesktopListeningProfiles.remove(profile) }) } }))
        add(Note(PROFILE_ABOUT))
    }
}

/** A turned piece of the metal itself. */
@Composable
private fun Swatch(finish: MachineFinish) {
    val (light, dark) = when (finish) {
        MachineFinish.GRAPHITE -> Color(0xFF7A7A80) to Color(0xFF2B2B2F)
        MachineFinish.PLATINUM -> Color(0xFFF2F3F5) to Color(0xFF8C9096)
        MachineFinish.CHAMPAGNE -> Color(0xFFF0DDC2) to Color(0xFF94795A)
        MachineFinish.BLACK -> Color(0xFF45454A) to Color(0xFF08080A)
    }
    Box(Modifier.size(18.dp).background(Brush.sweepGradient(listOf(light, dark, light, dark, light)), CircleShape).border(1.dp, HardwareColors.edge, CircleShape))
}
