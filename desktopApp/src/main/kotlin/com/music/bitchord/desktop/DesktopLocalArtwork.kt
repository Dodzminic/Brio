package com.music.bitchord.desktop

import org.bytedeco.ffmpeg.avformat.AVFormatContext
import org.bytedeco.ffmpeg.avutil.AVDictionary
import org.bytedeco.ffmpeg.global.avformat.AV_DISPOSITION_ATTACHED_PIC
import org.bytedeco.ffmpeg.global.avformat.avformat_close_input
import org.bytedeco.ffmpeg.global.avformat.avformat_open_input
import org.bytedeco.ffmpeg.global.avutil.AV_LOG_ERROR
import org.bytedeco.ffmpeg.global.avutil.av_log_set_level
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * Cover art for a local file, as an image file the artwork loaders can open.
 *
 * The cover a tagger embedded (ID3 APIC, FLAC/Ogg PICTURE, MP4 `covr`) is copied out once into
 * the cache, so every surface that takes an image URL (rows, player, mesh, palette) just works;
 * failing that, a `cover.jpg`/`folder.jpg` beside the file. A file with neither is remembered as
 * such, so the next scan does not open it again.
 */
internal object DesktopLocalArtwork {

    private val directory: Path by lazy {
        val cache = System.getenv("XDG_CACHE_HOME")?.takeIf(String::isNotBlank)
            ?: "${System.getProperty("user.home")}/.cache"
        Path.of(cache, DesktopDataHome.FOLDER, "local-art").also { runCatching { Files.createDirectories(it) } }
    }

    private val folderNames = listOf("cover", "folder", "front", "album", "albumart")
    private val folderExtensions = listOf("jpg", "jpeg", "png", "webp")

    /** A `file:` URL to [audio]'s cover, or null when it has none. Never throws. */
    fun urlFor(audio: Path, size: Long, modified: Long): String? = runCatching {
        val key = key("$audio|$size|$modified")
        val none = directory.resolve("$key.none")
        val cached = listOf("jpg", "png").map { directory.resolve("$key.$it") }.firstOrNull(Files::isRegularFile)
        when {
            cached != null -> cached
            Files.exists(none) -> folderImage(audio.parent)
            else -> embedded(audio)?.let { save(key, it) }
                ?: run { runCatching { Files.createFile(none) }; folderImage(audio.parent) }
        }?.toUri()?.toString()
    }.getOrNull()

    /** The picture bytes FFmpeg finds attached to [audio], or null. */
    internal fun embedded(audio: Path): ByteArray? {
        av_log_set_level(AV_LOG_ERROR)
        val context = AVFormatContext(null)
        // Only the header is read: attached pictures are parsed there, no audio is decoded.
        if (avformat_open_input(context, audio.toString(), null, null as AVDictionary?) < 0) return null
        try {
            for (i in 0 until context.nb_streams()) {
                val stream = context.streams(i)
                if (stream.disposition() and AV_DISPOSITION_ATTACHED_PIC == 0) continue
                val packet = stream.attached_pic()
                val length = packet.size()
                if (length <= 0 || packet.data() == null) continue
                return ByteArray(length).also { packet.data().position(0).get(it) }
            }
            return null
        } finally {
            avformat_close_input(context)
        }
    }

    private fun save(key: String, bytes: ByteArray): Path {
        val png = bytes.size > 4 && bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte()
        val target = directory.resolve("$key.${if (png) "png" else "jpg"}")
        // Written beside and moved, so a loader never sees half a picture.
        val temporary = Files.createTempFile(directory, key, ".part")
        Files.write(temporary, bytes)
        Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        return target
    }

    private fun folderImage(folder: Path?): Path? {
        folder ?: return null
        for (name in folderNames) for (extension in folderExtensions) {
            // Windows matches the name whatever its case; that is the platform this mostly runs on.
            val candidate = folder.resolve("$name.$extension")
            if (Files.isRegularFile(candidate)) return candidate
        }
        return null
    }

    private fun key(text: String): String =
        MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }.take(32)
}
