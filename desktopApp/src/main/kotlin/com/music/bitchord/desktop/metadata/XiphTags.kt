package com.music.bitchord.desktop.metadata

import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.Base64

/** The comments FLAC and Ogg files share, entry by entry, so that what Brio does not know is kept word for word. */
internal class VorbisComments(private val vendor: ByteArray, private val lines: List<ByteArray>, private val tail: ByteArray = ByteArray(0)) {

    private fun ByteArray.name() = String(this, Charsets.UTF_8).substringBefore('=', "").uppercase()
    private fun ByteArray.value() = String(this, Charsets.UTF_8).substringAfter('=', "")

    fun fields(): TagFields = buildMap {
        for ((field, names) in NAMES) {
            val found = names.firstNotNullOfOrNull { name -> lines.filter { it.name() == name }.map { it.value().trim() }.filter(String::isNotEmpty).ifEmpty { null } } ?: continue
            put(field, found.distinct().joinToString(", "))
        }
        split(TagField.TRACK, TagField.TRACK_TOTAL)
        split(TagField.DISC, TagField.DISC_TOTAL)
    }

    /** Pictures kept as comments, as Ogg does: their kind and their bytes. */
    fun pictures(): List<XiphPicture> = lines.filter { it.name() == PICTURE }.mapNotNull { entry ->
        runCatching { XiphPicture.parse(Base64.getMimeDecoder().decode(entry.value())) }.getOrNull()
    }

    fun with(change: TagChange, picturesHere: Boolean): VorbisComments {
        var kept = lines
        val added = mutableListOf<ByteArray>()
        // A number written as "3/12" holds two fields; changing one must not lose the other.
        val now = fields()
        val wanted = change.fields.toMutableMap()
        for ((one, all) in listOf(TagField.TRACK to TagField.TRACK_TOTAL, TagField.DISC to TagField.DISC_TOTAL)) {
            val joined = kept.any { it.name() in NAMES.getValue(one) && '/' in it.value() }
            if (joined && (one in wanted || all in wanted)) {
                wanted.putIfAbsent(one, now[one])
                wanted.putIfAbsent(all, now[all])
            }
        }
        for ((field, value) in wanted) {
            val names = NAMES.getValue(field)
            kept = kept.filterNot { it.name() in names }
            if (value != null) added += "${names.first()}=$value".toByteArray(Charsets.UTF_8)
        }
        if (picturesHere && change.cover != CoverChange.Keep) {
            val all = kept.filter { it.name() == PICTURE }
            val front = all.filter { entry -> runCatching { XiphPicture.parse(Base64.getMimeDecoder().decode(entry.value())).kind == FRONT_COVER }.getOrDefault(true) }
            val going = if (change.cover == CoverChange.Remove) all else front.ifEmpty { all.take(1) }
            kept = kept.filterNot { entry -> going.any { it === entry } || entry.name() == "COVERART" || entry.name() == "COVERARTMIME" }
            (change.cover as? CoverChange.Put)?.let {
                added += (PICTURE + "=" + Base64.getEncoder().encodeToString(XiphPicture.front(it.bytes))).toByteArray(Charsets.UTF_8)
            }
        }
        return VorbisComments(vendor, kept + added, tail)
    }

    fun bytes(): ByteArray = ByteArrayOutputStream().apply {
        write(le32(vendor.size)); write(vendor)
        write(le32(lines.size))
        lines.forEach { write(le32(it.size)); write(it) }
        write(tail)
    }.toByteArray()

    companion object {
        private const val PICTURE = "METADATA_BLOCK_PICTURE"

        /** The first is what Brio writes; the others are how other programs spell it. */
        private val NAMES = mapOf(
            TagField.TITLE to listOf("TITLE"),
            TagField.ARTIST to listOf("ARTIST"),
            TagField.ALBUM to listOf("ALBUM"),
            TagField.ALBUM_ARTIST to listOf("ALBUMARTIST", "ALBUM ARTIST", "ALBUM_ARTIST"),
            TagField.DATE to listOf("DATE", "YEAR"),
            TagField.GENRE to listOf("GENRE"),
            TagField.TRACK to listOf("TRACKNUMBER", "TRACK"),
            TagField.TRACK_TOTAL to listOf("TRACKTOTAL", "TOTALTRACKS"),
            TagField.DISC to listOf("DISCNUMBER", "DISC"),
            TagField.DISC_TOTAL to listOf("DISCTOTAL", "TOTALDISCS"),
            TagField.COMPOSER to listOf("COMPOSER"),
            TagField.ISRC to listOf("ISRC"),
            // The last is Brio's own word-timed form, which would speak over what is written here.
            TagField.LYRICS to listOf("LYRICS", "UNSYNCEDLYRICS", "SYNCEDLYRICS", com.music.bitchord.desktop.DesktopEmbeddedLyrics.WORD_LYRICS_FIELD),
        )

        fun empty() = VorbisComments("Brio".toByteArray(), emptyList())

        fun parse(bytes: ByteArray, from: Int = 0): VorbisComments {
            var at = from
            fun piece(): ByteArray {
                val size = bytes.le32(at)
                if (size < 0 || at + 4 + size > bytes.size) throw UnsupportedLayout("its comments are damaged")
                return bytes.copyOfRange(at + 4, at + 4 + size).also { at += 4 + size }
            }
            val vendor = piece()
            val count = bytes.le32(at)
            at += 4
            if (count < 0 || count > bytes.size / 4) throw UnsupportedLayout("its comments are damaged")
            val entries = List(count) { piece() }
            return VorbisComments(vendor, entries, bytes.copyOfRange(at, bytes.size))
        }
    }
}

/** A combined "3/12" becomes its two fields; what is not a number is dropped. */
internal fun MutableMap<TagField, String>.split(one: TagField, all: TagField) {
    val (number, total) = numbers(get(one))
    if (number != null) put(one, number) else remove(one)
    val stated = numbers(get(all)).first ?: total
    if (stated != null) put(all, stated) else remove(all)
}

internal const val FRONT_COVER = 3

/** FLAC's picture block, which Ogg borrows. */
internal class XiphPicture(val kind: Int, val bytes: ByteArray) {
    companion object {
        fun parse(block: ByteArray): XiphPicture {
            var at = 4
            repeat(2) { at += 4 + block.be32(at) }
            at += 16
            val size = block.be32(at)
            require(size >= 0 && at + 4 + size <= block.size)
            return XiphPicture(block.be32(0), block.copyOfRange(at + 4, at + 4 + size))
        }

        fun front(picture: ByteArray): ByteArray = ByteArrayOutputStream().apply {
            val about = CoverInfo.of(picture)
            val type = (about.mime ?: throw UnsupportedLayout("the picture is not a JPEG or PNG")).latin()
            write(be32(FRONT_COVER))
            write(be32(type.size)); write(type)
            write(be32(0))
            write(be32(about.width)); write(be32(about.height))
            write(be32(if (about.mime == "image/png") about.channels * 8 else 24))
            write(be32(0))
            write(be32(picture.size)); write(picture)
        }.toByteArray()
    }
}

internal object FlacTags : TagFormat {
    private class Block(val type: Int, val body: ByteArray)

    /** The blocks before the sound; [source] is left standing at the sound. */
    private fun blocks(source: RandomAccessFile): List<Block> {
        source.seek(4)
        val all = mutableListOf<Block>()
        var total = 0L
        do {
            val head = source.readInt()
            val size = head and 0xFFFFFF
            total += size
            if (total > MAX_TAG || source.filePointer + size > source.length()) throw UnsupportedLayout("its header is damaged")
            all += Block(head ushr 24 and 0x7F, ByteArray(size).also(source::readFully))
        } while (head >= 0)
        if (all.first().type != INFO) throw UnsupportedLayout("its header is damaged")
        return all
    }

    override fun read(source: RandomAccessFile): FileTags {
        val blocks = blocks(source)
        val comments = blocks.firstOrNull { it.type == COMMENTS }?.let { VorbisComments.parse(it.body) }
        val pictures = blocks.filter { it.type == PICTURE }.mapNotNull { runCatching { XiphPicture.parse(it.body) }.getOrNull() }
        return FileTags(comments?.fields().orEmpty(), (pictures.firstOrNull { it.kind == FRONT_COVER } ?: pictures.firstOrNull())?.bytes, blocks.count { it.type == PICTURE })
    }

    override fun write(source: RandomAccessFile, change: TagChange, out: OutputStream) {
        val blocks = blocks(source)
        val sound = source.filePointer
        val comments = (blocks.firstOrNull { it.type == COMMENTS }?.let { VorbisComments.parse(it.body) } ?: VorbisComments.empty()).with(change, picturesHere = false)
        val pictures = blocks.filter { it.type == PICTURE }
        val going = when (change.cover) {
            CoverChange.Keep -> emptyList()
            CoverChange.Remove -> pictures
            // A damaged picture block is no picture either way.
            is CoverChange.Put -> pictures.filter { runCatching { XiphPicture.parse(it.body).kind == FRONT_COVER }.getOrDefault(true) }.ifEmpty { pictures.take(1) }
        }
        val result = blocks.filterNot { it.type == PADDING || it.type == COMMENTS || it in going && it.type == PICTURE }.toMutableList()
        result.add(1, Block(COMMENTS, comments.bytes()))
        (change.cover as? CoverChange.Put)?.let { cover ->
            val before = result.indexOfFirst { it.type == PICTURE }.takeIf { it >= 0 } ?: result.size
            result.add(before, Block(PICTURE, XiphPicture.front(cover.bytes)))
        }
        // A little room, so that other programs can change a word without writing the file again.
        result += Block(PADDING, ByteArray(ROOM))
        out.write("fLaC".latin())
        result.forEachIndexed { index, block ->
            if (block.body.size > 0xFFFFFF) throw UnsupportedLayout("the picture is too large for a FLAC file")
            out.write(be32((if (index == result.lastIndex) 0x80 else 0) or block.type shl 24 or block.body.size))
            out.write(block.body)
        }
        source.seek(sound)
        source.copyTo(out, source.length() - sound)
    }

    override fun aside(source: RandomAccessFile): ByteArray { blocks(source); return source.filePointer.let { source.at(4, small(it - 4)) } }

    override fun restore(source: RandomAccessFile, kept: ByteArray, out: OutputStream) {
        blocks(source)
        val sound = source.filePointer
        out.write("fLaC".latin()); out.write(kept)
        source.seek(sound)
        source.copyTo(out, source.length() - sound)
    }

    override fun sound(source: RandomAccessFile, digest: MessageDigest) {
        val info = blocks(source).first().body
        val from = source.filePointer
        digest.update(info)
        source.digest(from, source.length() - from, digest)
    }

    private const val INFO = 0
    private const val PADDING = 1
    private const val COMMENTS = 4
    private const val PICTURE = 6
    private const val ROOM = 4096
}

/** Opus and Vorbis in Ogg: the comments sit in the second packet, and every page after them is renumbered. */
internal object OggTags : TagFormat {
    private class Page(val head: ByteArray, val body: ByteArray) {
        val flags get() = head[5].toInt()
        val serial get() = head.le32(14)
        val lacing get() = head.copyOfRange(27, head.size)
        val bytes get() = head + body
    }

    private fun page(source: RandomAccessFile): Page? {
        if (source.filePointer == source.length()) return null
        val head = ByteArray(27)
        if (source.length() - source.filePointer < 27) throw UnsupportedLayout("it ends in the middle of a page")
        source.readFully(head)
        if (String(head, 0, 4, Charsets.ISO_8859_1) != "OggS") throw UnsupportedLayout("its pages are damaged")
        val lacing = ByteArray(head[26].toInt() and 0xFF).also(source::readFully)
        return Page(head + lacing, ByteArray(lacing.sumOf { it.toInt() and 0xFF }).also(source::readFully))
    }

    private class Heads(val first: Page, val packets: List<ByteArray>, val opus: Boolean, val pages: Int)

    /** The packets before the sound, which always starts on a page of its own; [source] is left there. */
    private fun heads(source: RandomAccessFile): Heads {
        source.seek(0)
        val first = page(source) ?: throw UnsupportedLayout("it is empty")
        val start = String(first.body, 0, minOf(8, first.body.size), Charsets.ISO_8859_1)
        val opus = start == "OpusHead"
        if (!opus && !start.startsWith("\u0001vorbis")) throw UnsupportedLayout("Brio only writes tags in Ogg files holding Opus or Vorbis")
        val wanted = if (opus) 1 else 2
        val packets = mutableListOf<ByteArray>()
        val open = ByteArrayOutputStream()
        var pages = 1
        while (packets.size < wanted) {
            val page = page(source) ?: throw UnsupportedLayout("its header is not whole")
            if (page.serial != first.serial) throw UnsupportedLayout("it holds more than one stream")
            pages++
            var at = 0
            page.lacing.forEach { lace ->
                val size = lace.toInt() and 0xFF
                open.write(page.body, at, size)
                at += size
                if (size < 255) { packets += open.toByteArray(); open.reset() }
            }
            if (open.size() > MAX_TAG) throw UnsupportedLayout("its header is too large")
        }
        if (packets.size != wanted || open.size() > 0) throw UnsupportedLayout("its sound does not start on a page of its own")
        val mark = if (opus) "OpusTags" else "\u0003vorbis"
        if (!String(packets[0], 0, minOf(mark.length, packets[0].size), Charsets.ISO_8859_1).startsWith(mark)) throw UnsupportedLayout("its comments are not where they belong")
        return Heads(first, packets, opus, pages)
    }

    private fun comments(heads: Heads) = VorbisComments.parse(heads.packets[0], if (heads.opus) 8 else 7)

    override fun read(source: RandomAccessFile): FileTags {
        val comments = comments(heads(source))
        val pictures = comments.pictures()
        return FileTags(comments.fields(), (pictures.firstOrNull { it.kind == FRONT_COVER } ?: pictures.firstOrNull())?.bytes, pictures.size)
    }

    override fun write(source: RandomAccessFile, change: TagChange, out: OutputStream) {
        val heads = heads(source)
        out.write(heads.first.bytes)
        val mark = if (heads.opus) "OpusTags" else "\u0003vorbis"
        val packets = listOf(mark.latin() + comments(heads).with(change, picturesHere = true).bytes()) + heads.packets.drop(1)
        val made = paged(packets, heads.first.serial)
        made.forEach { out.write(it) }
        rest(source, heads.first, 1 + made.size - heads.pages, out)
    }

    /** The pages of sound from where [source] stands, each numbered [moved] further on. */
    private fun rest(source: RandomAccessFile, first: Page, moved: Int, out: OutputStream) {
        var next: Page?
        while (true) {
            next = page(source) ?: break
            if (next.serial != first.serial || next.flags and BEGINS != 0) throw UnsupportedLayout("it holds more than one stream")
            if (moved == 0) { out.write(next.bytes); continue }
            le32(next.head.le32(18) + moved).copyInto(next.head, 18)
            out.write(signed(next.head, next.body))
        }
    }

    override fun aside(source: RandomAccessFile): ByteArray {
        val heads = heads(source)
        val from = heads.first.bytes.size.toLong()
        return be32(heads.pages) + source.at(from, small(source.filePointer - from))
    }

    override fun restore(source: RandomAccessFile, kept: ByteArray, out: OutputStream) {
        val heads = heads(source)
        out.write(heads.first.bytes)
        out.write(kept, 4, kept.size - 4)
        rest(source, heads.first, kept.be32(0) - heads.pages, out)
    }

    /** [packets] laid into pages one after another, as a header is. */
    private fun paged(packets: List<ByteArray>, serial: Int): List<ByteArray> {
        class Lace(val size: Int, val from: ByteArray, val at: Int, val ends: Boolean)
        val laces = packets.flatMap { packet -> List(packet.size / 255 + 1) { Lace(minOf(255, packet.size - it * 255), packet, it * 255, it == packet.size / 255) } }
        var continued = false
        return laces.chunked(255).mapIndexed { index, page ->
            val head = ByteArray(27 + page.size)
            "OggS".latin().copyInto(head)
            head[5] = if (continued) 1 else 0
            // No packet ends on this page: the format marks that with a place of -1.
            if (page.none { it.ends }) head.fill(0xFF.toByte(), 6, 14)
            le32(serial).copyInto(head, 14)
            le32(index + 1).copyInto(head, 18)
            head[26] = page.size.toByte()
            page.forEachIndexed { at, lace -> head[27 + at] = lace.size.toByte() }
            continued = !page.last().ends
            signed(head, ByteArrayOutputStream().also { body -> page.forEach { body.write(it.from, it.at, it.size) } }.toByteArray())
        }
    }

    private fun signed(head: ByteArray, body: ByteArray): ByteArray {
        head.fill(0, 22, 26)
        val whole = head + body
        var sum = 0
        for (byte in whole) sum = (sum shl 8) xor TABLE[(sum ushr 24) xor (byte.toInt() and 0xFF)]
        le32(sum).copyInto(whole, 22)
        return whole
    }

    override fun sound(source: RandomAccessFile, digest: MessageDigest) {
        val heads = heads(source)
        digest.update(heads.first.body)
        heads.packets.drop(1).forEach(digest::update)
        while (true) {
            val page = page(source) ?: break
            // All but its number and its sum, which follow from where it stands.
            digest.update(page.head, 5, 9)
            digest.update(page.lacing)
            digest.update(page.body)
        }
    }

    private const val BEGINS = 2
    private val TABLE = IntArray(256) { index -> (0 until 8).fold(index shl 24) { value, _ -> if (value < 0) (value shl 1) xor 0x04C11DB7 else value shl 1 } }
}
