package com.music.bitchord.desktop

import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import org.bytedeco.ffmpeg.avformat.AVFormatContext
import org.bytedeco.ffmpeg.avutil.AVDictionary
import org.bytedeco.ffmpeg.global.avformat.avformat_close_input
import org.bytedeco.ffmpeg.global.avformat.avformat_open_input
import org.bytedeco.ffmpeg.global.avutil.AV_DICT_IGNORE_SUFFIX
import org.bytedeco.ffmpeg.global.avutil.AV_LOG_ERROR
import org.bytedeco.ffmpeg.global.avutil.av_dict_get
import org.bytedeco.ffmpeg.global.avutil.av_log_set_level

/** What a local file's own tags say about it. Any field may be missing. */
internal data class DesktopLocalTagSet(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val track: Int? = null,
    val disc: Int? = null,
)

/**
 * Reads a local file's tags with FFmpeg (the header only, no audio decoded) and keeps them in a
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
        val cached = directory.resolve(key("$audio|$size|$modified") + ".tags")
        val lines = if (!fresh && Files.isRegularFile(cached)) {
            Files.readAllLines(cached)
        } else {
            read(audio).also { values ->
                val temporary = Files.createTempFile(directory, "tags", ".part")
                Files.write(temporary, values)
                Files.move(temporary, cached, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            }
        }
        parse(lines)
    }.getOrDefault(DesktopLocalTagSet())

    /** One line per field in [fields] order, blank when absent. Tabs and newlines can't occur in a line. */
    private fun read(audio: Path): List<String> {
        av_log_set_level(AV_LOG_ERROR)
        val context = AVFormatContext(null)
        if (avformat_open_input(context, audio.toString(), null, null as AVDictionary?) < 0) return fields.map { "" }
        try {
            // Tags sit on the container (MP3, FLAC, M4A) or, for Ogg/Opus, on the audio stream.
            val dictionaries = buildList {
                context.metadata()?.let(::add)
                for (i in 0 until context.nb_streams()) context.streams(i).metadata()?.let(::add)
            }
            return fields.map { name ->
                dictionaries.firstNotNullOfOrNull { dictionary ->
                    av_dict_get(dictionary, name, null, AV_DICT_IGNORE_SUFFIX)
                        ?.takeIf { it.key()?.string?.equals(name, ignoreCase = true) == true }
                        ?.value()?.string?.trim()?.takeIf(String::isNotEmpty)
                }?.replace(Regex("[\\r\\n]+"), " ").orEmpty()
            }
        } finally {
            avformat_close_input(context)
        }
    }

    internal fun parse(lines: List<String>): DesktopLocalTagSet {
        fun at(i: Int) = lines.getOrNull(i)?.trim()?.takeIf(String::isNotEmpty)
        // "3/12" and "03" are both track 3.
        fun number(i: Int) = at(i)?.substringBefore('/')?.trim()?.toIntOrNull()?.takeIf { it > 0 }
        return DesktopLocalTagSet(at(0), at(1), at(2), number(3), number(4))
    }

    private fun key(text: String): String =
        MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }.take(32)
}
