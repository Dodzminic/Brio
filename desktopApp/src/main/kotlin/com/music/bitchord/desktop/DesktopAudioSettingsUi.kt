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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
            "System-wide effects such as Equalizer APO and Peace are bypassed".takeIf { pipeline.device?.exclusive == true },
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
    val device by DesktopAudioDevices.selected.collectAsState()
    val changes by DesktopAudioDevices.changes.collectAsState()
    val exclusive by DesktopAudioDevices.exclusive.collectAsState()
    val pure by DesktopPureMode.active.collectAsState()
    val dopUpTo by DesktopAudioDevices.dopUpTo.collectAsState()
    val pipeline by DesktopPlayerHost.pipeline.collectAsState()
    var output by remember { mutableStateOf<DesktopDsd.Output?>(null) }
    // The driver is asked, so never on the UI thread.
    LaunchedEffect(device, changes, exclusive, pure, dopUpTo) {
        output = withContext(Dispatchers.IO) {
            runCatching { DesktopDsd.currentOutput(DesktopAudioDevices.wantsExclusive, 1f, 1f) }.getOrNull()
        }
    }
    @Composable
    fun Small(text: String) = Text(text, Modifier.padding(top = 8.dp), DesktopSecondary, style = MaterialTheme.typography.bodySmall)
    AudioSetting("DSD to PCM rate", "The rate DSD files are turned into PCM at. If your device does not take it, Brio uses the next lower one. Applies from the next song.") {
        SettingsChoice(DesktopDsd.PcmRate.entries, rate, DesktopDsd::setPcmRate) { it.label }
        Small(rate.detail)
        output?.let { Small("On ${DesktopAudioDevices.label()}: ${DesktopDsd.summary(rate, it)}.") }
        if (pipeline.isDsd) pipeline.outputLine?.let { now ->
            Small("Playing now: ${pipeline.sourceFormat?.codecLabel} as $now." + pipeline.dsdNote?.let { " $it." }.orEmpty())
        }
    }
    if (!DesktopPlatform.isWindows) return
    AudioSetting(
        "DSD output",
        "DSD over PCM (DoP) sends the file's own DSD to a DAC that reads it, in WASAPI Exclusive. Not yet verified with a real DAC. Kept for each device.",
    ) {
        if (device == DesktopAudioDevices.SYSTEM_DEFAULT) {
            Small("Brio turns DSD into PCM. To use DoP, first choose your DAC by name as the output device; the system default can change to another device.")
        } else {
            SettingsChoice(DesktopDsd.DOP_CHOICES, dopUpTo, DesktopLouderGate::setDopUpTo) { if (it == 0) "DSD to PCM" else "DoP up to DSD$it" }
            if (dopUpTo > 0 && !exclusive && !pure) Small("DoP needs WASAPI Exclusive, which is off. DSD plays as PCM until you turn it on.")
        }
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
