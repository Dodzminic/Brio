package com.music.bitchord.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.FilterChip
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
import kotlinx.coroutines.flow.StateFlow

/** When a better copy of a song that is already playing may take over. */
internal enum class QualityUpgrade(val label: String, val detail: String) {
    AUTOMATIC(
        "Automatic (Safe)",
        "Moves to a better copy during a song only when it can join without a break. " +
            "With WASAPI Exclusive the better copy waits for the next song.",
    ),
    NEXT_TRACK(
        "Next song only",
        "Never changes the copy in the middle of a song. The next song is prepared on the best copy found.",
    ),
    WAIT(
        "Wait for best quality",
        "Waits up to a few seconds for the best copy before a song starts.",
    ),
    STANDARD(
        "Standard streaming",
        "Plays the first copy found and never switches.",
    ),
}

/**
 * The listener's choice of [QualityUpgrade], and the rules it implies. Only what happens between
 * copies changes: the chosen audio quality and the music's own samples do not.
 */
internal object DesktopQualityUpgrade {
    private const val KEY = "quality_upgrade"

    /** How long [QualityUpgrade.WAIT] holds a song back for its better copy. */
    const val WAIT_MS = 8_000L

    private val _mode = MutableStateFlow(DesktopAnalogSkins.parse(DesktopPersistence().string(KEY), QualityUpgrade.AUTOMATIC))
    val mode: StateFlow<QualityUpgrade> = _mode

    fun set(mode: QualityUpgrade) {
        DesktopPersistence().saveString(KEY, mode.name)
        _mode.value = mode
    }

    /**
     * Whether the playing song may change copy now. Never on WASAPI Exclusive: two different
     * encodings cannot be joined there without altering samples, and the device may have to
     * change rate mid-song, so the better copy waits for the next song instead.
     */
    fun midSongAllowed(mode: QualityUpgrade, exclusive: Boolean): Boolean =
        mode == QualityUpgrade.AUTOMATIC && !exclusive

    /** Whether a better copy is looked for at all. */
    fun searches(mode: QualityUpgrade): Boolean = mode != QualityUpgrade.STANDARD
}

/** Settings > Audio quality: when a better copy may take over from the one playing. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@androidx.compose.runtime.Composable
internal fun QualityUpgradeSetting() {
    val mode by DesktopQualityUpgrade.mode.collectAsState()
    Spacer(Modifier.height(16.dp))
    Text("Quality upgrades", style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        QualityUpgrade.entries.forEach { option ->
            FilterChip(
                colors = desktopChipColors(),
                selected = mode == option,
                onClick = { DesktopQualityUpgrade.set(option) },
                label = { Text(option.label) },
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    Text(mode.detail, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
    PlaybackDiagnosticsExport()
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
