package com.music.bitchord.desktop

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

/**
 * Video frames as Compose images, with their native memory handed back as soon as they are done
 * with.
 *
 * Every frame is a full picture in Skia's native memory, and the garbage collector only frees it
 * once it notices the small Java object holding it, which a lightly used heap does rarely. A
 * playing video made frames far faster than that, and gigabytes of old ones piled up in between.
 */
internal object DesktopVideoFrames {

    /** [pixels] as a Compose image. The array is not kept, so it is free for the next frame. */
    fun of(info: ImageInfo, pixels: ByteArray, rowBytes: Int): ImageBitmap {
        val image = Image.makeRaster(info, pixels, rowBytes)
        // toComposeImageBitmap copies into a bitmap of its own; the raster image is not needed after.
        return try {
            image.toComposeImageBitmap()
        } finally {
            image.close()
        }
    }

    /**
     * Frees a frame that has been replaced on screen. Only for a frame nothing else was given:
     * one passed on to another surface must be left to the garbage collector.
     */
    fun release(frame: ImageBitmap?) {
        frame?.asSkiaBitmap()?.close()
    }
}
