package com.music.bitchord.desktop.metadata

import java.io.RandomAccessFile
import java.nio.file.Path
import kotlin.io.path.extension

/** What a music file really is, read from its own first bytes: the name's ending is only a claim. */
internal enum class AudioContainer(val label: String, val extensions: Set<String>, /** Why Brio only reads it; null when it can write its tags. */ val limit: String? = null) {
    FLAC("FLAC", setOf("flac")),
    MP3("MP3", setOf("mp3")),
    MP4("M4A", setOf("m4a", "mp4", "m4b", "aac")),
    OGG("Ogg", setOf("ogg", "opus", "oga")),
    WAV("WAV", setOf("wav", "wave")),
    AIFF("AIFF", setOf("aif", "aiff", "aifc")),
    DSF("DSF", setOf("dsf")),
    WAVPACK("WavPack", setOf("wv")),
    WEBM("WebM", setOf("webm"), "WebM files cannot hold artwork"),
    MATROSKA("Matroska", setOf("mka", "mkv"), "Brio only reads tags in Matroska files"),
    DFF("DFF", setOf("dff"), "DFF files have no standard place for tags"),
    APE("Monkey's Audio", setOf("ape"), "Brio only reads tags in Monkey's Audio files"),
    WMA("WMA", setOf("wma"), "Brio only reads tags in WMA files"),
    ADTS("AAC stream", setOf("aac"), "A raw AAC stream has no place for tags"),
    UNKNOWN("Unknown", emptySet(), "Brio does not recognise what is inside this file"),
    ;

    val writable: Boolean get() = limit == null

    /** Whether [file]'s ending is one this kind of file goes by. */
    fun fits(file: Path): Boolean = this == UNKNOWN || file.extension.lowercase() in extensions

    companion object {
        fun of(file: Path): AudioContainer = RandomAccessFile(file.toFile(), "r").use(::of)

        fun of(source: RandomAccessFile): AudioContainer {
            val head = source.at(0, 40)
            fun starts(text: String, from: Int = 0) = head.size >= from + text.length && String(head, from, text.length, Charsets.ISO_8859_1) == text
            return when {
                starts("fLaC") -> FLAC
                starts("OggS") -> OGG
                starts("RIFF") && starts("WAVE", 8) -> WAV
                starts("FORM") && (starts("AIFF", 8) || starts("AIFC", 8)) -> AIFF
                starts("DSD ") -> DSF
                starts("FRM8") -> DFF
                starts("wvpk") -> WAVPACK
                starts("MAC ") -> APE
                starts("ftyp", 4) -> MP4
                head.size > 4 && head.be32(0) == 0x1A45DFA3 -> if (String(source.at(0, 128), Charsets.ISO_8859_1).contains("webm")) WEBM else MATROSKA
                head.size > 4 && head.be32(0) == 0x3026B275 -> WMA
                else -> {
                    // An MP3 often begins with its tag; what counts is the first thing after it.
                    val after = Id3.length(source).takeIf { it > 0 } ?: 0L
                    val frame = source.at(after, 2)
                    val sync = frame.size == 2 && frame[0] == 0xFF.toByte() && frame[1].toInt() and 0xE0 == 0xE0
                    when {
                        !sync -> UNKNOWN
                        frame[1].toInt() and 0x06 == 0 -> ADTS
                        else -> MP3
                    }
                }
            }
        }
    }
}

/** Up to [count] bytes from [place], fewer where the file ends. */
internal fun RandomAccessFile.at(place: Long, count: Int): ByteArray {
    if (place < 0 || place >= length()) return ByteArray(0)
    seek(place)
    return ByteArray(minOf(count.toLong(), length() - place).toInt()).also(::readFully)
}

internal fun ByteArray.be32(at: Int): Int =
    (this[at].toInt() and 0xFF shl 24) or (this[at + 1].toInt() and 0xFF shl 16) or (this[at + 2].toInt() and 0xFF shl 8) or (this[at + 3].toInt() and 0xFF)

internal fun ByteArray.le32(at: Int): Int = Integer.reverseBytes(be32(at))

internal fun be32(value: Int) = byteArrayOf((value ushr 24).toByte(), (value ushr 16).toByte(), (value ushr 8).toByte(), value.toByte())

internal fun le32(value: Int) = be32(Integer.reverseBytes(value))

internal fun String.latin() = toByteArray(Charsets.ISO_8859_1)
