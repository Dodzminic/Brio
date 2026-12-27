package org.jetbrains.skia

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlendMode as AndroidBlend
import android.graphics.BlurMaskFilter
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.os.Build
import kotlin.math.max

/*
 * The few names of the desktop's drawing library that Brio's lyric engine and its rendered machines speak, said again
 * with Android's own. With them the files in brioLooks/common run on Android without a changed line. What they call on a
 * canvas is in the two OnCanvas.kt, in their own packages, where it is found unasked.
 */

typealias Canvas = android.graphics.Canvas

enum class BlendMode(internal val old: PorterDuff.Mode) {
    SRC_OVER(PorterDuff.Mode.SRC_OVER), SCREEN(PorterDuff.Mode.SCREEN), MULTIPLY(PorterDuff.Mode.MULTIPLY),
    DST_IN(PorterDuff.Mode.DST_IN), SRC_IN(PorterDuff.Mode.SRC_IN), PLUS(PorterDuff.Mode.ADD),
}
enum class ClipMode { INTERSECT, DIFFERENCE }
enum class PaintMode { FILL, STROKE }
enum class PaintStrokeJoin { ROUND }
enum class FilterTileMode { DECAL }
enum class FilterBlurMode { NORMAL }
enum class FilterMode { LINEAR }
enum class MipmapMode { LINEAR }

open class SamplingMode(internal val mipmaps: Boolean) { companion object { val LINEAR = SamplingMode(false); val MITCHELL = SamplingMode(false) } }
@Suppress("UNUSED_PARAMETER")
class FilterMipmap(filter: FilterMode, mipmap: MipmapMode) : SamplingMode(true)

class Rect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    companion object {
        fun makeWH(w: Float, h: Float) = Rect(0f, 0f, w, h)
        fun makeLTRB(l: Float, t: Float, r: Float, b: Float) = Rect(l, t, r, b)
        fun makeXYWH(x: Float, y: Float, w: Float, h: Float) = Rect(x, y, x + w, y + h)
    }
}
class RRect(val x: Float, val y: Float, val w: Float, val h: Float, val radius: Float) {
    companion object { fun makeXYWH(x: Float, y: Float, w: Float, h: Float, radius: Float) = RRect(x, y, w, h, radius) }
}
class Matrix44(vararg val mat: Float)

/** These hold nothing that has to be given back on Android; they close because the desktop's do. */
class Shader internal constructor(val own: android.graphics.Shader) : AutoCloseable {
    override fun close() = Unit
    companion object {
        fun makeLinearGradient(x0: Float, y0: Float, x1: Float, y1: Float, colors: IntArray) = Shader(LinearGradient(x0, y0, x1, y1, colors, null, android.graphics.Shader.TileMode.CLAMP))
        fun makeSweepGradient(x: Float, y: Float, colors: IntArray, positions: FloatArray) = Shader(SweepGradient(x, y, colors, positions))
    }
}
class PathEffect internal constructor(val own: android.graphics.PathEffect) : AutoCloseable {
    override fun close() = Unit
    companion object { fun makeDash(intervals: FloatArray, phase: Float) = PathEffect(DashPathEffect(intervals, phase)) }
}
class ColorFilter internal constructor(val own: android.graphics.ColorFilter) {
    companion object {
        fun makeBlend(color: Int, mode: BlendMode) = ColorFilter(PorterDuffColorFilter(color, mode.old))
        /** How light a point is becomes how solid it is. */
        val luma = ColorFilter(ColorMatrixColorFilter(floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0.2126f, 0.7152f, 0.0722f, 0f, 0f)))
    }
}
object Color { const val BLACK = 0xFF000000.toInt() }
class MaskFilter internal constructor(val own: android.graphics.MaskFilter) {
    companion object {
        @Suppress("UNUSED_PARAMETER")
        fun makeBlur(mode: FilterBlurMode, sigma: Float) = MaskFilter(blur(sigma))
    }
}
// Android counts a blur by its reach, Skia by its spread.
private fun blur(sigma: Float) = BlurMaskFilter(max(0.1f, (sigma - 0.5f) / 0.57735f), BlurMaskFilter.Blur.NORMAL)

/** Only the blur of a plain shape is asked for, which Android has as a mask. */
class ImageFilter internal constructor(val own: android.graphics.MaskFilter) : AutoCloseable {
    override fun close() = Unit
    companion object {
        @Suppress("UNUSED_PARAMETER")
        fun makeBlur(x: Float, y: Float, tile: FilterTileMode) = ImageFilter(blur(x))
    }
}

class Path : AutoCloseable {
    val own = android.graphics.Path()
    fun moveTo(x: Float, y: Float) = apply { own.moveTo(x, y) }
    fun lineTo(x: Float, y: Float) = apply { own.lineTo(x, y) }
    fun closePath() = apply { own.close() }
    override fun close() = Unit
}

class Paint : AutoCloseable {
    val own = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.SUBPIXEL_TEXT_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
    var isAntiAlias: Boolean
        get() = own.isAntiAlias
        set(value) { own.isAntiAlias = value }
    var color by own::color
    var strokeWidth by own::strokeWidth
    var mode = PaintMode.FILL
        set(value) { field = value; own.style = if (value == PaintMode.STROKE) android.graphics.Paint.Style.STROKE else android.graphics.Paint.Style.FILL }
    var strokeJoin = PaintStrokeJoin.ROUND
        set(value) { field = value; own.strokeJoin = android.graphics.Paint.Join.ROUND }
    var blendMode = BlendMode.SRC_OVER
        set(value) {
            field = value
            if (Build.VERSION.SDK_INT >= 29) own.blendMode = if (value == BlendMode.SRC_OVER) null else AndroidBlend.valueOf(value.name)
            else own.xfermode = if (value == BlendMode.SRC_OVER) null else PorterDuffXfermode(value.old)
        }
    var shader: Shader? = null
        set(value) { field = value; own.shader = value?.own }
    var colorFilter: ColorFilter? = null
        set(value) { field = value; own.colorFilter = value?.own }
    var pathEffect: PathEffect? = null
        set(value) { field = value; own.pathEffect = value?.own }
    var alpha by own::alpha
    var maskFilter: MaskFilter? = null
        set(value) { field = value; own.maskFilter = value?.own }
    var imageFilter: ImageFilter? = null
        set(value) { field = value; own.maskFilter = value?.own }
    fun setAlphaf(alpha: Float) { own.alpha = (alpha * 255 + 0.5f).toInt().coerceIn(0, 255) }
    override fun close() = Unit
}

/** A picture. Once it is finished it lives with the graphics card alone, not a second time in the app's own memory. */
class Image internal constructor(val own: Bitmap) : AutoCloseable {
    val width get() = own.width
    val height get() = own.height
    override fun close() = own.recycle()
    companion object {
        fun makeFromEncoded(bytes: ByteArray) = Image(checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size)) { "A picture could not be read" })
        fun makeFromBitmap(bitmap: Bitmap) = Image(bitmap.withTheCard())
    }
}

internal fun Bitmap.withTheCard(): Bitmap = if (config == Bitmap.Config.HARDWARE) this else copy(Bitmap.Config.HARDWARE, false) ?: this

class Surface private constructor(private val sheet: Bitmap) : AutoCloseable {
    val canvas = android.graphics.Canvas(sheet)
    fun makeImageSnapshot(): Image = Image(sheet.withTheCard())
    // Not recycled: where the card would not take a copy, the picture is this very sheet.
    override fun close() = Unit
    companion object {
        fun makeRasterN32Premul(width: Int, height: Int): Surface {
            // Below Android 10 colors cannot be multiplied the way the renders need: the drawn machines stand in for them there.
            check(Build.VERSION.SDK_INT >= 29) { "The rendered machines need Android 10" }
            return Surface(Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888))
        }
    }
}

/** Only ever used to measure a word before it is set. */
class Font(typeface: Typeface, size: Float) : AutoCloseable {
    private val paint = android.graphics.Paint(android.graphics.Paint.SUBPIXEL_TEXT_FLAG).apply { this.typeface = typeface; textSize = size }
    fun measureTextWidth(text: String): Float = paint.measureText(text)
    fun measureText(text: String): Rect = android.graphics.Rect().also { paint.getTextBounds(text, 0, text.length, it) }.let { Rect(it.left.toFloat(), it.top.toFloat(), it.right.toFloat(), it.bottom.toFloat()) }
    override fun close() = Unit
}

/** A word and the letters it is drawn in. Android keeps the shaping of recent words itself. */
class TextBlob(val text: String, val typeface: Typeface, val size: Float, val tracking: Float, val heavier: Boolean) {
    fun dress(paint: android.graphics.Paint) {
        if (paint.typeface !== typeface) paint.typeface = typeface
        if (paint.textSize != size) paint.textSize = size
        if (paint.letterSpacing != tracking) paint.letterSpacing = tracking
        if (paint.isFakeBoldText != heavier) paint.isFakeBoldText = heavier
    }
}
