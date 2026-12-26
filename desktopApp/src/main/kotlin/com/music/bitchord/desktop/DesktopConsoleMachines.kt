package com.music.bitchord.desktop

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

/**
 * The faces rendered by tools/signature/console_layers.py, whose numbers these are. They have no transport of a
 * player, so what [SignatureMachine] asks of one is empty here.
 */
internal abstract class ConsoleMachine(folder: String, viewWidth: Float, viewHeight: Float) :
    SignatureMachine(folder, viewWidth, viewHeight, 0f, 24f, 420f, 40f) {
    override val keyZ = 1.70f
    override val keyInZ = 1.34f
    override val eject: Rect? = null
    override val shuffle = Rect.Zero
    override val repeat = Rect.Zero
    override val previous get() = keys["previous"]?.second ?: Rect.Zero
    override val play get() = keys["play"]?.second ?: Rect.Zero
    override val next get() = keys["next"]?.second ?: Rect.Zero
    override val mute = Rect.Zero
    override val standard = Rect.Zero
    override val functions = emptyList<Rect>()
    override val display = Rect.Zero
    override val mechanism = Rect.Zero
    override val bay = Rect.Zero
    override val level = Rect.Zero
    override val knobRadius = 1.65f
    override val knobTeeth = 118
    override val needleZ = 0.64f
    override val faceZ = 0.5f

    /** Each key with the row it is in: a row pushed in is one picture. */
    abstract val keys: Map<String, Pair<Int, Rect>>
    abstract val displays: Map<String, Rect>
    abstract val knobs: Map<String, Offset>
    protected abstract val apart: Float
    protected abstract val faderY: Float
    protected abstract val travel: Float

    protected fun row(number: Int, y: Float, w: Float, h: Float, vararg at: Pair<String, Float>) = at.associate { (name, x) -> name to (number to area(x, y, w, h, keyZ)) }
    protected fun screen(x: Float, y: Float, w: Float, h: Float) = area(x, y, w, h, 0.6f)

    /** The square a knob is drawn in, the same for all of them. */
    fun knob(name: String) = knobs.getValue(name).let { Rect(place(it.x, it.y, 2.19f), 1.9f) }

    private fun fader(band: Int, gainDb: Float) = place(apart * (band - 4.5f), faderY + travel * gainDb / GraphicEq.RANGE_DB.toFloat(), 1.9f)

    /** How far the one rendered cap is from where [band]'s stands at [gainDb]. */
    fun capShift(band: Int, gainDb: Float) = fader(band, gainDb) - fader(4, 0f)
    fun capMiddle(band: Int, gainDb: Float) = fader(band, gainDb)

    /** The slot a finger may take the cap in. */
    fun slot(band: Int) = Rect(fader(band, 12f) - Offset(apart / 2, 1.5f), fader(band, -12f) + Offset(apart / 2, 1.5f))
    /** Centimetres on screen for the whole of the scale, top to bottom. */
    val slotTravel get() = fader(0, -12f).y - fader(0, 12f).y
}

internal object SignatureConsole : ConsoleMachine("console", 64.6f, 40.6f) {
    override val apart = 3.2f
    override val faderY = -3.55f
    override val travel = 4f
    override val knobs = mapOf(
        "preamp" to Offset(-26.6f, -5f), "balance" to Offset(-20.6f, -5f), "frequency" to Offset(19f, -5f),
        "gain" to Offset(23.6f, -5f), "q" to Offset(28.2f, -5f), "volume" to Offset(28.2f, -16.4f),
    )
    override val dial = knob("gain")
    override val keys = row(0, 17.75f, 4.3f, 1.5f, "finish" to 18.6f, "window" to 23.25f, "full" to 27.9f) +
        row(1, 2.75f, 7.6f, 1.7f, "graphic" to -12f, "parametric" to -4f, "analyzer" to 4f, "monitor" to 12f) +
        row(2, -9.9f, 4f, 1.7f, "eq" to -27.9f, "headroom" to -23.6f, "pure" to -19.3f) +
        row(2, -9.9f, 3f, 1.7f, "type" to 18.55f, "filter" to 21.9f, "add" to 25.25f, "remove" to 28.6f) +
        row(3, -12.6f, 5.7f, 1.7f, *listOf("a", "b", "copy", "hold", "presets", "save", "profiles", "import", "export", "reset").mapIndexed { i, n -> n to 6.1f * (i - 4.5f) }.toTypedArray()) +
        row(4, -16.5f, 4.4f, 2.5f, "previous" to 13.2f, "play" to 17.9f, "next" to 22.6f) +
        row(5, 17.75f, 5.4f, 1.5f, "motion" to 13.4f)
    override val displays = mapOf(
        "main" to screen(0f, 10.45f, 32.6f, 12f), "bands" to screen(0f, -9.65f, 32.6f, 2f), "peaks" to screen(-23.6f, 1.15f, 13.6f, 5.2f),
        "pipeline" to screen(23.6f, 13.4f, 13.6f, 5.7f), "output" to screen(23.6f, 7.3f, 13.6f, 5.7f), "selected" to screen(23.6f, 1.15f, 13.6f, 5.2f),
        "playing" to screen(-9.9f, -16.5f, 41f, 4.2f),
    )
    override fun meterAt(left: Boolean) = Offset(-23.6f, if (left) 13.4f else 7.3f)
    override val meterW = 13f
    override val meterH = 5.2f
}

/** The plain hi-fi equalizer: ten faders, two meters. */
internal object AnalogEqualizer : ConsoleMachine("analogeq", 55.4f, 23.4f) {
    override val apart = 3f
    override val faderY = 2f
    override val travel = 4.6f
    override val knobs = mapOf("preamp" to Offset(-20.8f, -3.2f), "balance" to Offset(20.8f, -3.2f))
    override val dial = knob("balance")
    override val keys = row(0, -8.3f, 6.4f, 1.8f, *listOf("eq", "graphic", "headroom", "presets", "save", "reset").mapIndexed { i, n -> n to 6.9f * (i - 2.5f) }.toTypedArray()) + row(1, 9.2f, 5.4f, 1.5f, "motion" to 22.7f)
    override val displays = mapOf("bands" to screen(0f, -5f, 30.6f, 2f))
    override fun meterAt(left: Boolean) = Offset(if (left) -20.8f else 20.8f, 4.4f)
    override val meterW = 9.2f
    override val meterH = 5.2f
}
