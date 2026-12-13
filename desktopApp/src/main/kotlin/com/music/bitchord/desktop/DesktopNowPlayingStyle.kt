package com.music.bitchord.desktop

import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.settings.NowPlayingLayout
import com.music.bitchord.ui.player.NowPlayingLayoutPicker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The player's skin — Default, Vinyl or Poster — and whether its picker is up. One place, so the
 * player's long-press and the Settings row open the same picker and read the same choice.
 */
internal object DesktopNowPlayingStyle {
    private const val KEY_LAYOUT = "now_playing_layout"
    private val persistence by lazy { DesktopPersistence() }

    private val _layout = MutableStateFlow(
        NowPlayingLayout.entries.firstOrNull { it.name == persistence.string(KEY_LAYOUT, NowPlayingLayout.DEFAULT.name) }
            ?: NowPlayingLayout.DEFAULT,
    )
    val layout: StateFlow<NowPlayingLayout> = _layout

    val pickerOpen = MutableStateFlow(false)

    fun set(layout: NowPlayingLayout) {
        persistence.saveString(KEY_LAYOUT, layout.name)
        _layout.value = layout
    }
}

/** The phone's skin picker, in a desktop dialog. */
@Composable
internal fun DesktopNowPlayingStylePicker(artwork: String?) {
    val open by DesktopNowPlayingStyle.pickerOpen.collectAsState()
    if (!open) return
    val selected by DesktopNowPlayingStyle.layout.collectAsState()
    val dismiss = { DesktopNowPlayingStyle.pickerOpen.value = false }
    DesktopDialogPanel(onDismiss = dismiss, maxWidth = 520) {
        NowPlayingLayoutPicker(
            selected = selected,
            onApply = {
                DesktopNowPlayingStyle.set(it)
                dismiss()
            },
            onDismiss = dismiss,
            artwork = artwork,
            availableHeight = 680.dp,
            modifier = Modifier.heightIn(max = 680.dp),
        )
    }
}
