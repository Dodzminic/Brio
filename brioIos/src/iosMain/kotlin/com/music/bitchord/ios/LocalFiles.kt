@file:OptIn(ExperimentalForeignApi::class)

package com.music.bitchord.ios

import com.music.bitchord.data.model.Song
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.pointed
import platform.AVFAudio.AVAudioFile
import platform.AVFoundation.AVMetadataCommonKeyAlbumName
import platform.AVFoundation.AVMetadataCommonKeyArtist
import platform.AVFoundation.AVMetadataCommonKeyArtwork
import platform.AVFoundation.AVMetadataCommonKeyTitle
import platform.AVFoundation.AVMetadataItem
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.commonKey
import platform.AVFoundation.commonMetadata
import platform.AVFoundation.dataValue
import platform.AVFoundation.stringValue
import platform.CoreAudioTypes.kAudioFormatAppleLossless
import platform.CoreAudioTypes.kAudioFormatFLAC
import platform.CoreAudioTypes.kAudioFormatLinearPCM
import platform.CoreAudioTypes.kAudioFormatMPEG4AAC
import platform.CoreAudioTypes.kAudioFormatMPEGLayer3
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.writeToFile

/** What the file itself says it holds. */
internal class FileFormat(val codec: String?, val sampleRateHz: Int, val channels: Int)
internal class LocalSong(val song: Song, val url: NSURL, val durationMs: Long, val format: FileFormat)

/**
 * The owner's own files in the app's folder, which the Files app and a computer can fill. They are only ever read.
 *
 * shortcut: every file is opened again at each start; keep what was read once a library runs into the thousands.
 */
internal object LocalFiles {
    private val KINDS = setOf("mp3", "m4a", "aac", "flac", "wav", "aif", "aiff", "caf")
    private val files = NSFileManager.defaultManager
    private fun folder(kind: ULong) = NSSearchPathForDirectoriesInDomains(kind, NSUserDomainMask, true).first() as String
    private val music get() = folder(NSDocumentDirectory)

    /** Slow; not on the main thread. A file that cannot be read is left out and counted in [unread]. */
    fun scan(unread: (Int) -> Unit): List<LocalSong> {
        val names = files.subpathsOfDirectoryAtPath(music, null).orEmpty().filterIsInstance<String>()
            .filter { name -> name.substringAfterLast('.').lowercase() in KINDS && name.split('/').none { it.startsWith('.') } }
        val read = names.mapNotNull { runCatching { read(it) }.getOrNull() }
        unread(names.size - read.size)
        return read.sortedWith(compareBy({ it.song.artist.lowercase() }, { it.song.albumName.orEmpty().lowercase() }, { it.song.title.lowercase() }))
    }

    private fun read(name: String): LocalSong {
        val url = NSURL.fileURLWithPath("$music/$name")
        val file = asked("This file cannot be read") { AVAudioFile(forReading = url, error = it) }
        val rate = file.fileFormat.sampleRate
        val tags = AVURLAsset(uRL = url, options = null).commonMetadata.filterIsInstance<AVMetadataItem>()
        fun tag(key: String?) = tags.firstOrNull { it.commonKey == key }?.stringValue?.trim()?.ifEmpty { null }
        // "Artist - Title" is how a file without tags is usually named.
        val plain = name.substringAfterLast('/').substringBeforeLast('.')
        val named = plain.split(" - ", limit = 2)
        val cover = tags.firstOrNull { it.commonKey == AVMetadataCommonKeyArtwork }?.dataValue?.let { data ->
            val path = "${folder(NSCachesDirectory)}/cover-${name.hashCode().toUInt().toString(16)}-${data.length}"
            if (files.fileExistsAtPath(path) || data.writeToFile(path, atomically = true)) "file://$path" else null
        }
        val song = Song(
            videoId = "file:$name",
            title = tag(AVMetadataCommonKeyTitle) ?: named.last().trim(),
            artist = tag(AVMetadataCommonKeyArtist) ?: if (named.size == 2) named[0].trim() else "",
            thumbnailUrl = cover, albumName = tag(AVMetadataCommonKeyAlbumName),
        )
        val codec = when (file.fileFormat.streamDescription?.pointed?.mFormatID) {
            kAudioFormatFLAC -> "flac"; kAudioFormatAppleLossless -> "alac"; kAudioFormatMPEG4AAC -> "aac"
            kAudioFormatMPEGLayer3 -> "mp3"; kAudioFormatLinearPCM -> "pcm"; else -> null
        }
        return LocalSong(song, url, if (rate > 0) (file.length * 1000 / rate).toLong() else 0L, FileFormat(codec, rate.toInt(), file.fileFormat.channelCount.toInt()))
    }

    /** Copies chosen files into the app's folder. Nothing there is ever written over: a second file of one name gets a number. */
    fun add(urls: List<NSURL>): Int = urls.count { from ->
        val open = from.startAccessingSecurityScopedResource()
        try {
            val name = from.lastPathComponent ?: return@count false
            val end = name.substringAfterLast('.')
            val size = files.attributesOfItemAtPath(from.path ?: return@count false, null)?.get(NSFileSize)
            var to = "$music/$name"
            var number = 2
            while (files.fileExistsAtPath(to)) {
                if (files.attributesOfItemAtPath(to, null)?.get(NSFileSize) == size) return@count false
                to = "$music/${name.substringBeforeLast('.')} ${number++}.$end"
            }
            files.copyItemAtURL(from, NSURL.fileURLWithPath(to), null)
        } finally { if (open) from.stopAccessingSecurityScopedResource() }
    }
}
