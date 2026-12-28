package com.music.bitchord.ui.player

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.Foundation.NSMakeRange
import platform.Foundation.NSString
import platform.Foundation.NSStringEnumerationByWords
import platform.Foundation.enumerateSubstringsInRange
import platform.Foundation.rangeOfComposedCharacterSequenceAtIndex

actual fun readingWay(code: Int) = plainReadingWay(code)
internal actual fun standsAlone(code: Int) = plainStandsAlone(code)
actual fun isSyllable(code: Int) = plainIsSyllable(code)
internal actual fun readingLevels(text: String) = plainReadingLevels(text)

@OptIn(ExperimentalForeignApi::class)
@Suppress("CAST_NEVER_SUCCEEDS")
internal actual fun wordBounds(text: String): IntArray {
    val starts = ArrayList<Int>()
    (text as NSString).enumerateSubstringsInRange(NSMakeRange(0u, text.length.toULong()), NSStringEnumerationByWords) { _, range, _, _ ->
        starts += range.useContents { location.toInt() }
    }
    return (listOf(0) + starts + text.length).distinct().toIntArray()
}

@OptIn(ExperimentalForeignApi::class)
@Suppress("CAST_NEVER_SUCCEEDS")
actual fun letterBoundsOf(word: String): IntArray {
    val bounds = arrayListOf(0)
    while (bounds.last() < word.length) bounds += (word as NSString).rangeOfComposedCharacterSequenceAtIndex(bounds.last().toULong()).useContents { (location + length).toInt() }
    return bounds.toIntArray()
}
actual fun hasCapitals(code: Int) = plainHasCapitals(code)
actual fun isIdeograph(code: Int) = plainIsIdeograph(code)
actual fun drawnApart(code: Int) = plainDrawnApart(code)
