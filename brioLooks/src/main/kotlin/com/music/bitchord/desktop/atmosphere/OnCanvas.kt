package com.music.bitchord.desktop.atmosphere

import android.graphics.Matrix
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ClipMode
import org.jetbrains.skia.Matrix44
import org.jetbrains.skia.Paint
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.TextBlob

// What the lyric engine asks of a canvas, by the names it uses. They stand in its package, where it finds them unasked.

internal fun Canvas.drawTextBlob(blob: TextBlob, x: Float, y: Float, paint: Paint) { blob.dress(paint.own); drawText(blob.text, x, y, paint.own) }
internal fun Canvas.drawRect(rect: Rect, paint: Paint) = drawRect(rect.left, rect.top, rect.right, rect.bottom, paint.own)
@Suppress("UNUSED_PARAMETER")
internal fun Canvas.clipRect(rect: Rect, mode: ClipMode, antiAlias: Boolean) { clipRect(rect.left, rect.top, rect.right, rect.bottom) }

private val flat = Matrix()
private val nine = FloatArray(9)
/** Everything drawn is flat, so of the four by four only what concerns x, y and nearness is left. */
internal fun Canvas.concat(matrix: Matrix44) {
    val m = matrix.mat
    nine[0] = m[0]; nine[1] = m[1]; nine[2] = m[3]
    nine[3] = m[4]; nine[4] = m[5]; nine[5] = m[7]
    nine[6] = m[12]; nine[7] = m[13]; nine[8] = m[15]
    flat.setValues(nine)
    concat(flat)
}
internal fun Canvas.drawRRect(shape: RRect, paint: Paint) = drawRoundRect(shape.x, shape.y, shape.x + shape.w, shape.y + shape.h, shape.radius, shape.radius, paint.own)
