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

    private fun shelf(root: java.nio.file.Path, vararg names: String) = names.map { name ->
        root.resolve(name).also { java.nio.file.Files.createDirectories(it.parent); java.nio.file.Files.write(it, ByteArray(16)) }
    }

    private fun scan(roots: List<java.nio.file.Path>, previous: List<com.music.bitchord.data.model.Song> = emptyList(), only: java.nio.file.Path? = null, stopped: () -> Boolean = { false }, inCloud: (java.nio.file.Path) -> Boolean = { false }) =
        DesktopLocalMusic.scan(roots, previous, false, false, DownloadCovers(emptyList()), only = only, stopped = stopped, inCloud = inCloud)

    private fun DesktopLocalMusic.Scan.names() = songs.map { java.nio.file.Path.of(it.localPath!!).fileName.toString() }.sorted()

    private fun <T> inFolder(block: (java.nio.file.Path) -> T): T {
        val folder = java.nio.file.Files.createTempDirectory("brio-folders")
        return try { block(folder) } finally { folder.toFile().deleteRecursively() }
    }

    @Test
    fun `one library out of several folders, each file once`() = inFolder { top ->
        shelf(top, "c/a.mp3", "d/b.mp3", "d/deep/er/c.flac", "f/d.ogg")
        val roots = listOf("c", "d", "d/deep", "f").map(top::resolve)
        assertEquals(listOf("a.mp3", "b.mp3", "c.flac", "d.ogg"), scan(roots).names())
    }

    @Test
    fun `an unplugged drive keeps its songs, and they are read again when it returns`() = inFolder { top ->
        shelf(top, "c/a.mp3", "d/b.mp3")
        val roots = listOf(top.resolve("c"), top.resolve("d"))
        val first = scan(roots)
        java.nio.file.Files.move(top.resolve("d"), top.resolve("away"))
        val without = scan(roots, first.songs)
        assertEquals(listOf(top.resolve("d")), without.unavailable)
        assertEquals(listOf("a.mp3", "b.mp3"), without.names())
        shelf(top, "away/new.mp3")
        java.nio.file.Files.move(top.resolve("away"), top.resolve("d"))
        val back = scan(roots, without.songs)
        assertTrue(back.unavailable.isEmpty())
        assertEquals(listOf("a.mp3", "b.mp3", "new.mp3"), back.names())
    }

    @Test
    fun `one folder can be read again without touching the rest`() = inFolder { top ->
        shelf(top, "c/a.mp3", "d/b.mp3")
        val roots = listOf(top.resolve("c"), top.resolve("d"))
        val first = scan(roots)
        shelf(top, "c/new.mp3", "d/unseen.mp3")
        java.nio.file.Files.delete(top.resolve("c/a.mp3"))
        assertEquals(listOf("b.mp3", "new.mp3"), scan(roots, first.songs, only = top.resolve("c")).names())
    }

    @Test
    fun `a stopped scan gives no half list`() = inFolder { top ->
        shelf(top, *Array(50) { "s$it.mp3" })
        val asked = java.util.concurrent.atomic.AtomicInteger()
        kotlin.test.assertFailsWith<java.util.concurrent.CancellationException> { scan(listOf(top), stopped = { asked.incrementAndGet() > 60 }) }
        assertEquals(50, scan(listOf(top)).songs.size)
    }

    @Test
    fun `files that are only in the cloud are named, not opened`() = inFolder { top ->
        shelf(top, "here.mp3", "cloud.mp3")
        val found = scan(listOf(top), inCloud = { it.fileName.toString() == "cloud.mp3" })
        assertEquals(listOf("here.mp3"), found.names())
        assertTrue("cloud" in found.skipped.single().reason)
    }

    @Test
    fun `Windows' own mark for a file kept online is understood`() = inFolder { top ->
        if (!DesktopPlatform.isWindows) return@inFolder
        val (here, away) = shelf(top, "here.mp3", "away.mp3")
        assertEquals(0, ProcessBuilder("attrib", "+O", away.toString()).start().waitFor())
        assertEquals(listOf("here.mp3"), DesktopLocalMusic.scan(listOf(top), emptyList(), false, false, DownloadCovers(emptyList())).names())
        assertTrue(java.nio.file.Files.exists(here))
    }

    @Test
    fun `a folder over others takes their place, one inside adds nothing`() = inFolder { top ->
        shelf(top, "music/rock/a.mp3", "other/b.mp3")
        val (music, rock, other) = listOf("music", "music/rock", "other").map(top::resolve)
        assertEquals(listOf(other, music) to listOf(music), DesktopLocalMusic.withFolders(listOf(rock, other), listOf(music)))
        assertEquals(listOf(music) to emptyList(), DesktopLocalMusic.withFolders(listOf(music), listOf(rock, music)))
        assertEquals(setOf(rock, other), DesktopLocalMusic.withFolders(emptyList(), listOf(rock, other)).first.toSet())
    }
}
