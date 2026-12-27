package com.music.bitchord.desktop

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** The machine's own noises: interface feedback, never part of the music. */
internal enum class HardwareSound { KEY, LATCH, MECHANISM }

/** The noises themselves, made here from nothing: no downloaded recordings. */
internal object HardwareNoises {
    const val RATE = 44_100f

    /** 25 % of full scale, the level sounds start at. */
    const val LEVEL = 0.25f

    /** Mono 16-bit PCM for [sound], peaking at [level] of full scale. */
    fun synthesize(sound: HardwareSound, level: Float = LEVEL): ShortArray {
        val noise = Random(sound.ordinal + 7)
        val raw = when (sound) {
            // A short, bright key click.
            HardwareSound.KEY -> render(0.014f) { t ->
                (noise.nextFloat() * 2f - 1f) * exp(-t / 0.0018f) * 0.6f + sin(2 * PI * 3_200 * t).toFloat() * exp(-t / 0.003f)
            }
            // A latch: two clicks with a low thump under them.
            HardwareSound.LATCH -> render(0.080f) { t ->
                val click = { at: Float -> if (t < at) 0f else (noise.nextFloat() * 2f - 1f) * exp(-(t - at) / 0.002f) }
                click(0f) + click(0.034f) * 0.8f + sin(2 * PI * 140 * t).toFloat() * exp(-t / 0.025f) * 0.9f
            }
            // The transport: a soft motor hum that swells and fades.
            HardwareSound.MECHANISM -> render(0.280f) { t ->
                val swell = sin(PI * (t / 0.28f)).toFloat()
                (sin(2 * PI * 92 * t).toFloat() * 0.7f + sin(2 * PI * 184 * t).toFloat() * 0.2f +
                    (noise.nextFloat() * 2f - 1f) * 0.1f) * swell
            }
        }
        val peak = raw.maxOf { kotlin.math.abs(it) }.coerceAtLeast(1e-6f)
        return ShortArray(raw.size) { (raw[it] / peak * level.coerceIn(0f, 1f) * Short.MAX_VALUE).toInt().toShort() }
    }

    private inline fun render(seconds: Float, wave: (Float) -> Float): FloatArray =
        FloatArray((seconds * RATE).toInt()) { wave(it / RATE) }
}
