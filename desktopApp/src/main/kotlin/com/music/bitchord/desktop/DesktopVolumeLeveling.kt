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

    /** Added to every ReplayGain figure: its reference is quiet, and some want it nearer full. */
    val preampDb = MutableStateFlow(persistence.string("replaygain_preamp").toFloatOrNull()?.coerceIn(-15f, 15f) ?: 0f)

    /** What happens to a song without gain tags while ReplayGain is on. */
    enum class Untagged(val label: String, val detail: String) {
        LEAVE("Leave alone", "Songs without gain tags play at their own level."),
        MEASURE("Measure", "Brio measures your own files in the background and uses its figure from the next play. The files are not changed."),
        LOWER("Turn down", "Songs without gain tags are turned down by a fixed amount, so they do not jump out."),
    }

    val untagged = MutableStateFlow(
        persistence.string("replaygain_untagged").let { name -> Untagged.entries.firstOrNull { it.name == name } } ?: Untagged.LEAVE,
    )
    val untaggedDb = MutableStateFlow(persistence.string("replaygain_untagged_db").toFloatOrNull()?.coerceIn(-15f, 0f) ?: -6f)

    fun setPreamp(db: Float) {
        persistence.saveString("replaygain_preamp", db.toString())
        preampDb.value = db
    }

    fun setUntagged(choice: Untagged) {
        persistence.saveString("replaygain_untagged", choice.name)
        untagged.value = choice
    }

    fun setUntaggedDb(db: Float) {
        persistence.saveString("replaygain_untagged_db", db.toString())
        untaggedDb.value = db
    }

    /** ReplayGain 2's reference, which the tags in files are also made for. */
    private const val REFERENCE_LUFS = -18.0

    /** Gain tags made from Brio's own measurement of a file. Track only: albums need their tags. */
    fun tagsFrom(measured: Loudness): Tags? = measured.lufs?.let { Tags(trackGainDb = (REFERENCE_LUFS - it).toFloat(), trackPeak = measured.truePeak.toFloat()) }

    /** The measured stand-in for a file without tags, when the listener asked for one; measures it if need be. */
    fun measuredTags(file: java.nio.file.Path, segment: DesktopCueSheet.Segment?): Tags? {
        if (replayGain.value == Mode.OFF || untagged.value != Untagged.MEASURE) return null
        DesktopSoundReport.loudness(file, segment)?.let { return tagsFrom(it) }
        DesktopSoundReport.request(file, segment, withPicture = false)
        return null
    }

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

    /** These settings as one value, so a profile's can be tried on a song without being switched on. */
    data class Choice(val mode: Mode, val preampDb: Float, val preventClipping: Boolean, val untagged: Untagged, val untaggedDb: Float, val normalize: Boolean)

    private fun current() = Choice(replayGain.value, preampDb.value, preventClipping.value, untagged.value, untaggedDb.value, normalize.value)

    /** The adjustment for one track in dB, or null to leave it alone. Cheap enough for the audio thread. */
    fun gainDb(tags: Tags?, videoId: String?, by: Choice = current()): Float? {
        tags?.let { replayGainDb(it, by.mode, by.preventClipping, by.preampDb) }?.let { return it }
        val youTube = if (by.normalize) videoId?.takeIf { it.isNotBlank() }?.let(StreamResolver::loudnessDbFor) else null
        if (youTube != null) return (-youTube).toFloat().coerceIn(-15f, 3f)
        return if (by.mode != Mode.OFF && by.untagged == Untagged.LOWER) by.untaggedDb else null
    }

    fun linear(db: Float?): Float = db?.let { 10f.pow(it / 20f) } ?: 1f

    internal fun replayGainDb(tags: Tags, mode: Mode, preventClipping: Boolean, preamp: Float = 0f): Float? {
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
        var gain = base + preamp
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
