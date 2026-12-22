package com.music.bitchord.desktop

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class DesktopCoverDecodeTest {
    /** Left half red, right half blue. */
    private fun cover(width: Int, height: Int, format: String = "png"): ByteArray {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        image.createGraphics().apply {
            color = Color.RED; fillRect(0, 0, width / 2, height)
            color = Color.BLUE; fillRect(width / 2, 0, width - width / 2, height)
            dispose()
        }
        return ByteArrayOutputStream().also { ImageIO.write(image, format, it) }.toByteArray()
    }

    @Test
    fun aLargeCoverIsKeptOnlyAsLargeAsItsPlace() {
        val small = decodeCover(cover(1_400, 1_400), 96)
        assertEquals(96 to 96, small.width to small.height)
        val pixels = IntArray(96 * 96).also { small.readPixels(it) }
        fun near(argb: Int, r: Int, b: Int) = abs((argb shr 16 and 0xFF) - r) < 12 && abs((argb and 0xFF) - b) < 12
        assertTrue(near(pixels[48 * 96 + 10], 255, 0) && near(pixels[48 * 96 + 85], 0, 255), "the picture is still the same one")
    }

    @Test
    fun aWideCoverKeepsEnoughHeightToFillASquare() {
        val wide = decodeCover(cover(1_280, 720), 384)
        assertEquals(384, wide.height)
        assertEquals(683, wide.width)
    }

    @Test
    fun aSmallCoverIsNeverEnlarged() {
        val same = decodeCover(cover(60, 60), 512)
        assertEquals(60 to 60, same.width to same.height)
    }

    @Test
    fun aLocalCoverIsSharedByEveryPlaceOfItsSize() = runBlocking {
        val file = Files.createTempFile("cover", ".jpg").also { Files.write(it, cover(900, 900, "jpg")) }
        try {
            val url = file.toUri().toString()
            val loads = List(24) { async(Dispatchers.IO) { DesktopArtworkCache.load(url, 300) } }.awaitAll()
            val first = assertNotNull(loads.first())
            assertEquals(384, first.width)
            loads.forEach { assertSame(first, it) }
            assertSame(first, DesktopArtworkCache.cached(url, 384))
            assertNull(DesktopArtworkCache.cached(url, 96), "another size is another picture")
        } finally {
            Files.delete(file)
        }
    }

    @Test
    fun someoneLeavingDoesNotLoseTheCoverForTheOthers() = runBlocking {
        val file = Files.createTempFile("cover", ".png").also { Files.write(it, cover(700, 700)) }
        try {
            val url = file.toUri().toString()
            val go = CompletableDeferred<Unit>()
            val loads = List(40) { async(Dispatchers.IO) { go.await(); DesktopArtworkCache.load(url, 400) } }
            go.complete(Unit)
            loads.take(20).forEach { it.cancel() }
            loads.drop(20).awaitAll().forEach { assertNotNull(it) }
        } finally {
            Files.delete(file)
        }
    }

    @Test
    fun nothingComesOfAMissingCover() = runBlocking {
        assertNull(DesktopArtworkCache.load("file:///C:/nowhere/at-all.jpg", 96))
        assertNull(DesktopArtworkCache.load(null, 96))
    }

    @Test
    fun anOldVideoWithoutTheLargeCoverShowsTheOneItHas() {
        val asked = mutableListOf<String>()
        val bytes = downloadCover("https://i.ytimg.com/vi/abcdefghijk/maxresdefault.jpg") { url ->
            asked += url
            if ("maxres" in url) throw java.io.FileNotFoundException(url)
            byteArrayOf(1)
        }
        assertEquals(1, bytes.size)
        assertEquals("https://i.ytimg.com/vi/abcdefghijk/hqdefault.jpg", asked.last())
    }
}
