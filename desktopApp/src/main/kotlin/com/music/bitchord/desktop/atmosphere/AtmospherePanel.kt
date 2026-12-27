package com.music.bitchord.desktop.atmosphere

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import com.music.bitchord.desktop.refined.StudioCaption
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
    var tab by rememberSaveable { mutableStateOf(0) }
    val set: ((AtmosphereScene) -> AtmosphereScene) -> Unit = Atmosphere::change
    Column(Modifier.fillMaxSize().background(tokens.ground.copy(alpha = 0.95f)).border(1.dp, Color(0x14FFFFFF)).padding(start = 20.dp, end = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Atmosphere", Modifier.weight(1f), color = tokens.text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            BrioIconButton(Icons.Rounded.Close, "Close the settings", { Atmosphere.customizing.value = false })
        }
        BrioTabs(TABS, tab, { tab = it }, Modifier.padding(end = 12.dp, bottom = 14.dp))
        androidx.compose.runtime.key(tab) {
            Column(Modifier.fillMaxWidth().weight(1f).brioVerticalScroll().padding(end = 12.dp)) {
                when (TABS[tab]) {
                    "Presets" -> PresetSettings(scene)
                    "Light" -> LightSettings(scene, colors, set)
                    "Motion" -> MotionSettings(scene, set)
                    "Lyrics" -> WordSettings(scene, set)
                    else -> ViewSettings(scene, set)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** A slider that a double click on its row puts back to [standard]. */
@Composable
private fun Level(title: String, value: Float, standard: Float, shown: String = "${(value * 100).roundToInt()}%", onChange: (Float) -> Unit) {
    val back by rememberUpdatedState { onChange(standard) }
    Box(Modifier.pointerInput(Unit) { detectTapGestures(onDoubleTap = { back() }) }.semantics { customActions = listOf(CustomAccessibilityAction("Reset $title") { back(); true }) }) {
        StudioLevel(title, value, shown, onChange = onChange)
    }
}

private val FIRST = AtmosphereScene()

@Composable
private fun LightSettings(scene: AtmosphereScene, colors: List<Int>, set: ((AtmosphereScene) -> AtmosphereScene) -> Unit) {
    StudioGroup("Lights") {
        StudioNote("Up to ${AtmosphereScene.MAX_LIGHTS} together. A new one takes the place of the oldest. Double-click a slider's name to reset it.")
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
    StudioGroup("Colors") {
        StudioChoices(Coloring.entries, scene.coloring, { it.label }) { v -> set { it.copy(coloring = v) } }
        if (scene.coloring == Coloring.CUSTOM) scene.palette.forEachIndexed { index, color ->
            StudioHue("Color ${index + 1}", color, 0.5f, 0.85f) { new -> set { it.copy(palette = it.palette.mapIndexed { at, old -> if (at == index) new else old }) } }
        } else Row(Modifier.padding(vertical = 8.dp)) { colors.forEach { Box(Modifier.padding(end = 10.dp).size(22.dp).background(Color(it), CircleShape)) } }
        StudioSwitch("Melt between songs", "Colors flow from one cover to the next", scene.chroma) { on -> set { it.copy(chroma = on) } }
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
            Level("Follows pointer", camera.parallax, FIRST.camera.parallax) { v -> look { it.copy(parallax = v) } }
        }
    }
    val screens = remember { screensNow() }
    val picked by Atmosphere.screen.collectAsState()
    if (screens.size > 1) StudioGroup("Full screen on") {
        StudioChoices(listOf("") + screens.map { it.id }, picked.takeIf { id -> screens.any { it.id == id } }.orEmpty(), { id ->
            val at = screens.indexOfFirst { it.id == id }
            if (at < 0) "The screen it is on" else "Screen ${at + 1} (${screens[at].bounds.width} × ${screens[at].bounds.height})"
        }) { Atmosphere.pickScreen(it) }
    }
    StudioGroup("Controls") { StudioSwitch("Hide when idle", "The mouse or a key brings them back", scene.hideControls) { on -> set { it.copy(hideControls = on) } } }
}

/** The layouts as one choice; full screen is the words standing in the middle themselves. */
private enum class WordsLayout(val label: String) { OFF("Off"), BESIDE("Beside the middle"), LINE("One line below"), FULL("Lyrics only") }

@Composable
private fun WordSettings(scene: AtmosphereScene, set: ((AtmosphereScene) -> AtmosphereScene) -> Unit) {
    val look = scene.wordsLook
    fun words(change: (WordsLook) -> WordsLook) = set { it.copy(wordsLook = change(it.wordsLook)) }
    val first = FIRST.wordsLook
    StudioGroup("Layout") {
        val now = if (scene.center == Centerpiece.LYRICS) WordsLayout.FULL else when (scene.words) { WordsPlace.OFF -> WordsLayout.OFF; WordsPlace.BESIDE -> WordsLayout.BESIDE; WordsPlace.LINE -> WordsLayout.LINE }
        StudioChoices(WordsLayout.entries, now, { it.label }) { to ->
            set {
                if (to == WordsLayout.FULL) it.copy(center = Centerpiece.LYRICS) else it.copy(
                    center = if (it.center == Centerpiece.LYRICS) Centerpiece.ARTWORK else it.center,
                    words = when (to) { WordsLayout.BESIDE -> WordsPlace.BESIDE; WordsLayout.LINE -> WordsPlace.LINE; else -> WordsPlace.OFF },
                )
            }
        }
        StudioCaption("Under each line")
        StudioChoices(WordsUnder.entries, scene.under, { it.label }) { v -> set { it.copy(under = v) } }
    }
    StudioGroup("Style") {
        StudioChoices(WordStyle.entries, look.style, { it.label }) { v -> words { it.copy(style = v, symbols = it.symbols || v == WordStyle.EXPRESSION) } }
        StudioNote(look.style.about + "." + if (traitsOf(look.style).hides) " Words to come stay hidden." else "")
    }
    StudioGroup("Movement") {
        Level("How much", look.motion, first.motion) { v -> words { it.copy(motion = v) } }
        Level("Bounce", look.bounce, first.bounce) { v -> words { it.copy(bounce = v) } }
        Level("Rotation", look.rotation, first.rotation) { v -> words { it.copy(rotation = v) } }
        Level("Motion blur", look.blur, first.blur) { v -> words { it.copy(blur = v) } }
        Level("Perspective", look.depth, first.depth) { v -> words { it.copy(depth = v) } }
        StudioSwitch("Small symbols", "A heart, a star or a moon beside those words", look.symbols) { on -> words { it.copy(symbols = on) } }
        StudioSwitch("Reduced motion", "Words only light up", look.calm) { on -> words { it.copy(calm = on) } }
    }
    StudioGroup("Letters") {
        Level("Size", look.size, first.size) { v -> words { it.copy(size = v) } }
        Level("Weight", look.weight, first.weight) { v -> words { it.copy(weight = v) } }
        Level("Line spacing", look.spacing, first.spacing) { v -> words { it.copy(spacing = v) } }
        Level("Lines before", look.before, first.before) { v -> words { it.copy(before = v) } }
        Level("Lines to come", look.after, first.after) { v -> words { it.copy(after = v) } }
        StudioChoices(WordsAlign.entries, look.align, { it.label }) { v -> words { it.copy(align = v) } }
        StudioSwitch("My own color", "Otherwise a touch of the scene's", look.highlight != 0) { on -> words { it.copy(highlight = if (on) 0xFFF2B45E.toInt() else 0) } }
        if (look.highlight != 0) StudioHue("Color", look.highlight, 0.5f, 0.98f) { new -> words { it.copy(highlight = new) } }
    }
}

@Composable
private fun PresetSettings(scene: AtmosphereScene) {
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
    StudioGroup("From Brio") {
        FactoryScene.entries.forEach { one ->
            PresetRow(one.label, one.about, one.label == chosen, one.scene, { AtmospherePresets.choose(one.label) }, listOf(BrioMenuEntry.Item("Duplicate", Icons.Rounded.ContentCopy) { AtmospherePresets.duplicate(one.label) }))
        }
    }
    Text("A preset holds the lights, colors, movement, middle, camera and lyrics. What plays never changes with it.", color = tokens.textDim, style = MaterialTheme.typography.bodySmall)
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
