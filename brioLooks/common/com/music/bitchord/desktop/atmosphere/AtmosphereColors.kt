package com.music.bitchord.desktop.atmosphere

import androidx.compose.ui.graphics.ImageBitmap
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.desktop.smallCover
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Three colors a cover is remembered by. */
internal object AtmosphereColors {
    private const val HUES = 18
    private const val PX = 128

    suspend fun of(url: String?): List<Int>? {
        if (url.isNullOrBlank()) return null
        return withContext(Dispatchers.IO) { smallCover(url.artworkAt(PX), PX)?.let(::three) }
    }

    /** The scene's colors, given what the cover holds. */
    fun chosen(scene: AtmosphereScene, cover: List<Int>?): List<Int> = when (scene.coloring) {
        Coloring.CUSTOM -> scene.palette
        Coloring.MONO -> MONO
        Coloring.ALBUM -> cover ?: AtmosphereScene.DEFAULT_PALETTE
    }

    fun three(cover: ImageBitmap): List<Int> = IntArray(cover.width * cover.height).let { cover.readPixels(it); three(it) }

    /**
     * Its three strongest hues that are clearly apart. A cover with fewer has them stretched a little
     * to either side, and one with none, black and white, gives silver.
     */
    fun three(pixels: IntArray): List<Int> {
        val weight = DoubleArray(HUES); val red = DoubleArray(HUES); val green = DoubleArray(HUES); val blue = DoubleArray(HUES)
        val hsb = FloatArray(3)
        var seen = 0
        for (index in pixels.indices step 3) {
            val pixel = pixels[index]
            val r = pixel shr 16 and 0xFF; val g = pixel shr 8 and 0xFF; val b = pixel and 0xFF
            hsbOf(r, g, b, hsb)
            seen++
            if (hsb[1] < 0.16f || hsb[2] < 0.14f) continue
            val w = hsb[1].toDouble() * (1.0 - 0.6 * abs(hsb[2] - 0.7f))
            val bin = (hsb[0] * HUES).toInt().coerceIn(0, HUES - 1)
            weight[bin] += w; red[bin] += r * w; green[bin] += g * w; blue[bin] += b * w
        }
        val picked = ArrayList<Int>()
        for (bin in weight.indices.sortedByDescending { weight[it] }) {
            if (weight[bin] < seen * 0.012 || picked.size == 3) break
            if (picked.any { val gap = abs(it - bin); min(gap, HUES - gap) < 2 }) continue
            picked += bin
        }
        if (picked.isEmpty()) return MONO
        val colors = picked.mapTo(ArrayList()) { rgb((red[it] / weight[it]).toInt(), (green[it] / weight[it]).toInt(), (blue[it] / weight[it]).toInt()) }
        while (colors.size < 3) colors += near(colors[0], if (colors.size == 1) 0.055f else -0.07f)
        return colors
    }

    private fun near(color: Int, turn: Float): Int {
        val hsb = hsbOf(color shr 16 and 0xFF, color shr 8 and 0xFF, color and 0xFF, FloatArray(3))
        return colorOf(hsb[0] + turn, hsb[1] * 0.82f, max(0.35f, hsb[2] * 0.85f))
    }

    private fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
    val MONO = listOf(0xFFC9C6C0.toInt(), 0xFF8F9094.toInt(), 0xFFA9A299.toInt())
}

/** Hue, saturation and brightness, each 0..1, by the sums java.awt.Color does: Android has none of its classes. */
internal fun hsbOf(r: Int, g: Int, b: Int, into: FloatArray): FloatArray {
    val top = max(r, max(g, b)); val low = min(r, min(g, b)); val gap = (top - low).toFloat()
    val saturation = if (top != 0) gap / top.toFloat() else 0f
    var hue = 0f
    if (saturation != 0f) {
        val red = (top - r) / gap; val green = (top - g) / gap; val blue = (top - b) / gap
        hue = (if (r == top) blue - green else if (g == top) 2f + red - blue else 4f + green - red) / 6f
        if (hue < 0) hue += 1f
    }
    into[0] = hue; into[1] = saturation; into[2] = top / 255f
    return into
}

internal fun colorOf(hue: Float, saturation: Float, brightness: Float): Int {
    fun part(x: Float) = (x * 255f + 0.5f).toInt()
    if (saturation == 0f) return part(brightness).let { 0xFF000000.toInt() or (it shl 16) or (it shl 8) or it }
    val h = (hue - floor(hue)) * 6f; val f = h - floor(h)
    val p = part(brightness * (1f - saturation)); val q = part(brightness * (1f - saturation * f)); val t = part(brightness * (1f - saturation * (1f - f))); val v = part(brightness)
    val (r, g, b) = when (h.toInt()) { 0 -> Triple(v, t, p); 1 -> Triple(q, v, p); 2 -> Triple(p, v, t); 3 -> Triple(p, q, v); 4 -> Triple(t, p, v); else -> Triple(v, p, q) }
    return 0xFF000000.toInt() or (r shl 16) or (g shl 8) or b
}
