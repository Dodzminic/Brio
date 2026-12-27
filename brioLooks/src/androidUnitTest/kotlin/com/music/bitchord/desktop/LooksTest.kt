package com.music.bitchord.desktop

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LooksTest {
    @Test
    fun `every language has every word`() {
        fun words(folder: File) = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(folder.resolve("strings.xml")).getElementsByTagName("string").let { all ->
            (0 until all.length).associate { all.item(it).attributes.getNamedItem("name").nodeValue to all.item(it).textContent }
        }
        val here = File("src/androidMain/res")
        val app = File("../app/src/main/res").listFiles()!!.filter { it.resolve("strings.xml").exists() }.map { it.name }.toSet()
        assertEquals(app, here.list()!!.toSet())
        val english = words(here.resolve("values")).keys
        here.listFiles()!!.forEach { folder ->
            val these = words(folder)
            assertEquals(folder.name, english, these.keys)
            assertTrue(folder.name, these.values.none { it.isBlank() })
        }
    }

    @Test
    fun `a display says what is decoded and nothing else`() {
        assertEquals("FLAC · 44.1 kHz · Stereo", formatLine("audio/flac", 44_100, 2))
        assertEquals("AAC · 48 kHz · Mono", formatLine("audio/mp4a-latm", 48_000, 1))
        assertEquals("PCM", formatLine("pcm_", null, null))
        assertEquals("", formatLine(null, 0, null))
    }
}
