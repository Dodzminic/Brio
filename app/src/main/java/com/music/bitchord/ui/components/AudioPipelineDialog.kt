package com.music.bitchord.ui.components

import android.media.AudioFormat
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.NerdStats
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.looks.BrioPipeline
import com.music.bitchord.looks.BrioPipelineStage
import com.music.bitchord.playback.AudioOutputStatus
import com.music.bitchord.playback.AudioRouting
import com.music.bitchord.playback.audio.AudioFidelity
import com.music.bitchord.playback.audio.LosslessOutput
import com.music.bitchord.playback.audio.bitperfect.BitPerfectOutput
import com.music.bitchord.playback.audio.bitperfect.UsbVolumeMode
import com.music.bitchord.playback.dsd.DsdFilter
import com.music.bitchord.playback.dsd.DsdFormat
import com.music.bitchord.ui.player.qualityForm
import com.music.bitchord.ui.utils.containSheetGestures
import java.util.Locale
import kotlin.math.max

/**
 * Whether decoded samples are reaching the output unaltered, and what is
 * altering them when they aren't.
 *
 * Worth stating outright rather than leaving to be inferred from the rows
 * above it, because it is the one claim in this dialog a listener might act
 * on, and because the app otherwise breaks bit-exactness whenever the
 * equaliser or spatial audio is switched on without saying so anywhere.
 *
 * There are two independent ways to lose it, and the ordering names the
 * *first* one in the signal chain, which is also the first thing someone
 * would change to get it back:
 *
 * 1. A DSP stage is running. Every one of these is a filter or a gain, and
 *    none of them can run and leave the output bit-exact.
 * 2. The output encoding cannot carry the source — a 24-bit stream on a route
 *    that will not open a float track, or 32-bit integer PCM, which no
 *    AudioTrack route can carry. [outputExact] is the sink's own verdict on
 *    that; see `PrecisionAudioSink.publishOutputExactness`.
 *
 * Exactness here stops at the app and at integer sample values: Android's
 * mixer may still resample what leaves it, and a lossy decoder that happens to
 * emit integer PCM (no encoder priming) is not detected. The exclusive output
 * ([bitPerfect], set under Settings → Bit-perfect output) is the one path where
 * the samples reach the DAC unchanged, and every DSP stage is bypassed there.
 * The verdict below therefore says "integer-exact", not "source lossless".
 */
internal fun directStatusText(
    bitPerfectDriver: String?,
    directPlaybackActual: Boolean,
    directPlaybackRejected: Boolean,
    directPlaybackSupported: Boolean,
): String = when {
    bitPerfectDriver != null -> "Active ($bitPerfectDriver, bypasses mixer)"
    directPlaybackActual -> "Requested (Direct AudioTrack; mixer bypass unverified)"
    directPlaybackRejected -> "Rejected"
    directPlaybackSupported -> "Supported (Framework Mixed)"
    else -> "Not Supported (Mixed Path)"
}

internal fun bitExactVerdict(
    dsd: Boolean,
    bitPerfect: BitPerfectOutput.Status,
    outputExact: Boolean,
    outputExactDetail: String?,
    decodedRateHz: Int?,
    outputRateHz: Int?,
    channelChanged: Boolean,
    loudnessActive: Boolean,
    eqActive: Boolean,
    spatialActive: Boolean,
    crossfeedActive: Boolean = false,
    bluetooth: Boolean = false,
    bluetoothCodec: String? = null,
): String = when {
    // Not a fault to fix: there is no DSD output path (native DSD or DoP)
    // here, so the PCM conversion is a deviation every DSD track carries,
    // whatever the stages after it do.
    dsd -> "No — DSD converted to PCM"
    bitPerfect.active && bitPerfect.dacLimited ->
        "No — ${bitPerfect.sourceBits}-bit / ${rateText(bitPerfect.sourceRateHz)} converted to " +
            "${bitPerfect.deviceName}'s max"
    // Sample-rate conversion must be reported even when sample precision
    // otherwise survives; bit-exact here means both format dimensions.
    decodedRateHz != null && outputRateHz != null && decodedRateHz != outputRateHz ->
        "No — sample rate converted ${rateText(decodedRateHz)} → ${rateText(outputRateHz)}"
    bitPerfect.active && bitPerfect.selectedVolumeMode == UsbVolumeMode.SOFTWARE && bitPerfect.appliedGain <= 0f ->
        "No — USB software volume muted"
    bitPerfect.active && bitPerfect.exact -> "Yes — exact decoded PCM to ${bitPerfect.deviceName}"
    bitPerfect.active -> "No — transport altered decoded PCM"
    channelChanged -> "No — channel count changed"
    loudnessActive -> "No — loudness normalization"
    eqActive -> "No — equalizer"
    spatialActive -> "No — spatial audio"
    crossfeedActive -> "No — crossfeed"
    // aptX Lossless is the one bit-exact A2DP codec; calling it a lossy
    // re-encode here would be wrong. LDAC/LHDC pass the addon gate but are lossy.
    bluetooth && bluetoothCodec?.let(LosslessOutput::isBitExactBluetoothCodec) != true ->
        "No — lossy Bluetooth${bluetoothCodec?.let { " ($it)" }.orEmpty()} re-encode"
    // The precision of the decoded PCM as AudioTrack takes it; the note under the row says where that ends.
    // The negotiated sample rate is also checked above; hardware-level
    // sample capture remains outside the scope of this readout.
    outputExact -> "Yes${outputExactDetail?.let { " ($it)" }.orEmpty()}"
    else -> "No — ${outputExactDetail ?: "converted downstream"}"
}

/**
 * The way the sound takes, opened from the output drawer, Quick Controls and the machines: Brio's own panel,
 * [BrioPipeline], filled with what the player, the decoder and the output report about themselves.
 *
 * What nothing reports is left out or said to be unreported. In particular, on Android's ordinary output an app sees
 * the sound only as far as the mixer; that limit is always on the panel.
 */
@Composable
fun AudioPipelineDialog(onDismiss: () -> Unit, modifier: Modifier = Modifier, isPlaying: Boolean = false) {
    val stats = NerdStats.current.collectAsStateWithLifecycle().value
    val outputStatus by AudioOutputStatus.current.collectAsStateWithLifecycle()
    val bitPerfect by BitPerfectOutput.status.collectAsStateWithLifecycle()

    val eqEnabled = equalizerRuns()
    val crossfeed by AppSettings.crossfeed.collectAsStateWithLifecycle()
    val eqPreset by AppSettings.equalizerPreset.collectAsStateWithLifecycle()
    val spatialAudio by AppSettings.spatialAudio.collectAsStateWithLifecycle()
    val loudnessNormalization by AppSettings.loudnessNormalization.collectAsStateWithLifecycle()
    val replayGainMode by AppSettings.replayGainMode.collectAsStateWithLifecycle()
    val speed by AppSettings.playbackSpeed.collectAsStateWithLifecycle()
    val anyLoudnessEnabled = loudnessNormalization || replayGainMode != com.music.bitchord.data.settings.ReplayGainMode.OFF
    val crossfeedOn = crossfeed != com.music.bitchord.looks.BrioCrossfeed.OFF

    val resolver = LocalContext.current.contentResolver
    val systemStill = remember(resolver) {
        runCatching { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
    val still = LocalReduceMotion.current || systemStill || AppSettings.reduceAnimation.collectAsStateWithLifecycle().value

    // DSD is the one source whose own rate is not the rate the rest of the way runs at: DsdExtractor hands the renderer
    // PCM, so every stage after the decoder is told that rate instead of the DSD bit rate.
    val dsdRateHz = stats?.takeIf { it.mimeType?.startsWith("audio/dsd") == true }?.sampleRateHz
    val pcmRateHz = if (dsdRateHz != null) DsdFormat.PCM_RATE else stats?.sampleRateHz
    val audioTrackMatchesSource = outputStatus.trackCarries(stats?.mediaId, stats?.sampleRateHz)
    val audioTrackRate = outputStatus.actualSampleRateHz.takeIf { audioTrackMatchesSource }
    val verifiedUsb = bitPerfect.dacOutputVerified || bitPerfect.androidMixerOutputVerified
    val verifiedDedicated = verifiedUsb || bitPerfect.exclusiveOutputVerified
    val decodedRate = if (bitPerfect.active) bitPerfect.sourceRateHz else pcmRateHz
    val outputRate = if (bitPerfect.active) bitPerfect.sampleRateHz else audioTrackRate
    val loudnessActive = anyLoudnessEnabled && outputStatus.loudnessGainDb != null

    // Fidelity is a diagnostic score for the active output path, not a measurement of the source recording's sound quality.
    val fidelity = AudioFidelity.assess(
        AudioFidelity.Inputs(
            routeKind = if (verifiedUsb) AudioRouting.Kind.USB else outputStatus.routeKind,
            usbOpening = bitPerfect.openingUsb,
            selectedVolumeMode = bitPerfect.selectedVolumeMode,
            appliedGain = bitPerfect.appliedGain,
            // This driver owns the audio stream when active. Its telemetry,
            // not the old AudioTrack snapshot, describes the DAC endpoint.
            verifiedTransportActive = verifiedDedicated,
            verifiedTransportExact = bitPerfect.active && bitPerfect.exact,
            transportDescription = bitPerfect.driver,
            dacLimited = bitPerfect.active && bitPerfect.dacLimited,
            sourceBits = bitPerfect.sourceBits.takeIf { bitPerfect.active && it > 0 },
            outputBits = bitPerfect.validOutputBits.takeIf { verifiedDedicated && it > 0 },
            outputExact = !bitPerfect.active && outputStatus.outputExact,
            // reset() clears the exactness detail while a new decoder/sink
            // is being configured. Unknown is not proof of PCM loss.
            outputExactKnown = !bitPerfect.active && audioTrackMatchesSource && outputStatus.outputExactDetail != null,
            dspAvailable = outputStatus.dspAvailable,
            // BitPerfectAudioSink routes decoded PCM around PrecisionAudioSink's
            // processing chain, including on a DAC-limited converted stream.
            dspBypassed = bitPerfect.active,
            loudnessActive = loudnessActive,
            equalizerActive = eqEnabled,
            spatialActive = spatialAudio,
            crossfeedActive = crossfeedOn,
            dsd = dsdRateHz != null,
            sourceRateHz = decodedRate,
            outputRateHz = outputRate,
        ),
    )

    val sampleRate = stringResource(R.string.pipeline_sample_rate)
    val pcmFormat = stringResource(R.string.pipeline_pcm_format)
    val channelsLabel = stringResource(R.string.pipeline_channels)
    val formatLabel = stringResource(R.string.pipeline_format)
    val codec = NerdStats.codecLabel(stats?.mimeType) ?: stats?.mimeType
    val source = BrioPipelineStage(
        stringResource(R.string.pipeline_source), Icons.Rounded.CloudDownload, codec, quality = stats?.qualityForm(),
        readings = listOf(
            formatLabel to listOfNotNull(if (stats == null) null else if (stats.isLossless) stringResource(R.string.lossless) else "Lossy", stats?.container).joined(),
            // A lossy codec has no bit depth of its own; the decoder's PCM depth is not the source's.
            stringResource(R.string.pipeline_bit_depth) to stats?.takeIf { it.isLossless }?.let { it.bitDepth ?: it.claimed?.bitDepth }?.let { "$it-bit" },
            sampleRate to (stats?.sampleRateHz ?: stats?.claimed?.sampleRateHz)?.let(::rateText),
            stringResource(R.string.pipeline_bitrate) to stats?.bitrateKbps?.let { "$it kbps" },
            stringResource(R.string.pipeline_pcm_data_rate) to stats?.pcmDataRateKbps?.let { "$it kbps" },
            channelsLabel to channelText(stats?.channels),
            "From" to stats?.sourceName,
        ),
    )
    val decoder = BrioPipelineStage(
        stringResource(R.string.pipeline_decoder), Icons.Rounded.Memory,
        if (stats == null) null else if (dsdRateHz != null) "DSD to PCM" else outputStatus.decoderOutputEncoding ?: outputStatus.decoderName,
        readings = if (stats == null) emptyList() else listOf(
            stringResource(R.string.pipeline_decoder_name) to if (dsdRateHz != null) "Native FIR decimator" else outputStatus.decoderName,
            formatLabel to outputStatus.decoderOutputEncoding.takeIf { dsdRateHz != null },
            sampleRate to pcmRateHz?.let(::rateText),
            stringResource(R.string.pipeline_type) to dsdRateHz?.let { "Decimation ×${it / DsdFormat.PCM_RATE}, ${DsdFormat.tapsFor(it)} taps" },
            stringResource(R.string.pipeline_cutoff) to dsdRateHz?.let { rateText(DsdFilter.CUTOFF_HZ) },
        ),
    )

    // What runs, not what is switched on: a bypassed chain runs nothing.
    val speedChanged = !bitPerfect.active && speed != 1f
    val changes = fidelity.activeEffects.size + if (speedChanged) 1 else 0
    val processing = BrioPipelineStage(
        "Digital processing", Icons.Rounded.Equalizer,
        when {
            stats == null -> null
            bitPerfect.active -> "Bypassed"
            changes == 0 -> "No effects"
            changes == 1 -> "1 change"
            else -> "$changes changes"
        },
        // Loudness reads before the rest because that is the order the samples meet them in; see [DspChain].
        readings = if (stats == null || bitPerfect.active) emptyList() else listOf(
            pcmFormat to outputStatus.dspFormat,
            stringResource(R.string.pipeline_loudness) to outputStatus.loudnessGainDb?.takeIf { loudnessActive }?.let { stringResource(R.string.loudness_gain_db, "%+.1f".format(Locale.ROOT, it)) },
            stringResource(R.string.pipeline_loudness_measured) to outputStatus.loudnessLufs?.takeIf { anyLoudnessEnabled }?.let { stringResource(R.string.loudness_lufs, "%+.1f".format(Locale.ROOT, it)) },
            stringResource(R.string.equalizer) to if (eqEnabled) equalizerText(eqPreset) else null,
            stringResource(R.string.pipeline_stereo_expand) to if (spatialAudio) "250%" else null,
            stringResource(com.music.bitchord.looks.R.string.brio_crossfeed) to crossfeed.name.takeIf { crossfeedOn }?.lowercase()?.replaceFirstChar { it.uppercase() },
            "Playback speed" to if (speedChanged) "%.2f×".format(Locale.ROOT, speed) else null,
        ),
        notes = listOfNotNull(
            if (stats == null) null else if (bitPerfect.active) "The decoded sound goes around Brio's effects."
            else if (!outputStatus.dspAvailable) "This stream goes to the output undecoded, so no effect can run on it."
            else if (changes == 0) "No equalizer, leveling, spatial effect or speed change is running." else null,
        ),
    )

    val converted = decodedRate != null && outputRate != null && decodedRate != outputRate
    val rate = BrioPipelineStage(
        sampleRate, Icons.Rounded.GraphicEq,
        when {
            decodedRate == null || outputRate == null -> if (stats == null) null else "Not reported"
            converted -> "${rateText(decodedRate)} → ${rateText(outputRate)}"
            verifiedDedicated -> "No rate change"
            else -> "No change in Brio"
        },
        readings = if (stats == null) emptyList() else listOf(
            "In Brio" to if (decodedRate == null || outputRate == null) null else if (converted) "${rateText(decodedRate)} → ${rateText(outputRate)}" else "Unchanged",
            "In Android" to when {
                bitPerfect.dacOutputVerified -> "Bypassed"
                bitPerfect.androidMixerOutputVerified -> "Bit-perfect USB mode"
                bitPerfect.exclusiveOutputVerified -> "Direct output"
                else -> "Not reported"
            },
        ),
    )

    val audioTrackEncoding = when (outputStatus.actualEncoding.takeIf { audioTrackMatchesSource }) {
        AudioFormat.ENCODING_PCM_FLOAT -> "32-bit float"
        AudioFormat.ENCODING_PCM_24BIT_PACKED -> "24-bit PCM"
        AudioFormat.ENCODING_PCM_32BIT -> "32-bit PCM"
        AudioFormat.ENCODING_PCM_16BIT -> "16-bit PCM"
        else -> null
    }
    val hasAudioTrackEvidence = !bitPerfect.active && audioTrackMatchesSource && outputStatus.actualEncoding != null &&
        outputStatus.actualSampleRateHz != null && outputStatus.outputExactDetail != null
    val output = BrioPipelineStage(
        "Output", Icons.Rounded.Tune, if (stats == null) null else if (bitPerfect.active) bitPerfect.driver ?: "Dedicated output" else "AudioTrack",
        readings = if (stats == null) emptyList() else buildList {
            if (verifiedDedicated) {
                add("Decoded PCM" to listOfNotNull("${bitPerfect.sourceBits}-bit", rateText(bitPerfect.sourceRateHz), channelText(bitPerfect.channelCount)).joined())
                add("Active DAC output" to listOfNotNull(
                    when {
                        bitPerfect.validOutputBits < bitPerfect.sourceBits -> "${bitPerfect.validOutputBits}-bit precision in ${bitPerfect.outputBits}-bit PCM"
                        bitPerfect.sourceBits < bitPerfect.outputBits && bitPerfect.exact -> "${bitPerfect.sourceBits}-bit samples in ${bitPerfect.outputBits}-bit PCM"
                        else -> "${bitPerfect.outputBits}-bit PCM"
                    },
                    rateText(bitPerfect.sampleRateHz), channelText(bitPerfect.channelCount),
                ).joined())
                add("Changes" to buildList {
                    if (bitPerfect.sourceRateHz != bitPerfect.sampleRateHz) add("Resampled ${rateText(bitPerfect.sourceRateHz)} → ${rateText(bitPerfect.sampleRateHz)}")
                    if (bitPerfect.sourceBits > bitPerfect.validOutputBits) add("Reduced ${bitPerfect.sourceBits} → ${bitPerfect.validOutputBits} bit")
                    if (isEmpty() && !bitPerfect.exact) add(if (verifiedUsb) "PCM samples changed in the USB output path" else "PCM samples changed in the output path")
                }.joined())
            } else if (!bitPerfect.active) {
                add(pcmFormat to listOfNotNull(audioTrackEncoding, audioTrackRate?.let(::rateText)).joined())
                add(channelsLabel to channelText(outputStatus.actualChannelCount))
                add(stringResource(R.string.pipeline_buffers) to bufferText(outputStatus.bufferSize, outputStatus.actualEncoding, stats.channels ?: 2, audioTrackRate))
                if (outputStatus.floatFallback && audioTrackEncoding == "16-bit PCM") add("Output precision" to "32-bit float requested, 16-bit PCM active")
            }
            // The verdict, rather than the settings: whichever stage alters samples, or whether the route can carry the decoder's own encoding.
            if (verifiedDedicated || hasAudioTrackEvidence) add(
                (if (verifiedDedicated) "Bit-exact to DAC" else "Bit-exact to AudioTrack") to bitExactVerdict(
                    dsd = dsdRateHz != null,
                    bitPerfect = bitPerfect,
                    outputExact = outputStatus.outputExact,
                    outputExactDetail = outputStatus.outputExactDetail,
                    decodedRateHz = decodedRate,
                    outputRateHz = outputRate,
                    channelChanged = outputStatus.actualChannelCount?.let { count -> stats.channels?.let { it != count } } == true,
                    loudnessActive = loudnessActive,
                    eqActive = eqEnabled,
                    spatialActive = spatialAudio,
                    crossfeedActive = crossfeedOn,
                    bluetooth = outputStatus.routeKind == AudioRouting.Kind.BLUETOOTH,
                    bluetoothCodec = outputStatus.bluetoothTelemetry?.takeIf { it.hasNamedCodec }?.codecName,
                ),
            )
        },
        notes = if (stats == null || verifiedDedicated) emptyList()
        else listOf("Measured up to Android's mixer. What the mixer and the device do after that is not reported to apps, so it is not claimed here."),
    )

    val capability = outputStatus.usbEndpointFormat
    val device = BrioPipelineStage(
        stringResource(R.string.pipeline_output_device), Icons.Rounded.Speaker, bitPerfect.deviceName ?: outputStatus.deviceName.ifBlank { "System default" },
        readings = buildList {
            add("Route" to if (verifiedUsb) "USB" else when (outputStatus.routeKind) {
                AudioRouting.Kind.USB -> "USB"
                AudioRouting.Kind.WIRED -> "Wired"
                AudioRouting.Kind.BLUETOOTH -> "Bluetooth"
                AudioRouting.Kind.HDMI -> "HDMI"
                AudioRouting.Kind.PHONE -> "Built-in speaker"
                AudioRouting.Kind.OTHER -> "Audio output"
            })
            if (verifiedDedicated) {
                add("Transport" to (bitPerfect.driver ?: if (bitPerfect.dacOutputVerified) "Direct USB" else if (bitPerfect.androidMixerOutputVerified) "Android 14+ USB" else "Direct Hi-Res PCM"))
                add("USB volume" to when (bitPerfect.selectedVolumeMode) {
                    UsbVolumeMode.HARDWARE -> "DAC hardware"
                    UsbVolumeMode.SOFTWARE -> "Software (${(bitPerfect.appliedGain * 100).toInt()}%)"
                    UsbVolumeMode.FIXED -> "Fixed"
                    null -> null
                })
            }
            add(stringResource(R.string.pipeline_usb_mode) to when (bitPerfect.fallbackReason) {
                BitPerfectOutput.NO_ANDROID_MIXER_PROFILE -> stringResource(R.string.usb_standard_android)
                BitPerfectOutput.ANDROID_MIXER_FORMAT_MISMATCH -> stringResource(R.string.bit_perfect_usb_format_mismatch)
                BitPerfectOutput.ANDROID_MIXER_REJECTED -> stringResource(R.string.bit_perfect_usb_request_failed)
                else -> null
            })
            add("The device can take" to capability?.let(::formatUsbCapability))
            if (outputStatus.routeKind == AudioRouting.Kind.BLUETOOTH) {
                val bt = outputStatus.bluetoothTelemetry?.takeIf { it.isConnected }
                add("Bluetooth" to outputStatus.bluetoothProfile)
                add("Codec" to (bt?.takeIf { it.hasNamedCodec }?.codecName ?: "System managed"))
                add("Codec bits" to bt?.bitDepth?.let { "$it-bit" })
                add("Codec sample rate" to bt?.sampleRateHz?.let(::rateText))
                add("Codec bitrate" to bt?.bitrateLabel)
                add("Codec mode" to bt?.mode)
            }
            add("Inside the device" to "Not reported")
        },
        notes = listOfNotNull(capability?.let { "What it can take is Android's report about the device and may differ from what is playing." }),
    )

    CompositionLocalProvider(LocalReduceMotion provides still) {
        BrioPipeline(
            title = stringResource(R.string.audio_pipeline),
            score = fidelity.score.takeIf { stats != null },
            state = if (stats == null) "Nothing is playing" else fidelity.grade,
            detail = when {
                stats == null -> "Play a song to see the way its sound takes."
                fidelity.verification == AudioFidelity.Verification.MODIFIED -> "The sound is changed on its way to the output."
                fidelity.verification == AudioFidelity.Verification.VERIFIED -> "The exact decoded sound is sent to the DAC."
                fidelity.grade == AudioFidelity.GRADE_ORIGINAL -> "${fidelity.outputLabel}. ${fidelity.verificationDetail}."
                else -> "Checking the output…"
            },
            reasons = if (stats == null) emptyList() else fidelity.deductions.sortedByDescending { it.points }.map {
                (if (it.label == "Output cannot preserve decoded PCM precision") "PCM precision reduced during playback" else it.label) to it.points
            },
            note = "How untouched the sound leaves Brio, not how good the recording is." +
                if (stats?.isLossless == false) " This song is lossy: a compressed copy, however exactly it is played." else "",
            stages = listOf(source, decoder, processing, rate, output, device),
            playing = isPlaying,
            onClose = onDismiss,
            modifier = modifier.containSheetGestures(),
        )
    }
}

private fun List<String>.joined(): String? = joinToString(" · ").ifEmpty { null }

@Composable
private fun channelText(count: Int?): String? = when (count) {
    null, 0 -> null
    1 -> stringResource(R.string.mono)
    2 -> stringResource(R.string.stereo)
    else -> "$count ch"
}

/** How much sound the output holds ready; null while its size or rate is unknown. */
private fun bufferText(bytes: Int?, encoding: Int?, channels: Int, rateHz: Int?): String? {
    if (bytes == null || rateHz == null || rateHz <= 0) return null
    val perSample = when (encoding) {
        AudioFormat.ENCODING_PCM_FLOAT, AudioFormat.ENCODING_PCM_32BIT -> 4
        AudioFormat.ENCODING_PCM_24BIT_PACKED -> 3
        else -> 2
    }
    val frames = bytes / (perSample * channels.coerceAtLeast(1))
    return if (frames > 0) "${frames * 1000L / rateHz} ms" else null
}

/** Hairline separator between stages, indented to align with the text column and clear the signal lane. */
@Composable
internal fun PipelineRule(modifier: Modifier = Modifier.padding(start = 52.dp, end = 16.dp)) {
    Box(
        modifier
            .fillMaxWidth()
            .height(0.5.dp)
            .background(Color.White.copy(alpha = 0.14f)),
    )
}

/** Full-bleed closing action, [AlertAction]'s shape fixed to this screen's white-on-dark palette. */
@Composable
internal fun PipelineDoneAction(label: String, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(ACTION_HEIGHT)
            .background(
                if (pressed) Color.White.copy(alpha = 0.09f) else Color.Transparent,
            )
            .clickable(
                indication = null,
                interactionSource = interactionSource,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 17.sp,
                fontWeight = FontWeight.W600,
            ),
            color = Color.White,
        )
    }
}

/** 44100 -> "44.1 kHz", 2822400 -> "2.8224 MHz". */
private fun rateText(hz: Int): String =
    NerdStats.megahertzLabel(hz) ?: "${"%.1f".format(Locale.ROOT, hz / 1000f).removeSuffix(".0")} kHz"

internal fun formatUsbCapability(raw: String): String {
    var formatted = raw
        .replace("PCM32", "PCM 32-bit")
        .replace("PCM24", "PCM 24-bit")
        .replace("PCM16", "PCM 16-bit")
        .replace("Float32", "Float 32-bit")

    val hzRegex = Regex("""(\d+)\s*Hz""")
    formatted = hzRegex.replace(formatted) { matchResult ->
        val hz = matchResult.groupValues[1].toIntOrNull()
            ?: return@replace matchResult.value
        rateText(hz)
    }
    return formatted
}

/** Whether the equalizer has anything to do: switched on with every knob in the middle it changes nothing. */
@Composable
private fun equalizerRuns(): Boolean {
    val enabled by AppSettings.equalizerEnabled.collectAsStateWithLifecycle()
    val mode by AppSettings.equalizerMode.collectAsStateWithLifecycle()
    val tone by AppSettings.equalizerTone.collectAsStateWithLifecycle()
    val tuning by AppSettings.equalizerTuning.collectAsStateWithLifecycle()
    val balance by AppSettings.equalizerBalance.collectAsStateWithLifecycle()
    return remember(enabled, mode, tone, tuning, balance) { com.music.bitchord.playback.audio.equalizerShapes(enabled, mode, tone, com.music.bitchord.looks.BrioTuning(tuning), balance) }
}

/** What the equalizer is doing, by the tab that drives it: a preset's name is only true of the manual one. */
@Composable
private fun equalizerText(preset: com.music.bitchord.playback.EqualizerPreset): String {
    val mode by AppSettings.equalizerMode.collectAsStateWithLifecycle()
    val tone by AppSettings.equalizerTone.collectAsStateWithLifecycle()
    return when (mode) {
        com.music.bitchord.data.settings.EqualizerMode.TONE -> if (tone.neutral) "Flat" else "Bass %+.1f, mid %+.1f, treble %+.1f dB".format(java.util.Locale.ROOT, tone.bass, tone.mid, tone.treble)
        com.music.bitchord.data.settings.EqualizerMode.DYNAMIC -> "Tone pad"
        com.music.bitchord.data.settings.EqualizerMode.PARAMETRIC -> com.music.bitchord.looks.BrioTuning(AppSettings.equalizerTuning.value).let { t -> listOfNotNull("Parametric", t.name.ifBlank { null }, "${t.count} filters", "preamp %+.1f dB".format(java.util.Locale.ROOT, t.preampDb)).joinToString(", ") }
        com.music.bitchord.data.settings.EqualizerMode.MANUAL -> preset.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
}
