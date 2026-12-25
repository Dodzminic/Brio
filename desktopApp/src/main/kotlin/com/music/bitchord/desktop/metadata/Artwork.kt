package com.music.bitchord.desktop.metadata

import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect

/** What a picture's own bytes say about it, without decoding it. */
@kotlinx.serialization.Serializable
internal class CoverInfo private constructor(
    /** The two kinds a music file can carry; null for anything else, a WebP for one. */
    val mime: String?,
    val width: Int,
    val height: Int,
    val channels: Int,
    /** Drawn in passes from coarse to fine, which many car units and older players do not show. */
    val progressive: Boolean,
    val size: Int,
    /** The bytes stop before the picture does. */
    val cut: Boolean,
) {
    val label: String get() = listOfNotNull(
        when (mime) { "image/png" -> "PNG"; "image/jpeg" -> "JPEG"; else -> null },
        "$width × $height".takeIf { width > 0 },
        "${(size + 512) / 1024} KB",
    ).joinToString(" · ")

    /** Why a player from before the smartphone might leave it out; null when there is no reason to think so. */
    fun troubleForOldPlayers(): String? = when {
        mime == "image/png" -> "PNG"
        progressive -> "a progressive JPEG"
        channels == 4 -> "in print colours"
        maxOf(width, height) > OLD_PLAYER_PX -> "$width × $height"
        size > OLD_PLAYER_BYTES -> "${size / 1024} KB"
        else -> null
    }

    companion object {
        private const val OLD_PLAYER_PX = 1000
        private const val OLD_PLAYER_BYTES = 600 * 1024

        fun of(bytes: ByteArray): CoverInfo {
            fun none() = CoverInfo(null, 0, 0, 0, false, bytes.size, false)
            fun short(at: Int) = (bytes[at].toInt() and 0xFF shl 8) or (bytes[at + 1].toInt() and 0xFF)
            if (bytes.size < 26) return none()
            if (bytes.be32(0) == 0x89504E47.toInt()) {
                val channels = when (bytes[25].toInt()) { 0 -> 1; 4 -> 2; 6 -> 4; else -> 3 }
                val ends = String(bytes, bytes.size - 8, 4, Charsets.ISO_8859_1) == "IEND"
                return CoverInfo("image/png", bytes.be32(16), bytes.be32(20), channels, false, bytes.size, !ends)
            }
            if (short(0) != 0xFFD8) return none()
            var at = 2
            while (at + 9 < bytes.size) {
                if (bytes[at] != 0xFF.toByte()) return none()
                val mark = bytes[at + 1].toInt() and 0xFF
                if (mark == 0xFF) { at++; continue }
                if (mark in 0xC0..0xCF && mark != 0xC4 && mark != 0xC8 && mark != 0xCC) {
                    // Some writers leave a few bytes after the end mark.
                    val ends = (maxOf(0, bytes.size - 512) until bytes.size - 1).any { short(it) == 0xFFD9 }
                    return CoverInfo("image/jpeg", short(at + 7), short(at + 5), bytes[at + 9].toInt(), mark == 0xC2 || mark == 0xCA, bytes.size, !ends)
                }
                at += 2 + short(at + 2)
            }
            return none()
        }
    }
}

/** How a cover is prepared before it goes into a file. The sound has no part in it. */
internal enum class ArtworkProfile(val label: String, val detail: String, private val size: Int) {
    COMPATIBLE("Compatible", "For car units, USB playback and older players: a plain JPEG up to 600 × 600, under 300 KB. A recommendation, not a test with your device", 600),
    PLAYER("Portable player", "For portable music players with a larger screen: a plain JPEG up to 1000 × 1000, under 800 KB. A recommendation, not a test with your device", 1000),
    HIGH_QUALITY("High quality", "For newer players: up to 1200 × 1200", 1200),
    ORIGINAL("Original", "The artwork exactly as it was found. Very large covers may not show on some players", 3000),
    CUSTOM("My own size", "A plain JPEG no larger than you say. A cover that already fits is left as it is, and none is made larger", 0),
    ;

    val px: Int get() = if (this == CUSTOM) customPx else size

    /**
     * [picture] as this profile wants it, or null when it is no picture that can be read. One that
     * already fits is returned as it is rather than squeezed a second time.
     */
    fun prepare(picture: ByteArray): ByteArray? {
        val about = CoverInfo.of(picture)
        val image = runCatching { Image.makeFromEncoded(picture) }.getOrNull() ?: return null
        return image.use {
            if (it.width <= 0 || it.height <= 0) return null
            when (this) {
                ORIGINAL -> if (about.mime != null && !about.cut) picture else jpeg(it, px, listOf(95))
                HIGH_QUALITY -> if (about.mime != null && !about.cut && about.channels != 4 && maxOf(it.width, it.height) <= px && picture.size <= HIGH_BYTES) picture else jpeg(it, px, listOf(92, 88))
                COMPATIBLE, PLAYER, CUSTOM -> {
                    val most = when (this) { COMPATIBLE -> COMPATIBLE_BYTES; PLAYER -> 800 * 1024; else -> customKb * 1024 }
                    if (about.mime == "image/jpeg" && !about.cut && !about.progressive && about.channels == 3 && maxOf(it.width, it.height) <= px && picture.size <= most) picture else jpeg(it, px, listOf(90, 85, 78, 70, 60, 45), most)
                }
            }
        }
    }

    companion object {
        /** What [CUSTOM] means, as [MetadataSettings] keeps it. */
        @Volatile var customPx = 800
        @Volatile var customKb = 500
        val SIZES = listOf(300, 500, 600, 800, 1000, 1200, 1500, 2000)
        val WEIGHTS = listOf(100, 200, 300, 500, 800, 1000, 2000)

        const val COMPATIBLE_BYTES = 300 * 1024
        private const val HIGH_BYTES = 1536 * 1024

        /** Skia writes baseline JPEGs in the usual three channels; anything see-through is laid on white. */
        private fun jpeg(image: Image, px: Int, qualities: List<Int>, most: Int = Int.MAX_VALUE): ByteArray? {
            val scale = minOf(1f, px.toFloat() / maxOf(image.width, image.height))
            val width = (image.width * scale).toInt().coerceAtLeast(1)
            val height = (image.height * scale).toInt().coerceAtLeast(1)
            Bitmap().use { bitmap ->
                bitmap.allocPixels(ImageInfo(width, height, ColorType.N32, ColorAlphaType.OPAQUE, ColorSpace.sRGB))
                Canvas(bitmap).use { canvas ->
                    canvas.clear(0xFFFFFFFF.toInt())
                    canvas.drawImageRect(image, Rect.makeWH(image.width.toFloat(), image.height.toFloat()), Rect.makeWH(width.toFloat(), height.toFloat()), FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), null, true)
                }
                bitmap.setImmutable()
                Image.makeFromBitmap(bitmap).use { flat ->
                    var last: ByteArray? = null
                    for (quality in qualities) {
                        last = flat.encodeToData(EncodedImageFormat.JPEG, quality)?.use { it.bytes } ?: return null
                        if (last.size <= most) return last
                    }
                    return last
                }
            }
        }
    }
}

/** Whether [picture] can be drawn from its first line to its last. */
internal fun readable(picture: ByteArray): Boolean {
    val about = CoverInfo.of(picture)
    if (about.cut) return false
    return runCatching { Image.makeFromEncoded(picture).use { image -> Bitmap().use { it.allocPixels(ImageInfo.makeN32Premul(image.width, image.height)); image.readPixels(it) } } }.getOrDefault(false)
}
