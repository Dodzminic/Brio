package com.music.bitchord.desktop.refined

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import com.music.bitchord.desktop.DesktopArtworkCache
import com.music.bitchord.desktop.DesktopArtworkMesh
import com.music.bitchord.desktop.DesktopByteBudgetLru
import com.music.bitchord.desktop.DesktopLook
import com.music.bitchord.desktop.DesktopPerformance
import com.music.bitchord.desktop.DesktopPerformanceProfile
import com.music.bitchord.desktop.DesktopTrackLog
import com.music.bitchord.data.model.artworkAt
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Codec
import org.jetbrains.skia.ColorFilter
import org.jetbrains.skia.ColorMatrix
import org.jetbrains.skia.Data
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Shader

/** What a background is made from. */
internal sealed interface StudioInput {
    data class Cover(val url: String) : StudioInput
    /** [stamp] changes with the file, so a new picture under an old name is noticed. */
    data class File(val path: String, val stamp: Long) : StudioInput
    data class Solid(val color: Int) : StudioInput
    data class Palette(val colors: List<Int>) : StudioInput
    data object BuiltIn : StudioInput
}

/** A finished background: drawn as it is, and the softer copy panes show of it. */
internal class StudioPicture(val image: ImageBitmap, val frosted: ImageBitmap)

/**
 * Makes backgrounds, once each and away from the drawing thread: shrunk, toned, blurred, and veiled as
 * far as the look's words need. Afterwards one is only a picture to draw.
 */
internal object StudioImages {
    /** A few finished ones, so going back and forth between covers is free. */
    private val finished = DesktopByteBudgetLru<StudioPicture>(32L * 1024 * 1024) { it.image.bytes() + it.frosted.bytes() }
    private val accents = DesktopByteBudgetLru<Color>(256) { 1L }

    private fun ImageBitmap.bytes() = width.toLong() * height * 4

    val heldBytes: Long get() = finished.heldBytes

    fun clear() {
        finished.clear()
        accents.clear()
    }

    /** Maximum Visual Quality makes them at twice the size. */
    private val fine: Int get() = if (DesktopPerformance.profile.value == DesktopPerformanceProfile.MAXIMUM) 2 else 1

    internal fun key(look: DesktopLook, style: StudioStyle, input: StudioInput): String {
        fun Float.percent() = (this * 100).roundToInt()
        return with(style) { "$look ${frost.percent()} ${brightness.percent()} ${saturation.percent()} ${presence.percent()} $fine $input" }
    }

    fun cached(look: DesktopLook, style: StudioStyle, input: StudioInput): StudioPicture? = finished.get(key(look, style, input))

    /** The background for [input], or null when its picture cannot be read; that is not remembered. */
    suspend fun of(look: DesktopLook, style: StudioStyle, input: StudioInput): StudioPicture? {
        val key = key(look, style, input)
        finished.get(key)?.let { return it }
        return try {
            val source = when (input) {
                is StudioInput.Cover -> DesktopArtworkCache.load(input.url.artworkAt(COVER_PX), COVER_PX) ?: return null
                else -> null
            }
            withContext(Dispatchers.Default) { make(look, style, input, source) }?.also { finished.put(key, it) }
        } catch (gone: CancellationException) {
            throw gone
        } catch (failure: Throwable) {
            // The path is the listener's own business; the log only says that it failed.
            DesktopTrackLog.log("studio: background failed: ${failure.javaClass.simpleName}")
            null
        }
    }

    internal fun make(look: DesktopLook, style: StudioStyle, input: StudioInput, cover: ImageBitmap?): StudioPicture? {
        val tokens = studioTokens(look, style)
        val fine = fine
        val image = when (input) {
            is StudioInput.Solid -> return flat(Color(input.color), tokens)
            is StudioInput.Cover -> {
                val art = (cover ?: return null)
                // Atmosphere melts the cover into its colours; the others keep a hint of its shapes.
                val from = if (look == DesktopLook.ATMOSPHERE) DesktopArtworkMesh.of(art, input.url.hashCode()) ?: art else art
                val across = from.width.toFloat()
                tone(Image.makeFromBitmap(from.asSkiaBitmap()), COVER_PX * fine, COVER_PX * fine, if (look == DesktopLook.ATMOSPHERE) 0.04f else 0.03f + 0.10f * style.frost, style, tokens, across)
            }
            is StudioInput.File -> read(Path.of(input.path)).let { full ->
                val blur = 0.0008f + 0.034f * style.frost * style.frost
                // A nearly sharp picture needs its detail; a soft one has none left to keep.
                val width = fine * if (blur < 0.003f) 1600 else if (blur < 0.010f) 960 else 640
                val scale = (width.toFloat() / full.width).coerceAtMost(1f)
                tone(full, (full.width * scale).roundToInt().coerceAtLeast(1), (full.height * scale).roundToInt().coerceAtLeast(1), blur, style, tokens, full.width.toFloat())
            }
            is StudioInput.Palette -> tone(gradient(input.colors.map(::Color), tokens.ground), 480 * fine, 300 * fine, 0.02f, style, tokens, 480f)
            StudioInput.BuiltIn -> tone(gradient(builtIn(look), tokens.ground), 480 * fine, 300 * fine, 0f, style, tokens, 480f)
        }
        return StudioPicture(image.asComposeImageBitmap(), frosted(image).asComposeImageBitmap())
    }

    private fun flat(color: Color, tokens: BrioTokens): StudioPicture {
        val safe = tokens.ground.copy(alpha = veilFor(color, tokens.ground, tokens.textDim)).compositeOver(color)
        val dot = paint(2, 2) { it.clear(safe.toArgb()) }.asComposeImageBitmap()
        return StudioPicture(dot, dot)
    }

    /** The colours a look has with nothing playing and no picture. */
    private fun builtIn(look: DesktopLook): List<Color> = when (look) {
        DesktopLook.LIQUID_GLASS -> listOf(Color(0xFF2F5378), Color(0xFF7A4A45), Color(0xFF1F5A62))
        DesktopLook.WALLPAPER -> listOf(Color(0xFF3D4F63), Color(0xFF5C5552), Color(0xFF2E3F4C))
        DesktopLook.ATMOSPHERE -> listOf(Color(0xFF7A5236), Color(0xFF3C5366), Color(0xFF5C3A40))
        DesktopLook.PORCELAIN -> listOf(Color(0xFFFFFFFF), Color(0xFFEADFCF), Color(0xFFE3E6E6))
        else -> listOf(Color(0xFF1D2024), Color(0xFF16181B), Color(0xFF131417))
    }

    private fun gradient(colors: List<Color>, ground: Color): Image {
        val spots = listOf(Triple(0.10f, 0.05f, 0.75f), Triple(0.95f, 0.15f, 0.70f), Triple(0.55f, 1.05f, 0.75f))
        return Image.makeFromBitmap(paint(480, 300) { canvas ->
            canvas.clear(ground.toArgb())
            colors.zip(spots).forEach { (color, spot) ->
                val (x, y, reach) = spot
                Shader.makeRadialGradient(480 * x, 300 * y, 480 * reach, intArrayOf(color.toArgb(), color.copy(alpha = 0f).toArgb())).use { shader ->
                    Paint().use { it.shader = shader; it.isDither = true; canvas.drawRect(Rect.makeWH(480f, 300f), it) }
                }
            }
        })
    }

    /** Refuses what is not a picture, or so large that reading it would hurt. */
    private fun read(path: Path): Image {
        require(Files.size(path) <= MAX_FILE_BYTES) { "too large a file" }
        val bytes = Files.readAllBytes(path)
        Data.makeFromBytes(bytes).use { data -> Codec.makeFromData(data).use { require(it.width.toLong() * it.height <= MAX_PIXELS) { "too many pixels" } } }
        return Image.makeFromEncoded(bytes)
    }

    /** [source] at [width] by [height], blurred by [blur] of its width, toned, on the ground and veiled. Closes [source]. */
    private fun tone(source: Image, width: Int, height: Int, blur: Float, style: StudioStyle, tokens: BrioTokens, across: Float): Bitmap = source.use { full ->
        val soft = paint(width, height) { canvas ->
            Paint().use { paint ->
                paint.isDither = true
                paint.colorFilter = ColorFilter.makeMatrix(matrix(style.saturation * 2f, 0.35f + style.brightness * 1.3f))
                val smooth = FilterMipmap(FilterMode.LINEAR, if (across > width) MipmapMode.LINEAR else MipmapMode.NONE)
                canvas.drawImageRect(full, Rect.makeWH(full.width.toFloat(), full.height.toFloat()), Rect.makeWH(width.toFloat(), height.toFloat()), smooth, paint, true)
            }
        }
        val blurred = if (blur * width < 0.6f) soft else blurred(soft, blur * width)
        val ground = tokens.ground
        val thin = ground.copy(alpha = 1f - style.presence)
        val veil = ground.copy(alpha = veilFor(thin.compositeOver(extreme(blurred, tokens.light)), ground, tokens.textDim))
        val done = paint(width, height) { canvas ->
            Image.makeFromBitmap(blurred).use { canvas.drawImage(it, 0f, 0f) }
            Paint().use { it.color = thin.toArgb(); canvas.drawPaint(it) }
            Paint().use { it.color = veil.toArgb(); canvas.drawPaint(it) }
        }
        if (blurred !== soft) blurred.close()
        soft.close()
        done.also { it.setImmutable() }
    }

    private fun blurred(from: Bitmap, sigma: Float): Bitmap = paint(from.width, from.height) { canvas ->
        Image.makeFromBitmap(from).use { image ->
            ImageFilter.makeBlur(sigma, sigma, FilterTileMode.CLAMP).use { filter ->
                Paint().use { it.imageFilter = filter; it.isDither = true; canvas.drawImage(image, 0f, 0f, it) }
            }
        }
    }

    /** A small, much softer copy: what frosted glass leaves of the picture. */
    private fun frosted(from: Bitmap): Bitmap {
        val width = minOf(FROSTED_PX, from.width)
        val height = (from.height * (width.toFloat() / from.width)).roundToInt().coerceAtLeast(1)
        val small = paint(width, height) { canvas ->
            Image.makeFromBitmap(from).use { canvas.drawImageRect(it, Rect.makeWH(from.width.toFloat(), from.height.toFloat()), Rect.makeWH(width.toFloat(), height.toFloat()), FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), null, true) }
        }
        return blurred(small, width * 0.022f).also { small.close(); it.setImmutable() }
    }

    /** The brightest patch of [picture], or the darkest for a light look: where words are hardest to read. */
    private fun extreme(picture: Bitmap, darkest: Boolean): Color {
        val small = paint(SAMPLE, SAMPLE) { canvas ->
            Image.makeFromBitmap(picture).use { canvas.drawImageRect(it, Rect.makeWH(picture.width.toFloat(), picture.height.toFloat()), Rect.makeWH(SAMPLE.toFloat(), SAMPLE.toFloat()), FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), null, true) }
        }
        val colors = List(SAMPLE * SAMPLE) { Color(small.getColor(it % SAMPLE, it / SAMPLE)) }.sortedBy { 0.2126f * it.red + 0.7152f * it.green + 0.0722f * it.blue }
        small.close()
        // A few specks may be past it; a patch the size of a word may not.
        val aside = colors.size / 50
        return if (darkest) colors[aside] else colors[colors.lastIndex - aside]
    }

    private fun matrix(saturation: Float, light: Float): ColorMatrix {
        val r = 0.2126f * (1 - saturation); val g = 0.7152f * (1 - saturation); val b = 0.0722f * (1 - saturation); val s = saturation
        return ColorMatrix(
            (r + s) * light, g * light, b * light, 0f, 0f,
            r * light, (g + s) * light, b * light, 0f, 0f,
            r * light, g * light, (b + s) * light, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
    }

    private fun paint(width: Int, height: Int, draw: (Canvas) -> Unit): Bitmap = Bitmap().also { bitmap ->
        bitmap.allocPixels(ImageInfo.makeN32Premul(width, height))
        Canvas(bitmap).use { it.clear(0); draw(it) }
    }

    /** The colour a cover is remembered by: its most vivid one that is not just a speck. Null when it has none. */
    /** The same, when it is already known or its cover is at hand. */
    fun accentNow(url: String): Color? =
        accents.get(url) ?: DesktopArtworkCache.cached(url.artworkAt(ACCENT_PX), ACCENT_PX)?.let(::vivid)?.also { accents.put(url, it) }

    suspend fun accent(url: String): Color? {
        accents.get(url)?.let { return it }
        val cover = DesktopArtworkCache.load(url.artworkAt(ACCENT_PX), ACCENT_PX) ?: return null
        return withContext(Dispatchers.Default) { vivid(cover) }?.also { accents.put(url, it) }
    }

    internal fun vivid(cover: ImageBitmap): Color? {
        val pixels = IntArray(cover.width * cover.height)
        cover.readPixels(pixels)
        val weight = DoubleArray(HUES); val red = DoubleArray(HUES); val green = DoubleArray(HUES); val blue = DoubleArray(HUES)
        val hsb = FloatArray(3)
        for (index in pixels.indices step 5) {
            val pixel = pixels[index]
            val r = pixel shr 16 and 0xFF; val g = pixel shr 8 and 0xFF; val b = pixel and 0xFF
            java.awt.Color.RGBtoHSB(r, g, b, hsb)
            if (hsb[1] < 0.18f || hsb[2] < 0.16f) continue
            val w = hsb[1].toDouble() * (1.0 - abs(hsb[2] - 0.65f))
            val bin = (hsb[0] * HUES).toInt().coerceIn(0, HUES - 1)
            weight[bin] += w; red[bin] += r * w; green[bin] += g * w; blue[bin] += b * w
        }
        val best = weight.indices.maxBy { weight[it] }
        if (weight[best] < pixels.size / 5 * 0.012) return null
        val w = weight[best] * 255.0
        return Color((red[best] / w).toFloat().coerceIn(0f, 1f), (green[best] / w).toFloat().coerceIn(0f, 1f), (blue[best] / w).toFloat().coerceIn(0f, 1f))
    }

    private const val HUES = 18
    private const val COVER_PX = 256
    private const val ACCENT_PX = 128
    private const val FROSTED_PX = 320
    private const val SAMPLE = 24
    private const val MAX_FILE_BYTES = 80L * 1024 * 1024
    private const val MAX_PIXELS = 80_000_000L
}
