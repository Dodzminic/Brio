package com.music.bitchord.desktop

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * When a better copy of a song may take over. Two switches in Settings, of which one at most is on,
 * as on Android. The names are the ones 1.22.9 saved, so its choices carry over.
 */
internal enum class QualityUpgrade(val label: String) {
    AUTOMATIC("Seamless Quality Upgrade"),
    WAIT("Direct Source Stream"),
    /** Both off: a song that has started never changes copy. */
    NEXT_TRACK("no mid-song upgrades"),
}

/**
 * The listener's choice of [QualityUpgrade], and the rules it implies. Only what happens between
 * copies changes: the chosen audio quality and the music's own samples do not.
 */
internal object DesktopQualityUpgrade {
    private const val KEY = "quality_upgrade"

    /** How long [QualityUpgrade.WAIT] holds a song back for its better copy; Android's limit. */
    const val WAIT_MS = 15_000L

    val mode = MutableStateFlow(stored(DesktopPersistence().string(KEY)))

    /** 1.22.9's "Standard streaming" never switched either, so it becomes both switches off. */
    fun stored(name: String): QualityUpgrade =
        if (name == "STANDARD") QualityUpgrade.NEXT_TRACK else DesktopAnalogSkins.parse(name, QualityUpgrade.AUTOMATIC)

    /** Turns one of the two switches; turning one on turns the other off. */
    fun set(choice: QualityUpgrade, on: Boolean) {
        val chosen = if (on) choice else QualityUpgrade.NEXT_TRACK
        DesktopPersistence().saveString(KEY, chosen.name)
        mode.value = chosen
    }

    /**
     * Whether the playing song may change copy now. Never on WASAPI Exclusive: two different
     * encodings cannot be joined there without altering samples, and the device may have to
     * change rate mid-song, so the better copy waits for the next song instead.
     */
    fun midSongAllowed(mode: QualityUpgrade, exclusive: Boolean): Boolean =
        mode == QualityUpgrade.AUTOMATIC && !exclusive
}

/** Settings > Audio quality: when a better copy may take over from the one playing. */
@androidx.compose.runtime.Composable
internal fun QualityUpgradeSettings() {
    val mode by DesktopQualityUpgrade.mode.collectAsState()
    SettingsToggle(
        DesktopStrings["direct_source_stream", "Direct Source Stream"],
        DesktopStrings[
            "d_direct_source_stream_detail",
            "Waits up to 15 seconds for your own source before a song starts, then falls back to YouTube Music",
        ],
        mode == QualityUpgrade.WAIT,
    ) { DesktopQualityUpgrade.set(QualityUpgrade.WAIT, it) }
    SettingsToggle(
        DesktopStrings["seamless_quality_upgrade", "Seamless Quality Upgrade"],
        DesktopStrings[
            "d_seamless_quality_upgrade_detail",
            "Prepares better audio in the background and switches when it is safe. " +
                "With WASAPI Exclusive, from the next song.",
        ],
        mode == QualityUpgrade.AUTOMATIC,
    ) { DesktopQualityUpgrade.set(QualityUpgrade.AUTOMATIC, it) }
}

/** Saves the recent playback log, cleaned of addresses and keys, for a bug report. */
@androidx.compose.runtime.Composable
internal fun PlaybackDiagnosticsExport() {
    var saved by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Spacer(Modifier.height(12.dp))
    androidx.compose.material3.OutlinedButton(
        onClick = {
            scope.launch {
                val path = withContext(Dispatchers.IO) { DesktopTrackLog.exportDiagnostics() }
                saved = path?.let { "Saved to $it" } ?: "Nothing to save yet: play a song first."
            }
        },
    ) { Text("Export playback diagnostics") }
    saved?.let { Text(it, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall) }
}
