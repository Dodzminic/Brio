package com.music.bitchord.desktop

import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class DesktopLocalArtworkTest {
    private val fixtures = File("src/test/resources/local-art").toPath()
    private val cover = Files.readAllBytes(fixtures.resolve("cover.png"))

    /** The cover a tagger embedded comes back byte for byte, in each container people use. */
    @Test
    fun readsTheEmbeddedCoverOfMp3FlacAndM4a() {
        for (name in listOf("with-cover.mp3", "with-cover.flac", "with-cover.m4a")) {
            assertContentEquals(cover, DesktopLocalArtwork.embedded(fixtures.resolve(name)), name)
        }
        assertNull(DesktopLocalArtwork.embedded(fixtures.resolve("plain.mp3")))
    }

    /** A song's art is an image file a loader can open; no art at all is a null, and a folder cover fills in. */
    @Test
    fun givesAFileUrlAndFallsBackToTheFolderCover() {
        val url = assertNotNull(DesktopLocalArtwork.urlFor(fixtures.resolve("with-cover.mp3"), 1L, 1L))
        assertContentEquals(cover, Files.readAllBytes(Path.of(URI(url))))

        val folder = Files.createTempDirectory("brio-art")
        val song = Files.copy(fixtures.resolve("plain.mp3"), folder.resolve("song.mp3"))
        val stamp = System.nanoTime()
        assertNull(DesktopLocalArtwork.urlFor(song, 2L, stamp))
        Files.copy(fixtures.resolve("cover.png"), folder.resolve("folder.png"))
        // Asked again (the "none" marker is now set), the folder's picture is used.
        assertEquals(folder.resolve("folder.png").toUri().toString(), DesktopLocalArtwork.urlFor(song, 2L, stamp))
    }
}
