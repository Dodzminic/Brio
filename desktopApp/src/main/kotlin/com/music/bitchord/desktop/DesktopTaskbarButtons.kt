package com.music.bitchord.desktop

import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import javax.swing.SwingUtilities

/**
 * Previous, play/pause and next under the taskbar button's thumbnail, as every Windows player has.
 * The buttons live in the native frame (bitchord_window); this keeps them in step with playback
 * and carries their clicks back to the engine.
 */
internal object DesktopTaskbarButtons {

    /** Runs for the life of the window: shows the buttons once a song is loaded, then tracks play/pause. */
    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun run() {
        if (!DesktopPlatform.isWindows || !DesktopWindowsFrame.isInstalled) return
        if (!loadIcons()) return
        DesktopMiniPlayer.link.filterNotNull()
            .flatMapLatest { link -> link.playback.map { (it.song != null) to it.isPlaying } }
            .distinctUntilChanged()
            .collect { (loaded, playing) ->
                if (!loaded) return@collect
                runCatching { nativeShow(playing) }
                // Applied on the window's thread; a moment later says whether Windows took them.
                delay(RESULT_CHECK_MS)
                val result = runCatching { nativeLastResult() }.getOrDefault(0)
                if (result < 0) DesktopTrackLog.log("taskbar buttons: Windows refused them (0x%08X)".format(result))
            }
    }

    private fun loadIcons(): Boolean = runCatching {
        val size = nativeIconSize().takeIf { it in 12..64 } ?: 16
        val icons = listOf(PREVIOUS, PLAY, PAUSE, NEXT).map { svg ->
            renderSvg(svg.encodeToByteArray(), size)?.toBgraInts() ?: return false
        }
        nativeSetIcons(icons[0], icons[1], icons[2], icons[3], size)
    }.onFailure { DesktopTrackLog.log("taskbar buttons unavailable: ${it.message}") }.getOrDefault(false)

    /** From the native frame, on the window's thread: handed to the UI thread the controls expect. */
    @JvmStatic
    fun onClicked(id: Int) {
        val controls = DesktopMiniPlayer.link.value?.controls ?: return
        SwingUtilities.invokeLater {
            when (id) {
                1 -> controls.previous()
                2 -> controls.playPause()
                3 -> controls.next()
            }
        }
    }

    /** Skia's premultiplied ARGB bytes as the ints Windows reads as premultiplied BGRA. */
    private fun TrayPixmap.toBgraInts(): IntArray = IntArray(width * height) { pixel ->
        val at = pixel * 4
        ((data[at].toInt() and 0xFF) shl 24) or
            ((data[at + 1].toInt() and 0xFF) shl 16) or
            ((data[at + 2].toInt() and 0xFF) shl 8) or
            (data[at + 3].toInt() and 0xFF)
    }

    @JvmStatic
    private external fun nativeIconSize(): Int

    @JvmStatic
    private external fun nativeSetIcons(
        previous: IntArray,
        play: IntArray,
        pause: IntArray,
        next: IntArray,
        size: Int,
    ): Boolean

    @JvmStatic
    private external fun nativeShow(playing: Boolean): Boolean

    @JvmStatic
    private external fun nativeLastResult(): Int

    private const val RESULT_CHECK_MS = 300L

    // Material's skip / play / pause glyphs, white: the taskbar's thumbnail strip is always dark.
    private const val PREVIOUS =
        """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path fill="#fff" d="M6 6h2v12H6zm3.5 6 8.5 6V6z"/></svg>"""
    private const val PLAY =
        """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path fill="#fff" d="M8 5v14l11-7z"/></svg>"""
    private const val PAUSE =
        """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path fill="#fff" d="M6 19h4V5H6v14zm8-14v14h4V5h-4z"/></svg>"""
    private const val NEXT =
        """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path fill="#fff" d="M6 18l8.5-6L6 6v12zM16 6v12h2V6h-2z"/></svg>"""
}
