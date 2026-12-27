package com.music.bitchord.desktop.atmosphere

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

/**
 * What the lights know of the music: the bars [com.music.bitchord.desktop.DesktopSpectrum] already
 * measures, eased for the eye. It only ever reads; nothing here can reach the sound.
 */
internal class AtmosphereSound {
    /** Measured bars, 0..1, low to high, eased. */
    val bands = FloatArray(BANDS)
    var bass = 0f; private set
    var mid = 0f; private set
    var high = 0f; private set
    /** All of it together, over about half a second. */
    var energy = 0f; private set
    /** The same over some eight seconds: how lively the song is just now. */
    var mood = 0f; private set
    /** Ages in seconds of the last [WAVES] beats, and how hard each fell; an old one is past [WAVE_LIFE]. */
    val waveAge = FloatArray(WAVES) { WAVE_LIFE }
    val waveForce = FloatArray(WAVES)

    private var slowBass = 0f
    private var spread = 0.08f
    private var lastBass = 0f
    private var sinceBeat = 1f

    /** One frame on: [fresh] is what was just measured, or null when nothing sounds. */
    fun advance(fresh: FloatArray?, seconds: Float, scene: AtmosphereScene) {
        val dt = seconds.coerceIn(0f, 0.1f)
        val calm = 0.25f + scene.smoothness
        val rise = 1 - exp(-dt / (0.035f * calm))
        val fall = 1 - exp(-dt / (0.22f * calm))
        for (i in bands.indices) {
            val to = fresh?.get(i) ?: 0f
            bands[i] += (to - bands[i]) * if (to > bands[i]) rise else fall
        }
        bass = mean(0, 6); mid = mean(6, 15); high = mean(15, BANDS)
        val lows = 1.5f - scene.response; val highs = 0.5f + scene.response
        val now = ((bass * lows + mid + high * highs) / 3f).coerceIn(0f, 1f)
        energy += (now - energy) * (1 - exp(-dt / 0.45f))
        mood += (energy - mood) * (1 - exp(-dt / 8f))
        for (i in waveAge.indices) waveAge[i] = (waveAge[i] + dt).coerceAtMost(WAVE_LIFE)
        listen(fresh, dt, scene.beat)
    }

    /** A beat is the lows jumping clear of what they have been doing. Nothing is counted out when the music has none. */
    private fun listen(fresh: FloatArray?, dt: Float, sensitivity: Float) {
        sinceBeat += dt
        var raw = 0f
        if (fresh != null) for (i in 0 until 5) raw += fresh[i] / 5
        val jump = raw - lastBass
        val clear = slowBass + spread * (2.1f - 1.6f * sensitivity)
        if (fresh != null && jump > 0.02f && raw > clear && raw > 0.18f && sinceBeat >= BEAT_GAP) {
            sinceBeat = 0f
            val oldest = waveAge.indices.maxBy { waveAge[it] }
            waveAge[oldest] = 0f
            waveForce[oldest] = (0.45f + (raw - slowBass) * 1.4f).coerceIn(0.3f, 1f)
        }
        lastBass = raw
        val ease = 1 - exp(-dt / 0.9f)
        slowBass += (raw - slowBass) * ease
        spread = max(0.03f, sqrt(spread * spread + ((raw - slowBass) * (raw - slowBass) - spread * spread) * ease))
    }

    /** 0..1, how hard the last measured beat still rings. */
    val ring: Float get() { var most = 0f; for (i in waveAge.indices) if (waveAge[i] < WAVE_LIFE) most = max(most, waveForce[i] * exp(-waveAge[i] * 6.5f)); return most }

    /** Whether anything is still settling after the music stopped. */
    val moving: Boolean get() = energy > 0.004f || bands.any { it > 0.01f } || waveAge.any { it < WAVE_LIFE }

    private fun mean(from: Int, to: Int): Float { var sum = 0f; for (i in from until to) sum += bands[i]; return sum / (to - from) }

    companion object {
        const val BANDS = 24
        const val WAVES = 4
        const val WAVE_LIFE = 2.6f
        /** Never three beats in one second, so no light here can flicker. */
        const val BEAT_GAP = 0.36f
    }
}

/**
 * The Cinematic Director: how strong and how quick the lights are to be for the music as it is. It
 * knows energy, not verses, and says no more than that.
 */
internal object AtmosphereDirector {
    class Say(val light: Float, val pace: Float)

    fun of(mood: Float, singing: Boolean): Say {
        val lively = smooth(mood / 0.55f)
        // With nobody singing the lights have the stage, but quietly.
        val room = if (singing) 1f else 0.88f
        return Say((0.55f + 0.6f * lively) * room, 0.5f + 0.75f * lively)
    }
}

internal fun smooth(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
