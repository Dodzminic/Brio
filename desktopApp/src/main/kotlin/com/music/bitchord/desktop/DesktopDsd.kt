package com.music.bitchord.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.roundToInt

/**
 * How a DSD file is sent out: turned into PCM at a rate the output really takes, or, for a DAC the
 * listener set up for it, left as DSD inside PCM frames (DoP). Which of the two is always said.
 *
 * Windows cannot tell whether a DAC understands DoP, and one that does not plays it as noise. So it
 * is off until the listener says their DAC does, and it is never guessed from the formats it takes.
 */
internal object DesktopDsd {
    /** The rate DSD is turned into PCM at. */
    enum class PcmRate(val label: String, val ceilingHz: Int, val detail: String) {
        AUTOMATIC("Automatic (Recommended)", 192_000, "Brio picks a rate your output takes, up to 176.4 kHz. That holds all the music in a DSD file."),
        FULL("Full rate", Int.MAX_VALUE, "An eighth of the DSD rate: 352.8 kHz for DSD64, 705.6 kHz for DSD128. Few devices go that high, and it uses more memory."),
        HZ_176("176.4 kHz", 192_000, "For DACs that go up to 192 kHz."),
        HZ_88("88.2 kHz", 96_000, "For DACs that stop at 96 kHz. Leaves out most of DSD's ultrasonic noise."),
    }

    private const val KEY = "dsd_pcm_rate"
    val pcmRate = MutableStateFlow(
        DesktopPersistence().string(KEY).let { name -> PcmRate.entries.firstOrNull { it.name == name } } ?: PcmRate.AUTOMATIC,
    )

    fun setPcmRate(rate: PcmRate) {
        DesktopPersistence().saveString(KEY, rate.name)
        pcmRate.value = rate
    }

    fun isDsd(codec: String?): Boolean = codec.orEmpty().lowercase().let { it.startsWith("dsd_") || it == "dst" }

    /** Halves [rate] until it fits, so the conversion is always by a whole number. */
    fun pcmRateFor(rate: Int, ceiling: PcmRate): Int {
        var hz = rate
        while (hz > ceiling.ceilingHz && hz % 2 == 0) hz /= 2
        return hz
    }

    /** How many times the CD rate [hz] one-bit samples a second is; null unless that is a DSD rate. */
    fun multiple(hz: Int?): Int? {
        if (hz == null || hz <= 0) return null
        for (base in intArrayOf(44_100, 48_000)) {
            val times = (hz.toDouble() / base).roundToInt()
            if (times in setOf(64, 128, 256, 512, 1024) && times.toLong() * base == hz.toLong()) return times
        }
        return null
    }

    /** "DSD64", "DSD128"… Null unless [hz] really is a DSD rate, so nothing is named by guesswork. */
    fun name(hz: Int?): String? = multiple(hz)?.let { "DSD$it" }

    /** The output a DSD file is about to play on, as far as it decides how the file is sent. */
    data class Output(
        val device: String,
        val exclusive: Boolean,
        /** What the driver takes in exclusive stereo, by rate; null when it could not be asked. */
        val formats: Map<Int, List<String>>? = null,
        val mixRateHz: Int? = null,
        /** The highest DSD this device was set up to take over DoP, as in "DSD128"; 0 is off. */
        val dopUpTo: Int = 0,
        /** Brio's own volume and speed, which DoP cannot carry. */
        val volume: Float = 1f,
        val speed: Float = 1f,
        /** Set when DoP was just tried on this device and failed: why. */
        val dopFailed: String? = null,
    )

    /** What was decided for one file. [note] says why it is not what was asked for. */
    data class Plan(val sampleRate: Int, val dop: Boolean, val note: String?, val output: Output)

    /** Decides for a file of [dsdHz] one-bit samples a second. */
    fun plan(dsdHz: Int, codec: String?, channels: Int?, rate: PcmRate, output: Output): Plan {
        val refused = if (output.dopUpTo > 0) dopRefusal(dsdHz, codec, channels, output) else null
        if (output.dopUpTo > 0 && refused == null) return Plan(dsdHz / DOP_BITS, true, null, output)
        val (hz, why) = pcmPlan(dsdHz, rate, output)
        return Plan(hz, false, listOfNotNull(refused?.let { "DoP not used: $it" }, why).joinToString(". ").ifEmpty { null }, output)
    }

    private fun dopRefusal(dsdHz: Int, codec: String?, channels: Int?, output: Output): String? {
        val times = multiple(dsdHz)
        val wire = dsdHz / DOP_BITS
        return when {
            output.dopFailed != null -> output.dopFailed
            codec.equals("dst", true) -> "this file's DSD is compressed (DST)"
            channels != 2 -> "it is for stereo only"
            times == null || times > output.dopUpTo -> "${name(dsdHz) ?: "this rate"} is above the DSD${output.dopUpTo} you set for this device"
            !output.exclusive -> "it needs WASAPI Exclusive"
            output.volume != 1f -> "Brio's volume is not at 100%"
            output.speed != 1f -> "the playback speed is changed"
            output.formats == null -> "the device could not be checked"
            output.formats[wire].orEmpty().none { it == "24-bit" || it == "32-bit" } ->
                "the device does not take 24-bit at ${khz(wire)}, which ${name(dsdHz)} needs"
            else -> null
        }
    }

    /** The PCM rate, and why it is lower than the one asked for. */
    private fun pcmPlan(dsdHz: Int, rate: PcmRate, output: Output): Pair<Int, String?> {
        // Whole divisions of the file's own rate, highest first: 352.8, 176.4, 88.2, 44.1 kHz.
        val own = generateSequence(dsdHz / 8) { (it / 2).takeIf { half -> it % 2 == 0 && half >= 44_100 } }.toList()
        val within = own.filter { it <= rate.ceilingHz }.ifEmpty { listOf(own.last()) }
        val wanted = within.first()
        if (output.exclusive && !output.formats.isNullOrEmpty()) {
            val takes = output.formats.keys
            // Only a device with none of them gets a rate of the other family.
            val chosen = within.firstOrNull { it in takes } ?: takes.filter { it <= rate.ceilingHz }.maxOrNull()
            if (chosen != null) {
                val why = "This device does not take ${khz(wanted)}, so it plays at ${khz(chosen)}"
                return chosen to why.takeIf { chosen != wanted && rate != PcmRate.AUTOMATIC }
            }
        }
        if (rate == PcmRate.AUTOMATIC) {
            // Windows converts to its own rate anyway: no more than that, but never below 88.2 kHz.
            val enough = if (output.exclusive) SAFE_HZ else maxOf(output.mixRateHz ?: SAFE_HZ, LOWEST_AUTOMATIC_HZ)
            return (within.firstOrNull { it <= enough } ?: within.last()) to null
        }
        // Without knowing what an exclusive device takes, the shared mixer's limit is the one to keep to.
        val chosen = within.firstOrNull { it <= SHARED_LIMIT_HZ } ?: within.last()
        return chosen to "Windows does not take ${khz(wanted)} from an app here, so it plays at ${khz(chosen)}".takeIf { chosen != wanted }
    }

    /** Whether a song going out as DoP by [plan] still may: what it rested on can change under it. */
    fun stillDop(plan: Plan, device: String, exclusive: Boolean, dopUpTo: Int, volume: Float, speed: Float): Boolean =
        plan.output.device == device && exclusive && volume == 1f && speed == 1f && dopUpTo >= (multiple(plan.sampleRate * DOP_BITS) ?: Int.MAX_VALUE)

    /** The output as it stands. Asks the driver, so never on the audio or UI thread. */
    fun currentOutput(exclusive: Boolean, volume: Float, speed: Float, dopFailed: String? = null): Output {
        val device = DesktopAudioDevices.selected.value
        val asked = if (DesktopPlatform.isWindows) DesktopOutputFormats.of(device) else null
        return Output(
            device, exclusive, asked?.formats?.takeIf { it.isNotEmpty() }, asked?.mixRateHz,
            DesktopAudioDevices.dopUpTo.value, volume, speed, dopFailed,
        )
    }

    /** One line on what this output gets from each kind of DSD, for the settings page. */
    fun summary(rate: PcmRate, output: Output): String =
        listOf(64, 128, 256, 512).groupBy { plan(it * 44_100, "dsd_lsbf", 2, rate, output).let { p -> if (p.dop) "DSD itself (DoP)" else "PCM ${khz(p.sampleRate)}" } }
            .entries.joinToString(". ") { (what, sizes) -> (if (sizes.size == 4) "every DSD file" else sizes.joinToString(", ") { "DSD$it" }) + " plays as " + what }

    private fun khz(hz: Int) = DesktopStreamFormat.rateText(hz)

    /** DSD bits carried by one DoP sample. */
    const val DOP_BITS = 16

    /** Set up beyond this and no listener's DAC would take it: DSD512 needs 1.4 MHz frames. */
    val DOP_CHOICES = listOf(0, 64, 128, 256)

    /** What Windows' shared mixer took when asked; above it, it refuses to open at all. */
    const val SHARED_LIMIT_HZ = 384_000
    private const val SAFE_HZ = 176_400
    private const val LOWEST_AUTOMATIC_HZ = 96_000
}

/** What each device's driver said it takes, asked once and forgotten when devices come or go. */
internal object DesktopOutputFormats {
    private var seen = -1
    /** What asks the driver; a test answers for it. */
    internal var ask: (String) -> DesktopWindowsAudio.Capabilities? = DesktopWindowsAudio::probe
    private val known = HashMap<String, DesktopWindowsAudio.Capabilities>()

    @Synchronized
    fun of(device: String): DesktopWindowsAudio.Capabilities? {
        val change = DesktopAudioDevices.changes.value
        if (change != seen) known.clear()
        seen = change
        // The default can move to another device without one being added, so it is kept by its real id.
        val id = device.ifBlank { DesktopWindowsAudio.details(device)?.id ?: device }
        val now = ask(id)
        // While a device is held exclusively it answers "in use": what it said before still stands.
        if (now != null && now.problem == null && now.formats.isNotEmpty()) known[id] = now
        return known[id] ?: now
    }
}
