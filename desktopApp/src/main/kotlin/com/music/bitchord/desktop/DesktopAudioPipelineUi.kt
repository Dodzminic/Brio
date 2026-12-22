package com.music.bitchord.desktop

import androidx.compose.runtime.derivedStateOf
import kotlin.math.abs
import kotlinx.coroutines.flow.update
import com.music.bitchord.ui.components.rememberPacedLoop
import com.music.bitchord.ui.components.brioVerticalScroll
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.animation.core.animateFloat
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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
    DesktopDialogPanel(onDismiss = onDismiss, maxWidth = 460) {
        // Scrolls: the five stages are taller than a laptop window, and the output was cut off.
        Column(
            desktopPanelBody(cardMax = 680.dp).brioVerticalScroll().padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            Text(
                DesktopStrings["audio_pipeline", "Audio pipeline"],
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 16.dp),
            )
            val state = pipeline.state()
            PathSummary(pipeline)
            Spacer(Modifier.height(18.dp))
            val still = LocalReduceMotion.current
            // One signal for the whole chain: a pulse that leaves Source and runs, at one steady
            // speed, through every stage to the device, with a second one half a lap behind it.
            val flow = if (still) remember { mutableFloatOf(-1f) } else rememberPacedLoop(3200)
            val linkColor = stateColor(state)
            val line = remember(flow) { SignalLine(flow) }
            Column(Modifier.signalLine(line, linkColor)) {
            // The engine's own copy, so Source and Decoder cannot disagree while an upgrade lands.
            val source = pipeline.sourceFormat ?: format
            PipelineStage(DesktopStrings["pipeline_source", "Source"], Icons.Rounded.CloudDownload, 0, line, linkColor) {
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
            }
            PipelineStage(DesktopStrings["pipeline_decoder", "Decoder"], Icons.Rounded.Memory, 1, line, linkColor) {
                PipelineRow(DesktopStrings["pipeline_decoder_name", "Decoder"], pipeline.decoderLabel?.let { "FFmpeg · $it" })
                PipelineRow("Decoded to", pipeline.decodedSampleRateHz?.let { "32-bit float · ${DesktopStreamFormat.rateText(it)}" })
                PipelineRow(DesktopStrings["pipeline_channels", "Channels"], channelLabel(pipeline.decodedChannels))
                if (pipeline.isDsd) PipelineRow("DSD", "Converted to PCM")
            }
            PipelineStage("Digital processing", Icons.Rounded.Equalizer, 2, line, linkColor) {
                if (pipeline.pureMode) PipelineRow("Pure Mode", DesktopStrings["on", "On"])
                val stages = pipeline.processing()
                if (stages.isEmpty()) PipelineRow("Effects", "None")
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
            }
            PipelineStage("Sample rate conversion", Icons.Rounded.GraphicEq, 3, line, linkColor) {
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
            }
            PipelineStage("Output backend", Icons.Rounded.Tune, 4, line, linkColor) {
                PipelineRow(DesktopStrings["pipeline_output_api", "Output API"], pipeline.outputApi ?: "Nothing is playing")
                PipelineRow("Exclusive refused", pipeline.exclusiveRefusal?.reason)
                PipelineRow(DesktopStrings["pipeline_pcm_format", "PCM format"], pipeline.pcmLabel)
                PipelineRow(DesktopStrings["pipeline_sample_rate", "Sample rate"], pipeline.outputSampleRateHz?.let(DesktopStreamFormat::rateText))
                PipelineRow(DesktopStrings["pipeline_channels", "Channels"], channelLabel(pipeline.outputChannels))
                PipelineRow(DesktopStrings["pipeline_buffers", "Buffer"], pipeline.bufferMillis?.let { "$it ms" })
            }
            PipelineStage("Audio device", Icons.Rounded.Speaker, 5, line, linkColor, last = true) {
                PipelineRow(DesktopStrings["pipeline_device_name", "Device"], pipeline.deviceName)
                PipelineRow("Connection", connectionName(pipeline.deviceBus))
                PipelineRow(
                    if (pipeline.device?.exclusive == true) "Receives" else DesktopStrings["pipeline_device_format", "Windows format"],
                    pipeline.device?.let { "${if (it.isFloat) "32-bit float" else "${it.bits}-bit"} · ${DesktopStreamFormat.rateText(it.sampleRateHz)}" },
                )
                // Filters, volume or oversampling inside a DAC cannot be seen from the computer.
                PipelineRow("Hardware processing", "Unknown")
            }
            }
            if (pipeline.outputApi != null) DesktopAudioPages.open?.let { open ->
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(8.dp, Alignment.End)) {
                    DialogAction("Audio analysis", { onDismiss(); open(DesktopSettingsPage.ANALYSIS) })
                    DialogAction("Device information", { onDismiss(); open(DesktopSettingsPage.DEVICE_INFO) })
                }
            }
        }
    }
}

/**
 * One stage of the chain: an icon on the signal line, its title, and its readings. Stages arrive
 * one after another when the panel opens, and a dot runs down the line to the next one.
 */
@Composable
private fun PipelineStage(
    title: String,
    icon: ImageVector,
    index: Int,
    line: SignalLine,
    lineColor: Color,
    last: Boolean = false,
    content: @Composable () -> Unit,
) {
    val still = LocalReduceMotion.current
    val shown = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!still) {
            kotlinx.coroutines.delay(60L + index * 55L)
            shown.animateTo(1f, tween(260, easing = EaseOutStrong))
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .graphicsLayer {
                alpha = shown.value
                translationY = (1f - shown.value) * 10.dp.toPx()
            },
    ) {
        // The stage's node on the signal line; the line itself is drawn once, behind every stage,
        // by [signalLine], so the pulse runs through the nodes instead of restarting at each.
        Column(Modifier.width(28.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(26.dp)
                    .onGloballyPositioned { line.nodes[index] = it.positionInRoot().y + it.size.height / 2f }
                    .drawBehind {
                        // Lights up as the pulse passes through.
                        val lit = line.glow(index, SIGNAL_TAIL.toPx(), 22.dp.toPx())
                        if (lit > 0f) drawCircle(lineColor.copy(alpha = 0.30f * lit), radius = size.minDimension / 2f + 5.dp.toPx() * lit)
                    }
                    .clip(CircleShape)
                    .background(lineColor.copy(alpha = 0.14f))
                    .border(1.dp, lineColor.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = lineColor, modifier = Modifier.size(14.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(bottom = if (last) 0.dp else 16.dp)) {
            Text(
                title.uppercase(),
                color = DesktopSecondary,
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.1.sp),
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 5.dp),
            )
            Spacer(Modifier.height(8.dp))
            Column(Modifier.desktopCardInset(RoundedCornerShape(12.dp)).padding(vertical = 4.dp)) { content() }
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
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp),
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

private fun stateColor(state: PathState?): Color = when (state) {
    PathState.UNMODIFIED -> GOOD_GREEN
    PathState.PROCESSING -> Color(0xFF74C7FF)
    PathState.CONVERSION -> Color(0xFFFBBF24)
    PathState.UNVERIFIED, null -> Color(0xFFB8BEC8)
}

private val GOOD_GREEN = Color(0xFF4ADE80)

/** Strong ease-out: quick to answer, soft to land. */
private val EaseOutStrong = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

private fun mutableFloatOf(value: Float): State<Float> = androidx.compose.runtime.mutableFloatStateOf(value)

private fun channelLabel(channels: Int?): String? = when (channels) {
    null -> null
    1 -> DesktopStrings["mono", "Mono"]
    2 -> DesktopStrings["stereo", "Stereo"]
    else -> "$channels ch"
}

/** Where each stage's node sits, and the clock the pulse runs on, for the one line behind them. */
private class SignalLine(val flow: State<Float>) {
    /** Node centres, by stage, in root coordinates. */
    val nodes = mutableStateMapOf<Int, Float>()

    /** The pulse heads, in root coordinates: two, half a lap apart; none when still. */
    fun heads(tail: Float): List<Float> {
        val phase = flow.value
        val ys = nodes.entries.sortedBy { it.key }.map { it.value }
        if (phase < 0f || ys.size < 2) return emptyList()
        val first = ys.first()
        val span = ys.last() - first + tail
        return listOf(phase, (phase + 0.5f) % 1f).map { first + span * it }
    }

    /** How lit node [index] is, 0 to 1, from the nearest pulse within [reach]. */
    fun glow(index: Int, tail: Float, reach: Float): Float {
        val y = nodes[index] ?: return 0f
        return heads(tail).maxOfOrNull { (1f - kotlin.math.abs(it - y) / reach).coerceAtLeast(0f) } ?: 0f
    }
}

/**
 * Draws the signal line from the first stage's node to the last, behind the stages, with the
 * pulses running down it at one steady speed. The line stops short of each node, so the nodes
 * read as stations the signal passes through. Reduced motion: the line only.
 */
private fun Modifier.signalLine(line: SignalLine, color: Color): Modifier {
    var top = 0f
    return onGloballyPositioned { top = it.positionInRoot().y }.drawBehind {
        val centres = line.nodes.entries.sortedBy { it.key }.map { it.value - top }
        if (centres.size < 2) return@drawBehind
        val x = 14.dp.toPx()
        val gap = 16.dp.toPx()
        val tail = SIGNAL_TAIL.toPx()
        val heads = line.heads(tail).map { it - top }
        centres.zipWithNext().forEach { (from, to) ->
            val a = from + gap
            val b = to - gap
            if (b <= a) return@forEach
            clipRect(top = a, bottom = b) {
                drawLine(color.copy(alpha = 0.20f), Offset(x, a), Offset(x, b), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                heads.forEach { head ->
                    // A comet: a soft tail fading up the line behind a bright head.
                    drawLine(
                        Brush.verticalGradient(
                            0f to color.copy(alpha = 0f),
                            1f to color.copy(alpha = 0.85f),
                            startY = head - tail,
                            endY = head,
                        ),
                        Offset(x, head - tail),
                        Offset(x, head),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawCircle(color.copy(alpha = 0.28f), radius = 5.dp.toPx(), center = Offset(x, head))
                    drawCircle(Color.White.copy(alpha = 0.95f), radius = 1.8.dp.toPx(), center = Offset(x, head))
                }
            }
        }
    }
}

private val SIGNAL_TAIL = 56.dp

/** The one sentence about the whole path, and every fact behind it. */
@Composable
private fun PathSummary(pipeline: DesktopAudioPipeline) {
    val state = pipeline.state()
    val tone = stateColor(state).onPanel()
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.radialGradient(listOf(tone.copy(alpha = 0.16f), tone.copy(alpha = 0.03f)), center = Offset(60f, 40f), radius = 620f))
            .border(1.dp, tone.copy(alpha = 0.24f), RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (state == PathState.UNMODIFIED) Icon(Icons.Rounded.CheckCircle, null, tint = tone, modifier = Modifier.size(20.dp))
            else Box(Modifier.padding(5.dp).size(10.dp).clip(CircleShape).background(tone))
            Spacer(Modifier.width(10.dp))
            Text(
                state?.label ?: "Nothing is playing",
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
                color = PanelInk,
            )
        }
        val detail = pipeline.stateDetail() ?: "Play a song to see the way its sound takes."
        Text(detail, Modifier.padding(top = 6.dp), PanelInk.copy(alpha = 0.72f), style = MaterialTheme.typography.bodySmall)
        (pipeline.processing() + pipeline.converting()).forEach { reason ->
            Row(Modifier.padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(4.dp).clip(CircleShape).background(tone.copy(alpha = 0.8f)))
                Spacer(Modifier.width(8.dp))
                Text(reason, style = MaterialTheme.typography.bodySmall, color = PanelInk.copy(alpha = 0.82f))
            }
        }
        if (pipeline.lossySource) {
            val source = pipeline.sourceFormat
            Text(
                "The source is lossy (${listOfNotNull(source?.codecLabel, source?.kbps?.let { "$it kbps" }).joinToString(" · ")}): " +
                    "a compressed copy, not the studio master, however exactly it is played.",
                style = MaterialTheme.typography.bodySmall,
                color = PanelInk.copy(alpha = 0.55f),
                modifier = Modifier.padding(top = 10.dp),
            )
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
