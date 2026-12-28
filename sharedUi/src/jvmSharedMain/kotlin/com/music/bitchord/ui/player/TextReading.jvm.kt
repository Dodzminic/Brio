package com.music.bitchord.ui.player

import java.lang.Character.UnicodeScript
import java.text.Bidi
import java.text.BreakIterator

actual fun readingWay(code: Int): ReadingWay = when (Character.getDirectionality(code)) {
    Character.DIRECTIONALITY_LEFT_TO_RIGHT -> ReadingWay.LEFT_TO_RIGHT
    Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> ReadingWay.RIGHT_TO_LEFT
    else -> ReadingWay.NEITHER
}

internal actual fun standsAlone(code: Int): Boolean = when (UnicodeScript.of(code)) {
    UnicodeScript.LATIN, UnicodeScript.GREEK, UnicodeScript.CYRILLIC, UnicodeScript.ARMENIAN, UnicodeScript.GEORGIAN,
    UnicodeScript.HANGUL, UnicodeScript.COMMON, UnicodeScript.INHERITED -> true
    else -> false
}

actual fun isSyllable(code: Int): Boolean = when (UnicodeScript.of(code)) {
    UnicodeScript.HAN, UnicodeScript.HIRAGANA, UnicodeScript.KATAKANA, UnicodeScript.HANGUL -> true
    else -> false
}

internal actual fun wordBounds(text: String): IntArray = BreakIterator.getWordInstance().boundsIn(text)
actual fun letterBoundsOf(word: String): IntArray = BreakIterator.getCharacterInstance().boundsIn(word)

private fun BreakIterator.boundsIn(text: String): IntArray {
    setText(text)
    return generateSequence(first()) { next().takeIf { it != BreakIterator.DONE } }.toList().toIntArray()
}

internal actual fun readingLevels(text: String): ByteArray? {
    if (!Bidi.requiresBidi(text.toCharArray(), 0, text.length)) return null
    val bidi = Bidi(text, Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT)
    return ByteArray(text.length) { bidi.getLevelAt(it).toByte() }
}

actual fun hasCapitals(code: Int): Boolean = when (UnicodeScript.of(code)) { UnicodeScript.LATIN, UnicodeScript.CYRILLIC, UnicodeScript.GREEK -> true; else -> false }
actual fun isIdeograph(code: Int): Boolean = Character.isIdeographic(code)
actual fun drawnApart(code: Int): Boolean = hasCapitals(code) || isSyllable(code) || UnicodeScript.of(code) == UnicodeScript.COMMON
