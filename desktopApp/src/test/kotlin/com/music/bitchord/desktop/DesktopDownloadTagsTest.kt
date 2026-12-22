package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Tags go in and the sound stays what it was, packet for packet. The files are made here with FFmpeg. */
class DesktopDownloadTagsTest {
    private val folder = Files.createTempDirectory("brio-tags")
    private val song = Song("v1", "Tahanan \u2014 \u00D1ame", "El Manu", null, albumName = "Bahay")
    private val cover = ByteArrayOutputStream().also { ImageIO.write(BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB), "jpg", it) }.toByteArray()

    @AfterTest
    fun clean() { folder.toFile().deleteRecursively() }

    private fun check(file: Path, extension: String) {
        val before = DesktopDownloadTags.sound(file)
        assertTrue(before.first > 10, "the sample has audio")
        assertTrue(DesktopDownloadTags.write(file, extension, song, cover))
        assertEquals(before, DesktopDownloadTags.sound(file))
        val tags = DesktopLocalTags.forFile(file, Files.size(file), 1, fresh = true)
        assertEquals(listOf(song.title, song.artist, song.albumName), listOf(tags.title, tags.artist, tags.album))
        assertContentEquals(cover, assertNotNull(DesktopLocalArtwork.embedded(file)))
        // It names itself now, so it is not written twice.
        assertFalse(DesktopDownloadTags.write(file, extension, song, cover))
        assertEquals(1, Files.list(folder).use { it.count() })
    }

    @Test
    fun `flac`() = check(TestAudio.write(folder.resolve("a.flac"), "flac", "flac"), "flac")

    @Test
    fun `mp3`() = check(TestAudio.write(folder.resolve("a.mp3"), "mp3", "mp3"), "mp3")

    @Test
    fun `m4a with its index at the end`() = check(TestAudio.write(folder.resolve("a.m4a"), "ipod", "aac"), "m4a")

    @Test
    fun `m4a with its index in front has every place moved on`() =
        check(TestAudio.write(folder.resolve("a.m4a"), "ipod", "aac", "movflags" to "faststart"), "m4a")

    @Test
    fun `m4a in fragments`() =
        check(TestAudio.write(folder.resolve("a.m4a"), "mp4", "aac", "movflags" to "frag_keyframe+empty_moov+default_base_moof+skip_trailer", "frag_duration" to "300000"), "m4a")

    @Test
    fun `a file that is not what it says is left alone`() {
        val file = folder.resolve("x.flac")
        Files.write(file, ByteArray(500) { it.toByte() })
        assertFalse(DesktopDownloadTags.write(file, "flac", song, cover))
        assertEquals(500, Files.size(file))
    }
}
