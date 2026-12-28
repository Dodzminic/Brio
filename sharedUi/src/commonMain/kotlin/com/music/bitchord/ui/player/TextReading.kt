package com.music.bitchord.ui.player

/** What the lyrics need to know about letters of every script. Java knows it on Windows and Android; Apple's text system and the tables here on the iPhone. */
enum class ReadingWay { LEFT_TO_RIGHT, RIGHT_TO_LEFT, NEITHER }

/** Which way the sign [code] is read; [ReadingWay.NEITHER] for spaces, digits and punctuation. */
expect fun readingWay(code: Int): ReadingWay
/** Scripts whose letters are separate shapes, so they can move one by one. */
internal expect fun standsAlone(code: Int): Boolean
/** A sign that is sung as a whole syllable. */
expect fun isSyllable(code: Int): Boolean
/** A letter that has a capital form in Latin, Greek or Cyrillic. */
expect fun hasCapitals(code: Int): Boolean
/** A sign that stands for a word, written without spaces. */
expect fun isIdeograph(code: Int): Boolean
/** A letter that can be moved away from its neighbours without breaking a joined line. */
expect fun drawnApart(code: Int): Boolean
/** Where words begin and end, first and last included. */
internal expect fun wordBounds(text: String): IntArray
/** Where whole signs begin and end, marks kept with their letter. */
expect fun letterBoundsOf(word: String): IntArray
/** For every place in [text] how deep it lies in text read the other way; null when all of it reads left to right. */
internal expect fun readingLevels(text: String): ByteArray?

internal fun codePointIn(text: CharSequence, at: Int): Int {
    val high = text[at]
    val low = if (high.isHighSurrogate() && at + 1 < text.length) text[at + 1] else return high.code
    return if (low.isLowSurrogate()) 0x10000 + ((high.code - 0xD800) shl 10) + (low.code - 0xDC00) else high.code
}
internal fun charsOf(code: Int) = if (code >= 0x10000) 2 else 1

/** Turns every run around that reads the other way, the deepest first: [order] from [start] to [end] becomes what the eye meets from left to right. */
internal fun putInReadingOrder(levels: ByteArray, order: IntArray, start: Int, end: Int) {
    val deepest = (start until end).maxOfOrNull { levels[it].toInt() } ?: return
    for (level in deepest downTo 1) {
        var at = start
        while (at < end) {
            if (levels[order[at]] < level) { at++; continue }
            var stop = at
            while (stop < end && levels[order[stop]] >= level) stop++
            order.reverse(at, stop)
            at = stop
        }
    }
}

// The tables the iPhone reads from. Here and not in its own folder, so they are tested against Java's on this PC.

internal fun plainReadingWay(code: Int): ReadingWay = when {
    code in 0x0590..0x08FF -> if (code in 0x0660..0x0669 || code in 0x0591..0x05BD || code in 0x064B..0x065F || code in 0x0610..0x061A || code in 0x06D6..0x06DC || code in 0x0600..0x0605 || code == 0x060C || code in 0x0606..0x0607 || code in 0x060E..0x060F || code == 0x0670 || code in 0x06DD..0x06E4 && code != 0x06E5 || code in 0x06E7..0x06ED || code in 0x06F0..0x06F9 || code == 0x05BF || code in 0x05C1..0x05C2 || code in 0x05C4..0x05C5 || code == 0x05C7 || code == 0x066A || code in 0x066B..0x066C) ReadingWay.NEITHER else ReadingWay.RIGHT_TO_LEFT
    code in 0xFB1D..0xFDFF || code in 0xFE70..0xFEFC || code in 0x10800..0x10FFF || code in 0x1E800..0x1EFFF -> ReadingWay.RIGHT_TO_LEFT
    code < 0x80 -> if (code.toChar() in 'a'..'z' || code.toChar() in 'A'..'Z') ReadingWay.LEFT_TO_RIGHT else ReadingWay.NEITHER
    code < 0x10000 -> if (code.toChar().isLetter() || code.toChar().category == CharCategory.COMBINING_SPACING_MARK) ReadingWay.LEFT_TO_RIGHT else ReadingWay.NEITHER
    code in 0x1F000..0x1FAFF -> ReadingWay.NEITHER
    else -> ReadingWay.LEFT_TO_RIGHT
}

private val HANGUL = listOf(0x1100..0x11FF, 0x3131..0x318E, 0xA960..0xA97C, 0xAC00..0xD7A3, 0xD7B0..0xD7FB, 0xFFA0..0xFFDC)
private val KANA = listOf(0x3041..0x3096, 0x309D..0x309F, 0x30A1..0x30FA, 0x30FD..0x30FF, 0x31F0..0x31FF, 0xFF66..0xFF6F, 0xFF71..0xFF9D)
private val HAN = listOf(0x2E80..0x2FD5, 0x3005..0x3005, 0x3007..0x3007, 0x3021..0x3029, 0x3038..0x303B, 0x3400..0x4DBF, 0x4E00..0x9FFF, 0xF900..0xFAD9, 0x20000..0x323AF)

internal fun plainIsSyllable(code: Int) = (HANGUL + KANA + HAN).any { code in it }

internal fun plainHasCapitals(code: Int) = code < 0x10000 && code.toChar().isLetter() && (code < 0x0530 || code in 0x1C80..0x1C8F || code in 0x1D00..0x1FFF || code in 0x2C60..0x2C7F || code in 0xA640..0xA69F || code in 0xA720..0xA7FF || code in 0xFB00..0xFB06 || code in 0xFF21..0xFF5A)
internal fun plainIsIdeograph(code: Int) = code in 0x3006..0x3007 || code in 0x3021..0x3029 || code in 0x3038..0x303A || code in 0x3400..0x4DBF || code in 0x4E00..0x9FFF || code in 0xF900..0xFAD9 || code in 0x20000..0x323AF
internal fun plainDrawnApart(code: Int) = plainHasCapitals(code) || plainIsSyllable(code) || code == 0x30FC || code == 0xFF70

internal fun plainStandsAlone(code: Int): Boolean = when {
    // Latin, Greek, Cyrillic, Armenian and the marks and signs between them
    code < 0x0590 -> true
    code in 0x10A0..0x10FF || code in 0x1C80..0x1CBF || code in 0x1D00..0x1FFF -> true
    HANGUL.any { code in it } -> true
    KANA.any { code in it } || HAN.any { code in it } -> false
    // Punctuation, currency, arrows, symbols and pictures belong to no script
    code in 0x2000..0x2BFF || code in 0x3000..0x303F || code in 0x2C60..0x2C7F || code in 0x2DE0..0x2E7F || code in 0xA640..0xA69F || code in 0xA720..0xA7FF || code in 0xFB00..0xFB17 || code in 0xFE00..0xFE6F || code in 0xFF00..0xFF65 || code in 0x1D000..0x1D7FF || code in 0x1F000..0x1FAFF -> true
    else -> false
}

/** Words of one way of reading after the way of the first letter; signs take the side of what is around them. */
internal fun plainReadingLevels(text: String): ByteArray? {
    val ways = Array(text.length) { ReadingWay.NEITHER }
    var at = 0
    while (at < text.length) {
        val code = codePointIn(text, at)
        repeat(charsOf(code)) { ways[at + it] = plainReadingWay(code) }
        at += charsOf(code)
    }
    if (ReadingWay.RIGHT_TO_LEFT !in ways) return null
    val base = ways.first { it != ReadingWay.NEITHER }
    val levels = ByteArray(text.length)
    var before = base
    for (i in text.indices) {
        val way = when {
            ways[i] != ReadingWay.NEITHER -> ways[i].also { before = it }
            text[i].isDigit() -> ReadingWay.LEFT_TO_RIGHT
            else -> before.takeIf { side -> ways.drop(i).firstOrNull { it != ReadingWay.NEITHER } == side } ?: base
        }
        levels[i] = if (way == ReadingWay.RIGHT_TO_LEFT) 1 else if (base == ReadingWay.RIGHT_TO_LEFT || (text[i].isDigit() && before == ReadingWay.RIGHT_TO_LEFT)) 2 else 0
    }
    return levels
}
