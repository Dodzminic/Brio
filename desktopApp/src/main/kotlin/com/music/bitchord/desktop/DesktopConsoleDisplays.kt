package com.music.bitchord.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.playback.EqCurve
import com.music.bitchord.playback.EqLayout
import com.music.bitchord.playback.FilterKind
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.player.PlaybackQualityLabel
import com.music.bitchord.ui.player.PlayerArtworkFrame
import com.music.bitchord.ui.player.PlayerArtworkSeekTrack
import kotlinx.coroutines.delay
import kotlin.math.abs

/** Where the console listens, in the words its displays use. */
internal const val TAP_BEFORE = "BEFORE EQ"
internal const val TAP_AFTER = "AFTER EFFECTS, BEFORE VOLUME"

/**
 * [curve] as filters: Dynamic and Manual turn fixed slots of the same kind of filter as the parametric tab, so what they
 * do can be worked out like the rest, though the console has no points for them.
 */
internal fun curveFilters(curve: EqCurve): List<ParametricFilter> = EqLayout.slots.mapIndexed { at, slot ->
    val kind = when (slot.kind) {
        FilterKind.LOW_SHELF -> ParametricKind.LOW_SHELF
        FilterKind.HIGH_SHELF -> ParametricKind.HIGH_SHELF
        else -> ParametricKind.PEAK
    }
    ParametricFilter(at, kind, slot.frequencyHz.toDouble(), curve.gainsDb[at].toDouble(), curve.qs[at].toDouble(), curve.gainsDb[at] != 0f)
}

@Composable
internal fun ConsoleDisplays(
    s: ConsoleSettings, cm: Dp, playing: Boolean, note: String?, link: DesktopMiniPlayer.Link?, meters: ConsoleMeters, motion: FaderMotionState,
    display: @Composable (Rect, @Composable BoxScope.() -> Unit) -> Unit,
) {
    WatchPipeline()
    val pipeline by DesktopPlayerHost.pipeline.collectAsState()
    val at = SignatureConsole.displays
    display(at.getValue("main")) { MainDisplay(s, cm, pipeline, meters, motion, playing, note) }
    display(at.getValue("peaks")) { PeakDisplay(cm, meters, pipeline, playing) }
    display(at.getValue("pipeline")) { PipelineDisplay(cm, pipeline) }
    display(at.getValue("output")) { OutputDisplay(s, cm, pipeline) }
    display(at.getValue("selected")) { SelectedDisplay(s, cm) }
    display(at.getValue("playing")) { PlayingDisplay(cm, link) }
}

@Composable
private fun Glass(text: String, cm: Dp, color: Color = ConsoleInk.text, size: Float = 0.56f, modifier: Modifier = Modifier, weight: FontWeight = FontWeight.Normal) =
    Text(text, modifier, color, fontSize = type(cm, size), fontWeight = weight, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)

/** A line of a display: what it is, what it stands at, and how Brio knows. */
@Composable
private fun Line(label: String, value: String, cm: Dp, source: String? = null, color: Color = ConsoleInk.text) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Glass(label, cm, ConsoleInk.dim, 0.5f, Modifier.width((cm * 3.6f).coerceAtLeast(56.dp)))
    Glass(value, cm, color, modifier = Modifier.weight(1f))
    if (source != null) Glass(source, cm, ConsoleInk.dim, 0.42f, Modifier.padding(start = cm * 0.2f))
}

/** A choice written on the glass itself. */
@Composable
private fun SoftKey(text: String, description: String, cm: Dp, on: Boolean = false, act: () -> Unit) = Box(
    Modifier.clip(RoundedCornerShape(cm * 0.2f)).clickable(role = Role.Button, onClick = act).pointerHoverIcon(PointerIcon.Hand)
        .semantics { contentDescription = description }.padding(horizontal = cm * 0.4f, vertical = cm * 0.16f),
) { Glass(text, cm, if (on) HardwareColors.amber else ConsoleInk.text, 0.5f, weight = FontWeight.Medium) }

/** Chooses the faders' motion, and says so, lit, while they move for show. */
@Composable
private fun MotionKey(cm: Dp, active: Boolean) = Box {
    val motion by DesktopConsole.motion.collectAsState()
    var open by remember { mutableStateOf(false) }
    SoftKey(if (motion == FaderMotion.AUTHENTIC) "MOTION" else if (active) "● ${motion.label.uppercase()} · VISUAL ONLY" else "MOTION ${motion.label.uppercase()}", "Fader motion: ${motion.label}. Only the picture moves", cm, active) { open = true }
    ConsoleMenu("motion", open, { open = false }, {}, {}, {})
}

@Composable
private fun BoxScope.MainDisplay(s: ConsoleSettings, cm: Dp, pipeline: DesktopAudioPipeline, meters: ConsoleMeters, motion: FaderMotionState, playing: Boolean, note: String?) {
    val view by DesktopConsole.view.collectAsState()
    val size by DesktopConsole.fftSize.collectAsState()
    val averaging by DesktopConsole.averaging.collectAsState()
    val channel by DesktopConsole.channel.collectAsState()
    val compare by DesktopConsole.compare.collectAsState()
    val rate = pipeline.outputSampleRateHz ?: 48_000
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(cm * 1.1f), verticalAlignment = Alignment.CenterVertically) {
            Glass(note ?: s.status, cm, if (note != null) ConsoleInk.text else if (s.enabled && !s.pure) HardwareColors.amber else ConsoleInk.dim, modifier = Modifier.padding(start = cm * 0.3f).weight(1f), weight = FontWeight.Medium)
            MotionKey(cm, motion.active)
            if (view != ConsoleView.MONITOR) {
                SoftKey("FFT $size", "Samples in one spectrum", cm) { DesktopConsole.fftSize.value = SpectrumAnalyser.SIZES.let { it[(it.indexOf(size) + 1) % it.size] } }
                SoftKey("AVG ${averaging.label}", "Averaging of the spectrum", cm) { DesktopConsole.averaging.value = SignalAveraging.entries.let { it[(averaging.ordinal + 1) % it.size] } }
                SoftKey(channel.label, "Channels of the spectrum", cm) { DesktopConsole.channel.value = SignalChannel.entries.let { it[(channel.ordinal + 1) % it.size] } }
                SoftKey("BEFORE/AFTER", "Show the spectrum before the equalizer too", cm, compare) { DesktopConsole.compare.value = !compare }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (view) {
                ConsoleView.MONITOR -> MonitorView(s, cm, meters, pipeline, playing)
                ConsoleView.ANALYZER -> Spectrum(cm, meters, large = true)
                ConsoleView.EQUALIZER -> {
                    Spectrum(cm, meters, large = false)
                    val tuning = s.live ?: remember(s.mode) { DesktopEqualizerSettings.curve().let { ParametricTuning(curveFilters(it), it.preampDb.toDouble(), preventClipping = false) } }
                    val graphic = s.mode == DesktopEqualizerMode.GRAPHIC
                    CompositionLocalProvider(LocalDesktopInk provides DesktopInk(ink = ConsoleInk.text, secondary = ConsoleInk.dim)) {
                        ResponseGraph(tuning, rate, s.chosen, { DesktopConsole.chosen.value = it }, Modifier.fillMaxSize().alpha(if (s.enabled && !s.pure) 1f else 0.4f), points = s.turnable) { filter, done ->
                            // A graphic band stays on its frequency and its width: only its gain follows the hand.
                            DesktopConsole.change(done) { now -> now.copy(filters = now.filters.map { if (it.id != filter.id) it else if (graphic) it.copy(gainDb = filter.gainDb) else filter }) }
                        }
                    }
                }
            }
            if (view != ConsoleView.MONITOR && !meters.hearing) Glass(silence(playing, pipeline), cm, ConsoleInk.dim, 0.5f, Modifier.align(Alignment.TopEnd).padding(cm * 0.3f))
        }
        Row(Modifier.fillMaxWidth().height(cm * 0.95f).padding(horizontal = cm * 0.3f), Arrangement.spacedBy(cm * 0.8f), Alignment.CenterVertically) {
            when (view) {
                ConsoleView.EQUALIZER -> {
                    Glass("— CALCULATED AT ${DesktopStreamFormat.rateText(rate).uppercase()}", cm, size = 0.45f)
                    Glass("- - PREAMP", cm, size = 0.45f)
                    Legend(cm, compare)
                }
                ConsoleView.ANALYZER -> Legend(cm, compare)
                ConsoleView.MONITOR -> Glass("Loud peaks are caught by Brio's limiter at ${"%.1f".format(dbfs(com.music.bitchord.playback.PeakLimiter.CEILING))} dBFS while filters play", cm, ConsoleInk.dim, 0.45f)
            }
        }
    }
}

@Composable
private fun Legend(cm: Dp, compare: Boolean) {
    Glass("■ MEASURED AFTER EFFECTS", cm, HardwareColors.amber, 0.45f)
    if (compare) Glass("— MEASURED $TAP_BEFORE", cm, ConsoleInk.before, 0.45f)
}

private fun silence(playing: Boolean, pipeline: DesktopAudioPipeline) = when {
    pipeline.dop && playing -> "DSD BITS: NOTHING TO MEASURE"
    playing -> "WAITING FOR SIGNAL"
    else -> "NOTHING IS PLAYING"
}

/** Measured spectra in dBFS, their own scale on the right: they share nothing with the curve but the frequencies. */
@Composable
private fun Spectrum(cm: Dp, meters: ConsoleMeters, large: Boolean) {
    val measurer = rememberTextMeasurer()
    val style = TextStyle(color = ConsoleInk.dim, fontSize = type(cm, 0.42f))
    Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Measured spectrum" }) {
        fun y(db: Float) = size.height * (db / SpectrumAnalyser.FLOOR_DB).coerceIn(0f, 1f)
        fun line(points: FloatArray) = Path().apply { points.forEachIndexed { i, db -> (i * size.width / (points.size - 1)).let { x -> if (i == 0) moveTo(x, y(db)) else lineTo(x, y(db)) } } }
        for (db in -80..-20 step 20) {
            if (large) drawLine(ConsoleInk.text.copy(alpha = 0.08f), Offset(0f, y(db.toFloat())), Offset(size.width, y(db.toFloat())))
            val label = measurer.measure("$db", style)
            drawText(label, topLeft = Offset(size.width - label.size.width - 4, y(db.toFloat()) - label.size.height / 2))
        }
        if (large) for (hz in listOf(20.0, 50.0, 100.0, 200.0, 500.0, 1_000.0, 2_000.0, 5_000.0, 10_000.0)) {
            val x = across(hz) * size.width
            drawLine(ConsoleInk.text.copy(alpha = 0.08f), Offset(x, 0f), Offset(x, size.height))
            val label = measurer.measure(bandName(hz), style)
            drawText(label, topLeft = Offset(x + 4, size.height - label.size.height - 2))
        }
        meters.after?.let {
            val path = line(it)
            drawPath(path, HardwareColors.amber.copy(alpha = if (large) 0.95f else 0.45f), style = Stroke((if (large) 1.5f else 1f).dp.toPx()))
            path.lineTo(size.width, size.height); path.lineTo(0f, size.height); path.close()
            drawPath(path, HardwareColors.amber.copy(alpha = if (large) 0.16f else 0.10f))
        }
        meters.before?.let { drawPath(line(it), ConsoleInk.before.copy(alpha = if (large) 0.9f else 0.5f), style = Stroke(1.dp.toPx())) }
    }
}

/** A level bar from -60 dBFS to full scale, with the held peak on it. */
private fun DrawScope.levelBar(top: Float, height: Float, level: Float, held: Float) {
    fun x(db: Float) = size.width * ((db + 60) / 60).coerceIn(0f, 1f)
    drawRect(ConsoleInk.text.copy(alpha = 0.10f), Offset(0f, top), Size(size.width, height))
    drawRect(HardwareColors.amber, Offset(0f, top), Size(x(minOf(level, -3f)), height))
    if (level > -3f) drawRect(ConsoleInk.warn, Offset(x(-3f), top), Size(x(level) - x(-3f), height))
    if (held > -60f) drawRect(if (held > -3f) ConsoleInk.warn else ConsoleInk.text, Offset((x(held) - 2f).coerceAtLeast(0f), top), Size(2f, height))
}

private fun level(db: Float) = if (db <= -119f) "—" else "%.1f".format(java.util.Locale.ROOT, db)

@Composable
private fun PeakDisplay(cm: Dp, meters: ConsoleMeters, pipeline: DesktopAudioPipeline, playing: Boolean) = Column(
    Modifier.fillMaxSize().clickable(role = Role.Button, onClickLabel = "Let the held peaks go") { meters.letGo = true }.pointerHoverIcon(PointerIcon.Hand).padding(cm * 0.25f),
    Arrangement.SpaceBetween,
) {
    val peaks = meters.peaksAfter
    Row(Modifier.fillMaxWidth()) {
        Glass("PEAK dBFS", cm, HardwareColors.amber, 0.5f, Modifier.weight(1f), FontWeight.Medium)
        Glass(if (meters.hearing) "MEASURED" else silence(playing, pipeline), cm, ConsoleInk.dim, 0.42f)
    }
    listOf(Triple("L", peaks.left, peaks.heldLeft), Triple("R", peaks.right, peaks.heldRight)).forEach { (name, now, held) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Glass(name, cm, ConsoleInk.dim, 0.5f, Modifier.width(cm * 0.8f))
            Canvas(Modifier.weight(1f).height(cm * 0.45f)) { levelBar(0f, size.height, now, held) }
            Glass(level(held), cm, if (held >= 0f) ConsoleInk.warn else ConsoleInk.text, 0.56f, Modifier.width(cm * 2.2f).padding(start = cm * 0.4f))
        }
    }
    Line("HEADROOM", peaks.headroomDb?.let { "%.1f dB".format(java.util.Locale.ROOT, it) } ?: "—", cm)
    Line("CLIPPING", if (peaks.atFullScale > 0) "${peaks.atFullScale} samples at full scale" else if (peaks.headroomDb != null) "None" else "—", cm, color = if (peaks.atFullScale > 0) ConsoleInk.warn else ConsoleInk.text)
}

@Composable
private fun PipelineDisplay(cm: Dp, pipeline: DesktopAudioPipeline) = Column(
    Modifier.fillMaxSize().clickable(role = Role.Button, onClickLabel = "Open the audio pipeline") { DesktopWindowVisibility.show(); DesktopConsole.openPipeline() }.pointerHoverIcon(PointerIcon.Hand).padding(cm * 0.25f),
    Arrangement.SpaceBetween,
) {
    val source = pipeline.sourceFormat
    val measured = pipeline.measuredPcm
    fun khz(hz: Int?) = hz?.takeIf { it > 0 }?.let { DesktopStreamFormat.rateText(it).removeSuffix(" kHz") }
    // As it is written on hi-fi: 44.1/16 is 44.1 kHz and 16 bits.
    fun format(hz: Int?, bits: Int?) = khz(hz)?.let { if (bits != null && bits > 0) "$it/$bits" else "$it kHz" }
    fun channels(n: Int?) = when (n) { null -> null; 1 -> "mono"; else -> "${n}ch" }
    fun line(vararg parts: String?) = parts.filterNotNull().joinToString(" ").ifEmpty { "—" }
    Line("SOURCE", line(source?.codec?.let { DesktopStreamFormat(codec = it).codecLabel }, format(source?.sampleRateHz, source?.bitDepth), channels(source?.channels)), cm, "REPORTED".takeIf { source != null })
    Line("DECODER", line(pipeline.decoderLabel, format(pipeline.decodedSampleRateHz, measured?.bitDepth), channels(pipeline.decodedChannels)), cm, "MEASURED".takeIf { measured != null })
    if (pipeline.resampling || pipeline.windowsResampling) Line("RESAMPLE", line("${khz(pipeline.decodedSampleRateHz) ?: "?"} → ${khz(if (pipeline.windowsResampling) pipeline.device?.sampleRateHz else pipeline.outputSampleRateHz) ?: "?"} kHz", if (pipeline.windowsResampling) "by Windows" else "by Brio"), cm)
    val stages = pipeline.processing()
    Line("DSP", if (pipeline.outputApi == null) "—" else if (stages.isEmpty()) "None" else stages.first() + if (stages.size > 1) " +${stages.size - 1}" else "", cm)
    Line("OUTPUT", if (pipeline.outputApi == null) "—" else line(if (pipeline.dop) "DoP" else "PCM", format(pipeline.device?.sampleRateHz ?: pipeline.outputSampleRateHz, pipeline.device?.bits)), cm, "REPORTED".takeIf { pipeline.device != null })
    Line("RESULT", when (val it = pipeline.bitPerfect) { null -> "—"; "Yes" -> "Bit-perfect"; "Not verified" -> "Bit-perfect not verified"; else -> "Not bit-perfect" }, cm)
}

@Composable
private fun OutputDisplay(s: ConsoleSettings, cm: Dp, pipeline: DesktopAudioPipeline) = Column(Modifier.fillMaxSize().padding(cm * 0.25f), Arrangement.SpaceBetween) {
    val saved by DesktopEqualizerSettings.savedTunings.collectAsState()
    val profiles by DesktopListeningProfiles.all.collectAsState()
    // Comparing every setting is not for each step of a fader on its way.
    val profile by produceState<String?>(null, s.mode, s.enabled, s.pure, s.graphic, s.tuning, profiles, pipeline.device) {
        delay(300)
        val now = DesktopListeningProfiles.now()
        value = profiles.firstOrNull { it.sound.matches(now) }?.let { listOfNotNull(it.name, it.deviceName?.let { d -> "for $d" }).joinToString(" ") }
    }
    val live = s.live
    Line("PRESET", when {
        live == null -> if (s.mode == DesktopEqualizerMode.DYNAMIC) "Dynamic" else "Manual"
        else -> presetTitle(live, saved)
    }, cm, color = HardwareColors.amber)
    Line("PROFILE", profile ?: "None in use", cm)
    Line("DEVICE", pipeline.deviceName ?: DesktopAudioDevices.label(), cm)
    Line("FORMAT", pipeline.device?.let { "${DesktopStreamFormat.rateText(it.sampleRateHz)} · ${it.bits}-bit" + if (it.isFloat) " float" else "" } ?: "—", cm, "REPORTED".takeIf { pipeline.device != null })
    Line("MODE", when {
        pipeline.outputApi == null -> "—"
        pipeline.device?.exclusive == true -> "Exclusive"
        pipeline.exclusiveRefusal != null -> "Shared, Exclusive refused"
        else -> "Shared"
    }, cm)
}

@Composable
private fun SelectedDisplay(s: ConsoleSettings, cm: Dp) = Column(Modifier.fillMaxSize().padding(cm * 0.25f), Arrangement.SpaceBetween) {
    val filter = s.filter
    if (filter == null) {
        Glass("SELECTED FILTER", cm, HardwareColors.amber, 0.5f, weight = FontWeight.Medium)
        Glass(when {
            s.pure -> "Pure Mode is on"
            s.live == null -> "Press Graphic or Parametric"
            s.live.filters.isEmpty() -> "Press Add for the first filter"
            else -> "Choose a point or a fader"
        }, cm, ConsoleInk.dim)
        Spacer(Modifier.height(cm))
        return@Column
    }
    val graphic = s.mode == DesktopEqualizerMode.GRAPHIC
    val number = s.live!!.filters.indexOf(filter) + 1
    Row(Modifier.fillMaxWidth()) {
        Glass("${if (graphic) "BAND" else "FILTER"} $number · ${filter.kind.label.uppercase()}", cm, HardwareColors.amber, 0.5f, Modifier.weight(1f), FontWeight.Medium)
        Glass(if (graphic && filter.gainDb == 0.0) "FLAT" else if (filter.enabled) "ON" else "OFF", cm, if (filter.enabled) ConsoleInk.text else ConsoleInk.dim, 0.5f)
    }
    Row(Modifier.fillMaxWidth()) {
        listOf("FREQUENCY" to hertz(filter.hz), "GAIN" to if (filter.kind.hasGain) "${signedDb(filter.gainDb)} dB" else "—", "Q" to "%.2f".format(java.util.Locale.ROOT, filter.q)).forEach { (name, value) ->
            Column(Modifier.weight(1f)) {
                Glass(value, cm, size = 0.72f, weight = FontWeight.Medium)
                Glass(name, cm, ConsoleInk.dim, 0.45f)
            }
        }
    }
    Glass(
        s.live.let { if (it.preventClipping) "PREAMP ${signedDb(it.preampDb)}, WITH HEADROOM ${signedDb(it.effectivePreampDb())} dB" else "PREAMP ${signedDb(it.preampDb)} dB, NO HEADROOM" },
        cm, ConsoleInk.dim, 0.45f,
    )
}

@Composable
private fun PlayingDisplay(cm: Dp, link: DesktopMiniPlayer.Link?) {
    val state = link?.playback?.collectAsState()?.value
    val song = state?.song
    if (song == null) {
        Box(Modifier.fillMaxSize(), Alignment.Center) { Glass("Nothing is playing", cm, ConsoleInk.dim, 0.7f) }
        return
    }
    var scrub by remember(song.videoId) { mutableStateOf<Float?>(null) }
    val duration = state.durationMs
    val frame = PlayerArtworkFrame(
        trackKey = song.videoId, previousKey = null, nextKey = null, title = song.title, artist = song.artist, artwork = null, accent = HardwareColors.amber,
        playing = state.isPlaying, durationMs = duration,
        shown = { scrub ?: if (duration > 0) (state.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f },
        onScrub = { scrub = it }, onFinish = { scrub?.let { if (duration > 0) link.controls.seek((it * duration).toLong()) }; scrub = null }, onCancel = { scrub = null },
        reducedMotion = LocalReduceMotion.current, preview = false,
    )
    Row(Modifier.fillMaxSize().padding(cm * 0.2f), verticalAlignment = Alignment.CenterVertically) {
        DesktopArtwork(song.thumbnailUrl, Modifier.size(cm * 3f).clip(RoundedCornerShape(cm * 0.2f)), px = 160)
        Column(Modifier.padding(start = cm * 0.7f).weight(1f)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Glass(song.title, cm, size = 0.86f, weight = FontWeight.SemiBold)
                    Glass(song.artist, cm, ConsoleInk.dim, 0.66f)
                }
                CompositionLocalProvider(LocalContentColor provides ConsoleInk.text) { PlaybackQualityLabel(song, state.isLoading, compact = true) }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Glass(minutes(state.positionMs), cm, ConsoleInk.dim, 0.56f)
                PlayerArtworkSeekTrack(frame, Modifier.weight(1f).padding(horizontal = cm * 0.6f).height(cm * 1.1f))
                Glass(minutes(duration), cm, ConsoleInk.dim, 0.56f)
            }
        }
    }
}

private fun minutes(ms: Long) = (ms.coerceAtLeast(0) / 1000).let { "%d:%02d".format(it / 60, it % 60) }

/** Before and after side by side: what the equalizer and the effects made of the level. */
@Composable
private fun MonitorView(s: ConsoleSettings, cm: Dp, meters: ConsoleMeters, pipeline: DesktopAudioPipeline, playing: Boolean) = Column(Modifier.fillMaxSize().padding(horizontal = cm * 0.5f), Arrangement.SpaceEvenly) {
    if (!meters.hearing) Glass(silence(playing, pipeline), cm, ConsoleInk.dim)
    listOf(Triple(TAP_BEFORE, meters.peaksBefore, ConsoleInk.before), Triple(TAP_AFTER, meters.peaksAfter, HardwareColors.amber)).forEach { (name, peaks, color) ->
        Column(verticalArrangement = Arrangement.spacedBy(cm * 0.25f)) {
            Row(Modifier.fillMaxWidth()) {
                Glass(name, cm, color, 0.5f, Modifier.weight(1f), FontWeight.Medium)
                Glass("RMS ${level(peaks.rmsLeft)} / ${level(peaks.rmsRight)}   PEAK ${level(peaks.heldLeft)} / ${level(peaks.heldRight)} dBFS", cm, size = 0.5f)
            }
            Canvas(Modifier.fillMaxWidth().height(cm * 1.3f)) {
                levelBar(0f, size.height * 0.42f, peaks.left, peaks.heldLeft)
                levelBar(size.height * 0.58f, size.height * 0.42f, peaks.right, peaks.heldRight)
            }
            Glass(if (peaks.atFullScale > 0) "${peaks.atFullScale} samples at full scale" else peaks.headroomDb?.let { "Headroom %.1f dB".format(java.util.Locale.ROOT, it) } ?: "—", cm, if (peaks.atFullScale > 0) ConsoleInk.warn else ConsoleInk.dim, 0.5f)
        }
    }
    val change = meters.peaksAfter.rmsLeft - meters.peaksBefore.rmsLeft
    val both = meters.peaksAfter.rmsLeft > -119f && meters.peaksBefore.rmsLeft > -119f
    Line("CHANGE", if (both) "${signedDb(change.toDouble())} dB on the left, ${signedDb((meters.peaksAfter.rmsRight - meters.peaksBefore.rmsRight).toDouble())} dB on the right" else "—", cm)
}
