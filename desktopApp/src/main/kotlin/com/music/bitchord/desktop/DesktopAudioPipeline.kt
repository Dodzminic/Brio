package com.music.bitchord.desktop

import kotlin.math.roundToInt

/**
 * The playback signal chain as it stands right now — what the engine can say about each stage
 * between the stream arriving and the samples reaching the device.
 *
 * Every field is nullable because the chain is only partly built until something is playing.
 */
internal data class DesktopAudioPipeline(
    /** What the engine is actually playing, which the screen's own copy can lag behind. */
    val sourceFormat: DesktopStreamFormat? = null,
    val decoderName: String? = null,
    val decodedSampleRateHz: Int? = null,
    val decodedChannels: Int? = null,
    val outputSampleRateHz: Int? = null,
    val outputChannels: Int? = null,
    val outputIsFloat: Boolean? = null,
    val outputBytesPerSample: Int? = null,
    val deviceName: String? = null,
    /** How Windows reaches the device ("USB", "HDAUDIO", "BTHENUM"…); beats guessing from its name. */
    val deviceBus: String? = null,
    val outputApi: String? = null,
    /**
     * What reaches the DAC after the Windows mixer, which converts every app's audio to the format
     * set in Sound settings. Null where Windows did not say, or on the Java Sound fallback.
     */
    val device: DesktopWindowsAudio.DeviceFormat? = null,
    val bufferBytes: Int = 0,
    val equalizerEnabled: Boolean = false,
    val skipSilence: Boolean = false,
    val spatialAudio: Boolean = false,
    /** ReplayGain or volume normalization, in dB; null when neither touches this track. */
    val levelingDb: Float? = null,
    /** Brio's own volume, applied to the samples before Windows gets them; 1 is untouched. */
    val appVolume: Float = 1f,
) {
    /**
     * Everything known to change the decoded samples on their way to the device, in plain words.
     * Bit-perfect needs this to be empty, and on Windows it never is: Brio plays through the
     * shared-mode mixer, which handles every app's audio. The score below weighs these; this
     * only answers yes or no.
     */
    fun bitPerfectBlockers(): List<String> = buildList {
        if (outputApi == null) return@buildList
        add("Windows mixes the audio (shared mode)")
        if (appVolume < 0.999f) add("Brio's volume is at ${(appVolume * 100).roundToInt()}%")
        if (resampling) add("Brio resamples ${khz(decodedSampleRateHz)} → ${khz(outputSampleRateHz)}")
        if (windowsResampling) add("Windows resamples ${khz(outputSampleRateHz)} → ${khz(device?.sampleRateHz)}")
        device?.takeIf { !it.isFloat }?.let { add("Windows converts it to ${it.bits}-bit for the device") }
        if (equalizerEnabled) add("Equalizer is on")
        if (spatialAudio) add("Spatial audio is on")
        levelingDb?.takeIf { it != 0f }?.let { add("Volume leveling %+.1f dB".format(it)) }
        if (routeKind(deviceName, deviceBus) == DesktopAudioFidelity.RouteKind.BLUETOOTH) add("Bluetooth re-encodes it")
    }

    /** A lossy source is never the studio master, however exactly it is played. */
    val lossySource: Boolean
        get() = sourceFormat?.let { it.codec != null && !it.isLossless } == true

    private fun khz(hz: Int?) = hz?.let { "${it / 1000.0} kHz" } ?: "?"

    /** The phone's Fidelity Score, from what this chain is actually doing. */
    fun fidelity(): DesktopAudioFidelity.Assessment {
        val source = sourceFormat
        val outputOpen = outputBytesPerSample != null
        val appBits = outputBytesPerSample?.let { if (outputIsFloat == true) 32 else it * 8 }
        val sourceBits = source?.bitDepth?.takeIf { it > 0 }
        // Scored on what reaches the DAC: the device's format when Windows says what it is.
        val outputBits = device?.let { if (it.isFloat) 32 else it.bits } ?: appBits
        fun carries(float: Boolean?, bits: Int?) =
            float == true || (sourceBits != null && bits != null && bits >= sourceBits)
        val appExact = carries(outputIsFloat, appBits)
        val deviceExact = device?.let { carries(it.isFloat, it.bits) } ?: true
        return DesktopAudioFidelity.assess(
            DesktopAudioFidelity.Inputs(
                routeKind = routeKind(deviceName, deviceBus),
                // The decoder hands over float samples: only float output, or integer output at
                // least as wide as a lossless source, carries them through untouched.
                outputExact = appExact && deviceExact,
                outputExactKnown = outputOpen,
                equalizerActive = equalizerEnabled,
                spatialActive = spatialAudio,
                loudnessActive = levelingDb != null && levelingDb != 0f,
                dsd = source?.codec?.contains("dsd", ignoreCase = true) == true,
                sourceBits = sourceBits,
                outputBits = outputBits,
                sourceRateHz = decodedSampleRateHz,
                outputRateHz = device?.sampleRateHz ?: outputSampleRateHz,
            ),
        )
    }


    /** The decoder under its usual name, the same one the quality badge shows. */
    val decoderLabel: String?
        get() = decoderName?.let { DesktopStreamFormat(codec = it).codecLabel }

    /** Whether the Windows mixer converts this app's rate to the device's own; see [device]. */
    val windowsResampling: Boolean
        get() = device != null && outputSampleRateHz != null && device.sampleRateHz != outputSampleRateHz

    /** Whether this app converts the decoder's rate before handing it to Windows. */
    val resampling: Boolean
        get() = decodedSampleRateHz != null && outputSampleRateHz != null &&
            decodedSampleRateHz != outputSampleRateHz
}

/**
 * Windows tells us only the device's name, so this reads the giveaways in it. Anything unclear,
 * the default "Primary Sound Driver" included, is OTHER rather than a guess.
 */
internal fun routeKind(deviceName: String?, bus: String? = null): DesktopAudioFidelity.RouteKind {
    // What Windows says first: a USB DAC is often named only "Speakers (FiiO K3)", and Bluetooth
    // headphones only "Headphones". HDAUDIO covers both the built-in jack and HDMI, so the name
    // still tells those apart.
    when {
        bus.equals("USB", ignoreCase = true) -> return DesktopAudioFidelity.RouteKind.USB
        bus?.startsWith("BTH", ignoreCase = true) == true -> return DesktopAudioFidelity.RouteKind.BLUETOOTH
    }
    val name = deviceName?.lowercase() ?: return DesktopAudioFidelity.RouteKind.OTHER
    return when {
        listOf("bluetooth", "hands-free", "a2dp").any { it in name } -> DesktopAudioFidelity.RouteKind.BLUETOOTH
        "usb" in name -> DesktopAudioFidelity.RouteKind.USB
        listOf("hdmi", "display audio", "high definition audio device (nvidia", "nvidia high definition").any { it in name } ->
            DesktopAudioFidelity.RouteKind.HDMI
        else -> DesktopAudioFidelity.RouteKind.OTHER
    }
}
