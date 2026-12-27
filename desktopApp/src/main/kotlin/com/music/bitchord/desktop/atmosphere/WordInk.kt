package com.music.bitchord.desktop.atmosphere

import java.text.BreakIterator
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.FilterBlurMode
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontFeature
import org.jetbrains.skia.FontEdging
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MaskFilter
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Point
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import org.jetbrains.skia.TextBlob
import org.jetbrains.skia.VertexMode
import org.jetbrains.skia.shaper.Shaper
import org.jetbrains.skia.shaper.ShapingOptions

/**
 * One word, shaped once: after that it is only moved, colored and cut, so a frame measures no text. The soft copies and
 * the splinters are pictures of it, made the first time an effect asks for one. Its origin is the left end of its baseline.
 */
internal class WordInk(val text: String, face: String, weight: Int, val em: Float, tracking: Float) : AutoCloseable {
    private val font = Font(LyricFaces.forWord(face, weight, text), em).apply {
        isSubpixel = true; edging = FontEdging.ANTI_ALIAS
        // A font with one weight is made heavier by hand, and only when really asked to.
        isEmboldened = weight > 720 && typeface.let { it != null && it.fontStyle.weight < 600 && it.variationAxes.isNullOrEmpty() && face != LyricFaces.SANS }
    }
    val blob: TextBlob?
    val width: Float
    val ascent: Float
    val descent: Float
    /** Where each letter stands, for what comes letter by letter. */
    val letters: Array<Rect>
    private var pictures: Array<Image?>? = null
    private var pieces: Pieces? = null

    init {
        val line = SHAPER.shapeLine(text, font, if (tracking != 0f) APART else ShapingOptions.DEFAULT)
        ascent = -line.ascent; descent = line.descent
        val cuts = ArrayList<Float>()
        val marks = BreakIterator.getCharacterInstance().also { it.setText(text) }
        var at = marks.first()
        while (at != BreakIterator.DONE) { cuts += line.getCoordAtOffset(at); at = marks.next() }
        val apart = tracking * em
        // Joined and right-to-left writing cannot be pulled apart, and one that a second font had to help is left whole.
        if (apart != 0f && text.none { joined(it) } && cuts.zipWithNext().all { (a, b) -> b >= a } && LyricFaces.covers(font.typeface!!, text)) {
            val glyphs = line.glyphs; val places = line.positions
            blob = TextBlob.makeFromPos(glyphs, Array(glyphs.size) { i -> val x = places[2 * i]; Point(x + apart * max(0, cuts.indexOfLast { it <= x + 0.5f }.coerceAtMost(cuts.size - 2)), places[2 * i + 1]) }, font)
            for (i in cuts.indices) cuts[i] += apart * i
            width = max(0f, line.width + apart * max(0, cuts.size - 1))
        } else { blob = line.textBlob; width = line.width }
        // The outer ones reach out: letters of a script lean over their own edge.
        val over = em * 0.5f
        letters = Array(max(0, cuts.size - 1)) { i ->
            val a = min(cuts[i], cuts[i + 1]); val b = max(cuts[i], cuts[i + 1])
            Rect(if (a <= 0.5f) a - over else a, -ascent - over, if (b >= width - 0.5f) b + over else b, descent + over)
        }
    }

    private val pad = em * 0.55f

    private fun picture(kind: Int): Image {
        val all = pictures ?: arrayOfNulls<Image>(KINDS).also { pictures = it }
        return all[kind] ?: run {
            val share = SHARES[kind]
            val w = ceil((width + 2 * pad) * share).toInt().coerceIn(1, 4096); val h = ceil((ascent + descent + 2 * pad) * share).toInt().coerceIn(1, 2048)
            // Splinters are colored corner by corner, which wants white; the rest take the color of the paint.
            val info = if (kind >= SHEET) ImageInfo.makeN32(w, h, ColorAlphaType.PREMUL) else ImageInfo(w, h, ColorType.ALPHA_8, ColorAlphaType.PREMUL)
            Surface.makeRaster(info).use { surface ->
                surface.canvas.scale(share, share)
                Paint().use { paint ->
                    paint.color = -1
                    if (SIGMAS[kind] > 0f) paint.maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, SIGMAS[kind] * em)
                    blob?.let { surface.canvas.drawTextBlob(it, pad, pad + ascent, paint) }
                }
                surface.makeImageSnapshot()
            }.also { all[kind] = it }
        }
    }

    /** The word out of focus ([HAZE]) or as a light around it ([HALO]). */
    fun soft(canvas: Canvas, kind: Int, paint: Paint, dx: Float = 0f, dy: Float = 0f) {
        val image = picture(kind); val share = SHARES[kind]
        canvas.save()
        canvas.translate(dx - pad, dy - ascent - pad)
        canvas.scale(1 / share, 1 / share)
        canvas.drawImageRect(image, whole(kind, image), whole(kind, image), SamplingMode.LINEAR, paint, true)
        canvas.restore()
    }
    private val wholes = arrayOfNulls<Rect>(KINDS)
    private fun whole(kind: Int, image: Image) = wholes[kind] ?: Rect.makeWH(image.width.toFloat(), image.height.toFloat()).also { wholes[kind] = it }

    /** Makes one picture this [kind] will need, unless it is there. */
    fun warm(kind: Int): Boolean = if (pictures?.get(kind) != null) false else { picture(kind); true }

    /** The word in splinters, [a] of the way apart. */
    fun shatter(canvas: Canvas, a: Float, much: Float, argb: Int, alpha: Float, paint: Paint) = pieces().shatter(canvas, picture(SHEET), a, much, argb, alpha, paint)
    /** The word going up in smoke from one end to the other, [a] of the way gone. */
    fun smoke(canvas: Canvas, a: Float, much: Float, argb: Int, alpha: Float, paint: Paint) = pieces().smoke(canvas, picture(SHEET), picture(MIST), a, much, argb, alpha, paint)

    private fun pieces() = pieces ?: Pieces(width + 2 * pad, ascent + descent + 2 * pad, -pad, -ascent - pad, em, text.hashCode()).also { pieces = it }

    /** Gives the pictures back; they are made again if they are needed. */
    fun cool() { pictures?.forEachIndexed { i, it -> it?.close(); pictures!![i] = null }; pictures = null; pieces = null }
    override fun close() { cool(); font.close() }

    companion object {
        const val HAZE = 0
        const val HALO = 1
        const val SHEET = 2
        const val MIST = 3
        private const val KINDS = 4
        private val SHARES = floatArrayOf(0.5f, 0.25f, 0.66f, 0.4f)
        private val SIGMAS = floatArrayOf(0.055f, 0.17f, 0f, 0.05f)
        private val SHAPER by lazy { Shaper.make() }
        private val APART by lazy { ShapingOptions.DEFAULT.withFeatures(arrayOf(FontFeature("liga", 0), FontFeature("clig", 0))) }
        private fun joined(c: Char): Boolean = c.isLetter() && when (Character.UnicodeScript.of(c.code)) {
            Character.UnicodeScript.LATIN, Character.UnicodeScript.CYRILLIC, Character.UnicodeScript.GREEK, Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA,
            Character.UnicodeScript.KATAKANA, Character.UnicodeScript.HANGUL, Character.UnicodeScript.COMMON -> false
            else -> true
        }
    }
}

/** A word's picture cut into three-cornered pieces. The arrays are filled again for each frame, never made again. */
private class Pieces(w: Float, h: Float, private val left: Float, private val top: Float, private val em: Float, seed: Int) {
    private val columns = (w / em * 4f).roundToInt().coerceIn(4, 18)
    private val rows = 4
    private val count = columns * rows * 2
    private val home = FloatArray(count * 6)
    private val spots = FloatArray(count * 6)
    private val onSheet = FloatArray(count * 6)
    private val colors = IntArray(count * 3)
    private val hands = FloatArray(count * 3)
    private val wide = w; private val tall = h
    private var scaled = 0f

    init {
        val chance = java.util.Random(seed.toLong())
        // The corners are nudged, so no two splinters are alike and the cuts do not show as a grid.
        val grid = Array((columns + 1) * (rows + 1)) { i ->
            val c = i % (columns + 1); val r = i / (columns + 1)
            val x = (c + if (c in 1 until columns) (chance.nextFloat() - 0.5f) * 0.7f else 0f) * w / columns
            val y = (r + if (r in 1 until rows) (chance.nextFloat() - 0.5f) * 0.7f else 0f) * h / rows
            floatArrayOf(x, y)
        }
        var n = 0
        for (r in 0 until rows) for (c in 0 until columns) {
            val a = grid[r * (columns + 1) + c]; val b = grid[r * (columns + 1) + c + 1]; val d = grid[(r + 1) * (columns + 1) + c]; val e = grid[(r + 1) * (columns + 1) + c + 1]
            for (corner in if ((r + c) % 2 == 0) arrayOf(a, b, d, b, e, d) else arrayOf(a, b, e, a, e, d)) { home[n++] = corner[0]; home[n++] = corner[1] }
        }
        for (i in hands.indices) hands[i] = chance.nextFloat()
    }

    private fun corners(share: Float) { if (scaled != share) { for (i in home.indices) onSheet[i] = home[i] * share; scaled = share } }

    private fun draw(canvas: Canvas, sheet: Image, paint: Paint) {
        corners(sheet.width / wide)
        sheet.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR, null).use { shader ->
            paint.shader = shader; paint.color = -1
            canvas.drawVertices(VertexMode.TRIANGLES, spots, colors, onSheet, null, BlendMode.MODULATE, paint)
            paint.shader = null
        }
    }

    private fun place(piece: Int, dx: Float, dy: Float, turn: Float, size: Float, color: Int) {
        val o = piece * 6
        val cx = (home[o] + home[o + 2] + home[o + 4]) / 3; val cy = (home[o + 1] + home[o + 3] + home[o + 5]) / 3
        val c = cos(turn) * size; val s = sin(turn) * size
        for (k in 0..2) {
            val x = home[o + 2 * k] - cx; val y = home[o + 2 * k + 1] - cy
            spots[o + 2 * k] = left + cx + dx + x * c - y * s
            spots[o + 2 * k + 1] = top + cy + dy + x * s + y * c
            colors[piece * 3 + k] = color
        }
    }

    fun shatter(canvas: Canvas, sheet: Image, a: Float, much: Float, argb: Int, alpha: Float, paint: Paint) {
        val rgb = argb and 0xFFFFFF
        for (i in 0 until count) {
            val o = i * 6
            val fx = ((home[o] + home[o + 2] + home[o + 4]) / 3 / wide - 0.5f) * 2; val fy = ((home[o + 1] + home[o + 3] + home[o + 5]) / 3 / tall - 0.5f) * 2
            val r1 = hands[i * 3]; val r2 = hands[i * 3 + 1]; val r3 = hands[i * 3 + 2]
            val dx = em * a * much * (fx * 0.75f + (r1 - 0.5f) * 1.1f)
            val dy = em * a * much * (fy * 0.8f + (r2 - 0.5f) * 0.9f + a * 0.55f)
            val shown = (alpha * (1 - a * (0.55f + 0.45f * r3))).coerceIn(0f, 1f)
            place(i, dx, dy, (r3 - 0.5f) * 3.6f * a * much, 1 - 0.45f * a * r2, ((shown * 255).roundToInt() shl 24) or rgb)
        }
        draw(canvas, sheet, paint)
    }

    fun smoke(canvas: Canvas, sheet: Image, mist: Image, a: Float, much: Float, argb: Int, alpha: Float, paint: Paint) {
        val rgb = argb and 0xFFFFFF
        for (pass in 0..1) {
            for (i in 0 until count) {
                val o = i * 6
                val u = (home[o] + home[o + 2] + home[o + 4]) / 3 / wide
                val r1 = hands[i * 3]; val r2 = hands[i * 3 + 1]
                val k = (a * 1.75f - u * 0.6f - r1 * 0.15f).coerceIn(0f, 1f)
                val dy = -em * k * k * much * (0.55f + 0.7f * r2)
                val dx = em * k * much * (0.16f * sin(u * 9f + k * 3f + r1) + 0.10f)
                val shown = if (pass == 0) 1 - min(1f, k * 3f) else min(1f, k * 3f) * (1 - k) * (1 - k * 0.4f)
                place(i, dx, dy, (r2 - 0.5f) * k * 0.9f, 1 + 1.1f * k, (((alpha * shown).coerceIn(0f, 1f) * 255).roundToInt() shl 24) or rgb)
            }
            draw(canvas, if (pass == 0) sheet else mist, paint)
        }
    }
}
