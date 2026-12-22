package com.music.bitchord.desktop

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.pow

/**
 * Crossfeed for headphones: a little of each side's bass, slightly late, reaches the other ear, as it
 * does from speakers. The filter pair and its three settings are those of Boris Mikhaylov's bs2b
 * (MIT), after Benjamin Bauer; see NOTICE.
 */
internal class DesktopCrossfeed {
    /** [feedDb] is how far below the direct sound the crossed bass sits: smaller is stronger. */
    enum class Level(val label: String, val cutHz: Double, val feedDb: Double) {
        OFF("Off", 0.0, 0.0),
        LIGHT("Light", 650.0, 9.5),
        MEDIUM("Medium", 700.0, 6.0),
        STRONG("Strong", 700.0, 4.5),
    }

    private var level = Level.OFF
    private var channels = 0
    private var sampleRate = 0
    private var wet = 0f
    private var a0Low = 0.0
    private var b1Low = 0.0
    private var a0High = 0.0
    private var a1High = 0.0
    private var b1High = 0.0
    private var gain = 1.0
    private val low = DoubleArray(2)
    private val high = DoubleArray(2)
    private val last = DoubleArray(2)

    fun configure(channels: Int, sampleRate: Int) {
        if (channels == this.channels && sampleRate == this.sampleRate) return
        this.channels = channels
        this.sampleRate = sampleRate
        reset()
        if (level != Level.OFF) tune()
    }

    fun reset() {
        low.fill(0.0)
        high.fill(0.0)
        last.fill(0.0)
    }

    private fun tune() {
        val lowDb = level.feedDb * -5 / 6 - 3
        val highDb = level.feedDb / 6 - 3
        val lowGain = 10.0.pow(lowDb / 20)
        val highGain = 1 - 10.0.pow(highDb / 20)
        val highHz = level.cutHz * 2.0.pow((lowDb - 20 * log10(highGain)) / 12)
        b1Low = exp(-2 * PI * level.cutHz / sampleRate)
        a0Low = lowGain * (1 - b1Low)
        b1High = exp(-2 * PI * highHz / sampleRate)
        a0High = 1 - highGain * (1 - b1High)
        a1High = -b1High
        // Keeps what both sides share at the level it came in at.
        gain = 1 / (1 - highGain + lowGain)
    }

    /** Blends [count] interleaved samples of [block] in place, fading in and out of use. */
    fun process(block: FloatArray, count: Int, wanted: Level) {
        if (channels != 2 || sampleRate == 0 || (wanted == Level.OFF && wet == 0f)) return
        // A change of strength goes out and comes back in, a hundredth of a second each way.
        if (wanted != level && wet == 0f) {
            level = wanted
            reset()
            tune()
        }
        val step = 1f / (sampleRate * FADE_SECONDS)
        var i = 0
        while (i + 1 < count) {
            val left = block[i].toDouble()
            val right = block[i + 1].toDouble()
            low[0] = a0Low * left + b1Low * low[0]
            low[1] = a0Low * right + b1Low * low[1]
            high[0] = a0High * left + a1High * last[0] + b1High * high[0]
            high[1] = a0High * right + a1High * last[1] + b1High * high[1]
            last[0] = left
            last[1] = right
            wet = if (wanted == level) min(1f, wet + step) else maxOf(0f, wet - step)
            block[i] = (left + wet * ((high[0] + low[1]) * gain - left)).toFloat()
            block[i + 1] = (right + wet * ((high[1] + low[0]) * gain - right)).toFloat()
            i += 2
        }
        for (c in 0..1) {
            if (abs(low[c]) < 1e-15) low[c] = 0.0
            if (abs(high[c]) < 1e-15) high[c] = 0.0
        }
    }

    private companion object {
        const val FADE_SECONDS = 0.01f
    }
}
