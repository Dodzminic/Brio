package com.music.bitchord.desktop.refined

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import com.music.bitchord.desktop.DesktopAppearanceSettings
import com.music.bitchord.desktop.DesktopInk
import com.music.bitchord.desktop.DesktopLook
import com.music.bitchord.desktop.DesktopPersistence
import java.nio.file.Files
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

class StudioAppearanceTest {

    // A node of its own, so the listener's settings are never read or written.
    private val node = Preferences.userRoot().node("brio-studio-test-${System.nanoTime()}")
    private val folder = Files.createTempDirectory("brio-studio")
    private val studio = DesktopLook.entries.filter { it.studio }

    @AfterTest
    fun cleanUp() {
        node.removeNode()
        StudioImages.clear()
        folder.toFile().deleteRecursively()
    }

    private fun plain(color: Color, width: Int = 64, height: Int = 64): ImageBitmap =
        Bitmap().apply { allocPixels(ImageInfo.makeN32Premul(width, height)); erase(color.toArgb()) }.asComposeImageBitmap()

    private fun png(name: String, color: Color) = folder.resolve(name).also { file ->
        val bitmap = Bitmap().apply { allocPixels(ImageInfo.makeN32Premul(320, 200)); erase(color.toArgb()) }
        Files.write(file, Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    @Test
    fun `an update leaves the look alone`() {
        val store = DesktopPersistence(node)
        assertEquals(DesktopLook.REFINED, DesktopLook.saved(store), "nothing chosen yet")
        for (look in DesktopLook.entries) {
            store.saveString(DesktopAppearanceSettings.KEY_LOOK, look.name)
            assertEquals(look, DesktopLook.saved(DesktopPersistence(node)))
        }
        assertEquals(5, studio.size)
        assertFalse(DesktopLook.REFINED.studio || DesktopLook.ORIGINAL.studio)
    }

    @Test
    fun `each look keeps its own settings`() {
        val store = DesktopPersistence(node)
        studio.forEach { assertEquals(StudioStyle.of(it), StudioAppearance.saved(it, store)) }
        val glass = StudioStyle.of(DesktopLook.LIQUID_GLASS).copy(transparency = 0.9f, image = "C:\\Pictures\\déjà vu.png", accent = StudioAccentFrom.TEAL)
        StudioAppearance.save(DesktopLook.LIQUID_GLASS, glass, store)
        assertEquals(glass, StudioAppearance.saved(DesktopLook.LIQUID_GLASS, DesktopPersistence(node)))
        assertEquals(StudioStyle.of(DesktopLook.ATMOSPHERE), StudioAppearance.saved(DesktopLook.ATMOSPHERE, store))
    }

    @Test
    fun `a broken or newer save falls back instead of failing`() {
        val store = DesktopPersistence(node)
        val look = DesktopLook.PORCELAIN
        fun with(text: String) = store.saveString(StudioAppearance.key(look), text).let { StudioAppearance.saved(look, store) }
        assertEquals(StudioStyle.of(look), with("{not json"))
        val newer = with("""{"source":"HOLOGRAM","transparency":7.5,"frost":-1,"palette":[1],"later":true}""")
        assertEquals(StudioSource.DEFAULT, newer.source)
        assertEquals(1f, newer.transparency)
        assertEquals(0f, newer.frost)
        assertEquals(StudioStyle.DEFAULT_PALETTE, newer.palette)
    }

    @Test
    fun `words can be read on every surface of every look`() {
        for (look in studio) for (tint in listOf(0f, 1f)) for (accent in StudioAccentFrom.entries) for (solid in listOf(false, true)) {
            val t = studioTokens(look, StudioStyle.of(look).copy(tint = tint, accent = accent), solid)
            for (ground in listOf(t.ground, t.panel, t.raised)) for (ink in listOf(t.text, t.textSoft, t.textDim)) {
                assertTrue(contrast(ink, ground) >= 4.5f, "$look $accent: $ink on $ground is ${contrast(ink, ground)}")
            }
            assertTrue(contrast(t.onAccent, t.accent) >= 4.5f, "$look $accent button")
            assertTrue(contrast(t.accent, t.panel) >= 3f, "$look $accent accent on a panel")
            assertTrue(contrast(t.danger, t.panel) >= 3f, "$look danger")
            if (solid) assertEquals(1f to 1f, t.material!!.let { it.pane to it.sheet })
        }
    }

    @Test
    fun `any album colour is made readable`() {
        for (hue in 0 until 360 step 15) for (value in listOf(0.15f, 0.5f, 1f)) for (light in listOf(true, false)) {
            val accent = accentFor(Color.hsv(hue.toFloat(), 0.9f, value), light)
            assertTrue(contrast(accent, if (light) Color(0xFFEAE7E0) else Color(0xFF2F353F)) >= 4.5f, "hue $hue")
            assertTrue(contrast(inkOn(accent), accent) >= 4.5f, "words on hue $hue")
        }
    }

    @Test
    fun `the older looks keep their colours`() {
        for (look in listOf(DesktopLook.REFINED, DesktopLook.ORIGINAL)) {
            assertEquals(BrioTokens(), studioTokens(look, StudioStyle(tint = 1f)))
            assertTrue(studioSources(look).isEmpty())
        }
        assertNull(BrioTokens().material)
        assertEquals(DesktopInk(), DesktopInk.of(BrioTokens()))
        assertEquals(Color.White, DesktopInk().ink)
        assertTrue(DesktopInk.of(studioTokens(DesktopLook.PORCELAIN, StudioStyle.of(DesktopLook.PORCELAIN))).light)
    }

    @Test
    fun `no picture makes the page unreadable`() {
        val file = png("bright.png", Color.White)
        val dark = png("dark.png", Color.Black)
        for (look in studio) for (input in listOf(StudioInput.File("$file", 1), StudioInput.File("$dark", 1), StudioInput.Solid(Color.Yellow.toArgb()), StudioInput.Palette(listOf(-1, -1, -1)), StudioInput.BuiltIn)) {
            val style = StudioStyle.of(look).copy(presence = 1f, brightness = 1f)
            val picture = assertNotNull(StudioImages.make(look, style, input, null))
            val t = studioTokens(look, style)
            for (image in listOf(picture.image, picture.frosted)) {
                val map = image.toPixelMap()
                val at = map[image.width / 2, image.height / 2]
                assertTrue(contrast(t.textDim, at) >= 4.2f, "$look on $input: ${contrast(t.textDim, at)}")
            }
        }
    }

    @Test
    fun `a background is made once, small, and again only when something it depends on changes`() = runBlocking {
        val look = DesktopLook.WALLPAPER
        val style = StudioStyle.of(look)
        val input = StudioInput.File("${png("hills.png", Color(0xFF335577))}", 1)
        val first = assertNotNull(StudioImages.of(look, style, input))
        assertSame(first, StudioImages.of(look, style, input))
        // How see-through the panels are has nothing to do with the picture.
        assertSame(first, StudioImages.of(look, style.copy(transparency = 0.1f, highlight = 1f, grain = 1f), input))
        assertNotEquals(first, StudioImages.of(look, style.copy(frost = 0.9f), input))
        assertNotEquals(first, StudioImages.of(look, style, input.copy(stamp = 2)))
        repeat(40) { StudioImages.of(look, style.copy(brightness = it / 40f), input) }
        assertTrue(StudioImages.heldBytes <= 32L * 1024 * 1024)
    }

    @Test
    fun `a missing or broken picture is refused quietly`() = runBlocking {
        val broken = folder.resolve("broken.png").also { Files.write(it, ByteArray(200) { 7 }) }
        for (path in listOf("$broken", "$folder", "${folder.resolve("gone.png")}")) {
            assertNull(StudioImages.of(DesktopLook.WALLPAPER, StudioStyle.of(DesktopLook.WALLPAPER), StudioInput.File(path, 1)))
        }
        val style = StudioStyle(StudioSource.IMAGE)
        assertEquals(StudioInput.BuiltIn, studioInput(DesktopLook.WALLPAPER, style, StudioArt(), null))
    }

    @Test
    fun `the background follows what it was told to`() {
        fun from(follow: StudioFollow, art: StudioArt) = studioInput(DesktopLook.ATMOSPHERE, StudioStyle(StudioSource.ARTWORK, follow = follow), art, null)
        val all = StudioArt("hover", "play", "page")
        // Hybrid: what is under the mouse, else the page, else what plays, else its own colours.
        assertEquals(StudioInput.Cover("hover"), from(StudioFollow.HYBRID, all))
        assertEquals(StudioInput.Cover("page"), from(StudioFollow.HYBRID, all.copy(hovered = null)))
        assertEquals(StudioInput.Cover("play"), from(StudioFollow.HYBRID, StudioArt(playing = "play")))
        assertEquals(StudioInput.BuiltIn, from(StudioFollow.HYBRID, StudioArt()))
        assertEquals(StudioInput.Cover("play"), from(StudioFollow.PLAYING, all))
        assertEquals(StudioInput.Cover("page"), from(StudioFollow.PAGE, all))
        assertEquals(StudioInput.BuiltIn, from(StudioFollow.HOVERED, all.copy(hovered = null)))
        assertIs<StudioInput.Palette>(from(StudioFollow.FIXED, all))
    }

    @Test
    fun `a wallpaper that Windows cannot name leaves the built-in ground`() {
        val style = StudioStyle.of(DesktopLook.WALLPAPER)
        assertEquals(StudioInput.BuiltIn, studioInput(DesktopLook.WALLPAPER, style, StudioArt(), null))
        assertEquals(StudioInput.Solid(5), studioInput(DesktopLook.WALLPAPER, style, StudioArt(), StudioInput.Solid(5)))
    }

    @Test
    fun `a kept wallpaper outlives the original, and each look has its own`() {
        val home = folder.resolve("home")
        val red = png("red.png", Color.Red)
        val first = StudioWallpaper.keep(StudioInput.File("$red", 1), home)
        val second = StudioWallpaper.keep(StudioInput.File("${png("blue.png", Color.Blue)}", 1), home)
        assertNotEquals(first, second)
        Files.delete(red)
        val kept = assertIs<StudioInput.File>(StudioWallpaper.kept(first))
        assertEquals(first, kept.path)
        assertNotNull(StudioImages.make(DesktopLook.WALLPAPER, StudioStyle(), kept, null))
        assertEquals(StudioInput.Solid(0xFF102030.toInt()), StudioWallpaper.kept(StudioWallpaper.keep(StudioInput.Solid(0xFF102030.toInt()), home)))
        StudioWallpaper.tidy(setOf(second), home)
        assertEquals(listOf(second), Files.list(home).use { all -> all.map { it.toString() }.toList() })
    }

    @Test
    fun `trying a look out changes nothing until it is applied`() {
        val saved = DesktopLook.entries.associateWith { StudioStyle.of(it) }
        val draft = StudioDraft(DesktopLook.REFINED) { saved.getValue(it) }
        assertFalse(draft.differs(DesktopLook.REFINED))
        draft.look = DesktopLook.GRAPHITE
        assertTrue(draft.differs(DesktopLook.REFINED))
        draft.style = draft.style.copy(highlight = 1f)
        draft.look = DesktopLook.PORCELAIN
        assertEquals(StudioStyle.of(DesktopLook.PORCELAIN), draft.style)
        draft.look = DesktopLook.GRAPHITE
        assertEquals(1f, draft.style.highlight, "what was tried on one look waits there")
        draft.restoreDefaults()
        assertEquals(StudioStyle.of(DesktopLook.GRAPHITE), draft.style)
        draft.style = draft.style.copy(highlight = 0f)
        draft.look = DesktopLook.PORCELAIN
        draft.applied(DesktopLook.PORCELAIN)
        draft.look = DesktopLook.GRAPHITE
        assertEquals(0f, draft.style.highlight, "applying one look keeps what was tried on another")
        draft.cancel(DesktopLook.REFINED)
        assertFalse(draft.differs(DesktopLook.REFINED))
        assertEquals(StudioStyle.of(DesktopLook.GRAPHITE), saved.getValue(DesktopLook.GRAPHITE))
    }

    @Test
    fun `frosted glass is lit from the picture behind it`() {
        val cover = plain(Color(0xFF2266CC))
        val style = StudioStyle.of(DesktopLook.LIQUID_GLASS)
        val picture = assertNotNull(StudioImages.make(DesktopLook.LIQUID_GLASS, style, StudioInput.Cover("x"), cover))
        val at = picture.frosted.toPixelMap()[10, 10]
        assertTrue(at.blue > at.red, "the cover's blue is in it")
        assertTrue(picture.frosted.width <= picture.image.width)
    }

    @Test
    fun `the Studio page draws wide and narrow, in a dark look and a light one`() {
        for ((look, width) in listOf(DesktopLook.REFINED to 1200, DesktopLook.LIQUID_GLASS to 1200, DesktopLook.PORCELAIN to 1200, DesktopLook.PORCELAIN to 560)) {
            refinedPicture("studio-${look.name.lowercase()}-$width", width, 800) {
                BrioDress(look, StudioStyle.of(look), solid = false, accent = null) {
                    Box(Modifier.fillMaxSize().background(LocalBrioTokens.current.ground)) { StudioGallery(null) {} }
                }
            }
        }
    }
}
