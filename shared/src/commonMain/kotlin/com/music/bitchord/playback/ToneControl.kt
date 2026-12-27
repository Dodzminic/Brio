package com.music.bitchord.playback

import kotlin.math.round

/**
 * Bass, mid and treble, as an amplifier has them: three wide filters instead of an equalizer.
 *
 * The corners stand about a decade apart round 1 kHz, so each knob keeps to its own part. Bass is a
 * shelf from the kick drum down, treble one from the consonants and cymbals up, and mid a hill two
 * and a half octaves wide where voices are. The shelves' Q is below Butterworth, so they bend
 * gently and never overshoot. ±6 dB is twice or half the voltage: plenty for taste, and little
 * enough that the level given up for it stays small.
 */
object ToneControl {
    const val RANGE_DB = 6f
    const val STEP_DB = 0.5f
    const val BASS_HZ = 110f
    const val MID_HZ = 1_000f
    const val TREBLE_HZ = 7_000f
    const val SHELF_Q = 0.6f
    const val MID_Q = 0.55f

    /** [db] on the knob's own steps and within its reach. */
    fun clean(db: Float): Float = if (!db.isFinite()) 0f else (round(db / STEP_DB) * STEP_DB).coerceIn(-RANGE_DB, RANGE_DB)

    /**
     * The three knobs as a curve. The whole of the largest boost is taken off first, not half as for
     * the equalizer's tabs: no peak can pass full scale, so the limiter never has to act.
     */
    fun curve(levels: ToneLevels): EqCurve {
        val gains = FloatArray(EqLayout.SLOTS)
        val qs = FloatArray(EqLayout.SLOTS) { 0.707f }
        gains[EqLayout.BASS] = levels.bass
        gains[EqLayout.MID] = levels.mid
        gains[EqLayout.TREBLE] = levels.treble
        qs[EqLayout.BASS] = SHELF_Q
        qs[EqLayout.MID] = MID_Q
        qs[EqLayout.TREBLE] = SHELF_Q
        // Bass and treble reach their full number only below 20 Hz and above 20 kHz, where the sum is not looked at.
        return EqCurve(gains, qs, -maxOf(peakDb(gains, qs), levels.bass, levels.treble))
    }
}

/** Where the three knobs stand, in decibels. */
data class ToneLevels(val bass: Float = 0f, val mid: Float = 0f, val treble: Float = 0f) {
    val neutral: Boolean get() = bass == 0f && mid == 0f && treble == 0f

    fun clean() = ToneLevels(ToneControl.clean(bass), ToneControl.clean(mid), ToneControl.clean(treble))

    /** As it is stored: "3.0,0.0,-1.5". */
    fun encode() = "$bass,$mid,$treble"

    companion object {
        val NEUTRAL = ToneLevels()

        fun decode(text: String): ToneLevels = text.split(',').map { it.trim().toFloatOrNull() ?: 0f }
            .let { ToneLevels(it.getOrElse(0) { 0f }, it.getOrElse(1) { 0f }, it.getOrElse(2) { 0f }).clean() }
    }
}

/** Ready-made settings of the three knobs. */
enum class TonePreset(val label: String, val levels: ToneLevels) {
    NEUTRAL("Neutral", ToneLevels.NEUTRAL),
    WARM("Warm", ToneLevels(3f, 0f, -2f)),
    BRIGHT("Bright", ToneLevels(-1f, 0f, 3f)),
    VOICE("Voices forward", ToneLevels(-2f, 2.5f, 0f)),
    QUIET("Quiet listening", ToneLevels(4f, 0f, 2f)),
    LESS_BOOM("Less boom", ToneLevels(-4f, 0f, 0f)),
}
