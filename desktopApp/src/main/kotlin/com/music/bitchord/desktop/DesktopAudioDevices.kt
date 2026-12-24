package com.music.bitchord.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.Mixer
import javax.sound.sampled.SourceDataLine

/** One place the samples can be sent. */
internal data class DesktopAudioDevice(val id: String, val name: String, val description: String)

/**
 * The output devices this machine offers, and which one playback should use.
 *
 * Android picks a route through `AudioManager`; a desktop picks a mixer. The choice is stored by
 * name rather than by index, because the order changes when a device is plugged in or removed.
 */
internal object DesktopAudioDevices {

    /** Follows whatever the system calls the default. */
    const val SYSTEM_DEFAULT = ""
    private const val KEY_DEVICE = "audio_output_device"

    private val _selected = MutableStateFlow(DesktopPersistence().string(KEY_DEVICE))

    /** The stored choice: a device id, or blank for the system's own default. */
    val selected: StateFlow<String> = _selected

    private const val EXCLUSIVE = "wasapi_exclusive"
    private const val BUFFER = "audio_buffer_mode"
    private const val BUFFER_CUSTOM = "audio_buffer_custom_ms"
    private const val PER_DEVICE = "audio_device_settings"

    /** Settings a chosen device was given of its own; the general ones serve every other. */
    private val perDevice = LinkedHashMap(OutputDeviceSettings.decode(DesktopPersistence().string(PER_DEVICE)))

    private val _exclusive = MutableStateFlow(exclusiveFor(_selected.value))

    /** The listener's own choice for the selected device; see [wantsExclusive] for what is asked of it. */
    val exclusive: StateFlow<Boolean> = _exclusive

    private val _buffer = MutableStateFlow(bufferFor(_selected.value))
    val buffer: StateFlow<OutputBuffer> = _buffer

    private val _customBufferMs = MutableStateFlow(customFor(_selected.value))
    val customBufferMs: StateFlow<Int> = _customBufferMs

    private val _dopUpTo = MutableStateFlow(dopFor(_selected.value))

    /** The highest DSD the selected device was set up to take as it is, over DoP; 0 when it was not. */
    val dopUpTo: StateFlow<Int> = _dopUpTo

    /** Never for the system default, which can become another device at any moment. */
    private fun dopFor(id: String): Int = settingsFor(id)?.dopUpTo ?: 0

    fun setDopUpTo(times: Int) {
        if (!DesktopPlatform.isWindows || _selected.value == SYSTEM_DEFAULT) return
        val wanted = times.takeIf { it in DesktopDsd.DOP_CHOICES } ?: 0
        save({}) { copy(dopUpTo = wanted.takeIf { it > 0 }) }
        _dopUpTo.value = wanted
    }

    /** Whether the output is asked for exclusively: by the listener's setting, or by Pure Mode over it. */
    val wantsExclusive: Boolean
        get() = DesktopPlatform.isWindows && (_exclusive.value || DesktopPureMode.active.value)

    /** The buffer length to open the output with, in ms; 0 for the output mode's own. */
    val bufferMs: Int get() = bufferMillis(_buffer.value, _customBufferMs.value)

    private fun exclusiveFor(id: String): Boolean =
        DesktopPlatform.isWindows && (settingsFor(id)?.exclusive ?: DesktopPersistence().boolean(EXCLUSIVE, false))

    private fun bufferFor(id: String): OutputBuffer = settingsFor(id)?.buffer
        ?: DesktopPersistence().string(BUFFER).let { name -> OutputBuffer.entries.firstOrNull { it.name == name } }
        ?: OutputBuffer.AUTOMATIC

    private fun customFor(id: String): Int = settingsFor(id)?.customMs
        ?: DesktopPersistence().string(BUFFER_CUSTOM).toIntOrNull()?.coerceIn(OutputDeviceSettings.MIN_MS, OutputDeviceSettings.MAX_MS)
        ?: OutputDeviceSettings.DEFAULT_CUSTOM_MS

    private fun settingsFor(id: String): OutputDeviceSettings? =
        if (id == SYSTEM_DEFAULT) null else synchronized(perDevice) { perDevice[id] }

    /** Saves to the selected device, or to the general settings while the system default is chosen. */
    private fun save(general: DesktopPersistence.() -> Unit, own: OutputDeviceSettings.() -> OutputDeviceSettings) {
        val id = _selected.value
        if (id == SYSTEM_DEFAULT) {
            DesktopPersistence().general()
            return
        }
        val text = synchronized(perDevice) {
            val updated = (perDevice.remove(id) ?: OutputDeviceSettings()).own()
            perDevice[id] = updated // last, so the longest unused is the one dropped
            OutputDeviceSettings.encode(perDevice)
        }
        DesktopPersistence().saveString(PER_DEVICE, text)
    }

    /** Whether choosing [id] would open it exclusively. */
    fun opensExclusive(id: String): Boolean = DesktopPlatform.isWindows && (DesktopPureMode.active.value || exclusiveFor(id))

    /** The settings [id] was given of its own, or null while it follows the general ones. */
    fun ownSettings(id: String): OutputDeviceSettings? = settingsFor(id)

    fun setExclusive(enabled: Boolean) {
        if (!DesktopPlatform.isWindows) return
        save({ saveBoolean(EXCLUSIVE, enabled) }) { copy(exclusive = enabled) }
        _exclusive.value = enabled
    }

    fun setBuffer(mode: OutputBuffer) {
        save({ saveString(BUFFER, mode.name) }) { copy(buffer = mode) }
        _buffer.value = mode
    }

    fun setCustomBufferMs(ms: Int) {
        val wanted = ms.coerceIn(OutputDeviceSettings.MIN_MS, OutputDeviceSettings.MAX_MS)
        save({ saveString(BUFFER_CUSTOM, wanted.toString()) }) { copy(customMs = wanted) }
        _customBufferMs.value = wanted
    }

    fun select(id: String) {
        DesktopPersistence().saveString(KEY_DEVICE, id)
        // Before the selection itself, which is what makes the engine reopen the output.
        _exclusive.value = exclusiveFor(id)
        _customBufferMs.value = customFor(id)
        _buffer.value = bufferFor(id)
        _dopUpTo.value = dopFor(id)
        _selected.value = id
    }

    private val _changes = MutableStateFlow(0)

    /** Bumped whenever the system's set of outputs changes; lists keyed on it re-enumerate. */
    val changes: StateFlow<Int> = _changes

    internal fun systemChanged() = _changes.update { it + 1 }

    /**
     * Every output that can actually play audio, newest enumeration each call.
     *
     * On Windows these are WASAPI endpoints keyed by endpoint id — what the native sink opens —
     * rather than Java Sound mixers, whose names only loosely match an endpoint and include
     * entries such as "Primary Sound Driver" that no endpoint answers to.
     */
    fun available(): List<DesktopAudioDevice> {
        if (DesktopPlatform.isWindows) {
            DesktopWindowsAudio.devices()?.let { endpoints ->
                adoptLegacyChoice(endpoints)
                return endpoints
            }
        }
        return runCatching {
            AudioSystem.getMixerInfo()
                .filter { info ->
                    runCatching {
                        AudioSystem.getMixer(info).isLineSupported(DataLine.Info(SourceDataLine::class.java, null))
                    }.getOrDefault(false)
                }
                .map { DesktopAudioDevice(it.name, it.name, it.description.orEmpty()) }
                .distinctBy { it.id }
        }.getOrDefault(emptyList())
    }

    /** A choice stored by mixer name before endpoint ids, moved onto the endpoint of that name. */
    private fun adoptLegacyChoice(endpoints: List<DesktopAudioDevice>) {
        val stored = _selected.value
        if (stored == SYSTEM_DEFAULT || endpoints.any { it.id == stored }) return
        endpoints.firstOrNull { it.name.equals(stored, ignoreCase = true) }?.let { select(it.id) }
    }

    /**
     * The mixer to open, or null for the system default.
     *
     * A stored device that is no longer present falls back to the default rather than failing —
     * headphones get unplugged, and that should not stop playback.
     */
    fun mixerFor(id: String): Mixer? {
        if (id == SYSTEM_DEFAULT) return null
        return runCatching {
            AudioSystem.getMixerInfo()
                .firstOrNull { it.name == id }
                ?.let(AudioSystem::getMixer)
        }.getOrNull()
    }

    /** What Settings shows for the stored choice. */
    fun label(): String {
        val stored = _selected.value
        val default = DesktopStrings["d_system_default", "System default"]
        if (stored == SYSTEM_DEFAULT) return default
        // An unplugged choice plays on the default until it returns, so say so rather than
        // showing a raw endpoint id.
        return available().firstOrNull { it.id == stored }?.name ?: default
    }
}
