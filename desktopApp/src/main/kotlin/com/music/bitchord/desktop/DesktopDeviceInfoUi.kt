package com.music.bitchord.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.refined.DialogAction
import com.music.bitchord.ui.components.brioVerticalScroll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Opens one of Settings' audio pages from wherever the listener is; set by the window. */
internal object DesktopAudioPages {
    @Volatile var open: ((DesktopSettingsPage) -> Unit)? = null
}

/**
 * What is known about the output device, kept in three parts: what its driver and Windows say, what
 * the driver answers when asked about formats, and what Brio is really sending it now.
 */
@Composable
internal fun DesktopDeviceInfoPage(onDismiss: () -> Unit) {
    val selected by DesktopAudioDevices.selected.collectAsState()
    val changes by DesktopAudioDevices.changes.collectAsState()
    WatchPipeline()
    val pipeline by DesktopPlayerHost.pipeline.collectAsState()
    var again by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var details by remember { mutableStateOf<DesktopWindowsAudio.Details?>(null) }
    var asked by remember { mutableStateOf<DesktopWindowsAudio.Capabilities?>(null) }
    LaunchedEffect(selected, changes, again) {
        loading = true
        withContext(Dispatchers.IO) {
            val d = runCatching { DesktopWindowsAudio.details(selected) }.getOrNull()
            val c = runCatching { DesktopWindowsAudio.probe(selected) }.getOrNull()
            details = d
            asked = c
        }
        loading = false
    }
    DesktopDialogPanel(onDismiss = onDismiss, maxWidth = 560) {
        Column(
            desktopPanelBody(cardMax = 680.dp).brioVerticalScroll().padding(horizontal = panelInset(22.dp), vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Device information", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                if (loading) "Asking the driver…" else details?.name ?: DesktopAudioDevices.label(),
                color = DesktopSecondary, style = MaterialTheme.typography.bodyMedium,
            )

            InfoCard("In use now", "Read back from the output Brio opened.") {
                val live = pipeline.device
                if (pipeline.outputApi == null) InfoRow("State", "Nothing is playing")
                else {
                    InfoRow("Output", pipeline.outputApi)
                    InfoRow("Format", live?.let { "${if (it.isFloat) "32-bit float" else "${it.bits}-bit"} · ${DesktopStreamFormat.rateText(it.sampleRateHz)}" } ?: UNKNOWN)
                    InfoRow("Buffer", pipeline.bufferMillis?.let { "$it ms" } ?: UNKNOWN)
                    InfoRow("Samples reach the driver unchanged", if (pipeline.state() == PathState.UNMODIFIED) "Yes" else "Not verified")
                    pipeline.exclusiveRefusal?.let { InfoRow("Exclusive refused", it.reason) }
                }
            }

            InfoCard("Reported by Windows and the driver", "Names and versions as they give them. Brio cannot check them.") {
                val d = details
                InfoRow("Adapter", d?.adapter ?: UNKNOWN)
                InfoRow("Connection", connectionName(d?.bus) ?: UNKNOWN)
                InfoRow("Maker", d?.maker ?: UNKNOWN)
                InfoRow("Driver", listOfNotNull(d?.driverProvider, d?.driverVersion).joinToString(" ").ifBlank { UNKNOWN })
                InfoRow("Volume of its own", when (d?.hardwareVolume) { true -> "Yes"; false -> "No, Windows does it"; null -> UNKNOWN })
                InfoRow("Windows volume", d?.volumePercent?.let { "$it%${if (d.muted == true) ", muted" else ""}" } ?: UNKNOWN)
                InfoRow("Windows mixes at", asked?.mixRateHz?.let { "${DesktopStreamFormat.rateText(it)} · ${asked?.mixChannels ?: "?"} channels" } ?: UNKNOWN)
            }

            InfoCard(
                "Exclusive formats",
                "What the driver says it accepts in stereo. A driver may convert inside the device without saying so.",
            ) {
                val formats = asked?.formats.orEmpty()
                formats.forEach { (rate, depths) -> InfoRow(DesktopStreamFormat.rateText(rate), depths.joinToString(", ")) }
                if (formats.isEmpty()) InfoRow("Formats", if (loading) "…" else UNKNOWN)
                asked?.problem?.let {
                    val mine = pipeline.device?.exclusive == true && it == ExclusiveRefusal.IN_USE
                    InfoRow("Note", if (mine) "Brio itself is using the device exclusively. Pause and check again" else it.reason)
                }
            }

            InfoCard("Cannot be known from here", null) {
                val dop by DesktopAudioDevices.dopUpTo.collectAsState()
                InfoRow("DSD input (DoP)", if (dop > 0) "Unverified. You turned it on up to DSD$dop" else "Unverified. Brio converts DSD to PCM")
                InfoRow("Processing inside the device", UNKNOWN)
                InfoRow("DAC chip", UNKNOWN)
            }

            val own = DesktopAudioDevices.ownSettings(selected)
            if (selected != DesktopAudioDevices.SYSTEM_DEFAULT) {
                Text(
                    if (own == null) "This device follows Brio's general output settings. Change one while it is chosen and it is remembered for this device."
                    else "This device has output settings of its own, used whenever it is chosen.",
                    color = DesktopSecondary, style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(Modifier.fillMaxWidth(), Arrangement.End) { DialogAction("Check again", { again++ }, !loading) }
        }
    }
}

private const val UNKNOWN = "Unknown"

@Composable
internal fun InfoCard(title: String, note: String?, content: @Composable () -> Unit) {
    Spacer(Modifier.height(4.dp))
    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = PanelInk)
    note?.let { Text(it, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall) }
    Column(Modifier.fillMaxWidth().desktopCardInset(RoundedCornerShape(12.dp)).padding(vertical = 4.dp)) { content() }
}

@Composable
internal fun InfoRow(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    val dim = value == UNKNOWN || value.startsWith("Not ver") || value.startsWith("Unver")
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp), Arrangement.spacedBy(14.dp)) {
        Text(label, Modifier.weight(1f), DesktopSecondary, style = MaterialTheme.typography.bodySmall)
        Text(
            value, Modifier.weight(1.2f), if (dim) PanelInk.copy(alpha = 0.55f) else PanelInk,
            style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End,
        )
    }
}
