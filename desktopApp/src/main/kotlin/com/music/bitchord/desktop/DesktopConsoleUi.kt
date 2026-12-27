package com.music.bitchord.desktop

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.music.bitchord.desktop.refined.BrioMotion
import com.music.bitchord.desktop.refined.brioSpec
import com.music.bitchord.ui.components.LocalMotionPace
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.components.awaitBeat
import com.music.bitchord.ui.components.pacedFrame
import com.music.bitchord.ui.rememberIsForeground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** What is written on the displays. */
internal object ConsoleInk {
    val text = Color(0xFFE9E4DA)
    val dim = Color(0xFF9A958B)
    val warn = Color(0xFFE5533D)
    val before = Color(0xFF7FA7C9)
}

internal fun signedDb(db: Double) = if (abs(db) < 0.05) "0.0" else "%+.1f".format(java.util.Locale.ROOT, db)
internal fun hertz(hz: Double) = when {
    hz >= 1_000 -> "%.2f".format(java.util.Locale.ROOT, hz / 1_000).trimEnd('0').trimEnd('.') + " kHz"
    else -> "${Math.round(hz)} Hz"
}
internal fun bandName(hz: Double) = if (hz >= 1_000) "${(hz / 1_000).toInt()}k" else "${hz.toInt()}"

/** The equalizer as it stands, read once for a whole face. */
internal class ConsoleSettings(
    val mode: DesktopEqualizerMode, val enabled: Boolean, val pure: Boolean, val graphic: ParametricTuning, val tuning: ParametricTuning, val chosen: Int?,
) {
    /** The tuning the console can turn; null while Dynamic or Manual, which it has no controls for, is in charge. */
    val live = when (mode) {
        DesktopEqualizerMode.GRAPHIC -> graphic
        DesktopEqualizerMode.PARAMETRIC -> tuning
        else -> null
    }
    val filter = live?.filters?.firstOrNull { it.id == chosen }
    val turnable = live != null && !pure
    val faders = mode == DesktopEqualizerMode.GRAPHIC && !pure

    /** What plays instead of what is shown, said wherever the difference matters. */
    val status = when {
        pure -> "PURE MODE: EQ NOT IN THE PATH"
        !enabled -> "BYPASSED"
        else -> when (mode) {
            DesktopEqualizerMode.GRAPHIC -> "GRAPHIC EQ PLAYING"
            DesktopEqualizerMode.PARAMETRIC -> "PARAMETRIC EQ PLAYING"
            DesktopEqualizerMode.DYNAMIC -> "DYNAMIC EQ PLAYING"
            DesktopEqualizerMode.MANUAL -> "MANUAL EQ PLAYING"
            DesktopEqualizerMode.TONE -> "TONE CONTROL PLAYING"
        }
    }
}

@Composable
private fun rememberConsoleSettings() = ConsoleSettings(
    DesktopEqualizerSettings.mode.collectAsState().value, DesktopEqualizerSettings.enabled.collectAsState().value, DesktopPureMode.active.collectAsState().value,
    DesktopEqualizerSettings.graphic.collectAsState().value, DesktopEqualizerSettings.tuning.collectAsState().value, DesktopConsole.chosen.collectAsState().value,
)

/** Whether [link]'s player is sounding right now. */
@Composable
internal fun rememberSounding(link: DesktopMiniPlayer.Link?): Boolean =
    remember(link) { link?.playback?.map { it.isPlaying && !it.isLoading }?.distinctUntilChanged() ?: flowOf(false) }.collectAsState(false).value

/** What the console measured last. Null spectra mean nothing is coming by, never a level of nothing. */
@Stable
internal class ConsoleMeters {
    var before by mutableStateOf<FloatArray?>(null)
    var after by mutableStateOf<FloatArray?>(null)
    var peaksBefore by mutableStateOf(PeakReading())
    var peaksAfter by mutableStateOf(PeakReading())
    var hearing by mutableStateOf(false)
    /** For the faders' motion; null while that is off or nothing comes by. */
    var bands by mutableStateOf<BandLevels?>(null)
    @Volatile var letGo = false
}

/**
 * Reads the taps while this is on screen, about 25 times a second and 10 in Efficiency; the sums are done off the window's
 * thread and shown together on the beat everything else moves to, so they ask for no frame of their own. [displays] is a face that shows them, [faders] one whose faders move to them: a tap is read in one place only.
 */
@Composable
internal fun rememberConsoleMeters(plain: Boolean, displays: Boolean, faders: Boolean): ConsoleMeters {
    val meters = remember { ConsoleMeters() }
    val visible = rememberIsForeground() && (displays || faders)
    DisposableEffect(visible, displays) {
        if (visible) { if (displays) ConsoleSignal.before.acquire(); ConsoleSignal.after.acquire() }
        onDispose { if (visible) { if (displays) ConsoleSignal.before.release(); ConsoleSignal.after.release() } }
    }
    val beat = LocalMotionPace.current.machineNanos
    LaunchedEffect(visible, plain, displays, faders, beat) {
        meters.bands = null
        if (!visible) return@LaunchedEffect
        withContext(Dispatchers.Default) {
            var size = 0
            var pre = SpectrumAnalyser(2_048)
            var post = pre
            var last = System.nanoTime()
            val listener = if (faders) BandListener() else null
            var rate = 48_000
            val between = metersEvery(if (plain) 100 else 40, beat)
            while (isActive) {
                awaitBeat(between)
                val now = System.nanoTime()
                val dt = (now - last) / 1e9
                last = now
                if (size != DesktopConsole.fftSize.value) {
                    size = DesktopConsole.fftSize.value
                    pre = SpectrumAnalyser(size)
                    post = SpectrumAnalyser(size)
                }
                val all = ConsoleSignal.after.read(if (listener != null) maxOf(size, BandListener.sizeAt(rate)) else size)
                all?.let { rate = it.sampleRate }
                val bands = all?.let { listener?.next(it, dt) }
                if (!displays) {
                    if (bands != meters.bands) pacedFrame(beat) { meters.bands = bands }
                    continue
                }
                val first = ConsoleSignal.before.read(size)
                val second = all?.newest(size)
                val drawn = DesktopConsole.view.value != ConsoleView.MONITOR
                val channel = DesktopConsole.channel.value
                val averaging = DesktopConsole.averaging.value
                val after = second?.takeIf { drawn }?.let { post.next(it, channel, averaging, dt) }
                val before = first?.takeIf { drawn && DesktopConsole.compare.value }?.let { pre.next(it, channel, averaging, dt) }
                val fresh = meters.letGo
                if (fresh) meters.letGo = false
                val hold = DesktopConsole.hold.value
                val peaksBefore = (if (fresh) PeakReading() else meters.peaksBefore).next(first, dt, hold)
                val peaksAfter = (if (fresh) PeakReading() else meters.peaksAfter).next(second, dt, hold)
                val hearing = second != null
                // Paused and settled, nothing is left to draw: asking for a frame would have the window drawn for nothing.
                if (!hearing && !meters.hearing && peaksBefore == meters.peaksBefore && peaksAfter == meters.peaksAfter) continue
                pacedFrame(beat) {
                    meters.bands = bands
                    meters.after = after
                    meters.before = before
                    meters.peaksBefore = peaksBefore
                    meters.peaksAfter = peaksAfter
                    meters.hearing = hearing
                }
            }
        }
    }
    return meters
}

/** The whole number of [beat]s nearest to [millis], or [millis] itself where every frame is a beat. */
internal fun metersEvery(millis: Int, beat: Long): Long {
    val wanted = millis * 1_000_000L
    return if (beat <= 0L) wanted else maxOf(1L, Math.round(wanted.toDouble() / beat)) * beat
}

/** One key: what it says, whether its lamp is on, and what it does. [menu] names the list it opens instead. */
private class ConsoleKey(
    val label: String, val description: String, val lit: Boolean = false, val enabled: Boolean = true, val icon: ImageVector? = null,
    /** On or off, for a key that switches something. */
    val switches: Boolean = false, val menu: Boolean = false, val press: () -> Unit = {},
)

/**
 * A rendered equalizer with its live parts over it, as wide as it is given. Both faces are this one view: a machine
 * shows the keys, knobs, faders and displays it was built with, and all of them turn [DesktopEqualizerSettings].
 */
@Composable
internal fun ConsoleFace(machine: ConsoleMachine, width: Dp, modifier: Modifier = Modifier) {
    val cm = width / machine.viewWidth
    val density = LocalDensity.current
    val plain by DesktopAppearanceSettings.performanceMode.collectAsState()
    val still = plain || LocalReduceMotion.current
    val finish by DesktopConsole.finish.collectAsState()
    val sounds by DesktopConsole.sounds.collectAsState()
    val settings = rememberConsoleSettings()
    val balance by DesktopEqualizerSettings.balance.collectAsState()
    val link by DesktopMiniPlayer.link.collectAsState()
    // Not the whole state: it moves with every tick of the clock.
    val playing = rememberSounding(link)
    var note by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(note) { if (note != null) { delay(6_000); note = null } }

    // Knobs and faders move the sound at once; the settings are written when the hand has rested.
    DisposableEffect(Unit) { onDispose { keepTunings() } }
    LaunchedEffect(settings.graphic, settings.tuning) { delay(500); keepTunings() }

    val stage = SignatureStage(machine, SignatureMachines.rememberSet(machine to finish, signatureLevel(with(density) { width.toPx() }, machine.viewWidth * machine.scale)))
    if (SignatureMachines.failed.collectAsState().value) return DesktopEqualizerDialog(onDismiss = {})
    fun Rect.place() = Modifier.offset(cm * left, cm * top).size(cm * this.width, cm * height)

    val style by DesktopConsole.motion.collectAsState()
    val meters = rememberConsoleMeters(plain, machine === SignatureConsole, playing && !still && style != FaderMotion.AUTHENTIC)
    val motion = rememberFaderMotion(meters, playing, still)
    // A setting that changes, by hand or by a preset, is shown as it is before anything moves for show again.
    LaunchedEffect(settings.graphic) { motion.follow(settings.graphic) }

    // The displays come on once the pictures are there.
    val lamps = remember { Animatable(0f) }
    LaunchedEffect(stage.ready) { if (stage.ready) { if (still) lamps.snapTo(1f) else lamps.animateTo(1f, tween(700)) } }

    CompositionLocalProvider(LocalMachine provides MachineSettings(MachineLook.SIGNATURE, finish, sounds = sounds)) {
        SnugLines {
            Box(modifier.size(width, cm * machine.viewHeight).semantics { contentDescription = if (machine === SignatureConsole) "Signature Console" else "Analog equalizer" }) {
                SignatureBody(stage, Modifier.matchParentSize())
                val needles = rememberVuNeedles(playing)
                SignatureMeter(machine, needles.left, true, plain, Modifier.matchParentSize())
                SignatureMeter(machine, needles.right, false, plain, Modifier.matchParentSize())

                ConsoleKeys(machine, stage, settings, playing, link?.controls, cm, { note = it }) { it.place() }
                ConsoleKnobs(machine, stage, settings, balance, plain) { it.place() }
                repeat(GraphicEq.BANDS_HZ.size) { band ->
                    ConsoleFader(machine, stage, band, settings.graphic.filters[band].gainDb, settings.faders, still, motion, machine.slot(band).place())
                }

                val display: @Composable (Rect, @Composable BoxScope.() -> Unit) -> Unit = { area, content ->
                    Box(area.deflate(0.35f).place().graphicsLayer { alpha = lamps.value }, content = content)
                }
                machine.displays.getValue("bands").let { area -> display(area) { BandReadouts(settings, cm, area, machine) } }
                if (machine === SignatureConsole) ConsoleDisplays(settings, cm, playing, note, link, meters, motion, display)
                else (note ?: motionNote(style, motion.active))?.let { Text(it, Modifier.align(Alignment.TopCenter).offset(y = cm * 1.2f), ConsoleInk.dim, fontSize = type(cm, 0.6f)) }
            }
        }
    }
}

private fun keepTunings() {
    DesktopEqualizerSettings.setGraphic(DesktopEqualizerSettings.graphic.value)
    DesktopEqualizerSettings.setTuning(DesktopEqualizerSettings.tuning.value)
}

/** Lettering [size] centimetres high on a face drawn at [cm], never too small to read. */
internal fun type(cm: Dp, size: Float) = (cm.value * size).coerceAtLeast(8f).sp

@Composable
private fun ConsoleKeys(
    machine: ConsoleMachine, stage: SignatureStage, s: ConsoleSettings, playing: Boolean, controls: DesktopMiniPlayer.Controls?, cm: Dp,
    onNote: (String) -> Unit, place: (Rect) -> Modifier,
) {
    val scope = rememberCoroutineScope()
    val view by DesktopConsole.view.collectAsState()
    val slot by DesktopConsole.slot.collectAsState()
    val hold by DesktopConsole.hold.collectAsState()
    val where by DesktopConsole.place.collectAsState()
    val motion by DesktopConsole.motion.collectAsState()
    var open by remember { mutableStateOf<String?>(null) }
    var naming by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<Removal?>(null) }
    val parametric = s.mode == DesktopEqualizerMode.PARAMETRIC && !s.pure
    fun mode(to: DesktopEqualizerMode) { DesktopEqualizerSettings.setMode(to); DesktopConsole.view.value = ConsoleView.EQUALIZER; DesktopConsole.chosen.value = null }
    fun edit(change: (ParametricFilter) -> ParametricFilter) { s.filter?.let { DesktopConsole.change(change(it), save = true) } }

    val keys = mapOf(
        "finish" to ConsoleKey("Finish", "Finish and key sounds", menu = true),
        "motion" to ConsoleKey("Motion", "Fader motion: ${motion.label}. Only the picture moves", motion != FaderMotion.AUTHENTIC, switches = true, menu = true),
        "window" to ConsoleKey("Window", if (where == ConsolePlace.PAGE) "Open in its own window" else "Put back in Brio", where == ConsolePlace.WINDOW, switches = true) {
            DesktopConsole.place.value = if (where == ConsolePlace.PAGE) ConsolePlace.WINDOW else ConsolePlace.PAGE
        },
        "full" to ConsoleKey("Full", if (where == ConsolePlace.FULL_SCREEN) "Leave full screen" else "Fill this screen", where == ConsolePlace.FULL_SCREEN, switches = true) {
            DesktopConsole.place.value = if (where == ConsolePlace.FULL_SCREEN) ConsolePlace.WINDOW else ConsolePlace.FULL_SCREEN
        },
        "graphic" to ConsoleKey("Graphic EQ", "Play the ten-band graphic equalizer", s.mode == DesktopEqualizerMode.GRAPHIC, !s.pure, switches = true) { mode(DesktopEqualizerMode.GRAPHIC) },
        "parametric" to ConsoleKey("Parametric EQ", "Play the parametric equalizer", s.mode == DesktopEqualizerMode.PARAMETRIC, !s.pure, switches = true) { mode(DesktopEqualizerMode.PARAMETRIC) },
        "analyzer" to ConsoleKey("Analyzer", "Show the measured spectrum large", view == ConsoleView.ANALYZER, switches = true) {
            DesktopConsole.view.value = if (view == ConsoleView.ANALYZER) ConsoleView.EQUALIZER else ConsoleView.ANALYZER
        },
        "monitor" to ConsoleKey("Signal monitor", "Show the levels before and after the equalizer", view == ConsoleView.MONITOR, switches = true) {
            DesktopConsole.view.value = if (view == ConsoleView.MONITOR) ConsoleView.EQUALIZER else ConsoleView.MONITOR
        },
        "eq" to ConsoleKey("EQ", if (s.enabled) "Bypass the equalizer" else "Turn the equalizer on", s.enabled && !s.pure, !s.pure, switches = true) { DesktopEqualizerSettings.setEnabled(!s.enabled) },
        "headroom" to ConsoleKey("Headroom", "Automatic headroom: turns the music down by the most the whole curve lifts it", s.live?.preventClipping == true, s.turnable, switches = true) {
            DesktopConsole.change(save = true) { it.copy(preventClipping = !it.preventClipping) }
        },
        "pure" to ConsoleKey("Pure", "Pure Mode: no equalizer or other effects", s.pure, switches = true) { DesktopLouderGate.setPureMode(!s.pure) },
        "type" to ConsoleKey("Type", "Change the chosen filter's shape", enabled = parametric && s.filter != null, menu = true),
        "filter" to ConsoleKey("On", "Turn the chosen filter on or off", parametric && s.filter?.enabled == true, parametric && s.filter != null, switches = true) { edit { it.copy(enabled = !it.enabled) } },
        "add" to ConsoleKey("Add", "Add a filter", enabled = parametric && s.tuning.filters.size < ParametricTuning.MAX_FILTERS) {
            val id = (s.tuning.filters.maxOfOrNull { it.id } ?: 0) + 1
            DesktopConsole.change(save = true) { it.copy(filters = it.filters + ParametricFilter(id, ParametricKind.PEAK, freeSpot(it), 0.0, 1.0)) }
            DesktopConsole.chosen.value = id
        },
        "remove" to ConsoleKey("Del", "Remove the chosen filter", enabled = parametric && s.filter != null) {
            DesktopConsole.change(save = true) { now -> now.copy(filters = now.filters.filterNot { it.id == s.chosen }) }
            DesktopConsole.chosen.value = null
        },
        "a" to ConsoleKey("A", "Listen to setting A", slot == 0, !s.pure, switches = true) { DesktopConsole.compareWith(0) },
        "b" to ConsoleKey("B", "Listen to setting B", slot == 1, !s.pure, switches = true) { DesktopConsole.compareWith(1) },
        "copy" to ConsoleKey(if (slot == 0) "A to B" else "B to A", "Copy this setting to the other side", enabled = !s.pure) {
            DesktopConsole.copyToOther()
            onNote(if (slot == 0) "A copied to B" else "B copied to A")
        },
        "hold" to ConsoleKey("Peak hold", if (hold) "Let the peaks go" else "Hold the highest peaks", hold, switches = true) { DesktopConsole.hold.value = !hold },
        "presets" to ConsoleKey("Presets", "Factory presets and your own. $PRESET_ABOUT", enabled = !s.pure, menu = true),
        "save" to ConsoleKey("Save", "Save this tuning under a name", enabled = s.live != null) { naming = "Save tuning" },
        "profiles" to ConsoleKey("Profiles", PROFILE_ABOUT, menu = true),
        "import" to ConsoleKey("Import", "Import a tuning from AutoEq or Equalizer APO", enabled = !s.pure) {
            scope.launch { importTuning { DesktopEqualizerSettings.setTuning(it); mode(DesktopEqualizerMode.PARAMETRIC) }?.let(onNote) }
        },
        "export" to ConsoleKey("Export", "Export this tuning as text", enabled = s.live?.filters?.any { it.enabled } == true) { s.live?.let { scope.launch { exportTuning(it)?.let(onNote) } } },
        "reset" to ConsoleKey("Reset", "Set this equalizer flat", enabled = s.turnable) { DesktopConsole.change(save = true) { ParametricTuning() }; DesktopConsole.chosen.value = null },
        "previous" to ConsoleKey("", "Previous", enabled = controls != null, icon = Icons.Rounded.SkipPrevious) { controls?.previous?.invoke() },
        "play" to ConsoleKey("", if (playing) "Pause" else "Play", playing, controls != null, if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow) { controls?.playPause?.invoke() },
        "next" to ConsoleKey("", "Next", enabled = controls != null, icon = Icons.Rounded.SkipNext) { controls?.next?.invoke() },
    )

    machine.keys.forEach { (name, at) ->
        val (row, area) = at
        val key = keys.getValue(name)
        val turn by animateFloatAsState(if (open == name) 180f else 0f, brioSpec(BrioMotion.MENU_IN), label = "keyChevron")
        HardwareButton(
            key.description, { if (key.menu) open = name else key.press() }, place(area), key.lit, key.enabled, SignatureKeyArt(stage, area, "pressed_$row"),
            if (key.switches) (if (key.lit) "On" else "Off") else null,
            // It stays in while its menu is up.
            held = open == name,
        ) {
            val ink = if (key.lit) HardwareColors.amber else Color(0xFFE4E1DA)
            if (key.icon != null) Icon(key.icon, null, Modifier.size(cm * area.height * 0.62f), ink)
            else Text(key.label.uppercase(), Modifier.padding(end = if (key.menu && area.width < 4f) cm * 0.55f else 0.dp), color = ink, fontSize = type(cm, 0.54f), fontWeight = FontWeight.SemiBold, letterSpacing = 0.04.em, maxLines = 1, softWrap = false)
            // What opens a menu says so.
            if (key.menu) Canvas(Modifier.matchParentSize()) {
                val u = size.height / area.height
                val tip = Offset(size.width - 0.55f * u, size.height / 2 + 0.1f * u)
                val arm = 0.17f * u
                rotate(turn, tip - Offset(0f, arm / 2)) {
                    drawLine(ink, tip - Offset(arm, arm), tip, 0.07f * u, StrokeCap.Round)
                    drawLine(ink, tip - Offset(-arm, arm), tip, 0.07f * u, StrokeCap.Round)
                }
            }
            if (key.switches) Canvas(Modifier.matchParentSize()) {
                val u = size.height / area.height
                val lamp = Size(0.9f * u, 0.13f * u)
                val corner = Offset((size.width - lamp.width) / 2, 0.16f * u)
                if (key.lit) drawCircle(Brush.radialGradient(listOf(HardwareColors.amber.copy(alpha = 0.45f), Color.Transparent), corner + Offset(lamp.width / 2, 0f), 0.9f * u), 0.9f * u, corner + Offset(lamp.width / 2, 0f))
                drawRoundRect(if (key.lit) Color(0xFFFFC46B) else Color.Black.copy(alpha = 0.45f), corner, lamp, CornerRadius(lamp.height / 2))
            }
        }
        if (key.menu) Box(place(area)) { ConsoleMenu(name, open == name, { open = null }, onNote, { removing = it }) { naming = "New profile" } }
    }
    removing?.let { RemovalQuestion(it) { removing = null } }
    naming?.let { title ->
        NameDialog(title, if (title == "Save tuning") ownPresetName(s.live?.name.orEmpty(), DesktopEqualizerSettings.savedTunings.value.map { it.name }) else "", { naming = null }) {
            if (title == "Save tuning") onNote("Saved as ${DesktopEqualizerSettings.saveTuning(it)}") else DesktopListeningProfiles.create(it)
        }
    }
}

@Composable
private fun ConsoleKnobs(machine: ConsoleMachine, stage: SignatureStage, s: ConsoleSettings, balance: Float, plain: Boolean, place: (Rect) -> Modifier) {
    @Composable
    fun knob(name: String, description: String, value: Float, state: String, enabled: Boolean, detents: Int, turn: (Float) -> Unit) {
        if (name !in machine.knobs) return
        RotaryKnob(
            value, { if (enabled) turn(it) }, description, if (enabled) state else "Not available", plain, place(machine.knob(name)).alpha(if (enabled) 1f else 0.55f), detents,
            { degrees, focused -> signatureKnob(stage, degrees, focused) },
        )
    }
    val live = s.live
    val low = -ParametricTuning.MAX_PREAMP_DB
    knob("preamp", "Preamp", (((live?.preampDb ?: 0.0) - low) / PREAMP_SPAN).toFloat().coerceIn(0f, 1f), "${signedDb(live?.preampDb ?: 0.0)} dB", s.turnable, 72) { turn ->
        DesktopConsole.change { it.copy(preampDb = Math.round((low + turn * PREAMP_SPAN) * 10) / 10.0) }
    }
    knob("balance", "Balance", (balance + 1) / 2, balanceText(balance), !s.pure, 40) { DesktopEqualizerSettings.setBalance(Math.round((it * 2 - 1) * 100) / 100f) }
    val filter = s.filter
    val graphic = s.mode == DesktopEqualizerMode.GRAPHIC
    val free = s.turnable && filter != null && !graphic
    // Read afresh: a turn outlives the composition it began in.
    fun turned(change: (ParametricFilter) -> ParametricFilter) {
        val now = (if (graphic) DesktopEqualizerSettings.graphic else DesktopEqualizerSettings.tuning).value.filters.firstOrNull { it.id == s.chosen } ?: return
        DesktopConsole.change(change(now).clean())
    }
    knob("frequency", "Frequency of the chosen filter", EncoderScale.ofHz(filter?.hz ?: 1_000.0), hertz(filter?.hz ?: 1_000.0), free, 120) { turn -> turned { it.copy(hz = EncoderScale.hz(turn)) } }
    val range = if (graphic) GraphicEq.RANGE_DB else ParametricFilter.MAX_DB
    knob("gain", "Gain of the chosen filter", EncoderScale.of(filter?.gainDb ?: 0.0, range), "${signedDb(filter?.gainDb ?: 0.0)} dB", s.turnable && filter?.kind?.hasGain == true, (range * 4).toInt()) { turn ->
        turned { it.copy(gainDb = EncoderScale.db(turn, range)) }
    }
    knob("q", "Q of the chosen filter", EncoderScale.ofQ(filter?.q ?: 1.0), "%.2f".format(filter?.q ?: 1.0), free, 80) { turn -> turned { it.copy(q = EncoderScale.q(turn)) } }
    val volume by DesktopPlayerHost.volume.level.collectAsState()
    knob("volume", "Volume", volume, if (volume <= 0f) "Muted" else "${(volume * 100).toInt()}%", true, 50) { DesktopPlayerHost.volume.set(it) }
}

private const val PREAMP_SPAN = ParametricTuning.MAX_PREAMP_DB + 12.0

internal fun balanceText(balance: Float) = when {
    abs(balance) < 0.005f -> "CENTRE"
    balance < 0 -> "L ${Math.round(-balance * 100)}%"
    else -> "R ${Math.round(balance * 100)}%"
}

/**
 * One fader. Drag the cap, turn the wheel over it, or use the arrow keys (Page Up and Down for 3 dB, Shift for a tenth);
 * 0 or a double click puts it back in the middle. It travels to a value that was set elsewhere, and only then.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ConsoleFader(machine: ConsoleMachine, stage: SignatureStage, band: Int, gain: Double, enabled: Boolean, still: Boolean, motion: FaderMotionState, modifier: Modifier) {
    // Read afresh: two steps of the wheel can come within one frame.
    fun current() = DesktopEqualizerSettings.graphic.value.filters[band].gainDb
    val works by rememberUpdatedState(enabled)
    var held by remember { mutableStateOf(false) }
    val cap = remember { Animatable(gain.toFloat()) }
    LaunchedEffect(gain, held) { if (held || still) cap.snapTo(gain.toFloat()) else cap.animateTo(gain.toFloat(), spring(dampingRatio = 0.9f, stiffness = 260f)) }
    fun set(to: Double) {
        if (!works) return
        DesktopConsole.chosen.value = DesktopEqualizerSettings.graphic.value.filters[band].id
        DesktopEqualizerSettings.setGraphicBand(band, Math.round(to.coerceIn(-GraphicEq.RANGE_DB, GraphicEq.RANGE_DB) * 10) / 10.0, save = false)
    }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val focus = remember { FocusRequester() }
    var pointed by remember { mutableStateOf(false) }
    val slot = machine.slot(band)
    val hz = GraphicEq.BANDS_HZ[band]
    Box(
        modifier
            .semantics {
                contentDescription = "${hertz(hz)} band"
                stateDescription = "${signedDb(gain)} dB" + if (enabled) "" else ", not in use"
                progressBarRangeInfo = ProgressBarRangeInfo(gain.toFloat(), -12f..12f, 239)
                setProgress { set(it.toDouble()); true }
            }
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                pointed = false
                val step = if (event.isShiftPressed) 0.1 else 0.5
                when (event.key) {
                    Key.DirectionUp, Key.DirectionRight -> set(current() + step)
                    Key.DirectionDown, Key.DirectionLeft -> set(current() - step)
                    Key.PageUp -> set(current() + 3)
                    Key.PageDown -> set(current() - 3)
                    Key.Zero, Key.NumPad0, Key.Delete -> set(0.0)
                    else -> return@onKeyEvent false
                }
                true
            }
            .focusRequester(focus)
            .focusable(enabled, interaction)
            .onPointerEvent(PointerEventType.Scroll) { event ->
                val turn = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                if (turn == 0f || !works) return@onPointerEvent
                event.changes.forEach { it.consume() }
                set(current() + if (turn < 0) 0.5 else -0.5)
            }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    pointed = true
                    if (works) { focus.requestFocus(); DesktopConsole.chosen.value = DesktopEqualizerSettings.graphic.value.filters[band].id }
                    motion.take()
                    try { tryAwaitRelease() } finally { motion.letGo() }
                }, onDoubleTap = { set(0.0) })
            }
            .pointerInput(machine) {
                // Counted from the hand: several moves can arrive within one frame.
                var at = 0.0
                detectDragGestures({ held = works; at = current(); motion.take() }, { held = false; motion.letGo() }, { held = false; motion.letGo() }) { pointer, drag ->
                    pointer.consume()
                    at = (at - drag.y / (size.height * machine.slotTravel / machine.slot(band).height) * 2 * GraphicEq.RANGE_DB).coerceIn(-GraphicEq.RANGE_DB, GraphicEq.RANGE_DB)
                    set(at)
                }
            }
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default),
    ) {
        // A layer of its own: the cap moves alone, and nothing behind it is drawn again.
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            val cm = size.width / slot.width
            val part = stage.pictures.value?.get("cap") ?: return@Canvas
            // Only the picture is moved: the setting, its readout and the sound stay with [gain].
            val origin = slot.topLeft - machine.capShift(band, FaderMotor.drawn(cap.value, motion.offset(band)))
            val body = part.area.translate(-origin)
            // The shadow it throws on the panel, away from the lamp above.
            for (i in 1..4) drawRoundRect(
                Color.Black.copy(alpha = 0.13f), Offset(body.left - 0.02f * i, body.top + 0.16f) * cm, Size(body.width + 0.04f * i, body.height + 0.05f * i) * cm, CornerRadius(0.25f * cm),
            )
            cutout(part, cm, origin)
            if (focused && !pointed) drawRoundRect(Color.White.copy(alpha = 0.85f), Offset(body.left - 0.1f, body.top - 0.1f) * cm, Size(body.width + 0.2f, body.height + 0.2f) * cm, CornerRadius(0.2f * cm), style = Stroke(0.06f * cm))
        }
    }
}



/** Each band's gain and frequency under its fader, as they are set. */
@Composable
private fun BandReadouts(s: ConsoleSettings, cm: Dp, area: Rect, machine: ConsoleMachine) {
    // The whole height of the glass, and no space above and below the digits: dimmed, they are cut at their own edges.
    val snug = TextStyle(lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))
    val left = area.left + 0.35f
    s.graphic.filters.forEachIndexed { band, filter ->
        val middle = machine.capMiddle(band, 0f).x - left
        Column(
            Modifier.offset(cm * (middle - 1.5f)).width(cm * 3f).requiredHeight(cm * area.height).alpha(if (s.faders && s.enabled) 1f else 0.45f),
            Arrangement.Center, Alignment.CenterHorizontally,
        ) {
            Text(signedDb(filter.gainDb), color = if (s.faders && filter.id == s.chosen) HardwareColors.amber else ConsoleInk.text, fontSize = type(cm, 0.62f), style = snug.copy(lineHeight = type(cm, 0.62f)), fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
            Text(bandName(filter.hz), color = ConsoleInk.dim, fontSize = type(cm, 0.5f), style = snug.copy(lineHeight = type(cm, 0.5f)), maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
        }
    }
}
