package com.music.bitchord.desktop

import org.bytedeco.ffmpeg.avformat.AVFormatContext
import org.bytedeco.ffmpeg.avutil.AVDictionary
import org.bytedeco.ffmpeg.global.avformat.AV_DISPOSITION_ATTACHED_PIC
import org.bytedeco.ffmpeg.global.avformat.avformat_close_input
import org.bytedeco.ffmpeg.global.avformat.avformat_open_input
import org.bytedeco.ffmpeg.global.avutil.AV_LOG_ERROR
import org.bytedeco.ffmpeg.global.avutil.av_log_set_level
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * The covers Brio already knows for its own downloads: by the file's exact path, or, for a record
 * without one, from another download of the same album id. Never by title.
 */
internal class DownloadCovers(records: List<com.music.bitchord.data.model.Song>) {
    private val byAlbum = records.filter { !it.albumId.isNullOrBlank() && !it.thumbnailUrl.isNullOrBlank() }.associate { it.albumId to it.thumbnailUrl }
    private val byPath = records.filter { it.localPath != null }
        .associate { it.localPath!!.lowercase() to (it.thumbnailUrl?.takeIf(String::isNotBlank) ?: it.albumId?.let(byAlbum::get)) }

    fun forFile(audio: Path): String? = byPath[audio.toString().lowercase()]
}

/**
 * Cover art for a local file, as an image file the artwork loaders can open.
 *
 * The cover a tagger embedded (ID3 APIC, FLAC/Ogg PICTURE, MP4 `covr`) is copied out once into
 * the cache, so every surface that takes an image URL (rows, player, mesh, palette) just works;
 * failing that, the cover Brio had for it when it was downloaded, then a `cover.jpg`/`folder.jpg`
 * beside the file. A file with neither is remembered as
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

    /**
     * A `file:` URL to [audio]'s cover, or null when it has none. Never throws. [known] is a cover
     * already on record for it, handed back as it is until [keep] has saved a copy.
     */
    fun urlFor(audio: Path, size: Long, modified: Long, known: String? = null): String? = runCatching {
        val key = key("$audio|$size|$modified")
        val none = directory.resolve("$key.none")
        val cached = listOf("jpg", "png").map { directory.resolve("$key.$it") }.firstOrNull(Files::isRegularFile)
        val own = cached ?: if (Files.exists(none)) null else embedded(audio)?.let { save(key, it) }
            ?: run { runCatching { Files.createFile(none) }; null }
        (own ?: kept(key))?.toUri()?.toString()
            ?: known?.takeIf(String::isNotBlank)
            ?: folderImage(audio.parent)?.toUri()?.toString()
    }.getOrNull()

    private fun kept(key: String): Path? = listOf("jpg", "png").map { directory.resolve("$key.web.$it") }.firstOrNull(Files::isRegularFile)

    /**
     * Saves [bytes] as [audio]'s cover in Brio's own cache, so it is there without a connection. The
     * music file is not touched. A WebP or other kind is saved as a JPEG. False when they are not a picture.
     */
    fun keep(audio: Path, bytes: ByteArray): Boolean = runCatching {
        val attributes = Files.readAttributes(audio, java.nio.file.attribute.BasicFileAttributes::class.java)
        val picture = if (pictureType(bytes) != null) bytes else jpeg(bytes)
        picture != null && Files.isRegularFile(
            save(key("$audio|${attributes.size()}|${attributes.lastModifiedTime().toMillis()}") + ".web", picture),
        )
    }.getOrDefault(false)

    private fun jpeg(bytes: ByteArray): ByteArray? = runCatching {
        Image.makeFromEncoded(bytes).use { image -> image.encodeToData(EncodedImageFormat.JPEG, 92)?.use { it.bytes } }
    }.getOrNull()

    /** The cover saved for [audio] outside the file itself, or null. */
    fun saved(audio: Path): ByteArray? = runCatching {
        val attributes = Files.readAttributes(audio, java.nio.file.attribute.BasicFileAttributes::class.java)
        kept(key("$audio|${attributes.size()}|${attributes.lastModifiedTime().toMillis()}"))?.let(Files::readAllBytes)
    }.getOrNull()

    /** The MIME type of a picture's own first bytes, for the two kinds a music file can carry. */
    internal fun pictureType(bytes: ByteArray): String? = when {
        bytes.size < 4 -> null
        bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte() -> "image/png"
        bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() -> "image/jpeg"
        else -> null
    }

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
