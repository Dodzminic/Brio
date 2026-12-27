package org.jetbrains.skia

import android.graphics.BlendMode as AndroidBlend
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Typeface
import android.os.Build

/*
 * The few names of the desktop's drawing library that Brio's lyric engine speaks, said again with Android's own. With
 * them LyricStage.kt runs on Android without a changed line. What it calls on a canvas is in OnCanvas.kt, in its package.
 */

typealias Canvas = android.graphics.Canvas

enum class BlendMode { SRC_OVER, SCREEN }
enum class ClipMode { INTERSECT }
enum class PaintMode { FILL, STROKE }
enum class PaintStrokeJoin { ROUND }

class Rect(val left: Float, val top: Float, val right: Float, val bottom: Float)
class Matrix44(vararg val mat: Float)

class Paint {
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
            if (Build.VERSION.SDK_INT >= 29) own.blendMode = if (value == BlendMode.SCREEN) AndroidBlend.SCREEN else null
            else own.xfermode = if (value == BlendMode.SCREEN) PorterDuffXfermode(PorterDuff.Mode.SCREEN) else null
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
