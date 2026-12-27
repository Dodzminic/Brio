package com.music.bitchord.desktop

import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import org.bytedeco.ffmpeg.avformat.AVFormatContext
import org.bytedeco.ffmpeg.avutil.AVDictionary
import org.bytedeco.ffmpeg.global.avcodec.avcodec_get_name
import org.bytedeco.ffmpeg.global.avutil.AVMEDIA_TYPE_AUDIO
import org.bytedeco.ffmpeg.global.avformat.avformat_close_input
import org.bytedeco.ffmpeg.global.avcodec.AV_CODEC_ID_FLAC
import org.bytedeco.ffmpeg.global.avformat.AVFMT_DURATION_FROM_BITRATE
import org.bytedeco.ffmpeg.global.avformat.avformat_find_stream_info
import org.bytedeco.ffmpeg.global.avformat.avformat_open_input
import org.bytedeco.ffmpeg.global.avutil.AV_LOG_ERROR
import org.bytedeco.ffmpeg.global.avutil.av_dict_get
import org.bytedeco.ffmpeg.global.avutil.av_log_set_level
import org.bytedeco.ffmpeg.global.avutil.av_q2d

/** What a local file's own tags say about it. Any field may be missing. */
internal data class DesktopLocalTagSet(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val track: Int? = null,
    val disc: Int? = null,
    /** The audio as FFmpeg reads it from the file header: "flac", "alac", "pcm_s24le", "dsd_lsbf_planar"… */
    val codec: String? = null,
    val sampleRate: Int? = null,
    val bitDepth: Int? = null,
    /** Who the whole album is by, which keeps two albums of the same name apart. */
    val albumArtist: String? = null,
    /** Whole seconds, when the header states a length; an MP3 without one is left unsaid. */
    val seconds: Int? = null,
    val genre: String? = null,
    val year: Int? = null,
    /** Bits a second: as the file states it, or its sound divided by its length. */
    val bitRate: Int? = null,
    val channels: Int? = null,
)

/**
 * Reads a local file's tags with FFmpeg (its header, and for MP3 its first frames) and keeps them in a
 * small cache file keyed by path, size and date, so a rescan opens only new or changed files.
 */
internal object DesktopLocalTags {
    private val directory: Path by lazy {
        val cache = System.getenv("XDG_CACHE_HOME")?.takeIf(String::isNotBlank)
            ?: "${System.getProperty("user.home")}/.cache"
        Path.of(cache, DesktopDataHome.FOLDER, "local-tags").also { runCatching { Files.createDirectories(it) } }
    }

    private val fields = listOf("title", "artist", "album", "track", "disc")

    /**
     * Never throws: a file FFmpeg can't open has no tags. [fresh] reads the file again rather than
     * trusting what was saved for it, for a full scan; only the saved copy is replaced.
     */
    fun forFile(audio: Path, size: Long, modified: Long, fresh: Boolean = false): DesktopLocalTagSet = runCatching {
        // "v7": saved copies from before genre, year, bitrate and channels were read are read again once.
        val cached = directory.resolve(key("v7|$audio|$size|$modified") + ".tags")
        val lines = if (!fresh && Files.isRegularFile(cached)) {
            // Its date is when it was last used, which is what prune() goes by.
            val now = System.currentTimeMillis()
            if (now - Files.getLastModifiedTime(cached).toMillis() > DAY_MS) {
                Files.setLastModifiedTime(cached, java.nio.file.attribute.FileTime.fromMillis(now))
            }
            Files.readAllLines(cached)
        } else {
            read(audio, size).also { values ->
                val temporary = Files.createTempFile(directory, "tags", ".part")
                Files.write(temporary, values)
                Files.move(temporary, cached, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            }
        }
        parse(lines)
    }.getOrDefault(DesktopLocalTagSet())

    /** One line per field in [fields] order, blank when absent. Tabs and newlines can't occur in a line. */
    private fun read(audio: Path, size: Long): List<String> {
        av_log_set_level(AV_LOG_ERROR)
        val context = AVFormatContext(null)
        if (avformat_open_input(context, audio.toString(), null, null as AVDictionary?) < 0) return fields.map { "" }
        try {
            // Tags sit on the container (MP3, FLAC, M4A) or, for Ogg/Opus, on the audio stream.
            val dictionaries = buildList {
                context.metadata()?.let(::add)
                for (i in 0 until context.nb_streams()) context.streams(i).metadata()?.let(::add)
            }
            val tags = fields.map { name ->
                dictionaries.firstNotNullOfOrNull { dictionary ->
                    // The whole name: by its beginning alone, "album" would stop at an "album_artist" that stands first.
                    av_dict_get(dictionary, name, null, 0)
                        ?.value()?.string?.trim()?.takeIf(String::isNotEmpty)
                }?.replace(Regex("[\\r\\n]+"), " ").orEmpty()
            }
            // The codec as the header states it, so an .m4a holding ALAC is not called AAC and an
            // .mka is named by what it holds. Header fields only; no audio is decoded.
            val audio = (0 until context.nb_streams()).map { context.streams(it).codecpar() }
                .firstOrNull { it.codec_type() == AVMEDIA_TYPE_AUDIO }
            // FLAC keeps its rate, depth and length in a block FFmpeg hands over unread; MP3 states its
            // rate only on its first frames, so for that one FFmpeg looks a little further in.
            val flac = audio?.takeIf { it.codec_id() == AV_CODEC_ID_FLAC && it.extradata_size() >= 34 && it.extradata() != null }
                ?.let { stream -> flacInfo(ByteArray(34).also { stream.extradata().position(0).get(it) }) }
            if (audio != null && flac == null && audio.sample_rate() <= 0) avformat_find_stream_info(context, null as AVDictionary?)
            val probe = audio?.let { stream ->
                val bits = flac?.depth ?: maxOf(stream.bits_per_raw_sample(), stream.bits_per_coded_sample())
                val rate = flac?.rate ?: stream.sample_rate()
                listOf(
                    avcodec_get_name(stream.codec_id())?.string.orEmpty(),
                    rate.takeIf { it > 0 }?.toString().orEmpty(),
                    bits.takeIf { it > 0 }?.toString().orEmpty(),
                )
            } ?: listOf("", "", "")
            // After the probe, so the line positions older code wrote stay where they were.
            // MP3 and M4A arrive as album_artist; a FLAC or Ogg comment can keep its own spelling.
            val albumArtist = listOf("album_artist", "albumartist", "album artist").firstNotNullOfOrNull { name ->
                dictionaries.firstNotNullOfOrNull { dictionary ->
                    av_dict_get(dictionary, name, null, 0)?.value()?.string?.trim()?.takeIf(String::isNotEmpty)
                }
            }?.replace(Regex("[\\r\\n]+"), " ").orEmpty()
            // A length guessed from the bitrate is not one the file states.
            val length = flac?.takeIf { it.rate > 0 }?.let { it.samples * 1_000_000 / it.rate }
                ?: context.duration().takeIf { it > 0 && context.duration_estimation_method() != AVFMT_DURATION_FROM_BITRATE }
                // WAV, AIFF and DSD files state it on the audio itself.
                ?: (0 until context.nb_streams()).map { context.streams(it) }
                    .firstOrNull { it.codecpar().codec_type() == AVMEDIA_TYPE_AUDIO }
                    ?.let { if (it.duration() > 0) (it.duration() * av_q2d(it.time_base()) * 1_000_000).toLong() else 0L }
                ?: 0L
            val seconds = length.takeIf { it > 0 }?.let { ((it + 500_000) / 1_000_000).toString() }.orEmpty()
            fun named(vararg names: String) = names.firstNotNullOfOrNull { name ->
                dictionaries.firstNotNullOfOrNull { av_dict_get(it, name, null, 0)?.value()?.string?.trim()?.takeIf(String::isNotEmpty) }
            }?.replace(Regex("[\\r\\n]+"), " ").orEmpty()
            // Covers sit in the file too, but are not sound.
            val pictures = (0 until context.nb_streams()).sumOf { context.streams(it).attached_pic()?.size()?.toLong() ?: 0L }
            val stated = audio?.bit_rate()?.takeIf { it > 0 }
            val bitRate = stated ?: length.takeIf { it > 0 }?.let { (size - pictures).coerceAtLeast(0) * 8_000_000 / it }
            val channels = flac?.channels ?: audio?.ch_layout()?.nb_channels()
            return tags + probe + albumArtist + seconds + named("genre") + named("date", "year", "originaldate") +
                bitRate?.takeIf { it > 0 }?.toString().orEmpty() + channels?.takeIf { it > 0 }?.toString().orEmpty()
        } finally {
            avformat_close_input(context)
        }
    }

    internal class FlacInfo(val rate: Int, val depth: Int, val samples: Long, val channels: Int)

    /** The figures wanted from a FLAC file's STREAMINFO block: 20 bits of rate, 3 of channels, 5 of depth less one, 36 of samples. */
    internal fun flacInfo(info: ByteArray): FlacInfo {
        fun byte(i: Int) = info[i].toInt() and 0xFF
        val samples = (14..17).fold((byte(13) and 0xF).toLong()) { all, i -> all shl 8 or byte(i).toLong() }
        return FlacInfo((byte(10) shl 12) or (byte(11) shl 4) or (byte(12) shr 4), (((byte(12) and 1) shl 4) or (byte(13) shr 4)) + 1, samples, ((byte(12) shr 1) and 7) + 1)
    }

    internal fun parse(lines: List<String>): DesktopLocalTagSet {
        fun at(i: Int) = lines.getOrNull(i)?.trim()?.takeIf(String::isNotEmpty)
        // "3/12" and "03" are both track 3.
        fun number(i: Int) = at(i)?.substringBefore('/')?.trim()?.toIntOrNull()?.takeIf { it > 0 }
        return DesktopLocalTagSet(
            at(0), at(1), at(2), number(3), number(4),
            codec = at(5), sampleRate = at(6)?.toIntOrNull(), bitDepth = at(7)?.toIntOrNull(),
            albumArtist = at(8),
            seconds = at(9)?.toIntOrNull()?.takeIf { it > 0 },
            genre = at(10),
            // "1998", "1998-09-22" and "22.09.1998" are all 1998.
            year = at(11)?.let { YEAR.find(it)?.value?.toInt() },
            bitRate = at(12)?.toIntOrNull(),
            channels = at(13)?.toIntOrNull(),
        )
    }

    /**
     * Deletes saved tags no scan has used for [UNUSED_DAYS] days: files since changed, renamed or
     * deleted, and older cache versions. By age rather than by the last scan, so a drive that is
     * only unplugged for a while keeps its saved tags. Never throws.
     */
    fun prune(now: Long = System.currentTimeMillis()) = runCatching {
        Files.newDirectoryStream(directory).use { entries ->
            entries.filter { it.fileName.toString().endsWith(".tags") || it.fileName.toString().endsWith(".part") }
                .filter { now - Files.getLastModifiedTime(it).toMillis() > UNUSED_DAYS * DAY_MS }
                .forEach { runCatching { Files.deleteIfExists(it) } }
        }
    }

    private val YEAR = Regex("(?<!\\d)(1[0-9]|20)\\d\\d(?!\\d)")
    private const val DAY_MS = 24L * 60 * 60 * 1000
    private const val UNUSED_DAYS = 30L

    private fun key(text: String): String =
        MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }.take(32)
}
