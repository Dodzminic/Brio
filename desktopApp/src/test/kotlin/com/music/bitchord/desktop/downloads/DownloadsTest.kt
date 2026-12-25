package com.music.bitchord.desktop.downloads

import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopDownloadManager
import com.music.bitchord.desktop.DesktopDownloadManager.savedAt
import com.music.bitchord.desktop.DesktopLocalMusic
import com.music.bitchord.desktop.DesktopPersistence
import com.music.bitchord.desktop.DesktopStream
import com.music.bitchord.desktop.DesktopStreamFormat
import com.music.bitchord.desktop.TestAudio
import com.music.bitchord.desktop.metadata.AudioIdentity
import com.music.bitchord.desktop.metadata.SafeTagWriter
import com.music.bitchord.desktop.metadata.TagChange
import com.music.bitchord.desktop.metadata.TagField
import com.music.bitchord.desktop.metadata.WriteResult
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.AclEntry
import java.nio.file.attribute.AclEntryPermission
import java.nio.file.attribute.AclEntryType
import java.nio.file.attribute.AclFileAttributeView
import java.util.UUID
import java.util.prefs.Preferences
import kotlin.io.path.name
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking

/** Everything here happens in a folder and a settings node of its own, with songs made on the spot. Nothing goes online. */
class DownloadsTest {
    private val home = Files.createTempDirectory("brio-downloads")
    private val root = home.resolve("Music").resolve("Brio")
    private val node = Preferences.userRoot().node("brio-test-${UUID.randomUUID()}")
    private val store = DesktopPersistence(node)
    private val fetched = mutableListOf<String>()
    private val asked = mutableListOf<String>()
    private val binned = mutableListOf<Path>()
    private var codec = "flac"
    private var offers = DesktopStreamFormat(codec = "flac")
    private val library = open()
    private val desk = DownloadDesk(library, store, ::fetch, { song, _ -> asked += song.videoId; DesktopStream("test:", format = offers) }) { binned.add(it); Files.deleteIfExists(it) }

    init { assertTrue(DesktopDownloadManager.setFolder(root, store)) }

    @AfterTest
    fun clean() { node.removeNode(); home.toFile().deleteRecursively() }

    private fun open() = DownloadLibrary(home.resolve("files.jsonl"), home.resolve("lists.jsonl"))

    private suspend fun fetch(song: Song, quality: String, folder: Path, base: String, found: DesktopStream?, step: (DownloadStep) -> Unit, progress: (Long, Long?) -> Unit): Result<Song> {
        fetched += song.videoId
        SafeCopy.makeFolder(folder)
        val ending = if (codec == "flac") "flac" else "ogg"
        val part = Files.createTempFile(home, "part", ".$ending")
        // Each song sounds and measures a little differently, so that one is never mistaken for another.
        TestAudio.write(part, ending, codec, "title" to song.title, seconds = 2 + song.videoId.hashCode().mod(3))
        val file = SafeCopy.settle(part, folder, DownloadLayout.fitted(folder, base, ending) + ".$ending")
        return Result.success(song.savedAt(file)).also { store.saveDownloads(listOf(it.getOrThrow()) + store.downloads().filterNot { old -> old.videoId == song.videoId }) }
    }

    private fun song(id: String, title: String = "Song $id", artist: String = "Artist", album: String? = "Album", length: String? = null, explicit: Boolean? = null) =
        Song(id, title, artist, null, durationText = length, albumName = album, isExplicit = explicit)

    private fun get(id: String, title: String, songs: List<Song>, album: Boolean = false, artist: String = "Artist"): List<Served> = runBlocking {
        val plan = desk.plan(id, title, artist, album, songs)
        desk.begin(plan)
        plan.songs.map { (song, place) -> desk.serve(song, place, {}, { _, _ -> }).getOrThrow() }.also { desk.writeList(id) }
    }

    private fun single(song: Song) = runBlocking { desk.serve(song, null, {}, { _, _ -> }) }
    private fun names(folder: Path) = Files.list(folder).use { all -> all.map { it.name }.toList().sorted() }
    private fun list(folder: Path) = Files.readAllLines(folder.resolve("${folder.name}.m3u8"))
    private val night get() = root.resolve("Playlists").resolve("Late Night Drive")

    // ── Where things go ─────────────────────────────────────────────────────

    @Test
    fun `a new installation gets Brio in Windows' own Music folder, whatever drive that is on`() {
        assertTrue(DesktopDownloadManager.setFolder(null, store))
        assertEquals(DesktopLocalMusic.musicFolder.resolve("Brio"), DesktopDownloadManager.folder(store))
        assertEquals(DesktopLocalMusic.musicFolder.resolve("Brio").resolve("Downloads"), DesktopDownloadManager.singles(store))
    }

    @Test
    fun `someone who already chose a folder keeps it, with songs straight inside`() {
        val other = Preferences.userRoot().node("brio-test-${UUID.randomUUID()}")
        try {
            val old = DesktopPersistence(other)
            val theirs = home.resolve("My songs")
            old.saveString(DesktopDownloadManager.KEY_FOLDER, theirs.toString())
            repeat(2) {
                assertEquals(theirs, DesktopDownloadManager.folder(old))
                assertEquals(theirs, DesktopDownloadManager.singles(old))
                DesktopDownloadManager.settleFolder(old)
            }
            // A folder chosen from now on is kept in order from the start.
            assertTrue(DesktopDownloadManager.setFolder(home.resolve("New"), old))
            assertEquals(home.resolve("New").resolve("Downloads"), DesktopDownloadManager.singles(old))
        } finally { other.removeNode() }
    }

    @Test
    fun `a playlist, an album and a single song each have their place`() {
        get("p", "Late Night Drive", listOf(song("a"), song("b")))
        get("al", "Album: One", listOf(song("c", "First"), song("d", "Second")), album = true, artist = "AC/DC")
        single(song("e"))
        assertEquals(listOf("Artist - Song a.flac", "Artist - Song b.flac", "Late Night Drive.m3u8"), names(night))
        assertEquals(listOf("01 First.flac", "02 Second.flac"), names(root.resolve("Albums").resolve("AC-DC").resolve("Album - One")).filter { it.endsWith("flac") })
        assertEquals(listOf("Artist - Song e.flac"), names(root.resolve("Downloads")))
    }

    @Test
    fun `an album of two discs says which`() {
        get("al", "Two", listOf(song("a", "One").copy(trackNumber = 1001), song("b", "Two").copy(trackNumber = 2001)), album = true)
        assertEquals(listOf("1-01 One.flac", "2-01 Two.flac"), names(root.resolve("Albums").resolve("Artist").resolve("Two")).filter { it.endsWith("flac") })
    }

    @Test
    fun `names of every language stay, and what Windows cannot take is changed`() {
        for ((id, title, wanted) in listOf(
            Triple("1", "夜のドライブ 🌙", "夜のドライブ 🌙"), Triple("2", "CON", "CON_"), Triple("3", "Rock / Pop: 100%?", "Rock - Pop - 100%"),
            Triple("4", "...", "Playlist"), Triple("5", "Trailing. ", "Trailing"), Triple("6", "Señorita ñandú", "Señorita ñandú"),
        )) {
            get(id, title, listOf(song("s")))
            assertTrue(Files.isRegularFile(root.resolve("Playlists").resolve(wanted).resolve("Artist - Song s.flac")), title)
        }
        val long = song("long", "x".repeat(400))
        val path = get("7", "y".repeat(400), listOf(long)).single().path
        assertTrue(path.toString().length < 250 && Files.exists(path))
        assertFailsWith<IOException> { DownloadLayout.fitted(home.resolve("z".repeat(200)).resolve("z".repeat(60)), "a song", "flac") }
    }

    @Test
    fun `two playlists of one name have two folders, and a renamed one keeps its own`() {
        get("p1", "Mix", listOf(song("a")))
        get("p2", "mix", listOf(song("b")))
        assertEquals(listOf("Mix", "mix (2)"), names(root.resolve("Playlists")))
        get("p1", "Mix, renamed", listOf(song("a"), song("c")))
        assertEquals(listOf("Mix", "mix (2)"), names(root.resolve("Playlists")))
        assertEquals("Mix, renamed", library.collection("p1")!!.title)
        assertEquals(listOf("a", "b", "c"), fetched)
        // A folder of the listener's own by that name is not moved into.
        Files.createDirectories(root.resolve("Playlists").resolve("Mine")).resolve("notes.txt").let { Files.writeString(it, "mine") }
        get("p3", "Mine", listOf(song("a")))
        assertEquals(listOf("notes.txt"), names(root.resolve("Playlists").resolve("Mine")))
    }

    // ── Using what is there ─────────────────────────────────────────────────

    @Test
    fun `a song that is here already is copied, not fetched or asked for again`() {
        single(song("a"))
        val again = get("p", "Late Night Drive", listOf(song("a"), song("b")))
        assertEquals(listOf(Got.REUSED, Got.FETCHED), again.map { it.got })
        assertEquals(listOf("a", "b") to emptyList<String>(), fetched.toList() to asked.toList())
        val original = root.resolve("Downloads").resolve("Artist - Song a.flac")
        assertEquals(-1L, Files.mismatch(original, again[0].path))
        assertFalse(Files.isSameFile(original, again[0].path))
        // Local Music lists it once.
        assertTrue(library.isSpare(again[0].path) && !library.isSpare(original))
        // And with the first one gone, the copy is the song.
        Files.delete(original)
        assertFalse(library.isSpare(again[0].path))
    }

    @Test
    fun `asking for a playlist again fetches only what is new and removes nothing`() {
        get("p", "Late Night Drive", listOf(song("a"), song("b")))
        val again = get("p", "Late Night Drive", listOf(song("c"), song("b")))
        assertEquals(listOf(Got.FETCHED, Got.THERE), again.map { it.got })
        assertEquals(listOf("a", "b", "c"), fetched)
        assertEquals(listOf("Artist - Song c.flac", "Artist - Song b.flac"), list(night).filterNot { it.startsWith("#") })
        // The one that left the list is still there until the listener says otherwise.
        val left = desk.leftOver(library.collection("p")!!)
        assertEquals(listOf("Artist - Song a.flac"), left.map { it.name })
        assertTrue(Files.exists(left.single()) && binned.isEmpty())
        assertEquals(left, runBlocking { desk.remove(left) })
        assertEquals(left, binned)
        assertEquals(listOf("b", "c"), desk.recordsWithout(left, store.downloads()).map { it.videoId }.sorted())
    }

    @Test
    fun `another recording never stands in for the one asked for`() {
        val have = SavedFile("x", "id", "Song", "Artist", "Album", "3:20", explicit = false)
        val same = song("other", "Song", length = "3:21", explicit = false)
        assertTrue(sameRecording(same, have))
        for ((why, one) in mapOf(
            "live" to same.copy(title = "Song (Live)"), "remaster" to same.copy(title = "Song (2011 Remaster)"), "remix" to same.copy(title = "Song (Club Remix)"),
            "another artist" to same.copy(artist = "Somebody Else"), "longer" to same.copy(durationText = "3:40"), "length unknown" to same.copy(durationText = null),
            "another album" to same.copy(albumName = "Greatest Hits"), "album unknown" to same.copy(albumName = null), "explicit" to same.copy(isExplicit = true),
            "explicit unknown" to same.copy(isExplicit = null), "a video" to same.copy(isVideo = true),
        )) assertFalse(sameRecording(one, have), why)
        // The very same id is the same recording, unless it was kept on YouTube's own upload then and is not now.
        assertTrue(sameRecording(song("id", "Song"), have))
        assertFalse(sameRecording(song("id", "Song"), have.copy(pinned = true)))
    }

    @Test
    fun `a worse file is not used when better is asked for and to be had`() {
        store.saveString("download_quality", "HIGH")
        codec = "libopus"
        single(song("a"))
        store.saveString("download_quality", "LOSSLESS")
        // Nothing better to be had: the one here will do, and that is only asked once.
        offers = DesktopStreamFormat(codec = "opus", kbps = 100)
        assertEquals(Got.REUSED, get("p", "One", listOf(song("a"))).single().got)
        assertEquals(Got.REUSED, get("q", "Two", listOf(song("a"))).single().got)
        assertEquals(listOf("a"), asked)
        single(song("b").also { store.saveString("download_quality", "STANDARD") })
        store.saveString("download_quality", "LOSSLESS")
        offers = DesktopStreamFormat(codec = "flac")
        codec = "flac"
        assertEquals(Got.FETCHED, get("r", "Three", listOf(song("b"))).single().got)
        // The first one was not replaced.
        assertTrue(Files.exists(root.resolve("Downloads").resolve("Artist - Song b.ogg")))
        // And a lossless file is good enough for less.
        store.saveString("download_quality", "STANDARD")
        assertEquals(Got.REUSED, get("s", "Four", listOf(song("b"))).single().got)
    }

    @Test
    fun `a file cut short or spoiled is fetched again and left alone`() {
        val file = single(song("a", length = "0:03")).getOrThrow().path
        val whole = Files.readAllBytes(file)
        Files.write(file, whole.copyOf(whole.size / 3))
        assertEquals(Got.FETCHED, get("p", "One", listOf(song("a", length = "0:03"))).single().got)
        assertEquals(whole.size / 3, Files.size(file).toInt())
        Files.write(file, "not music".toByteArray())
        assertNull(library.proved(library.at(file)!!))
    }

    @Test
    fun `reuse can be switched off, and what is in the folder already still counts`() {
        single(song("a"))
        desk.settings.reuse = false
        assertEquals(Got.FETCHED, get("p", "One", listOf(song("a"))).single().got)
        assertEquals(Got.THERE, get("p", "One", listOf(song("a"))).single().got)
    }

    @Test
    fun `downloads from before this was kept are used too`() {
        val old = TestAudio.write(home.resolve("Artist - Old.flac"), "flac", "flac")
        store.saveDownloads(listOf(song("old", "Old").savedAt(old)))
        assertEquals(Got.REUSED, get("p", "One", listOf(song("old", "Old"))).single().got)
        assertEquals(emptyList(), fetched)
    }

    @Test
    fun `the listener's own files go along, and are only read`() {
        val own = TestAudio.write(home.resolve("Own.flac"), "flac", "flac")
        val before = Files.readAllBytes(own)
        val mine = Song("local:$own", "Own", "Me", null, localPath = own.toString())
        for (mode in StorageMode.entries) {
            desk.settings.mode = mode
            val got = get(mode.name, "Mix $mode", listOf(mine)).single()
            assertNull(got.record)
            assertEquals(mode == StorageMode.SINGLE, Files.isSameFile(own, got.path), "$mode")
        }
        // By itself it is where it belongs already.
        assertEquals(own to Got.THERE, single(mine).getOrThrow().let { it.path to it.got })
        assertTrue(before.contentEquals(Files.readAllBytes(own)) && fetched.isEmpty())
    }

    // ── The three ways of keeping them ──────────────────────────────────────

    @Test
    fun `storage saver keeps one file under two names, and changing one leaves the other`() {
        desk.settings.mode = StorageMode.SAVER
        val first = get("p", "One", listOf(song("a"))).single().path
        val second = get("q", "Two", listOf(song("a"))).single().path
        if (!SafeCopy.canLink(home)) return
        assertTrue(Files.isSameFile(first, second))
        val before = Files.readAllBytes(first)
        assertIs<WriteResult.Done>(SafeTagWriter().write(second, TagChange(mapOf(TagField.TITLE to "Changed"))))
        assertFalse(Files.isSameFile(first, second))
        assertTrue(before.contentEquals(Files.readAllBytes(first)))
        assertEquals(AudioIdentity.of(first), AudioIdentity.of(second))
        // Changed as it is, it is still that song, and whole.
        assertEquals(Got.THERE, get("q", "Two", listOf(song("a"))).single().got)
    }

    @Test
    fun `a single library has one file, and lists that point to it`() {
        desk.settings.mode = StorageMode.SINGLE
        get("p", "One", listOf(song("a"), song("b")))
        get("q", "Two", listOf(song("b"), song("a")))
        assertEquals(listOf("a", "b"), fetched)
        assertEquals(listOf("Artist - Song a.flac", "Artist - Song b.flac"), names(root.resolve("Downloads")))
        val two = root.resolve("Playlists").resolve("Two")
        assertEquals(listOf("Two.m3u8"), names(two))
        val rows = list(two).filterNot { it.startsWith("#") }
        assertEquals(listOf("../../Downloads/Artist - Song b.flac", "../../Downloads/Artist - Song a.flac"), rows)
        assertTrue(rows.all { Files.exists(two.resolve(it).normalize()) })
    }

    @Test
    fun `what it would take is known beforehand`() = runBlocking {
        single(song("a"))
        val size = Files.size(root.resolve("Downloads").resolve("Artist - Song a.flac"))
        val songs = listOf(song("a"), song("b", length = "4:00"), song("a"))
        fun plan() = runBlocking { desk.plan("p", "One", "", false, songs) }
        assertEquals(listOf(1L, size, 1L, 30_000_000L), plan().let { listOf(it.reused.toLong(), it.reusedBytes, it.fetched.toLong(), it.fetchedBytes) })
        desk.settings.mode = StorageMode.SAVER
        if (SafeCopy.canLink(home)) assertEquals(0L, plan().reusedBytes)
        desk.settings.mode = StorageMode.SINGLE
        assertEquals(0L, plan().reusedBytes)
        assertFalse(plan().large)
        assertTrue(desk.plan("big", "Big", "", false, List(200) { song("n$it") }).large)
        // Working it out makes no folder and fetches nothing.
        assertFalse(Files.exists(root.resolve("Playlists")))
        assertEquals(listOf("a"), fetched)
    }

    // ── Lists for other players ─────────────────────────────────────────────

    @Test
    fun `a list keeps its order and its repeats, and works wherever its folder is taken`() {
        desk.settings.numbers = true
        get("p", "Late Night Drive", listOf(song("a", "Ñandú\nx", length = "3:20"), song("b"), song("a", "Ñandú\nx", length = "3:20")))
        assertEquals(listOf("a", "b"), fetched)
        val lines = list(night)
        assertEquals(listOf("#EXTM3U", "#PLAYLIST:Late Night Drive"), lines.filter { it == "#EXTM3U" || it.startsWith("#PLAYLIST") })
        assertEquals("#EXTINF:200,Artist - Ñandú x", lines.first { it.startsWith("#EXTINF") })
        val rows = lines.filterNot { it.startsWith("#") }
        assertEquals(listOf("01 Artist - Ñandú_x.flac", "02 Artist - Song b.flac", "01 Artist - Ñandú_x.flac"), rows)
        val stick = home.resolve("stick").resolve("Anything")
        night.toFile().copyRecursively(stick.toFile())
        assertTrue(rows.all { Files.isRegularFile(stick.resolve(it)) })
    }

    @Test
    fun `somebody else's list is not written over`() {
        val folder = Files.createDirectories(home.resolve("L"))
        Files.writeString(folder.resolve("L.m3u8"), "#EXTM3U\nmine.mp3\n")
        val made = PlaylistFile.write(folder, "L", listOf(song("a") to folder.resolve("#1.flac")))
        assertEquals("L (2).m3u8", made.name)
        assertEquals("./#1.flac", Files.readAllLines(made).last())
        assertEquals("#EXTM3U\nmine.mp3\n", Files.readString(folder.resolve("L.m3u8")))
    }

    // ── When things go wrong ────────────────────────────────────────────────

    @Test
    fun `a copy stopped halfway leaves nothing behind and works the next time`() = runBlocking {
        val from = TestAudio.write(home.resolve("a.flac"), "flac", "flac", seconds = 20)
        val to = home.resolve("to")
        assertFailsWith<CancellationException> { SafeCopy.put(from, to, "a.flac") { _, _ -> throw CancellationException() } }
        assertEquals(emptyList(), names(to))
        assertEquals(-1L, Files.mismatch(from, SafeCopy.put(from, to, "a.flac").path))
        // Another file of that name stays what it was.
        Files.writeString(to.resolve("a.flac"), "someone else's")
        assertEquals("a (2).flac", SafeCopy.put(from, to, "a.flac").path.name)
        assertEquals("someone else's", Files.readString(to.resolve("a.flac")))
        // Half a copy from a power cut goes once it is old, and nothing else does.
        val left = Files.writeString(to.resolve(".b.flac.brio-copy"), "half")
        SafeCopy.tidy(to)
        assertTrue(Files.exists(left))
        Files.setLastModifiedTime(left, java.nio.file.attribute.FileTime.fromMillis(0))
        SafeCopy.tidy(to)
        assertEquals(listOf("a (2).flac", "a.flac"), names(to))
    }

    @Test
    fun `no room, no drive and no permission are said in words, and nothing is half made`() = runBlocking {
        assertTrue("not enough free space" in assertFailsWith<IOException> { SafeCopy.needRoom(home, Long.MAX_VALUE / 2) }.message!!)
        val gone = ('Z' downTo 'E').map { Path.of("$it:\\") }.first { !Files.exists(it) }
        val from = TestAudio.write(home.resolve("a.flac"), "flac", "flac")
        assertEquals("The drive is not connected", assertFailsWith<IOException> { SafeCopy.put(from, gone.resolve("Music"), "a.flac") }.message)
        val locked = Files.createDirectories(home.resolve("locked"))
        val view = Files.getFileAttributeView(locked, AclFileAttributeView::class.java)
        val open = view.acl
        view.acl = listOf(AclEntry.newBuilder().setType(AclEntryType.DENY).setPrincipal(view.owner).setPermissions(AclEntryPermission.ADD_FILE, AclEntryPermission.ADD_SUBDIRECTORY).build()) + open
        try {
            assertTrue("may not write" in assertFailsWith<IOException> { SafeCopy.put(from, locked, "a.flac") }.message!!)
        } finally { view.acl = open }
        assertEquals(emptyList(), names(locked))
    }

    @Test
    fun `what was saved is still known after a restart, also with a damaged line`() {
        get("p", "One", listOf(song("a"), song("b")))
        Files.writeString(home.resolve("files.jsonl"), "{half a li", java.nio.file.StandardOpenOption.APPEND)
        val again = open()
        assertEquals(listOf("a", "b"), again.collection("p")!!.tracks.map { it.videoId })
        assertEquals("a", assertNotNull(again.filesFor(song("a")).single()).id)
        again.forget("p")
        assertNull(open().collection("p"))
    }

    // ── From the old folder to the new ──────────────────────────────────────

    @Test
    fun `moving over copies everything, keeps the old, and can be stopped and gone on with`() = runBlocking {
        val old = Files.createDirectories(home.resolve("ReChord").resolve("Sub")).parent
        val songs = listOf("a", "b", "c").map { id -> song(id).savedAt(TestAudio.write(old.resolve(if (id == "c") "Sub/Song c.flac" else "Song $id.flac"), "flac", "flac", "title" to id)) }
        Files.writeString(old.resolve("Song b.lrc"), "[00:01.00]words")
        Files.writeString(old.resolve("notes.txt"), "not music")
        store.saveDownloads(songs)
        val before = Files.walk(old).use { all -> all.filter(Files::isRegularFile).toList().associateWith { Files.readAllBytes(it).toList() } }
        val to = Files.createDirectories(root.resolve("Downloads"))
        // Something else is called Song b there.
        Files.writeString(to.resolve("Song b.flac"), "another song")
        val move = Migration(library) { binned.add(it); Files.deleteIfExists(it) }
        val plan = move.plan(old, to)
        assertEquals(listOf(3, 4, 2), listOf(plan.songs, plan.toCopy.size, plan.renamed))
        assertTrue(plan.fits && plan.bytes == plan.bytesToCopy)

        val brought = mutableMapOf<Path, Path>()
        assertFailsWith<CancellationException> { move.run(plan, songs, { files, _ -> if (files == 2) throw CancellationException() }) { brought += it } }
        assertEquals(1, brought.size.coerceAtMost(1))
        val rest = move.plan(old, to)
        assertEquals(4 - 2, rest.toCopy.size)
        val result = move.run(rest, songs, { _, _ -> }) { brought += it }
        assertEquals(emptyList(), result.failed)
        assertEquals(songs.map { Path.of(it.localPath!!) }.toSet(), brought.keys)
        assertEquals("another song", Files.readString(to.resolve("Song b.flac")))
        // The words keep the name of their song.
        assertTrue(Files.exists(to.resolve("Song b (2).flac")) && Files.exists(to.resolve("Song b (2).lrc")))
        assertEquals(before, Files.walk(old).use { all -> all.filter(Files::isRegularFile).toList().associateWith { Files.readAllBytes(it).toList() } })
        assertTrue(brought.all { (from, there) -> library.isSpare(from) && !library.isSpare(there) && Files.mismatch(from, there) == -1L })

        // A song changed since then is not the same any more, so the old one stays.
        SafeTagWriter().write(to.resolve("Song a.flac"), TagChange(mapOf(TagField.TITLE to "Changed")))
        val removable = move.removable(move.plan(old, to).let { MigrationPlan(old, to, rest.files, null, 0) })
        assertEquals(3, move.removeOld(removable) {})
        assertEquals(listOf("Song a.flac", "Sub", "notes.txt"), names(old))
    }
}
