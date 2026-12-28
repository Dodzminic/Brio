package com.music.bitchord.ui.player

import java.text.Bidi
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertTrue

/** The iPhone's tables against Java's, which Windows and Android use. */
class TextReadingTest {
    private val lyrics = "Señor ça ß Привет Ελλάδα Հայ ქართ 한국어 노래 君の名は カタカナ 歌词 שלום עולם مرحبا بالعالم हिन्दी ไทย 𝄞🎵 1,2 — “x” ¿?!… ٣٤"

    @Test fun lettersAreReadAsJavaReadsThem() {
        val wrong = (0x20..0xFFFF).filter { Character.isLetter(it) && Character.isDefined(it) }
        val ways = wrong.count { plainReadingWay(it) != readingWay(it) }
        val alone = wrong.count { plainStandsAlone(it) != standsAlone(it) }
        val syllables = wrong.count { plainIsSyllable(it) != isSyllable(it) }
        assertTrue(ways < 100 && alone < 150 && syllables < 60, "ways $ways, alone $alone, syllables $syllables of ${wrong.size}")
        var at = 0
        while (at < lyrics.length) {
            val code = codePointIn(lyrics, at)
            assertTrue(code == lyrics.codePointAt(at) && plainReadingWay(code) == readingWay(code) && plainStandsAlone(code) == standsAlone(code) && plainIsSyllable(code) == isSyllable(code) && plainIsIdeograph(code) == isIdeograph(code) && (!Character.isLetter(code) || plainHasCapitals(code) == hasCapitals(code) && plainDrawnApart(code) == drawnApart(code)), "U+%04X".format(code))
            at += charsOf(code)
        }
    }

    @Test fun chanceFallsAsInJava() {
        val java = java.util.Random(1923); val ours = com.music.bitchord.Dice(1923)
        repeat(50) { assertTrue(java.nextFloat() == ours.nextFloat() && kotlin.math.abs(java.nextGaussian() - ours.nextGaussian()) < 1e-12) }
    }

    @Test fun wordsLieWhereJavaPutsThem() {
        val random = Random(7)
        repeat(300) {
            val levels = ByteArray(9) { random.nextInt(3).toByte() }
            val java = Array<Any>(9) { i -> i }
            Bidi.reorderVisually(levels, 2, java, 2, 6)
            val ours = IntArray(9) { i -> i }
            putInReadingOrder(levels, ours, 2, 8)
            assertContentEquals(java.map { it as Int }.toIntArray(), ours)
        }
        for (line in listOf("שלום hello עולם", "hello שלום עולם again", "أحبك يا حبيبي", "עוד 24 שעות")) {
            val java = readingLevels(line)!!; val ours = plainReadingLevels(line)!!
            line.indices.filter { it == 0 || line[it - 1] == ' ' }.forEach { assertTrue(java[it] == ours[it], "$line at $it: ${java[it]} ${ours[it]}") }
        }
        assertTrue(plainReadingLevels("only this") == null && readingLevels("only this") == null)
    }
}
