package com.music.bitchord.desktop

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.refined.DialogAction
import com.music.bitchord.ui.components.brioVerticalScroll
import com.music.bitchord.ui.player.qualityForm
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.update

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
            PathSummary(
                score, tone, pipeline.state()?.label ?: "Nothing is playing",
                pipeline.stateDetail() ?: "Play a song to see the way its sound takes.",
                pipeline.reasons().map { it.text to it.points },
                "How untouched the sound is on its way to your device, not how good the recording is." + if (pipeline.lossySource) " The source is lossy: a compressed copy, however exactly it is played." else "",
                soundMoves(),
            )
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
            PipelineFlow(stages, tone, soundMoves())
        }
        }
    }
}

/** One measurement, or nothing where the engine has no answer. */
@Composable
private fun PipelineRow(label: String, value: String?) = PipelineReading(label, value, off = value == DesktopStrings["off", "Off"])

/** The height, in dp, the side-by-side panel needs with room round it. */
private const val PIPELINE_ROOM = 730f

private fun channelLabel(channels: Int?): String? = when (channels) {
    null -> null
    1 -> DesktopStrings["mono", "Mono"]
    2 -> DesktopStrings["stereo", "Stereo"]
    else -> "$channels ch"
}

private fun rate(hz: Int?): String? = hz?.takeIf { it > 0 }?.let(DesktopStreamFormat::rateText)

private fun joined(vararg parts: String?): String? = parts.filterNotNull().joinToString(" · ").ifEmpty { null }

/** Whether something plays: the lights rest while no sound takes the way they show. */
@Composable
private fun soundMoves(): Boolean = rememberSounding(DesktopMiniPlayer.link.collectAsState().value)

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
