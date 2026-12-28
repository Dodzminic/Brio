package com.music.bitchord.desktop.atmosphere

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.music.bitchord.desktop.NameDialog
import com.music.bitchord.desktop.refined.BrioButton
import com.music.bitchord.desktop.refined.BrioConfirm
import com.music.bitchord.desktop.refined.BrioMenu
import com.music.bitchord.desktop.refined.BrioMenuEntry
import com.music.bitchord.desktop.refined.brioClick
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.refined.BrioIconButton
import com.music.bitchord.desktop.refined.BrioTabs
import com.music.bitchord.desktop.refined.LocalBrioTokens
import com.music.bitchord.desktop.refined.StudioChoices
import com.music.bitchord.desktop.refined.StudioGroup
import com.music.bitchord.desktop.refined.StudioHue
import com.music.bitchord.desktop.refined.StudioLevel
import com.music.bitchord.desktop.refined.StudioNote
import com.music.bitchord.desktop.refined.StudioSwitch
import com.music.bitchord.ui.components.brioVerticalScroll
import kotlin.math.roundToInt

private val TABS = listOf("Presets", "Light", "Motion", "Lyrics", "View")

/** Every setting of the scene, beside the scene itself: what is moved here is seen at once. */
@Composable
internal fun AtmospherePanel(scene: AtmosphereScene, colors: List<Int>) {
    val tokens = LocalBrioTokens.current
    Column(Modifier.fillMaxSize().background(tokens.ground.copy(alpha = 0.95f)).border(1.dp, Color(0x14FFFFFF)).padding(start = 20.dp, end = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Atmosphere", Modifier.weight(1f), color = tokens.text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            BrioIconButton(Icons.Rounded.Close, "Close the settings", { Atmosphere.customizing.value = false })
        }
        AtmosphereSettings(scene, colors)
    }
}

/** Room for the scroll bar a mouse needs. */
internal val PANEL_EDGE = if (HAS_POINTER) 12.dp else 0.dp

/** The settings themselves, under their tabs, in whatever holds them. [pictures] stand in for the list of Brio's own scenes. */
@Composable
internal fun ColumnScope.AtmosphereSettings(scene: AtmosphereScene, colors: List<Int>, pictures: (@Composable () -> Unit)? = null) {
    var tab by rememberSaveable { mutableStateOf(0) }
    val set: ((AtmosphereScene) -> AtmosphereScene) -> Unit = Atmosphere::change
    BrioTabs(TABS, tab, { tab = it }, Modifier.padding(end = PANEL_EDGE, bottom = 14.dp))
    if (TABS[tab] == "Lyrics") LyricSettings(scene, colors, set) else androidx.compose.runtime.key(tab) {
        Column(Modifier.fillMaxWidth().weight(1f).brioVerticalScroll().padding(end = PANEL_EDGE)) {
            when (TABS[tab]) {
                "Presets" -> PresetSettings(scene, pictures)
                "Light" -> LightSettings(scene, colors, set)
                "Motion" -> MotionSettings(scene, set)
                else -> ViewSettings(scene, set)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** A slider that a double click on its row puts back to [standard]. */
@Composable
internal fun Level(title: String, value: Float, standard: Float, shown: String = "${(value * 100).roundToInt()}%", onChange: (Float) -> Unit) {
    val back by rememberUpdatedState { onChange(standard) }
    Box(Modifier.pointerInput(Unit) { detectTapGestures(onDoubleTap = { back() }) }.semantics { customActions = listOf(CustomAccessibilityAction("Reset $title") { back(); true }) }) {
        StudioLevel(title, value, shown, onChange = onChange)
    }
}

private val FIRST = AtmosphereScene()

@Composable
private fun LightSettings(scene: AtmosphereScene, colors: List<Int>, set: ((AtmosphereScene) -> AtmosphereScene) -> Unit) {
    StudioGroup("Lights") {
        StudioNote("Up to ${AtmosphereScene.MAX_LIGHTS} together. A new one takes the place of the oldest. $TWICE a slider's name to reset it.")
        Light.entries.forEach { light ->
            StudioSwitch(light.label, light.about, light in scene.lights) { set { it.toggled(light) } }
            scene.lights[light]?.let { strength -> Level("Strength", strength, 0.6f) { v -> set { it.copy(lights = it.lights + (light to v)) } } }
        }
    }
    StudioGroup("Overall") {
        Level("Intensity", scene.intensity, FIRST.intensity) { v -> set { it.copy(intensity = v) } }
        Level("Brightness", scene.brightness, FIRST.brightness) { v -> set { it.copy(brightness = v) } }
        Level("Glow spread", scene.glow, FIRST.glow) { v -> set { it.copy(glow = v) } }
        Level("Edge thickness", scene.edge, FIRST.edge) { v -> set { it.copy(edge = v) } }
        Level("Background dark", scene.darkness, FIRST.darkness) { v -> set { it.copy(darkness = v) } }
        Level("Grain", scene.grain, FIRST.grain) { v -> set { it.copy(grain = v) } }
        StudioSwitch("Midnight mode", "Dimmer and slower, for a dark room", scene.midnight) { on -> set { it.copy(midnight = on) } }
    }
    StudioGroup("Colors") { SceneColors(scene, colors, set) }
}

@Composable
internal fun SceneColors(scene: AtmosphereScene, colors: List<Int>, set: ((AtmosphereScene) -> AtmosphereScene) -> Unit) {
    StudioChoices(Coloring.entries, scene.coloring, { it.label }) { v -> set { it.copy(coloring = v) } }
    if (scene.coloring == Coloring.CUSTOM) scene.palette.forEachIndexed { index, color ->
        StudioHue("Color ${index + 1}", color, 0.5f, 0.85f) { new -> set { it.copy(palette = it.palette.mapIndexed { at, old -> if (at == index) new else old }) } }
    } else Row(Modifier.padding(vertical = 8.dp)) { colors.forEach { Box(Modifier.padding(end = 10.dp).size(22.dp).background(Color(it), CircleShape)) } }
    StudioSwitch("Melt between songs", "Colors flow from one cover to the next", scene.chroma) { on -> set { it.copy(chroma = on) } }
}

/** The lights as small keys, for where their strengths are not wanted. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun LightChips(scene: AtmosphereScene, set: ((AtmosphereScene) -> AtmosphereScene) -> Unit) {
    val tokens = LocalBrioTokens.current
    androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        Light.entries.forEach { light ->
            val on = light in scene.lights
            Text(
                light.label,
                Modifier.semantics { selected = on }.brioClick(CircleShape) { set { it.toggled(light) } }.background(if (on) tokens.accent else Color.Transparent, CircleShape)
                    .border(1.dp, if (on) Color.Transparent else tokens.edge, CircleShape).padding(horizontal = 13.dp, vertical = 7.dp),
                color = if (on) tokens.onAccent else tokens.textSoft, style = MaterialTheme.typography.labelMedium, maxLines = 1,
            )
        }
    }
}

@Composable
private fun MotionSettings(scene: AtmosphereScene, set: ((AtmosphereScene) -> AtmosphereScene) -> Unit) {
    StudioGroup("Movement") {
        Level("Speed", scene.speed, FIRST.speed) { v -> set { it.copy(speed = v) } }
        Level("Smoothness", scene.smoothness, FIRST.smoothness) { v -> set { it.copy(smoothness = v) } }
        StudioSwitch("The other way round", "Light flows in the opposite direction", scene.reversed) { on -> set { it.copy(reversed = on) } }
        StudioSwitch("Gentle motion", "Slower, with no beats and very little bass", scene.calm) { on -> set { it.copy(calm = on) } }
    }
    StudioGroup("How it hears the music") {
        StudioSwitch("Cinematic Director", "Softer for quiet music, stronger for lively music", scene.director) { on -> set { it.copy(director = on) } }
        Level("Bass", scene.bass, FIRST.bass) { v -> set { it.copy(bass = v) } }
        Level("Beats", scene.beat, FIRST.beat) { v -> set { it.copy(beat = v) } }
        Level("Listens to", scene.response, FIRST.response, if (scene.response < 0.4f) "Lows" else if (scene.response > 0.6f) "Highs" else "All") { v -> set { it.copy(response = v) } }
        StudioNote("Read from the music as it plays. The sound itself is never touched.")
    }
    StudioGroup("Frames a second") {
        StudioChoices(listOf(0, 30, 60), scene.frames, { if (it == 0) "Automatic" else "At most $it" }) { v -> set { it.copy(frames = v) } }
    }
}

@Composable
private fun ViewSettings(scene: AtmosphereScene, set: ((AtmosphereScene) -> AtmosphereScene) -> Unit) {
    val camera = scene.camera
    fun look(change: (CameraLook) -> CameraLook) = set { it.copy(camera = change(it.camera)) }
    fun degrees(v: Float, most: Int) = "${(v * most).roundToInt()}°"
    StudioGroup("In the middle") { StudioChoices(Centerpiece.entries, scene.center, { it.label }) { v -> set { it.copy(center = v) } } }
    StudioGroup("Camera") {
        Level("From below", camera.low, FIRST.camera.low, degrees(camera.low, 13)) { v -> look { it.copy(low = v) } }
        Level("Turn", (camera.turn + 1) / 2, 0.5f, degrees(camera.turn, 26)) { v -> look { it.copy(turn = v * 2 - 1) } }
        Level("Lean", (camera.lean + 1) / 2, 0.5f, degrees(camera.lean, 7)) { v -> look { it.copy(lean = v * 2 - 1) } }
        Level("Depth", camera.depth, FIRST.camera.depth) { v -> look { it.copy(depth = v) } }
        Level("Size", camera.size, FIRST.camera.size) { v -> look { it.copy(size = v) } }
        Level("Shadow", camera.shadow, FIRST.camera.shadow) { v -> look { it.copy(shadow = v) } }
        StudioSwitch("Hold still", "Nothing moves the camera but these sliders", camera.still) { on -> look { it.copy(still = on) } }
        if (!camera.still) {
            Level("Slow sway", camera.sway, FIRST.camera.sway) { v -> look { it.copy(sway = v) } }
            if (HAS_POINTER) Level("Follows pointer", camera.parallax, FIRST.camera.parallax) { v -> look { it.copy(parallax = v) } }
        }
    }
    ScreenChoice()
    StudioGroup("Controls") { StudioSwitch("Hide when idle", WAKES, scene.hideControls) { on -> set { it.copy(hideControls = on) } } }
}

@Composable
private fun PresetSettings(scene: AtmosphereScene, pictures: (@Composable () -> Unit)?) {
    val tokens = LocalBrioTokens.current
    val own by AtmospherePresets.own.collectAsState()
    val chosen by AtmospherePresets.chosen.collectAsState()
    val before by AtmospherePresets.before.collectAsState()
    var naming by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<String?>(null) }
    val kept = remember(chosen, own) { AtmospherePresets.sceneOf(chosen)?.sound() }
    val changed = kept != null && kept != scene
    Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), Arrangement.spacedBy(8.dp)) {
        BrioButton("Save as new", { naming = "" }, primary = true)
        if (changed && AtmospherePresets.factory(chosen) == null) BrioButton("Save changes", { AtmospherePresets.update(chosen, scene) })
        if (changed) BrioButton("Reset", { AtmospherePresets.choose(chosen) })
        else if (before != null) BrioButton("Go back", AtmospherePresets::undo)
    }
    if (own.isNotEmpty()) StudioGroup("Mine") {
        own.forEach { one ->
            PresetRow(one.name, one.scene.center.label, one.name == chosen, one.scene, { AtmospherePresets.choose(one.name) }, listOf(
                BrioMenuEntry.Item("Rename", Icons.Rounded.Edit) { naming = one.name },
                BrioMenuEntry.Item("Duplicate", Icons.Rounded.ContentCopy) { AtmospherePresets.duplicate(one.name) },
                BrioMenuEntry.Divider,
                BrioMenuEntry.Item("Delete", Icons.Rounded.Delete) { removing = one.name },
            ))
        }
    }
    if (pictures != null) pictures() else StudioGroup("From Brio") {
        FactoryScene.entries.forEach { one ->
            PresetRow(one.label, one.about, one.label == chosen, one.scene, { AtmospherePresets.choose(one.label) }, listOf(BrioMenuEntry.Item("Duplicate", Icons.Rounded.ContentCopy) { AtmospherePresets.duplicate(one.label) }))
        }
    }
    Text("A preset holds the lights, colors, movement, middle, camera and everything about the lyrics. What plays never changes with it.", color = tokens.textDim, style = MaterialTheme.typography.bodySmall)
    naming?.let { from -> NameDialog(if (from.isEmpty()) "Save this scene" else "Rename scene", from, { naming = null }) { if (from.isEmpty()) AtmospherePresets.save(it, scene) else AtmospherePresets.rename(from, it) } }
    removing?.let { name -> BrioConfirm("Delete \"$name\"?", "The scene on screen stays as it is.", "Delete", { AtmospherePresets.delete(name) }) { removing = null } }
}

@Composable
private fun PresetRow(name: String, about: String, on: Boolean, scene: AtmosphereScene, onChoose: () -> Unit, menu: List<BrioMenuEntry>) {
    val tokens = LocalBrioTokens.current
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().semantics { selected = on }.brioClick(tokens.shape, onClick = onChoose).padding(vertical = 9.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        // Its own colors; the cover's, where it follows the cover, are the song's to bring.
        val inks = when (scene.coloring) { Coloring.CUSTOM -> scene.palette.map { Color(it) }; Coloring.MONO -> listOf(Color(0xFFD9D6D1), Color(0xFF6F6D6A)); Coloring.ALBUM -> listOf(Color(0xFF55524E), Color(0xFF26241F)) }
        Box(Modifier.size(34.dp).background(androidx.compose.ui.graphics.Brush.linearGradient(inks), CircleShape).border(if (on) 2.dp else 1.dp, if (on) tokens.text else Color(0x24FFFFFF), CircleShape))
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 6.dp)) {
            Text(name, color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(about, color = tokens.textDim, style = MaterialTheme.typography.bodySmall)
        }
        Box {
            BrioIconButton(Icons.Rounded.MoreHoriz, "Options for $name", { open = true }, size = 34.dp, iconSize = 18.dp)
            BrioMenu(open, { open = false }, menu, alignEnd = true)
        }
    }
}
