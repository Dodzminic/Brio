package com.music.bitchord.desktop.metadata

import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.security.MessageDigest

/**
 * An ID3v2 tag, frame by frame. Frames Brio does not know are kept byte for byte. New tags are
 * version 2.3 with UTF-16 words, the kind car units and older players read; a 2.4 tag stays 2.4.
 */
internal class Id3(private val version: Int, private val frames: List<Frame>) {
    class Frame(val id: String, val flags: Int, val body: ByteArray)

    private fun text(id: String): String? = frames.firstOrNull { it.id == id && it.flags and CODED == 0 }?.let { words(it.body) }?.takeIf(String::isNotBlank)

    fun fields(): TagFields = buildMap {
        for ((field, ids) in IDS) if (field != TagField.LYRICS) ids.firstNotNullOfOrNull(::text)?.let { put(field, it) }
        frames.firstNotNullOfOrNull(::lyrics)?.let { put(TagField.LYRICS, it) }
        // Version 2.3 keeps the day apart from the year, as DDMM.
        if (version == 3) get(TagField.DATE)?.let { year ->
            val day = text("TDAT")?.takeIf { it.length == 4 && it.all(Char::isDigit) }
            if (day != null && year.length == 4) put(TagField.DATE, "$year-${day.substring(2)}-${day.substring(0, 2)}")
        }
        get(TagField.GENRE)?.let { put(TagField.GENRE, genreName(it)) }
        val track = numbers(get(TagField.TRACK))
        val disc = numbers(get(TagField.DISC))
        listOf(TagField.TRACK to track, TagField.DISC to disc).forEach { (field, pair) ->
            val all = if (field == TagField.TRACK) TagField.TRACK_TOTAL else TagField.DISC_TOTAL
            pair.first?.let { put(field, it) } ?: remove(field)
            pair.second?.let { put(all, it) }
        }
    }

    /** Untimed lyrics: how they are written, their language, a name for them, then the lines. */
    private fun lyrics(frame: Frame): String? = if (frame.id != "USLT" || frame.flags and CODED != 0) null else runCatching {
        val body = frame.body
        val wide = body[0].toInt() in 1..2
        var at = 4
        if (wide) { while (body[at] != 0.toByte() || body[at + 1] != 0.toByte()) at += 2; at += 2 } else { while (body[at] != 0.toByte()) at++; at++ }
        TagChange.cleanLyrics(String(body, at, body.size - at, charset(body[0])).trim('\uFEFF', '\u0000'))
    }.getOrNull()

    private class Picture(val kind: Int, val bytes: ByteArray)

    private fun picture(frame: Frame): Picture? = runCatching {
        val body = frame.body
        var at = 1
        while (body[at] != 0.toByte()) at++
        val kind = body[at + 1].toInt() and 0xFF
        at += 2
        if (body[0].toInt() in 1..2) { while (body[at] != 0.toByte() || body[at + 1] != 0.toByte()) at += 2; at += 2 }
        else { while (body[at] != 0.toByte()) at++; at++ }
        Picture(kind, body.copyOfRange(at, body.size))
    }.getOrNull()

    fun tags(): FileTags {
        val all = frames.filter { it.id == "APIC" }
        val read = all.filter { it.flags and CODED == 0 }.mapNotNull(::picture)
        return FileTags(fields(), (read.firstOrNull { it.kind == FRONT_COVER } ?: read.firstOrNull())?.bytes, all.size)
    }

    fun with(change: TagChange): Id3 {
        val now = fields()
        val then = change.on(now)
        var kept = frames
        val added = mutableListOf<Frame>()
        fun put(id: String, value: String?) { if (value != null) added += Frame(id, 0, byteArrayOf(1) + value.toByteArray(Charsets.UTF_16)) }
        for (field in change.fields.keys) when (field) {
            TagField.TRACK, TagField.TRACK_TOTAL, TagField.DISC, TagField.DISC_TOTAL -> Unit
            TagField.DATE -> {
                kept = kept.filterNot { it.id in setOf("TYER", "TDAT", "TDRC", "TIME") }
                val date = then[field] ?: continue
                if (version == 4) put("TDRC", date) else {
                    put("TYER", date.take(4))
                    Regex("""\d{4}-(\d\d)-(\d\d)""").matchEntire(date)?.let { put("TDAT", it.groupValues[2] + it.groupValues[1]) }
                }
            }
            TagField.LYRICS -> {
                kept = kept.filterNot { it.id == "USLT" }
                then[field]?.let { added += Frame("USLT", 0, byteArrayOf(1) + "und".latin() + "".toByteArray(Charsets.UTF_16) + byteArrayOf(0xFE.toByte(), 0xFF.toByte(), 0, 0) + it.toByteArray(Charsets.UTF_16)) }
            }
            else -> {
                val ids = IDS.getValue(field)
                kept = kept.filterNot { it.id in ids }
                put(ids.first(), then[field])
            }
        }
        for ((one, all) in listOf(TagField.TRACK to TagField.TRACK_TOTAL, TagField.DISC to TagField.DISC_TOTAL)) {
            if (one !in change.fields && all !in change.fields) continue
            val id = IDS.getValue(one).first()
            kept = kept.filterNot { it.id == id }
            // A total alone has nowhere to go in this format.
            then[one]?.let { put(id, it + (then[all]?.let { total -> "/$total" } ?: "")) }
        }
        if (change.cover != CoverChange.Keep) {
            val pictures = kept.filter { it.id == "APIC" }
            val front = pictures.filter { (picture(it)?.kind ?: FRONT_COVER) == FRONT_COVER }.ifEmpty { pictures.take(1) }
            val going = if (change.cover == CoverChange.Remove) pictures else front
            kept = kept.filterNot { it in going }
            (change.cover as? CoverChange.Put)?.let {
                val type = (CoverInfo.of(it.bytes).mime ?: throw UnsupportedLayout("the picture is not a JPEG or PNG")).latin()
                added += Frame("APIC", 0, byteArrayOf(0) + type + byteArrayOf(0, FRONT_COVER.toByte(), 0) + it.bytes)
            }
        }
        return Id3(version, kept + added)
    }

    fun bytes(room: Int = 2048): ByteArray {
        val body = ByteArrayOutputStream()
        frames.forEach { frame ->
            body.write(frame.id.latin())
            body.write(if (version == 4) sevens(frame.body.size) else be32(frame.body.size))
            body.write(frame.flags ushr 8); body.write(frame.flags)
            body.write(frame.body)
        }
        body.write(ByteArray(room))
        if (body.size() >= 1 shl 28) throw UnsupportedLayout("the picture is too large for its tag")
        return "ID3".latin() + byteArrayOf(version.toByte(), 0, 0) + sevens(body.size()) + body.toByteArray()
    }

    companion object {
        /** Frame flags, either version, that say its body is not plain: squeezed, locked, grouped or escaped. */
        private const val CODED = 0x00FF

        private val IDS = mapOf(
            TagField.TITLE to listOf("TIT2"),
            TagField.ARTIST to listOf("TPE1"),
            TagField.ALBUM to listOf("TALB"),
            TagField.ALBUM_ARTIST to listOf("TPE2"),
            TagField.DATE to listOf("TDRC", "TYER"),
            TagField.GENRE to listOf("TCON"),
            TagField.TRACK to listOf("TRCK"),
            TagField.DISC to listOf("TPOS"),
            TagField.COMPOSER to listOf("TCOM"),
            TagField.ISRC to listOf("TSRC"),
            TagField.LYRICS to listOf("USLT"),
        )

        /** Version 2.2's three-letter names, as 2.3 calls them. */
        private val OLD = mapOf(
            "TT1" to "TIT1", "TT2" to "TIT2", "TT3" to "TIT3", "TP1" to "TPE1", "TP2" to "TPE2", "TP3" to "TPE3", "TP4" to "TPE4",
            "TAL" to "TALB", "TYE" to "TYER", "TDA" to "TDAT", "TIM" to "TIME", "TRK" to "TRCK", "TPA" to "TPOS", "TCO" to "TCON", "TCM" to "TCOM",
            "TRC" to "TSRC", "TEN" to "TENC", "TSS" to "TSSE", "TBP" to "TBPM", "TCP" to "TCMP", "TCR" to "TCOP", "TPB" to "TPUB", "TLA" to "TLAN",
            "TLE" to "TLEN", "TOA" to "TOPE", "TOT" to "TOAL", "TOR" to "TORY", "TKE" to "TKEY", "TXT" to "TEXT", "TXX" to "TXXX", "TS2" to "TSO2",
            "TSA" to "TSOA", "TSP" to "TSOP", "TST" to "TSOT", "TSC" to "TSOC", "COM" to "COMM", "ULT" to "USLT", "UFI" to "UFID", "WXX" to "WXXX",
        )

        fun empty() = Id3(3, emptyList())

        private fun sevens(value: Int) = ByteArray(4) { (value ushr 7 * (3 - it) and 0x7F).toByte() }
        private fun ByteArray.sevens(at: Int) = (0..3).fold(0) { all, i -> all shl 7 or (this[at + i].toInt() and 0x7F) }

        /** The whole length of the tag at [from], header and footer included; 0 when there is none. */
        fun length(source: RandomAccessFile, from: Long = 0): Long {
            val head = source.at(from, 10)
            if (head.size < 10 || String(head, 0, 3, Charsets.ISO_8859_1) != "ID3") return 0
            return 10L + head.sevens(6) + if (head[3].toInt() == 4 && head[5].toInt() and 0x10 != 0) 10 else 0
        }

        fun read(source: RandomAccessFile, from: Long = 0): Id3? {
            val whole = length(source, from)
            if (whole == 0L) return null
            if (whole > MAX_TAG || from + whole > source.length()) throw UnsupportedLayout("its tag is damaged")
            return parse(source.at(from, whole.toInt()))
        }

        fun parse(tag: ByteArray): Id3 {
            val version = tag[3].toInt()
            val flags = tag[5].toInt()
            if (version !in 2..4 || version == 2 && flags and 0x40 != 0) throw UnsupportedLayout("its tag is of a kind Brio does not know")
            var body = tag.copyOfRange(10, minOf(tag.size, 10 + tag.sevens(6)))
            if (flags and 0x80 != 0 && version < 4) body = plain(body)
            var at = 0
            // The extended header holds only checks on the tag as it was.
            if (flags and 0x40 != 0) at = if (version == 4) body.sevens(0) else body.be32(0) + 4
            val names = if (version == 2) 3 else 4
            val head = if (version == 2) 6 else 10
            val frames = mutableListOf<Frame>()
            while (at + head <= body.size && body[at] != 0.toByte()) {
                val id = String(body, at, names, Charsets.ISO_8859_1)
                if (!id.all { it in 'A'..'Z' || it in '0'..'9' }) throw UnsupportedLayout("its tag is damaged")
                var size = when (version) {
                    2 -> body.be32(at + 2) and 0xFFFFFF
                    3 -> body.be32(at + 4)
                    else -> body.sevens(at + 4)
                }
                // Some programs write 2.4 sizes the 2.3 way; the frame after it tells which was meant.
                if (version == 4 && !lands(body, at + head + size)) body.be32(at + 4).let { if (it > 0 && lands(body, at + head + it)) size = it }
                if (size < 0 || at + head + size > body.size) throw UnsupportedLayout("its tag is damaged")
                val content = body.copyOfRange(at + head, at + head + size)
                val marks = if (version == 2) 0 else (body[at + 8].toInt() and 0xFF shl 8) or (body[at + 9].toInt() and 0xFF)
                frames += when {
                    version != 2 -> if (version == 4 && marks and 0xFF == 0x02) Frame(id, marks and 0xFF00, plain(content))
                        // Escaped and with its length stated in front: both are only wrapping.
                        else if (version == 4 && marks and 0xFF == 0x03 && size >= 4) Frame(id, marks and 0xFF00, plain(content.copyOfRange(4, size)))
                        else if (version == 4 && marks and 0xFF == 0x01 && size >= 4) Frame(id, marks and 0xFF00, content.copyOfRange(4, size))
                        else Frame(id, marks, content)
                    id == "PIC" -> {
                        val type = when (String(content, 1, 3, Charsets.ISO_8859_1).uppercase()) { "PNG" -> "image/png"; else -> "image/jpeg" }
                        Frame("APIC", 0, byteArrayOf(content[0]) + type.latin() + 0 + content.copyOfRange(4, content.size))
                    }
                    else -> Frame(OLD[id] ?: throw UnsupportedLayout("its old tag has a part ($id) Brio cannot carry over"), 0, content)
                }
                at += head + size
            }
            return Id3(if (version == 2) 3 else version, frames)
        }

        private fun lands(body: ByteArray, at: Int): Boolean = at == body.size ||
            at in 0 until body.size && (body[at] == 0.toByte() || at + 4 <= body.size && (at until at + 4).all { body[it].toInt().toChar().let { c -> c in 'A'..'Z' || c in '0'..'9' } })

        /** Takes out the zero put after every FF so that old players would not mistake it for sound. */
        private fun plain(bytes: ByteArray): ByteArray = ByteArrayOutputStream(bytes.size).apply {
            var at = 0
            while (at < bytes.size) {
                write(bytes[at].toInt())
                if (bytes[at] == 0xFF.toByte() && at + 1 < bytes.size && bytes[at + 1] == 0.toByte()) at++
                at++
            }
        }.toByteArray()

        private fun charset(mark: Byte) = when (mark.toInt()) { 1 -> Charsets.UTF_16; 2 -> Charsets.UTF_16BE; 3 -> Charsets.UTF_8; else -> Charsets.ISO_8859_1 }

        private fun words(body: ByteArray): String {
            if (body.isEmpty()) return ""
            return String(body, 1, body.size - 1, charset(body[0])).split('\u0000').map { it.trim('\uFEFF', ' ') }.filter(String::isNotEmpty).joinToString(", ")
        }

        /** "(17)" and "17" are old ways of saying "Rock". */
        fun genreName(value: String): String {
            val number = Regex("""\(?(\d{1,3})\)?""").matchEntire(value.trim())?.groupValues?.get(1)?.toInt() ?: return value.replace(Regex("""^\(\d{1,3}\)(?=.)"""), "")
            return GENRES.getOrNull(number) ?: value
        }

        val GENRES = (
            "Blues,Classic Rock,Country,Dance,Disco,Funk,Grunge,Hip-Hop,Jazz,Metal,New Age,Oldies,Other,Pop,R&B,Rap,Reggae,Rock,Techno,Industrial," +
                "Alternative,Ska,Death Metal,Pranks,Soundtrack,Euro-Techno,Ambient,Trip-Hop,Vocal,Jazz+Funk,Fusion,Trance,Classical,Instrumental,Acid,House," +
                "Game,Sound Clip,Gospel,Noise,Alternative Rock,Bass,Soul,Punk,Space,Meditative,Instrumental Pop,Instrumental Rock,Ethnic,Gothic,Darkwave," +
                "Techno-Industrial,Electronic,Pop-Folk,Eurodance,Dream,Southern Rock,Comedy,Cult,Gangsta,Top 40,Christian Rap,Pop/Funk,Jungle,Native American," +
                "Cabaret,New Wave,Psychedelic,Rave,Showtunes,Trailer,Lo-Fi,Tribal,Acid Punk,Acid Jazz,Polka,Retro,Musical,Rock & Roll,Hard Rock"
            ).split(',')
    }
}

/** The tag stands in front; the sound after it is not moved in relation to anything. */
internal object Mp3Tags : TagFormat {
    override fun read(source: RandomAccessFile): FileTags = Id3.read(source)?.tags() ?: FileTags(emptyMap(), null, 0)

    override fun write(source: RandomAccessFile, change: TagChange, out: OutputStream) {
        val from = Id3.length(source)
        out.write((Id3.read(source) ?: Id3.empty()).with(change).bytes())
        source.seek(from)
        source.copyTo(out, source.length() - from)
    }

    override fun aside(source: RandomAccessFile) = source.at(0, Id3.length(source).let(::small))

    override fun restore(source: RandomAccessFile, kept: ByteArray, out: OutputStream) {
        val from = Id3.length(source)
        out.write(kept)
        source.seek(from)
        source.copyTo(out, source.length() - from)
    }

    override fun sound(source: RandomAccessFile, digest: MessageDigest) {
        val from = Id3.length(source)
        source.digest(from, source.length() - from, digest)
    }
}

/** What WAV and AIFF share: a row of named pieces, one of which can be an ID3 tag. */
internal abstract class ChunkTags(private val outer: String, private val id: String, private val little: Boolean, private val sounding: Set<String>) : TagFormat {
    protected class Chunk(val id: String, val at: Long, val size: Long)

    private fun number(bytes: ByteArray, at: Int): Long = (if (little) bytes.le32(at) else bytes.be32(at)).toLong() and 0xFFFFFFFFL
    private fun number(value: Long): ByteArray = if (little) le32(value.toInt()) else be32(value.toInt())

    protected fun chunks(source: RandomAccessFile): List<Chunk> = buildList {
        val end = minOf(source.length(), 8 + number(source.at(0, 12), 4))
        var at = 12L
        while (at + 8 <= end) {
            val head = source.at(at, 8)
            val size = number(head, 4)
            if (at + 8 + size > source.length()) throw UnsupportedLayout("its pieces do not add up")
            add(Chunk(String(head, 0, 4, Charsets.ISO_8859_1), at, size))
            at += 8 + size + size % 2
        }
        if (none { it.id in sounding }) throw UnsupportedLayout("no sound was found in it")
    }

    private fun Chunk.isTag() = id.equals(this@ChunkTags.id, ignoreCase = true)

    protected open fun older(source: RandomAccessFile, chunks: List<Chunk>): TagFields = emptyMap()
    /** A piece as it should be after [change], or null to leave it out. */
    protected open fun changed(source: RandomAccessFile, chunk: Chunk, change: TagChange): ByteArray? = null
    protected open fun isOlder(source: RandomAccessFile, chunk: Chunk) = false

    override fun read(source: RandomAccessFile): FileTags {
        val chunks = chunks(source)
        val tag = chunks.firstOrNull { it.isTag() }?.let { Id3.read(source, it.at + 8) }?.tags()
        return FileTags(older(source, chunks) + tag?.fields.orEmpty(), tag?.cover, tag?.pictures ?: 0)
    }

    override fun write(source: RandomAccessFile, change: TagChange, out: OutputStream) {
        val chunks = chunks(source)
        val tag = (chunks.firstOrNull { it.isTag() }?.let { Id3.read(source, it.at + 8) } ?: Id3.empty()).with(change).bytes(0)
        val kept = chunks.filterNot { it.isTag() }
        val remade = kept.filter { change.fields.isNotEmpty() && isOlder(source, it) }.associateWith { changed(source, it, change) }
        fun sized(size: Long) = 8 + size + size % 2
        val total = 4 + kept.sumOf { if (it in remade) remade[it]?.let { made -> sized(made.size.toLong()) } ?: 0L else sized(it.size) } + sized(tag.size.toLong())
        if (total > 0xFFFFFFF0L) throw UnsupportedLayout("it is too large to hold any more")
        fun piece(id: String, body: ByteArray) {
            out.write(id.latin()); out.write(number(body.size.toLong())); out.write(body)
            if (body.size % 2 == 1) out.write(0)
        }
        out.write(outer.latin()); out.write(number(total)); out.write(source.at(8, 4))
        kept.forEach { chunk ->
            if (chunk in remade) { remade[chunk]?.let { piece(chunk.id, it) }; return@forEach }
            source.seek(chunk.at)
            source.copyTo(out, 8 + chunk.size)
            if (chunk.size % 2 == 1L) out.write(0)
        }
        piece(id, tag)
    }

    /** The file as a list: words that are given as they were, and places where the next untouched piece goes. */
    override fun aside(source: RandomAccessFile): ByteArray = ByteArrayOutputStream().apply {
        fun words(from: Long, to: Long) { val size = small(to - from); write(be32(size)); write(source.at(from, size)); small(size().toLong()) }
        var from = 0L
        chunks(source).filterNot { it.isTag() || isOlder(source, it) }.forEach { chunk ->
            words(from, chunk.at)
            from = chunk.at + 8 + chunk.size
        }
        words(from, source.length())
    }.toByteArray()

    override fun restore(source: RandomAccessFile, kept: ByteArray, out: OutputStream) {
        var at = 0
        fun words() { val size = kept.be32(at); out.write(kept, at + 4, size); at += 4 + size }
        chunks(source).filterNot { it.isTag() || isOlder(source, it) }.forEach { chunk ->
            words()
            source.seek(chunk.at)
            source.copyTo(out, 8 + chunk.size)
        }
        words()
    }

    override fun sound(source: RandomAccessFile, digest: MessageDigest) = chunks(source).filter { it.id in sounding }.forEach {
        digest.update(it.id.latin())
        source.digest(it.at + 8, it.size, digest)
    }
}

internal object WavTags : ChunkTags("RIFF", "id3 ", little = true, sounding = setOf("fmt ", "data", "fact")) {
    private val INFO = mapOf(
        "INAM" to TagField.TITLE, "IART" to TagField.ARTIST, "IPRD" to TagField.ALBUM, "ICRD" to TagField.DATE,
        "IGNR" to TagField.GENRE, "IPRT" to TagField.TRACK, "ITRK" to TagField.TRACK, "IMUS" to TagField.COMPOSER, "ISRC" to null,
    )

    override fun isOlder(source: RandomAccessFile, chunk: Chunk) = chunk.id == "LIST" && String(source.at(chunk.at + 8, 4), Charsets.ISO_8859_1) == "INFO"

    private fun entries(source: RandomAccessFile, chunk: Chunk): List<Pair<String, ByteArray>> {
        if (chunk.size > MAX_TAG) throw UnsupportedLayout("its notes are damaged")
        val body = source.at(chunk.at + 12, (chunk.size - 4).toInt())
        return buildList {
            var at = 0
            while (at + 8 <= body.size) {
                val size = body.le32(at + 4)
                if (size < 0 || at + 8 + size > body.size) throw UnsupportedLayout("its notes are damaged")
                add(String(body, at, 4, Charsets.ISO_8859_1) to body.copyOfRange(at + 8, at + 8 + size))
                at += 8 + size + size % 2
            }
        }
    }

    override fun older(source: RandomAccessFile, chunks: List<Chunk>): TagFields = buildMap {
        chunks.filter { isOlder(source, it) }.flatMap { entries(source, it) }.forEach { (id, value) ->
            val field = INFO[id] ?: return@forEach
            String(value, Charsets.UTF_8).substringBefore('\u0000').trim().takeIf(String::isNotEmpty)?.let { putIfAbsent(field, it) }
        }
        split(TagField.TRACK, TagField.TRACK_TOTAL)
    }

    /** The notes that say the same as a changed field go: the new words are in the tag, and two answers would disagree. */
    override fun changed(source: RandomAccessFile, chunk: Chunk, change: TagChange): ByteArray? {
        val kept = entries(source, chunk).filterNot { (id, _) -> INFO[id]?.let { it in change.fields } == true }
        if (kept.isEmpty()) return null
        return ByteArrayOutputStream().apply {
            write("INFO".latin())
            kept.forEach { (id, value) -> write(id.latin()); write(le32(value.size)); write(value); if (value.size % 2 == 1) write(0) }
        }.toByteArray()
    }
}

internal object AiffTags : ChunkTags("FORM", "ID3 ", little = false, sounding = setOf("COMM", "SSND", "FVER"))

/** DSF states where its tag begins; the tag is the last thing in the file. */
internal object DsfTags : TagFormat {
    private fun RandomAccessFile.le64(at: Long): Long = java.lang.Long.reverseBytes(at(at, 8).let { java.nio.ByteBuffer.wrap(it).long })

    /** Where the sound ends and the tag, if there is one, begins. */
    private fun end(source: RandomAccessFile): Long {
        if (source.length() < 92 || source.le64(4) != 28L) throw UnsupportedLayout("its header is damaged")
        val tag = source.le64(20)
        if (tag == 0L) return source.length()
        if (tag < 92 || tag > source.length()) throw UnsupportedLayout("its header is damaged")
        return tag
    }

    override fun read(source: RandomAccessFile): FileTags = Id3.read(source, end(source))?.tags() ?: FileTags(emptyMap(), null, 0)

    override fun write(source: RandomAccessFile, change: TagChange, out: OutputStream) {
        val end = end(source)
        val tag = (Id3.read(source, end) ?: Id3.empty()).with(change).bytes(0)
        fun le64(value: Long) = java.nio.ByteBuffer.allocate(8).putLong(java.lang.Long.reverseBytes(value)).array()
        out.write(source.at(0, 12)); out.write(le64(end + tag.size)); out.write(le64(end))
        source.seek(28)
        source.copyTo(out, end - 28)
        out.write(tag)
    }

    override fun aside(source: RandomAccessFile): ByteArray = end(source).let { source.at(0, 28) + source.at(it, small(source.length() - it)) }

    override fun restore(source: RandomAccessFile, kept: ByteArray, out: OutputStream) {
        val end = end(source)
        out.write(kept, 0, 28)
        source.seek(28)
        source.copyTo(out, end - 28)
        out.write(kept, 28, kept.size - 28)
    }

    override fun sound(source: RandomAccessFile, digest: MessageDigest) {
        val end = end(source)
        source.digest(28, end - 28, digest)
    }
}

/** WavPack ends with an APE tag, and perhaps an old ID3v1 after it. */
internal object WavPackTags : TagFormat {
    private class Item(val key: String, val flags: Int, val value: ByteArray)
    private class Tail(val soundEnd: Long, val items: List<Item>, val after: ByteArray)

    private val KEYS = mapOf(
        TagField.TITLE to listOf("Title"), TagField.ARTIST to listOf("Artist"), TagField.ALBUM to listOf("Album"),
        TagField.ALBUM_ARTIST to listOf("Album Artist", "AlbumArtist"), TagField.DATE to listOf("Year", "Date"), TagField.GENRE to listOf("Genre"),
        TagField.TRACK to listOf("Track"), TagField.DISC to listOf("Disc", "Disk"), TagField.COMPOSER to listOf("Composer"), TagField.ISRC to listOf("ISRC"),
        TagField.LYRICS to listOf("Lyrics", "Unsynced lyrics"),
    )
    private const val COVER = "Cover Art (Front)"

    private fun tail(source: RandomAccessFile): Tail {
        val length = source.length()
        val old = source.at(length - 128, 128).takeIf { it.size == 128 && String(it, 0, 3, Charsets.ISO_8859_1) == "TAG" } ?: ByteArray(0)
        val end = length - old.size
        val foot = source.at(end - 32, 32)
        if (foot.size < 32 || String(foot, 0, 8, Charsets.ISO_8859_1) != "APETAGEX") return Tail(end, emptyList(), old)
        val size = foot.le32(12)
        val count = foot.le32(16)
        val header = if (foot.le32(20) < 0) 32 else 0
        if (size < 32 || size > MAX_TAG || end - size - header < 0) throw UnsupportedLayout("its tag is damaged")
        val body = source.at(end - size, size - 32)
        val items = mutableListOf<Item>()
        var at = 0
        repeat(count) {
            val bytes = body.le32(at)
            val name = (at + 8 until body.size).first { body[it] == 0.toByte() }
            if (bytes < 0 || name + 1 + bytes > body.size) throw UnsupportedLayout("its tag is damaged")
            items += Item(String(body, at + 8, name - at - 8, Charsets.ISO_8859_1), body.le32(at + 4), body.copyOfRange(name + 1, name + 1 + bytes))
            at = name + 1 + bytes
        }
        return Tail(end - size - header, items, old)
    }

    private fun fields(items: List<Item>): TagFields = buildMap {
        for ((field, keys) in KEYS) keys.firstNotNullOfOrNull { key -> items.firstOrNull { it.key.equals(key, true) && it.flags and 6 == 0 } }
            ?.let { String(it.value, Charsets.UTF_8).split('\u0000').joinToString(", ").trim() }?.takeIf(String::isNotEmpty)?.let { put(field, it) }
        split(TagField.TRACK, TagField.TRACK_TOTAL)
        split(TagField.DISC, TagField.DISC_TOTAL)
    }

    override fun read(source: RandomAccessFile): FileTags {
        val items = tail(source).items
        val pictures = items.filter { it.key.startsWith("Cover Art", true) }
        val cover = (pictures.firstOrNull { it.key.equals(COVER, true) } ?: pictures.firstOrNull())?.value
        return FileTags(fields(items), cover?.let { bytes -> bytes.copyOfRange(bytes.indexOf(0) + 1, bytes.size) }, pictures.size)
    }

    override fun write(source: RandomAccessFile, change: TagChange, out: OutputStream) {
        val tail = tail(source)
        val then = change.on(fields(tail.items))
        var items = tail.items
        val added = mutableListOf<Item>()
        for ((field, keys) in KEYS) {
            val all = when (field) { TagField.TRACK -> TagField.TRACK_TOTAL; TagField.DISC -> TagField.DISC_TOTAL; else -> null }
            if (field !in change.fields && (all == null || all !in change.fields)) continue
            items = items.filterNot { item -> keys.any { it.equals(item.key, true) } }
            val value = then[field] ?: continue
            added += Item(keys.first(), 0, (value + (all?.let(then::get)?.let { "/$it" } ?: "")).toByteArray(Charsets.UTF_8))
        }
        if (change.cover != CoverChange.Keep) {
            items = items.filterNot { if (change.cover == CoverChange.Remove) it.key.startsWith("Cover Art", true) else it.key.equals(COVER, true) }
            (change.cover as? CoverChange.Put)?.let {
                val name = if (CoverInfo.of(it.bytes).mime == "image/png") "cover.png" else "cover.jpg"
                added += Item(COVER, 2, name.latin() + 0 + it.bytes)
            }
        }
        items = items + added
        val body = ByteArrayOutputStream()
        items.forEach { body.write(le32(it.value.size)); body.write(le32(it.flags)); body.write(it.key.latin()); body.write(0); body.write(it.value) }
        fun mark(flags: Int) = "APETAGEX".latin() + le32(2000) + le32(body.size() + 32) + le32(items.size) + le32(flags) + ByteArray(8)
        source.seek(0)
        source.copyTo(out, tail.soundEnd)
        out.write(mark((1 shl 31) or (1 shl 29))); body.writeTo(out); out.write(mark(1 shl 31)); out.write(tail.after)
    }

    override fun aside(source: RandomAccessFile): ByteArray = tail(source).soundEnd.let { source.at(it, small(source.length() - it)) }

    override fun restore(source: RandomAccessFile, kept: ByteArray, out: OutputStream) {
        val end = tail(source).soundEnd
        source.seek(0)
        source.copyTo(out, end)
        out.write(kept)
    }

    override fun sound(source: RandomAccessFile, digest: MessageDigest) = source.digest(0, tail(source).soundEnd, digest)
}
