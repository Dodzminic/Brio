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
        val outputBits = outputBytesPerSample?.let { if (outputIsFloat == true) 32 else it * 8 }
        val sourceBits = source?.bitDepth?.takeIf { it > 0 }
        return DesktopAudioFidelity.assess(
            DesktopAudioFidelity.Inputs(
                routeKind = routeKind(deviceName),
                // The decoder hands over float samples: only float output, or integer output at
                // least as wide as a lossless source, carries them through untouched.
                outputExact = outputIsFloat == true ||
                    (sourceBits != null && outputBits != null && outputBits >= sourceBits),
                outputExactKnown = outputOpen,
                equalizerActive = equalizerEnabled,
                spatialActive = spatialAudio,
                loudnessActive = levelingDb != null && levelingDb != 0f,
                dsd = source?.codec?.contains("dsd", ignoreCase = true) == true,
                sourceBits = sourceBits,
                outputBits = outputBits,
                sourceRateHz = decodedSampleRateHz,
                outputRateHz = outputSampleRateHz,
            ),
        )
    }


    /** The decoder under its usual name, the same one the quality badge shows. */
    val decoderLabel: String?
        get() = decoderName?.let { DesktopStreamFormat(codec = it).codecLabel }

    /** Whether the decoder's rate had to be converted to reach the device. */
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
