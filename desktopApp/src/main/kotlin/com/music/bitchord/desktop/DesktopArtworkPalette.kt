package com.music.bitchord.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import com.music.bitchord.data.model.artworkAt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DesktopArtworkPalette(
    val primary: Color,
    val secondary: Color,
) {
    companion object {
        val Default = DesktopArtworkPalette(Color(0xFFFF375F), Color(0xFF4E6DFF))
    }
}

private const val PALETTE_SOURCE_PX = 120

/** Colours already worked out, so a cover seen before never shows the default ones first. */
internal val coverPalettes = DesktopByteBudgetLru<DesktopArtworkPalette>(256) { 1L }

@Composable
fun rememberDesktopArtworkPalette(url: String?): DesktopArtworkPalette {
    val palette by produceState(url?.let(coverPalettes::get) ?: DesktopArtworkPalette.Default, key1 = url) {
        val known = url?.let(coverPalettes::get)
        value = known ?: DesktopArtworkPalette.Default
        if (known != null || url == null) return@produceState
        // An average needs no more than a thumbnail.
        val cover = withContext(Dispatchers.IO) {
            DesktopArtworkCache.load(url.artworkAt(PALETTE_SOURCE_PX), PALETTE_SOURCE_PX)
        } ?: return@produceState
        value = withContext(Dispatchers.Default) { DesktopArtworkPalette.from(cover) }.also { coverPalettes.put(url, it) }
    }
    return palette
}

private fun DesktopArtworkPalette.Companion.from(bitmap: ImageBitmap?): DesktopArtworkPalette {
    if (bitmap == null || bitmap.width == 0 || bitmap.height == 0) return DesktopArtworkPalette.Default
    val pixels = IntArray(bitmap.width * bitmap.height)
    bitmap.readPixels(pixels)
    var red = 0L
    var green = 0L
    var blue = 0L
    var count = 0L
    pixels.forEachIndexed { index, pixel ->
        if (index % 16 == 0) {
            red += pixel shr 16 and 0xFF
            green += pixel shr 8 and 0xFF
            blue += pixel and 0xFF
            count++
        }
    }
    if (count == 0L) return DesktopArtworkPalette.Default
    val average = Color(
        red = (red / count).toFloat() / 255f,
        green = (green / count).toFloat() / 255f,
        blue = (blue / count).toFloat() / 255f,
    )
    return DesktopArtworkPalette(
        primary = average.copy(alpha = 1f),
        secondary = Color(
            red = (average.red * 0.55f + 0.22f).coerceAtMost(1f),
            green = (average.green * 0.45f + 0.18f).coerceAtMost(1f),
            blue = (average.blue * 0.70f + 0.24f).coerceAtMost(1f),
        ),
    )
}
