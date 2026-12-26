package com.music.bitchord.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.music.bitchord.ui.components.LocalMotionPace
import com.music.bitchord.ui.components.pacedFrame
import com.music.bitchord.ui.rememberIsForeground
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/** What the drawn fader caps do while music plays. All but the first are for the eye only. */
internal enum class FaderMotion(val label: String, val about: String) {
    AUTHENTIC("Authentic", "Moves only when a setting changes"),
    REACTIVE("Reactive", "Each follows its own frequencies"),
    WAVE("Wave", "A slow wave across all ten"),
    PULSE("Pulse", "All ten move with the beat"),
}

/** Each from 0 to 1. */
internal data class MotionFeel(val intensity: Float = 0.5f, val speed: Float = 0.5f, val smoothness: Float = 0.5f) {
    fun stored() = "$intensity,$speed,$smoothness"

    companion object {
        fun of(stored: String): MotionFeel {
            val parts = stored.split(',').mapNotNull { it.toFloatOrNull()?.takeIf(Float::isFinite)?.coerceIn(0f, 1f) }
            return if (parts.size == 3) MotionFeel(parts[0], parts[1], parts[2]) else MotionFeel()
        }
    }
}

/** What was measured of the music for the faders: a level in dB around each band, and whether anything sounds at all. */
internal class BandLevels(val db: FloatArray, val sounding: Boolean)

/** The levels of the ten bands out of the console's own spectrum. */
internal class BandListener {
    private var analyser = SpectrumAnalyser(4_096)
    private var size = 4_096
    private var quiet = 0.0

    fun next(reading: SignalTap.Reading, dt: Double): BandLevels {
        // How much was read was settled on the last look's rate, and a song at a higher one may have begun since.
        val wanted = minOf(sizeAt(reading.sampleRate), reading.left.size)
        if (wanted != size) { size = wanted; analyser = SpectrumAnalyser(wanted) }
        // A look between two blocks has no peak of its own.
        if (max(reading.peakLeft, reading.peakRight) > SILENCE) quiet = 0.0 else quiet += dt
        val points = analyser.next(reading.newest(size), SignalChannel.BOTH, SignalAveraging.OFF, dt)
        return BandLevels(FloatArray(BANDS) { band -> val at = ranges[band]; (10 * log10(at.sumOf { 10.0.pow(points[it] / 10.0) } / at.count())).toFloat() }, quiet < 0.5)
    }

    companion object {
        const val BANDS = 10
        /** -60 dBFS. */
        private const val SILENCE = 0.001f
        /** About a twelfth of a second at every rate, so the low bands can be told apart. */
        fun sizeAt(rate: Int) = if (rate > 96_000) 16_384 else if (rate > 48_000) 8_192 else 4_096
        /** Half an octave to either side of each band. */
        private val ranges = GraphicEq.BANDS_HZ.map { hz ->
            (0 until SpectrumAnalyser.POINTS).filter { SpectrumAnalyser.hz(it.toDouble()) in hz / sqrt(2.0)..hz * sqrt(2.0) }
        }
    }
}

/**
 * Ten motors that push the drawn caps away from where they stand. It is given measurements and time and returns
 * distances in dB of the scale; it knows no setting and can change none, so the sound cannot follow it.
 */
internal class FaderMotor {
    val offsets = FloatArray(BandListener.BANDS)
    private val speeds = FloatArray(BandListener.BANDS)
    private val usual = FloatArray(BandListener.BANDS)
    private val follow = FloatArray(BandListener.BANDS)
    private val targets = FloatArray(BandListener.BANDS)
    private var last: FloatArray? = null
    private var phase = 0.0
    private var swell = 0f
    private var usualRise = 0f
    private var sinceBeat = 1.0
    private var beat = 0f
    /** Beats found so far. */
    var beats = 0
        private set

    val atRest get() = offsets.all { it == 0f } && speeds.all { it == 0f }

    /** New levels, [dt] seconds after the ones before. */
    fun hear(levels: FloatArray, dt: Double, feel: MotionFeel) {
        val before = last
        last = levels
        if (before == null) { levels.copyInto(usual); return }
        // A band moves by how far it is from its own last few seconds, so bass does not simply stand higher than treble.
        val settle = (1 - exp(-dt / 3.0)).toFloat()
        val rise = share(dt, 0.12 - 0.08 * feel.speed)
        val fall = share(dt, 0.55 - 0.4 * feel.speed)
        for (i in usual.indices) {
            val level = max(levels[i], -80f)
            usual[i] += (level - usual[i]) * settle
            val now = ((level - usual[i]) / 12f).coerceIn(-1f, 1f)
            follow[i] += (now - follow[i]) * if (now > follow[i]) rise else fall
        }
        // A beat is a sudden rise in the low half, well above how much it usually rises.
        var up = 0f
        for (i in 0 until 5) up += (max(levels[i], -60f) - max(before[i], -60f)).coerceAtLeast(0f)
        up /= 5
        sinceBeat += dt
        if (up > 3f && up > usualRise * 2.5f && sinceBeat > 0.22) {
            beats++
            sinceBeat = 0.0
            beat = (0.55f + up / 20f).coerceAtMost(1f)
        }
        usualRise += (up - usualRise) * share(dt, 1.0)
    }

    /** Moves everything on by [dt] seconds. Null [motion] brings all ten home; [firmly] when a hand is waiting for them. */
    fun step(motion: FaderMotion?, feel: MotionFeel, dt: Double, firmly: Boolean = false) {
        val time = dt.coerceIn(0.0, 0.1)
        val reach = 1f + 8f * feel.intensity
        val moving = motion != null && motion != FaderMotion.AUTHENTIC
        swell = if (moving) (swell + time.toFloat() / 0.8f).coerceAtMost(1f) else 0f
        if (motion == FaderMotion.WAVE) phase = (phase + time * (0.08 + 0.42 * feel.speed)) % 1.0
        beat *= exp(-time / (0.45 - 0.3 * feel.speed)).toFloat()
        if (!moving) { beat = 0f; follow.fill(0f); last = null; usualRise = 0f }
        for (i in targets.indices) targets[i] = reach * swell * when (motion) {
            FaderMotion.REACTIVE -> follow[i]
            FaderMotion.WAVE -> sin(2 * PI * (phase - i / 10.0)).toFloat()
            FaderMotion.PULSE -> beat
            else -> 0f
        }
        // A spring without a bounce, driven by a motor that can only pull so hard and run so fast.
        val stiff = if (firmly) 32f else if (!moving) 9f else 22f - 14f * feel.smoothness
        val pull = if (firmly) 6_000f else 900f - 500f * feel.smoothness
        val steps = (time / 0.004).toInt() + 1
        val part = (time / steps).toFloat()
        for (i in offsets.indices) {
            repeat(steps) {
                val force = (stiff * stiff * (targets[i] - offsets[i]) - 2 * stiff * speeds[i]).coerceIn(-pull, pull)
                speeds[i] = (speeds[i] + force * part).coerceIn(-FASTEST, FASTEST)
                offsets[i] += speeds[i] * part
            }
            if (!moving && abs(offsets[i]) < 0.02f && abs(speeds[i]) < 0.2f) { offsets[i] = 0f; speeds[i] = 0f }
        }
    }

    /** Everything home at once, for when nobody sees it. */
    fun home() { offsets.fill(0f); speeds.fill(0f); step(null, MotionFeel(), 0.0) }

    companion object {
        /** dB of the scale a second: from one end to the other in a fifth of a second. */
        const val FASTEST = 120f
        private fun share(dt: Double, seconds: Double) = (1 - exp(-dt / seconds)).toFloat()

        /** Where a cap that stands at [gain] is drawn: it slows towards the end of its slot and never leaves it. */
        fun drawn(gain: Float, offset: Float): Float {
            if (offset == 0f) return gain
            val room = if (offset > 0) GraphicEq.RANGE_DB.toFloat() - gain else GraphicEq.RANGE_DB.toFloat() + gain
            return if (room <= 0.01f) gain else gain + room * tanh(offset / room)
        }
    }
}

/** The motors of one face as it is drawn. Only drawing reads [offset]. */
@Stable
internal class FaderMotionState {
    private val drawn = List(BandListener.BANDS) { mutableFloatStateOf(0f) }
    /** The caps are away from their settings, or about to be. */
    var active by mutableStateOf(false)
    private var hands = 0
    private var touchedAt = 0L

    fun offset(band: Int) = drawn[band].floatValue
    fun show(motor: FaderMotor) = drawn.forEachIndexed { i, state -> state.floatValue = motor.offsets[i] }
    fun take() { hands++ }
    fun letGo() { hands--; touch() }
    private fun touch() { touchedAt = System.nanoTime() }

    private var known: ParametricTuning? = null
    fun follow(now: ParametricTuning) { if (known != null && known != now) touch(); known = now }

    fun held(now: Long) = hands > 0 || touchedAt != 0L && now - touchedAt < REST_NS

    private companion object { const val REST_NS = 2_000_000_000L }
}

/** Runs the chosen motion over [meters] while it is seen, something sounds, and no hand is on a fader. [still] is Efficiency or reduced motion. */
@Composable
internal fun rememberFaderMotion(meters: ConsoleMeters, playing: Boolean, still: Boolean): FaderMotionState {
    val state = remember { FaderMotionState() }
    val motor = remember { FaderMotor() }
    val motion by DesktopConsole.motion.collectAsState()
    val visible = rememberIsForeground()
    val pace = LocalMotionPace.current.machineNanos
    val run = playing && visible && !still && motion != FaderMotion.AUTHENTIC
    LaunchedEffect(run, visible, still, pace) {
        if (!visible || still) { motor.home(); state.show(motor); state.active = false; return@LaunchedEffect }
        var last = 0L
        var heard: BandLevels? = null
        var heardAt = 0L
        do {
            val more = pacedFrame(pace) { now ->
                val feel = DesktopConsole.feel.value
                val levels = meters.bands
                if (levels != null && levels !== heard) {
                    motor.hear(levels.db, if (heardAt == 0L) 0.04 else ((now - heardAt) / 1e9).coerceIn(0.001, 0.5), feel)
                    heard = levels
                    heardAt = now
                }
                val held = state.held(System.nanoTime())
                val on = run && !held && levels?.sounding == true
                motor.step(if (on) DesktopConsole.motion.value else null, feel, if (last == 0L) 1.0 / 60 else (now - last) / 1e9, firmly = held)
                last = now
                state.active = on || !motor.atRest
                state.show(motor)
                run || !motor.atRest
            }
        } while (more)
    }
    return state
}

/** Said on the machine while the caps are not where their settings are. */
internal fun motionNote(motion: FaderMotion, active: Boolean) = if (active) "● ${motion.label.uppercase()} MOTION · FOR SHOW, THE SOUND IS UNCHANGED" else null
