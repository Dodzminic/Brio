@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.music.bitchord.ios

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.music.bitchord.data.NerdStats
import com.music.bitchord.looks.BrioCrossfeed
import com.music.bitchord.looks.BrioPipeline
import com.music.bitchord.looks.BrioPipelineStage
import com.music.bitchord.looks.BrioTuning
import com.music.bitchord.ui.player.AudioOutputKind
import com.music.bitchord.ui.player.qualityForm
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private fun rate(hz: Int) = if (hz % 1000 == 0) "${hz / 1000} kHz" else "${(hz / 100.0).roundToInt() / 10.0} kHz"
private fun channels(n: Int?) = when (n) { null, 0 -> null; 1 -> "Mono"; 2 -> "Stereo"; else -> "$n channels" }

/**
 * The way the sound takes, by what the file, Apple's decoder and the engine report. iOS tells an app what its engine hands
 * over and the rate the phone's output runs at, and nothing about the device after that; it is said so, never guessed.
 */
@Composable
internal fun Pipeline(onClose: () -> Unit) = Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, usePlatformInsets = false)) {
    val now by Player.now.collectAsState()
    val stats by NerdStats.current.collectAsState()
    val outputs by Outputs.list.collectAsState()
    val heard by produceState<Heard?>(null) { while (true) { value = Player.heard(); delay(1_000) } }
    val sessionRate by produceState(Outputs.sessionRate) { while (true) { value = Outputs.sessionRate; delay(1_000) } }
    val equalizer by Settings.equalizer.flow.collectAsState()
    val tone by Player.tone.flow.collectAsState()
    val parametric by Settings.parametric.flow.collectAsState()
    val across by Settings.crossfeed.flow.collectAsState()
    val volume by Settings.volume.flow.collectAsState()

    val format = now.format
    val device = outputs.firstOrNull { it.isActive }
    val tuning = BrioTuning(parametric)
    val toned = equalizer == Equalizer.TONE && !tone.neutral
    val tuned = equalizer == Equalizer.PARAMETRIC && !tuning.idle
    val crossed = across != BrioCrossfeed.OFF
    val quieter = volume < 1f
    val wireless = device?.kind == AudioOutputKind.BLUETOOTH
    val resampled = format != null && heard?.engineRuns == true && sessionRate != null && sessionRate != format.sampleRateHz

    // The same points Android takes off for the same things.
    val reasons = if (format == null) emptyList() else listOfNotNull(
        ("Converted by your server" to -12).takeIf { format.converted },
        ("Bluetooth encodes the sound again" to -12).takeIf { wireless },
        ("iOS changes the sample rate" to -8).takeIf { resampled },
        ("Equalizer" to -8).takeIf { toned || tuned },
        ("Crossfeed" to -8).takeIf { crossed },
        ("Brio's volume is below full" to -4).takeIf { quieter },
    )
    val changes = listOf(toned || tuned, crossed, quieter).count { it }
    val codec = NerdStats.codecLabel(stats?.mimeType)

    BrioPipeline(
        title = now.song?.title ?: "Nothing is playing", score = if (format == null) null else 100 + reasons.sumOf { it.second },
        state = when { format == null -> "No song"; changes > 0 -> "Changed by Brio"; wireless -> "Encoded for Bluetooth"; resampled -> "Resampled by iOS"; else -> "Unchanged by Brio" },
        detail = when {
            format == null -> "Play a song to see the way its sound takes."
            format.converted -> "Converted by your server, because this device cannot open the original. What is heard is a lossy copy."
            format.lossless -> "The file is lossless. What reaches your ears depends on every step below."
            else -> "The file is lossy: what its encoder left out cannot come back."
        },
        reasons = reasons,
        note = "Measured up to iOS. What the device and your headphones do after that is not reported to apps, so it is not claimed here.",
        stages = listOf(
            BrioPipelineStage("Source", Icons.Rounded.LibraryMusic, codec, quality = stats?.qualityForm(), readings = if (format == null) emptyList() else listOf(
                "Format" to if (format.converted) "Lossy, converted by your server" else if (format.lossless) "Lossless" else "Lossy", "Bit depth" to format.bits.takeIf { it > 0 }?.let { "$it-bit" }, "Sample rate" to rate(format.sampleRateHz),
                "Bitrate" to stats?.bitrateKbps?.let { "about $it kbps" }, "Channels" to channels(format.channels),
                "From" to if (now.song?.videoId?.startsWith(LocalFiles.OWN) == true) "A file on this device" else "Your private server",
            )),
            BrioPipelineStage("Decoder", Icons.Rounded.Memory, if (format == null) null else "32-bit float", readings = if (format == null) emptyList() else listOf("Decoder" to "Apple Core Audio", "Sample rate" to rate(format.sampleRateHz), "Channels" to channels(format.channels))),
            BrioPipelineStage("Digital processing", Icons.Rounded.Equalizer, if (format == null) null else when (changes) { 0 -> "No effects"; 1 -> "1 change"; else -> "$changes changes" }, readings = if (format == null) emptyList() else listOf(
                "Equalizer" to when { toned -> "Tone, by Apple's filters"; tuned -> "Parametric, ${tuning.count} filters"; else -> null },
                "Level before it" to tuning.preampDb.takeIf { tuned }?.let { "${(it * 10).roundToInt() / 10.0} dB" },
                "Crossfeed" to across.name.lowercase().replaceFirstChar { it.uppercase() }.takeIf { crossed },
                "Clipping protection" to when { heard?.shaping != true -> null; heard?.limiting == true -> "Holding a peak"; else -> "Ready, not needed now" },
                "Volume in Brio" to "${(volume * 100).roundToInt()}%",
            ), notes = if (changes == 0 && format != null) listOf("No equalizer, crossfeed or volume change is running.") else emptyList()),
            BrioPipelineStage("Sample rate", Icons.Rounded.GraphicEq, when { format == null -> null; heard?.engineRuns != true || sessionRate == null -> "Not reported"; resampled -> "${rate(format.sampleRateHz)} → ${rate(sessionRate!!)}"; else -> "No change" }, readings = if (format == null) emptyList() else listOf(
                "In Brio" to "Unchanged", "In iOS" to if (heard?.engineRuns != true || sessionRate == null) null else if (resampled) "${rate(format.sampleRateHz)} → ${rate(sessionRate!!)}" else "Unchanged",
            )),
            BrioPipelineStage("Output", Icons.Rounded.Tune, if (format == null) null else "AVAudioEngine", readings = if (format == null) emptyList() else listOf(
                "PCM format" to "32-bit float".takeIf { heard?.engineRuns == true }, "Sample rate" to heard?.outputRate?.let(::rate), "Channels" to channels(heard?.outputChannels),
            ), notes = if (format == null) emptyList() else listOf("iOS mixes this with the device's other sounds. No app can go around that, so Brio never calls it bit-perfect.")),
            BrioPipelineStage("Device", Icons.Rounded.Speaker, device?.name, readings = listOf(
                "Route" to when (device?.kind) { null -> null; AudioOutputKind.PHONE -> "Built-in speaker"; AudioOutputKind.WIRED -> "Wired"; AudioOutputKind.USB -> "USB"; AudioOutputKind.BLUETOOTH -> "Bluetooth"; AudioOutputKind.HDMI -> "HDMI"; AudioOutputKind.OTHER -> "Audio output" },
                "Rate of the output" to sessionRate?.let(::rate), "Bit depth" to null,
            )),
        ),
        playing = now.playing, onClose = onClose,
    )
}
