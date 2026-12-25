package com.music.bitchord.desktop

import com.music.bitchord.desktop.refined.BrioSwitch
import com.music.bitchord.ui.components.brioVerticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.icons.BitChordIcons

/**
 * Where playback is sent. Android routes through `AudioManager`; here the choice is a mixer.
 *
 * Enumerated when the dialog opens rather than held: devices come and go with what is plugged in.
 */
@Composable
internal fun DesktopAudioOutputDialog(onDismiss: () -> Unit, onOpenPipeline: () -> Unit) {
    val selected by DesktopAudioDevices.selected.collectAsState()
    val changes by DesktopAudioDevices.changes.collectAsState()
    val devices = remember(changes) { DesktopAudioDevices.available() }
    DesktopDialogPanel(onDismiss = onDismiss, maxWidth = 440) {
        Column(
            desktopPanelBody(cardMax = 680.dp).brioVerticalScroll()
                .padding(horizontal = panelInset(22.dp), vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                DesktopStrings["audio_output", "Audio output"],
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                DesktopStrings["d_audio_output_subtitle", "Changes take effect immediately."],
                color = DesktopSecondary,
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(10.dp))
            if (DesktopPlatform.isWindows) {
                val exclusive by DesktopAudioDevices.exclusive.collectAsState()
                Row(Modifier.fillMaxWidth().padding(horizontal = panelInset(12.dp)), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 10.dp)) {
                        Text("WASAPI Exclusive")
                        Text(
                            "Matches the song’s sample rate when supported. Other apps may be silent. Brio uses shared mode if needed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = DesktopSecondary,
                        )
                        Text(EXCLUSIVE_BYPASSES, Modifier.padding(top = 4.dp), DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    BrioSwitch(exclusive, DesktopLouderGate::setExclusive)
                }
                WatchPipeline()
                val refused = DesktopPlayerHost.pipeline.collectAsState().value.exclusiveRefusal
                if (exclusive && refused != null) Text(
                    "${refused.reason}. Playing in shared mode.",
                    Modifier.padding(horizontal = panelInset(12.dp), vertical = 4.dp),
                    style = MaterialTheme.typography.bodySmall, color = PanelInk,
                )
            }
            OutputRow(
                name = DesktopStrings["d_system_default", "System default"],
                description = "",
                chosen = selected == DesktopAudioDevices.SYSTEM_DEFAULT,
            ) {
                DesktopLouderGate.select(DesktopAudioDevices.SYSTEM_DEFAULT)
                onDismiss()
            }
            devices.forEach { device ->
                OutputRow(device.name, device.description, chosen = selected == device.id) {
                    DesktopLouderGate.select(device.id)
                    onDismiss()
                }
            }
            Spacer(Modifier.height(6.dp))
            // The way into the pipeline readout, as Android's output sheet drills into it.
            OutputRow(
                name = DesktopStrings["d_fidelity_and_pipeline", "Fidelity & audio pipeline"],
                description = "Every step between the file and the device",
                chosen = false,
                onClick = onOpenPipeline,
            )
            DesktopAudioPages.open?.let { open ->
                OutputRow("Device information", "What the device reports, and what is really in use", false) {
                    onDismiss()
                    open(DesktopSettingsPage.DEVICE_INFO)
                }
            }
            DesktopPlayerHost.openEqualizer?.let { openEq ->
                OutputRow(
                    name = DesktopStrings["audio_effects", "Equalizer & effects"],
                    description = DesktopStrings["audio_effects_subtitle", "Shape the sound with the equalizer"],
                    chosen = false,
                    onClick = openEq,
                )
            }
        }
    }
}

@Composable
private fun OutputRow(name: String, description: String, chosen: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .desktopRowClickable(onClick = onClick)
            .padding(horizontal = panelInset(12.dp), vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (description.isNotBlank()) {
                Text(
                    description,
                    color = DesktopSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (chosen) {
            Spacer(Modifier.width(10.dp))
            Icon(BitChordIcons.Check, null, tint = PanelInk, modifier = Modifier.size(18.dp))
        }
    }
}

/** Said wherever exclusive output is turned on. Brio cannot see whether such an equalizer is installed or working. */
internal const val EXCLUSIVE_BYPASSES =
    "Exclusive mode bypasses the Windows audio mixer and system-wide audio effects, including Equalizer APO and Peace. " +
        "Use Shared mode if you want to keep external equalizer processing."
