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

    /** [bufferMs] is the length asked for; 0 leaves it to the output mode's own. */
    fun open(device: String, format: DesktopPcmFormat, exclusive: Boolean, bufferMs: Int = 0): Result<Int> = runCatching {
        check(available) { "native Windows audio is unavailable" }
        val bytes = nativeOpen(
            device,
            format.sampleRate,
            format.channels,
            format.bytesPerSample,
            format.isFloat,
            exclusive,
            bufferMs,
            format.dop,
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

    /** Why the last request for exclusive output went to the shared mixer. Never blocks. */
    fun exclusiveRefusal(): ExclusiveRefusal? =
        if (available) ExclusiveRefusal.of(nativeExclusiveRefusal()) else null

    /** Whether the library is there, which a test needs to know before it asks about real devices. */
    val isAvailable: Boolean get() = available

    /** What a driver says it takes in exclusive stereo. Reported, not proven by playing it. */
    data class Capabilities(
        /** Set when the device could not be asked properly: in use, not allowed, or no answer. */
        val problem: ExclusiveRefusal?,
        val mixRateHz: Int?,
        val mixChannels: Int?,
        /** The bit depths taken at each rate; "32-bit float" last. Rates it refuses are absent. */
        val formats: Map<Int, List<String>>,
    )

    /**
     * Asks the driver of [device] (blank for the default) about every rate worth asking for. Uses a
     * client of its own that is never started, so what is playing is not touched, but drivers can
     * be slow to answer: call it off the UI thread.
     */
    fun probe(device: String): Capabilities? {
        if (!available) return null
        val values = nativeProbe(device, PROBE_RATES) ?: return null
        return Capabilities(
            problem = ExclusiveRefusal.of(values[0]),
            mixRateHz = values[1].takeIf { it > 0 },
            mixChannels = values[2].takeIf { it > 0 },
            formats = PROBE_RATES.withIndex()
                .associate { (at, rate) -> rate to depthsOf(values[3 + at]) }
                .filterValues { it.isNotEmpty() },
        )
    }

    /** What Windows knows about a device; null fields are what it would not say. */
    data class Details(
        val id: String,
        val name: String?,
        val adapter: String?,
        val bus: String?,
        val maker: String?,
        val driverProvider: String?,
        val driverVersion: String?,
        /** Whether the device turns itself down; false means Windows does it, in shared mode only. */
        val hardwareVolume: Boolean?,
        val volumePercent: Int?,
        val muted: Boolean?,
    )

    /** Reads [device]'s own details, blank for the default. Quick, but not for the audio thread. */
    fun details(device: String): Details? {
        if (!available) return null
        val v = nativeDetails(device)
        fun at(i: Int) = v.getOrNull(i)?.trim()?.takeIf(String::isNotEmpty)
        return Details(
            at(9) ?: return null, at(0), at(1), at(2), at(3), at(4), at(5),
            at(6)?.let { it == "1" }, at(7)?.toIntOrNull(), at(8)?.let { it == "1" },
        )
    }

    internal fun depthsOf(mask: Int): List<String> = buildList {
        if (mask and 1 != 0) add("16-bit")
        if (mask and 6 != 0) add("24-bit")
        if (mask and 8 != 0) add("32-bit")
        if (mask and 16 != 0) add("32-bit float")
    }

    private val PROBE_RATES = intArrayOf(44_100, 48_000, 88_200, 96_000, 176_400, 192_000, 352_800, 384_000, 705_600, 768_000)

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
        bufferMs: Int,
        dop: Boolean,
    ): Int

    @JvmStatic private external fun nativeExclusiveRefusal(): Int
    @JvmStatic private external fun nativeDetails(device: String): Array<String>
    @JvmStatic private external fun nativeProbe(device: String, rates: IntArray): IntArray?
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
