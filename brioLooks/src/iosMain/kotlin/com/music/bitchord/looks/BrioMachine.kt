package com.music.bitchord.looks

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.music.bitchord.desktop.DesktopAppearanceSettings
import com.music.bitchord.desktop.DesktopBassMeter
import com.music.bitchord.desktop.DesktopHardwarePlayer
import com.music.bitchord.desktop.DesktopRepeatMode
import com.music.bitchord.desktop.DesktopSidePanel
import com.music.bitchord.desktop.DesktopVuMeter
import com.music.bitchord.desktop.HardwareDevice
import com.music.bitchord.desktop.HardwarePlayerArgs
import com.music.bitchord.desktop.OwnVolume
import com.music.bitchord.desktop.formatLine
import com.music.bitchord.desktop.formatOnDisplay
import com.music.bitchord.ui.components.LocalMotionPace
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.components.MotionPace
import com.music.bitchord.ui.player.deviceReducesMotion
import kotlinx.coroutines.flow.StateFlow

/** Everything the iPhone app needs to know of Brio's own looks. They only draw: nothing here touches what is heard. */
object BrioLooks {
    /** Where the machine's volume knob stands, 0 to 1. */
    val volume: StateFlow<Float> get() = OwnVolume.level
    fun onVolume(changed: (Float) -> Unit) { OwnVolume.changed = changed }

    fun lowPower(on: Boolean) { DesktopAppearanceSettings.saving.value = on }
    fun reduceMotion(on: Boolean) { deviceReducesMotion.value = on }

    /** Music that was measured on its way out, for the needles. Read only. */
    fun hear(samples: FloatArray, count: Int, channels: Int, sampleRate: Int) {
        DesktopVuMeter.feed(samples, count, channels)
        DesktopBassMeter.feed(samples, count, channels, sampleRate)
    }

    /** What the file itself says is playing, for the machine's display. */
    fun display(codec: String?, sampleRateHz: Int?, channels: Int?) { formatOnDisplay.value = formatLine(codec, sampleRateHz, channels) }
}

/** The Signature cassette deck, filling the screen. It is two and a half times as wide as it is tall: a phone lies on its side for it. */
@Composable
fun BrioCassette(playback: BrioPlayback, onOutput: () -> Unit, onClose: () -> Unit) {
    val still by deviceReducesMotion.collectAsState()
    val saving by DesktopAppearanceSettings.saving.collectAsState()
    MaterialTheme(darkColorScheme()) {
        CompositionLocalProvider(
            LocalReduceMotion provides still,
            LocalMotionPace provides remember(saving) { MotionPace.of(60, if (saving) 30 else 60, decorRestMs = 8_000) },
        ) {
            Box(Modifier.fillMaxSize().background(Color(BrioTokens.COLOR_ROOM))) {
                DesktopHardwarePlayer(playback.args(onOutput, onClose), HardwareDevice.CASSETTE)
            }
        }
    }
}

private fun BrioPlayback.args(onOutput: () -> Unit, onClose: () -> Unit) = HardwarePlayerArgs(
    song, queue, queueIndex, isPlaying, isLoading, position, durationMs, liked, shuffle,
    when (repeatMode) { 1 -> DesktopRepeatMode.ONE; 2 -> DesktopRepeatMode.ALL; else -> DesktopRepeatMode.OFF },
    hasPrevious, hasNext, onPlayPause, onPrevious, onNext, onSeek, onToggleLike, onToggleShuffle,
    onSetRepeat = { onSetRepeat(when (it) { DesktopRepeatMode.ONE -> 1; DesktopRepeatMode.ALL -> 2; DesktopRepeatMode.OFF -> 0 }) },
    onOpenOutput = onOutput, onOpenMenu = { onOpenMenu() }, lyrics = lyrics, lyricsUnavailable = lyricsUnavailable,
    sidePanel = { panel, _ -> if (panel == DesktopSidePanel.QUEUE) QueueList(queue, queueIndex, onJumpTo) },
    onStandard = onClose,
)
