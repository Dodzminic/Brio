package com.music.bitchord.looks

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.music.bitchord.data.settings.LyricsStyle
import com.music.bitchord.data.settings.NowPlayingLayout
import com.music.bitchord.desktop.DesktopNowPlayingStyle
import com.music.bitchord.desktop.DesktopPlayerStyle
import com.music.bitchord.desktop.LyricsChoice
import com.music.bitchord.desktop.LyricsLooks
import com.music.bitchord.ui.player.PlayerPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What the app keeps itself and Brio Studio shows: its three layouts, its lyric effect and its sound. Nothing of it is saved twice. */
interface BrioHost {
    val layout: StateFlow<NowPlayingLayout>
    fun setLayout(layout: NowPlayingLayout)
    fun setEffect(effect: LyricsStyle)

    /** The settings of one of those layouts. */
    @Composable fun LayoutSettings(layout: NowPlayingLayout, cover: String?)

    /** Light, dark or as the phone has it. */
    @Composable fun Theme()

    /** How much moves and how much is frosted. */
    @Composable fun Motion()

    /** The equalizer and everything else that shapes the sound. */
    @Composable fun Sound()

    /** Where lyrics come from, and the language and letters they are shown in. */
    @Composable fun Lyrics()
}

/** Null only until the app has started. */
internal var brioHost: BrioHost? = null
private val noLayout = MutableStateFlow(NowPlayingLayout.DEFAULT)

/** The layout of the app's own that is this player; null for the ones Brio brought. */
internal val DesktopPlayerStyle.own: NowPlayingLayout? get() = when (this) {
    DesktopPlayerStyle.CLASSIC -> NowPlayingLayout.DEFAULT
    DesktopPlayerStyle.VINYL -> NowPlayingLayout.VINYL
    DesktopPlayerStyle.POSTER -> NowPlayingLayout.POSTER
    else -> null
}

internal fun playerOf(style: DesktopPlayerStyle, layout: NowPlayingLayout): DesktopPlayerStyle =
    if (style != DesktopPlayerStyle.CLASSIC) style else DesktopPlayerStyle.entries.first { it.own == layout }

/** The player that is chosen, whoever keeps it. */
@Composable
internal fun chosenPlayer(): DesktopPlayerStyle {
    val style by DesktopNowPlayingStyle.style.collectAsState()
    val layout by (brioHost?.layout ?: noLayout).collectAsState()
    return playerOf(style, layout)
}

internal fun choosePlayer(style: DesktopPlayerStyle) {
    style.own?.let { brioHost?.setLayout(it) }
    DesktopNowPlayingStyle.set(if (style.own != null) DesktopPlayerStyle.CLASSIC else style, DesktopNowPlayingStyle.posterEdge.value)
}

/** The lyric choices with the app's own effect in the place all players share. */
@Composable
internal fun LyricsLooks.withAppEffect(): LyricsLooks {
    val effect by PlayerPlatform.host.settings.lyricsStyle.collectAsState()
    return withEffect(effect)
}

internal fun LyricsLooks.withEffect(effect: LyricsStyle) = copy(everywhere = everywhere.copy(effect = effect))

internal fun LyricsChoice.tellApp(before: LyricsChoice) { if (effect != before.effect) brioHost?.setEffect(effect) }
