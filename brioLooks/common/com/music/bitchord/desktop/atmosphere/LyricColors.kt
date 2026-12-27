package com.music.bitchord.desktop.atmosphere

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.music.bitchord.data.lyrics.LyricLine

/** The chosen color, or a light touch of the scene's own: words are read first and looked at second. */
internal fun wordsColor(look: WordsLook, colors: List<Int>): Color =
    if (look.highlight != 0) Color(look.highlight) else {
        val lead = Color(colors.firstOrNull() ?: 0xFFEDE8E1.toInt())
        val top = maxOf(lead.red, lead.green, lead.blue, 0.05f)
        lerp(Color(0xFFFFFBF5), Color(lead.red / top, lead.green / top, lead.blue / top), 0.34f)
    }

/** The scene's second color, strong enough for a thin line. */
internal fun secondColor(colors: List<Int>): Color = Color(colors.getOrNull(1) ?: 0xFF7D776F.toInt()).let { val top = maxOf(it.red, it.green, it.blue, 0.05f); if (top >= 0.55f) it else Color(it.red / top * 0.55f, it.green / top * 0.55f, it.blue / top * 0.55f) }

/** Whether somebody is singing at [now], as far as the lyrics know. */
internal fun singingAt(lines: List<LyricLine>?, now: Long): Boolean {
    if (lines.isNullOrEmpty()) return true
    val at = lineAt(lines, now + 500)
    return at >= 0 && !lines[at].isGap && now < endOf(lines, at) + 2_500
}
