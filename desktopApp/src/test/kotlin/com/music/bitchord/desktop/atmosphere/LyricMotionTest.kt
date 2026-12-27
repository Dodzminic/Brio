package com.music.bitchord.desktop.atmosphere

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.lyrics.LyricAlignment
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricWord
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat

class LyricMotionTest {
    /** Written for this test: each word 300 ms, one held for 1.4 s. */
    private fun sung(text: String, from: Long, held: Int = -1): LyricLine {
        var at = from
        val words = text.split(" ").mapIndexed { i, word -> val end = at + if (i == held) 1_400 else 300; LyricWord(at, end, word).also { at = end + 40 } }
        return LyricLine(from, text, words)
    }

    private val song = listOf(
        sung("Small lamps along the harbor wall", 1_000),
        sung("And every window holds a star", 4_000, held = 5),
        sung("We carry home the evening light", 8_000, held = 2).copy(background = sung("(evening light)", 9_800)),
        LyricLine(13_000, "A line that only knows its own beginning"),
        LyricLine(17_000, ""),
        sung("Slowly", 20_000),
    )

    @Test
    fun `every character stays, in its place, and no time is made up`() {
        song.filter { it.text.isNotEmpty() }.forEachIndexed { i, line ->
            val units = unitsOf(line, endOf(song, i))
            assertEquals(line.text, units.joinToString("") { it.text + if (it.spaced) " " else "" }.trim())
        }
        // What a provider leaves between its words is still there to read.
        val gaps = LyricLine(0, "Oh, (hey) wait... now!", listOf(LyricWord(0, 200, "Oh"), LyricWord(200, 400, "hey"), LyricWord(400, 700, "wait"), LyricWord(700, 900, "now")))
        assertEquals("Oh, (hey) wait... now!", unitsOf(gaps, 900).joinToString("") { it.text + if (it.spaced) " " else "" }.trim())
        val whole = unitsOf(song[3], 17_000)
        assertTrue(whole.all { it.word == -1 && it.startMs == 13_000L && it.endMs == 17_000L && it.held == 0f }, "one time for a line that has one")
        assertTrue(unitsOf(song[4], 20_000).isEmpty())
    }

    @Test
    fun `the line being sung is found, before the first and past the last too`() {
        assertEquals(listOf(-1, 0, 0, 1, 5), listOf(0L, 1_000L, 3_999L, 4_000L, 99_000L).map { lineAt(song, it) })
        assertEquals(-1, lineAt(emptyList(), 5))
        assertEquals(17_000, endOf(song, 3))
    }

    @Test
    fun `every style comes to rest, moves in its own way and stays within reason`() {
        val look = WordsLook(motion = 1f, bounce = 1f, rotation = 1f, blur = 1f, depth = 1f)
        val unit = LyricUnit("star", true, 5_000, 6_200, 0)
        val seen = HashMap<WordStyle, List<Float>>()
        for (style in WordStyle.entries - WordStyle.ADAPTIVE) {
            val path = ArrayList<Float>()
            for (now in 3_000L..12_000L step 16) for (seed in 0..1) {
                val pose = poseOf(style, look, unit, now, seed, false, WordPose())
                listOf(pose.scale, pose.x, pose.y, pose.turn, pose.alpha, pose.lit, pose.soft, pose.trail).forEach { assertTrue(it.isFinite(), "$style at $now") }
                assertTrue(pose.scale in 0.65f..1.9f && abs(pose.turn) < 14f && abs(pose.y) < 1f && pose.alpha in 0f..1f, "$style at $now: ${pose.scale} ${pose.turn} ${pose.y}")
                if (seed == 0 && now % 80 == 40L) path += listOf(pose.scale, pose.y, pose.turn, pose.alpha)
            }
            seen[style] = path
            val rest = poseOf(style, look, unit, 12_000, 0, false, WordPose())
            assertTrue(abs(rest.scale - 1) < 0.05f && abs(rest.turn) < 0.05f && rest.lit == 1f && rest.alpha > 0.7f, "$style does not rest")
            val calm = poseOf(style, look, unit, 5_060, 1, true, WordPose())
            assertTrue(calm.scale == 1f && calm.turn == 0f && calm.y == 0f && calm.soft == 0f && calm.trail == 0f, "$style moves in reduced motion")
            assertEquals(1f, poseOf(style, look, unit, 9_000, 1, true, WordPose()).lit)
        }
        for (a in seen.keys) for (b in seen.keys) if (a < b) assertNotEquals(seen[a], seen[b], "$a and $b move alike")
    }

    @Test
    fun `adaptive listens to pace, length and energy, and to nothing else`() {
        val fast = List(10) { LyricUnit("w", true, it * 180L, it * 180L + 170, it) }
        val slow = List(4) { LyricUnit("w", true, it * 1_300L, it * 1_300L + 1_200, it) }
        assertEquals(WordStyle.RHYTHM, adaptedStyle(fast, 0.3f))
        assertEquals(WordStyle.PUNCH, adaptedStyle(fast, 0.8f))
        assertEquals(WordStyle.DRIFT, adaptedStyle(slow, 0.1f))
        assertEquals(WordStyle.BALLAD, adaptedStyle(slow, 0.4f))
        assertNotEquals(WordStyle.ADAPTIVE, adaptedStyle(emptyList(), 0.5f))
    }

    @Test
    fun `a symbol comes only with the very word`() {
        assertEquals(LyricSymbol.HEART, symbolOf("Love,"))
        assertEquals(LyricSymbol.STAR, symbolOf("star"))
        listOf("glove", "starve", "sunk", "", "...", "loveless").forEach { assertNull(symbolOf(it), it) }
    }

    @Test
    fun `scenes that come with Brio are whole, and own ones survive a damaged neighbour`() {
        FactoryScene.entries.forEach { assertEquals(it.scene.sound(), it.scene, it.label); assertTrue(it.scene.lights.size <= AtmosphereScene.MAX_LIGHTS) }
        assertEquals(FactoryScene.entries.size, FactoryScene.entries.map { it.scene }.toSet().size)
        val mine = listOf(OwnScene("Mine", FactoryScene.PURE_BLACK.scene), OwnScene("Two", AtmosphereScene()))
        assertEquals(mine, AtmospherePresets.read(AtmospherePresets.text(mine)))
        assertEquals(listOf(mine[1]), AtmospherePresets.read(AtmospherePresets.text(mine).replaceFirst("{\"name\":\"Mine\"", "{\"title\":7")))
        assertEquals(emptyList(), AtmospherePresets.read("not json"))
        assertEquals("Mine 2", AtmospherePresets.free(" mine ", mine).replaceFirstChar { it.uppercase() })
        assertEquals("Golden Hour 2", AtmospherePresets.free("Golden Hour", mine))
        assertEquals("My scene", AtmospherePresets.free("  ", emptyList()))
    }

    /** Set ATMOSPHERE_PICTURES to a folder to look at them. */
    @Test
    fun `every style draws the words, and a seek leaves the same page as playing there`() {
        val folder = System.getenv("ATMOSPHERE_PICTURES")?.let(::File)
        for (style in WordStyle.entries) {
            val clock = mutableLongStateOf(0L)
            val scene = ImageComposeScene(1280, 720, Density(1f)) {
                Box(Modifier.fillMaxSize().background(Color(0xFF0B0A0A)).padding(horizontal = 110.dp)) {
                    LyricStage(song, null, clock, playing = true, WordsLook(style = style, symbols = true), Color(0xFFFFE2B8), calm = false)
                }
            }
            try {
                var nanos = 0L
                fun at(ms: Long): Bitmap { clock.longValue = ms; repeat(2) { nanos += 16_000_000; scene.render(nanos).close() }; nanos += 16_000_000; return scene.render(nanos).use { Bitmap.makeFromImage(it) } }
                at(5_000)
                val sung = at(5_060)
                assertTrue(ink(sung) > 1_500, "$style draws nothing")
                folder?.let { File(it, "lyrics-$style.png").writeBytes(org.jetbrains.skia.Image.makeFromBitmap(sung).encodeToData(EncodedImageFormat.PNG)!!.bytes) }
                val there = at(21_500)
                at(1_200)
                val again = at(21_500)
                assertTrue(there.readPixels()!!.contentEquals(again.readPixels()!!), "$style is not where the song is after a seek")
            } finally { scene.close() }
        }
    }

    private fun ink(picture: Bitmap): Int { var n = 0; for (y in 0 until picture.height step 2) for (x in 0 until picture.width step 2) if (picture.getColor(x, y) and 0xFF > 90) n++; return n }

    @Test
    fun `right to left, two singers and small pages are laid without a word lost or a crash`() {
        val lines = listOf(
            LyricLine(1_000, "نور على الماء", listOf(LyricWord(1_000, 1_400, "نور"), LyricWord(1_400, 1_800, "على"), LyricWord(1_800, 2_600, "الماء"))),
            sung("From the other side", 3_000).copy(alignment = LyricAlignment.End),
            LyricLine(5_000, "夜の海に灯りがともる", listOf(LyricWord(5_000, 5_500, "夜の"), LyricWord(5_500, 6_000, "海に"), LyricWord(6_000, 7_000, "灯りがともる"))),
        )
        for ((w, h) in listOf(320 to 240, 1920 to 1080, 60 to 60)) for (align in WordsAlign.entries) {
            val clock = mutableLongStateOf(2_000L)
            val scene = ImageComposeScene(w, h, Density(1.25f)) { LyricStage(lines, lines, clock, true, WordsLook(style = WordStyle.CINEMATIC, align = align, size = 1f), Color.White, false) }
            try { for (ms in listOf(2_000L, 3_400L, 6_500L)) { clock.longValue = ms; scene.render(ms * 1_000_000).close() } } finally { scene.close() }
        }
    }
}
