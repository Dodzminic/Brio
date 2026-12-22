package com.music.bitchord.desktop

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.toSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.draw.drawWithContent
import kotlin.math.abs
import kotlinx.coroutines.flow.update
import com.music.bitchord.ui.components.rememberPacedLoop
import com.music.bitchord.ui.components.brioVerticalScroll
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import com.music.bitchord.ui.player.AudioQualityIcon
import com.music.bitchord.ui.player.QualityForm
import com.music.bitchord.desktop.refined.DialogAction
import com.music.bitchord.ui.player.qualityForm
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import com.music.bitchord.ui.components.LocalReduceMotion
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The signal chain behind what is playing, stage by stage: the stream that arrived, the decoder,
 * whether anything is being resampled, the processing on top, and the device it lands on.
 *
 * Android opens the same readout from the quality badge — see its `AudioPipelineDialog`.
 */
@Composable
internal fun DesktopAudioPipelineDialog(
    format: DesktopStreamFormat?,
    sourceName: String?,
    pipeline: DesktopAudioPipeline,
    onDismiss: () -> Unit,
) {
    WatchPipeline()
    // A low window draws the whole panel a little smaller, so all of it stays in view.
    val density = LocalDensity.current
    val room = LocalWindowInfo.current.containerSize.height / density.density
    val fit = if (room <= 0f) 1f else (room / PIPELINE_ROOM).coerceIn(0.8f, 1f)
    DesktopDialogPanel(onDismiss = onDismiss, maxWidth = 1080) {
        val body = desktopPanelBody(cardMax = 960.dp)
        CompositionLocalProvider(LocalDensity provides Density(density.density * fit, density.fontScale)) {
        // Fits without scrolling side by side; a window too narrow for that still scrolls.
        Column(body.brioVerticalScroll().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 18.dp)) {
            Row(Modifier.fillMaxWidth().padding(end = 40.dp, bottom = 10.dp).heightIn(min = 38.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    DesktopStrings["audio_pipeline", "Audio pipeline"],
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                if (pipeline.outputApi != null) DesktopAudioPages.open?.let { open ->
                    DialogAction("Audio analysis", { onDismiss(); open(DesktopSettingsPage.ANALYSIS) })
                    DialogAction("Device information", { onDismiss(); open(DesktopSettingsPage.DEVICE_INFO) })
                }
            }
            val score = pipeline.score()
            val tone = scoreColor(score).onPanel()
            PathSummary(pipeline, score, tone)
            Spacer(Modifier.height(16.dp))
            // The engine's own copy, so Source and Decoder cannot disagree while an upgrade lands.
            val source = pipeline.sourceFormat ?: format
            val stages = listOf(
            Stage(DesktopStrings["pipeline_source", "Source"], Icons.Rounded.CloudDownload) {
                PipelineRow(DesktopStrings["source", "Source"], sourceName)
                PipelineRow(
                    DesktopStrings["pipeline_format", "Format"],
                    source?.codecLabel?.let { name -> if (source.isLossless) "$name · Lossless" else "$name · Lossy" },
                    // What the source is, not a verdict on the output: that is the panel above's.
                    quality = source?.nerdSnapshot(null)?.qualityForm(),
                )
                PipelineRow(DesktopStrings["pipeline_bitrate", "Bitrate"], source?.kbps?.let { "$it kbps" })
                PipelineRow(DesktopStrings["pipeline_sample_rate", "Sample rate"], source?.sampleRateHz?.let(DesktopStreamFormat::rateText))
                PipelineRow(DesktopStrings["pipeline_bit_depth", "Bit depth"], source?.bitDepth?.let { "$it-bit" })
                PipelineRow(DesktopStrings["pipeline_channels", "Channels"], channelLabel(source?.channels))
            },
            Stage(DesktopStrings["pipeline_decoder", "Decoder"], Icons.Rounded.Memory) {
                PipelineRow(DesktopStrings["pipeline_decoder_name", "Decoder"], pipeline.decoderLabel?.let { "FFmpeg · $it" })
                PipelineRow("Decoded to", pipeline.decodedSampleRateHz?.let { "32-bit float · ${DesktopStreamFormat.rateText(it)}" })
                PipelineRow(DesktopStrings["pipeline_channels", "Channels"], channelLabel(pipeline.decodedChannels))
                if (pipeline.isDsd) PipelineRow("DSD", "Converted to PCM")
            },
            Stage("Digital processing", Icons.Rounded.Equalizer) {
                if (pipeline.pureMode) PipelineRow("Pure Mode", DesktopStrings["on", "On"])
                if (pipeline.processing().isEmpty()) PipelineRow("Effects", "None")
                if (pipeline.equalizerEnabled) {
                    val preamp = pipeline.equalizerPreampDb?.takeIf { kotlin.math.abs(it) >= 0.05f }?.let { " · preamp %+.1f dB".format(it) }.orEmpty()
                    val kind = when (val n = pipeline.parametricFilters) {
                        0 -> DesktopStrings["on", "On"]
                        1 -> "Parametric, 1 filter"
                        else -> "Parametric, $n filters"
                    }
                    PipelineRow(DesktopStrings["equalizer", "Equalizer"], kind + preamp)
                    PipelineRow("Peak limiter", "Ready, in case a boost would clip")
                }
                if (pipeline.balanceChanged) PipelineRow(DesktopStrings["equalizer_balance", "Balance"], "Adjusted")
                PipelineRow("Crossfeed", pipeline.crossfeed)
                PipelineRow("Impulse response", pipeline.impulseResponse)
                if (pipeline.spatialAudio) PipelineRow(DesktopStrings["spatial_audio", "Spatial audio"], DesktopStrings["on", "On"])
                PipelineRow(DesktopStrings["d_volume_leveling", "Volume leveling"], pipeline.levelingDb?.let { "%+.1f dB".format(it) })
                if (pipeline.skipSilence) PipelineRow(DesktopStrings["skip_silence", "Skip silence"], DesktopStrings["on", "On"])
                if (pipeline.speedChanged) PipelineRow(DesktopStrings["playback_speed", "Playback speed"], "Changed")
                if (pipeline.mixing) PipelineRow("Transition", "Two songs are being mixed")
                if (pipeline.appVolume != 1f) {
                    val db = DesktopPureMode.db(pipeline.appVolume).takeIf { it.isFinite() }?.let { " (%.1f dB)".format(it) }.orEmpty()
                    PipelineRow("Brio's volume", "${(pipeline.appVolume * 100).roundToInt()}%$db")
                }
            },
            Stage("Sample rate conversion", Icons.Rounded.GraphicEq) {
                val decoded = pipeline.decodedSampleRateHz?.let(DesktopStreamFormat::rateText)
                val sent = pipeline.outputSampleRateHz?.let(DesktopStreamFormat::rateText)
                PipelineRow("In Brio", if (pipeline.resampling) "$decoded → $sent" else DesktopStrings["d_no_rate_change", "No rate change"])
                PipelineRow(
                    "In Windows",
                    when {
                        pipeline.device?.exclusive == true -> "Bypassed"
                        pipeline.windowsResampling -> "$sent → ${pipeline.device?.sampleRateHz?.let(DesktopStreamFormat::rateText)}"
                        pipeline.device != null -> DesktopStrings["d_no_rate_change", "No rate change"]
                        else -> "Unknown"
                    },
                )
            },
            Stage("Output backend", Icons.Rounded.Tune) {
                PipelineRow(DesktopStrings["pipeline_output_api", "Output API"], pipeline.outputApi ?: "Nothing is playing")
                PipelineRow("Exclusive refused", pipeline.exclusiveRefusal?.reason)
                PipelineRow(DesktopStrings["pipeline_pcm_format", "PCM format"], pipeline.pcmLabel)
                PipelineRow(DesktopStrings["pipeline_sample_rate", "Sample rate"], pipeline.outputSampleRateHz?.let(DesktopStreamFormat::rateText))
                PipelineRow(DesktopStrings["pipeline_channels", "Channels"], channelLabel(pipeline.outputChannels))
                PipelineRow(DesktopStrings["pipeline_buffers", "Buffer"], pipeline.bufferMillis?.let { "$it ms" })
            },
            Stage("Audio device", Icons.Rounded.Speaker) {
                PipelineRow(DesktopStrings["pipeline_device_name", "Device"], pipeline.deviceName)
                PipelineRow("Connection", connectionName(pipeline.deviceBus))
                PipelineRow(
                    if (pipeline.device?.exclusive == true) "Receives" else DesktopStrings["pipeline_device_format", "Windows format"],
                    pipeline.device?.let { "${if (it.isFloat) "32-bit float" else "${it.bits}-bit"} · ${DesktopStreamFormat.rateText(it.sampleRateHz)}" },
                )
                // Filters, volume or oversampling inside a DAC cannot be seen from the computer.
                PipelineRow("Inside the device", "Unknown")
            },
            )
            PipelineFlow(stages, tone)
        }
        }
    }
}

/** One measurement. Nothing the engine cannot answer is listed at all, rather than shown as "—". */
@Composable
private fun PipelineRow(label: String, value: String?, quality: QualityForm? = null) {
    if (value.isNullOrBlank()) return
    val off = value == DesktopStrings["off", "Off"]
    val good = value == DesktopStrings["d_no_rate_change", "No rate change"]
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The label keeps its room: a long value used to squeeze it to one character per line.
        Text(
            label,
            color = DesktopSecondary,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(0.9f),
        )
        Spacer(Modifier.width(12.dp))
        Row(Modifier.weight(1.1f), Arrangement.End, Alignment.CenterVertically) {
        if (quality != null && quality != QualityForm.ATMOS) {
            AudioQualityIcon(quality, DesktopSecondary, height = 16.dp)
            Spacer(Modifier.width(8.dp))
        }
        if (good) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(GOOD_GREEN))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            value,
            color = when {
                off -> PanelInk.copy(alpha = 0.42f)
                good -> GOOD_GREEN.onPanel()
                else -> PanelInk
            },
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (off) FontWeight.Normal else FontWeight.SemiBold,
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        }
    }
}

/** Green at the top, then lime, amber and red as the score falls; grey with nothing playing. */
private fun scoreColor(score: Int?): Color = when {
    score == null -> Color(0xFFB8BEC8)
    score >= 95 -> GOOD_GREEN
    score >= 80 -> Color(0xFFA3E635)
    score >= 60 -> Color(0xFFFBBF24)
    else -> Color(0xFFF87171)
}

private val GOOD_GREEN = Color(0xFF4ADE80)

/** The height, in dp, the side-by-side panel needs with room round it. */
private const val PIPELINE_ROOM = 730f

/** Strong ease-out: quick to answer, soft to land. */
private val EaseOutStrong = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

private fun mutableFloatOf(value: Float): State<Float> = androidx.compose.runtime.mutableFloatStateOf(value)

private fun channelLabel(channels: Int?): String? = when (channels) {
    null -> null
    1 -> DesktopStrings["mono", "Mono"]
    2 -> DesktopStrings["stereo", "Stereo"]
    else -> "$channels ch"
}

/**
 * The way the sound takes: where each stage's card sits, the one line through all of them, and the
 * clock its pulses run on. Side by side the line goes from card to card, and from under the last of
 * a row round an elbow to above the first of the next; in one column it goes straight down.
 */
private class SignalRoute(val flow: State<Float>, private val head: Float, private val corner: Float) {
    var root: LayoutCoordinates? = null
    val cards = mutableStateMapOf<Int, Rect>()

    class Way(val measure: PathMeasure, val length: Float, val outside: Path, val ports: List<Offset>, /** Where along the line each card is, from in to out. */ val inside: List<ClosedFloatingPointRange<Float>>)

    val way: Way? by derivedStateOf {
        val at = cards.toSortedMap().values.toList()
        if (at.size < 2) return@derivedStateOf null
        val path = Path()
        val ports = mutableListOf<Offset>()
        val inside = mutableListOf<ClosedFloatingPointRange<Float>>()
        fun soFar() = PathMeasure().apply { setPath(path, false) }.length
        path.moveTo(at.first().left + corner, at.first().top + head)
        var entered = 0f
        at.zipWithNext().forEach { (a, b) ->
            val from: Offset
            val to: Offset
            if (b.left >= a.right) {
                from = Offset(a.right, a.top + head)
                to = Offset(b.left, a.top + head)
                path.lineTo(from.x, from.y)
                inside += entered..soFar()
            } else {
                from = Offset(a.center.x, a.bottom)
                to = Offset(b.center.x, b.top)
                path.lineTo(from.x, from.y)
                inside += entered..soFar()
                if (abs(from.x - to.x) > 1f) {
                    val middle = (from.y + to.y) / 2f
                    val turn = minOf(corner, middle - from.y)
                    val side = if (to.x < from.x) -turn else turn
                    path.lineTo(from.x, middle - turn)
                    path.quadraticTo(from.x, middle, from.x + side, middle)
                    path.lineTo(to.x - side, middle)
                    path.quadraticTo(to.x, middle, to.x, middle + turn)
                }
            }
            path.lineTo(to.x, to.y)
            ports += from
            ports += to
            entered = soFar()
        }
        path.lineTo(at.last().right - corner, at.last().top + head)
        val measure = PathMeasure().apply { setPath(path, false) }
        inside += entered..measure.length
        Way(measure, measure.length, Path().apply { at.forEach(::addRect) }, ports, inside)
    }

    /** The two pulses, half a lap apart, by how far along the line they are; none when still. */
    fun heads(way: Way): List<Float> {
        val phase = flow.value
        return if (phase < 0f) emptyList() else listOf(phase * way.length, (phase + 0.5f) % 1f * way.length)
    }

    /** How lit card [index] is, 0 to 1, as a pulse passes through it. */
    fun glow(index: Int): Float {
        val way = way ?: return 0f
        val card = way.inside.getOrNull(index) ?: return 0f
        val middle = (card.start + card.endInclusive) / 2f
        val reach = (card.endInclusive - card.start) / 2f + corner * 3f
        return heads(way).maxOf0 { 1f - abs(it - middle) / reach }
    }

    private inline fun List<Float>.maxOf0(of: (Float) -> Float): Float = maxOfOrNull(of)?.coerceAtLeast(0f) ?: 0f
}

/** Draws [route]'s line between the cards, growing with [reveal], and the pulses running along it. */
private fun Modifier.signalRoute(route: SignalRoute, color: Color, reveal: () -> Float): Modifier {
    val piece = Path()
    return onPlaced { route.root = it }.drawWithContent {
        val way = route.way
        if (way != null) clipPath(way.outside, ClipOp.Difference) {
            fun stretch(from: Float, to: Float, tint: Color, width: Float) {
                if (to <= 0f || from >= way.length) return
                piece.reset()
                way.measure.getSegment(from.coerceAtLeast(0f), to.coerceAtMost(way.length), piece, true)
                drawPath(piece, tint, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            val shown = way.length * reveal()
            stretch(0f, shown, color.copy(alpha = 0.08f), 7.dp.toPx())
            stretch(0f, shown, color.copy(alpha = 0.34f), 2.dp.toPx())
            val step = 14.dp.toPx()
            route.heads(way).forEach { at ->
                if (at > shown) return@forEach
                // A comet: a tail that fades out round the corners behind a bright head.
                for (n in TAIL_STEPS downTo 1) stretch(at - n * step, at - (n - 1) * step, color.copy(alpha = 0.9f * (1f - (n - 1f) / TAIL_STEPS)), 2.4.dp.toPx())
                val point = way.measure.getPosition(at)
                drawCircle(color.copy(alpha = 0.26f), 7.dp.toPx(), point)
                drawCircle(color, 3.4.dp.toPx(), point)
                drawCircle(Color.White.copy(alpha = 0.95f), 1.8.dp.toPx(), point)
            }
        }
        drawContent()
        // Where the line leaves one card and enters the next.
        way?.ports?.forEachIndexed { index, port ->
            val seen = (reveal() * way.ports.size - index).coerceIn(0f, 1f)
            drawCircle(color.copy(alpha = 0.22f * seen), 6.dp.toPx(), port)
            drawCircle(color.copy(alpha = seen), 3.dp.toPx(), port)
        }
    }
}

private const val TAIL_STEPS = 7

/** One stage of the way: its name and its readings on a card that lights up as the sound passes. */
@Composable
private fun PipelineStage(stage: Stage, index: Int, route: SignalRoute, tone: Color, modifier: Modifier) {
    val still = LocalReduceMotion.current
    val shown = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!still) {
            kotlinx.coroutines.delay(60L + index * 70L)
            shown.animateTo(1f, tween(320, easing = EaseOutStrong))
        }
    }
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            // Outside the arrival's own movement, so the line knows where the card will stand.
            .onGloballyPositioned { card -> route.root?.takeIf { it.isAttached }?.let { route.cards[index] = Rect(it.localPositionOf(card, Offset.Zero), card.size.toSize()) } }
            .graphicsLayer {
                alpha = shown.value
                translationY = (1f - shown.value) * 10.dp.toPx()
            }
            .desktopCardInset(shape)
            .drawBehind {
                val lit = route.glow(index)
                if (lit > 0f) {
                    val round = CornerRadius(14.dp.toPx())
                    drawRoundRect(tone.copy(alpha = 0.07f * lit), cornerRadius = round)
                    drawRoundRect(tone.copy(alpha = 0.55f * lit), cornerRadius = round, style = Stroke(2.dp.toPx()))
                }
            }
            .padding(top = 9.dp, bottom = 9.dp),
    ) {
        Row(Modifier.padding(horizontal = 12.dp).height(26.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(26.dp).clip(CircleShape).background(tone.copy(alpha = 0.14f)).border(1.dp, tone.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(stage.icon, null, tint = tone, modifier = Modifier.size(14.dp)) }
            Spacer(Modifier.width(10.dp))
            Text(
                stage.title.uppercase(),
                color = DesktopSecondary,
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(5.dp))
        stage.rows()
    }
}

private class Stage(val title: String, val icon: ImageVector, val rows: @Composable () -> Unit)

/** The stages three to a row where there is width for it, one under another where there is not. */
@Composable
private fun PipelineFlow(stages: List<Stage>, tone: Color) {
    val still = LocalReduceMotion.current
    val flow = if (still) remember { mutableFloatOf(-1f) } else rememberPacedLoop(5200)
    val reveal = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { if (!still) reveal.animateTo(1f, tween(1100, delayMillis = 160, easing = FastOutSlowInEasing)) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val across = if (maxWidth >= 720.dp) 3 else 1
        val density = LocalDensity.current
        val route = remember(flow, across, density) { with(density) { SignalRoute(flow, 22.dp.toPx(), 14.dp.toPx()) } }
        Column(Modifier.fillMaxWidth().signalRoute(route, tone) { reveal.value }) {
            stages.chunked(across).forEachIndexed { line, row ->
                if (line > 0) Spacer(Modifier.height(if (across > 1) 38.dp else 24.dp))
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(32.dp)) {
                    row.forEachIndexed { at, stage -> PipelineStage(stage, line * across + at, route, tone, Modifier.weight(1f).fillMaxHeight()) }
                }
            }
        }
    }
}

/** The score, the one sentence about the whole path, and every fact behind both. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PathSummary(pipeline: DesktopAudioPipeline, score: Int?, tone: Color) {
    val state = pipeline.state()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.radialGradient(listOf(tone.copy(alpha = 0.18f), tone.copy(alpha = 0.03f)), center = Offset(110f, 90f), radius = 720f))
            .border(1.dp, tone.copy(alpha = 0.24f), RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FidelityRing(score, tone)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "FIDELITY",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp),
                color = PanelInk.copy(alpha = 0.55f),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    state?.label ?: "Nothing is playing",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
                    color = PanelInk,
                )
                if (score == 100) Icon(Icons.Rounded.CheckCircle, null, tint = tone, modifier = Modifier.padding(start = 8.dp).size(18.dp))
            }
            Text(
                pipeline.stateDetail() ?: "Play a song to see the way its sound takes.",
                Modifier.padding(top = 2.dp), PanelInk.copy(alpha = 0.74f), style = MaterialTheme.typography.bodySmall,
            )
            val reasons = pipeline.reasons()
            if (reasons.isNotEmpty()) FlowRow(Modifier.padding(top = 7.dp), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) {
                reasons.forEach { reason ->
                    Row(
                        Modifier.clip(CircleShape).background(tone.copy(alpha = 0.10f)).border(0.5.dp, tone.copy(alpha = 0.32f), CircleShape).padding(horizontal = 10.dp, vertical = 3.dp),
                    ) {
                        Text(reason.text, style = MaterialTheme.typography.labelMedium, color = PanelInk.copy(alpha = 0.86f))
                        if (reason.points > 0) Text("−${reason.points}", Modifier.padding(start = 7.dp), tone, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }
            val lossy = if (pipeline.lossySource) " The source is lossy: a compressed copy, however exactly it is played." else ""
            Text(
                "How untouched the sound is on its way to your device, not how good the recording is.$lossy",
                Modifier.padding(top = 7.dp), PanelInk.copy(alpha = 0.58f), style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

/** The score on a ring: it counts up when the panel opens and then follows. */
@Composable
private fun FidelityRing(score: Int?, accent: Color) {
    val still = LocalReduceMotion.current
    val ink = PanelInk
    val target = (score ?: 0).toFloat()
    val animated = remember { Animatable(if (still) target else 0f) }
    LaunchedEffect(target) {
        if (still) animated.snapTo(target) else animated.animateTo(target, tween(900, easing = EaseOutStrong))
    }
    // A slow breath of light behind a proven 100; nothing for anything less.
    val glow = if (score == 100 && !still) {
        val breath = rememberPacedLoop(3600)
        remember(breath) { derivedStateOf { 0.55f + 0.45f * FastOutSlowInEasing.transform(1f - abs(1f - 2f * breath.value)) } }
    } else {
        remember { mutableFloatOf(0.75f) }
    }
    Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = 7.dp.toPx()
            val inset = stroke / 2f + 3.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)
            val radius = arcSize.width / 2f
            val centre = Offset(size.width / 2f, size.height / 2f)
            // Ticks every tenth of the way, lit up to the score.
            for (i in 0..10) {
                val angle = Math.toRadians(135.0 + 27.0 * i)
                val lit = i * 10 <= animated.value
                val outer = radius + stroke / 2f + 2.5.dp.toPx()
                val inner = outer - 2.5.dp.toPx()
                drawLine(
                    if (lit) accent.copy(alpha = 0.8f) else ink.copy(alpha = 0.16f),
                    Offset(centre.x + inner * cos(angle).toFloat(), centre.y + inner * sin(angle).toFloat()),
                    Offset(centre.x + outer * cos(angle).toFloat(), centre.y + outer * sin(angle).toFloat()),
                    strokeWidth = 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            drawArc(
                color = ink.copy(alpha = 0.10f), startAngle = 135f, sweepAngle = 270f,
                useCenter = false, topLeft = topLeft, size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            val sweep = 270f * (animated.value / 100f).coerceIn(0f, 1f)
            if (sweep > 0f) {
                drawArc(
                    color = accent.copy(alpha = 0.16f * glow.value), startAngle = 135f, sweepAngle = sweep,
                    useCenter = false, topLeft = topLeft, size = arcSize,
                    style = Stroke(width = stroke * 2.6f, cap = StrokeCap.Round),
                )
                // Brighter toward the end of the arc, so it reads as filling up.
                rotate(135f) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            0f to accent.copy(alpha = 0.45f),
                            (sweep / 360f).coerceAtLeast(0.01f) to accent,
                            1f to accent,
                            center = centre,
                        ),
                        startAngle = 0f, sweepAngle = sweep,
                        useCenter = false, topLeft = topLeft, size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                }
                val end = Math.toRadians(135.0 + sweep)
                val tip = Offset(centre.x + radius * cos(end).toFloat(), centre.y + radius * sin(end).toFloat())
                drawCircle(accent.copy(alpha = 0.35f * glow.value), radius = stroke * 1.1f, center = tip)
                drawCircle(Color.White, radius = stroke * 0.32f, center = tip)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (score == null) "–" else animated.value.roundToInt().toString(),
                style = MaterialTheme.typography.headlineMedium.copy(fontSize = 30.sp, fontWeight = FontWeight.W800),
                color = accent,
            )
            Text("/ 100", Modifier.offset(y = (-3).dp), ink.copy(alpha = 0.5f), style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp))
        }
    }
}

/** How Windows reaches the device, in words; the raw name where it is not one of the usual ones. */
internal fun connectionName(bus: String?): String? = when {
    bus.isNullOrBlank() -> null
    bus.equals("USB", true) -> "USB"
    bus.startsWith("BTH", true) -> "Bluetooth"
    bus.equals("HDAUDIO", true) -> "Built-in sound chip or HDMI"
    bus.equals("ROOT", true) || bus.equals("SWD", true) -> "Software device"
    else -> bus
}

/** Keeps [DesktopPlayerHost.pipeline] fresh for as long as the caller is on screen. */
@Composable
internal fun WatchPipeline() {
    androidx.compose.runtime.DisposableEffect(Unit) {
        DesktopPlayerHost.pipelineViewers.update { it + 1 }
        onDispose { DesktopPlayerHost.pipelineViewers.update { it - 1 } }
    }
}
