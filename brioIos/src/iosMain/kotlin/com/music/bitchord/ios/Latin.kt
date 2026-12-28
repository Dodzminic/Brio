@file:OptIn(ExperimentalForeignApi::class)

package com.music.bitchord.ios

import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreFoundation.CFRangeMake
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.CFStringTokenizerAdvanceToNextToken
import platform.CoreFoundation.CFStringTokenizerCopyCurrentTokenAttribute
import platform.CoreFoundation.CFStringTokenizerCreate
import platform.CoreFoundation.CFStringTokenizerGetCurrentTokenRange
import platform.CoreFoundation.kCFStringTokenizerAttributeLatinTranscription
import platform.CoreFoundation.kCFStringTokenizerUnitWordBoundary
import platform.CoreFoundation.CFLocaleRef
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSLocale
import platform.Foundation.NSString
import platform.Foundation.NSStringTransformToLatin
import platform.Foundation.create
import platform.Foundation.stringByApplyingTransform
import kotlinx.cinterop.useContents

/** Lyrics in Latin letters, made on the device by Apple's own tables; nothing is sent anywhere. */
internal object Latin {
    fun needed(text: String) = text.any { it.isLetter() && it !in '\u0000'..'\u024F' && it !in '\u1E00'..'\u1EFF' }

    /** Kanji are read the Japanese way only where the song has kana; everywhere else they are Chinese. */
    fun of(lines: List<String>): List<String> {
        val japanese = lines.any { line -> line.any { it in '\u3040'..'\u30FF' } }
        return lines.map { if (!needed(it)) it else if (japanese) read(it) else NSString.create(string = it).stringByApplyingTransform(NSStringTransformToLatin, false) ?: it }
    }

    private fun read(line: String): String {
        val text = CFBridgingRetain(line)
        val where = CFBridgingRetain(NSLocale("ja"))
        @Suppress("UNCHECKED_CAST")
        val words = CFStringTokenizerCreate(null, text as CFStringRef?, CFRangeMake(0, line.length.toLong()), kCFStringTokenizerUnitWordBoundary, where as CFLocaleRef?)
        try {
            val out = ArrayList<String>()
            while (CFStringTokenizerAdvanceToNextToken(words) != 0uL) {
                val latin = CFBridgingRelease(CFStringTokenizerCopyCurrentTokenAttribute(words, kCFStringTokenizerAttributeLatinTranscription)) as? String
                out += latin ?: CFStringTokenizerGetCurrentTokenRange(words).useContents { line.substring(location.toInt(), (location + length).toInt()) }
            }
            return out.filter { it.isNotBlank() }.joinToString(" ")
        } finally { CFRelease(words); CFRelease(where); CFRelease(text) }
    }
}
