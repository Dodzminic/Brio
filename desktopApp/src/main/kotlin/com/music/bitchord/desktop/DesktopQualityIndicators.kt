package com.music.bitchord.desktop

import com.music.bitchord.desktop.refined.refinedLook
import com.music.bitchord.desktop.refined.SettingsChoice
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.player.PlaybackPhase
import com.music.bitchord.ui.player.QualityFinish
import com.music.bitchord.ui.player.QualityMotionPrefs
import com.music.bitchord.ui.player.QualityMotionStyle
import com.music.bitchord.ui.player.rememberArtworkColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Settings, Appearance, Audio Quality Indicators: how the playing quality's icon moves. */
internal object DesktopQualityIndicators {
    internal val INTERVALS = listOf(3, 5, 10)

    private val _choices = MutableStateFlow(load())

    /** The saved choices alone; what the player reads adds the cover's colour and reduced motion. */
    val choices: StateFlow<QualityMotionPrefs> = _choices

    internal fun load(): QualityMotionPrefs {
        val store = DesktopPersistence()
        val defaults = QualityMotionPrefs()
        val seconds = store.int(KEY_INTERVAL, 3).takeIf { it in INTERVALS } ?: 3
        return QualityMotionPrefs(
            style = QualityMotionStyle.entries.firstOrNull { it.name == store.string(KEY_STYLE) } ?: defaults.style,
            intervalMs = seconds * 1_000L,
            finish = QualityFinish.entries.firstOrNull { it.name == store.string(KEY_FINISH) } ?: defaults.finish,
        )
    }

    fun setStyle(value: QualityMotionStyle) {
        DesktopPersistence().saveString(KEY_STYLE, value.name)
        _choices.value = _choices.value.copy(style = value)
    }

    fun setInterval(seconds: Int) {
        DesktopPersistence().saveInt(KEY_INTERVAL, seconds)
        _choices.value = _choices.value.copy(intervalMs = seconds * 1_000L)
    }

    fun setFinish(value: QualityFinish) {
        DesktopPersistence().saveString(KEY_FINISH, value.name)
        _choices.value = _choices.value.copy(finish = value)
    }

    internal const val KEY_STYLE = "quality_motion_style"
    internal const val KEY_INTERVAL = "quality_motion_interval"
    internal const val KEY_FINISH = "quality_motion_finish"
}

internal fun DesktopPlaybackState.phase(): PlaybackPhase = when {
    isLoading -> PlaybackPhase.LOADING
    // An error is also how a failed switch of version is reported, over a song that plays on.
    error != null && !isPlaying -> PlaybackPhase.ERROR
    buffering -> PlaybackPhase.BUFFERING
    isPlaying -> PlaybackPhase.PLAYING
    else -> PlaybackPhase.PAUSED
}

/** Keeps what the quality indicators read in step with playback, the cover and the settings. */
@Composable
internal fun SyncQualityIndicators(phase: PlaybackPhase, coverUrl: String?) {
    val choices by DesktopQualityIndicators.choices.collectAsState()
    val reduced by DesktopAppearanceSettings.reduceAnimation.collectAsState()
    val still = LocalReduceMotion.current || reduced
    // Only asked for when it is used: the other finishes need nothing from the cover.
    val accent = if (choices.finish == QualityFinish.ALBUM) {
        rememberArtworkColors(coverUrl).colors.firstOrNull() ?: Color.White
    } else {
        Color.White
    }
    SideEffect {
        DesktopPlayerSettings.playbackPhase.value = phase
        DesktopPlayerSettings.qualityMotion.value = choices.copy(still = still, accent = accent)
    }
}

@Composable
internal fun QualityIndicatorSettings() {
    val title = DesktopStrings["d_quality_indicators", "Audio Quality Indicators"]
    val detail = DesktopStrings[
        "d_quality_indicators_subtitle",
        "How the Opus, Lossless and Hi-Res icons move while a song plays. This is only a picture: it never changes the sound",
    ]
    if (!settingsRowVisible(title, detail)) return
    val choices by DesktopQualityIndicators.choices.collectAsState()
    Column(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column {
            Text(title, fontWeight = FontWeight.Medium)
            Text(detail, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
        }
        Choices(
            DesktopStrings["d_quality_animation", "Animation"],
            listOf(
                QualityMotionStyle.OFF to DesktopStrings["off", "Off"],
                QualityMotionStyle.SUBTLE to DesktopStrings["d_quality_subtle", "Subtle"],
                QualityMotionStyle.EXPRESSIVE to DesktopStrings["d_quality_expressive", "Expressive"],
            ),
            choices.style,
            DesktopQualityIndicators::setStyle,
        )
        if (choices.style != QualityMotionStyle.OFF) {
            Choices(
                DesktopStrings["d_quality_interval", "Animation interval"],
                DesktopQualityIndicators.INTERVALS.map { it to "$it s" },
                (choices.intervalMs / 1_000L).toInt(),
                DesktopQualityIndicators::setInterval,
            )
        }
        Choices(
            DesktopStrings["d_quality_finish", "Highlight finish"],
            listOf(
                QualityFinish.PLATINUM to DesktopStrings["d_quality_platinum", "Brushed Platinum"],
                QualityFinish.ALBUM to DesktopStrings["d_quality_album", "Album Adaptive"],
                QualityFinish.MONOCHROME to DesktopStrings["d_quality_mono", "Monochrome"],
            ),
            choices.finish,
            DesktopQualityIndicators::setFinish,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Choices(title: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Column {
        Text(title, color = DesktopSecondary, style = MaterialTheme.typography.labelMedium)
        if (refinedLook()) SettingsChoice(options, selected, onSelect, Modifier.padding(top = 6.dp, bottom = 8.dp))
        else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (value, label) ->
                FilterChip(
                    colors = desktopChipColors(),
                    selected = value == selected,
                    onClick = { onSelect(value) },
                    label = { Text(label) },
                )
            }
        }
    }
}
