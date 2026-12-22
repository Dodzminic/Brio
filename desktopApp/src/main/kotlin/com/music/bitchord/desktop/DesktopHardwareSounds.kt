package com.music.bitchord.desktop

import java.util.concurrent.ConcurrentHashMap
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** The machine's own noises: interface feedback, never part of the music. */
internal enum class HardwareSound { KEY, LATCH, MECHANISM }

/**
 * Hardware Mode's mechanical sound effects. They are synthesized here (no downloaded assets), off by
 * default, played at 25 % on their own short clip, and never touch the music: no samples are changed,
 * nothing is mixed into the stream, and with WASAPI Exclusive on they stay silent rather than open a
 * competing output. All audio work runs off the UI thread.
 */
internal object DesktopHardwareSounds {
    private const val RATE = 44_100f

    /** 25 % of full scale, the prompt's level for enabled effects. */
    const val LEVEL = 0.25f

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val clips = ConcurrentHashMap<HardwareSound, Clip>()

    // The level the cached clips were made at; a new volume remakes them.
    @Volatile private var clipLevel = -1

    fun play(sound: HardwareSound) {
        if (!DesktopHardwareMode.soundEffects.value) return
        // Exclusive output belongs to the music alone.
        if (DesktopAudioDevices.wantsExclusive || DesktopPureMode.active.value) return
        scope.launch {
            runCatching {
                val level = DesktopHardwareMode.soundLevel.value
                if (level != clipLevel) {
                    clipLevel = level
                    clips.values.forEach { runCatching { it.close() } }
                    clips.clear()
                }
                val clip = clips.getOrPut(sound) { open(sound, level / 100f) }
                clip.stop()
                clip.framePosition = 0
                clip.start()
            }.onFailure { clips.remove(sound) }
        }
    }

    private fun open(sound: HardwareSound, level: Float): Clip {
        val samples = synthesize(sound, level)
        val bytes = ByteArray(samples.size * 2)
        samples.forEachIndexed { i, s ->
            bytes[i * 2] = (s.toInt() and 0xFF).toByte()
            bytes[i * 2 + 1] = (s.toInt() shr 8).toByte()
        }
        return AudioSystem.getClip().apply {
            open(AudioFormat(RATE, 16, 1, true, false), bytes, 0, bytes.size)
        }
    }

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
