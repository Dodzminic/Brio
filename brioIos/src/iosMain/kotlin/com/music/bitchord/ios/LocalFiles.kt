@file:OptIn(ExperimentalForeignApi::class)

package com.music.bitchord.ios

import com.music.bitchord.data.model.FlacTags
import com.music.bitchord.data.model.Song
import com.music.bitchord.looks.PhoneFiles
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.pointed
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import platform.AVFAudio.AVAudioFile
import platform.AVFoundation.AVMetadataCommonKeyAlbumName
import platform.AVFoundation.AVMetadataCommonKeyArtist
import platform.AVFoundation.AVMetadataCommonKeyArtwork
import platform.AVFoundation.AVMetadataCommonKeyTitle
import platform.AVFoundation.AVMetadataItem
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.commonKey
import platform.AVFoundation.dataValue
import platform.AVFoundation.identifier
import platform.AVFoundation.metadata
import platform.AVFoundation.stringValue
import platform.CoreAudioTypes.AudioStreamBasicDescription
import platform.CoreAudioTypes.kAudioFormatAppleLossless
import platform.CoreAudioTypes.kAudioFormatFLAC
import platform.CoreAudioTypes.kAudioFormatLinearPCM
import platform.CoreAudioTypes.kAudioFormatMPEG4AAC
import platform.CoreAudioTypes.kAudioFormatMPEGLayer3
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileCreationDate
import platform.Foundation.NSFileHandle
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.closeFile
import platform.Foundation.fileHandleForReadingAtPath
import platform.Foundation.readDataOfLength
import platform.Foundation.timeIntervalSince1970

/** What the file itself says it holds. [bits] 0: a lossy file, or not known. */
internal class FileFormat(val codec: String?, val sampleRateHz: Int, val channels: Int, val bits: Int, val bytes: Long, /** The server made it from another file, so whatever it is now, it is not the original. */ val converted: Boolean = false) {
    val lossless get() = !converted && (codec == "flac" || codec == "alac" || codec == "pcm")
}
internal class LocalSong(
    val song: Song, val url: NSURL, val durationMs: Long,
    val format: FileFormat = FileFormat(song.localFormat, song.localSampleRateHz ?: 0, song.localChannels ?: 0, song.localBitsPerSample ?: 0, song.localFileSizeBytes ?: 0),
)

/**
 * The listener's own files in the app's folder, which the Files app and a computer can fill. They are only ever read; what
 * was read is kept in a list, so that only new and changed files are opened again.
 */
internal object LocalFiles {
    private val KINDS = setOf("mp3", "m4a", "aac", "flac", "wav", "aif", "aiff", "caf")
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val files = NSFileManager.defaultManager
    private fun folder(kind: ULong) = NSSearchPathForDirectoriesInDomains(kind, NSUserDomainMask, true).first() as String
    val music get() = folder(NSDocumentDirectory)
    val caches get() = folder(NSCachesDirectory)
    private val list by lazy { "${PhoneFiles.folder("library")}/files.json" }
    fun path(name: String) = "$music/$name"

    private class Kept(val stamp: String, val ms: Long, val song: Song)

    /** Slow; not on the main thread. A file that cannot be read is left out and counted in [unread]. */
    fun scan(unread: (Int) -> Unit): List<LocalSong> {
        val names = files.subpathsOfDirectoryAtPath(music, null).orEmpty().filterIsInstance<String>()
            .filter { name -> name.substringAfterLast('.').lowercase() in KINDS && name.split('/').none { it.startsWith('.') } }
        val before = runCatching { known() }.getOrDefault(emptyMap())
        val now = LinkedHashMap<String, Kept>()
        for (name in names) {
            val about = files.attributesOfItemAtPath(path(name), null)
            val stamp = "${(about?.get(NSFileSize) as? NSNumber)?.longLongValue}/${(about?.get(NSFileModificationDate) as? NSDate)?.timeIntervalSince1970?.toLong()}"
            now[name] = before[name]?.takeIf { it.stamp == stamp && Covers.there(it.song.thumbnailUrl) }
                ?: runCatching { read(name, stamp, (about?.get(NSFileCreationDate) as? NSDate)?.timeIntervalSince1970?.toLong()) }.getOrNull() ?: continue
        }
        unread(names.size - now.size)
        if (now.any { before[it.key] !== it.value } || before.size != now.size) PhoneFiles.write(list, buildJsonObject {
            now.forEach { (name, kept) -> put(name, buildJsonObject { put("stamp", kept.stamp); put("ms", kept.ms); put("song", json.encodeToJsonElement(Song.serializer(), kept.song)) }) }
        }.toString().encodeToByteArray())
        return now.map { (name, kept) -> LocalSong(kept.song, NSURL.fileURLWithPath(path(name)), kept.ms) }
    }

    private fun known(): Map<String, Kept> = (json.parseToJsonElement(PhoneFiles.read(list)?.decodeToString() ?: return emptyMap()) as JsonObject).mapValues { (_, entry) ->
        entry as JsonObject
        Kept(entry.getValue("stamp").jsonPrimitive.content, entry.getValue("ms").jsonPrimitive.long, json.decodeFromJsonElement(Song.serializer(), entry.getValue("song")))
    }

    private fun read(name: String, stamp: String, added: Long?): Kept {
        val url = NSURL.fileURLWithPath(path(name))
        val file = asked("This file cannot be read") { AVAudioFile(forReading = url, error = it) }
        val rate = file.fileFormat.sampleRate
        val about = file.fileFormat.streamDescription?.pointed
        val codec = codec(about?.mFormatID)
        val flac = if (codec == "flac") head(path(name))?.let(FlacTags::read) else null
        val tags = if (flac == null) AVURLAsset(uRL = url, options = null).metadata.filterIsInstance<AVMetadataItem>() else emptyList()
        fun common(key: String?, vararg names: String) = names.firstNotNullOfOrNull { flac?.names?.get(it)?.ifEmpty { null } } ?: tags.firstOrNull { it.commonKey == key }?.stringValue?.trim()?.ifEmpty { null }
        // The names Apple gives to what iTunes and ID3 call these.
        fun other(apple: List<String>, vararg names: String) = names.firstNotNullOfOrNull { flac?.names?.get(it)?.ifEmpty { null } } ?: tags.firstOrNull { it.identifier in apple }?.stringValue?.trim()?.ifEmpty { null }
        // "Artist - Title" is how a file without tags is usually named.
        val named = name.substringAfterLast('/').substringBeforeLast('.').split(" - ", limit = 2)
        val picture = flac?.picture ?: tags.firstOrNull { it.commonKey == AVMetadataCommonKeyArtwork }?.dataValue?.raw()
        val ms = if (rate > 0) (file.length * 1000 / rate).toLong() else 0L
        val lossless = codec == "flac" || codec == "alac" || codec == "pcm"
        val bits = if (!lossless) 0 else flac?.bitsPerSample ?: if (codec == "alac") ALAC_BITS[about?.mFormatFlags?.toInt()] ?: 0 else about?.mBitsPerChannel?.toInt() ?: 0
        val song = Song(
            videoId = OWN + name,
            title = common(AVMetadataCommonKeyTitle, "TITLE") ?: named.last().trim(),
            artist = common(AVMetadataCommonKeyArtist, "ARTIST") ?: if (named.size == 2) named[0].trim() else "",
            thumbnailUrl = picture?.let { Covers.keep("${name.hashCode().toUInt().toString(16)}-${it.size}", it) },
            durationText = "${ms / 60_000}:${(ms / 1000 % 60).toString().padStart(2, '0')}",
            albumName = common(AVMetadataCommonKeyAlbumName, "ALBUM"),
            localAlbumArtist = other(listOf("itsk/aART", "id3/TPE2"), "ALBUMARTIST", "ALBUM ARTIST"),
            localGenre = other(listOf("itsk/%A9gen", "id3/TCON"), "GENRE"),
            localYear = other(listOf("itsk/%A9day", "id3/TDRC", "id3/TYER"), "DATE", "YEAR")?.take(4)?.toIntOrNull(),
            // An iTunes file keeps this one as bytes, of which the fourth is the number.
            trackNumber = (other(listOf("id3/TRCK"), "TRACKNUMBER")?.substringBefore('/')?.toIntOrNull() ?: tags.firstOrNull { it.identifier == "itsk/trkn" }?.dataValue?.raw()?.getOrNull(3)?.toInt())?.takeIf { it > 0 },
            localDiscNumber = (other(listOf("id3/TPOS"), "DISCNUMBER")?.substringBefore('/')?.toIntOrNull() ?: tags.firstOrNull { it.identifier == "itsk/disk" }?.dataValue?.raw()?.getOrNull(3)?.toInt())?.takeIf { it > 0 },
            localPath = name, localFormat = codec, localSampleRateHz = rate.toInt(), localChannels = file.fileFormat.channelCount.toInt(), localBitsPerSample = bits.takeIf { it > 0 },
            localFileSizeBytes = stamp.substringBefore('/').toLongOrNull(), localDateAddedSeconds = added,
            sourceQuality = if (lossless) "LOSSLESS" else null, sourceHiRes = lossless && (bits > 16 || rate > 48_000),
        )
        return Kept(stamp, ms, song)
    }

    private fun codec(id: UInt?) = when (id) {
        kAudioFormatFLAC -> "flac"; kAudioFormatAppleLossless -> "alac"; kAudioFormatMPEG4AAC -> "aac"
        kAudioFormatMPEGLayer3 -> "mp3"; kAudioFormatLinearPCM -> "pcm"; else -> null
    }

    /** Names and picture stand at the beginning. Larger pictures than this are not read. */
    private fun head(path: String): ByteArray? = NSFileHandle.fileHandleForReadingAtPath(path)?.let { file -> file.readDataOfLength(HEAD).raw().also { file.closeFile() } }

    /** A file from the private server, opened for what it is. The song stays as the server described it. */
    fun opened(song: Song, path: String, converted: Boolean): LocalSong {
        val url = NSURL.fileURLWithPath(path)
        val file = asked("This file cannot be read") { AVAudioFile(forReading = url, error = it) }
        val rate = file.fileFormat.sampleRate
        return LocalSong(song, url, if (rate > 0) (file.length * 1000 / rate).toLong() else 0, format(file.fileFormat.streamDescription, size(path) ?: 0, converted) { head(path) })
    }

    /** What Apple's reader found in a file; a FLAC says itself how many bits it has. */
    fun format(about: CPointer<AudioStreamBasicDescription>?, bytes: Long, converted: Boolean, head: () -> ByteArray?): FileFormat {
        val it = about?.pointed
        val codec = codec(it?.mFormatID)
        val bits = when (codec) { "flac" -> head()?.let(FlacTags::read)?.bitsPerSample; "alac" -> ALAC_BITS[it?.mFormatFlags?.toInt()]; "pcm" -> it?.mBitsPerChannel?.toInt(); else -> null }
        return FileFormat(codec, it?.mSampleRate?.toInt() ?: 0, it?.mChannelsPerFrame?.toInt() ?: 0, bits ?: 0, bytes, converted)
    }

    /** The words the listener keeps with a song: a text of the same name beside it, or in the file itself. */
    fun words(name: String): String? {
        PhoneFiles.read(path(name.substringBeforeLast('.') + ".lrc"))?.let { return it.decodeToString() }
        if (name.endsWith(".flac", true)) return head(path(name))?.let(FlacTags::read)?.names?.let { it["LYRICS"] ?: it["SYNCEDLYRICS"] ?: it["UNSYNCEDLYRICS"] }
        return AVURLAsset(uRL = NSURL.fileURLWithPath(path(name)), options = null).metadata.filterIsInstance<AVMetadataItem>().firstOrNull { it.identifier in LYRICS }?.stringValue
    }

    /** Copies chosen files into the app's folder. Nothing there is ever written over: a second file of one name gets a number. */
    fun add(urls: List<NSURL>): Int = urls.sumOf { from ->
        val open = from.startAccessingSecurityScopedResource()
        try {
            val path = from.path ?: return@sumOf 0
            // A folder comes with all the music in it, under its own name.
            val inside = files.subpathsOfDirectoryAtPath(path, null)?.filterIsInstance<String>()
            if (inside == null) copy(path, from.lastPathComponent.orEmpty())
            else inside.filter { it.substringAfterLast('.').lowercase().let { end -> end in KINDS || end == "lrc" } }.sumOf { copy("$path/$it", "${from.lastPathComponent}/$it") }
        } finally { if (open) from.stopAccessingSecurityScopedResource() }
    }

    private fun size(path: String) = (files.attributesOfItemAtPath(path, null)?.get(NSFileSize) as? NSNumber)?.longLongValue

    /** Also for a song kept from the private server. */
    fun copy(from: String, name: String): Int {
        if (name.isEmpty()) return 0
        val plain = name.substringBeforeLast('.')
        val end = name.substringAfterLast('.')
        var to = path(name)
        var number = 2
        while (files.fileExistsAtPath(to)) {
            if (size(to) == size(from)) return 0
            to = path("$plain ${number++}.$end")
        }
        files.createDirectoryAtPath(to.substringBeforeLast('/'), true, null, null)
        return if (files.copyItemAtPath(from, to, null)) 1 else 0
    }

    const val OWN = "file:"
    private val HEAD = 8uL * 1024uL * 1024uL
    private val ALAC_BITS = mapOf(1 to 16, 2 to 20, 3 to 24, 4 to 32)
    private val LYRICS = setOf("itsk/%A9lyr", "id3/USLT")
}

internal fun NSData.raw(): ByteArray = PhoneFiles.bytes(this)
