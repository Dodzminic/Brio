package com.music.bitchord.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.roundToInt

/**
 * DSD files. Brio always turns them into PCM, and always says so: Windows cannot tell whether a DAC
 * would take the raw stream (DoP), and one that does not plays it as loud noise.
 */
internal object DesktopDsd {
    /** The rate DSD is turned into PCM at. */
    enum class PcmRate(val label: String, val ceilingHz: Int, val detail: String) {
        FULL("Full rate", Int.MAX_VALUE, "352.8 kHz for DSD64. Windows resamples it if the device cannot go that high."),
        HZ_176("176.4 kHz", 192_000, "Fits DACs that stop at 192 kHz, so WASAPI Exclusive can stay on."),
        HZ_88("88.2 kHz", 96_000, "Fits DACs that stop at 96 kHz, and leaves out most of DSD's ultrasonic noise."),
    }

    private const val KEY = "dsd_pcm_rate"
    val pcmRate = MutableStateFlow(
        DesktopPersistence().string(KEY).let { name -> PcmRate.entries.firstOrNull { it.name == name } } ?: PcmRate.FULL,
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

    /**
     * "DSD64", "DSD128"… for a file of [hz] one-bit samples a second. Null unless that really is a
     * DSD rate, so nothing is named by guesswork.
     */
    fun name(hz: Int?): String? {
        if (hz == null || hz <= 0) return null
        for (base in intArrayOf(44_100, 48_000)) {
            val times = (hz.toDouble() / base).roundToInt()
            if (times in setOf(64, 128, 256, 512, 1024) && times.toLong() * base == hz.toLong()) return "DSD$times"
        }
        return null
    }
}
