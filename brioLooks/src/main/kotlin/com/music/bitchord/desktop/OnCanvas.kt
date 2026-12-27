package com.music.bitchord.desktop

import android.graphics.Bitmap
import android.graphics.RectF
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ClipMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Path
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode

// What the rendered machines ask of a canvas, by the names they use. Only the window's thread and the ones that prepare
// pictures draw, each on a canvas of its own, so what is kept to be used again is kept for each thread.

private class Hand { val from = android.graphics.Rect(); val to = RectF(); val path = android.graphics.Path(); val paint = Paint().own }
private val hands = object : ThreadLocal<Hand>() { override fun initialValue() = Hand() }
private fun hand() = hands.get()!!

@Suppress("UNUSED_PARAMETER")
internal fun Canvas.drawImageRect(image: Image, src: Rect, dst: Rect, sampling: SamplingMode, paint: Paint?, strict: Boolean) {
    val hand = hand()
    hand.from.set(src.left.toInt(), src.top.toInt(), Math.round(src.right), Math.round(src.bottom))
    hand.to.set(dst.left, dst.top, dst.right, dst.bottom)
    if (sampling.mipmaps && !image.own.hasMipMap()) image.own.setHasMipMap(true)
    onThis(image) { drawBitmap(it, hand.from, hand.to, paint?.own ?: hand.paint) }
}
internal fun Canvas.drawImage(image: Image, x: Float, y: Float, paint: Paint? = null) = onThis(image) { drawBitmap(it, x, y, paint?.own ?: hand().paint) }

/** A picture that lives with the graphics card has to come back to be drawn into another picture. */
private inline fun Canvas.onThis(image: Image, draw: (Bitmap) -> Unit) {
    if (isHardwareAccelerated || image.own.config != Bitmap.Config.HARDWARE) return draw(image.own)
    val back = checkNotNull(image.own.copy(Bitmap.Config.ARGB_8888, false)) { "A picture could not be read back" }
    draw(back)
    back.recycle()
}

internal fun Canvas.saveLayer(bounds: Rect, paint: Paint) = saveLayer(RectF(bounds.left, bounds.top, bounds.right, bounds.bottom), paint.own)
@Suppress("UNUSED_PARAMETER")
internal fun Canvas.clipRRect(shape: RRect, mode: ClipMode, antiAlias: Boolean) {
    val path = hand().path.apply { rewind(); addRoundRect(shape.x, shape.y, shape.x + shape.w, shape.y + shape.h, shape.radius, shape.radius, android.graphics.Path.Direction.CW) }
    if (mode == ClipMode.INTERSECT) clipPath(path) else clipOutPath(path)
}
internal fun Canvas.drawRRect(shape: RRect, paint: Paint) = drawRoundRect(shape.x, shape.y, shape.x + shape.w, shape.y + shape.h, shape.radius, shape.radius, paint.own)
internal fun Canvas.drawRect(rect: Rect, paint: Paint) = drawRect(rect.left, rect.top, rect.right, rect.bottom, paint.own)
internal fun Canvas.drawCircle(x: Float, y: Float, radius: Float, paint: Paint) = drawCircle(x, y, radius, paint.own)
internal fun Canvas.drawLine(x0: Float, y0: Float, x1: Float, y1: Float, paint: Paint) = drawLine(x0, y0, x1, y1, paint.own)
internal fun Canvas.drawPath(path: Path, paint: Paint) = drawPath(path.own, paint.own)
