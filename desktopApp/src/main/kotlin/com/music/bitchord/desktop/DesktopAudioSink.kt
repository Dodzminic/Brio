package com.music.bitchord.desktop

import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine

/** The speakers, and the negotiation to reach them. Open so a test can stand in for the device. */
internal open class DesktopAudioSink {

    private var line: SourceDataLine? = null

    @Volatile private var windowsOutput = false
    @Volatile var requestedExclusive = false
        protected set

    /** What the listener asks for now, which the open line may not be yet. */
    open val wantsExclusive: Boolean get() = DesktopAudioDevices.wantsExclusive

    /** The buffer length asked for now, and the one the line was opened with, in ms. */
    open val wantedBufferMs: Int get() = DesktopAudioDevices.bufferMs
    @Volatile private var openedBufferMs = 0

    /** Whether the output's own settings changed since the line was opened, so it has to be opened again. */
    val settingsChanged: Boolean get() = requestedExclusive != wantsExclusive || openedBufferMs != wantedBufferMs

    /** Why exclusive output was asked for and is not in use; null when it is, or was not asked for. */
    val exclusiveRefusal: ExclusiveRefusal?
        get() = if (windowsOutput && requestedExclusive) DesktopWindowsAudio.exclusiveRefusal() else null

    private var windowsBufferBytes = 0

    /** The native rebuild count last logged; see [DesktopWindowsAudio.rebuilds]. */
    private var rebuildsSeen = 0

    /** Underruns last logged, and when; see [DesktopWindowsAudio.underruns]. */
    private var underrunsSeen = 0
    private var underrunLoggedAt = 0L

    /** The selection for which [line] was opened, including the blank system-default choice. */
    private var openedForSelection: String? = null

    /** Reused conversion buffer; only the playback thread touches it. */
    private var staging = ByteArray(0)

    /** Kept short: enough to distinguish real samples from a pipeline producing silence. */
    private var diagnosticBlocks = 0

    /** The format the mixer accepted, valid once [open] has succeeded. */
    var format: DesktopPcmFormat = DesktopPcmFormat(44_100, 2, 2)
        protected set

    /** Playback gain, applied to the samples rather than to a mixer control. */
    @Volatile
    var gain: Float = 1f

    open val isOpen: Boolean get() = windowsOutput || line != null

    /** Which output path the samples take, for the pipeline readout. */
    fun outputApi(device: DesktopWindowsAudio.DeviceFormat?): String? = when {
        windowsOutput && device?.exclusive == true -> "WASAPI Exclusive"
        windowsOutput && requestedExclusive -> "Windows mixer (shared fallback)"
        windowsOutput -> "Windows mixer (shared)"
        line != null -> "Java Sound"
        else -> null
    }

    /** Whether the live line already belongs to the choice currently shown in the player. */
    open fun isUsingSelection(id: String): Boolean =
        isOpen && openedForSelection == id && !settingsChanged

    /** The last frame handed to the device: where a join or a stop has to start from. */
    private var lastFrame = FloatArray(0)

    /** A join waiting for the next block, and the one being applied; see [DesktopDeclick.join]. */
    private var joinPending = false
    private var joinOffset: FloatArray? = null
    private var joinDone = 0

    /** False between [pause] and [resume]: a stopped device cannot take a stop's tail. */
    private var running = true

    /**
     * The next block carries on from the last one written without a step: for a better copy of
     * the playing song joining on the same output.
     */
    fun smoothJoin() {
        joinPending = true
    }

    /** The next block starts from silence without a step: after a reopen or a flush mid-song. */
    fun fadeIn() {
        lastFrame.fill(0f)
        joinPending = true
    }

    /** Opens the best line the mixer will give for [requested]. */
    open fun open(requested: DesktopPcmFormat): Result<DesktopPcmFormat> = runCatching {
        running = true
        lastFrame.fill(0f)
        joinPending = false
        joinOffset = null
        val selectedDevice = DesktopAudioDevices.selected.value
        requestedExclusive = wantsExclusive
        if (requested.dop) check(DesktopPlatform.isWindows && requestedExclusive) { "DSD over PCM needs WASAPI Exclusive" }
        openedBufferMs = wantedBufferMs
        if (DesktopPlatform.isWindows) {
            // Windows refuses to open at all above a certain rate, so a file past it is stepped down
            // to one it takes. A DSD stream has only the one rate: it opens as it is or not at all.
            var taken = requested
            var native = DesktopWindowsAudio.open(selectedDevice, taken, requestedExclusive, openedBufferMs)
            while (native.isFailure && !requested.dop && taken.sampleRate > HIGHEST_COMMON_HZ && taken.sampleRate % 2 == 0) {
                DesktopTrackLog.log("the output did not open at ${taken.sampleRate} Hz; trying half: ${native.exceptionOrNull()?.message}")
                taken = taken.copy(sampleRate = taken.sampleRate / 2)
                native = DesktopWindowsAudio.open(selectedDevice, taken, requestedExclusive, openedBufferMs)
            }
            if (native.isSuccess) {
                val previous = line
                line = null
                windowsOutput = true
                windowsBufferBytes = native.getOrThrow()
                // Read live from the native side instead: it moves the stream itself when the
                // Windows default changes or a chosen device is unplugged.
                openedOn = null
                openedForSelection = selectedDevice
                format = taken
                diagnosticBlocks = 0
                closeLine(previous)
                DesktopTrackLog.log(
                    "audio output opened: ${deviceName ?: "Windows system default"} · " +
                        "${taken.sampleRate} Hz · ${taken.channels} ch · ${outputApi(deviceFormat)}" + (if (taken.dop) " · DoP" else "") +
                        (exclusiveRefusal?.let { " (${it.reason})" } ?: "") +
                        (if (openedBufferMs > 0) " · buffer $openedBufferMs ms asked" else ""),
                )
                return@runCatching taken
            }
            if (requested.dop) {
                windowsOutput = false
                windowsBufferBytes = 0
                error(DesktopWindowsAudio.exclusiveRefusal()?.reason ?: native.exceptionOrNull()?.message ?: "the device refused it")
            }
            DesktopTrackLog.log("WASAPI output unavailable; trying Java Sound: ${native.exceptionOrNull()?.message}")
        }

        if (windowsOutput) {
            DesktopWindowsAudio.close()
            windowsOutput = false
            windowsBufferBytes = 0
        }
        val ladder = buildList {
            // Java Sound says yes to rates no line of its own opens at, so it is not asked for them.
            if (requested.sampleRate <= HIGHEST_COMMON_HZ) {
                add(requested)
                if (requested.isFloat) add(requested.copy(bytesPerSample = 2, isFloat = false))
            }
            // A device that will not take the source's own rate is rare, but a 44.1k-only or
            // 48k-only card does exist and silence is not the right answer for it.
            for (rate in intArrayOf(48_000, 44_100)) {
                if (rate != requested.sampleRate) {
                    add(requested.copy(sampleRate = rate))
                    add(requested.copy(sampleRate = rate, bytesPerSample = 2, isFloat = false))
                }
            }
            if (requested.channels != 2) add(requested.copy(channels = 2, bytesPerSample = 2, isFloat = false))
        }

        // The chosen device, when there is one and it is still plugged in; otherwise whatever the
        // system calls the default.
        val mixer = DesktopAudioDevices.mixerFor(selectedDevice)
        val supports: (DesktopPcmFormat) -> Boolean = { candidate ->
            if (mixer == null) {
                AudioSystem.isLineSupported(infoFor(candidate))
            } else {
                runCatching { mixer.isLineSupported(infoFor(candidate)) }.getOrDefault(false)
            }
        }
        val accepted = ladder.firstOrNull(supports)
            ?: error("no audio line for any supported format")

        val opened = if (mixer == null) {
            AudioSystem.getLine(infoFor(accepted)) as SourceDataLine
        } else {
            mixer.getLine(infoFor(accepted)) as SourceDataLine
        }
        try {
            // Roughly a fifth of a second in the device's hands.
            val bytes = if (openedBufferMs > 0) accepted.byteRate / 1000 * openedBufferMs else accepted.byteRate / 5
            opened.open(accepted.toAudioFormat(), bytes / accepted.frameBytes * accepted.frameBytes)
            opened.start()
        } catch (failure: Throwable) {
            runCatching { opened.close() }
            throw failure
        }

        // Do not tear down the working route until its replacement is known to have opened. A
        // Bluetooth device can disappear between enumeration and this call; that must not turn a
        // failed switch into silent playback on every other device too.
        val previous = line
        line = opened
        openedOn = mixer?.mixerInfo?.name
        openedForSelection = selectedDevice
        format = accepted
        diagnosticBlocks = 0
        closeLine(previous)
        DesktopTrackLog.log(
            "audio output opened: ${deviceName ?: "system default"} · " +
                "${accepted.sampleRate} Hz · ${accepted.channels} ch · " +
                (if (accepted.isFloat) "32-bit float" else "${accepted.bytesPerSample * 8}-bit PCM"),
        )
        accepted
    }

    /**
     * What the samples are actually being written to.
     *
     * The mixer's own name, not `lineInfo`, which describes the line's capabilities — "interface
     * SourceDataLine supporting 36 audio formats" is not a device.
     */
    val deviceName: String?
        get() = runCatching {
            if (windowsOutput) {
                DesktopWindowsAudio.deviceName()
            } else {
                line?.let { openedOn ?: AudioSystem.getMixer(null).mixerInfo?.name?.takeIf(String::isNotBlank) }
            }
        }.getOrNull()

    /** How Windows reaches the device; see [DesktopWindowsAudio.deviceBus]. */
    val deviceBus: String?
        get() = if (windowsOutput) DesktopWindowsAudio.deviceBus() else null

    /** The device's own format, past the Windows mixer; see [DesktopWindowsAudio.deviceFormat]. */
    val deviceFormat: DesktopWindowsAudio.DeviceFormat?
        get() = if (windowsOutput) runCatching { DesktopWindowsAudio.deviceFormat() }.getOrNull() else null

    /** The mixer this line was actually opened on, when it was not the system default. */
    private var openedOn: String? = null

    /** How much audio the device is holding, in bytes; 0 before the line is open. */
    val bufferBytes: Int
        get() = if (windowsOutput) windowsBufferBytes else runCatching { line?.bufferSize ?: 0 }.getOrDefault(0)

    /** Writes [count] interleaved samples, blocking until the device takes them. */
    fun write(samples: FloatArray, count: Int): Int {
        if (format.dop) return writeRaw(samples, count)
        val channels = format.channels
        if (lastFrame.size != channels) lastFrame = FloatArray(channels)
        if (joinPending && count >= channels) {
            joinPending = false
            joinOffset = FloatArray(channels) { lastFrame[it] - samples[it] }
            joinDone = 0
        }
        joinOffset?.let { offset ->
            val frames = DesktopDeclick.frames(DesktopDeclick.JOIN_MS, format.sampleRate)
            joinDone += DesktopDeclick.join(samples, count, channels, offset, frames, joinDone)
            if (joinDone >= frames) joinOffset = null
        }
        if (count >= channels) System.arraycopy(samples, count - channels, lastFrame, 0, channels)
        return writeRaw(samples, count)
    }

    protected open fun writeRaw(samples: FloatArray, count: Int): Int {
        if (windowsOutput) {
            val written = DesktopWindowsAudio.write(samples, count, gain)
            val rebuilt = DesktopWindowsAudio.rebuilds()
            if (rebuilt != rebuildsSeen) {
                rebuildsSeen = rebuilt
                DesktopTrackLog.log("audio output rebuilt after the device or its format changed ($rebuilt so far)")
            }
            val dry = DesktopWindowsAudio.underruns()
            // At most once a second, so a long stall is one line with its count, not hundreds.
            val now = System.nanoTime()
            if (dry != underrunsSeen && now - underrunLoggedAt >= 1_000_000_000L) {
                DesktopTrackLog.log("audio output ran dry ${dry - underrunsSeen}x — heard as a stutter ($dry so far)")
                underrunsSeen = dry
                underrunLoggedAt = now
            }
            diagnose(samples, count, written)
            return written
        }
        val target = line ?: return 0
        if (count <= 0) return 0
        val bytes = convert(samples, count)
        val written = target.write(bytes, 0, count * format.bytesPerSample)
        diagnose(samples, count, written)
        return written
    }

    private fun diagnose(samples: FloatArray, count: Int, written: Int) {
        if (diagnosticBlocks < DIAGNOSTIC_BLOCK_LIMIT) {
            diagnosticBlocks++
            val peak = (0 until minOf(count, samples.size)).maxOfOrNull { kotlin.math.abs(samples[it]) } ?: 0f
            if (peak > AUDIBLE_SIGNAL_FLOOR || diagnosticBlocks == DIAGNOSTIC_BLOCK_LIMIT) {
                DesktopTrackLog.log(
                    "audio output signal: peak=${"%.4f".format(java.util.Locale.ROOT, peak)} " +
                        "gain=${"%.2f".format(java.util.Locale.ROOT, gain)} wrote=$written bytes",
                )
                diagnosticBlocks = DIAGNOSTIC_BLOCK_LIMIT
            }
        }
    }

    /** Floats to whatever the device accepted, scaled by [gain]. */
    private fun convert(samples: FloatArray, count: Int): ByteArray {
        val current = format
        val volume = gain
        val bytes = count * current.bytesPerSample
        if (staging.size < bytes) staging = ByteArray(bytes)
        val out = staging

        when {
            current.isFloat -> for (index in 0 until count) {
                writeIntLe(out, index * 4, (samples[index] * volume).toRawBits())
            }
            current.bytesPerSample == 4 -> for (index in 0 until count) {
                val scaled = (samples[index] * volume).coerceIn(-1f, 1f)
                writeIntLe(out, index * 4, (scaled * Int.MAX_VALUE).toInt())
            }
            else -> for (index in 0 until count) {
                val scaled = (samples[index] * volume).coerceIn(-1f, 1f)
                val value = (scaled * 32_767f).toInt()
                val at = index * 2
                out[at] = value.toByte()
                out[at + 1] = (value shr 8).toByte()
            }
        }
        return out
    }

    private fun writeIntLe(buffer: ByteArray, at: Int, value: Int) {
        buffer[at] = value.toByte()
        buffer[at + 1] = (value shr 8).toByte()
        buffer[at + 2] = (value shr 16).toByte()
        buffer[at + 3] = (value shr 24).toByte()
    }

    /** How long the output has had nowhere to play, in ms; 0 while it is working. */
    open val lostMillis: Long get() = if (windowsOutput) DesktopWindowsAudio.lostMillis() else 0L

    /** Frames the device has actually rendered — the honest playback position. */
    open fun framesPlayed(): Long =
        if (windowsOutput) DesktopWindowsAudio.framesPlayed() else line?.longFramePosition ?: 0L

    fun pause() {
        running = false
        if (windowsOutput) DesktopWindowsAudio.pause() else line?.stop()
    }

    fun resume() {
        running = true
        if (windowsOutput) DesktopWindowsAudio.resume() else line?.start()
    }

    /** Throws away what is queued, so a seek is heard at once. */
    fun flush() {
        if (windowsOutput) DesktopWindowsAudio.flush() else line?.flush()
        // What plays next starts from silence, and on the shared mixer without a step as well.
        // Exclusive output is left bit-exact.
        if (requestedExclusive) {
            lastFrame.fill(0f)
            joinPending = false
            joinOffset = null
        } else {
            fadeIn()
        }
    }

    /**
     * Waits for the queue to finish, so the end of a track is not clipped. First it writes a few
     * ms falling from the last sample to zero, then silence the length of the device's buffer: a
     * device run dry while still started replays its buffer (the scratched-CD sound on WASAPI
     * Exclusive) or steps to zero (a pop on the shared mixer). With silence behind the music
     * neither is heard. The tail follows the music and alters none of it.
     */
    fun drain() {
        if (running && isOpen && lastFrame.size == format.channels && format.sampleRate > 0) {
            val frameBytes = (format.bytesPerSample * format.channels).coerceAtLeast(1)
            val pad = (bufferBytes / frameBytes).coerceIn(
                DesktopDeclick.frames(DesktopDeclick.MIN_PAD_MS, format.sampleRate),
                DesktopDeclick.frames(DesktopDeclick.MAX_PAD_MS, format.sampleRate),
            )
            val ramp = DesktopDeclick.frames(DesktopDeclick.JOIN_MS, format.sampleRate)
            // DSD has no ramp to zero: the native side turns plain zeros into DSD silence.
            val tail = if (format.dop) FloatArray(pad * format.channels) else DesktopDeclick.tail(lastFrame, format.channels, ramp, pad)
            writeRaw(tail, tail.size)
            lastFrame.fill(0f)
        }
        joinPending = false
        joinOffset = null
        if (windowsOutput) DesktopWindowsAudio.drain() else runCatching { line?.drain() }
    }

    open fun close() {
        if (windowsOutput) {
            DesktopWindowsAudio.close()
            windowsOutput = false
            windowsBufferBytes = 0
            openedOn = null
            openedForSelection = null
            diagnosticBlocks = 0
            return
        }
        val target = line ?: return
        line = null
        openedOn = null
        openedForSelection = null
        diagnosticBlocks = 0
        closeLine(target)
    }

    private fun closeLine(target: SourceDataLine?) {
        if (target == null) return
        runCatching {
            target.stop()
            target.flush()
            target.close()
        }
    }

    private fun infoFor(candidate: DesktopPcmFormat) =
        DataLine.Info(SourceDataLine::class.java, candidate.toAudioFormat())

    private companion object {
        const val DIAGNOSTIC_BLOCK_LIMIT = 50
        const val AUDIBLE_SIGNAL_FLOOR = 0.001f
        /** Every output Brio has met opens up to here; past it a refusal may be about the rate. */
        const val HIGHEST_COMMON_HZ = 192_000
    }
}

/** The same format in JavaSound's vocabulary. */
internal fun DesktopPcmFormat.toAudioFormat(): AudioFormat = AudioFormat(
    if (isFloat) AudioFormat.Encoding.PCM_FLOAT else AudioFormat.Encoding.PCM_SIGNED,
    sampleRate.toFloat(),
    bytesPerSample * 8,
    channels,
    frameBytes,
    sampleRate.toFloat(),
    false,
)
