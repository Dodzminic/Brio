package com.music.bitchord.desktop.metadata

import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.TestAudio
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** Finding what is missing, deciding what is certain, and writing only that. Nothing goes online here. */
class RepairTest {
    private val folder = Files.createTempDirectory("brio-repair")
    private val home = Files.createDirectories(folder.resolve("home"))
    private val stick = Files.createDirectories(folder.resolve("stick/Music"))
    private val asked = CopyOnWriteArrayList<String>()
    private val picture = testPicture(700, seed = 5)
    private var rows = "[]"

    @AfterTest
    fun clean() { folder.toFile().deleteRecursively() }

    private fun catalogue(mode: RepairNetwork = RepairNetwork.DATA_SAVER) =
        MusicCatalogue(mode, Fetch { asked += it; if ("search" in it) 200 to """{"results":$rows}""".toByteArray() else 200 to picture }, memory = null, pause = 0)

    private fun row(title: String, artist: String, album: String, ms: Int = 1000, track: Int = 2, by: String? = null) =
        """{"trackName":"$title","artistName":"$artist","collectionName":"$album","trackNumber":$track,"trackCount":10,"discNumber":1,"discCount":1,""" +
            """"releaseDate":"2008-05-19T07:00:00Z","primaryGenreName":"Rock","trackTimeMillis":$ms,"artworkUrl100":"https://a.test/${folder.fileName}/$album/100x100bb.jpg"${by?.let { ""","collectionArtistName":"$it"""" }.orEmpty()}}"""

    private fun song(place: Path, name: String, tags: TagFields = emptyMap(), cover: ByteArray? = null): Path {
        val file = TestAudio.write(place.resolve(name), "flac", "flac")
        if (tags.isNotEmpty() || cover != null) assertIs<WriteResult.Done>(SafeTagWriter().write(file, TagChange(tags, cover?.let(CoverChange::Put) ?: CoverChange.Keep)))
        return file
    }

    private fun named(title: String, artist: String, album: String? = null) = listOfNotNull(TagField.TITLE to title, TagField.ARTIST to artist, album?.let { TagField.ALBUM to it }).toMap()

    private fun plan(files: List<Path>, records: List<Song> = emptyList(), options: RepairOptions = RepairOptions(), catalogue: MusicCatalogue = catalogue(options.network)) =
        runBlocking { RepairPlanner(KnownSongs(records), catalogue, options).plan(files.map(TrackFile::read)) }

    private fun repair(files: List<Path>, records: List<Song> = emptyList(), options: RepairOptions = RepairOptions(), catalogue: MusicCatalogue = catalogue(options.network)) =
        runBlocking { RepairRunner(options, catalogue).run(plan(files, records, options, catalogue)) }

    private fun read(file: Path) = java.io.RandomAccessFile(file.toFile(), "r").use { TagFormat.of(AudioContainer.of(file))!!.read(it) }

    @Test
    fun `a copy on a stick is filled in from the download record, with nothing asked of the network`() {
        val own = song(home, "El Manu - Tahanan.flac", cover = picture)
        val copy = Files.copy(own, stick.resolve(own.fileName))
        assertIs<WriteResult.Done>(SafeTagWriter().write(copy, TagChange(emptyMap(), CoverChange.Remove)))
        val record = Song("v1", "Tahanan", "El Manu", "https://x.test/1.jpg", albumName = "Bahay", localPath = own.toString(), durationText = "0:01")
        val result = repair(listOf(copy), listOf(record), RepairOptions(network = RepairNetwork.CACHE_ONLY)).single()
        assertEquals(Outcome.REPAIRED, result.outcome, result.note)
        assertEquals(named("Tahanan", "El Manu", "Bahay"), read(copy).fields)
        assertEquals(600, CoverInfo.of(assertNotNull(read(copy).cover)).width)
        assertTrue(asked.isEmpty())
        assertEquals("El Manu - Tahanan.flac", Files.list(stick).use { all -> all.map { it.fileName.toString() }.toList() }.single())
    }

    @Test
    fun `what a file says already is never replaced, unless that is asked for`() {
        val file = song(home, "a.flac", named("My title", "El Manu", "Bahay"), testPicture(200))
        val record = Song("v1", "Other title", "El Manu", null, albumName = "Bahay", localPath = file.toString())
        rows = "[${row("My title", "El Manu", "Bahay")}]"
        repair(listOf(file), listOf(record))
        val now = read(file)
        assertEquals("My title", now.fields[TagField.TITLE])
        assertEquals(listOf("2008-05-19", "Rock", "2", "10"), listOf(TagField.DATE, TagField.GENRE, TagField.TRACK, TagField.TRACK_TOTAL).map { now.fields[it] })
        assertContentEquals(testPicture(200), now.cover)
        repair(listOf(file), listOf(record), RepairOptions(preserve = false))
        assertEquals("Other title", read(file).fields[TagField.TITLE])
    }

    @Test
    fun `another version, length or album is not taken for this one`() {
        val file = song(home, "a.flac", named("Tahanan", "El Manu"))
        rows = "[${row("Tahanan (Live)", "El Manu", "Live")},${row("Tahanan (Acoustic Version)", "El Manu", "Soft")},${row("Tahanan", "Somebody Else", "Covers")}]"
        plan(listOf(file)).single().let { assertFalse(it.hasWork); assertFalse(it.asks) }
        rows = "[${row("Tahanan", "El Manu", "Bahay", ms = 240_000)}]"
        plan(listOf(file)).single().let { assertFalse(it.hasWork); assertFalse(it.asks) }
        val placed = song(home, "b.flac", named("Tahanan", "El Manu", "Ibang Album"))
        rows = "[${row("Tahanan", "El Manu", "Bahay")}]"
        plan(listOf(placed)).single().let { assertFalse(it.hasWork); assertFalse(it.asks) }
    }

    @Test
    fun `two albums hold it, so the listener is asked, and what is chosen is written`() {
        val file = song(home, "a.flac", named("Tahanan", "El Manu"))
        rows = "[${row("Tahanan", "El Manu", "Bahay")},${row("Tahanan", "El Manu", "Best Of", track = 7)},${row("Tahanan", "El Manu", "Hits", by = "Various Artists")}]"
        val proposal = plan(listOf(file)).single()
        assertTrue(proposal.asks)
        assertEquals(listOf("Bahay", "Best Of"), proposal.candidates.map { it.album }.sorted())
        val shared = catalogue()
        assertEquals(Outcome.SKIPPED, runBlocking { RepairRunner(RepairOptions(), shared).run(listOf(proposal)) }.single().outcome)
        runBlocking { RepairRunner(RepairOptions(), shared).run(listOf(proposal.choose(proposal.candidates.first { it.album == "Best Of" }))) }
        val now = read(file)
        assertEquals("Best Of" to "7", now.fields[TagField.ALBUM] to now.fields[TagField.TRACK])
        assertNotNull(now.cover)
    }

    @Test
    fun `a name read off the file is taken only when name, artist and length all agree with one release`() {
        val file = song(home, "El Manu - Tahanan.flac")
        rows = "[${row("Tahanan", "El Manu", "Bahay")}]"
        val turned = song(home, "Tahanan - El Manu.flac")
        assertFalse(plan(listOf(turned)).single().let { it.hasWork || it.asks })
        repair(listOf(file))
        assertEquals("Tahanan" to "El Manu", read(file).fields.let { it[TagField.TITLE] to it[TagField.ARTIST] })
    }

    @Test
    fun `a song downloaded from two places is one record, and one played before is known by its name`() {
        val own = song(home, "El Manu - Tahanan.flac")
        val copy = Files.copy(own, stick.resolve(own.fileName))
        val record = Song("v1", "Tahanan", "El Manu", null, albumName = "Bahay", localPath = own.toString(), durationText = "0:01")
        val none = RepairOptions(network = RepairNetwork.CACHE_ONLY)
        assertEquals("Bahay", plan(listOf(copy), listOf(record, record.copy(videoId = "v2")), none).single().fields[TagField.ALBUM]?.first)
        val played = KnownSongs(emptyList(), listOf(Song("v3", "What? Do", "El Manu", null, albumName = "Bahay", durationText = "0:01"), Song("v4", "Tahanan", "El Manu", null, durationText = "3:20")))
        assertEquals("v3", played.forFile(stick.resolve("El Manu - What_ Do.flac"), 1, 1)?.videoId)
        assertNull(played.forFile(copy, 1, 1))
    }

    @Test
    fun `one cover for a whole album is fetched once`() {
        val files = (1..5).map { song(home, "$it.flac", named("Song $it", "El Manu", "Bahay")) }
        rows = (1..5).joinToString(",", "[", "]") { row("Song $it", "El Manu", "Bahay", track = it) }
        assertTrue(repair(files).all { it.outcome == Outcome.REPAIRED && it.coverChanged })
        assertEquals(1, asked.count { "search" !in it })
        assertTrue(asked.single { "search" !in it }.contains("600x600bb"))
        assertEquals((1..5).map { "$it" }, files.map { read(it).fields[TagField.TRACK] })
    }

    @Test
    fun `a song beside it on the same album lends its cover, and a broken one is replaced`() {
        val whole = song(home, "1.flac", named("One", "El Manu", "Bahay"), picture)
        val bare = song(home, "2.flac", named("Two", "El Manu", "Bahay"))
        val broken = song(home, "3.flac", named("Three", "El Manu", "Bahay"), picture.copyOf(picture.size / 2))
        val other = song(home, "4.flac", named("Four", "El Manu", "Iba"))
        assertTrue(Issue.BROKEN_ARTWORK in TrackFile.read(broken).issues)
        val before = Files.readAllBytes(whole)
        repair(listOf(whole, bare, broken, other), options = RepairOptions(network = RepairNetwork.CACHE_ONLY))
        assertTrue(readable(assertNotNull(read(bare).cover)) && readable(assertNotNull(read(broken).cover)))
        assertNull(read(other).cover)
        assertContentEquals(before, Files.readAllBytes(whole))
        assertTrue(asked.isEmpty())
    }

    @Test
    fun `a WebM is only copied into an Ogg when asked, and stays where it is`() {
        val webm = TestAudio.write(home.resolve("a.webm"), "webm", "libopus")
        val before = Files.readAllBytes(webm)
        val record = Song("v1", "Tahanan", "El Manu", "https://b.test/${folder.fileName}.jpg", localPath = webm.toString())
        assertEquals(Outcome.SKIPPED, repair(listOf(webm), listOf(record)).single().outcome)
        val made = assertNotNull(repair(listOf(webm), listOf(record), RepairOptions(convertWebm = true)).single().made)
        assertContentEquals(before, Files.readAllBytes(webm))
        assertEquals("Tahanan", read(made).fields[TagField.TITLE])
        assertNotNull(read(made).cover)
        assertEquals(Outcome.SKIPPED, repair(listOf(webm), listOf(record), RepairOptions(convertWebm = true)).single().outcome)
        assertEquals(2, Files.list(home).use { it.count() })
    }

    @Test
    fun `a cover beside the songs is made only for one album, and never over another`() {
        song(home, "1.flac", named("One", "El Manu", "Bahay"), picture)
        assertTrue(RepairRunner.exportCover(home))
        assertFalse(RepairRunner.exportCover(home))
        song(stick, "1.flac", named("One", "El Manu", "Bahay"), picture)
        song(stick, "2.flac", named("Two", "El Manu", "Iba"), picture)
        assertFalse(RepairRunner.exportCover(stick))
        assertFalse(Files.exists(stick.resolve("cover.jpg")))
    }

    @Test
    fun `stopping half way leaves every file whole`() {
        val files = (1..6).map { song(home, "$it.flac", named("Song $it", "El Manu", "Bahay")) }
        val sound = files.map { AudioIdentity.of(it) }
        rows = (1..6).joinToString(",", "[", "]") { row("Song $it", "El Manu", "Bahay", track = it) }
        val shared = catalogue()
        val work = plan(files, catalogue = shared)
        runBlocking {
            val seen = java.util.concurrent.atomic.AtomicInteger()
            lateinit var job: kotlinx.coroutines.Job
            job = launch { RepairRunner(RepairOptions(), shared).run(work) { if (seen.incrementAndGet() == 2) job.cancel() } }
            job.cancelAndJoin()
        }
        assertEquals(sound, files.map { AudioIdentity.of(it) })
        assertEquals(6, Files.list(home).use { it.count() })
    }

    @Test
    fun `when the drive goes, the rest is not tried`() {
        val files = (1..3).map { song(home, "$it.flac", named("Song $it", "El Manu")) }
        rows = (1..3).joinToString(",", "[", "]") { row("Song $it", "El Manu", "Bahay", track = it) }
        val results = runBlocking {
            val shared = catalogue()
            RepairRunner(RepairOptions(), shared, SafeTagWriter { _, _ -> throw java.io.IOException("The device is not ready") }).run(plan(files, catalogue = shared))
        }
        assertTrue(results.all { it.outcome == Outcome.FAILED })
        assertTrue(files.all { read(it).cover == null })
    }

    @Test
    fun `the catalogue saying slow down is listened to`() {
        val slow = MusicCatalogue(RepairNetwork.DATA_SAVER, Fetch { asked += it; 429 to ByteArray(0) }, memory = null, pause = 0)
        val files = (1..3).map { song(home, "$it.flac", named("Song $it", "El Manu")) }
        assertTrue(plan(files, catalogue = slow).all { it.needsLookup })
        assertEquals(1, asked.size)
        assertNotNull(slow.trouble)
    }
}
