package com.music.bitchord.desktop.transfer

import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.TestAudio
import com.music.bitchord.desktop.TestDsd
import com.music.bitchord.desktop.downloads.SafeCopy
import com.music.bitchord.desktop.metadata.CoverChange
import com.music.bitchord.desktop.metadata.SafeTagWriter
import com.music.bitchord.desktop.metadata.TagChange
import com.music.bitchord.desktop.metadata.TagField
import com.music.bitchord.desktop.metadata.testPicture
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.FileTime
import kotlin.io.path.name
import kotlin.io.path.readBytes
import kotlin.io.path.writeBytes
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield

/** Copies into temporary folders only; every file is made here. */
class DeviceTransferTest {
    private val top = Files.createTempDirectory("brio-transfer")
    private val music = Files.createDirectories(top.resolve("Music"))
    private val device = Files.createDirectories(top.resolve("Player"))
    private val transfer = DeviceTransfer({ listOf(music) }, { it.videoId.startsWith("yt") }, { it.name.startsWith("cloud") })

    @AfterTest
    fun clean() { top.toFile().deleteRecursively() }

    private fun file(place: String, size: Int = 40_000, seed: Int = place.hashCode()): Path =
        music.resolve(place).also { Files.createDirectories(it.parent); it.writeBytes(Random(seed).nextBytes(size)); Files.setLastModifiedTime(it, FileTime.fromMillis(1_600_000_000_000)) }

    private fun song(path: Path, artist: String = "El Manu", album: String? = "Bahay", id: String = path.toString()) = Song(id, path.name, artist, null, albumName = album, localPath = path.toString())

    private fun send(songs: List<Song>, layout: TransferLayout = TransferLayout.ARTIST_ALBUM, choice: IfThere = IfThere.SKIP, to: Path = device) = runBlocking {
        TransferRun(transfer.plan(songs, to, layout), choice).also { transfer.run(it) }
    }

    /** Everything under [folder], with what is in it. */
    private fun all(folder: Path) = Files.walk(folder).use { walk -> walk.filter(Files::isRegularFile).toList() }.associate { folder.relativize(it).toString().replace('\\', '/') to it.readBytes().contentHashCode() }

    @Test
    fun `every kind of music file arrives the same to the last byte, tags and cover with it`() {
        val made = listOf(
            TestAudio.write(music.resolve("a.flac"), "flac", "flac"), TestAudio.write(music.resolve("b.wav"), "wav", "pcm_s16le"),
            TestAudio.write(music.resolve("c.mp3"), "mp3", "libmp3lame"), TestAudio.write(music.resolve("d.m4a"), "ipod", "aac"), TestAudio.write(music.resolve("e.opus"), "ogg", "libopus"),
            TestDsd.dsf(music.resolve("f.dsf").toFile(), 64, 4).toPath(), TestDsd.dff(music.resolve("g.dff").toFile(), 128, 20_000).toPath(),
        )
        made.take(4).forEach { SafeTagWriter().write(it, TagChange(mapOf(TagField.TITLE to "Tahanan \u65E5\u672C"), CoverChange.Put(testPicture(200)))) }
        val before = all(music)
        val run = send(made.map(::song), TransferLayout.ORIGINAL)
        assertEquals(7, run.copied.size)
        assertEquals(before, all(device))
        assertEquals(before, all(music))
        assertEquals(made.map { Files.getLastModifiedTime(it).toMillis() / 2000 }, run.copied.map { Files.getLastModifiedTime(it).toMillis() / 2000 })
        assertEquals(run.total, run.bytes)
    }

    @Test
    fun `folders follow the choice, and names no drive takes are mended`() {
        val one = song(file("Rock/El Manu/01 Umaga.flac"), artist = "AC/DC: Live?", album = "..")
        fun place(layout: TransferLayout, song: Song = one) = runBlocking { transfer.plan(listOf(song), device, layout) }.files.single().place.toString().replace('\\', '/')
        assertEquals("Rock/El Manu/01 Umaga.flac", place(TransferLayout.ORIGINAL))
        assertEquals("AC-DC - Live/Unknown Album/01 Umaga.flac", place(TransferLayout.ARTIST_ALBUM))
        assertEquals("Unknown Artist/CON_/x.flac", place(TransferLayout.ALBUM_ARTIST_ALBUM, song(file("x.flac"), "On This Computer", "CON")))
        // From outside the library, the folder it lies in goes with it.
        val stray = Files.createDirectories(top.resolve("Elsewhere/Demo")).resolve("s.mp3").also { it.writeBytes(ByteArray(10)) }
        assertEquals("Demo/s.mp3", place(TransferLayout.ORIGINAL, song(stray)))
    }

    @Test
    fun `nothing can be put outside the folder that was chosen`() {
        listOf("..\\..\\evil", "../../evil", "C:\\Windows", "..", "\\\\server\\share").forEach { bad ->
            val plan = runBlocking { transfer.plan(listOf(song(file("t.flac"), bad, bad)), device, TransferLayout.ARTIST_ALBUM) }
            assertTrue(plan.files.all { DeviceTransfer.within(device.resolve(it.place), device) }, "$bad: ${plan.files.map { it.place }}")
        }
        assertFalse(DeviceTransfer.within(device.resolve("a/../../x"), device))
        assertFalse(DeviceTransfer.within(device, device))
    }

    @Test
    fun `a file already there is skipped, kept beside, or replaced only when asked`() {
        val here = file("Umaga.flac", seed = 1)
        val there = Files.createDirectories(device.resolve("El Manu/Bahay")).resolve("Umaga.flac").also { it.writeBytes(byteArrayOf(1, 2, 3)) }
        val skipped = send(listOf(song(here)))
        assertEquals(listOf(0, 0), listOf(skipped.copied.size, skipped.count))
        assertContentEquals(byteArrayOf(1, 2, 3), there.readBytes())

        assertEquals(listOf("Umaga (2).flac"), send(listOf(song(here)), choice = IfThere.KEEP_BOTH).copied.map { it.name })
        assertContentEquals(byteArrayOf(1, 2, 3), there.readBytes())

        assertEquals(1, send(listOf(song(here)), choice = IfThere.REPLACE).copied.size)
        assertContentEquals(here.readBytes(), there.readBytes())
        assertEquals(setOf("Umaga.flac", "Umaga (2).flac"), all(there.parent).keys)
    }

    @Test
    fun `the library itself is never written over`() {
        val original = file("El Manu/Bahay/Umaga.flac", seed = 1)
        val other = file("Other/Umaga.flac", seed = 2)
        val before = all(music)
        // Sent into the music folder itself: once onto itself, once onto another of the listener's files.
        val run = send(listOf(song(original)), choice = IfThere.REPLACE, to = music)
        val second = send(listOf(song(other)), choice = IfThere.REPLACE, to = music)
        assertEquals(listOf(0, 1, 0, 1), listOf(run.copied.size, run.skipped.size, second.copied.size, second.skipped.size))
        assertEquals(before, all(music))
    }

    @Test
    fun `two of a lot with one name both arrive, and one file goes once`() {
        val a = file("A/Umaga.flac", seed = 1)
        val b = file("B/Umaga.flac", seed = 2)
        val run = send(listOf(song(a), song(b), song(a, id = "cue track 2")))
        assertEquals(listOf("Umaga (2).flac", "Umaga.flac"), run.copied.map { it.name }.sorted())
        assertEquals(setOf(a.readBytes().contentHashCode(), b.readBytes().contentHashCode()), all(device).values.toSet())
    }

    @Test
    fun `what may not or cannot be copied is named with its reason`() {
        val plan = runBlocking {
            transfer.plan(
                listOf(song(file("ok.flac")), song(file("yt.m4a"), id = "yt1"), song(file("cloud.flac")), song(music.resolve("gone.flac")), Song("online", "Online", "X", null), song(file("x".repeat(230) + ".flac"))),
                device, TransferLayout.ARTIST_ALBUM,
            )
        }
        assertEquals(listOf("ok.flac"), plan.files.map { it.place.fileName.toString() })
        assertEquals(5, plan.left.size)
        assertEquals(5, plan.left.map { it.why }.distinct().size)
    }

    @Test
    fun `a file too big for the card, and a lot too big for the drive, are told before anything is copied`() {
        val big = song(music.resolve("big.dsf")) // 4 GB on paper only: the file is empty inside and takes no room
        java.io.RandomAccessFile(music.resolve("big.dsf").toFile().also { Files.newByteChannel(it.toPath(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE, StandardOpenOption.SPARSE).close() }, "rw").use { it.setLength(4L shl 30) }
        val songs = listOf(big, song(file("ok.flac")))
        val card = runBlocking { DeviceTransfer({ listOf(music) }, fat32 = { true }).plan(songs, device, TransferLayout.ORIGINAL) }
        assertEquals(listOf("ok.flac"), card.files.map { it.place.name })
        assertTrue("4 GB" in card.left.single().why)
        assertEquals(2, runBlocking { transfer.plan(songs, device, TransferLayout.ORIGINAL) }.files.size)
        assertEquals(listOf(true, false), listOf(40_001L, 40_000L).map { TransferPlan(device, card.files, emptyList(), it).fits(IfThere.SKIP) })
    }

    @Test
    fun `stopping halfway leaves no half file and no empty folder`() = runBlocking {
        val songs = List(6) { song(file("s$it.flac", 6_000_000), artist = "Artist $it") }
        val run = TransferRun(transfer.plan(songs, device, TransferLayout.ARTIST_ALBUM), IfThere.SKIP)
        val job = launch(Dispatchers.Default) { transfer.run(run) }
        while (run.copied.size < 2 && !run.over) yield()
        job.cancel()
        job.join()
        assertTrue(run.stopped && run.over)
        val left = all(device)
        assertEquals(run.copied.size, left.size)
        assertTrue(left.keys.none { it.endsWith(SafeCopy.PART) })
        assertEquals(run.copied.size, Files.list(device).use { it.count().toInt() })
    }

    @Test
    fun `a device pulled out ends the copy and says so for every song left`() {
        var there = true
        val pulled = DeviceTransfer({ listOf(music) }, inCloud = { false }, connected = { there })
        val songs = List(4) { song(file("s$it.flac")) }
        val run = runBlocking {
            TransferRun(pulled.plan(songs, device, TransferLayout.ORIGINAL), IfThere.SKIP).also {
                // The first song goes away under it, as every read or write would on a drive that is gone.
                Files.delete(music.resolve("s0.flac"))
                there = false
                pulled.run(it)
            }
        }
        assertEquals(4, run.failed.size)
        assertEquals(setOf("The device was disconnected"), run.failed.map { it.why }.toSet())
        assertTrue(all(device).isEmpty())
    }

    @Test
    fun `one song that fails does not hold up the rest`() {
        val songs = List(3) { song(file("s$it.flac")) }
        val run = runBlocking {
            TransferRun(transfer.plan(songs, device, TransferLayout.ORIGINAL), IfThere.SKIP).also { Files.delete(music.resolve("s1.flac")); transfer.run(it) }
        }
        assertEquals(listOf(2, 1), listOf(run.copied.size, run.failed.size))
    }

    @Test
    fun `a copy is read back from the drive itself where Windows allows it`() {
        val run = send(listOf(song(file("big.flac", 3_000_001))))
        assertEquals(1, run.copied.size)
        assertTrue(run.fromDrive)
    }

    @Test
    fun `speed and time left are only told once there is something to go by`() {
        val run = TransferRun(TransferPlan(device, listOf(Sending(music, 100_000_000, Path.of("a"), false)), emptyList(), 50_000_000), IfThere.SKIP)
        assertFalse(run.plan.fits(IfThere.SKIP))
        run.bytes = 1_000_000; run.elapsedMs = 1_000
        assertNull(run.perSecond)
        run.bytes = 40_000_000; run.elapsedMs = 4_000
        assertEquals(listOf(10_000_000L, 6L), listOf(run.perSecond, run.secondsLeft))
        assertEquals("about 2 min left", leftText(100))
        assertEquals("about 1 h 5 min left", leftText(3_900))
    }
}
