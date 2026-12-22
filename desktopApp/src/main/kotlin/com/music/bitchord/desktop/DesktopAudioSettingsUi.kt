package com.music.bitchord.desktop

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.refined.DialogAction
import com.music.bitchord.desktop.refined.SettingsChoice
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** A title, what it does, and a control under them, hidden by a search that does not match. */
@Composable
internal fun AudioSetting(title: String, detail: String, content: @Composable () -> Unit) {
    if (!settingsRowVisible(title, detail)) return
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(detail, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

/** A slider that is only acted on when it is let go, for settings that reopen the output. */
@Composable
internal fun ReleasedSlider(value: Float, range: ClosedFloatingPointRange<Float>, label: (Float) -> String, onDone: (Float) -> Unit) {
    var moving by remember(value) { mutableStateOf(value) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        DesktopBareSlider(moving, { moving = it }, Modifier.weight(1f), range, onValueChangeFinished = { onDone(moving) })
        Text(label(moving), Modifier.padding(start = 12.dp), DesktopSecondary, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun PureModeSettings() {
    val on by DesktopPureMode.active.collectAsState()
    SettingsToggle(
        "Pure Mode",
        "Plays each song at its own rate in exclusive mode and leaves out the equalizer, volume leveling, mixing and every other effect. " +
            "Your settings come back when you turn it off.",
        on, DesktopLouderGate::setPureMode,
    )
    if (!on) return
    val pipeline by DesktopPlayerHost.pipeline.collectAsState()
    if (settingsRowVisible("Pure Mode")) Text(
        listOfNotNull(
            pipeline.state()?.label ?: "Nothing is playing",
            pipeline.exclusiveRefusal?.let { "Exclusive mode was refused: ${it.reason}" },
            "Brio's volume is still in charge of the level; set it to 100% for untouched samples".takeIf { pipeline.appVolume != 1f },
        ).joinToString(". ") + ".",
        Modifier.padding(bottom = 12.dp), DesktopSecondary, style = MaterialTheme.typography.bodySmall,
    )
}

/** How much sound the device holds. For the selected device, as every output setting is. */
@Composable
internal fun OutputBufferSetting() {
    if (!DesktopPlatform.isWindows) return
    val buffer by DesktopAudioDevices.buffer.collectAsState()
    val custom by DesktopAudioDevices.customBufferMs.collectAsState()
    AudioSetting("Output buffer", "How much sound is kept ready for the device. It does not change the quality.") {
        SettingsChoice(OutputBuffer.entries, buffer, DesktopAudioDevices::setBuffer) { it.label }
        if (buffer == OutputBuffer.CUSTOM) ReleasedSlider(
            custom.toFloat(), OutputDeviceSettings.MIN_MS.toFloat()..OutputDeviceSettings.MAX_MS.toFloat(), { "${it.roundToInt()} ms" },
        ) { DesktopAudioDevices.setCustomBufferMs(it.roundToInt()) }
        Text(buffer.detail, Modifier.padding(top = 8.dp), DesktopSecondary, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun DsdRateSetting() {
    val rate by DesktopDsd.pcmRate.collectAsState()
    AudioSetting("DSD files", "Brio converts DSD to PCM. This is the rate it converts to, from the next song on.") {
        SettingsChoice(DesktopDsd.PcmRate.entries, rate, DesktopDsd::setPcmRate) { it.label }
        Text(rate.detail, Modifier.padding(top = 8.dp), DesktopSecondary, style = MaterialTheme.typography.bodySmall)
    }
}

/** Crossfeed and the impulse response; both off until chosen. */
@Composable
internal fun DspSettings() {
    val level by DesktopDspSettings.crossfeed.collectAsState()
    AudioSetting("Crossfeed", "For headphones: lets a little of each side reach the other ear, as speakers do. Eases hard left and right panning.") {
        SettingsChoice(DesktopCrossfeed.Level.entries, level, DesktopDspSettings::setCrossfeed) { it.label }
    }

    val on by DesktopDspSettings.impulseOn.collectAsState()
    val name by DesktopDspSettings.impulseName.collectAsState()
    val loaded by DesktopDspSettings.impulse.collectAsState()
    val problem by DesktopDspSettings.impulseProblem.collectAsState()
    val scope = rememberCoroutineScope()
    val title = "Impulse response"
    val about = "Plays the music through a recorded response: a room, a headphone correction or a filter."
    // Only the page's own reader wants its length; playing it loads it by itself.
    LaunchedEffect(name) { DesktopDspSettings.load() }
    if (name.isNotBlank()) SettingsToggle(title, about, on, DesktopDspSettings::setImpulseOn)
    AudioSetting(if (name.isBlank()) title else "Impulse response file", if (name.isBlank()) about else name) {
        loaded?.let {
            Text(
                "${if (it.channels.size == 1) "Mono" else "Stereo"} · ${DesktopStreamFormat.rateText(it.sampleRate)} · ${"%.2f".format(it.seconds)} s. " +
                    "Brio adds no delay; the file's own is ${"%.1f".format(it.delayMs)} ms.",
                Modifier.padding(bottom = 8.dp), DesktopSecondary, style = MaterialTheme.typography.bodySmall,
            )
        }
        problem?.let { Text(it, Modifier.padding(bottom = 8.dp), MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        Row {
            DialogAction(if (name.isBlank()) "Choose a file" else "Choose another", {
                scope.launch {
                    DesktopFolderPicker.file("Choose an impulse response", "Impulse responses", "wav", "flac", "aiff", "aif")
                        ?.let { DesktopDspSettings.import(it) }
                }
            })
        }
    }
}

/** The opt-in measuring of every local file, which works in the background at the lowest priority. */
@Composable
internal fun MeasureMyMusic(songs: () -> List<com.music.bitchord.data.model.Song>) {
    val scan by DesktopSoundReport.scan.collectAsState()
    AudioSetting(
        "Measure my music",
        "Works out the loudness of every file in Local Music, for ReplayGain's Measure choice and the Audio analysis page. Your files are only read.",
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val now = scan
            if (now == null) DialogAction("Start", {
                DesktopSoundReport.scan(
                    songs().mapNotNull { song ->
                        DesktopDownloadManager.savedFile(song)?.let { it to DesktopCueSheet.segmentOf(song.videoId) }
                    },
                )
            }) else {
                DialogAction("Stop", DesktopSoundReport::stopScan)
                Text("${now.first} of ${now.second}", Modifier.padding(start = 12.dp), DesktopSecondary, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
