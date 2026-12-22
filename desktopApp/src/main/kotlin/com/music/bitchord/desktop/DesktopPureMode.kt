package com.music.bitchord.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.log10

/**
 * Pure Mode: the shortest path from the file to the device. While it is on, Brio asks for exclusive
 * output at the track's own rate and leaves out every stage that changes samples.
 *
 * It lies over the listener's settings and never writes to them, so turning it off brings back
 * exactly what was there. Brio's own volume is the one thing left alone: lifting it to full to be
 * exact would be a jump in loudness nobody asked for, so the pipeline names it instead.
 */
internal object DesktopPureMode {
    private const val KEY = "pure_mode"
    val active = MutableStateFlow(DesktopPersistence().boolean(KEY, false))

    fun set(on: Boolean) {
        DesktopPersistence().saveBoolean(KEY, on)
        if (active.value != on) DesktopTrackLog.log("Pure Mode: ${if (on) "on" else "off"}")
        active.value = on
    }

    /** One reason the sound gets louder, and by how much where that is known. */
    data class Louder(val reason: String, val db: Float?)

    /**
     * What would make the music louder when the stages that hold it down are left out. Only
     * reductions count: a stage that raises the level makes it quieter by going.
     */
    fun louder(
        levelingDb: Float?,
        effectsDb: Float,
        windows: DesktopWindowsAudio.Details?,
        alreadyExclusive: Boolean,
    ): List<Louder> = buildList {
        levelingDb?.takeIf { it <= -WORTH_ASKING_DB }?.let { add(Louder("ReplayGain or volume normalization stops turning this song down", -it)) }
        effectsDb.takeIf { it <= -WORTH_ASKING_DB }?.let { add(Louder("The equalizer's preamp stops turning the music down", -it)) }
        if (!alreadyExclusive) windowsVolumeLost(windows)?.let(::add)
    }

    /**
     * In exclusive mode Windows' volume reaches only a device with a volume of its own. Any other
     * plays at full level however low the Windows slider is.
     */
    fun windowsVolumeLost(windows: DesktopWindowsAudio.Details?): Louder? {
        val percent = windows?.volumePercent ?: return null
        if (windows.hardwareVolume != false || percent >= NEARLY_FULL_PERCENT) return null
        return Louder("Windows' volume ($percent%) does not reach this device in exclusive mode", null)
    }

    /** The level in dB of a linear gain, for the pipeline's figures. */
    fun db(gain: Float): Float = if (gain <= 0f) Float.NEGATIVE_INFINITY else (20.0 * log10(gain.toDouble())).toFloat()

    private const val WORTH_ASKING_DB = 1f
    private const val NEARLY_FULL_PERCENT = 95
}
