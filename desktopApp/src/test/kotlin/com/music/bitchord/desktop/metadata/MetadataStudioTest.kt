package com.music.bitchord.desktop.metadata

import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopLocalMusic
import com.music.bitchord.desktop.TestAudio
import com.music.bitchord.desktop.refined.StudioBody
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** The studio as a listener uses it: look, tick, edit, review, repair. Nothing goes online here. */
class MetadataStudioTest {
    private val folder = Files.createTempDirectory("brio-studio")
    private val home = Files.createTempDirectory("brio-studio-home")
    private val scope = CoroutineScope(Dispatchers.Default.limitedParallelism(1))
    private val told = java.util.concurrent.CopyOnWriteArrayList<RepairResult>()
    private var records = listOf<Song>()
    private val studio = MetadataStudio(scope, { records }, { emptyList() }, { emptyList() }, { done, edited -> told += done; records = recordsAfter(records, done, edited) }, { MusicCatalogue(it, Fetch { _ -> error("online") }, null, 0) }, diary = RepairHistory(home.resolve("history.jsonl")), backups = TagBackups(home.resolve("backups")), cache = TrackCache(home.resolve("files.jsonl")), relocated = { places -> records = Relocation(places).songs(records) })

    @AfterTest
    fun clean() { scope.cancel(); folder.toFile().deleteRecursively(); home.toFile().deleteRecursively() }

    private fun until(what: () -> Boolean) = runBlocking { withTimeout(20_000) { while (!what()) delay(20) } }
    private fun song(name: String, vararg tags: Pair<TagField, String>): Path =
        TestAudio.write(folder.resolve(name), "flac", "flac").also { if (tags.isNotEmpty()) SafeTagWriter().write(it, TagChange(mapOf(*tags))) }
    private fun open(count: Int) { studio.showFolders(listOf(folder)); until { studio.scanning == null && studio.files.size == count } }
    private fun fields(file: Path) = TrackFile.read(file).fields

    @Test
    fun `music that Brio finds while the files are being read is read as well`() {
        val late = listOf(DesktopLocalMusic.songsFrom(listOf(song("1.flac", TagField.TITLE to "One"))).single())
        var asked = 0
        val studio = MetadataStudio(scope, { emptyList() }, { if (asked++ < 2) emptyList() else late }, { emptyList() }, { _, _ -> }, diary = RepairHistory(home.resolve("h.jsonl")), backups = TagBackups(home.resolve("b")), cache = TrackCache(home.resolve("f.jsonl")))
        studio.checkLibrary()
        until { studio.checking == null && studio.all?.size == 1 }
    }

    @Test
    fun `an album is edited together, and only in the fields that were changed`() {
        val one = song("1.flac", TagField.TITLE to "One", TagField.TRACK to "1", TagField.GENRE to "Rock")
        val two = song("2.flac", TagField.TITLE to "Two", TagField.TRACK to "2", TagField.GENRE to "Pop")
        val three = song("3.flac", TagField.TITLE to "Three")
        val untouched = Files.readAllBytes(three)
        open(3)
        studio.tick(one); studio.tick(two)
        assertEquals(setOf(one, two), studio.ticked)
        assertEquals(2, studio.editing.size)
        assertTrue(MetadataStudio.SHARED.none { it == TagField.TITLE || it == TagField.TRACK || it == TagField.ISRC })
        studio.set(TagField.ALBUM, "Bahay")
        studio.save()
        until { !studio.saving && studio.savedNote != null }
        assertEquals(listOf("One", "1", "Rock", "Bahay"), listOf(TagField.TITLE, TagField.TRACK, TagField.GENRE, TagField.ALBUM).map { fields(one)[it] })
        assertEquals(listOf("Two", "2", "Pop", "Bahay"), listOf(TagField.TITLE, TagField.TRACK, TagField.GENRE, TagField.ALBUM).map { fields(two)[it] })
        assertContentEquals(untouched, Files.readAllBytes(three))
        assertEquals("Bahay", studio.files.first { it.path == one }.fields[TagField.ALBUM])
        studio.tick(one)
        assertEquals(setOf(two), studio.ticked)
    }

    @Test
    fun `nothing is written before it is asked for, and an edit can be taken back`() {
        val file = song("1.flac", TagField.TITLE to "One")
        val before = Files.readAllBytes(file)
        open(1)
        studio.set(TagField.TITLE, "Other")
        studio.setCover(CoverChange.Put(testPicture(200)))
        studio.revert()
        assertTrue(studio.draft.isEmpty)
        studio.set(TagField.TITLE, "Other")
        studio.set(TagField.TITLE, "One")
        assertTrue(studio.draft.isEmpty, "typing it back is no change")
        assertContentEquals(before, Files.readAllBytes(file))
    }

    @Test
    fun `a repair keeps the record's identity and brings the rest in step`() {
        val file = song("El Manu - Tahanan.flac")
        records = listOf(Song("v1", "Tahanan", "El Manu", null, albumName = "Bahay", localPath = file.toString()), Song("v2", "Else", "Else", null, localPath = "C:/gone.flac"))
        studio.showSongs(listOf(records.first()), "Tahanan", repair = true)
        until { studio.page == StudioPage.REPAIR && studio.planning == null && studio.proposals.isNotEmpty() }
        studio.repair()
        until { studio.page == StudioPage.RESULTS }
        assertEquals(Outcome.REPAIRED, studio.results.single().outcome)
        assertEquals("Tahanan", fields(file)[TagField.TITLE])
        assertEquals(listOf("v1", "v2"), records.map { it.videoId })
        assertEquals(Files.size(file), records.first().localFileSizeBytes)
        assertNull(records.last().localFileSizeBytes)
        studio.backToFiles()
        assertNotNull(studio.files.single().fields[TagField.ALBUM])
    }

    @Test
    fun `an edit is undone to the byte, and one made since is not thrown away`() {
        val one = song("1.flac", TagField.TITLE to "One")
        val two = song("2.flac", TagField.TITLE to "Two")
        records = listOf(Song("v1", "One", "A", null, localPath = one.toString()))
        val before = listOf(one, two).map(Files::readAllBytes)
        open(2)
        studio.tick(one); studio.tick(two)
        studio.set(TagField.ALBUM, "Wrong")
        studio.setCover(CoverChange.Put(testPicture(300)))
        studio.save()
        until { !studio.busy && studio.savedNote != null }
        SafeTagWriter().write(two, TagChange(mapOf(TagField.GENRE to "Mine")))
        studio.readHistory()
        until { studio.history?.size == 1 }
        val run = studio.history!!.single()
        assertEquals(setOf(run.at), studio.undoable)
        studio.undo(run)
        until { !studio.busy && studio.undoNote != null }
        assertContentEquals(before[0], Files.readAllBytes(one))
        assertEquals(listOf("Two", "Wrong", "Mine"), listOf(TagField.TITLE, TagField.ALBUM, TagField.GENRE).map { fields(two)[it] })
        assertTrue("later change" in studio.undoNote!!, studio.undoNote)
        assertEquals(setOf(run.at), studio.undoable, "what could not be undone still can be")
        assertEquals(RepairRun.UNDO, studio.history!!.first().kind)
        assertEquals(Files.size(one), records.single().localFileSizeBytes)
    }

    @Test
    fun `lyrics are edited in place, and the player reads what was written`() {
        val files = listOf(song("1.flac", TagField.TITLE to "One", TagField.LYRICS to "[00:01.00]Old"), TestAudio.write(folder.resolve("2.mp3"), "mp3", "libmp3lame"))
        open(2)
        assertEquals(LyricsKind.TIMED, studio.files.first { it.path == files[0] }.lyrics)
        assertTrue(studio.files.none { TagField.LYRICS in it.fields }, "the words are not carried in the list")
        for (file in files) {
            studio.focus(file)
            val was = runBlocking { studio.lyricsOf(studio.editing.single()) }
            studio.set(TagField.LYRICS, was + "x", was); studio.set(TagField.LYRICS, was, was)
            assertTrue(studio.draft.isEmpty)
            studio.set(TagField.LYRICS, "[00:01.00]Unang linya\n[00:02.00]\u65E5\u672C", was)
            studio.set(TagField.ALBUM, "Bahay")
            studio.reviewing = true
            com.music.bitchord.desktop.refined.refinedPicture("studio-review", 1240, 760) { androidx.compose.foundation.layout.Column { StudioBody(studio, null) } }
            studio.save()
            until { !studio.busy && studio.savedNote != null }
            assertEquals("[00:01.00]Unang linya\n[00:02.00]\u65E5\u672C", com.music.bitchord.desktop.DesktopEmbeddedLyrics.read(file))
            assertEquals(LyricsKind.TIMED, studio.files.first { it.path == file }.lyrics)
        }
    }

    @Test
    fun `one thing in a repair can be left as it is`() {
        val file = song("1.flac", TagField.TITLE to "One")
        val proposal = Proposal(TrackFile.read(file), mapOf(TagField.ARTIST to ("A" to Origin.DOWNLOAD), TagField.ALBUM to ("B" to Origin.DOWNLOAD)), CoverPlan(Origin.SAVED, null) { testPicture(300) })
        val picked = proposal.leave(TagField.ALBUM).leave(null)
        assertEquals(setOf(TagField.ARTIST), picked.changes(true).keys)
        assertEquals(false, picked.leave(TagField.ARTIST).hasWork)
        assertEquals(true, picked.leave(null).leave(TagField.ARTIST).hasWork)
        runBlocking { RepairRunner(RepairOptions(), MusicCatalogue(RepairNetwork.CACHE_ONLY, Fetch { error("online") }, null, 0)).run(listOf(picked)) }
        val now = TrackFile.read(file)
        assertEquals(mapOf(TagField.TITLE to "One", TagField.ARTIST to "A"), now.fields)
        assertNull(now.cover)
    }

    @Test
    fun `nothing is written when the old tags cannot be kept`() {
        val file = song("1.flac", TagField.TITLE to "One")
        val before = Files.readAllBytes(file)
        val result = SafeTagWriter(keep = { _, _ -> throw java.io.IOException("disk full") }).write(file, TagChange(mapOf(TagField.TITLE to "x")))
        assertTrue("backed up" in (result as WriteResult.Failed).reason)
        assertContentEquals(before, Files.readAllBytes(file))
    }

    @Test
    fun `what was changed when Brio was cut off can still be undone`() {
        val file = song("1.flac", TagField.TITLE to "One")
        val before = Files.readAllBytes(file)
        SafeTagWriter(keep = TagBackups(home.resolve("backups")).keeper(77)).write(file, TagChange(mapOf(TagField.TITLE to "x")))
        studio.readHistory()
        until { studio.history?.isNotEmpty() == true }
        val run = studio.history!!.single()
        assertEquals(77L to true, run.at to run.stopped)
        studio.undo(run)
        until { !studio.busy && studio.undoNote != null }
        assertContentEquals(before, Files.readAllBytes(file))
        until { studio.undoable.isEmpty() }
    }

    @Test
    fun `an album over two discs is numbered by its files' names`() {
        Files.createDirectories(folder.resolve("CD1")); Files.createDirectories(folder.resolve("CD2"))
        song("CD1/2 b.flac"); song("CD1/10 c.flac"); song("CD1/1 a.flac"); val last = song("CD2/1 d.flac")
        open(4)
        studio.tickAll(studio.files.map { it.path })
        studio.number()
        studio.save()
        until { !studio.busy && studio.savedNote != null }
        val said = studio.files.associate { it.name to listOf(TagField.DISC, TagField.TRACK, TagField.TRACK_TOTAL, TagField.DISC_TOTAL).map(it.fields::get).joinToString("/") }
        assertEquals(mapOf("1 a.flac" to "1/1/3/2", "2 b.flac" to "1/2/3/2", "10 c.flac" to "1/3/3/2", "1 d.flac" to "2/1/1/2"), said)
        assertEquals("2", fields(last)[TagField.DISC])
    }

    @Test
    fun `files are moved by their tags, named everywhere again, and put back`() {
        val one = song("x1.flac", TagField.TITLE to "Who?: A \"Test\"", TagField.ARTIST to "AC/DC", TagField.ALBUM to "\u65E5\u672C.", TagField.TRACK to "3")
        val two = song("x2.flac", TagField.TITLE to "Who?: A \"Test\"", TagField.ARTIST to "AC/DC", TagField.ALBUM to "\u65E5\u672C.", TagField.TRACK to "3")
        Files.writeString(folder.resolve("x1.lrc"), "[00:01.00]a")
        records = listOf(Song("local:$one", "t", "a", null, localPath = one.toString()))
        open(2)
        val plan = Organiser.plan(studio.files, FilePattern.ALBUMS.text) { folder }
        val album = folder.resolve("AC-DC").resolve("\u65E5\u672C")
        assertEquals(setOf(album.resolve("03 Who - A 'Test'.flac"), album.resolve("03 Who - A 'Test' (2).flac")), plan.map { it.to }.toSet())
        assertTrue(Files.exists(one), "a plan touches nothing")
        studio.organise(plan, "test")
        until { !studio.busy && studio.undoNote != null }
        val new = studio.files.first { Files.exists(it.path.resolveSibling(it.path.fileName.toString().replace(".flac", ".lrc"))) }.path
        assertEquals(new.toString() to "local:$new", records.single().localPath to records.single().videoId)
        assertTrue(Files.notExists(one) && Files.notExists(two))
        assertNotNull(Organiser.plan(listOf(TrackFile.read(song("bare.flac"))), FilePattern.ALBUMS.text) { folder }.single().trouble)
        Files.delete(folder.resolve("bare.flac"))
        // In place now: planned again, nothing moves.
        assertTrue(Organiser.plan(studio.files, FilePattern.ALBUMS.text) { folder }.all { it.from == it.to })
        studio.readHistory()
        until { studio.history?.isNotEmpty() == true }
        studio.undo(studio.history!!.first { it.kind == RepairRun.MOVE })
        until { !studio.busy && studio.history!!.first().kind == RepairRun.UNDO }
        assertEquals(listOf("x1.flac", "x1.lrc", "x2.flac"), Files.list(folder).use { all -> all.map { it.fileName.toString() }.sorted().toList() })
        assertEquals("local:$one", records.single().videoId)
    }

    @Test
    fun `a move never lands on a file that turned up since`() {
        val one = song("x1.flac", TagField.TITLE to "T")
        open(1)
        val plan = Organiser.plan(studio.files, "{title}") { folder }
        val there = Files.writeString(folder.resolve("T.flac"), "mine")
        studio.organise(plan, "test")
        until { !studio.busy && studio.undoNote != null }
        assertEquals("mine", Files.readString(there))
        assertTrue(Files.exists(one))
        assertTrue("already a file" in studio.undoNote!!, studio.undoNote)
    }

    @Test
    fun `names Windows cannot hold are made ones it can`() {
        assertEquals(listOf("a-b", "a - b", "it's 'x'", "\u00D1ame \u65E5\u672C"), listOf("a/b", "a: b", "it's \"x\"", "\u00D1ame\t\u65E5\u672C?").map(Organiser::safe))
        val file = song("CON.flac", TagField.ARTIST to "...")
        val to = Organiser.target(TrackFile.read(file), FilePattern.ARTISTS.text, folder)
        assertEquals("CON_.flac", to.fileName.toString())
        assertNull(FilePattern.entries.firstNotNullOfOrNull { Organiser.troubleWith(it.text) })
        assertEquals(listOf(true, true, true), listOf("{artist}", "{titel}", "[{title}").map { Organiser.troubleWith(it) != null })
    }

    @Test
    fun `what files hold is known again after a restart without opening them`() {
        val file = song("1.flac", TagField.TITLE to "One")
        open(1)
        val again = java.util.concurrent.ConcurrentHashMap<Path, TrackFile>()
        TrackCache(home.resolve("files.jsonl")).load(again)
        val known = again.getValue(file)
        assertEquals(listOf<Any?>("One", Files.size(file), "flac", 44_100), listOf(known.title, known.size, known.sound.codec, known.sound.sampleRate))
        assertEquals(studio.files.single().issues, known.issues)
    }

    @Test
    fun `a whole drive is known for one, a folder is not`() {
        assertNotNull(StudioSource("", listOf(folder.root)).wholeDrive)
        assertNull(StudioSource("", listOf(folder)).wholeDrive)
    }
}
