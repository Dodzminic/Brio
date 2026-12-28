package com.music.bitchord.desktop.refined

import kotlin.math.pow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Everything the Refined look is measured and coloured by. A Studio look replaces this one value. */
@Immutable
internal data class BrioTokens(
    val ground: Color = Color(0xFF111419),
    val panel: Color = Color(0xFF1B1E24),
    val raised: Color = Color(0xFF292E35),
    val text: Color = Color(0xFFE8ECF1),
    val textSoft: Color = Color(0xFFB8BDC5),
    val textDim: Color = Color(0xFF98A6B8),
    /** The filled accent, and what is written on it. */
    val ownAccent: Color = Color(0xFFE8ECF1),
    val ownOnAccent: Color = Color(0xFF111419),
    val danger: Color = Color(0xFFFF6961),
    val edge: Color = Color(0x1FE8ECF1),
    val hover: Color = Color(0x14E8ECF1),
    val ownSelected: Color = Color(0x24E8ECF1),
    val gutter: Dp = 28.dp,
    val gap: Dp = 16.dp,
    val control: Dp = 40.dp,
    val rowCompact: Dp = 48.dp,
    val rowComfortable: Dp = 56.dp,
    val radius: Dp = 8.dp,
    val radiusLarge: Dp = 12.dp,
    /** Dark words on light surfaces. */
    val light: Boolean = false,
    /** A Studio look's surfaces; null for Refined, whose panels are plain. */
    val material: StudioMaterial? = null,
    /** The album's accent, where the look follows it. */
    val live: StudioAccent? = null,
) {
    val accent: Color get() = live?.color ?: ownAccent
    val onAccent: Color get() = live?.on ?: ownOnAccent
    /** Behind the row that is open; a Studio look lights it with the accent. */
    val selected: Color get() = if (material != null) accent.copy(alpha = if (light) 0.13f else 0.20f) else ownSelected
    /** A tile lying on the page: a stat, a folder, a compact card. */
    val tile: Color get() = if (light) panel.copy(alpha = 0.82f) else raised.copy(alpha = 0.42f)
    val shape get() = RoundedCornerShape(radius)
    val shapeLarge get() = RoundedCornerShape(radiusLarge)
}

internal val LocalBrioTokens = staticCompositionLocalOf { BrioTokens() }

/** WCAG contrast between two opaque colours, 1 to 21. */
internal fun contrast(a: Color, b: Color): Float {
    fun channel(c: Float) = if (c <= 0.03928f) c / 12.92f else ((c + 0.055f) / 1.055f).toDouble().pow(2.4).toFloat()
    fun light(c: Color) = 0.2126f * channel(c.red) + 0.7152f * channel(c.green) + 0.0722f * channel(c.blue)
    val (hi, lo) = listOf(light(a), light(b)).sortedDescending()
    return (hi + 0.05f) / (lo + 0.05f)
}
