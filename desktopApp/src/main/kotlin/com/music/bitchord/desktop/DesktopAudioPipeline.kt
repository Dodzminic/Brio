package com.music.bitchord.desktop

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
) {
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
                routeKind = routeKind(deviceName),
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
internal fun routeKind(deviceName: String?): DesktopAudioFidelity.RouteKind {
    val name = deviceName?.lowercase() ?: return DesktopAudioFidelity.RouteKind.OTHER
    return when {
        listOf("bluetooth", "hands-free", "a2dp").any { it in name } -> DesktopAudioFidelity.RouteKind.BLUETOOTH
        "usb" in name -> DesktopAudioFidelity.RouteKind.USB
        listOf("hdmi", "display audio", "high definition audio device (nvidia", "nvidia high definition").any { it in name } ->
            DesktopAudioFidelity.RouteKind.HDMI
        else -> DesktopAudioFidelity.RouteKind.OTHER
    }
}
