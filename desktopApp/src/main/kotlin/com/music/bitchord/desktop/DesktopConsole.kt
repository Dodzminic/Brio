package com.music.bitchord.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What the equalizer looks like. All three turn the same settings. */
internal enum class EqualizerFace(val label: String) { MODERN("Modern"), ANALOG("Analog"), CONSOLE("Signature Console") }

internal enum class ConsoleView { EQUALIZER, ANALYZER, MONITOR }
internal enum class ConsolePlace { PAGE, WINDOW, FULL_SCREEN }

/**
 * What the console itself remembers: how it looks, where it stands and what its display shows. The sound's settings
 * stay in [DesktopEqualizerSettings], so a console in a window of its own and one on the page cannot disagree.
 */
internal object DesktopConsole {
    private val persistence by lazy { DesktopPersistence() }
    private inline fun <reified T : Enum<T>> saved(key: String, default: T) =
        MutableStateFlow(enumValues<T>().firstOrNull { it.name == persistence.string(key) } ?: default)

    private val _face = saved("equalizer_face", EqualizerFace.MODERN)
    val face: StateFlow<EqualizerFace> = _face
    fun setFace(value: EqualizerFace) { _face.value = value; persistence.saveString("equalizer_face", value.name) }

    private val _finish = saved("console_finish", MachineFinish.GRAPHITE)
    val finish: StateFlow<MachineFinish> = _finish
    fun setFinish(value: MachineFinish) { _finish.value = value; persistence.saveString("console_finish", value.name) }

    /** Off until asked for, and silent in Exclusive and Pure Mode, as [DesktopHardwareSounds] keeps it. */
    private val _sounds = MutableStateFlow(persistence.boolean("console_sounds", false))
    val sounds: StateFlow<Boolean> = _sounds
    fun setSounds(on: Boolean) { _sounds.value = on; persistence.saveBoolean("console_sounds", on) }

    /** How the drawn faders move. Kept apart from every sound setting, and in no preset or profile. */
    private val _motion = saved("console_fader_motion", FaderMotion.AUTHENTIC)
    val motion: StateFlow<FaderMotion> = _motion
    fun setMotion(value: FaderMotion) { _motion.value = value; persistence.saveString("console_fader_motion", value.name) }

    private val _feel = MutableStateFlow(MotionFeel.of(persistence.string("console_fader_feel")))
    val feel: StateFlow<MotionFeel> = _feel
    fun setFeel(value: MotionFeel, save: Boolean) { _feel.value = value; if (save) persistence.saveString("console_fader_feel", value.stored()) }

    val place = MutableStateFlow(ConsolePlace.PAGE)
    val view = MutableStateFlow(ConsoleView.EQUALIZER)

    /** The filter the encoders turn, by its id. */
    val chosen = MutableStateFlow<Int?>(null)
    val hold = MutableStateFlow(true)
    val channel = MutableStateFlow(SignalChannel.BOTH)
    val averaging = MutableStateFlow(SignalAveraging.FAST)
    val fftSize = MutableStateFlow(4_096)
    val compare = MutableStateFlow(true)

    /** Opens the page with the whole pipeline; the window with the workspaces sets it. */
    var openPipeline: () -> Unit = {}

    /** The settings an A/B comparison goes between. */
    data class Setup(val mode: DesktopEqualizerMode, val graphic: ParametricTuning, val tuning: ParametricTuning)

    private val kept = arrayOfNulls<Setup>(2)
    val slot = MutableStateFlow(0)

    private fun now() = Setup(DesktopEqualizerSettings.mode.value, DesktopEqualizerSettings.graphic.value, DesktopEqualizerSettings.tuning.value)

    /** Puts the other setup on and keeps this one. A side never used starts as a copy, so nothing jumps. */
    fun compareWith(side: Int) {
        if (side == slot.value) return
        kept[slot.value] = now()
        slot.value = side
        kept[side]?.let {
            DesktopEqualizerSettings.setGraphic(it.graphic)
            DesktopEqualizerSettings.setTuning(it.tuning)
            DesktopEqualizerSettings.setMode(it.mode)
        }
        chosen.value = null
    }

    fun copyToOther() { kept[1 - slot.value] = now() }

    /** Writes the tuning in charge, whichever it is. */
    fun change(save: Boolean = false, edit: (ParametricTuning) -> ParametricTuning) = when (DesktopEqualizerSettings.mode.value) {
        DesktopEqualizerMode.GRAPHIC -> DesktopEqualizerSettings.setGraphic(edit(DesktopEqualizerSettings.graphic.value), save)
        DesktopEqualizerMode.PARAMETRIC -> DesktopEqualizerSettings.setTuning(edit(DesktopEqualizerSettings.tuning.value), save)
        else -> Unit
    }

    fun change(filter: ParametricFilter, save: Boolean = false) = change(save) { now ->
        now.copy(filters = now.filters.map { if (it.id == filter.id) filter else it })
    }
}

/** A knob's 0..1 for the filter's own numbers, frequency and Q by ratio, as they are heard. */
internal object EncoderScale {
    private fun log(value: Double, low: Double, high: Double) = (kotlin.math.ln(value / low) / kotlin.math.ln(high / low)).toFloat().coerceIn(0f, 1f)
    private fun power(turn: Float, low: Double, high: Double) = low * Math.pow(high / low, turn.toDouble())
    fun ofHz(hz: Double) = log(hz, 20.0, 20_000.0)
    fun hz(turn: Float) = power(turn, 20.0, 20_000.0)
    fun ofQ(q: Double) = log(q, 0.1, 20.0)
    fun q(turn: Float) = Math.round(power(turn, 0.1, 20.0) * 100) / 100.0
    fun of(value: Double, range: Double) = ((value + range) / (2 * range)).toFloat().coerceIn(0f, 1f)
    fun db(turn: Float, range: Double) = Math.round((turn * 2 - 1) * range * 10) / 10.0
}
