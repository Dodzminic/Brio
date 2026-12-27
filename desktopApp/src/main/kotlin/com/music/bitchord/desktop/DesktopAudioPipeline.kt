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
    /** Those filters are the bass, mid and treble knobs. */
    val toneControl: Boolean = false,
    val crossfeed: String? = null,
    val impulseResponse: String? = null,
    val pureMode: Boolean = false,
    /** Why exclusive output was asked for and not given. */
    val exclusiveRefusal: ExclusiveRefusal? = null,
    /** A DSD file's own bits are going out inside PCM frames, for a DAC set up to read them. */
    val dop: Boolean = false,
    /** Why a DSD file is not sent the way that was asked for. */
    val dsdNote: String? = null,
) {
    /** One thing that alters the sound, and what it takes off [score]. */
    data class Change(val processing: Boolean, val text: String, val points: Int)

    /** Everything that alters samples on the way, in the order a listener would look for it. */
    private fun changes(): List<Change> = buildList {
        fun processing(text: String, points: Int) = add(Change(true, text, points))
        fun converting(text: String, points: Int) = add(Change(false, text, points))
        // Silence is the one level at which nothing of the song arrives.
        if (appVolume != 1f) processing("Brio's volume is at ${(appVolume * 100).roundToInt()}%", if (appVolume <= 0f) 100 else LEVEL_POINTS)
        if (resampling) converting("Brio resamples ${khz(decodedSampleRateHz)} → ${khz(outputSampleRateHz)}", EFFECT_POINTS)
        if (windowsResampling) converting("Windows resamples ${khz(outputSampleRateHz)} → ${khz(device?.sampleRateHz)}", EFFECT_POINTS)
        device?.takeIf { !it.exclusive && !it.isFloat }?.let {
            // As wide as the song's own samples, or already counted as narrowed by Brio: nothing more is lost.
            val source = sourceFormat?.bitDepth?.takeIf { bits -> bits > 0 && !isDsd }
            val fits = narrowedByBrio || (source != null && it.bits >= source)
            converting("Windows converts it to ${it.bits}-bit for the device", if (fits) 0 else NARROW_POINTS)
        }
        if (speedChanged) processing("Playback speed or tempo is changing", EFFECT_POINTS)
        if (mixing) processing("Two tracks are being mixed", EFFECT_POINTS)
        if (balanceChanged) processing("Channel balance is adjusted", LEVEL_POINTS)
        if (skipSilence) processing("Skip silence is on", LEVEL_POINTS)
        if (equalizerEnabled) processing(if (toneControl) "Tone control is on" else if (parametricFilters > 0) "Parametric equalizer is on" else "Equalizer is on", EFFECT_POINTS)
        crossfeed?.let { processing("Crossfeed is on ($it)", EFFECT_POINTS) }
        impulseResponse?.let { processing("An impulse response is applied", EFFECT_POINTS) }
        if (spatialAudio) processing("Spatial audio is on", EFFECT_POINTS)
        levelingDb?.takeIf { it != 0f }?.let { processing("Volume leveling %+.1f dB".format(it), LEVEL_POINTS) }
        if (routeKind(deviceName, deviceBus) == DesktopAudioFidelity.RouteKind.BLUETOOTH) converting("Bluetooth re-encodes it", NARROW_POINTS)
    }

    /** Stages of Brio's own that change the sound. */
    fun processing(): List<String> = changes().filter { it.processing }.map { it.text }

    /** Changes of format that nobody asked for as an effect. */
    fun converting(): List<String> = conversions().map { it.text }

    private fun conversions(): List<Change> = buildList {
        fun converting(text: String, points: Int) = add(Change(false, text, points))
        if (isDsd && !dop) converting("DSD is converted to PCM (${khz(decodedSampleRateHz)})", DSD_POINTS)
        val channels = sourceFormat?.channels
        if (channels != null && channels > 2 && decodedChannels == 2) converting("$channels channels are mixed down to stereo", EFFECT_POINTS)
        if (channels == 1 && decodedChannels == 2) converting("Mono is played on both sides", 0)
        if (narrowedByBrio) converting("${sourceFormat?.bitDepth}-bit audio is sent as 16-bit", NARROW_POINTS)
        addAll(changes().filterNot { it.processing })
    }

    private val narrowedByBrio: Boolean
        get() = !isDsd && (sourceFormat?.bitDepth ?: 0) > 16 && outputIsFloat == false && outputBytesPerSample == 2

    /** Everything [score] is made of, the heaviest first; what cannot be checked costs its own point. */
    fun reasons(): List<Change> {
        if (outputApi == null) return emptyList()
        val unproven = when {
            device?.exclusive != true -> Change(false, "Windows mixes the sound after Brio, not verified", 1)
            state() == PathState.UNVERIFIED -> Change(false, "Not verified", 1)
            else -> null
        }
        return (changes().filter { it.processing } + conversions() + listOfNotNull(unproven)).sortedByDescending { it.points }
    }

    /**
     * How untouched the sound is between the file and the driver, 0 to 100; null with nothing playing.
     * The points are Brio's own scale. 100 is kept for what is proven: [PathState.UNMODIFIED] and nothing else.
     */
    fun score(): Int? = when (state()) {
        null -> null
        PathState.UNMODIFIED -> 100
        else -> (100 - reasons().sumOf { it.points }).coerceIn(0, 99)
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

    /** "Yes", or no with the reason, or that it cannot be told; null with nothing playing. */
    val bitPerfect: String?
        get() = when (state()) {
            null -> null
            PathState.UNMODIFIED -> "Yes"
            PathState.UNVERIFIED -> if (lossySource) "No, the source is lossy" else "Not verified"
            else -> "No, " + if (isDsd && !dop) "DSD is converted to PCM" else (processing() + converting()).first().replaceFirstChar { c -> if (c == 'B') c else c.lowercaseChar() }
        }

    /** What leaves Brio, in one line: the badge names the source, and this is what became of it. */
    val outputLine: String?
        get() = if (outputApi == null) null else listOfNotNull(
            if (dop) "DSD over PCM (DoP)" else "PCM",
            if (dop) null else pcmLabel?.removeSuffix(" PCM"),
            (device?.sampleRateHz ?: outputSampleRateHz)?.let(DesktopStreamFormat::rateText),
            outputApi.substringBefore(" ("),
        ).joinToString(" · ")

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
        } else if (dop) {
            // The bits leave as they were. What the DAC makes of them cannot be seen from here.
            add("The DSD leaves unchanged, but Brio cannot see whether your DAC reads it as DSD")
        } else {
            val pcm = measuredPcm
            if (pcm?.isLossless != true || DesktopDsd.isDsd(pcm.codec)) {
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
                dsd = isDsd && !dop,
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
            dop -> "DSD in 24-bit frames"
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

private const val EFFECT_POINTS = 8
private const val LEVEL_POINTS = 4
private const val NARROW_POINTS = 12
private const val DSD_POINTS = 6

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
