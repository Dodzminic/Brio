package com.music.bitchord.desktop.atmosphere

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LongState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Typeface
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricWord
import com.music.bitchord.desktop.DesktopFolderPicker
import com.music.bitchord.desktop.LyricsChoice
import com.music.bitchord.desktop.PlayerLyricStage
import com.music.bitchord.ui.player.LyricPlace
import com.music.bitchord.ui.player.LyricStageArgs
import com.music.bitchord.desktop.refined.BrioButton
import com.music.bitchord.desktop.refined.BrioConfirm
import com.music.bitchord.desktop.refined.BrioDropdown
import com.music.bitchord.desktop.refined.BrioIconButton
import com.music.bitchord.desktop.refined.BrioMenuEntry
import com.music.bitchord.desktop.refined.BrioTabs
import com.music.bitchord.desktop.refined.LocalBrioTokens
import com.music.bitchord.desktop.refined.StudioCaption
import com.music.bitchord.desktop.refined.StudioChoices
import com.music.bitchord.desktop.refined.StudioGroup
import com.music.bitchord.desktop.refined.StudioHue
import com.music.bitchord.desktop.refined.StudioNote
import com.music.bitchord.desktop.refined.StudioSwitch
import com.music.bitchord.desktop.refined.brioClick
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.components.brioVerticalScroll
import com.music.bitchord.ui.rememberIsForeground
import com.music.bitchord.ui.components.rememberPacedLoop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val TABS = listOf("Layout", "Typography", "Motion", "Appearance")

/** The layouts as one choice; full screen is the words standing in the middle themselves. */
private enum class WordsLayout(val label: String) { OFF("Off"), BESIDE("Beside the middle"), LINE("One line below"), FULL("Lyrics only") }

/** Everything about the lyrics, under a small stage that shows each change at once, song or no song. */
@Composable
internal fun ColumnScope.LyricSettings(scene: AtmosphereScene, colors: List<Int>, set: ((AtmosphereScene) -> AtmosphereScene) -> Unit) {
    var tab by rememberSaveable { mutableStateOf(0) }
    val look = scene.wordsLook
    val chosen by AtmospherePresets.chosen.collectAsState()
    val own by AtmospherePresets.own.collectAsState()
    // A group goes back to what the chosen preset says, or to Brio's own where none is chosen.
    val first = remember(chosen, own) { AtmospherePresets.sceneOf(chosen)?.sound()?.wordsLook ?: WordsLook() }
    fun words(change: (WordsLook) -> WordsLook) = set { it.copy(wordsLook = change(it.wordsLook)) }
    LyricPreview(look, colors, scene.calm)
    BrioTabs(TABS, tab, { tab = it }, Modifier.padding(end = 2.dp, top = 12.dp, bottom = 12.dp))
    key(tab) {
        Column(Modifier.fillMaxWidth().weight(1f).brioVerticalScroll().padding(end = 12.dp)) {
            when (TABS[tab]) {
                "Layout" -> Layout(scene, set)
                "Typography" -> { Letters(look, first, ::words); Again("Reset typography", look != look.typeOf(first)) { words { it.typeOf(first) } } }
                "Motion" -> { Movement(look, first, ::words); Again("Reset motion", look != look.motionOf(first)) { words { it.motionOf(first) } } }
                else -> { Appearance(scene, look, first, colors, set, ::words); Again("Reset appearance", look != look.shineOf(first)) { words { it.shineOf(first) } } }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Again(label: String, changed: Boolean, onClick: () -> Unit) = BrioButton(label, onClick, icon = Icons.Rounded.Refresh, enabled = changed)

@Composable
private fun Layout(scene: AtmosphereScene, set: ((AtmosphereScene) -> AtmosphereScene) -> Unit) {
    StudioGroup("Where the words stand") {
        val now = if (scene.center == Centerpiece.LYRICS) WordsLayout.FULL else when (scene.words) { WordsPlace.OFF -> WordsLayout.OFF; WordsPlace.BESIDE -> WordsLayout.BESIDE; WordsPlace.LINE -> WordsLayout.LINE }
        StudioChoices(WordsLayout.entries, now, { it.label }) { to ->
            set {
                if (to == WordsLayout.FULL) it.copy(center = Centerpiece.LYRICS) else it.copy(
                    center = if (it.center == Centerpiece.LYRICS) Centerpiece.ARTWORK else it.center,
                    words = when (to) { WordsLayout.BESIDE -> WordsPlace.BESIDE; WordsLayout.LINE -> WordsPlace.LINE; else -> WordsPlace.OFF },
                )
            }
        }
        if (now == WordsLayout.OFF) StudioNote("Lyrics are off in this scene. The small stage above still shows your settings.")
        StudioCaption("Under each line")
        StudioChoices(WordsUnder.entries, scene.under, { it.label }) { v -> set { it.copy(under = v) } }
        StudioNote("Always in plain letters, so it stays easy to read.")
    }
}

// ── Typography ──────────────────────────────────────────────────────────────

@Composable
internal fun Letters(look: WordsLook, first: WordsLook, words: ((WordsLook) -> WordsLook) -> Unit) {
    StudioGroup("Font") { Faces(look, words) }
    StudioGroup("Letters") {
        Level("Size", look.size, first.size) { v -> words { it.copy(size = v) } }
        Level("Weight", look.weight, first.weight) { v -> words { it.copy(weight = v) } }
        Level("Letter spacing", look.tracking, first.tracking) { v -> words { it.copy(tracking = v) } }
        Level("Line spacing", look.spacing, first.spacing) { v -> words { it.copy(spacing = v) } }
        Level("Word spacing", look.gaps, first.gaps) { v -> words { it.copy(gaps = v) } }
        Level("Outline", look.outline, first.outline) { v -> words { it.copy(outline = v) } }
        Level("Shadow", look.shadow, first.shadow) { v -> words { it.copy(shadow = v) } }
        StudioCaption("Alignment")
        StudioChoices(WordsAlign.entries, look.align, { it.label }) { v -> words { it.copy(align = v) } }
        StudioCaption("Capital letters")
        StudioChoices(WordsCase.entries, look.case, { it.label }) { v -> words { it.copy(case = v) } }
        StudioNote("Only how it looks. The lyrics themselves are never changed.")
    }
}

@Composable
private fun Faces(look: WordsLook, words: ((WordsLook) -> WordsLook) -> Unit) {
    val own by LyricFaces.own.collectAsState()
    val scope = rememberCoroutineScope()
    var said by remember { mutableStateOf("") }
    var removing by remember { mutableStateOf<LyricFace?>(null) }
    FaceRow("Automatic", if (look.mode == WordsMode.GOTHIC) LyricFaces.GOTHIC else LyricFaces.SANS, look.face.isEmpty()) { words { it.copy(face = "") } }
    (LyricFaces.brio + own).groupBy { it.kind }.forEach { (kind, faces) ->
        StudioCaption(kind.label)
        faces.forEach { face ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { FaceRow(face.label, face.id, look.face == face.id) { words { it.copy(face = face.id) } } }
                if (face.kind == FaceKind.OWN) BrioIconButton(Icons.Rounded.Delete, "Remove ${face.label}", { removing = face }, size = 34.dp, iconSize = 17.dp)
            }
        }
    }
    if (look.face.isNotEmpty() && LyricFaces.find(look.face) == null) StudioNote("The font of this scene is no longer here, so Inter stands in for it.")
    Spacer(Modifier.height(10.dp))
    BrioButton("Add a font", {
        scope.launch {
            val file = DesktopFolderPicker.file("Choose a font", "Fonts", "ttf", "otf") ?: return@launch
            when (val answer = withContext(Dispatchers.IO) { LyricFaces.add(file) }) {
                is LyricFaces.Added.Yes -> { said = ""; words { it.copy(face = answer.face.id) } }
                is LyricFaces.Added.No -> said = answer.why
            }
        }
    }, icon = Icons.Rounded.Add)
    StudioNote(said.ifEmpty { "TTF or OTF. Brio keeps its own copy. Letters a font does not have come from Inter or from Windows." })
    removing?.let { face -> BrioConfirm("Remove \"${face.label}\"?", "Only Brio's copy goes. The file you added it from stays where it is.", "Remove", { LyricFaces.remove(face); if (look.face == face.id) words { it.copy(face = "") } }) { removing = null } }
}

@Composable
private fun FaceRow(label: String, id: String, on: Boolean, onChoose: () -> Unit) {
    val tokens = LocalBrioTokens.current
    val family = remember(id) { runCatching { FontFamily(Typeface(LyricFaces.forWord(id, 500, label))) }.getOrDefault(FontFamily.Default) }
    Row(
        Modifier.fillMaxWidth().semantics { selected = on }.brioClick(tokens.shape, onClick = onChoose).background(if (on) tokens.raised else Color.Transparent).padding(horizontal = 10.dp).height(40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), color = if (on) tokens.text else tokens.textSoft, fontFamily = family, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (on) Box(Modifier.background(tokens.accent, CircleShape).padding(4.dp))
    }
}

// ── Motion ──────────────────────────────────────────────────────────────────

/** [scene] is false in a player, which has no camera and measures no beat for its words. */
@Composable
internal fun Movement(look: WordsLook, first: WordsLook, words: ((WordsLook) -> WordsLook) -> Unit, scene: Boolean = true) {
    StudioGroup("Presentation") {
        StudioChoices(WordsMode.entries, look.mode, { it.label }) { v -> words { it.copy(mode = v) } }
        StudioNote(look.mode.about + ".")
        if (look.mode == WordsMode.WORD) Level("Words together", (look.together - 1) / 5f, (first.together - 1) / 5f, "${look.together}") { v -> words { it.copy(together = 1 + Math.round(v * 5)) } }
    }
    StudioGroup("Effects") {
        if (look.mode == WordsMode.ADAPTIVE) StudioNote("Adaptive chooses the effects itself, line by line. Take another presentation to choose them yourself.")
        else {
            Effect("Arriving", look.enter, WordMotion.entries.filter { it.enters }) { v -> words { it.copy(enter = v) } }
            Effect("Being sung", look.act, WordMotion.entries.filter { it.acts }, "Light only") { v -> words { it.copy(act = v, symbols = it.symbols || v == WordMotion.EXPRESSION) } }
            Effect("Leaving", look.leave, WordMotion.entries.filter { it.leaves }) { v -> words { it.copy(leave = v) } }
            if (look.mode != WordsMode.WORD && look.mode != WordsMode.KINETIC) StudioSwitch("Hide words to come", "They show when they are sung", look.hidden) { on -> words { it.copy(hidden = on) } }
        }
        StudioNote("A song that only has times for its lines moves line by line. Brio never guesses when a word is sung.")
    }
    StudioGroup("Feel") {
        Level("Intensity", look.motion, first.motion) { v -> words { it.copy(motion = v) } }
        Level("Duration", look.length, first.length) { v -> words { it.copy(length = v) } }
        Level("Speed", look.speed, first.speed) { v -> words { it.copy(speed = v) } }
        Level("Bounce", look.bounce, first.bounce) { v -> words { it.copy(bounce = v) } }
        Level("Rotation", look.rotation, first.rotation) { v -> words { it.copy(rotation = v) } }
        Level("Perspective", look.depth, first.depth) { v -> words { it.copy(depth = v) } }
        Level("Motion blur", look.blur, first.blur) { v -> words { it.copy(blur = v) } }
        if (scene) Level("Beat", look.beat, first.beat) { v -> words { it.copy(beat = v) } }
        if (scene) StudioSwitch("Follow the camera", "The words lean with the angle set under View", look.camera) { on -> words { it.copy(camera = on) } }
        StudioSwitch("Reduced motion", "Words only light up", look.calm) { on -> words { it.copy(calm = on) } }
    }
}

@Composable
private fun Effect(title: String, now: WordMotion, all: List<WordMotion>, none: String = WordMotion.NONE.label, onChoose: (WordMotion) -> Unit) {
    val tokens = LocalBrioTokens.current
    fun name(motion: WordMotion) = if (motion == WordMotion.NONE) none else motion.label
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = tokens.text, style = MaterialTheme.typography.bodyMedium)
            Text(now.about, color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        BrioDropdown(name(now), all.map { one -> BrioMenuEntry.Item(name(one), selected = one == now) { onChoose(one) } })
    }
}

// ── Appearance ──────────────────────────────────────────────────────────────

@Composable
private fun Appearance(scene: AtmosphereScene, look: WordsLook, first: WordsLook, colors: List<Int>, set: ((AtmosphereScene) -> AtmosphereScene) -> Unit, words: ((WordsLook) -> WordsLook) -> Unit) {
    Shine(look, first, words, "Otherwise a touch of the scene's")
    StudioGroup("Scene colors") { SceneColors(scene, colors, set) }
    StudioGroup("Behind the words") {
        Level("Background dark", scene.darkness, AtmosphereScene().darkness) { v -> set { it.copy(darkness = v) } }
        StudioCaption("Lights, up to ${AtmosphereScene.MAX_LIGHTS}")
        LightChips(scene, set)
        StudioNote("Reset appearance leaves the scene's colors and lights alone.")
    }
}

/** The colors and the light of the words themselves. */
@Composable
internal fun Shine(look: WordsLook, first: WordsLook, words: ((WordsLook) -> WordsLook) -> Unit, otherwise: String) {
    StudioGroup("Words") {
        StudioSwitch("My own color for sung words", otherwise, look.highlight != 0) { on -> words { it.copy(highlight = if (on) 0xFFF2B45E.toInt() else 0) } }
        if (look.highlight != 0) StudioHue("Color", look.highlight, 0.5f, 0.98f) { new -> words { it.copy(highlight = new) } }
        Level("Glow", look.glow, first.glow) { v -> words { it.copy(glow = v) } }
        Level("Lines before", look.before, first.before) { v -> words { it.copy(before = v) } }
        Level("Lines to come", look.after, first.after) { v -> words { it.copy(after = v) } }
        StudioSwitch("Small symbols", "A heart, a star or a moon beside those words", look.symbols) { on -> words { it.copy(symbols = on) } }
    }
}

// ── The small stage ─────────────────────────────────────────────────────────

/** Written for Brio, with a time for every word and a held one in each line. */
internal val SAMPLE: List<LyricLine> = run {
    var at = 500L
    listOf("Paper boats on silver rain" to 3, "Hold the light a little longer" to 5, "Every window hums your name" to 4).map { (text, held) ->
        val from = at
        val words = text.split(" ").mapIndexed { i, word -> val end = at + if (i == held) 950 else 290; LyricWord(at, end, word).also { at = end + 50 } }
        at += 500
        LyricLine(from, text, words)
    }
}
private const val SAMPLE_MS = 7_600

private fun said(vararg texts: String) = SAMPLE.mapIndexed { i, line -> LyricLine(line.timeMs, texts[i]) }
private val SAMPLE_TRANSLATED = said("Barcos de papel bajo la lluvia de plata", "Sostén la luz un poco más", "Cada ventana tararea tu nombre")
private val SAMPLE_JAPANESE = said("銀の雨に紙の舟", "もう少し灯りを抱いて", "窓という窓が君を歌う")
private val SAMPLE_ROMANIZED = said("gin no ame ni kami no fune", "mō sukoshi akari o daite", "mado to iu mado ga kimi o utau")

/** Turns the sample round and round while somebody can see it; with reduced motion it stands at one word. */
@Composable
private fun sampleClock(still: Boolean, going: Boolean): LongState {
    val phase = rememberPacedLoop(SAMPLE_MS, going)
    return remember(phase, still) { object : LongState { override val longValue get() = if (still) 1_700L else (phase.value * SAMPLE_MS).toLong() } }
}

/** The sample as a player would show it. */
@Composable
internal fun LyricSample(choice: LyricsChoice, accent: Color, modifier: Modifier) {
    val still = LocalReduceMotion.current
    val going = rememberIsForeground() && !still
    val other = choice.under == WordsUnder.ROMANIZED
    val under = when (choice.under) { WordsUnder.NONE -> null; WordsUnder.TRANSLATION -> SAMPLE_TRANSLATED; WordsUnder.ROMANIZED -> SAMPLE_ROMANIZED }
    PlayerLyricStage(LyricStageArgs(LyricPlace.COMPACT, if (other) SAMPLE_JAPANESE else SAMPLE, under, sampleClock(still, going), going, accent), choice, modifier)
}

@Composable
private fun LyricPreview(look: WordsLook, colors: List<Int>, calm: Boolean) {
    val still = LocalReduceMotion.current
    val going = rememberIsForeground() && !still
    val clock = sampleClock(still, going)
    Box(Modifier.padding(end = 12.dp).fillMaxWidth().height(176.dp).clip(LocalBrioTokens.current.shapeLarge).background(Color(0xFF0B0A0A)).border(1.dp, Color(0x1FFFFFFF), LocalBrioTokens.current.shapeLarge).padding(horizontal = 16.dp)) {
        LyricStage(SAMPLE, null, clock, playing = going, look, wordsColor(look, colors), calm = still || calm, letters = 0.125f, second = secondColor(colors))
    }
}
