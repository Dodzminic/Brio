package com.music.bitchord.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** How the player is presented: today's player, or the whole machine as the interface. */
internal enum class DisplayMode(val label: String, val blurb: String) {
    STANDARD("Standard", "The usual player around the animation"),
    HARDWARE("Hardware", "The player becomes the machine: its keys, knob and display are the controls"),
}

/** How long a machine takes to change songs. The music never waits for any of them. */
internal enum class HardwareSpeed(val label: String, val blurb: String, val ms: Int) {
    INSTANT("Instant", "Songs change at once, without the mechanism", 0),
    QUICK("Quick", "A brisk change, under a second", 900),
    AUTHENTIC("Authentic", "The full mechanical change, about two seconds", 2_000),
}

/** The acrylic of a cassette door or dust cover. */
internal enum class CoverGlass(val label: String, val blurb: String) {
    CLEAR("Clear", "Nearly invisible acrylic with a bright edge"),
    SMOKED("Smoked", "Lightly tinted, as on most decks"),
    FROSTED("Frosted", "Milky acrylic that softens what is behind it"),
}

/** The machines Hardware Mode can draw. */
internal enum class HardwareDevice { CASSETTE, REEL_TO_REEL, TURNTABLE, BOOMBOX }

/** Machines that load a cassette behind a hinged door: the deck and the boombox. */
internal val HardwareDevice.playsCassette: Boolean
    get() = this == HardwareDevice.CASSETTE || this == HardwareDevice.BOOMBOX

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

    private const val KEY_SPEED = "hardware_speed"
    private val _speed = MutableStateFlow(DesktopAnalogSkins.parse(persistence.string(KEY_SPEED), HardwareSpeed.AUTHENTIC))
    val speed: StateFlow<HardwareSpeed> = _speed

    fun setSpeed(speed: HardwareSpeed) {
        persistence.saveString(KEY_SPEED, speed.name)
        _speed.value = speed
    }

    private val _tutorialsSeen = MutableStateFlow(
        HardwareDevice.entries.filter { persistence.string("hardware_tutorial_${it.name}") == "seen" }.toSet(),
    )

    /** Machines whose first-time guide the listener has already dismissed. */
    val tutorialsSeen: StateFlow<Set<HardwareDevice>> = _tutorialsSeen

    fun markTutorialSeen(device: HardwareDevice) {
        persistence.saveString("hardware_tutorial_${device.name}", "seen")
        _tutorialsSeen.value = _tutorialsSeen.value + device
    }

    private const val KEY_GLASS = "hardware_glass"
    private val _glass = MutableStateFlow(DesktopAnalogSkins.parse(persistence.string(KEY_GLASS), CoverGlass.SMOKED))
    val glass: StateFlow<CoverGlass> = _glass

    fun setGlass(glass: CoverGlass) {
        persistence.saveString(KEY_GLASS, glass.name)
        _glass.value = glass
    }

    private const val KEY_BOOMBOX = "hardware_boombox"
    private val _boombox = MutableStateFlow(persistence.string(KEY_BOOMBOX) == "on")

    /** Whether the Cassette style plays on the boombox rather than the deck. */
    val boombox: StateFlow<Boolean> = _boombox

    fun setBoombox(on: Boolean) {
        persistence.saveString(KEY_BOOMBOX, if (on) "on" else "off")
        _boombox.value = on
    }

    /** The machine Hardware Mode draws for [style]: the Cassette style chooses between deck and boombox. */
    fun machineFor(style: DesktopPlayerStyle, boombox: Boolean): HardwareDevice? =
        style.hardwareDevice?.let { if (it == HardwareDevice.CASSETTE && boombox) HardwareDevice.BOOMBOX else it }

    private const val KEY_SOUNDS = "hardware_sounds"
    private val _soundEffects = MutableStateFlow(persistence.string(KEY_SOUNDS) == "on")

    /** Mechanical sound effects: off unless the listener turns them on. */
    val soundEffects: StateFlow<Boolean> = _soundEffects

    fun setSoundEffects(on: Boolean) {
        persistence.saveString(KEY_SOUNDS, if (on) "on" else "off")
        _soundEffects.value = on
    }

    private const val KEY_SOUND_LEVEL = "hardware_sound_level"
    private val _soundLevel = MutableStateFlow(persistence.string(KEY_SOUND_LEVEL)?.toIntOrNull()?.coerceIn(0, 100) ?: 25)

    /** How loud the mechanical sounds are, in percent of full scale. 25 unless changed. */
    val soundLevel: StateFlow<Int> = _soundLevel

    fun setSoundLevel(percent: Int) {
        val value = percent.coerceIn(0, 100)
        persistence.saveString(KEY_SOUND_LEVEL, value.toString())
        _soundLevel.value = value
    }
}

/** The Player style dialog's unsaved choices, shown on the preview machine before Apply. */
internal class HardwareLook(val cassette: CassetteSkin, val reel: ReelSkin, val glass: CoverGlass, val speed: HardwareSpeed)

/** Set only around the dialog's preview; everywhere else the saved settings apply. */
internal val LocalHardwareLook = androidx.compose.runtime.compositionLocalOf<HardwareLook?> { null }
