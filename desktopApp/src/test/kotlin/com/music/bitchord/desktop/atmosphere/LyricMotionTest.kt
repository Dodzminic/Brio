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
import java.nio.file.Files
import java.nio.file.Path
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

    private fun mix(enter: WordMotion = WordMotion.NONE, act: WordMotion = WordMotion.NONE, leave: WordMotion = WordMotion.NONE) = WordMix(enter, act, leave)
    private fun WordPose.all() = listOf(sx, sy, x, y, turn, alpha, lit, soft, trailX, trailY, letters, hollow, shatter, smoke, echo, chroma)

    @Test
    fun `every effect moves in its own way, stays within reason and comes to rest, in each place it is offered`() {
        val look = WordsLook(motion = 1f, bounce = 1f, rotation = 1f, blur = 1f, depth = 1f, length = 0.5f, speed = 0.5f)
        val unit = LyricUnit("star", true, 5_000, 6_200, 0)
        val leave = 9_000L
        val roles = mapOf(
            "enter" to WordMotion.entries.filter { it.enters }.associateWith { mix(enter = it) },
            "act" to WordMotion.entries.filter { it.acts }.associateWith { mix(act = it) },
            "leave" to WordMotion.entries.filter { it.leaves }.associateWith { mix(leave = it) },
        )
        assertEquals(21, WordMotion.entries.size - 1, "every effect that was asked for")
        for ((role, mixes) in roles) {
            val seen = HashMap<WordMotion, List<Float>>()
            for ((motion, mix) in mixes) {
                val path = ArrayList<Float>()
                for (now in 3_000L..12_000L step 16) for (seed in 0..3) {
                    val pose = poseOf(mix, look, unit, now, leave, seed, false, WordPose())
                    pose.all().forEach { assertTrue(it.isFinite(), "$role $motion at $now") }
                    assertTrue(pose.sx in 0.2f..3.2f && pose.sy in 0.2f..3.2f && abs(pose.turn) < 32f && abs(pose.y) < 3f && abs(pose.x) < 5f && pose.alpha in 0f..1f, "$role $motion at $now: ${pose.all()}")
                    if (seed == 0 && now % 80 == 40L) path += pose.all()
                }
                seen[motion] = path
                // Sung, over, and not leaving yet: it stands where it was set, whole and lit.
                val rest = poseOf(mix, look, unit, 8_950, leave, 0, false, WordPose())
                assertTrue(abs(rest.sx - 1) < 0.06f && abs(rest.sy - 1) < 0.06f && abs(rest.turn) < 2.5f && abs(rest.y) < 0.25f && rest.lit == 1f && rest.alpha > 0.98f && rest.letters == 1f && rest.shatter == 0f && rest.smoke == 0f && rest.soft == 0f, "$role $motion does not rest: ${rest.all()}")
                val gone = poseOf(mix, look, unit, 12_000, leave, 0, false, WordPose())
                assertTrue(gone.alpha < 0.01f || gone.letters == 0f, "$role $motion stays behind")
                val early = poseOf(mix, look, unit, 3_000, leave, 0, false, WordPose())
                assertTrue(early.alpha < 0.01f || early.letters == 0f, "$role $motion is there too soon")
                val calm = poseOf(mix, look, unit, 5_060, leave, 1, true, WordPose())
                assertTrue(calm.sx == 1f && calm.sy == 1f && calm.turn == 0f && calm.x == 0f && calm.y == 0f && calm.soft == 0f && calm.shatter == 0f && calm.smoke == 0f && calm.echo == 0f, "$motion moves in reduced motion")
            }
            // Fade and Rhythm look alike as a pose while sung: what sets Rhythm apart is the light that crosses the word.
            for (a in seen.keys) for (b in seen.keys) if (a < b) assertNotEquals(seen[a], seen[b], "$role: $a and $b move alike")
        }
        assertTrue(mix(act = WordMotion.RHYTHM).sweeps && !mix(act = WordMotion.PUNCH).sweeps)
        // Duration and Speed do what they say.
        val short = toCome(WordMotion.FOCUS, look.copy(length = 0f), 0.15f, 1f); val long = toCome(WordMotion.FOCUS, look.copy(length = 1f), 0.15f, 1f)
        assertTrue(short < long)
    }

    @Test
    fun `settings of the first builds become the new ones and look the same for good`() {
        assertEquals(WordsLook(), WordsLook(style = "ADAPTIVE").sound())
        val names = listOf("PUNCH", "GROOVE", "DRIFT", "IMPACT", "BALLAD", "RHYTHM", "EXPRESSION", "CINEMATIC")
        assertEquals(names.size, names.map { WordsLook(style = it).sound() }.toSet().size)
        names.forEach { val new = WordsLook(style = it).sound(); assertEquals("", new.style); assertEquals(new, new.sound()); assertEquals(WordsMode.FLOW, new.mode) }
        val old = Atmosphere.read("""{"center":"LYRICS","wordsLook":{"style":"IMPACT","size":0.5,"bounce":0.9,"align":"LEFT"}}""")!!.wordsLook
        assertTrue(old.hidden && old.enter == WordMotion.IMPACT && old.bounce == 0.9f && old.align == WordsAlign.LEFT)
        assertEquals(old, Atmosphere.read(Atmosphere.write(AtmosphereScene(wordsLook = old)))!!.wordsLook)
        // Something from a newer Brio, or damaged, falls back without taking the rest along.
        val odd = Atmosphere.read("""{"wordsLook":{"mode":"HOLOGRAM","enter":"EXPRESSION","leave":"RHYTHM","together":99,"size":7,"face":"gone"}}""")!!.wordsLook
        assertTrue(odd.mode == WordsMode.ADAPTIVE && odd.enter == WordMotion.NONE && odd.leave == WordMotion.NONE && odd.together == 6 && odd.size == 1f)
        // One group goes back, the others stay.
        val mine = WordsLook(mode = WordsMode.KINETIC, face = "anton", glow = 0.9f, act = WordMotion.SLAM, tracking = 0.5f)
        val type = mine.typeOf(WordsLook()); val motion = mine.motionOf(WordsLook()); val shine = mine.shineOf(WordsLook())
        assertTrue(type.face == "" && type.act == WordMotion.SLAM && type.glow == 0.9f)
        assertTrue(motion.act == WordMotion.NONE && motion.face == "anton" && motion.glow == 0.9f)
        assertTrue(shine.glow == 0f && shine.face == "anton" && shine.mode == WordsMode.KINETIC)
        assertEquals(WordsLook(), mine.typeOf(WordsLook()).motionOf(WordsLook()).shineOf(WordsLook()), "the three groups are all there is")
    }

    @Test
    fun `cards hold every word once, in order, and make room for the next`() {
        for (most in listOf(1, 2, 3, 6, 7)) {
            val cards = cardsOf(song, { unitsOf(song[it], endOf(song, it)) }, most, 0.4f)
            val words = cards.flatMap { c -> unitsOf(song[c.line], endOf(song, c.line)).subList(c.from, c.to).map { it.text } }
            assertEquals(song.filter { it.text.isNotEmpty() }.flatMap { it.text.split(" ") }, words)
            cards.forEach { c -> if (song[c.line].words.isNotEmpty()) assertTrue(c.to - c.from <= most) }
            cards.zipWithNext().forEach { (a, b) -> assertTrue(a.startMs < b.startMs && a.leaveMs > a.startMs && a.leaveMs <= maxOf(b.startMs, a.startMs + 2_000)) }
        }
        // A line that only knows its beginning stays whole: no word gets a time of its own.
        val untimed = cardsOf(listOf(song[3]), { unitsOf(song[3], 17_000) }, 2, 0.4f)
        assertEquals(1, untimed.size); assertEquals(8, untimed[0].to - untimed[0].from)
        assertTrue(groupsOf(emptyList(), 3).isEmpty())
        // A word sung in two pieces is never parted.
        val split = listOf(LyricUnit("Hal", false, 0, 200, 0), LyricUnit("le", false, 200, 300, 1), LyricUnit("lu", true, 300, 400, 2), LyricUnit("sing", true, 400, 700, 3))
        assertEquals(listOf(0..2, 3..3), groupsOf(split, 1))
    }

    @Test
    fun `fonts are all there with their licences, and a word never mixes two`() {
        val folder: Path = Files.createTempDirectory("brio-fonts")
        for (face in LyricFaces.brio) {
            val type = LyricFaces.typeface(face.id, 500)
            assertTrue(LyricFaces.covers(type, "Hamburgefonstiv 0123"), face.label)
            if (face.id != LyricFaces.SANS) {
                val licence = javaClass.classLoader.getResource("lyricfonts/${face.id}-LICENSE.txt")?.readText().orEmpty()
                assertTrue("SIL OPEN FONT LICENSE Version 1.1" in licence || "Apache License" in licence, "${face.label} has no licence with it")
                assertNotEquals(LyricFaces.typeface(LyricFaces.SANS, 500).familyName, type.familyName)
            }
        }
        assertEquals(FaceKind.entries.toSet() - FaceKind.OWN, LyricFaces.brio.map { it.kind }.toSet())
        // Letters a font lacks: the whole word goes to one that has them.
        for (text in listOf("夜の海", "море", "ночь", "نور", "사랑", "tình")) assertTrue(LyricFaces.covers(LyricFaces.forWord("pirata-one", 500, text), text), text)
        assertEquals(LyricFaces.typeface(LyricFaces.SANS, 500).familyName, LyricFaces.typeface("own:not there.ttf", 500).familyName)
        assertEquals("permanent-marker", LyricFaces.forLine("permanent-marker", 500, "très doucement"))
        assertEquals(LyricFaces.SANS, LyricFaces.forLine("permanent-marker", 500, "trời đêm thật dịu dàng"))
        // Adding one: a copy, found again, and nothing that is not a font.
        val from = folder.resolve("in").also { Files.createDirectories(it) }; val into = folder.resolve("out")
        val file = from.resolve("My Font!.ttf").also { Files.write(it, javaClass.classLoader.getResource("lyricfonts/anton.ttf")!!.readBytes()) }
        val added = LyricFaces.add(file, into) as LyricFaces.Added.Yes
        assertEquals("own:My Font.ttf", added.face.id)
        assertEquals("own:My Font.ttf", (LyricFaces.add(file, into) as LyricFaces.Added.Yes).face.id, "the same font is not kept twice")
        assertEquals(listOf(added.face.id), LyricFaces.list(into).map { it.id }); assertTrue(Files.exists(file))
        val fake = from.resolve("fake.otf").also { Files.write(it, "not a font at all".toByteArray()) }
        assertTrue(LyricFaces.add(fake, into) is LyricFaces.Added.No && LyricFaces.add(from.resolve("x.exe"), into) is LyricFaces.Added.No && LyricFaces.add(from.resolve("missing.ttf"), into) is LyricFaces.Added.No)
        assertEquals(1, LyricFaces.list(into).size)
    }

    @Test
    fun `adaptive listens to pace, length and energy, and to nothing else`() {
        val fast = List(10) { LyricUnit("w", true, it * 180L, it * 180L + 170, it) }
        val slow = List(4) { LyricUnit("w", true, it * 1_300L, it * 1_300L + 1_200, it) }
        assertEquals(WordMotion.RHYTHM, adaptedMix(fast, 0.3f).enter)
        assertEquals(WordMotion.PUNCH, adaptedMix(fast, 0.8f).act)
        assertEquals(WordMotion.DRIFT, adaptedMix(slow, 0.1f).enter)
        assertEquals(WordMotion.BALLAD, adaptedMix(slow, 0.4f).act)
        listOf(0f, 0.5f, 1f).forEach { adaptedMix(emptyList(), it) }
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

    @Test
    fun `every letter has a place of its own, side by side`() {
        for (tracking in listOf(0f, 0.12f)) for ((text, count) in listOf("holds" to 5, "a" to 1, "star," to 5, "tình" to 4)) WordInk(text, LyricFaces.SANS, 500, 60f, tracking).use { ink ->
            assertEquals(count, ink.letters.size, text)
            ink.letters.toList().zipWithNext().forEach { (a, b) -> assertTrue(a.right > a.left && abs(a.right - b.left) < 0.5f, "$text at $tracking: ${ink.letters.toList()}") }
            assertTrue(ink.letters.first().left <= 0f && ink.letters.last().right >= ink.width, text)
        }
    }

    /** Set ATMOSPHERE_PICTURES to a folder to look at them. */
    @Test
    fun `every presentation and every effect draws the words, and a seek leaves the same page as playing there`() {
        val folder = System.getenv("ATMOSPHERE_PICTURES")?.let(::File)
        val looks = WordsMode.entries.associate { "mode-${it.name}" to WordsLook(mode = it, symbols = true) } +
            WordMotion.entries.associate { "motion-${it.name}" to WordsLook(mode = WordsMode.WORD, enter = it.takeIf { m -> m.enters } ?: WordMotion.NONE, act = it.takeIf { m -> m.acts } ?: WordMotion.NONE, leave = it.takeIf { m -> m.leaves } ?: WordMotion.NONE, glow = 0.3f) } +
            FactoryScene.entries.associate { "scene-${it.name}" to it.scene.wordsLook }
        for ((name, look) in looks) {
            val clock = mutableLongStateOf(0L)
            val scene = ImageComposeScene(1280, 720, Density(1f)) {
                Box(Modifier.fillMaxSize().background(Color(0xFF0B0A0A)).padding(horizontal = 110.dp)) { LyricStage(song, null, clock, playing = true, look, Color(0xFFFFE2B8), calm = false) }
            }
            try {
                var nanos = 0L
                fun at(ms: Long): Bitmap { clock.longValue = ms; repeat(2) { nanos += 16_000_000; scene.render(nanos).close() }; nanos += 16_000_000; return scene.render(nanos).use { Bitmap.makeFromImage(it) } }
                at(5_000)
                val sung = at(5_320)
                assertTrue(ink(sung) > 1_000, "$name draws nothing")
                if (folder != null) for (ms in listOf(5_060L, 5_100L, 5_130L, 5_160L, 5_240L, 5_420L, 6_600L, 7_960L, 8_060L, 8_160L)) File(folder, "$name-$ms.png").writeBytes(org.jetbrains.skia.Image.makeFromBitmap(at(ms)).encodeToData(EncodedImageFormat.PNG)!!.bytes)
                val there = at(21_500)
                at(1_200)
                assertTrue(there.readPixels()!!.contentEquals(at(21_500).readPixels()!!), "$name is not where the song is after a seek")
                // Paused, the same moment is the same picture for as long as it lasts.
                assertTrue(at(8_300).readPixels()!!.contentEquals(at(8_300).readPixels()!!), "$name moves while the song stands still")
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
        for ((w, h) in listOf(320 to 240, 1920 to 1080, 60 to 60)) for (align in WordsAlign.entries) for (mode in WordsMode.entries) {
            val clock = mutableLongStateOf(2_000L)
            val scene = ImageComposeScene(w, h, Density(1.25f)) { LyricStage(lines, lines, clock, true, WordsLook(mode = mode, enter = WordMotion.TYPEWRITER, act = WordMotion.CINEMATIC, leave = WordMotion.SHATTER, align = align, size = 1f, tracking = 0.6f, outline = 0.4f, shadow = 1f, glow = 1f, beat = 1f), Color.White, false, beat = { 1f }) }
            try { for (ms in listOf(2_000L, 3_400L, 6_500L)) { clock.longValue = ms; scene.render(ms * 1_000_000).close() } } finally { scene.close() }
        }
    }
}
