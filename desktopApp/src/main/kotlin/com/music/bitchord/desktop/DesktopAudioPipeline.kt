package com.music.bitchord.desktop

import kotlin.math.roundToInt

/** What the readout says about the whole path. None of them claims more than Brio can see. */
internal enum class PathState(val label: String, val detail: String) {
    UNMODIFIED("Unmodified within BRIO's verified path", "The samples reach the driver exactly as the decoder made them, at the file's own rate."),
    PROCESSING("Digital processing active", "Something you turned on in Brio is changing the samples."),
    CONVERSION("Format conversion active", "The format is changed on the way. No effect is shaping the sound."),
    UNVERIFIED("Output verification unavailable", "Brio cannot confirm what happens to the sound after it."),
}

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
    val speedChanged: Boolean = false,
    val mixing: Boolean = false,
    val balanceChanged: Boolean = false,
    val measuredPcm: DesktopStreamFormat? = null,
    /** What the equalizer takes off (or adds) before its own curve. */
    val equalizerPreampDb: Float? = null,
    /** How many parametric filters are running; 0 when the equalizer is off or on another tab. */
    val parametricFilters: Int = 0,
    val crossfeed: String? = null,
    val impulseResponse: String? = null,
    val pureMode: Boolean = false,
    /** Why exclusive output was asked for and not given. */
    val exclusiveRefusal: ExclusiveRefusal? = null,
) {
    private class Change(val processing: Boolean, val text: String)

    /** Everything that alters samples on the way, in the order a listener would look for it. */
    private fun changes(): List<Change> = buildList {
        fun processing(text: String) = add(Change(true, text))
        fun converting(text: String) = add(Change(false, text))
        if (appVolume != 1f) processing("Brio's volume is at ${(appVolume * 100).roundToInt()}%")
        if (resampling) converting("Brio resamples ${khz(decodedSampleRateHz)} → ${khz(outputSampleRateHz)}")
        if (windowsResampling) converting("Windows resamples ${khz(outputSampleRateHz)} → ${khz(device?.sampleRateHz)}")
        device?.takeIf { !it.exclusive && !it.isFloat }?.let { converting("Windows converts it to ${it.bits}-bit for the device") }
        if (speedChanged) processing("Playback speed or tempo is changing")
        if (mixing) processing("Two tracks are being mixed")
        if (balanceChanged) processing("Channel balance is adjusted")
        if (skipSilence) processing("Skip silence is on")
        if (equalizerEnabled) processing(if (parametricFilters > 0) "Parametric equalizer is on" else "Equalizer is on")
        crossfeed?.let { processing("Crossfeed is on ($it)") }
        impulseResponse?.let { processing("An impulse response is applied") }
        if (spatialAudio) processing("Spatial audio is on")
        levelingDb?.takeIf { it != 0f }?.let { processing("Volume leveling %+.1f dB".format(it)) }
        if (routeKind(deviceName, deviceBus) == DesktopAudioFidelity.RouteKind.BLUETOOTH) converting("Bluetooth re-encodes it")
    }

    /** Stages of Brio's own that change the sound. */
    fun processing(): List<String> = changes().filter { it.processing }.map { it.text }

    /** Changes of format that nobody asked for as an effect. */
    fun converting(): List<String> = buildList {
        if (isDsd) add("DSD is converted to PCM (${khz(decodedSampleRateHz)})")
        val channels = sourceFormat?.channels
        if (channels != null && channels > 2 && decodedChannels == 2) add("$channels channels are mixed down to stereo")
        if (channels == 1 && decodedChannels == 2) add("Mono is played on both sides")
        val bits = sourceFormat?.bitDepth
        if (!isDsd && bits != null && bits > 16 && outputIsFloat == false && outputBytesPerSample == 2) add("$bits-bit audio is sent as 16-bit")
        addAll(changes().filterNot { it.processing }.map { it.text })
    }

    val isDsd: Boolean get() = DesktopDsd.isDsd(sourceFormat?.codec)

    /** What can honestly be said about the way from the file to the driver; null with nothing playing. */
    fun state(): PathState? = when {
        outputApi == null -> null
        processing().isNotEmpty() -> PathState.PROCESSING
        // Mono on both sides is the same samples twice, not a conversion worth the name.
        converting().any { !it.startsWith("Mono") } -> PathState.CONVERSION
        device?.exclusive == true && bitPerfectBlockers().isEmpty() -> PathState.UNMODIFIED
        else -> PathState.UNVERIFIED
    }

    /** Why the state is what it is, where its own words do not already say. */
    fun stateDetail(): String? = when (state()) {
        null -> null
        PathState.UNVERIFIED -> when {
            device?.exclusive != true -> "Windows mixes the sound with other apps after Brio, and does not report what it does to it."
            lossySource -> "The source is lossy, so there are no original samples to check the output against."
            else -> bitPerfectBlockers().firstOrNull() ?: PathState.UNVERIFIED.detail
        }
        else -> state()?.detail
    }

    /** How much sound the device holds, in ms. */
    val bufferMillis: Int?
        get() {
            val rate = device?.takeIf { it.exclusive }?.sampleRateHz ?: outputSampleRateHz ?: return null
            val frame = (outputBytesPerSample ?: return null) * (outputChannels ?: return null)
            return if (bufferBytes <= 0 || rate <= 0 || frame <= 0) null else (bufferBytes * 1000L / frame / rate).toInt()
        }
    /** The negotiated mode and measured decoder format are evidence. A requested mode is not. */
    fun bitPerfectBlockers(): List<String> = buildList {
        if (outputApi == null) return@buildList
        if (device?.exclusive != true) {
            add("Windows mixes the audio (shared mode)")
        } else {
            val pcm = measuredPcm
            if (pcm?.isLossless != true || pcm.codec.orEmpty().startsWith("dsd", true)) {
                add("A lossless PCM source could not be verified")
            }
            if (pcm?.sampleRateHz == null || pcm.sampleRateHz != decodedSampleRateHz ||
                outputSampleRateHz != device.sampleRateHz || device.sampleRateHz <= 0
            ) add("The source and output rates could not be matched")
            if (pcm?.channels != 2 || decodedChannels != 2 || outputChannels != 2) {
                add("The original stereo channels could not be verified")
            }
            // The float processing path can preserve signed PCM up to 24 bits exactly.
            if (pcm?.bitDepth == null || pcm.bitDepth !in 1..24 || pcm.bitDepth > device.bits ||
                outputIsFloat != device.isFloat || outputBytesPerSample != device.containerBytes
            ) add("The original sample precision could not be verified")
        }
        changes().forEach { add(it.text) }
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
        val verified = outputApi != null && device?.exclusive == true && bitPerfectBlockers().isEmpty()
        return DesktopAudioFidelity.assess(
            DesktopAudioFidelity.Inputs(
                routeKind = routeKind(deviceName, deviceBus),
                // Only credit a verified transport. Score affected stages individually below.
                verifiedTransportActive = verified,
                verifiedTransportExact = verified,
                transportDescription = outputApi,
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

    val pcmLabel: String?
        get() = when {
            outputIsFloat == true -> "32-bit float"
            device?.exclusive == true -> "${device.bits}-bit PCM"
            outputBytesPerSample != null -> "${outputBytesPerSample * 8}-bit PCM"
            else -> null
        }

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
