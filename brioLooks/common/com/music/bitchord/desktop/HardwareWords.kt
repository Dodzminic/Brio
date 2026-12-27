package com.music.bitchord.desktop

import kotlin.math.PI
import kotlin.math.roundToLong

/** What stands beside the page, or in a machine's drawer. */
internal enum class DesktopSidePanel { LYRICS, QUEUE }

internal enum class DesktopRepeatMode {
    OFF,
    ALL,
    ONE,
    ;

    fun next(): DesktopRepeatMode = when (this) {
        OFF -> ALL
        ALL -> ONE
        ONE -> OFF
    }

    fun label(): String = when (this) {
        OFF -> "Off"
        ALL -> "All"
        ONE -> "One"
    }
}

internal fun playerBarTime(ms: Long): String {
    val seconds = (ms / 1_000L).coerceAtLeast(0L)
    val hours = seconds / 3600
    return if (hours > 0) "$hours:${two(seconds % 3600 / 60)}:${two(seconds % 60)}"
    else "${seconds / 60}:${two(seconds % 60)}"
}

/** "Opus · 48 kHz · Stereo", from what is really decoded; what is not known is left out. */
internal fun formatLine(codec: String?, sampleRateHz: Int?, channels: Int?): String {
    val name = codec?.substringAfterLast('/')?.substringBefore(';')?.trim()?.lowercase()?.let {
        when (it) {
            "opus" -> "Opus"
            "flac" -> "FLAC"
            "alac" -> "ALAC"
            "mp4a.40.2", "aac", "mp4a", "mp4a-latm" -> "AAC"
            "mpeg", "mp3" -> "MP3"
            else -> if (it.startsWith("pcm_")) "PCM" else it.uppercase()
        }
    }
    val rate = sampleRateHz?.takeIf { it > 0 }?.let { "${tenths(it / 1000f).removeSuffix(".0")} kHz" }
    val sides = channels?.let { if (it == 1) "Mono" else if (it == 2) "Stereo" else "$it ch" }
    return listOfNotNull(name, rate, sides).joinToString(" · ")
}

/** "07": a clock's seconds. */
internal fun two(number: Number): String = number.toString().padStart(2, '0')

/** "44.1", with a point in every language. Not for numbers below zero. */
internal fun tenths(number: Float): String = (number.toDouble() * 10).roundToLong().let { "${it / 10}.${it % 10}" }

internal fun radians(degrees: Double): Double = degrees * PI / 180
