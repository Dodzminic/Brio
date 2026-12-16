package com.music.bitchord.desktop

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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.material3.Icon
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.alpha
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
    DesktopDialogPanel(onDismiss = onDismiss, maxWidth = 460) {
        // Scrolls: the five stages are taller than a laptop window, and the output was cut off.
        Column(
            desktopPanelBody(cardMax = 680.dp).verticalScroll(rememberScrollState()).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            Text(
                DesktopStrings["audio_pipeline", "Audio pipeline"],
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 16.dp),
            )
            val fidelity = pipeline.fidelity()
            DesktopFidelitySummary(fidelity)
            Spacer(Modifier.height(18.dp))
            val still = LocalReduceMotion.current
            // One clock for the dot travelling down every link, so the chain reads as one signal.
            val flow = if (still) remember { mutableFloatOf(0.5f) } else rememberInfiniteTransition(label = "signal")
                .animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart), label = "signalDot")
            val linkColor = scoreColor(fidelity.score)
            // The engine's own copy, so Source and Decoder cannot disagree while an upgrade lands.
            val source = pipeline.sourceFormat ?: format
            PipelineStage(DesktopStrings["pipeline_source", "Source"], Icons.Rounded.CloudDownload, 0, flow, linkColor) {
                PipelineRow(DesktopStrings["pipeline_format", "Format"], source?.codecLabel)
                PipelineRow(DesktopStrings["pipeline_bitrate", "Bitrate"], source?.kbps?.let { "$it kbps" })
                PipelineRow(
                    DesktopStrings["pipeline_sample_rate", "Sample rate"],
                    source?.sampleRateHz?.let { "${it / 1000.0} kHz" },
                )
                PipelineRow(DesktopStrings["pipeline_bit_depth", "Bit depth"], source?.bitDepth?.let { "$it-bit" })
                PipelineRow(DesktopStrings["pipeline_channels", "Channels"], channelLabel(source?.channels))
                PipelineRow(DesktopStrings["source", "Source"], sourceName)
            }
            PipelineStage(DesktopStrings["pipeline_decoder", "Decoder"], Icons.Rounded.Memory, 1, flow, linkColor) {
                PipelineRow(DesktopStrings["pipeline_decoder_name", "Decoder"], pipeline.decoderLabel)
                PipelineRow(
                    DesktopStrings["pipeline_io_rate", "Decoded rate"],
                    pipeline.decodedSampleRateHz?.let { "${it / 1000.0} kHz" },
                )
                PipelineRow(DesktopStrings["pipeline_channels", "Channels"], channelLabel(pipeline.decodedChannels))
            }
            PipelineStage(DesktopStrings["pipeline_resampler", "Resampler"], Icons.Rounded.GraphicEq, 2, flow, linkColor) {
                PipelineRow(
                    DesktopStrings["pipeline_resampler", "Resampler"],
                    // Shared mode is never bit-perfect: Windows mixes and may convert after this.
                    when {
                        pipeline.resampling ->
                            "${pipeline.decodedSampleRateHz?.div(1000.0)} kHz → ${pipeline.outputSampleRateHz?.div(1000.0)} kHz"
                        pipeline.windowsResampling ->
                            DesktopStrings["d_windows_resamples", "By Windows"] +
                                ": ${pipeline.outputSampleRateHz?.div(1000.0)} kHz → ${pipeline.device?.sampleRateHz?.div(1000.0)} kHz"
                        else -> DesktopStrings["d_no_rate_change", "No rate change"]
                    },
                )
            }
            PipelineStage(DesktopStrings["pipeline_dsp", "DSP"], Icons.Rounded.Equalizer, 3, flow, linkColor) {
                PipelineRow(
                    DesktopStrings["equalizer", "Equalizer"],
                    if (pipeline.equalizerEnabled) DesktopStrings["on", "On"] else DesktopStrings["off", "Off"],
                )
                PipelineRow(
                    DesktopStrings["spatial_audio", "Spatial audio"],
                    if (pipeline.spatialAudio) DesktopStrings["on", "On"] else DesktopStrings["off", "Off"],
                )
                PipelineRow(
                    DesktopStrings["d_volume_leveling", "Volume leveling"],
                    pipeline.levelingDb?.let { "%+.1f dB".format(it) } ?: DesktopStrings["off", "Off"],
                )
                PipelineRow(
                    DesktopStrings["skip_silence", "Skip silence"],
                    if (pipeline.skipSilence) DesktopStrings["on", "On"] else DesktopStrings["off", "Off"],
                )
            }
            PipelineStage(DesktopStrings["pipeline_output_device", "Output"], Icons.Rounded.Speaker, 4, flow, linkColor, last = true) {
                PipelineRow(DesktopStrings["pipeline_output_api", "Output API"], pipeline.outputApi ?: "—")
                PipelineRow(DesktopStrings["pipeline_device_name", "Device"], pipeline.deviceName)
                PipelineRow(
                    DesktopStrings["pipeline_pcm_format", "PCM format"],
                    pipeline.outputBytesPerSample?.let {
                        if (pipeline.outputIsFloat == true) "32-bit float" else "${it * 8}-bit"
                    },
                )
                PipelineRow(
                    DesktopStrings["pipeline_sample_rate", "Sample rate"],
                    pipeline.outputSampleRateHz?.let { "${it / 1000.0} kHz" },
                )
                PipelineRow(DesktopStrings["pipeline_channels", "Channels"], channelLabel(pipeline.outputChannels))
                PipelineRow(
                    DesktopStrings["pipeline_device_format", "Windows format"],
                    pipeline.device?.let {
                        "${if (it.isFloat) "32-bit float" else "${it.bits}-bit"} · ${it.sampleRateHz / 1000.0} kHz"
                    },
                )
                PipelineRow(
                    DesktopStrings["pipeline_buffers", "Buffer"],
                    pipeline.bufferBytes.takeIf { it > 0 }?.let { "${it / 1024} KB" },
                )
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
    flow: State<Float>,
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
        // The signal line: the stage's icon, then the link down to the next stage.
        Column(Modifier.width(28.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(lineColor.copy(alpha = 0.14f))
                    .border(1.dp, lineColor.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = lineColor, modifier = Modifier.size(14.dp))
            }
            if (!last) {
                Canvas(Modifier.width(2.dp).weight(1f)) {
                    drawLine(
                        lineColor.copy(alpha = 0.22f),
                        Offset(size.width / 2f, 4.dp.toPx()),
                        Offset(size.width / 2f, size.height - 2.dp.toPx()),
                        strokeWidth = size.width,
                        cap = StrokeCap.Round,
                    )
                    val y = 4.dp.toPx() + (size.height - 6.dp.toPx()) * flow.value
                    drawCircle(lineColor.copy(alpha = 0.25f), radius = 4.dp.toPx(), center = Offset(size.width / 2f, y))
                    drawCircle(lineColor, radius = 2.dp.toPx(), center = Offset(size.width / 2f, y))
                }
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
private fun PipelineRow(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    val off = value == DesktopStrings["off", "Off"]
    val good = value == DesktopStrings["on", "On"] || value == DesktopStrings["d_no_rate_change", "No rate change"]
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
        if (good) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(GOOD_GREEN))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            value,
            color = when {
                off -> Color.White.copy(alpha = 0.42f)
                good -> GOOD_GREEN
                else -> Color.White
            },
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (off) FontWeight.Normal else FontWeight.SemiBold,
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1.1f, fill = !good),
        )
    }
}

/** Green at the top, then lime, amber and red as the score falls. */
private fun scoreColor(score: Int): Color = when {
    score >= 95 -> GOOD_GREEN
    score >= 80 -> Color(0xFFA3E635)
    score >= 60 -> Color(0xFFFBBF24)
    else -> Color(0xFFF87171)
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

/** The one number and the arithmetic behind it, drawn as the phone's AudioPipelineDialog does. */
@Composable
private fun DesktopFidelitySummary(assessment: DesktopAudioFidelity.Assessment) {
    val accent = scoreColor(assessment.score)
    val still = LocalReduceMotion.current
    // Counts up from nothing when the panel opens, then follows the score.
    val animated = remember { Animatable(if (still) assessment.score.toFloat() else 0f) }
    LaunchedEffect(assessment.score) {
        if (still) animated.snapTo(assessment.score.toFloat())
        else animated.animateTo(assessment.score.toFloat(), tween(900, easing = EaseOutStrong))
    }
    val perfect = assessment.score >= 100
    // A slow breath of light behind a perfect score; nothing for anything less.
    val glow = if (perfect && !still) {
        rememberInfiniteTransition(label = "perfect").animateFloat(
            0.55f, 1f, infiniteRepeatable(tween(1800), RepeatMode.Reverse), label = "perfectGlow",
        )
    } else {
        remember { mutableFloatOf(0.75f) }
    }
    val chipColor = when {
        assessment.outputLabel == "Bluetooth Wireless" -> Color(0xFF9DB4FF)
        assessment.outputLabel.startsWith("High-Precision") || assessment.outputLabel == "Direct Output" ||
            assessment.outputLabel == DesktopAudioFidelity.LABEL_DIRECT_USB ||
            assessment.outputLabel == DesktopAudioFidelity.LABEL_USB_AUDIO -> Color(0xFF74C7FF)
        else -> accent
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.radialGradient(
                    listOf(accent.copy(alpha = 0.20f), accent.copy(alpha = 0.04f), Color.White.copy(alpha = 0.03f)),
                    center = Offset(140f, 90f),
                    radius = 520f,
                ),
            )
            .border(1.dp, accent.copy(alpha = 0.22f), RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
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
                            if (lit) accent.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.16f),
                            Offset(centre.x + inner * cos(angle).toFloat(), centre.y + inner * sin(angle).toFloat()),
                            Offset(centre.x + outer * cos(angle).toFloat(), centre.y + outer * sin(angle).toFloat()),
                            strokeWidth = 1.2.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                    drawArc(
                        color = Color.White.copy(alpha = 0.10f), startAngle = 135f, sweepAngle = 270f,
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
                        animated.value.roundToInt().toString(),
                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 30.sp, fontWeight = FontWeight.W800),
                        color = accent,
                    )
                    Text(
                        "/ 100",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = Color.White.copy(alpha = 0.45f),
                        modifier = Modifier.offset(y = (-3).dp),
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "FIDELITY",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp,
                    ),
                    color = Color.White.copy(alpha = 0.5f),
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 1.dp)) {
                    Text(
                        assessment.grade,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                    if (perfect) {
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Rounded.CheckCircle, null, tint = accent, modifier = Modifier.size(17.dp).alpha(glow.value))
                    }
                }
                Box(
                    Modifier
                        .padding(top = 6.dp)
                        .background(chipColor.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
                        .border(0.5.dp, chipColor.copy(alpha = 0.40f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                ) {
                    Text(
                        assessment.outputLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = chipColor,
                    )
                }
            }
        }
        if (assessment.activeEffects.isNotEmpty()) {
            Text(
                assessment.activeEffects.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
                color = Color.White.copy(alpha = 0.58f),
                modifier = Modifier.padding(top = 10.dp),
            )
        }
        val shown = assessment.deductions.sortedByDescending { it.points }.take(3)
        if (shown.isEmpty()) {
            Text(
                when (assessment.verification) {
                    DesktopAudioFidelity.Verification.VERIFIED -> "Exact audio sent to DAC"
                    DesktopAudioFidelity.Verification.UNVERIFIED ->
                        if (assessment.grade == DesktopAudioFidelity.GRADE_ORIGINAL) assessment.verificationDetail
                        else "Checking output…"
                    DesktopAudioFidelity.Verification.MODIFIED -> "Audio adjusted"
                },
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                color = Color.White.copy(alpha = 0.70f),
                modifier = Modifier.padding(top = 10.dp),
            )
        } else {
            Spacer(Modifier.height(12.dp))
            Spacer(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.10f)))
            shown.forEach { deduction ->
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        if (deduction.label == "Output cannot preserve decoded PCM precision") {
                            "PCM precision reduced during playback"
                        } else {
                            deduction.label
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                        color = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "\u2212${deduction.points}",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                        color = Color(0xFFFFB86B),
                    )
                }
            }
        }
    }
}
