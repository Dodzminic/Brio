package com.music.bitchord.desktop

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.workspace.BrioWorkspace
import com.music.bitchord.desktop.workspace.Workspaces
import com.music.bitchord.desktop.refined.SettingsChoice

/** Settings > Appearance > Performance: the three profiles, and what the chosen one does. */
@Composable
internal fun PerformanceProfileSetting() {
    val title = DesktopStrings["d_performance", "Performance"]
    val promise = DesktopStrings[
        "d_performance_subtitle",
        "Performance profiles affect visual effects and resource usage, not audio quality.",
    ]
    val profile by DesktopPerformance.profile.collectAsState()
    if (!settingsRowVisible(title, promise + DesktopPerformanceProfile.entries.map { it.label() })) return
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text(title, fontWeight = FontWeight.Medium)
        Text(promise, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(10.dp))
        SettingsChoice(DesktopPerformanceProfile.entries, profile, { DesktopPerformance.set(it) }) { it.label() }
        Spacer(Modifier.height(8.dp))
        Text(profile.detail(), color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
    }
}

private fun DesktopPerformanceProfile.label(): String = when (this) {
    DesktopPerformanceProfile.EFFICIENCY -> DesktopStrings["d_performance_efficiency", "Efficiency"]
    DesktopPerformanceProfile.BALANCED -> DesktopStrings["d_performance_balanced", "Balanced"]
    DesktopPerformanceProfile.MAXIMUM -> DesktopStrings["d_performance_maximum", "Maximum Visual Quality"]
}

private fun DesktopPerformanceProfile.detail(): String = when (this) {
    DesktopPerformanceProfile.EFFICIENCY -> DesktopStrings[
        "d_performance_efficiency_detail",
        "For older laptops. Glass, blur, grain, the cover glow and animations are off, and fewer covers are kept in memory. Your own choices come back with another profile",
    ]
    DesktopPerformanceProfile.BALANCED -> DesktopStrings[
        "d_performance_balanced_detail",
        "Recommended. The full look, with effects that rest when nothing is happening",
    ]
    DesktopPerformanceProfile.MAXIMUM -> DesktopStrings[
        "d_performance_maximum_detail",
        "Sharper covers and movement at your screen's full rate. Uses more memory and graphics",
    ]
}

/** Which workspace Brio opens in: the one it was closed in, or always the same one. */
@Composable
internal fun WorkspaceStartSetting(workspaces: Workspaces) {
    val title = DesktopStrings["ws_start", "Open Brio in"]
    val detail = DesktopStrings["ws_start_subtitle", "The workspace you see first. Switch any time from the logo"]
    if (!settingsRowVisible(title, detail + BrioWorkspace.entries.map { it.label })) return
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text(title, fontWeight = FontWeight.Medium)
        Text(detail, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(10.dp))
        SettingsChoice(listOf(null) + BrioWorkspace.entries, workspaces.startsIn, workspaces::startIn) { it?.label ?: DesktopStrings["ws_start_last", "Last used"] }
    }
}
