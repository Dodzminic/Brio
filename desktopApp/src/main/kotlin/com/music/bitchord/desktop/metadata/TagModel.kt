package com.music.bitchord.desktop.metadata

import java.io.OutputStream
import java.io.RandomAccessFile
import java.security.MessageDigest

/** The parts of a song's tags Brio reads and writes. Everything else in a file is carried over as it is. */
internal enum class TagField(val label: String) {
    TITLE("Title"),
    ARTIST("Artist"),
    ALBUM("Album"),
    ALBUM_ARTIST("Album artist"),
    DATE("Release date"),
    GENRE("Genre"),
    TRACK("Track"),
    TRACK_TOTAL("Tracks in all"),
    DISC("Disc"),
    DISC_TOTAL("Discs in all"),
    COMPOSER("Composer"),
    ISRC("ISRC"),
    /** Whole lines, with [mm:ss.xx] in front of each when they are timed. */
    LYRICS("Lyrics"),
}

internal typealias TagFields = Map<TagField, String>

internal class FileTags(
    val fields: TagFields,
    /** The front cover, or the first picture when none is called that. */
    val cover: ByteArray?,
    val pictures: Int,
)

/** What becomes of the cover. */
internal sealed interface CoverChange {
    data object Keep : CoverChange
    data object Remove : CoverChange
    class Put(val bytes: ByteArray) : CoverChange
}

/** What to write: a null value takes that field out; a field not named is left as it is. */
internal class TagChange(val fields: Map<TagField, String?>, val cover: CoverChange = CoverChange.Keep) {
    val isEmpty get() = fields.isEmpty() && cover == CoverChange.Keep

    /** [now] as it should read afterwards. */
    fun on(now: TagFields): TagFields = (now + fields.filterValues { it != null }.mapValues { it.value!! }) - fields.filterValues { it == null }.keys

    companion object {
        /** Line breaks and stray control characters cannot be part of a name. */
        fun clean(value: String?): String? = value?.replace(Regex("[\\p{Cntrl}]+"), " ")?.trim()?.takeIf(String::isNotEmpty)

        /** Lyrics keep their lines, each ended the one way. */
        fun cleanLyrics(value: String?): String? = value?.replace("\r\n", "\n")?.replace('\r', '\n')?.replace(Regex("[\\p{Cntrl}&&[^\n\t]]"), "")?.trim()?.takeIf(String::isNotEmpty)

        fun clean(field: TagField, value: String?): String? = if (field == TagField.LYRICS) cleanLyrics(value) else clean(value)
    }
}

/** A file laid out in a way Brio will not risk rewriting; [message] says which, for the listener. */
internal class UnsupportedLayout(message: String) : Exception(message)

/** One kind of file: how its tags are read and written, and which of its bytes are the sound. */
internal interface TagFormat {
    fun read(source: RandomAccessFile): FileTags

    /** Writes the whole file again to [out] with [change] made. The sound is copied, never touched. */
    fun write(source: RandomAccessFile, change: TagChange, out: OutputStream)

    /** Everything in the file that is not its sound, exactly as it stands, for [restore]. */
    fun aside(source: RandomAccessFile): ByteArray

    /** Writes the whole file again to [out] with what [aside] gave of an earlier state of it put back, byte for byte. */
    fun restore(source: RandomAccessFile, kept: ByteArray, out: OutputStream)

    /** Feeds [digest] every byte that is the sound or says how to read it, whatever the tags are. */
    fun sound(source: RandomAccessFile, digest: MessageDigest)

    companion object {
        fun of(container: AudioContainer): TagFormat? = when (container) {
            AudioContainer.FLAC -> FlacTags
            AudioContainer.MP3 -> Mp3Tags
            AudioContainer.MP4 -> Mp4Tags
            AudioContainer.OGG -> OggTags
            AudioContainer.WAV -> WavTags
            AudioContainer.AIFF -> AiffTags
            AudioContainer.DSF -> DsfTags
            AudioContainer.WAVPACK -> WavPackTags
            else -> null
        }
    }
}

/** "3/12" as its two numbers; words and zeros are no numbers. */
internal fun numbers(value: String?): Pair<String?, String?> {
    fun one(text: String?) = text?.trim()?.toIntOrNull()?.takeIf { it > 0 }?.toString()
    return one(value?.substringBefore('/')) to one(value?.substringAfter('/', ""))
}

/** Copies [count] bytes from where [this] stands. */
internal fun RandomAccessFile.copyTo(out: OutputStream, count: Long) = pieces(count) { bytes, length -> out.write(bytes, 0, length) }

internal fun RandomAccessFile.digest(from: Long, count: Long, digest: MessageDigest) {
    seek(from)
    pieces(count) { bytes, length -> digest.update(bytes, 0, length) }
}

private inline fun RandomAccessFile.pieces(count: Long, take: (ByteArray, Int) -> Unit) {
    val buffer = ByteArray(1 shl 16)
    var left = count
    while (left > 0) {
        val read = read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
        if (read <= 0) throw java.io.EOFException("the file ended early")
        take(buffer, read)
        left -= read
    }
}

/** The most a tag or its picture may take in memory. */
internal const val MAX_TAG = 64L * 1024 * 1024

/** [size] as one that may be held in memory. */
internal fun small(size: Long): Int = if (size in 0..MAX_TAG) size.toInt() else throw UnsupportedLayout("its tag is too large")
