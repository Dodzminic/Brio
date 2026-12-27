package com.music.bitchord.desktop

import java.util.concurrent.ConcurrentHashMap
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Hardware Mode's mechanical sound effects. They are synthesized in [HardwareNoises] (no downloaded assets), off by
 * default, played at 25 % on their own short clip, and never touch the music: no samples are changed,
 * nothing is mixed into the stream, and with WASAPI Exclusive on they stay silent rather than open a
 * competing output. All audio work runs off the UI thread.
 */
internal object DesktopHardwareSounds {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val clips = ConcurrentHashMap<HardwareSound, Clip>()

    // The level the cached clips were made at; a new volume remakes them.
    @Volatile private var clipLevel = -1

    fun play(sound: HardwareSound, machine: MachineSettings) {
        if (!machine.sounds) return
        // Exclusive output belongs to the music alone.
        if (DesktopAudioDevices.wantsExclusive || DesktopPureMode.active.value) return
        scope.launch {
            runCatching {
                val level = machine.soundLevel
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
        val samples = HardwareNoises.synthesize(sound, level)
        val bytes = ByteArray(samples.size * 2)
        samples.forEachIndexed { i, s ->
            bytes[i * 2] = (s.toInt() and 0xFF).toByte()
            bytes[i * 2 + 1] = (s.toInt() shr 8).toByte()
        }
        return AudioSystem.getClip().apply {
            open(AudioFormat(HardwareNoises.RATE, 16, 1, true, false), bytes, 0, bytes.size)
        }
    }
}
