package com.music.bitchord.desktop.metadata

import com.music.bitchord.desktop.DesktopManifestDownload.Mp4
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.security.MessageDigest

/** The iTunes-style list inside an MP4's index. The index may grow, so every place it states moves with it. */
internal object Mp4Tags : TagFormat {
    private class Part(val type: String, val at: Long, val size: Long, val head: Int)
    private class Item(val name: String, val bytes: ByteArray)

    private val NAMES = mapOf(
        TagField.TITLE to "\u00A9nam", TagField.ARTIST to "\u00A9ART", TagField.ALBUM to "\u00A9alb", TagField.ALBUM_ARTIST to "aART",
        TagField.DATE to "\u00A9day", TagField.GENRE to "\u00A9gen", TagField.COMPOSER to "\u00A9wrt",
        TagField.LYRICS to "\u00A9lyr",
    )

    private fun parts(source: RandomAccessFile): List<Part> = buildList {
        var at = 0L
        val length = source.length()
        while (at + 8 <= length) {
            val bytes = source.at(at, 16)
            var size = bytes.be32(0).toLong() and 0xFFFFFFFFL
            val wide = size == 1L
            if (wide) size = ByteBuffer.wrap(bytes).getLong(8) else if (size == 0L) size = length - at
            if (size < 8 || at + size > length) throw UnsupportedLayout("its parts do not add up")
            add(Part(String(bytes, 4, 4, Charsets.ISO_8859_1), at, size, if (wide) 16 else 8))
            at += size
        }
    }

    private fun index(source: RandomAccessFile, parts: List<Part>): ByteArray {
        val moov = parts.singleOrNull { it.type == "moov" } ?: throw UnsupportedLayout("its index is missing")
        if (moov.size > MAX_TAG || moov.head != 8) throw UnsupportedLayout("its index is too large")
        return source.at(moov.at, moov.size.toInt())
    }

    private fun list(moov: ByteArray): Triple<Mp4.Box?, Mp4.Box?, Mp4.Box?> {
        val user = Mp4.boxes(moov, 8).firstOrNull { it.type == "udta" }
        val meta = user?.let { Mp4.child(moov, it, "meta") }
        val items = meta?.let { box -> Mp4.boxes(moov, box.content + 4, box.end).firstOrNull { it.type == "ilst" } }
        return Triple(user, meta, items)
    }

    private fun items(moov: ByteArray): List<Item> = list(moov).third?.let { list ->
        Mp4.boxes(moov, list.content, list.end).map { Item(it.type, moov.copyOfRange(it.offset, it.end)) }
    }.orEmpty()

    private fun Item.data(): List<ByteArray> = Mp4.boxes(bytes, 8).filter { it.type == "data" && it.size >= it.headerLen + 8 }.map { bytes.copyOfRange(it.content + 8, it.end) }
    private fun Item.isNamed(what: String) = name == "----" && Mp4.boxes(bytes, 8).firstOrNull { it.type == "name" }?.let { String(bytes, it.content + 4, it.end - it.content - 4) }.equals(what, true)
    private fun Item.isIsrc() = isNamed("ISRC")

    private fun fields(items: List<Item>): TagFields = buildMap {
        fun words(item: Item?) = item?.data()?.map { String(it, Charsets.UTF_8).trim() }?.filter(String::isNotEmpty)?.joinToString(", ")?.takeIf(String::isNotEmpty)
        for ((field, name) in NAMES) words(items.firstOrNull { it.name == name })?.let { put(field, it) }
        if (TagField.GENRE !in this) items.firstOrNull { it.name == "gnre" }?.data()?.firstOrNull()?.takeIf { it.size >= 2 }?.let { data ->
            Id3.GENRES.getOrNull((data[1].toInt() and 0xFF) - 1)?.let { put(TagField.GENRE, it) }
        }
        fun pair(name: String, one: TagField, all: TagField) {
            val data = items.firstOrNull { it.name == name }?.data()?.firstOrNull()?.takeIf { it.size >= 6 } ?: return
            fun short(at: Int) = (data[at].toInt() and 0xFF shl 8) or (data[at + 1].toInt() and 0xFF)
            if (short(2) > 0) put(one, short(2).toString())
            if (short(4) > 0) put(all, short(4).toString())
        }
        pair("trkn", TagField.TRACK, TagField.TRACK_TOTAL)
        pair("disk", TagField.DISC, TagField.DISC_TOTAL)
        words(items.firstOrNull { it.isIsrc() })?.let { put(TagField.ISRC, it) }
    }

    override fun read(source: RandomAccessFile): FileTags {
        val items = items(index(source, parts(source)))
        val pictures = items.firstOrNull { it.name == "covr" }?.data().orEmpty()
        return FileTags(fields(items), pictures.firstOrNull(), pictures.size)
    }

    override fun write(source: RandomAccessFile, change: TagChange, out: OutputStream) {
        val parts = parts(source)
        val old = index(source, parts)
        val moov = parts.single { it.type == "moov" }
        // These state places in the file outright, or sit before what is about to grow.
        if (parts.any { it.type == "mfra" || it.type == "sidx" && it.at < moov.at }) throw UnsupportedLayout("it is a kind of stream Brio does not rewrite")
        if (parts.any { it.type == "moof" && it.size <= MAX_TAG && placesOutright(source.at(it.at, it.size.toInt())) }) throw UnsupportedLayout("it is a kind of stream Brio does not rewrite")
        val children = Mp4.boxes(old, 8)
        if (children.isEmpty() || children.last().end != old.size || children.any { it.headerLen != 8 }) throw UnsupportedLayout("its index is damaged")
        val (user, meta, _) = list(old)
        // QuickTime writes this box without the version Brio counts on.
        if (meta != null && Mp4.boxes(old, meta.content + 4, meta.end).none { it.type == "hdlr" }) throw UnsupportedLayout("its tags are kept in a way Brio does not know")

        val list = box("ilst", changed(items(old), change))
        val made = if (meta == null) box("meta", ByteArray(4) + HANDLER + list) else {
            val beside = Mp4.boxes(old, meta.content + 4, meta.end).filter { it.type != "ilst" && it.type != "free" }
            box("meta", old.copyOfRange(meta.content, meta.content + 4) + beside.fold(ByteArray(0)) { all, it -> all + old.copyOfRange(it.offset, it.end) } + list)
        }
        val body = ByteArrayOutputStream()
        children.filter { it !== user && it.offset != user?.offset }.forEach { body.write(old, it.offset, it.size) }
        val kept = ByteArrayOutputStream()
        user?.let { box -> Mp4.boxes(old, box.content, box.end).filter { it.type != "meta" }.forEach { kept.write(old, it.offset, it.size) } }
        body.write(box("udta", kept.toByteArray() + made))
        val index = box("moov", body.toByteArray())
        shiftChunks(index, moov.at, index.size - old.size)
        parts.forEach { part ->
            if (part === moov) out.write(index) else {
                source.seek(part.at)
                source.copyTo(out, part.size)
            }
        }
    }

    private fun changed(items: List<Item>, change: TagChange): ByteArray {
        val then = change.on(fields(items))
        var kept = items
        val added = ByteArrayOutputStream()
        fun item(name: String, kind: Int, value: ByteArray) = added.write(box(name, box("data", be32(kind) + be32(0) + value)))
        for ((field, name) in NAMES) if (field in change.fields) {
            kept = kept.filterNot { it.name == name || field == TagField.GENRE && it.name == "gnre" || field == TagField.LYRICS && it.isNamed(com.music.bitchord.desktop.DesktopEmbeddedLyrics.WORD_LYRICS_FIELD) }
            then[field]?.let { item(name, WORDS, it.toByteArray(Charsets.UTF_8)) }
        }
        for ((name, one, all) in listOf(Triple("trkn", TagField.TRACK, TagField.TRACK_TOTAL), Triple("disk", TagField.DISC, TagField.DISC_TOTAL))) {
            if (one !in change.fields && all !in change.fields) continue
            kept = kept.filterNot { it.name == name }
            fun short(field: TagField) = (then[field]?.toIntOrNull()?.coerceIn(0, 65_535) ?: 0).let { byteArrayOf((it shr 8).toByte(), it.toByte()) }
            if (then[one] != null || then[all] != null) item(name, 0, ByteArray(2) + short(one) + short(all) + if (name == "trkn") ByteArray(2) else ByteArray(0))
        }
        if (TagField.ISRC in change.fields) {
            kept = kept.filterNot { it.isIsrc() }
            then[TagField.ISRC]?.let {
                added.write(box("----", box("mean", ByteArray(4) + "com.apple.iTunes".latin()) + box("name", ByteArray(4) + "ISRC".latin()) + box("data", be32(WORDS) + be32(0) + it.toByteArray(Charsets.UTF_8))))
            }
        }
        if (change.cover != CoverChange.Keep) {
            // One item holds every picture; the first is the front, and any others stay behind it.
            val others = if (change.cover == CoverChange.Remove) emptyList() else kept.firstOrNull { it.name == "covr" }?.let { all ->
                Mp4.boxes(all.bytes, 8).filter { it.type == "data" }.drop(1).map { all.bytes.copyOfRange(it.offset, it.end) }
            }.orEmpty()
            kept = kept.filterNot { it.name == "covr" }
            (change.cover as? CoverChange.Put)?.let {
                val kind = when (CoverInfo.of(it.bytes).mime) { "image/png" -> 14; "image/jpeg" -> 13; else -> throw UnsupportedLayout("the picture is not a JPEG or PNG") }
                added.write(box("covr", others.fold(box("data", be32(kind) + be32(0) + it.bytes)) { all, one -> all + one }))
            }
        }
        return ByteArrayOutputStream().apply { kept.forEach { write(it.bytes) }; added.writeTo(this) }.toByteArray()
    }

    /** Whether a fragment names its audio by a place in the whole file, which moving it would break. */
    private fun placesOutright(moof: ByteArray): Boolean = Mp4.boxes(moof, 8).filter { it.type == "traf" }.any { traf ->
        Mp4.child(moof, traf, "tfhd")?.let { Mp4.u32(moof, it.content).toInt() and 1 != 0 } ?: true
    }

    private fun tables(moov: ByteArray): List<Mp4.Box> = Mp4.boxes(moov, 8).filter { it.type == "trak" }.map { track ->
        listOf("mdia", "minf", "stbl").fold(track as Mp4.Box?) { box, name -> box?.let { Mp4.child(moov, it, name) } } ?: throw UnsupportedLayout("its index is damaged")
    }

    /** Moves on every stated chunk place after [from] by [by]. */
    private fun shiftChunks(moov: ByteArray, from: Long, by: Int) {
        val bytes = ByteBuffer.wrap(moov)
        for (table in tables(moov)) for (places in Mp4.boxes(moov, table.content, table.end)) {
            val wide = when (places.type) { "co64" -> true; "stco" -> false; else -> continue }
            for (index in 0 until Mp4.u32(moov, places.content + 4).toInt()) {
                val at = places.content + 8 + index * if (wide) 8 else 4
                val place = if (wide) bytes.getLong(at) else Mp4.u32(moov, at)
                if (place < from) continue
                if (wide) bytes.putLong(at, place + by)
                else if (place + by > 0xFFFFFFFFL) throw UnsupportedLayout("it is too large to hold any more")
                else bytes.putInt(at, (place + by).toInt())
            }
        }
    }

    /** The index states where the sound is, so the old one is right again once it stands in its old place. */
    override fun aside(source: RandomAccessFile): ByteArray = index(source, parts(source))

    override fun restore(source: RandomAccessFile, kept: ByteArray, out: OutputStream) = parts(source).forEach { part ->
        if (part.type == "moov") out.write(kept) else {
            source.seek(part.at)
            source.copyTo(out, part.size)
        }
    }

    override fun sound(source: RandomAccessFile, digest: MessageDigest) {
        val parts = parts(source)
        val moov = index(source, parts)
        for (table in tables(moov)) Mp4.boxes(moov, table.content, table.end).filter { it.type != "stco" && it.type != "co64" }.forEach { digest.update(moov, it.offset, it.size) }
        parts.filter { it.type == "mdat" || it.type == "moof" }.forEach { source.digest(it.at + it.head, it.size - it.head, digest) }
    }

    private fun box(type: String, body: ByteArray): ByteArray = be32(body.size + 8) + type.latin() + body

    private const val WORDS = 1
    private val HANDLER = box("hdlr", ByteArray(8) + "mdirappl".latin() + ByteArray(9))
}
