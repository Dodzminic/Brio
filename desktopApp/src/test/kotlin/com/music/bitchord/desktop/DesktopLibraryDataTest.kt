package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.downloads.DownloadStep
import com.music.bitchord.desktop.downloads.Got
import com.music.bitchord.desktop.downloads.Place
import com.music.bitchord.desktop.downloads.Served
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** Folders, covers, play times and the paused download, all on files made for the test. */
class DesktopLibraryDataTest {
    private val root = Files.createTempDirectory("brio-data")

    @AfterTest
    fun clean() { root.toFile().deleteRecursively() }

    private fun song(id: String, path: String? = null, cover: String? = null, album: String? = null) =
        Song(id, "Title $id", "Artist", cover, localPath = path, albumId = album)

    // ── Folders ──

    @Test
    fun `the single folder of older versions is still read`() {
        assertEquals(listOf(Path.of("D:\\Music")), DesktopLocalMusic.savedFolders("", "D:\\Music"))
        assertEquals(listOf(Path.of("D:\\A"), Path.of("E:\\B")), DesktopLocalMusic.savedFolders("D:\\A\nE:\\B\n", "D:\\Old"))
        assertTrue(DesktopLocalMusic.savedFolders("", "").isEmpty())
    }

    @Test
    fun `a folder inside one already added is not added again`() {
        val (all, added) = DesktopLocalMusic.withFolders(listOf(root), listOf(root.resolve("Albums"), root.resolveSibling("other")))
        assertEquals(listOf(root.resolveSibling("other")), added)
        assertEquals(2, all.size)
    }

    @Test
    fun `songs on an unplugged drive are kept, not swapped for another folder`() {
        val here = root.resolve("here").createDirectories()
        val gone = root.resolve("gone")
        TestAudio.write(here.resolve("One.flac"), "flac", "flac")
        val before = listOf(song("g", gone.resolve("Old.flac").toString()), song("x", root.resolve("elsewhere.flac").toString()))
        val scan = DesktopLocalMusic.scan(listOf(here, gone), before, false, false, DownloadCovers(emptyList()))
        assertEquals(listOf(gone), scan.unavailable)
        assertEquals(setOf("One", "Title g"), scan.songs.map { it.title }.toSet())
        val read = scan.songs.first { it.title == "One" }
        assertEquals(listOf("FLAC", 16, 44_100, "0:02"), listOf(read.localFormat, read.localBitsPerSample, read.localSampleRateHz, read.durationText))
        assertEquals(Files.size(here.resolve("One.flac")), read.localFileSizeBytes)
    }

    @Test
    fun `a change deep down, in a folder made after watching began, is noticed`() {
        FileSystems.getDefault().newWatchService().use { service ->
            DesktopLocalMusicWatcher.register(root, service)
            val deep = root.resolve("a/b/c/d/e/f").createDirectories()
            deep.resolve("song.opus").writeText("x")
            val names = mutableListOf<String>()
            val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
            while (names.none { it.endsWith("song.opus") } && System.nanoTime() < until) {
                val key = service.poll(200, TimeUnit.MILLISECONDS) ?: continue
                key.pollEvents().forEach { names += it.context().toString() }
                key.reset()
            }
            if (DesktopPlatform.isWindows) assertTrue(names.any { it.endsWith("song.opus") }, names.toString())
        }
    }

    @Test
    fun `Windows has a folder window to offer`() {
        if (!DesktopPlatform.isWindows) return
        DesktopFolderPicker.withDialog("Test", root, many = true) { dialog ->
            assertTrue(DesktopFolderPicker.options(dialog) and DesktopFolderPicker.PICK_FOLDERS != 0)
        }
    }

    // ── Covers and records ──

    @Test
    fun `a cover is matched by path or album id and never by title`() {
        val covers = DownloadCovers(listOf(song("a", "C:\\M\\a.flac", "http://a", "al"), song("b", "C:\\M\\b.flac", null, "al"), song("c", "C:\\M\\c.flac")))
        assertEquals("http://a", covers.forFile(Path.of("c:\\m\\A.flac")))
        assertEquals("http://a", covers.forFile(Path.of("C:\\M\\b.flac")))
        assertNull(covers.forFile(Path.of("C:\\M\\c.flac")))
        assertNull(covers.forFile(Path.of("C:\\Other\\Title a.flac")))
    }

    @Test
    fun `a cover found online has to be the same recording`() {
        val mine = song("m").copy(title = "Rises", artist = "Ben&Ben", durationText = "4:00")
        fun found(artist: String, length: String) = Song("f", "Rises", artist, "http://f", durationText = length)
        assertNotNull(DesktopCoverFinder.pick(listOf(found("Ben&Ben", "4:01")), mine))
        assertNull(DesktopCoverFinder.pick(listOf(found("Somebody Else", "4:01")), mine))
        assertNull(DesktopCoverFinder.pick(listOf(found("Ben&Ben", "4:12")), mine))
        assertNull(DesktopCoverFinder.pick(listOf(found("Ben&Ben", "4:01")), mine.copy(durationText = null)))
        assertFalse(DesktopCoverFinder.canMatch(mine.copy(artist = "On This Computer")))
    }

    @Test
    fun `files with no record are found and a record on an absent drive is kept`() {
        val known = TestAudio.write(root.resolve("A - Known.flac"), "flac", "flac")
        TestAudio.write(root.resolve("B - Loose.flac"), "flac", "flac")
        assertEquals(listOf("Loose"), DesktopDownloadManager.unrecorded(listOf(song("k", known.toString())), root).map { it.title })
        val absent = ('A'..'Z').map { "$it:\\" }.first { !Files.exists(Path.of(it)) }
        val records = listOf(song("k", known.toString()), song("d", root.resolve("deleted.flac").toString()), song("u", "${absent}x.flac"))
        assertEquals(if (DesktopPlatform.isWindows) listOf("k", "u") else listOf("k"), DesktopDownloadManager.verified(records).map { it.videoId })
    }

    @Test
    fun `showing a missing file opens nothing`() {
        assertFalse(DesktopLocalMusic.showInFolder(root.resolve("not-here.flac")))
        assertFalse(DesktopLocalMusic.openFolder(root.resolve("nor-here")))
    }

    // ── History ──

    private val today = LocalDate.of(2026, 12, 22)
    private fun at(day: LocalDate, hour: Int) = day.atTime(LocalTime.of(hour, 0)).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test
    fun `plays are kept with their times and a damaged line loses only itself`() {
        val file = root.resolve("plays.tsv")
        val history = DesktopPlayHistory(file)
        history.add(DesktopPlay(song("a"), 5))
        Files.writeString(file, "rubbish\n", java.nio.file.StandardOpenOption.APPEND)
        history.add(DesktopPlay(song("b"), 9))
        assertEquals(listOf("b" to 9L, "a" to 5L), history.load().map { it.song.videoId to it.at })
        repeat(1_010) { history.add(DesktopPlay(song("n$it"), 10L + it)) }
        assertEquals(500, history.load().size)
        assertEquals("n1009", history.load().first().song.videoId)
        assertTrue(Files.readAllLines(file).size <= 1_001)
    }

    @Test
    fun `history falls under its days and nothing gets a time nobody noted`() {
        val local = listOf(DesktopPlay(song("a"), at(today, 9)), DesktopPlay(song("a"), at(today, 12)), DesktopPlay(song("b"), at(today.minusDays(1), 8)), DesktopPlay(song("c"), at(today.minusDays(5), 8)))
        val groups = historyGroups(local, listOf(song("a"), song("old")), emptyList(), today, ZoneOffset.UTC)
        assertEquals(listOf(HISTORY_TODAY, HISTORY_YESTERDAY, HISTORY_EARLIER), groups.map { it.title })
        assertEquals(listOf(at(today, 12), at(today, 9)), groups[0].plays.map { it.at })
        assertEquals(listOf("c" to at(today.minusDays(5), 8), "old" to null), groups[2].plays.map { it.song.videoId to it.at })
    }

    @Test
    fun `the account's days join the same days here`() {
        val local = listOf(DesktopPlay(song("a"), at(today, 9)))
        val account = listOf("Today" to listOf(song("a"), song("phone")), "Last week" to listOf(song("w")), "" to listOf(song("z")))
        val groups = historyGroups(local, listOf(song("w"), song("old")), account, today, ZoneOffset.UTC)
        assertEquals(listOf(HISTORY_TODAY, "Last week", HISTORY_ACCOUNT, HISTORY_EARLIER), groups.map { it.title })
        assertEquals(listOf("a" to at(today, 9), "phone" to null), groups[0].plays.map { it.song.videoId to it.at })
        assertEquals(listOf("old"), groups.last().plays.map { it.song.videoId })
    }

    @Test
    fun `a week is seven days and the seven before them`() {
        fun day(back: Long) = today.minusDays(back).toString()
        val december = DesktopListeningStats.Bucket("2026-12", days = linkedMapOf(day(0) to 10L, day(6) to 5L, day(7) to 3L, day(13) to 1L, day(14) to 100L))
        assertEquals(15L to 4L, DesktopListeningStats.weekOf(listOf(december), today))
    }

    // ── The queue ──

    @Test
    fun `a paused song keeps its place and the next one still downloads`() = runBlocking {
        val usual = DesktopDownloadQueue.transfer
        try {
            DesktopDownloadQueue.transfer = { song, _, step, progress ->
                step(DownloadStep.DOWNLOADING)
                progress(4, 10)
                if (song.videoId.startsWith("stuck")) awaitCancellation()
                Result.success(Served(java.nio.file.Path.of(song.videoId), Got.FETCHED, null))
            }
            // Every worker busy, and one more waiting behind them.
            val stuck = List(DesktopDownloadQueue.WORKERS) { "stuck$it" }
            stuck.forEach { DesktopDownloadQueue.enqueue(song(it)) }
            until { stuck.all { (DesktopDownloadQueue.active.value[it]?.state as? DesktopDownloadState.Running)?.fraction == 0.4f } }
            DesktopDownloadQueue.enqueue(song("next"))
            stuck.forEach(DesktopDownloadQueue::pause)
            until { "next" !in DesktopDownloadQueue.active.value }
            delay(50)
            stuck.forEach { assertEquals(DesktopDownloadState.Paused(0.4f, false), DesktopDownloadQueue.active.value[it]?.state) }
            DesktopDownloadQueue.retry("stuck0")
            until { DesktopDownloadQueue.active.value["stuck0"]?.state is DesktopDownloadState.Running }
        } finally {
            DesktopDownloadQueue.cancelAll()
            DesktopDownloadQueue.transfer = usual
        }
    }

    @Test
    fun `a song wanted by two playlists is seen to in both, and each is counted by itself`() = runBlocking {
        val (usual, end) = DesktopDownloadQueue.transfer to DesktopDownloadQueue.settled
        val seen = java.util.concurrent.ConcurrentLinkedQueue<String>()
        val settled = java.util.concurrent.ConcurrentLinkedQueue<String>()
        val go = kotlinx.coroutines.CompletableDeferred<Unit>()
        var broken = true
        fun place(list: String) = Place(list, "folder", "name")
        fun batch(id: String) = DesktopDownloadQueue.batches.value[id]!!
        try {
            DesktopDownloadQueue.settled = { settled += it.id }
            DesktopDownloadQueue.transfer = { song, place, _, _ ->
                go.await()
                seen += "${song.videoId}/${place?.collection}"
                if (song.videoId == "bad" && broken) Result.failure(java.io.IOException("no")) else
                    Result.success(Served(java.nio.file.Path.of("${song.videoId}-${place?.collection}"), if (place?.collection == "two") Got.REUSED else Got.FETCHED, null))
            }
            DesktopDownloadQueue.enqueue(DownloadBatch("one", "One", "f", 0), listOf("a", "b", "bad").map { song(it) to place("one") })
            until { DesktopDownloadQueue.active.value["a"]?.state is DesktopDownloadState.Running }
            // Asked for while it is under way already, by another list and by itself.
            DesktopDownloadQueue.enqueue(DownloadBatch("two", "Two", "f", 0), listOf("a", "c").map { song(it) to place("two") })
            DesktopDownloadQueue.enqueue(song("a"))
            DesktopDownloadQueue.enqueue(DownloadBatch("one", "One", "f", 0), listOf("a", "b", "bad").map { song(it) to place("one") })
            go.complete(Unit)
            until { batch("one").settled && batch("two").settled && DesktopDownloadQueue.active.value.keys == setOf("bad") }
            assertEquals(listOf("a/null", "a/one", "a/two", "b/one", "bad/one", "c/two"), seen.sorted())
            assertEquals(listOf(3, 2, 0, 1), batch("one").let { listOf(it.total, it.fetched, it.reused, it.failed.size) })
            assertEquals(listOf(2, 2), batch("two").let { listOf(it.total, it.reused) })
            broken = false
            DesktopDownloadQueue.retryAll()
            until { batch("one").done == 3 }
            assertEquals(7, seen.size)
            until { settled.sorted() == listOf("one", "one", "two") }
            // One called off is not waited for.
            DesktopDownloadQueue.transfer = { _, _, _, _ -> awaitCancellation() }
            DesktopDownloadQueue.enqueue(DownloadBatch("three", "Three", "f", 0), List(3000) { song("n$it") to place("three") })
            DesktopDownloadQueue.pauseAll()
            assertEquals(false, batch("three").settled)
            DesktopDownloadQueue.cancelAll()
            assertEquals(3000 to true, batch("three").let { it.skipped to it.settled })
        } finally {
            DesktopDownloadQueue.cancelAll()
            DesktopDownloadQueue.transfer = usual
            DesktopDownloadQueue.settled = end
            listOf("one", "two", "three").forEach(DesktopDownloadQueue::clearBatch)
        }
    }

    private suspend fun until(met: () -> Boolean) = withTimeout(5_000) { while (!met()) delay(10) }

    @Test
    fun `account days that share a heading become one group`() {
        fun one(id: String) = Song(id, id, "x", null)
        val account = listOf("" to listOf(one("a")), "" to listOf(one("b")), "Earlier" to listOf(one("c")))
        val groups = historyGroups(emptyList(), listOf(one("old")), account, java.time.LocalDate.of(2026, 12, 22), ZoneOffset.UTC)
        assertEquals(groups.map { it.title }.distinct(), groups.map { it.title })
        assertEquals(setOf("a", "b", "c", "old"), groups.flatMap { it.plays }.map { it.song.videoId }.toSet())
    }

    @Test
    fun `a new pass ends the last one and no cover is fetched twice`() = runBlocking {
        val songs = listOf("a", "b").map { id -> song(id, root.resolve("$id.mp3").also { it.writeText(id) }.toString(), "http://covers/$id") }
        val asked = java.util.concurrent.ConcurrentLinkedQueue<String>()
        val (started, answer) = java.util.concurrent.CountDownLatch(1) to java.util.concurrent.CountDownLatch(1)
        val picture = com.music.bitchord.desktop.metadata.testPicture(40)
        val fetch = { url: String? -> asked += url!!; started.countDown(); answer.await(5, TimeUnit.SECONDS); picture }
        try {
            val first = launch { DesktopCoverFinder.keepKnown(songs, fetch) }
            withContext(Dispatchers.IO) { started.await(5, TimeUnit.SECONDS) }
            val second = launch { DesktopCoverFinder.keepKnown(songs, fetch) }
            delay(100)
            answer.countDown()
            joinAll(first, second)
            assertEquals(listOf("http://covers/a", "http://covers/b"), asked.toList())
        } finally { forget(songs) }
    }

    @Test
    fun `a WebP cover is saved as a JPEG, so it is not fetched on every scan`() = runBlocking {
        val songs = listOf(song("w", root.resolve("w.mp3").also { it.writeText("w") }.toString(), "http://covers/w"))
        val webp = org.jetbrains.skia.Image.makeFromEncoded(com.music.bitchord.desktop.metadata.testPicture(40))
            .encodeToData(org.jetbrains.skia.EncodedImageFormat.WEBP, 90)!!.bytes
        assertNull(DesktopLocalArtwork.pictureType(webp))
        var asked = 0
        try {
            repeat(2) { DesktopCoverFinder.keepKnown(songs) { asked++; webp } }
            assertEquals(1, asked)
            assertEquals("image/jpeg", DesktopLocalArtwork.pictureType(assertNotNull(DesktopLocalArtwork.saved(Path.of(songs[0].localPath!!)))))
            assertFalse(DesktopLocalArtwork.keep(Path.of(songs[0].localPath!!), "not a picture".toByteArray()))
        } finally { forget(songs) }
    }

    /** The covers go to Brio's own cache; the test takes its own out again. */
    private fun forget(songs: List<Song>) = songs.forEach { song ->
        val file = Path.of(song.localPath!!)
        DesktopLocalArtwork.urlFor(file, Files.size(file), Files.getLastModifiedTime(file).toMillis())
            ?.let { Files.deleteIfExists(Path.of(java.net.URI(it))) }
    }
}
