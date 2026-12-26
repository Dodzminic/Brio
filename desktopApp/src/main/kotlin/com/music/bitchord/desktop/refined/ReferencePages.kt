package com.music.bitchord.desktop.refined

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopAudioOutputDialog
import com.music.bitchord.desktop.DesktopDestination
import com.music.bitchord.desktop.DesktopDeviceInfoPage
import com.music.bitchord.desktop.EqualizerFacePage
import com.music.bitchord.desktop.DesktopPlayerHost
import com.music.bitchord.desktop.DesktopSettingsPage
import com.music.bitchord.desktop.DesktopSettingsPageFrame
import com.music.bitchord.desktop.DesktopVolumeLevelingSettings
import com.music.bitchord.desktop.DsdRateSetting
import com.music.bitchord.desktop.DspSettings
import com.music.bitchord.desktop.EqualizerPresetSettings
import com.music.bitchord.desktop.ListeningProfileSettings
import com.music.bitchord.desktop.LocalDesktopPanelHasBack
import com.music.bitchord.desktop.LocalDesktopPanelIsPage
import com.music.bitchord.desktop.OutputBufferSetting
import com.music.bitchord.desktop.PureModeSettings
import com.music.bitchord.desktop.SettingsGroup
import com.music.bitchord.desktop.SettingsNavigationRow
import com.music.bitchord.desktop.desktopPanelBody
import com.music.bitchord.ui.components.brioVerticalScroll

/** What Brio Reference's pages need from the window. */
internal class ReferenceArgs(
    val bottom: Dp,
    val go: (DesktopDestination) -> Unit,
    val analysis: @Composable (onDismiss: () -> Unit) -> Unit,
    val localSongs: () -> List<Song>,
    val onAudioSettings: () -> Unit,
)

/** The page of Brio Reference that shows what [page] of Settings does. */
internal fun referencePageOf(page: DesktopSettingsPage): DesktopDestination? = when (page) {
    DesktopSettingsPage.EQUALIZER -> DesktopDestination.REFERENCE_EQUALIZER
    DesktopSettingsPage.AUDIO_OUTPUT -> DesktopDestination.REFERENCE_OUTPUT
    DesktopSettingsPage.ANALYSIS -> DesktopDestination.REFERENCE_ANALYSIS
    DesktopSettingsPage.DEVICE_INFO -> DesktopDestination.REFERENCE_DEVICE
    else -> null
}

/**
 * Brio Reference: the same audio screens and the same settings that Settings and the player open,
 * each a page of its own. It keeps nothing itself, so the two can never disagree.
 */
@Composable
internal fun ReferencePage(page: DesktopDestination, args: ReferenceArgs) {
    CompositionLocalProvider(LocalDesktopPanelIsPage provides true, LocalDesktopPanelHasBack provides false) {
        Box(Modifier.fillMaxSize().padding(bottom = args.bottom)) {
            when (page) {
                DesktopDestination.REFERENCE_SOUND -> SoundPage(args)
                DesktopDestination.REFERENCE_EQUALIZER -> EqualizerFacePage(onPipeline = { args.go(DesktopDestination.REFERENCE) })
                DesktopDestination.REFERENCE_OUTPUT -> DesktopAudioOutputDialog(onDismiss = {}, onOpenPipeline = { args.go(DesktopDestination.REFERENCE) })
                DesktopDestination.REFERENCE_ANALYSIS -> args.analysis {}
                DesktopDestination.REFERENCE_DEVICE -> DesktopDeviceInfoPage(onDismiss = {})
                else -> DesktopPlayerHost.pipelineDialog?.invoke {}
            }
        }
    }
}

@Composable
private fun SoundPage(args: ReferenceArgs) = DesktopSettingsPageFrame {
    Column(desktopPanelBody(cardMax = 0.dp, fill = true).brioVerticalScroll().padding(top = 22.dp, end = 12.dp, bottom = 22.dp)) {
        Text("Sound", Modifier.padding(bottom = 16.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        SettingsGroup("Pure Mode", Icons.Rounded.Verified) { PureModeSettings() }
        SettingsGroup("Listening profiles", Icons.Rounded.Headphones) { ListeningProfileSettings() }
        SettingsGroup("Equalizer presets", Icons.Rounded.GraphicEq) { EqualizerPresetSettings() }
        SettingsGroup("Crossfeed and impulse response", Icons.Rounded.Equalizer) { DspSettings() }
        SettingsGroup("ReplayGain and loudness", Icons.Rounded.GraphicEq) { DesktopVolumeLevelingSettings(args.localSongs) }
        SettingsGroup("Advanced audio settings", Icons.Rounded.Tune) {
            OutputBufferSetting()
            DsdRateSetting()
            SettingsNavigationRow("All audio settings", "Audio quality, sources, spatial audio and output precision", args.onAudioSettings)
        }
    }
}
