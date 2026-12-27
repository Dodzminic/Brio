package com.music.bitchord.desktop

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.ui.graphics.lerp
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
            // The whole picture changes colour together, and softly.
            val tone by animateColorAsState(scoreColor(score).onPanel(), tween(700), label = "tone")
            PathSummary(pipeline, score, tone)
            Spacer(Modifier.height(16.dp))
            // The engine's own copy, so Source and Decoder cannot disagree while an upgrade lands.
            val source = pipeline.sourceFormat ?: format
            val stages = listOf(
            Stage(
                DesktopStrings["pipeline_source", "Source"], Icons.Rounded.CloudDownload,
                source?.codecLabel,
                // What the source is, not a verdict on the output: that is the panel above's.
                quality = source?.nerdSnapshot(null)?.qualityForm(),
            ) {
                PipelineRow(DesktopStrings["pipeline_format", "Format"], source?.codec?.let { if (it.equals("dst", true)) "Lossless (DST)" else if (source.isLossless) "Lossless" else "Lossy" })
                PipelineRow("Quality", joined(source?.bitDepth?.let { "$it-bit" }, source?.sampleRateHz?.let(com.music.bitchord.data.NerdStats::megahertzLabel) ?: rate(source?.sampleRateHz)))
                PipelineRow(DesktopStrings["pipeline_bitrate", "Bitrate"], source?.kbps?.let { "$it kbps" })
                PipelineRow(DesktopStrings["pipeline_channels", "Channels"], channelLabel(source?.channels))
                PipelineRow("From", sourceName)
            },
            Stage(
                DesktopStrings["pipeline_decoder", "Decoder"], Icons.Rounded.Memory,
                pipeline.decodedSampleRateHz?.let { if (pipeline.dop) "DSD, not decoded" else if (pipeline.isDsd) "DSD to PCM" else "32-bit float" },
            ) {
                PipelineRow(DesktopStrings["pipeline_decoder_name", "Decoder"], if (pipeline.dop) "Bypassed" else pipeline.decoderLabel?.let { "FFmpeg · $it" })
                PipelineRow(DesktopStrings["pipeline_sample_rate", "Sample rate"], rate(pipeline.decodedSampleRateHz))
                PipelineRow(DesktopStrings["pipeline_channels", "Channels"], channelLabel(pipeline.decodedChannels))
                if (pipeline.isDsd) PipelineRow("Conversion", if (pipeline.dop) "None, sent as DoP" else "DSD to PCM")
                pipeline.dsdNote?.takeIf { pipeline.isDsd }?.let {
                    Text("$it.", Modifier.padding(top = 2.dp), DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                }
            },
            Stage(
                "Digital processing", Icons.Rounded.Equalizer,
                when (val n = pipeline.processing().size) {
                    0 -> if (pipeline.outputApi == null) null else "No effects"
                    1 -> "1 change"
                    else -> "$n changes"
                },
            ) {
                if (pipeline.pureMode) PipelineRow("Pure Mode", DesktopStrings["on", "On"])
                if (pipeline.outputApi != null && pipeline.processing().isEmpty()) {
                    Text("Nothing in Brio is shaping the sound.", Modifier.padding(top = 2.dp), DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                }
                if (pipeline.equalizerEnabled) {
                    PipelineRow(
                        if (pipeline.toneControl) DesktopStrings["d_tone_control", "Tone control"] else DesktopStrings["equalizer", "Equalizer"],
                        if (pipeline.toneControl) toneText(DesktopEqualizerSettings.tone.collectAsState().value) else when (val n = pipeline.parametricFilters) {
                            0 -> DesktopStrings["on", "On"]
                            1 -> "Parametric, 1 filter"
                            else -> "Parametric, $n filters"
                        },
                    )
                    PipelineRow("Preamp", pipeline.equalizerPreampDb?.takeIf { abs(it) >= 0.05f }?.let { "%+.1f dB".format(it) })
                    // Only acts where a boost would clip.
                    PipelineRow("Peak limiter", "Standing by")
                }
                if (pipeline.balanceChanged) PipelineRow(DesktopStrings["equalizer_balance", "Balance"], "Adjusted")
                PipelineRow("Crossfeed", pipeline.crossfeed)
                PipelineRow("Impulse response", pipeline.impulseResponse)
                if (pipeline.spatialAudio) PipelineRow(DesktopStrings["spatial_audio", "Spatial audio"], DesktopStrings["on", "On"])
                PipelineRow(DesktopStrings["d_volume_leveling", "Volume leveling"], pipeline.levelingDb?.let { "%+.1f dB".format(it) })
                if (pipeline.skipSilence) PipelineRow(DesktopStrings["skip_silence", "Skip silence"], DesktopStrings["on", "On"])
                if (pipeline.speedChanged) PipelineRow(DesktopStrings["playback_speed", "Playback speed"], "Changed")
                if (pipeline.mixing) PipelineRow("Transition", "Mixing two songs")
                if (pipeline.appVolume != 1f) {
                    val db = DesktopPureMode.db(pipeline.appVolume).takeIf { it.isFinite() }?.let { " (%.1f dB)".format(it) }.orEmpty()
                    PipelineRow("Brio's volume", "${(pipeline.appVolume * 100).roundToInt()}%$db")
                }
            },
            run {
                val decoded = rate(pipeline.decodedSampleRateHz)
                val sent = rate(pipeline.outputSampleRateHz)
                val received = rate(pipeline.device?.sampleRateHz)
                Stage(
                    "Sample rate", Icons.Rounded.GraphicEq,
                    when {
                        pipeline.outputApi == null -> null
                        pipeline.resampling || pipeline.windowsResampling -> "$decoded → ${received ?: sent}"
                        pipeline.device == null -> "Unknown"
                        else -> DesktopStrings["d_no_rate_change", "No rate change"]
                    },
                ) {
                    if (pipeline.outputApi != null) {
                        PipelineRow("In Brio", if (pipeline.resampling) "$decoded → $sent" else "Unchanged")
                        PipelineRow(
                            "In Windows",
                            when {
                                pipeline.device?.exclusive == true -> "Bypassed"
                                pipeline.windowsResampling -> "$sent → $received"
                                pipeline.device != null -> "Unchanged"
                                else -> "Unknown"
                            },
                        )
                    }
                }
            },
            Stage("Output", Icons.Rounded.Tune, pipeline.outputApi?.substringBefore(" (")) {
                PipelineRow("Exclusive refused", pipeline.exclusiveRefusal?.reason)
                if (pipeline.outputApi != null) PipelineRow("Mode", if (pipeline.device?.exclusive == true) "Only Brio" else "Shared with other apps")
                // Whether an equalizer such as Equalizer APO is installed or working cannot be seen from here.
                if (pipeline.device != null) PipelineRow("System-wide effects", if (pipeline.device.exclusive) "Bypassed" else "May apply")
                PipelineRow(if (pipeline.dop) "Format" else DesktopStrings["pipeline_pcm_format", "PCM format"], joined(pipeline.pcmLabel, rate(pipeline.outputSampleRateHz)))
                PipelineRow(DesktopStrings["pipeline_channels", "Channels"], channelLabel(pipeline.outputChannels))
                PipelineRow("Bit-perfect", pipeline.bitPerfect)
                PipelineRow(DesktopStrings["pipeline_buffers", "Buffer"], pipeline.bufferMillis?.let { "$it ms" })
            },
            run {
                // "Speakers (Realtek(R) Audio)": what it is, and the adapter it hangs on.
                val name = pipeline.deviceName
                val adapter = name?.takeIf { " (" in it && it.endsWith(")") }?.substringAfter(" (")?.dropLast(1)
                Stage("Device", Icons.Rounded.Speaker, if (adapter == null) name else name.substringBefore(" (")) {
                    PipelineRow("Adapter", adapter)
                    PipelineRow("Connection", connectionName(pipeline.deviceBus))
                    PipelineRow(
                        if (pipeline.device?.exclusive == true) "Receives" else DesktopStrings["pipeline_device_format", "Windows format"],
                        pipeline.device?.let { joined(if (it.isFloat) "32-bit float" else "${it.bits}-bit", rate(it.sampleRateHz)) },
                    )
                    // Filters, volume or oversampling inside a DAC cannot be seen from the computer.
                    if (pipeline.outputApi != null) PipelineRow("Inside the device", "Unknown")
                }
            },
            )
            PipelineFlow(stages, tone)
        }
        }
    }
}

/** One measurement. Nothing the engine cannot answer is listed at all, rather than shown as "—". */
@Composable
private fun PipelineRow(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    val off = value == DesktopStrings["off", "Off"]
    val good = value == "Unchanged" || value == "Bypassed"
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.5.dp),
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
            fontWeight = if (off) FontWeight.Normal else FontWeight.Medium,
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

private fun rate(hz: Int?): String? = hz?.takeIf { it > 0 }?.let(DesktopStreamFormat::rateText)

private fun joined(vararg parts: String?): String? = parts.filterNotNull().joinToString(" · ").ifEmpty { null }

/**
 * The way the sound takes: where each stage's card sits, the one unbroken line through all their
 * icons, and the clock the light on it runs on. Side by side it goes from icon to icon, turns down
 * inside the last card of a row, sweeps back under it and drops into the first icon of the next; in
 * one column it goes straight down.
 */
private class SignalRoute(val flow: State<Float>, private val icon: Float, private val edge: Float, private val corner: Float) {
    var root: LayoutCoordinates? = null
    val cards = mutableStateMapOf<Int, Rect>()

    class Way(val measure: PathMeasure, val length: Float, /** Each icon's middle, and how far along the line it is. */ val icons: List<Pair<Offset, Float>>, val holes: Path)

    val way: Way? by derivedStateOf {
        val at = cards.toSortedMap().values.toList()
        if (at.size < 2) return@derivedStateOf null
        val middles = at.map { Offset(it.left + icon, it.top + icon) }
        val path = Path().apply { moveTo(middles.first().x, middles.first().y) }
        fun soFar() = PathMeasure().apply { setPath(path, false) }.length
        val along = mutableListOf(0f)
        for (n in 1 until at.size) {
            val from = middles[n - 1]
            val to = middles[n]
            val card = at[n - 1]
            if (to.y > from.y && to.x < from.x) {
                val side = card.right - edge
                val gutter = (card.bottom + at[n].top) / 2f
                val turn = minOf(corner, at[n].top - card.bottom)
                path.lineTo(side - corner, from.y)
                path.cubicTo(side - corner * 0.45f, from.y, side, from.y + corner * 0.45f, side, from.y + corner)
                path.lineTo(side, gutter - turn)
                path.cubicTo(side, gutter - turn * 0.45f, side - turn * 0.45f, gutter, side - turn, gutter)
                path.lineTo(to.x + turn, gutter)
                path.cubicTo(to.x + turn * 0.45f, gutter, to.x, gutter + turn * 0.45f, to.x, gutter + turn)
            }
            path.lineTo(to.x, to.y)
            along += soFar()
        }
        val holes = Path().apply { middles.forEach { addOval(Rect(it, icon - edge * 0.35f)) } }
        Way(PathMeasure().apply { setPath(path, false) }, along.last(), middles.zip(along), holes)
    }

    /** The lights on the line by how far along it they are, a third of a lap apart; none when still. */
    fun heads(way: Way): List<Float> {
        val phase = flow.value
        return if (phase < 0f) emptyList() else List(LIGHTS) { (phase + it / LIGHTS.toFloat()) % 1f * way.length }
    }

    /** How lit stage [index] is, 0 to 1: quick to light as the sound arrives, slow to let go. */
    fun glow(index: Int): Float {
        val way = way ?: return 0f
        val here = way.icons.getOrNull(index)?.second ?: return 0f
        val near = corner * 2.2f
        val after = corner * 9f
        return heads(way).maxOfOrNull { head ->
            // The light that went past the end is still fading on the last stage as the next lap begins.
            val passed = head - here
            val late = passed + way.length
            fun lit(d: Float) = if (d < 0f) 1f + d / near else 1f - d / after
            maxOf(lit(passed), if (late < after) lit(late) else 0f)
        }?.coerceIn(0f, 1f)?.let(FastOutSlowInEasing::transform) ?: 0f
    }
}

private const val LIGHTS = 3

/** Draws [route]'s line over the cards and under their icons, growing with [reveal], with the light running along it. */
private fun Modifier.signalRoute(route: SignalRoute, color: Color, ink: Color, reveal: () -> Float): Modifier {
    val piece = Path()
    return onPlaced { route.root = it }.drawWithContent {
        drawContent()
        val way = route.way ?: return@drawWithContent
        fun stretch(from: Float, to: Float, tint: Color, width: Float, cap: StrokeCap = StrokeCap.Butt) {
            if (to <= 0f || from >= way.length || to <= from) return
            piece.reset()
            way.measure.getSegment(from.coerceAtLeast(0f), to.coerceAtMost(way.length), piece, true)
            drawPath(piece, tint, style = Stroke(width, cap = cap, join = StrokeJoin.Round))
        }
        clipPath(way.holes, ClipOp.Difference) {
            val shown = way.length * reveal()
            // A glass channel, and the quiet light always in it.
            stretch(0f, shown, ink.copy(alpha = 0.07f), 8.dp.toPx(), StrokeCap.Round)
            stretch(0f, shown, color.copy(alpha = 0.30f), 2.dp.toPx(), StrokeCap.Round)
            val tail = TAIL.toPx()
            val step = tail / TAIL_STEPS
            route.heads(way).forEach { at ->
                if (at > shown) return@forEach
                // Comes up out of the first stage and sinks into the last, so a lap never jumps.
                val seen = minOf(1f, at / tail * 2f, (way.length - at) / tail * 2f).coerceAtLeast(0f)
                for (n in 0 until TAIL_STEPS) {
                    val fade = 1f - n / TAIL_STEPS.toFloat()
                    val from = at - (n + 1) * step
                    val to = at - n * step
                    stretch(from, to, color.copy(alpha = 0.16f * fade * fade * seen), 8.dp.toPx())
                    stretch(from, to, color.copy(alpha = 0.95f * fade * seen), (1.2f + 1.8f * fade).dp.toPx())
                }
                val point = way.measure.getPosition(at)
                drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.55f * seen), color.copy(alpha = 0f)), point, 15.dp.toPx()), 15.dp.toPx(), point)
                drawCircle(lerp(color, Color.White, 0.7f).copy(alpha = seen), 2.4.dp.toPx(), point)
            }
        }
    }
}

private const val TAIL_STEPS = 12
private val TAIL = 130.dp

/** One stage of the way: what it does, its answer in one line, and the readings behind that. */
@Composable
private fun PipelineStage(stage: Stage, index: Int, route: SignalRoute, tone: Color, reveal: () -> Float, across: Boolean, turning: Boolean, modifier: Modifier) {
    val still = LocalReduceMotion.current
    val shown = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!still) {
            kotlinx.coroutines.delay(50L + index * 60L)
            shown.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 260f))
        }
    }
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val near by animateFloatAsState(if (hovered) 1f else 0f, tween(220, easing = EaseOutStrong), label = "stageHover")
    val ink = PanelInk
    val icon = @Composable {
        Box(
            Modifier.size(STAGE_ICON).graphicsLayer {
                // Each icon wakes as the line first reaches it, then swells a little with every light.
                val here = route.way?.let { way -> way.icons.getOrNull(index)?.let { it.second / way.length } } ?: 0f
                val awake = if (still) 1f else ((reveal() * 1.08f - here) * 13f).coerceIn(0f, 1f)
                val size = 0.72f + 0.28f * EaseOutStrong.transform(awake) + 0.07f * route.glow(index)
                scaleX = size
                scaleY = size
                alpha = 0.35f + 0.65f * awake
            }.clip(CircleShape).background(Brush.verticalGradient(listOf(lerp(tone, Color.White, 0.22f), tone))),
            contentAlignment = Alignment.Center,
        ) { Icon(stage.icon, null, tint = PanelPaper.copy(alpha = 0.88f), modifier = Modifier.size(19.dp)) }
    }
    val words = @Composable {
        Text(stage.title, color = DesktopSecondary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium, maxLines = 1)
        // A new answer rises into the old one's place.
        AnimatedContent(
            stage.answer ?: "–",
            transitionSpec = {
                if (still) fadeIn(tween(90)) togetherWith fadeOut(tween(90))
                else (fadeIn(tween(280)) + slideInVertically(tween(320, easing = EaseOutStrong)) { it / 2 }) togetherWith (fadeOut(tween(140)) + slideOutVertically(tween(200)) { -it / 3 })
            },
            label = "answer",
        ) { answer ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    answer,
                    Modifier.weight(1f, fill = false),
                    color = PanelInk,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, lineHeight = 23.sp, letterSpacing = (-0.2).sp),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (stage.quality != null && stage.quality != QualityForm.ATMOS) {
                    Spacer(Modifier.width(9.dp))
                    AudioQualityIcon(stage.quality, DesktopSecondary, height = 16.dp)
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        stage.rows()
    }
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier
            // Outside the arrival's own movement, so the line knows where the card will stand.
            .onGloballyPositioned { card -> route.root?.takeIf { it.isAttached }?.let { route.cards[index] = Rect(it.localPositionOf(card, Offset.Zero), card.size.toSize()) } }
            .graphicsLayer {
                val size = 0.965f + 0.035f * shown.value
                alpha = shown.value.coerceIn(0f, 1f)
                scaleX = size
                scaleY = size
                translationY = (1f - shown.value) * 14.dp.toPx()
            }
            .clip(shape)
            .drawBehind {
                val lit = route.glow(index)
                val round = CornerRadius(20.dp.toPx())
                drawRect(ink.copy(alpha = 0.045f + 0.03f * near))
                // The light spills from the icon over the card and fades with it.
                if (lit > 0f) {
                    val middle = Offset(STAGE_MIDDLE.toPx(), STAGE_MIDDLE.toPx())
                    val halo = STAGE_ICON.toPx() * 1.05f
                    drawRect(Brush.radialGradient(listOf(tone.copy(alpha = 0.17f * lit), tone.copy(alpha = 0f)), middle, size.width * 0.85f))
                    drawCircle(Brush.radialGradient(listOf(tone.copy(alpha = 0.55f * lit), tone.copy(alpha = 0f)), middle, halo), halo, middle)
                }
                // Lit from above, as glass is.
                drawRoundRect(
                    Brush.verticalGradient(listOf(ink.copy(alpha = 0.17f + 0.10f * near), ink.copy(alpha = 0.05f + 0.05f * near))),
                    cornerRadius = round, style = Stroke(1.dp.toPx()),
                )
            }
            .hoverable(hover)
            .padding(STAGE_PAD),
    ) {
        if (across) {
            // The line runs down the right of a turning card, so its words keep clear of it.
            Column(Modifier.fillMaxWidth().padding(end = if (turning) STAGE_EDGE else 0.dp)) {
                icon()
                Spacer(Modifier.height(9.dp))
                words()
            }
        } else {
            Row(Modifier.fillMaxWidth()) {
                icon()
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) { words() }
            }
        }
    }
}

private val STAGE_ICON = 36.dp
private val STAGE_PAD = 14.dp
/** From a card's corner to the middle of its icon, both ways. */
private val STAGE_MIDDLE = STAGE_PAD + STAGE_ICON / 2
/** How far inside its card the line turns down. */
private val STAGE_EDGE = 18.dp

private class Stage(val title: String, val icon: ImageVector, val answer: String?, val quality: QualityForm? = null, val rows: @Composable () -> Unit)

/** Whether something plays: the lights rest while no sound takes the way they show. */
@Composable
private fun soundMoves(): Boolean = rememberSounding(DesktopMiniPlayer.link.collectAsState().value)

/** The stages three to a row where there is width for it, one under another where there is not. */
@Composable
private fun PipelineFlow(stages: List<Stage>, tone: Color) {
    val still = LocalReduceMotion.current
    val flow = if (still) remember { mutableFloatOf(-1f) } else rememberPacedLoop(9000, soundMoves())
    val reveal = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { if (!still) reveal.animateTo(1f, tween(1500, delayMillis = 180, easing = CubicBezierEasing(0.45f, 0f, 0.15f, 1f))) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val across = if (maxWidth >= 720.dp) 3 else 1
        val density = LocalDensity.current
        val route = remember(flow, across, density) { with(density) { SignalRoute(flow, STAGE_MIDDLE.toPx(), STAGE_EDGE.toPx(), 22.dp.toPx()) } }
        Column(Modifier.fillMaxWidth().signalRoute(route, tone, PanelInk) { reveal.value }) {
            stages.chunked(across).forEachIndexed { line, row ->
                if (line > 0) Spacer(Modifier.height(if (across > 1) 34.dp else 12.dp))
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(16.dp)) {
                    row.forEachIndexed { at, stage ->
                        val turning = across > 1 && at == across - 1 && line * across + at < stages.lastIndex
                        PipelineStage(stage, line * across + at, route, tone, { reveal.value }, across > 1, turning, Modifier.weight(1f).fillMaxHeight())
                    }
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
    val ink = PanelInk
    // Two soft lights drift behind the words, one lap in eighteen seconds.
    val drift = if (LocalReduceMotion.current) remember { mutableFloatOf(0.1f) } else rememberPacedLoop(18_000, soundMoves())
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .drawBehind {
                val turn = drift.value * 2f * Math.PI.toFloat()
                fun light(x: Float, y: Float, reach: Float, strength: Float) {
                    val at = Offset(size.width * x, size.height * y)
                    drawRect(Brush.radialGradient(listOf(tone.copy(alpha = strength), tone.copy(alpha = 0f)), at, size.width * reach))
                }
                drawRect(ink.copy(alpha = 0.035f))
                light(0.10f + 0.05f * cos(turn), 0.45f + 0.35f * sin(turn), 0.42f, 0.24f)
                light(0.74f + 0.16f * sin(turn), 0.30f + 0.50f * cos(turn), 0.38f, 0.13f)
                drawRoundRect(
                    Brush.verticalGradient(listOf(ink.copy(alpha = 0.19f), ink.copy(alpha = 0.06f))),
                    cornerRadius = CornerRadius(24.dp.toPx()), style = Stroke(1.dp.toPx()),
                )
            }
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FidelityRing(score, tone)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text("Fidelity", color = DesktopSecondary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    state?.label ?: "Nothing is playing",
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp, lineHeight = 27.sp, letterSpacing = (-0.3).sp, fontWeight = FontWeight.SemiBold),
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
                        Modifier.clip(CircleShape).background(PanelInk.copy(alpha = 0.075f)).padding(horizontal = 10.dp, vertical = 4.dp),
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
        val breath = rememberPacedLoop(3600, soundMoves())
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
