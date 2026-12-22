package com.music.bitchord.desktop

import java.nio.file.Files
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopLocalMusicScanTest {

    @Test
    fun `finds audio however deep it is filed, and only audio`() {
        val root = Files.createTempDirectory("brio-scan")
        try {
            // Artist / Album / Disc 1 / Bonus / Live: deeper than the old four-level walk reached.
            val deep = root.resolve("Artist/Album/Disc 1/Bonus/Live").createDirectories()
            deep.resolve("01 Song.flac").writeText("")
            root.resolve("Top.mp3").writeText("")
            root.resolve("cover.jpg").writeText("")
            val skipped = mutableListOf<DesktopLocalMusic.Skipped>()

            val found = DesktopLocalMusic.audioFilesUnder(root, filterNonMusic = false, skipped = skipped)
                .map { root.relativize(it).toString().replace('\\', '/') }
                .sorted()

            assertEquals(listOf("Artist/Album/Disc 1/Bonus/Live/01 Song.flac", "Top.mp3"), found)
            assertTrue(skipped.isEmpty(), skipped.toString())
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun `a root that cannot be read is reported, not silently empty`() {
        val missing = Files.createTempDirectory("brio-scan").also { it.toFile().delete() }
        val skipped = mutableListOf<DesktopLocalMusic.Skipped>()

        val found = DesktopLocalMusic.audioFilesUnder(missing, filterNonMusic = false, skipped = skipped)

        assertTrue(found.isEmpty())
        assertEquals(listOf("no longer there"), skipped.map { it.reason })
    }

    @Test
    fun `the non-music filter understands Windows folders`() {
        val root = Files.createTempDirectory("brio-scan")
        try {
            val ringtone = root.resolve("Ringtones").createDirectories().resolve("Chime.mp3")
            Files.write(ringtone, ByteArray(300 * 1024))
            assertEquals(false, DesktopLocalMusic.isMusic(ringtone))
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun `five thousand files in five hundred folders are all found, and quickly`() {
        val root = Files.createTempDirectory("brio-many")
        try {
            repeat(500) { folder ->
                val home = Files.createDirectories(root.resolve("Artist ${folder % 50}").resolve("Album $folder"))
                repeat(10) { Files.createFile(home.resolve("0$it Song.flac")) }
            }
            val skipped = mutableListOf<DesktopLocalMusic.Skipped>()
            val started = System.nanoTime()
            assertEquals(5_000, DesktopLocalMusic.audioFilesUnder(root, false, skipped).size)
            val ms = (System.nanoTime() - started) / 1_000_000
            println("5,000 files found in $ms ms")
            assertTrue(skipped.isEmpty() && ms < 20_000, "took $ms ms")
        } finally {
            root.toFile().deleteRecursively()
        }
    }
}
