package com.music.bitchord.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** How the player is presented: today's player, or the whole machine as the interface. */
internal enum class DisplayMode(val label: String, val blurb: String) {
    STANDARD("Standard", "The usual player around the animation"),
    HARDWARE("Hardware", "The player becomes the machine: its keys, knob and display are the controls"),
}

/** The machines Hardware Mode can draw. */
internal enum class HardwareDevice { CASSETTE, REEL_TO_REEL, TURNTABLE }

/** The machine a player style becomes in Hardware Mode, or null when it has none. */
internal val DesktopPlayerStyle.hardwareDevice: HardwareDevice?
    get() = when (this) {
        DesktopPlayerStyle.CASSETTE -> HardwareDevice.CASSETTE
        DesktopPlayerStyle.REEL_TO_REEL -> HardwareDevice.REEL_TO_REEL
        DesktopPlayerStyle.TURNTABLE, DesktopPlayerStyle.VINYL -> HardwareDevice.TURNTABLE
        else -> null
    }

/**
 * The saved display mode. Only the screen changes with it: playback, queue, volume and output stay
 * with the engine, so switching never restarts or interrupts a song.
 */
internal object DesktopHardwareMode {
    private const val KEY_MODE = "display_mode"
    private val persistence by lazy { DesktopPersistence() }

    private val _mode = MutableStateFlow(DesktopAnalogSkins.parse(persistence.string(KEY_MODE), DisplayMode.STANDARD))
    val mode: StateFlow<DisplayMode> = _mode

    fun set(mode: DisplayMode) {
        if (mode == _mode.value) return
        persistence.saveString(KEY_MODE, mode.name)
        _mode.value = mode
    }

    private const val KEY_TURNTABLE_COVER = "turntable_cover"
    private val _turntableCover = MutableStateFlow(persistence.string(KEY_TURNTABLE_COVER) == "open")

    /** Whether the turntable's dust cover is up. Closed by default, as in the approved mockup. */
    val turntableCoverOpen: StateFlow<Boolean> = _turntableCover

    fun setTurntableCover(open: Boolean) {
        if (open == _turntableCover.value) return
        persistence.saveString(KEY_TURNTABLE_COVER, if (open) "open" else "closed")
        _turntableCover.value = open
    }
}
