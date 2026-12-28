package com.music.bitchord.desktop

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.music.bitchord.desktop.refined.StudioAccentFrom
import com.music.bitchord.desktop.refined.StudioSource
import com.music.bitchord.desktop.refined.StudioStyle
import com.music.bitchord.desktop.refined.contrast
import com.music.bitchord.looks.shine
import com.music.bitchord.looks.worn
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

    @Test
    fun `only what is a font is taken for one`() {
        fun file(vararg head: Int) = ByteArray(64).also { all -> head.forEachIndexed { i, b -> all[i] = b.toByte() } }
        assertEquals("ttf", com.music.bitchord.desktop.atmosphere.endingOf(file(0, 1, 0, 0)))
        assertEquals("otf", com.music.bitchord.desktop.atmosphere.endingOf("OTTO".toByteArray() + ByteArray(60)))
        assertEquals(null, com.music.bitchord.desktop.atmosphere.endingOf("PK".toByteArray() + ByteArray(60)))
        assertEquals(null, com.music.bitchord.desktop.atmosphere.endingOf(byteArrayOf(0, 1, 0, 0)))
    }

    @Test
    fun `the app keeps its own three layouts and Brio the rest`() {
        assertEquals(DesktopPlayerStyle.VINYL, com.music.bitchord.looks.playerOf(DesktopPlayerStyle.CLASSIC, com.music.bitchord.data.settings.NowPlayingLayout.VINYL))
        assertEquals(DesktopPlayerStyle.CLASSIC, com.music.bitchord.looks.playerOf(DesktopPlayerStyle.CLASSIC, com.music.bitchord.data.settings.NowPlayingLayout.DEFAULT))
        assertEquals(DesktopPlayerStyle.CASSETTE, com.music.bitchord.looks.playerOf(DesktopPlayerStyle.CASSETTE, com.music.bitchord.data.settings.NowPlayingLayout.POSTER))
    }

    /** Every machine and skin of the PC, saved by an older Brio or in a backup, becomes the Signature; nothing else is touched. */
    @Test
    fun `an older choice becomes the Signature machine`() {
        val old = MachineLook.entries.flatMap { look -> CassetteSkin.entries.flatMap { tape -> ReelSkin.entries.flatMap { reel -> RecordSkin.entries.map { listOf(look.name, tape.name, reel.name, it.name) } } } }
        (old + listOf(listOf("nonsense", "", "nonsense", ""), emptyList())).forEach { said ->
            val kept = mapOf("signature_finish" to "ONYX", "machine_REEL_finish" to "BLACK", "machine_CASSETTE_glass" to "0.4", "nowPlayingStyle" to "REEL")
            val saved = kept.toMutableMap()
            if (said.isNotEmpty()) {
                HardwareDevice.entries.forEach { saved["machine_${it.name}_look"] = said[0] }
                saved["cassette_skin"] = said[1]; saved["reel_skin"] = said[2]; saved["record_skin"] = said[3]
            }
            com.music.bitchord.looks.signatureOnly(saved::get) { key, value -> saved[key] = value }
            HardwareDevice.entries.forEach { assertEquals("$said", MachineLook.SIGNATURE, MachineSettings.load(it, saved::get).look) }
            assertEquals(listOf("SIGNATURE", "SIGNATURE", "SIGNATURE"), listOf("cassette_skin", "reel_skin", "record_skin").map(saved::get))
            assertEquals(kept, saved.filterKeys { it in kept })
            com.music.bitchord.looks.signatureOnly(saved::get) { key, _ -> throw AssertionError("written again: $key") }
        }
    }

    /** Whatever look, ground, accent and album: the quietest words are read on the page, on its light and on the buttons. */
    @Test
    fun `every look can be read`() {
        val colors = listOf(0xFFFFFFFF, 0xFF000000, 0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFF00, 0xFF2F9E83, 0xFFD9CBB3).map { it.toInt() }
        for (look in DesktopLook.entries) for (dark in listOf(true, false)) for (color in colors) for (source in listOf(StudioSource.ARTWORK, StudioSource.SOLID)) for (accent in StudioAccentFrom.entries) {
            val style = StudioStyle.of(look).copy(source = source, solid = color, accent = accent, presence = 1f)
            val worn = worn(look, style, dark, album = color)
            val said = "$look dark=$dark ${color.toUInt().toString(16)} $source $accent"
            val lit = Color(color).let { it.copy(alpha = shine(it, worn, 1f)).compositeOver(worn.ground) }
            assertTrue("$said ground", contrast(worn.textDim, worn.ground) >= 4.5f)
            assertTrue("$said light ${contrast(worn.textDim, lit)}", contrast(worn.textDim, lit) >= 4.4f)
            assertTrue("$said button ${contrast(worn.onAccent, worn.accent)}", contrast(worn.onAccent, worn.accent) >= 4.4f)
        }
    }
}
