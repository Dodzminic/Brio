package com.music.bitchord.desktop

import com.music.bitchord.data.innertube.StreamResolver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.log10
import kotlin.math.pow

/**
 * Evens out volume between songs, as the phone does: a file's own ReplayGain tags first, and
 * otherwise, when Normalize volume is on, the loudness figure YouTube gives each stream.
 * The math is the phone's ReplayGainStore.computeGainDb and SessionDsp.loudnessGainMb.
 */
internal object DesktopVolumeLeveling {
    // The phone's Smart mode needs to know an album is playing in order; the desktop does not track that.
    enum class Mode { OFF, TRACK, ALBUM }

    data class Tags(
        val trackGainDb: Float? = null,
        val albumGainDb: Float? = null,
        val trackPeak: Float? = null,
        val albumPeak: Float? = null,
    ) {
        companion object {
            /** Reads the four standard tags through [lookup], or null when the file carries no gain. */
            fun read(lookup: (String) -> String?): Tags? {
                val tags = Tags(
                    trackGainDb = parseDb(lookup("REPLAYGAIN_TRACK_GAIN")),
                    albumGainDb = parseDb(lookup("REPLAYGAIN_ALBUM_GAIN")),
                    trackPeak = parsePeak(lookup("REPLAYGAIN_TRACK_PEAK")),
                    albumPeak = parsePeak(lookup("REPLAYGAIN_ALBUM_PEAK")),
                )
                return tags.takeIf { it.trackGainDb != null || it.albumGainDb != null }
            }
        }
    }

    private val persistence by lazy { DesktopPersistence() }

    val replayGain = MutableStateFlow(
        Mode.entries.firstOrNull { it.name == persistence.string("replaygain_mode", Mode.OFF.name) } ?: Mode.OFF,
    )
    val preventClipping = MutableStateFlow(persistence.boolean("replaygain_prevent_clipping", true))
    val normalize = MutableStateFlow(persistence.boolean("loudness_normalization", false))

    fun setReplayGain(mode: Mode) {
        persistence.saveString("replaygain_mode", mode.name)
        replayGain.value = mode
    }

    fun setPreventClipping(on: Boolean) {
        persistence.saveBoolean("replaygain_prevent_clipping", on)
        preventClipping.value = on
    }

    fun setNormalize(on: Boolean) {
        persistence.saveBoolean("loudness_normalization", on)
        normalize.value = on
    }

    /** The adjustment for one track in dB, or null to leave it alone. Cheap enough for the audio thread. */
    fun gainDb(tags: Tags?, videoId: String?): Float? {
        tags?.let { replayGainDb(it, replayGain.value, preventClipping.value) }?.let { return it.coerceIn(-20f, 12f) }
        if (!normalize.value) return null
        val loudness = videoId?.takeIf { it.isNotBlank() }?.let(StreamResolver::loudnessDbFor) ?: return null
        return (-loudness).toFloat().coerceIn(-15f, 3f)
    }

    fun linear(db: Float?): Float = db?.let { 10f.pow(it / 20f) } ?: 1f

    internal fun replayGainDb(tags: Tags, mode: Mode, preventClipping: Boolean): Float? {
        val album = when (mode) {
            Mode.OFF -> return null
            Mode.TRACK -> false
            Mode.ALBUM -> true
        }
        val base = (if (album) tags.albumGainDb ?: tags.trackGainDb else tags.trackGainDb ?: tags.albumGainDb)
            ?: return null
        // The peak that belongs to the gain actually used.
        val peak = if (album) {
            if (tags.albumGainDb != null) tags.albumPeak ?: tags.trackPeak else tags.trackPeak ?: tags.albumPeak
        } else {
            if (tags.trackGainDb != null) tags.trackPeak ?: tags.albumPeak else tags.albumPeak ?: tags.trackPeak
        }
        var gain = base
        if (preventClipping && peak != null && peak.isFinite() && peak > 0f) {
            gain = minOf(gain, (20.0 * log10(1.0 / peak)).toFloat())
        }
        return gain.coerceIn(-20f, 12f)
    }

    internal fun parseDb(raw: String?): Float? {
        val parsed = raw?.replace("dB", "", ignoreCase = true)?.trim()?.toFloatOrNull() ?: return null
        return parsed.takeIf { it.isFinite() && it in -40f..40f }
    }

    internal fun parsePeak(raw: String?): Float? {
        val parsed = raw?.trim()?.toFloatOrNull() ?: return null
        return parsed.takeIf { it.isFinite() && it > 0f && it <= 4f }
    }
}
