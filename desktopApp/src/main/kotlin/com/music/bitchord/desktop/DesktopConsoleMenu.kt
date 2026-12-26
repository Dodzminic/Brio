package com.music.bitchord.desktop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** A console key's menu: a small panel of the same equipment, dark on every finish like the keys themselves. */
@Composable
internal fun ConsoleMenu(name: String, open: Boolean, onClose: () -> Unit, onNewProfile: () -> Unit) = DropdownMenu(
    open, onClose, Modifier.widthIn(min = 230.dp, max = 340.dp), shape = RoundedCornerShape(10.dp), containerColor = Color(0xFF1B1B1E), shadowElevation = 14.dp,
    border = BorderStroke(1.dp, Brush.verticalGradient(listOf(HardwareColors.edge, HardwareColors.metal))),
) {
    if (!open) return@DropdownMenu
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
        "presets" -> {
            val saved by DesktopEqualizerSettings.savedTunings.collectAsState()
            MenuHeading("Presets")
            if (saved.isEmpty()) MenuLine("Nothing saved yet", false, onClose, enabled = false)
            saved.forEach { kept ->
                MenuLine(kept.name, kept == DesktopEqualizerSettings.playing(), choose { DesktopEqualizerSettings.recall(kept); DesktopConsole.chosen.value = null }) { MenuTag(if (GraphicEq.owns(kept)) "Graphic" else "Parametric") }
            }
        }
        else -> {
            val profiles by DesktopListeningProfiles.all.collectAsState()
            val now = remember { DesktopListeningProfiles.now() }
            MenuHeading("Profiles")
            profiles.forEach { profile -> MenuLine(profile.name, profile.sound.matches(now), choose { DesktopListeningProfiles.apply(profile) }) { profile.deviceName?.let { MenuTag(it) } } }
            if (profiles.isNotEmpty()) MenuRule()
            MenuLine("Save the current settings…", false, choose(onNewProfile))
        }
    }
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
private fun MenuLine(text: String, on: Boolean, act: () -> Unit, enabled: Boolean = true, end: @Composable () -> Unit = {}) = DropdownMenuItem(
    {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text, Modifier.weight(1f), fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.padding(start = 12.dp)) { end() }
        }
    },
    act, Modifier.height(36.dp).semantics { selected = on }, enabled = enabled,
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
