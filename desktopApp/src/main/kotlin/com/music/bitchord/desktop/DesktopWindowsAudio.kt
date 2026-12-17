package com.music.bitchord.desktop

/**
 * WASAPI output. An exclusive request can fall back to the shared mixer on every device change.
 *
 * Java Sound's DirectSound bridge can claim that a USB endpoint accepts ordinary PCM and then
 * either reject the line or render silence when the Windows mix format is unusually high (for
 * example 384 kHz, 32-bit float). WASAPI shared mode accepts the decoder's normal rate and asks
 * the Windows audio engine to convert it to the endpoint's native mix format.
 */
internal object DesktopWindowsAudio {

    private val available: Boolean by lazy {
        DesktopPlatform.isWindows &&
            runCatching { DesktopAnalysisRuntime.loadNative(LIBRARY) }
                .onFailure { DesktopTrackLog.log("native Windows audio unavailable: ${it.message}") }
                .isSuccess
    }

    fun open(device: String, format: DesktopPcmFormat, exclusive: Boolean): Result<Int> = runCatching {
        check(available) { "native Windows audio is unavailable" }
        val bytes = nativeOpen(
            device,
            format.sampleRate,
            format.channels,
            format.bytesPerSample,
            format.isFloat,
            exclusive,
        )
        check(bytes > 0) { nativeLastError().ifBlank { "WASAPI could not open the audio endpoint" } }
        bytes
    }

    fun write(samples: FloatArray, count: Int, gain: Float): Int =
        if (available) nativeWrite(samples, count, gain) else 0

    fun framesPlayed(): Long = if (available) nativeFramesPlayed() else 0L

    /** How long playback has had no working output, in ms; 0 while it has one. Never blocks. */
    fun lostMillis(): Long = if (available) nativeLostMillis() else 0L

    /** How many times a dead stream (unplugged, or a Windows format change) was rebuilt. */
    fun rebuilds(): Int = if (available) nativeRebuilds() else 0

    /** How many times Windows found the output empty mid-play: each is an audible stutter. */
    fun underruns(): Int = if (available) nativeUnderruns() else 0

    fun pause() {
        if (available) nativePause()
    }

    fun resume() {
        if (available) nativeResume()
    }

    fun flush() {
        if (available) nativeFlush()
    }

    fun drain() {
        if (available) nativeDrain()
    }

    fun close() {
        if (available) nativeClose()
    }

    /**
     * The format Windows set for the device in Sound settings, which shared mode converts every
     * app's mix to before the DAC; null when no stream is open or Windows did not say.
     */
    fun deviceFormat(): DeviceFormat? {
        if (!available) return null
        val values = nativeDeviceFormat() ?: return null
        return DeviceFormat(
            values[0], values[1], values[2] != 0, values[3] != 0, values[4], values[5],
        ).takeIf { it.sampleRateHz > 0 && it.bits > 0 }
    }

    data class DeviceFormat(
        val sampleRateHz: Int,
        val bits: Int,
        val isFloat: Boolean,
        val exclusive: Boolean = false,
        val containerBytes: Int = (bits + 7) / 8,
        val bufferBytes: Int = 0,
    )

    fun deviceName(): String? =
        if (available) nativeDeviceName().takeIf(String::isNotBlank) else null

    /** How Windows reaches the open device: "USB", "HDAUDIO", "BTHENUM" and so on; null if unknown. */
    fun deviceBus(): String? =
        if (available) runCatching { nativeDeviceBus() }.getOrNull()?.takeIf(String::isNotBlank) else null

    /**
     * The active render endpoints, keyed by their endpoint id; null when the native library is
     * missing, so the caller can fall back to Java Sound's mixers.
     */
    fun devices(): List<DesktopAudioDevice>? {
        if (!available) return null
        return runCatching {
            nativeDevices().toList().chunked(2).map { (id, name) -> DesktopAudioDevice(id, name.ifBlank { id }, "") }
        }.getOrNull()
    }

    /** Called from the native side when an endpoint is added, removed, enabled or disabled. */
    @JvmStatic
    fun onDevicesChanged() = DesktopAudioDevices.systemChanged()

    @JvmStatic private external fun nativeOpen(
        device: String,
        sampleRate: Int,
        channels: Int,
        bytesPerSample: Int,
        floatingPoint: Boolean,
        exclusive: Boolean,
    ): Int

    @JvmStatic private external fun nativeDevices(): Array<String>
    @JvmStatic private external fun nativeDeviceBus(): String
    @JvmStatic private external fun nativeWrite(samples: FloatArray, count: Int, gain: Float): Int
    @JvmStatic private external fun nativeFramesPlayed(): Long
    @JvmStatic private external fun nativePause()
    @JvmStatic private external fun nativeResume()
    @JvmStatic private external fun nativeFlush()
    @JvmStatic private external fun nativeDrain()
    @JvmStatic private external fun nativeClose()
    @JvmStatic private external fun nativeDeviceName(): String
    @JvmStatic private external fun nativeDeviceFormat(): IntArray?
    @JvmStatic private external fun nativeLastError(): String
    @JvmStatic private external fun nativeLostMillis(): Long
    @JvmStatic private external fun nativeRebuilds(): Int
    @JvmStatic private external fun nativeUnderruns(): Int

    private const val LIBRARY = "bitchord_window"
}
