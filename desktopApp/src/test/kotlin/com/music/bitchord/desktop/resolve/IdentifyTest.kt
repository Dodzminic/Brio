package com.music.bitchord.desktop.resolve

import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.SoundPicture
import com.music.bitchord.desktop.TestAudio
import com.music.bitchord.desktop.metadata.Fetch
import com.music.bitchord.desktop.metadata.MetadataStudio
import com.music.bitchord.desktop.metadata.MusicCatalogue
import com.music.bitchord.desktop.metadata.RepairHistory
import com.music.bitchord.desktop.metadata.SafeTagWriter
import com.music.bitchord.desktop.metadata.TagBackups
import com.music.bitchord.desktop.metadata.TagChange
import com.music.bitchord.desktop.metadata.TagField
import com.music.bitchord.desktop.metadata.TrackCache
import com.music.bitchord.desktop.metadata.TrackFile
import com.music.bitchord.desktop.refined.IdentifyArgs
import com.music.bitchord.desktop.refined.IdentifyPage
import com.music.bitchord.desktop.refined.StudioBody
import com.music.bitchord.desktop.refined.refinedPicture
import com.music.bitchord.desktop.resolve.IdentifyDesk.Companion.sure
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.unit.dp
import java.io.IOException
import java.net.URLDecoder
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** Identifying recordings, with a catalogue made up here: nothing goes online. */
class IdentifyTest {
    private val scope = CoroutineScope(Dispatchers.Default.limitedParallelism(1))
    private val folder = Files.createTempDirectory("brio-identify")
    private val asked = CopyOnWriteArrayList<String>()

    @AfterTest
    fun clean() { scope.cancel(); folder.toFile().deleteRecursively() }

    private fun until(what: () -> Boolean) = runBlocking { withTimeout(20_000) { while (!what()) delay(10) } }

    private fun row(id: String, title: String, artist: String, seconds: Int?, album: String, note: String = "", types: String = "\"primary-type\":\"Album\"", isrc: String? = null, date: String = "1999-03-01") = """
        {"id":"$id","score":100,"title":"$title",${seconds?.let { "\"length\":${it * 1000 + 200}," }.orEmpty()}"video":null${if (note.isEmpty()) "" else ",\"disambiguation\":\"$note\""}${isrc?.let { ",\"isrcs\":[\"$it\"]" }.orEmpty()},
         "artist-credit":[{"name":"$artist","joinphrase":"","artist":{"id":"x","name":"$artist"}}],
         "releases":[{"id":"r-$id","title":"$album","status":"Official","date":"$date","track-count":12,"release-group":{"id":"g",$types},
           "media":[{"position":1,"format":"CD","track":[{"id":"t","number":"4","title":"$title","length":1}],"track-count":12,"track-offset":3}]}]}"""
    private fun answer(vararg rows: String) = """{"created":"2026-01-01","count":${rows.size},"offset":0,"recordings":[${rows.joinToString(",")}]}"""

    private fun brainz(memory: Path? = null, reply: (String) -> Answer) = MusicBrainz({ url -> asked += URLDecoder.decode(url.substringAfter("query="), Charsets.UTF_8); reply(asked.last()) }, memory, 0)
    private fun finder(memory: Path? = null, reply: (String) -> Answer) = Finder(brainz(memory, reply)) { _, _ -> emptyList() }
    private fun desk(finder: Finder, book: MatchBook = MatchBook(folder.resolve("book.jsonl"))) = IdentifyDesk(scope, finder, book = book, patience = 1).also { it.load(); until { it.entries != null } }
    private fun song(title: String, artist: String = "Eraserheads", seconds: Int? = 240, album: String? = "Cutterpillow", isrc: String? = null) = Recording(title, artist, album, seconds, isrc)
    private fun listed(vararg rows: String) = MusicBrainz.parse(answer(*rows))

    @Test
    fun `what the catalogue answers is taken in whole`() {
        val one = listed(row("a", "Ang Huling El Bimbo", "Eraserheads", 451, "Cutterpillow", isrc = "PHA019500012")).single()
        assertEquals(listOf("a", "MusicBrainz", "Ang Huling El Bimbo", "Eraserheads", 451, listOf("PHA019500012")), listOf(one.id, one.provider, one.title, one.artist, one.seconds, one.isrcs))
        assertEquals(mapOf(TagField.TITLE to "Ang Huling El Bimbo", TagField.ARTIST to "Eraserheads", TagField.ALBUM to "Cutterpillow", TagField.DATE to "1999-03-01", TagField.TRACK to "4", TagField.TRACK_TOTAL to "12", TagField.DISC to "1", TagField.ISRC to "PHA019500012"), one.tags(null))
        assertFailsWith<Exception> { MusicBrainz.parse("""{"error":"no"}""") }
    }

    @Test
    fun `versions are told by what is said of them, and not assumed`() {
        fun kind(title: String, note: String = "", album: String? = null, vararg types: String) = kindOf(title, note, album, types.toList(), "MusicBrainz").kind
        assertEquals(RecordingKind.LIVE, kind("Song (Live at Wembley)"))
        assertEquals(RecordingKind.LIVE, kind("Song", "live, 1995-07-01: London"))
        assertEquals(RecordingKind.LIVE, kind("Song", "", "A Night", "Album", "Live"))
        assertEquals(RecordingKind.ACOUSTIC, kind("Song - Acoustic"))
        assertEquals(RecordingKind.REMASTER, kind("Song - 2011 Remaster"))
        assertEquals(RecordingKind.INSTRUMENTAL, kind("Song", "instrumental"))
        assertEquals(RecordingKind.RADIO_EDIT, kind("Song (Radio Edit)"))
        assertEquals(RecordingKind.EXTENDED, kind("Song (Extended Mix)"))
        assertEquals(RecordingKind.ALTERNATE, kind("Song (Demo)"))
        assertEquals(RecordingKind.REMIX, kind("Song (Someone Remix)"))
        assertEquals(RecordingKind.STUDIO, kind("Song", "", "An Album", "Album"))
        // Words in the name itself, and silence, say nothing.
        assertEquals(RecordingKind.UNSTATED, kind("Live and Let Die"))
        assertEquals(RecordingKind.UNSTATED, kind("Song"))
    }

    @Test
    fun `a match is only as sure as what agrees`() {
        val wanted = song("Overdrive")
        val studio = row("a", "Overdrive", "Eraserheads", 241, "Cutterpillow")
        val live = row("b", "Overdrive", "Eraserheads", 240, "Aloha Milkyway", note = "live, 1997")
        fun of(asked: Recording, vararg rows: String) = classify(asked, listed(*rows))
        of(wanted, live, studio).let { assertEquals(Certainty.STRONG, it.certainty); assertEquals("a", it.best!!.listing.id); assertEquals(Fit.OTHER, it.ranked.last().verdict.fit) }
        // Only the live one is there: the same name and length do not make it the one asked for.
        of(wanted, live).let { assertEquals(Certainty.NONE, it.certainty); assertNull(it.best) }
        assertEquals("b", of(song("Overdrive (Live)", album = null), studio, live).best!!.listing.id)
        assertEquals(Certainty.POSSIBLE, of(song("Overdrive (Live)", album = null), studio, live).certainty, "another evening cannot be ruled out")
        assertEquals(Certainty.STRONG, of(song("Overdrive (Live)", album = "Aloha Milkyway"), studio, live).certainty)
        // On two releases with nothing to choose between them.
        val again = row("c", "Overdrive", "Eraserheads", 240, "Anthology")
        assertEquals(Certainty.AMBIGUOUS, of(wanted.copy(album = null), studio, again).certainty)
        assertEquals(Certainty.STRONG, of(wanted, studio, again).certainty)
        // A length that is not known, or a little off, has to be looked at.
        assertEquals(Certainty.POSSIBLE, of(wanted.copy(seconds = null), studio).certainty)
        assertEquals(Certainty.POSSIBLE, of(wanted.copy(seconds = 225), studio).certainty)
        assertEquals(Certainty.POSSIBLE, of(wanted, row("d", "Overdrive (Radio Edit)", "Eraserheads", 240, "Overdrive")).certainty)
        assertEquals(Certainty.NONE, of(wanted, row("e", "Overdrive", "Someone Else", 240, "Cutterpillow"), row("f", "Another Song", "Eraserheads", 240, "Cutterpillow")).certainty)
        assertEquals(Certainty.NONE, of(wanted).certainty)
    }

    @Test
    fun `an ISRC settles it only when the rest bears it out`() {
        val wanted = song("Overdrive", album = null, isrc = "PHA019500011")
        val right = row("a", "Overdrive", "Eraserheads", 240, "Cutterpillow", isrc = "PHA019500011")
        val twin = row("b", "Overdrive", "Eraserheads", 240, "Anthology", isrc = "PHA019500099")
        classify(wanted, listed(twin, right)).let { assertEquals(Certainty.STRONG, it.certainty); assertEquals("a", it.best!!.listing.id); assertTrue(it.best!!.identified) }
        assertEquals(Certainty.POSSIBLE, classify(wanted, listed(twin)).certainty)
        // The tag carries another song's code.
        assertEquals(Certainty.POSSIBLE, classify(wanted, listed(row("c", "Ligaya", "Eraserheads", 300, "Ultraelectromagneticpop!", isrc = "PHA019500011"))).certainty)
    }

    @Test
    fun `accents and other scripts are compared as they are written`() {
        assertEquals(Certainty.STRONG, classify(Recording("Deja Vu", "Beyonce", "B'Day", 240), listed(row("a", "Déjà Vu", "Beyoncé", 240, "B’Day"))).certainty)
        val wanted = Recording("夜に駆ける", "YOASOBI", "THE BOOK", 261)
        assertEquals(Certainty.STRONG, classify(wanted, listed(row("a", "夜に駆ける", "YOASOBI", 261, "THE BOOK"))).certainty)
        assertEquals(Certainty.POSSIBLE, classify(wanted, listed(row("a", "群青", "YOASOBI", 261, "THE BOOK"))).certainty)
        assertEquals(Certainty.POSSIBLE, classify(wanted.copy(artist = "米津玄師"), listed(row("a", "夜に駆ける", "藤井風", 261, "THE BOOK"))).certainty)
    }

    @Test
    fun `the same thing is asked for once, one question at a time`() = runBlocking {
        val memory = folder.resolve("lookups")
        val one = brainz(memory) { Answer(200, answer(row("a", "Overdrive", "Eraserheads", 240, "Cutterpillow"))) }
        List(5) { async(Dispatchers.Default) { one.find("Overdrive", "Eraserheads") } }.awaitAll().forEach { assertEquals("a", it.single().id) }
        assertEquals(1, asked.size)
        // Also after Brio was closed.
        brainz(memory) { error("asked again") }.find("Overdrive", "Eraserheads")
        assertEquals("""recording:"Overdrive" AND artist:"eraserheads"""", asked.single())
        brainz { Answer(200, if ("dur" in it) answer() else answer(row("a", "Overdrive", "Eraserheads", 300, "Live"))) }.find("Overdrive", "Eraserheads", 240)
        assertEquals(listOf("""recording:"Overdrive" AND artist:"eraserheads" AND dur:[236000 TO 244000]""", """recording:"Overdrive" AND artist:"eraserheads""""), asked.takeLast(2))
        // Quotes in a name cannot change the question.
        brainz { Answer(200, answer()) }.find("""Say "Hey" \ (feat. X)""", "A")
        assertEquals("""recording:"Say  Hey" AND artist:"a"""", asked.last())
    }

    @Test
    fun `a batch goes on by itself, and can be stopped and gone on with after a restart`() {
        val gate = CompletableDeferred<Unit>()
        val slow = finder { words -> if ("Two" in words) runBlocking { gate.await() }; Answer(200, answer(row(words.hashCode().toString(), words.substringAfter('"').substringBefore('"'), "Eraserheads", 240, "Cutterpillow"))) }
        val first = desk(slow)
        val songs = listOf("One", "Two", "Three").map { Identified.of(song(it)) }
        first.add { songs + songs }
        until { first.running == 1 to 3 }
        first.stop(); gate.complete(Unit)
        until { first.running == null }
        assertEquals(listOf(Standing.LOOKED, Standing.WAITING, Standing.WAITING), first.entries!!.map { it.standing })
        val second = desk(finder { words -> Answer(200, answer(row(words.hashCode().toString(), words.substringAfter('"').substringBefore('"'), "Eraserheads", 240, "Cutterpillow"))) })
        assertEquals(2, second.waiting)
        second.start()
        until { second.running == null && second.waiting == 0 }
        assertTrue(second.entries!!.all { it.sure })
        val before = asked.size
        second.add { songs }
        until { !second.adding }
        assertEquals(before, asked.size, "nothing known is asked again")
    }

    @Test
    fun `a busy or unreachable catalogue is waited for, and costs nothing that was found`() {
        var refusals = 2
        val desk = desk(finder { words -> when { "Gone" in words -> throw IOException("offline"); refusals-- > 0 -> Answer(503, "", 0); else -> Answer(200, answer(row("a", "One", "Eraserheads", 240, "Cutterpillow"))) } })
        desk.add { listOf(Identified.of(song("One"))) }
        until { desk.entries!!.singleOrNull()?.sure == true }
        assertEquals(3, asked.size)
        desk.add { listOf(Identified.of(song("Gone")), Identified.of(song("Gone Too"))) }
        until { desk.running == null && desk.note != null && desk.waiting == 2 && !desk.adding }
        assertEquals(11, asked.size, "it gives up instead of asking for every song")
        assertTrue(MatchBook(folder.resolve("book.jsonl")).load().first { it.wanted.title == "One" }.sure)
    }

    @Test
    fun `an answer that makes no sense fails that song alone, and can be tried again`() {
        var broken = true
        val desk = desk(finder { words -> Answer(200, if ("Odd" in words && broken) "<html>" else answer(row("a", if ("Odd" in words) "Odd" else "One", "Eraserheads", 240, "Cutterpillow"))) })
        desk.add { listOf(Identified.of(song("Odd")), Identified.of(song("One"))) }
        until { desk.entries!!.size == 2 && desk.waiting == 0 && desk.running == null }
        assertEquals(listOf(Standing.FAILED, Standing.LOOKED), desk.entries!!.map { it.standing })
        broken = false
        desk.retry(desk.entries!!.filter { it.standing == Standing.FAILED })
        until { desk.entries!!.all { it.sure } }
    }

    @Test
    fun `what the listener confirmed stands until they take it back`() {
        val desk = desk(finder { Answer(200, answer(row("a", "One", "Eraserheads", 240, "Cutterpillow"), row("b", "One", "Eraserheads", 215, "Anthology"))) })
        desk.add { listOf(Identified.of(song("One"))) }
        until { desk.entries!!.singleOrNull()?.sure == true && desk.running == null }
        val other = desk.entries!!.single().listings.first { it.id == "b" }
        desk.confirm(desk.entries!!.single(), other)
        until { desk.entries!!.single().confirmed == "b" }
        val before = asked.size
        desk.confirmSure(desk.entries!!); desk.retry(desk.entries!!); desk.add { listOf(Identified.of(song("One", album = "Other"))) }
        until { !desk.adding }
        runBlocking { delay(100) }
        assertEquals("b", desk.entries!!.single().confirmed)
        assertEquals(before, asked.size)
        // Neither a restart nor a full book forgets it.
        val book = MatchBook(folder.resolve("book.jsonl"))
        book.load()
        book.put((1..20_050).map { Identified("song:$it", song("$it")) })
        assertEquals("b", MatchBook(folder.resolve("book.jsonl")).load().single { it.confirmed != null }.confirmed)
        desk.unconfirm(desk.entries!!.single())
        until { desk.entries!!.single().confirmed == null }
        assertEquals(2, desk.entries!!.single().listings.size)
        desk.remove(desk.entries!!)
        until { desk.entries!!.isEmpty() }
        // The list changes first and the file a moment later, so this waits for the file.
        until { MatchBook(folder.resolve("book.jsonl")).load().none { it.wanted.title == "One" } }
    }

    @Test
    fun `a line cut off by a power failure costs only itself`() {
        val file = folder.resolve("book.jsonl")
        MatchBook(file).put(listOf(Identified("song:1", song("One"), confirmed = "a"), Identified("song:2", song("Two"))))
        Files.writeString(file, Files.readString(file).dropLast(20))
        assertEquals(listOf("song:1"), MatchBook(file).load().map { it.key })
    }

    @Test
    fun `a match can be put right from a link or words`() {
        val reader = LinkReader(get = { """{"title":"Overdrive","duration":240,"isrc":"PHA019500011","contributors":[{"name":"Eraserheads"}],"album":{"title":"Cutterpillow"}}""" })
        val desk = IdentifyDesk(scope, finder { Answer(200, answer()) }, reader, MatchBook(null), 1).also { it.load(); until { it.entries != null } }
        desk.add { listOf(Identified.of(song("Overdrive"))) }
        until { desk.waiting == 0 && desk.running == null && desk.entries!!.isNotEmpty() }
        assertEquals(Certainty.NONE, desk.opened!!.judgement.certainty)
        desk.look(desk.opened!!, "https://www.deezer.com/track/123")
        until { !desk.searching }
        assertEquals(listOf(Certainty.STRONG, "Deezer"), desk.opened!!.judgement.let { listOf(it.certainty, it.best!!.listing.provider) })
        desk.look(desk.opened!!, "https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M")
        until { desk.searchTrouble != null }
        assertEquals(1, desk.opened!!.listings.size)
    }

    @Test
    fun `what was confirmed goes to Metadata to be looked over, and is written only there`() {
        val file = TestAudio.write(folder.resolve("01 - Eraserheads - Overdrive.flac"), "flac", "flac")
        val other = TestAudio.write(folder.resolve("2.flac"), "flac", "flac").also { SafeTagWriter().write(it, TagChange(mapOf(TagField.TITLE to "Two", TagField.ARTIST to "Eraserheads", TagField.GENRE to "OPM"))) }
        val before = Files.readAllBytes(file)
        val asked = Identified.of(TrackFile.read(file))
        assertEquals(listOf("Overdrive", "Eraserheads", 2, Identified.FROM_NAME), listOf(asked.wanted.title, asked.wanted.artist, asked.wanted.seconds, asked.wanted.from))
        val desk = desk(finder { words -> Answer(200, if ("Two" in words) answer(row("b", "Two", "Eraserheads", 2, "Cutterpillow")) else answer(row("a", "Overdrive", "Eraserheads", 2, "Cutterpillow"))) })
        desk.add { listOf(file, other).map { Identified.of(TrackFile.read(it)) } }
        until { desk.entries!!.size == 2 && desk.entries!!.all { it.sure } }
        assertTrue(IdentifyDesk.draft(desk.entries!!, listOf(TrackFile.read(file))).isEmpty, "nothing unconfirmed is sent on")
        desk.confirmSure(desk.entries!!)
        until { desk.entries!!.all { it.confirmed != null } }
        val studio = MetadataStudio(scope, { emptyList<Song>() }, { emptyList() }, { emptyList() }, { _, _ -> }, { MusicCatalogue(it, Fetch { error("online") }, null, 0) }, diary = RepairHistory(folder.resolve("h.jsonl")), backups = TagBackups(folder.resolve("backups")), cache = TrackCache(folder.resolve("c.jsonl")))
        val files = listOf(file, other).map(TrackFile::read)
        studio.showFiles(files, "Resolve", edit = true, draft = IdentifyDesk.draft(desk.entries!!, files))
        until { studio.scanning == null && studio.reviewing }
        refinedPicture("resolve-to-metadata", 1240, 760) { androidx.compose.foundation.layout.Column { StudioBody(studio, null) } }
        assertContentEquals(before, Files.readAllBytes(file))
        studio.leaveOut(other, TagField.TRACK)
        studio.save()
        until { !studio.busy && studio.savedNote != null }
        assertEquals(listOf("Overdrive", "Eraserheads", "Cutterpillow", "4"), listOf(TagField.TITLE, TagField.ARTIST, TagField.ALBUM, TagField.TRACK).map { TrackFile.read(file).fields[it] })
        TrackFile.read(other).fields.let { assertEquals(listOf("OPM", "Cutterpillow", null), listOf(it[TagField.GENRE], it[TagField.ALBUM], it[TagField.TRACK])) }
        // Moved by Brio, it is still the same song.
        val to = folder.resolve("Overdrive.flac")
        Files.move(file, to)
        runBlocking { desk.moved(mapOf(file to to)) }
        assertNotNull(desk.entries!!.singleOrNull { it.file == to.toString() && it.confirmed == "a" })
        IdentifyDesk.sound(to)!!.let { assertEquals(listOf(true, 44_100, 1), listOf(it.format.isLossless, it.format.sampleRateHz, it.format.channels)) }
    }

    @Test
    fun `where the sound ends is measured, not guessed`() {
        fun picture(rows: Int) = SoundPicture(ByteArray(1), ByteArray(SoundPicture.ROWS * 100) { if (it % SoundPicture.ROWS < rows) 200.toByte() else 10 }, 44_100)
        assertEquals(16_020, IdentifyDesk.highest(picture(93)))
        assertEquals(22_050, IdentifyDesk.highest(picture(128)))
        assertNull(IdentifyDesk.highest(picture(0)))
    }

    @Test
    fun `a very large library is worked through in reasonable time`() {
        val files = List(20_000) { TrackFile(Path.of("C:/Music/A${it / 100}/B${it / 10}/$it.flac"), 30_000_000L + it, 1, com.music.bitchord.desktop.metadata.AudioContainer.FLAC, mapOf(TagField.TITLE to "Song $it", TagField.ARTIST to "Artist ${it / 100}", TagField.ALBUM to "Album ${it / 10}", TagField.TRACK to "${it % 10 + 1}"), null, 200 + it % 90, emptySet(), null) }
        val rows = listed(*Array(10) { row("$it", "Song", "Eraserheads", 236 + it, "Album $it") })
        val took = kotlin.system.measureTimeMillis {
            com.music.bitchord.desktop.metadata.LibraryHealth.of(files)
            com.music.bitchord.desktop.metadata.Organiser.plan(files, com.music.bitchord.desktop.metadata.FilePattern.ALBUMS.text) { Path.of("C:/Music") }
            files.map(Identified::of)
        }
        val weighed = kotlin.system.measureTimeMillis { repeat(2_000) { classify(song("Song"), rows) } }
        println("large library: $took ms, 2,000 matches weighed: $weighed ms")
        assertTrue(took < 30_000 && weighed < 20_000, "$took $weighed")
    }

    @Test
    fun `the pages draw`() {
        val desk = desk(finder { words -> Answer(200, if ("Magasin" in words) answer() else answer(row("a", "Overdrive", "Eraserheads", 241, "Cutterpillow"), row("b", "Overdrive", "Eraserheads", 262, "Aloha Milkyway", note = "live, 1997"), row("c", "Overdrive", "Eraserheads", 239, "Anthology"))) })
        desk.add { listOf(Identified.of(song("Overdrive", album = null)), Identified.of(song("Magasin")), Identified.of(song("Overdrive", seconds = 262))) }
        until { desk.entries!!.size == 3 && desk.waiting == 0 && desk.running == null }
        val args = IdentifyArgs(desk, emptyList(), { emptyList() }, { emptyList() }, { emptyList() }, {})
        val page = @androidx.compose.runtime.Composable { IdentifyPage(args, 0.dp, LazyListState(), LazyListState()) }
        val listed = refinedPicture("resolve-identify", 1100, 700) { page() }
        desk.open = desk.entries!!.first().key
        assertTrue(!listed.contentEquals(refinedPicture("resolve-compare", 1100, 900) { page() }))
        refinedPicture("resolve-compare-small", 640, 900) { page() }
    }
}
