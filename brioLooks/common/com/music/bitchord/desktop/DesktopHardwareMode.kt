package com.music.bitchord.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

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

/** Whose machine it is: Brio's drawn original, or the one rendered from the website's model. */
internal enum class MachineLook(val label: String, val blurb: String) {
    ORIGINAL("Original", "The machine as Brio first drew it"),
    SIGNATURE("Signature", "Photographed from Brio's own 3D model, every control working"),
}

/** The metal a Signature machine is dressed in; the first is the one its own model has. */
internal enum class MachineFinish(val label: String) {
    GRAPHITE("Graphite"),
    PLATINUM("Platinum"),
    CHAMPAGNE("Champagne"),
    BLACK("Black"),
    ;

    /** Light metal carries dark lettering. */
    val light get() = this == PLATINUM || this == CHAMPAGNE
}

/** What stands in front of the boombox's drivers. */
internal enum class SpeakerGrille(val label: String, val part: String?) {
    EXPOSED("Exposed", null),
    CLASSIC("Classic", "classic"),
    SIGNATURE("Signature", "metal"),
}

/** Everything one machine remembers for itself; no other machine is touched by it. */
internal data class MachineSettings(
    val look: MachineLook = MachineLook.ORIGINAL,
    val finish: MachineFinish = MachineFinish.GRAPHITE,
    val glass: CoverGlass = CoverGlass.SMOKED,
    val speed: HardwareSpeed = HardwareSpeed.AUTHENTIC,
    /** Mechanical sound effects: off unless the listener turns them on. */
    val sounds: Boolean = false,
    /** How loud the mechanical sounds are, in percent of full scale. */
    val soundLevel: Int = 25,
    /** The Signature boombox's speakers: what covers them, whether the bass moves them, and how far in percent. */
    val grille: SpeakerGrille = SpeakerGrille.EXPOSED,
    val cones: Boolean = true,
    val excursion: Int = 60,
) {
    fun save(device: HardwareDevice, write: (String, String) -> Unit) {
        fun put(name: String, value: Any) = write("machine_${device.name}_$name", value.toString())
        put("look", look.name)
        put("finish", finish.name)
        put("glass", glass.name)
        put("speed", speed.name)
        put("sounds", if (sounds) "on" else "off")
        put("level", soundLevel)
        if (device == HardwareDevice.BOOMBOX) {
            put("grille", grille.name)
            put("cones", if (cones) "on" else "off")
            put("excursion", excursion)
        }
    }

    companion object {
        /**
         * What [device] was left at. Until 1.22.17 all machines shared one glass, speed and sound, and the Signature
         * cassette brought its own deck: those choices stand for every machine that has none of its own yet.
         */
        fun load(device: HardwareDevice, read: (String) -> String?): MachineSettings {
            fun saved(name: String, before: String? = null) = read("machine_${device.name}_$name") ?: before?.let(read)
            val dressed = device == HardwareDevice.CASSETTE && read("cassette_skin") == CassetteSkin.SIGNATURE.name
            return MachineSettings(
                look = DesktopAnalogSkins.parse(saved("look"), if (dressed) MachineLook.SIGNATURE else MachineLook.ORIGINAL),
                finish = DesktopAnalogSkins.parse(saved("finish"), MachineFinish.GRAPHITE),
                glass = DesktopAnalogSkins.parse(saved("glass", "hardware_glass"), CoverGlass.SMOKED),
                speed = DesktopAnalogSkins.parse(saved("speed", "hardware_speed"), HardwareSpeed.AUTHENTIC),
                sounds = saved("sounds", "hardware_sounds") == "on",
                soundLevel = saved("level", "hardware_sound_level")?.toIntOrNull()?.coerceIn(0, 100) ?: 25,
                grille = DesktopAnalogSkins.parse(saved("grille"), SpeakerGrille.EXPOSED),
                cones = saved("cones") != "off",
                excursion = saved("excursion")?.toIntOrNull()?.coerceIn(0, 100) ?: 60,
            )
        }
    }
}

/** The display mode [style] was left in; before each player had its own, one choice stood for all. */
internal fun savedDisplayMode(style: DesktopPlayerStyle, read: (String) -> String?): DisplayMode =
    DesktopAnalogSkins.parse(read("display_mode_${style.name}") ?: read("display_mode"), DisplayMode.STANDARD)

/**
 * The saved display mode and machines. Only the screen changes with them: playback, queue, volume and
 * output stay with the engine, so switching never restarts or interrupts a song.
 */
internal object DesktopHardwareMode {
    private val persistence by lazy { DesktopPersistence() }

    private val _modes = MutableStateFlow(DesktopPlayerStyle.entries.filter { it.hardwareDevice != null }.associateWith { savedDisplayMode(it, persistence::saved) })

    /** How each player with a machine is shown. */
    val modes: StateFlow<Map<DesktopPlayerStyle, DisplayMode>> = _modes

    fun setMode(style: DesktopPlayerStyle, mode: DisplayMode) {
        if (style.hardwareDevice == null) return
        persistence.saveString("display_mode_${style.name}", mode.name)
        _modes.update { it + (style to mode) }
    }

    private val _machines = MutableStateFlow(HardwareDevice.entries.associateWith { MachineSettings.load(it, persistence::saved) })
    val machines: StateFlow<Map<HardwareDevice, MachineSettings>> = _machines

    fun setMachine(device: HardwareDevice, settings: MachineSettings) {
        settings.save(device, persistence::saveString)
        _machines.update { it + (device to settings) }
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

    private val _tutorialsSeen = MutableStateFlow(
        HardwareDevice.entries.filter { persistence.string("hardware_tutorial_${it.name}") == "seen" }.toSet(),
    )

    /** Machines whose first-time guide the listener has already dismissed. */
    val tutorialsSeen: StateFlow<Set<HardwareDevice>> = _tutorialsSeen

    fun markTutorialSeen(device: HardwareDevice) {
        persistence.saveString("hardware_tutorial_${device.name}", "seen")
        _tutorialsSeen.value = _tutorialsSeen.value + device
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
}

/** The Player style dialog's unsaved choices, shown on the preview machine before Apply. */
internal class HardwareLook(val cassette: CassetteSkin, val reel: ReelSkin, val record: RecordSkin, val machine: MachineSettings)

/** Set only around the dialog's preview; everywhere else the saved settings apply. */
internal val LocalHardwareLook = androidx.compose.runtime.compositionLocalOf<HardwareLook?> { null }

/** The settings of the machine a key or switch belongs to. */
internal val LocalMachine = androidx.compose.runtime.compositionLocalOf { MachineSettings() }

/** What [device] is set to: the dialog's unsaved choice inside its preview, the saved one everywhere else. */
@Composable
internal fun rememberMachineSettings(device: HardwareDevice): MachineSettings {
    val saved by DesktopHardwareMode.machines.collectAsState()
    return LocalHardwareLook.current?.machine ?: saved.getValue(device)
}
