package com.music.bitchord.desktop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.width
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.music.bitchord.ui.components.LocalReduceMotion
import androidx.compose.ui.unit.sp

/** A console key's menu: a small panel of the same equipment, dark on every finish like the keys themselves. */
@Composable
internal fun ConsoleMenu(name: String, open: Boolean, onClose: () -> Unit, onNote: (String) -> Unit, onRemove: (Removal) -> Unit, onNewProfile: () -> Unit) = DropdownMenu(
    open, onClose, Modifier.widthIn(min = 230.dp, max = 340.dp), shape = RoundedCornerShape(10.dp), containerColor = Color(0xFF1B1B1E), shadowElevation = 14.dp,
    border = BorderStroke(1.dp, Brush.verticalGradient(listOf(HardwareColors.edge, HardwareColors.metal))),
) {
    if (!open) return@DropdownMenu
    var page by remember { mutableStateOf<String?>(null) }
    fun choose(act: () -> Unit) = { act(); onClose() }
    when (name) {
        "finish" -> {
            val finish by DesktopConsole.finish.collectAsState()
            val sounds by DesktopConsole.sounds.collectAsState()
            MenuHeading("Finish")
            MachineFinish.entries.forEach { MenuLine(it.label, it == finish, choose { DesktopConsole.setFinish(it) }) { Swatch(it) } }
            MenuRule()
            MenuLine("Key sounds", sounds, choose { DesktopConsole.setSounds(!sounds) }) { MenuTag(if (sounds) "On" else "Off") }
        }
        "motion" -> {
            val motion by DesktopConsole.motion.collectAsState()
            val feel by DesktopConsole.feel.collectAsState()
            val plain by DesktopAppearanceSettings.performanceMode.collectAsState()
            MenuHeading("Fader motion")
            // Stays open: the sliders below belong to the choice.
            FaderMotion.entries.forEach { MenuLine(it.label, it == motion, { DesktopConsole.setMotion(it) }, about = it.about) }
            if (motion != FaderMotion.AUTHENTIC) {
                MenuRule()
                MenuSlider("Intensity", feel.intensity) { DesktopConsole.setFeel(DesktopConsole.feel.value.copy(intensity = it), save = false) }
                MenuSlider("Speed", feel.speed) { DesktopConsole.setFeel(DesktopConsole.feel.value.copy(speed = it), save = false) }
                MenuSlider("Smoothness", feel.smoothness) { DesktopConsole.setFeel(DesktopConsole.feel.value.copy(smoothness = it), save = false) }
            }
            MenuNote(if (plain) "Resting while Efficiency is on." else if (LocalReduceMotion.current) "Resting while animations are off." else "Only the picture moves. The numbers, the curve and the sound stay as you set them.")
        }
        "presets" -> {
            val own = ownPresets(manual = false)
            val now = livePreset()?.second
            when (page) {
                "factory" -> {
                    MenuBack("Factory Presets") { page = null }
                    FactoryPreset.entries.forEach { MenuLine(it.label, it.tuning === now, choose { choosePreset(it.tuning) }, about = it.about) }
                }
                "own" -> {
                    MenuBack("My Presets") { page = null }
                    own.forEach { MenuLine(it.name, it.on, choose(it.use)) { MenuTag(it.kind) } }
                }
                "delete" -> {
                    MenuBack("Delete a preset") { page = null }
                    own.forEach { MenuLine(it.name, false, choose { onRemove(Removal(it.name, it.delete)) }) { MenuTag(it.kind) } }
                }
                else -> {
                    MenuHeading("Presets")
                    MenuLine("Factory Presets", FactoryPreset.entries.any { it.tuning === now }, { page = "factory" }) { MenuTag("${FactoryPreset.entries.size}  ›") }
                    MenuLine("My Presets", own.any { it.on }, { page = "own" }, own.isNotEmpty()) { MenuTag("${own.size}  ›") }
                    MenuRule()
                    MenuLine(now?.let { "Duplicate ${it.name}" } ?: "Duplicate", false, choose { now?.let { onNote("Copied as ${DesktopEqualizerSettings.duplicateTuning(it)}") } }, now != null, "A copy of your own to change")
                    if (own.isNotEmpty()) MenuLine("Delete a preset", false, { page = "delete" }) { MenuTag("›") }
                    MenuNote(PRESET_ABOUT)
                }
            }
        }
        else -> {
            val profiles by DesktopListeningProfiles.all.collectAsState()
            val now = remember { DesktopListeningProfiles.now() }
            val templates = DesktopListeningProfiles.templatesLeft(profiles)
            when (page) {
                "templates" -> {
                    MenuBack("Templates") { page = null }
                    templates.forEach { MenuLine(it.label, false, choose { DesktopListeningProfiles.start(it) }, about = it.about) }
                }
                "delete" -> {
                    MenuBack("Delete a profile") { page = null }
                    profiles.forEach { profile -> MenuLine(profile.name, false, choose { onRemove(Removal(profile.name) { DesktopListeningProfiles.remove(profile) }) }) }
                }
                else -> {
                    MenuHeading("My Profiles")
                    if (profiles.isEmpty()) MenuLine("Nothing saved yet", false, onClose, enabled = false)
                    profiles.forEach { profile -> MenuLine(profile.name, profile.sound.matches(now), choose { DesktopListeningProfiles.apply(profile) }) { profile.deviceName?.let { MenuTag(it) } } }
                    MenuRule()
                    if (templates.isNotEmpty()) MenuLine("Start from a template", false, { page = "templates" }) { MenuTag("${templates.size}  ›") }
                    MenuLine("Save the current settings…", false, choose(onNewProfile))
                    if (profiles.isNotEmpty()) MenuLine("Delete a profile", false, { page = "delete" }) { MenuTag("›") }
                    MenuNote(PROFILE_ABOUT)
                }
            }
        }
    }
}

@Composable
private fun MenuSlider(label: String, value: Float, onValue: (Float) -> Unit) = Row(Modifier.width(310.dp).height(38.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(label, Modifier.width(84.dp), ConsoleInk.text, fontSize = 12.sp, maxLines = 1)
    DesktopBareSlider(value, onValue, Modifier.weight(1f).semantics { contentDescription = "$label of the fader motion" }, onValueChangeFinished = { DesktopConsole.setFeel(DesktopConsole.feel.value, save = true) })
    Text("${Math.round(value * 100)}%", Modifier.width(44.dp).padding(start = 8.dp), ConsoleInk.dim, fontSize = 11.sp, maxLines = 1)
}

@Composable
private fun MenuNote(text: String) = Text(text, Modifier.widthIn(max = 260.dp).padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), ConsoleInk.dim, fontSize = 11.sp, lineHeight = 15.sp)

/** The heading of a page inside a menu, which goes back. */
@Composable
private fun MenuBack(title: String, onBack: () -> Unit) {
    MenuLine("‹  $title", false, onBack)
    MenuRule()
}

@Composable
private fun MenuHeading(text: String) =
    Text(text.uppercase(), Modifier.padding(start = 14.dp, top = 6.dp, bottom = 6.dp), HardwareColors.label, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.14.em)

/** The groove between two groups: a dark cut with light on its lower edge. */
@Composable
private fun MenuRule() = Canvas(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp).height(2.dp)) {
    drawRect(Color.Black, size = Size(size.width, size.height / 2))
    drawRect(Color.White.copy(alpha = 0.10f), Offset(0f, size.height / 2), Size(size.width, size.height / 2))
}

/** One choice, with a lamp that is lit on the one in use. */
@Composable
private fun MenuLine(text: String, on: Boolean, act: () -> Unit, enabled: Boolean = true, about: String = "", end: @Composable () -> Unit = {}) = DropdownMenuItem(
    {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(text, fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (about.isNotEmpty()) Text(about, color = ConsoleInk.dim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.padding(start = 12.dp)) { end() }
        }
    },
    act, Modifier.height(if (about.isEmpty()) 36.dp else 46.dp).semantics { selected = on }, enabled = enabled,
    leadingIcon = {
        Canvas(Modifier.size(14.dp)) {
            if (on) drawCircle(Brush.radialGradient(listOf(HardwareColors.amber.copy(alpha = 0.55f), Color.Transparent)))
            val lamp = Size(size.width * 0.75f, size.height * 0.22f)
            drawRoundRect(if (on) Color(0xFFFFC46B) else Color.Black.copy(alpha = 0.6f), Offset((size.width - lamp.width) / 2, (size.height - lamp.height) / 2), lamp, CornerRadius(lamp.height / 2))
        }
    },
    colors = MenuDefaults.itemColors(textColor = if (on) HardwareColors.amber else ConsoleInk.text, disabledTextColor = ConsoleInk.dim),
)

@Composable
private fun MenuTag(text: String) = Text(
    text.uppercase(), Modifier.widthIn(max = 130.dp).background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
    ConsoleInk.dim, fontSize = 9.sp, letterSpacing = 0.06.em, maxLines = 1, overflow = TextOverflow.Ellipsis,
)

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
