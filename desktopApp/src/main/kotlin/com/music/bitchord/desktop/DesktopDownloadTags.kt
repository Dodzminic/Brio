package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.desktop.DesktopManifestDownload.Mp4
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.Channels
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import org.bytedeco.ffmpeg.avformat.AVFormatContext
import org.bytedeco.ffmpeg.avutil.AVDictionary
import org.bytedeco.ffmpeg.global.avcodec.av_packet_alloc
import org.bytedeco.ffmpeg.global.avcodec.av_packet_free
import org.bytedeco.ffmpeg.global.avcodec.av_packet_unref
import org.bytedeco.ffmpeg.global.avformat.av_read_frame
import org.bytedeco.ffmpeg.global.avformat.avformat_close_input
import org.bytedeco.ffmpeg.global.avformat.avformat_open_input
import org.bytedeco.ffmpeg.global.avutil.AVMEDIA_TYPE_AUDIO
import org.bytedeco.ffmpeg.global.avutil.AV_LOG_ERROR
import org.bytedeco.ffmpeg.global.avutil.av_log_set_level

/**
 * Puts a finished download's title, artist, album and cover inside the file, so it is the same song
 * in any player and with no connection. Only the header is written: the audio is copied across byte
 * for byte, and the new file is used only once every packet of sound in it proves to be the same.
 */
internal object DesktopDownloadTags {

    /** Tags [file], still under its temporary name. Any trouble leaves it exactly as it was sent. */
    fun apply(file: Path, extension: String, song: Song) {
        val tagged = runCatching { write(file, extension, song, cover(song)) }
            .onFailure { DesktopTrackLog.log("download: no tags for '${song.title}': ${it.message}") }
            .getOrDefault(false)
        if (tagged) DesktopTrackLog.log("download: tagged '${song.title}'")
    }

    private fun cover(song: Song): ByteArray? = runCatching {
        val url = song.thumbnailUrl.artworkAt(COVER_PX)?.takeIf { it.startsWith("http") } ?: return null
        DesktopDownloadHttp.client.newCall(DesktopDownloadHttp.request(url, "Mozilla/5.0", emptyMap())).execute().use {
            if (it.isSuccessful && it.body.contentLength() <= MAX_COVER) it.body.bytes() else null
        }
    }.getOrNull()

    /** Whether [file] was replaced by a tagged copy of itself. A file that names itself already is left alone. */
    internal fun write(file: Path, extension: String, song: Song, cover: ByteArray?): Boolean {
        val picture = cover?.takeIf { it.size <= MAX_COVER && DesktopLocalArtwork.pictureType(it) != null }
        val copy = file.resolveSibling("${file.fileName}.tags.part")
        try {
            val written = RandomAccessFile(file.toFile(), "r").use { source ->
                Files.newOutputStream(copy).buffered().use { out ->
                    when (extension) {
                        "flac" -> flac(source, song, picture, out)
                        "mp3" -> mp3(source, song, picture, out)
                        "m4a" -> m4a(source, song, picture, out)
                        else -> false
                    }
                }
            }
            if (!written) return false
            val before = sound(file)
            check(before.first > 0 && before == sound(copy)) { "the tagged copy did not match" }
            Files.move(copy, file, StandardCopyOption.REPLACE_EXISTING)
            return true
        } finally {
            Files.deleteIfExists(copy)
        }
    }

    // ── FLAC ─────────────────────────────────────────────────────────────

    private fun flac(source: RandomAccessFile, song: Song, picture: ByteArray?, out: OutputStream): Boolean {
        if (source.text(4) != "fLaC") return false
        val blocks = mutableListOf<Pair<Int, ByteArray>>()
        do {
            val head = source.readInt()
            blocks += (head ushr 24 and 0x7F) to ByteArray(head and 0xFFFFFF).also(source::readFully)
        } while (head >= 0)
        val comments = blocks.firstOrNull { it.first == COMMENTS }?.second
        val named = comments != null && String(comments, Charsets.UTF_8).contains("title=", ignoreCase = true)
        val pictured = blocks.any { it.first == PICTURE }
        if (named && (pictured || picture == null)) return false
        val result = blocks.filterNot { it.first == PADDING || it.first == COMMENTS && !named }.toMutableList()
        if (!named) result += COMMENTS to vorbisComments(song)
        if (!pictured && picture != null) result += PICTURE to flacPicture(picture)
        out.write("fLaC".toByteArray(Charsets.ISO_8859_1))
        result.forEachIndexed { index, (type, body) ->
            out.write(int32((if (index == result.lastIndex) 0x80 else 0) or type shl 24 or body.size))
            out.write(body)
        }
        source.rest(out)
        return true
    }

    private fun vorbisComments(song: Song): ByteArray = ByteArrayOutputStream().apply {
        fun little(value: Int) = write(int32(Integer.reverseBytes(value)))
        fun text(value: String) = value.toByteArray(Charsets.UTF_8).let { little(it.size); write(it) }
        text("Brio")
        val lines = names(song).map { (name, value) -> "$name=$value" }
        little(lines.size)
        lines.forEach(::text)
    }.toByteArray()

    private fun flacPicture(picture: ByteArray): ByteArray = ByteArrayOutputStream().apply {
        val type = DesktopLocalArtwork.pictureType(picture)!!.toByteArray(Charsets.ISO_8859_1)
        write(int32(FRONT_COVER))
        write(int32(type.size)); write(type)
        // No description; width, height, depth and colours unstated, which the format allows.
        repeat(5) { write(int32(0)) }
        write(int32(picture.size)); write(picture)
    }.toByteArray()

    // ── MP3 ──────────────────────────────────────────────────────────────

    /** An ID3v2.3 tag goes in front; nothing after it moves relative to anything else. */
    private fun mp3(source: RandomAccessFile, song: Song, picture: ByteArray?, out: OutputStream): Boolean {
        val head = source.text(10)
        if (head.startsWith("ID3")) {
            // A tag that says nothing (an encoder's own mark) makes way; one with a title is kept.
            val size = head.substring(6).fold(0) { all, part -> all shl 7 or (part.code and 0x7F) }
            if (size > MAX_HEADER || listOf("TIT2", "TT2").any(source.text(size)::contains)) return false
        } else {
            source.seek(0)
        }
        val audio = source.filePointer
        if (source.read() != 0xFF) return false
        source.seek(audio)
        val frames = ByteArrayOutputStream()
        fun frame(id: String, body: ByteArray) {
            frames.write(id.toByteArray(Charsets.ISO_8859_1)); frames.write(int32(body.size)); frames.write(ByteArray(2)); frames.write(body)
        }
        val ids = mapOf("TITLE" to "TIT2", "ARTIST" to "TPE1", "ALBUM" to "TALB")
        // 1: UTF-16 with a byte-order mark, which Java's own UTF-16 writes.
        names(song).forEach { (name, value) -> frame(ids.getValue(name), byteArrayOf(1) + value.toByteArray(Charsets.UTF_16)) }
        if (picture != null) {
            val type = DesktopLocalArtwork.pictureType(picture)!!.toByteArray(Charsets.ISO_8859_1)
            frame("APIC", byteArrayOf(0) + type + byteArrayOf(0, FRONT_COVER.toByte(), 0) + picture)
        }
        val size = frames.size()
        out.write("ID3".toByteArray(Charsets.ISO_8859_1) + byteArrayOf(3, 0, 0))
        out.write(ByteArray(4) { (size ushr 7 * (3 - it) and 0x7F).toByte() })
        frames.writeTo(out)
        source.rest(out)
        return true
    }

    // ── MP4 ──────────────────────────────────────────────────────────────

    private class Part(val type: String, val at: Long, val size: Long)

    private fun m4a(source: RandomAccessFile, song: Song, picture: ByteArray?, out: OutputStream): Boolean {
        val parts = parts(source)
        val moov = parts.singleOrNull { it.type == "moov" } ?: return false
        // Both of these state places in the file outright, or sit before what is about to grow.
        if (parts.any { it.type == "mfra" || it.type == "sidx" && it.at < moov.at } || moov.size > MAX_HEADER) return false
        if (parts.any { it.type == "moof" && placesOutright(source.piece(it)) }) return false
        val old = source.piece(moov)
        val children = Mp4.boxes(old, 8)
        if (children.isEmpty() || children.last().end != old.size || children.any { it.headerLen != 8 }) return false
        val user = children.firstOrNull { it.type == "udta" }
        val meta = user?.let { Mp4.child(old, it, "meta") }
        // Something already named it.
        if (meta != null && String(old, meta.offset, meta.size, Charsets.ISO_8859_1).contains("\u00A9nam")) return false
        val kept = user?.let { box -> Mp4.boxes(old, box.content, box.end).filter { it.type != "meta" }.flatMap { old.copyOfRange(it.offset, it.end).asList() } }.orEmpty()
        val body = ByteArrayOutputStream()
        children.filter { it !== user }.forEach { body.write(old, it.offset, it.size) }
        body.write(box("udta", kept.toByteArray() + itunes(song, picture)))
        val made = box("moov", body.toByteArray())
        if (!shiftChunks(made, moov.at, made.size - old.size)) return false
        parts.forEach { part ->
            if (part === moov) out.write(made) else {
                source.seek(part.at)
                source.copy(part.size, out)
            }
        }
        return true
    }

    private fun parts(source: RandomAccessFile): List<Part> = buildList {
        var at = 0L
        val length = source.length()
        while (at + 8 <= length) {
            source.seek(at)
            var size = source.readInt().toLong() and 0xFFFFFFFFL
            val type = source.text(4)
            if (size == 1L) size = source.readLong() else if (size == 0L) size = length - at
            check(size >= 8 && at + size <= length) { "damaged MP4" }
            add(Part(type, at, size))
            at += size
        }
    }

    /** Whether a fragment names its audio by a place in the whole file, which moving it would break. */
    private fun placesOutright(moof: ByteArray): Boolean = Mp4.boxes(moof, 8).filter { it.type == "traf" }.any { traf ->
        Mp4.child(moof, traf, "tfhd")?.let { Mp4.u32(moof, it.content).toInt() and 1 != 0 } ?: true
    }

    /** Moves on every stated chunk place after [from] by [by]; false when one no longer fits its field. */
    private fun shiftChunks(moov: ByteArray, from: Long, by: Int): Boolean {
        val bytes = ByteBuffer.wrap(moov)
        for (track in Mp4.boxes(moov, 8).filter { it.type == "trak" }) {
            val table = listOf("mdia", "minf", "stbl").fold(track as Mp4.Box?) { box, name -> box?.let { Mp4.child(moov, it, name) } } ?: return false
            for (places in Mp4.boxes(moov, table.content, table.end)) {
                val wide = when (places.type) { "co64" -> true; "stco" -> false; else -> continue }
                for (index in 0 until Mp4.u32(moov, places.content + 4).toInt()) {
                    val at = places.content + 8 + index * if (wide) 8 else 4
                    val place = if (wide) bytes.getLong(at) else Mp4.u32(moov, at)
                    if (place < from) continue
                    if (wide) bytes.putLong(at, place + by)
                    else if (place + by > 0xFFFFFFFFL) return false
                    else bytes.putInt(at, (place + by).toInt())
                }
            }
        }
        return true
    }

    private fun itunes(song: Song, picture: ByteArray?): ByteArray {
        fun item(name: String, kind: Int, value: ByteArray) = box(name, box("data", int32(kind) + int32(0) + value))
        val ids = mapOf("TITLE" to "\u00A9nam", "ARTIST" to "\u00A9ART", "ALBUM" to "\u00A9alb")
        var items = names(song).fold(ByteArray(0)) { all, (name, value) -> all + item(ids.getValue(name), 1, value.toByteArray(Charsets.UTF_8)) }
        if (picture != null) items += item("covr", if (DesktopLocalArtwork.pictureType(picture) == "image/png") 14 else 13, picture)
        val handler = box("hdlr", ByteArray(8) + "mdirappl".toByteArray(Charsets.ISO_8859_1) + ByteArray(9))
        return box("meta", ByteArray(4) + handler + box("ilst", items))
    }

    private fun box(type: String, body: ByteArray): ByteArray = int32(body.size + 8) + type.toByteArray(Charsets.ISO_8859_1) + body

    // ── Shared ───────────────────────────────────────────────────────────

    private fun names(song: Song): List<Pair<String, String>> =
        listOf("TITLE" to song.title, "ARTIST" to song.artist, "ALBUM" to song.albumName.orEmpty())
            .map { (name, value) -> name to value.replace(Regex("[\\r\\n\\u0000]+"), " ").trim() }
            .filter { it.second.isNotEmpty() }

    private fun int32(value: Int): ByteArray = ByteBuffer.allocate(4).putInt(value).array()

    private fun RandomAccessFile.text(length: Int) = String(ByteArray(length).also(::readFully), Charsets.ISO_8859_1)

    private fun RandomAccessFile.piece(part: Part): ByteArray {
        seek(part.at)
        return ByteArray(part.size.toInt()).also(::readFully)
    }

    private fun RandomAccessFile.rest(out: OutputStream) = copy(length() - filePointer, out)

    private fun RandomAccessFile.copy(count: Long, out: OutputStream) {
        val input = Channels.newInputStream(channel)
        val buffer = ByteArray(1 shl 16)
        var left = count
        while (left > 0) {
            val read = input.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
            check(read > 0) { "the file ended early" }
            out.write(buffer, 0, read)
            left -= read
        }
    }

    /** How many packets of audio [file] holds, and a fingerprint of all of them in order. */
    internal fun sound(file: Path): Pair<Long, String> {
        av_log_set_level(AV_LOG_ERROR)
        val context = AVFormatContext(null)
        check(avformat_open_input(context, file.toString(), null, null as AVDictionary?) >= 0) { "FFmpeg could not open it" }
        val packet = av_packet_alloc()
        try {
            val audio = (0 until context.nb_streams()).firstOrNull { context.streams(it).codecpar().codec_type() == AVMEDIA_TYPE_AUDIO }
                ?: return 0L to ""
            val digest = MessageDigest.getInstance("SHA-256")
            var count = 0L
            while (av_read_frame(context, packet) >= 0) {
                if (packet.stream_index() == audio && packet.size() > 0) {
                    digest.update(ByteArray(packet.size()).also { packet.data().position(0).get(it) })
                    count++
                }
                av_packet_unref(packet)
            }
            return count to digest.digest().joinToString("") { "%02x".format(it) }
        } finally {
            av_packet_free(packet)
            avformat_close_input(context)
        }
    }

    private const val COVER_PX = 800
    private const val MAX_COVER = 8L * 1024 * 1024
    private const val MAX_HEADER = 64L * 1024 * 1024
    private const val PADDING = 1
    private const val COMMENTS = 4
    private const val PICTURE = 6
    private const val FRONT_COVER = 3
}
