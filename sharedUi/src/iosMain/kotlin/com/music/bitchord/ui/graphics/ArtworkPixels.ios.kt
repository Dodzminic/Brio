package com.music.bitchord.ui.graphics

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import coil3.Image
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.toBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo

actual fun ImageRequest.Builder.forPixelAccess(): ImageRequest.Builder = this
actual fun ImageRequest.Builder.forCompactThumbnail(): ImageRequest.Builder = crossfade(false)
actual fun Image.toImageBitmap(): ImageBitmap = toBitmap().asComposeImageBitmap()

actual fun imageBitmapOf(pixels: IntArray, width: Int, height: Int): ImageBitmap {
    val bytes = ByteArray(pixels.size * 4) { (pixels[it / 4] ushr (8 * (it % 4))).toByte() }
    return Bitmap().apply {
        allocPixels(ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL))
        installPixels(bytes)
        setImmutable()
    }.asComposeImageBitmap()
}

actual fun paletteSwatches(image: ImageBitmap, maxColors: Int, clearFilters: Boolean): List<Swatch> = PaletteQuantizer.swatches(image, maxColors, clearFilters)
