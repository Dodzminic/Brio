package com.music.bitchord.desktop.metadata

import com.music.bitchord.desktop.DesktopListeningStats
import com.music.bitchord.desktop.DesktopPlay
import com.music.bitchord.desktop.DesktopPlayHistory
import com.music.bitchord.desktop.DesktopReplayEntry
import com.music.bitchord.desktop.TestAudio
import com.music.bitchord.data.model.Song
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class LibraryHealthTest {
    private val folder = Files.createTempDirectory("brio-health")

    @AfterTest
    fun clean() { folder.toFile().deleteRecursively() }

    private val fine = CoverInfo.of(testPicture(300))

    private fun file(
        path: String, title: String? = "T $path", artist: String? = "A", album: String? = null, albumArtist: String? = null, track: String? = null, disc: String? = null,
        cover: Boolean = true, seconds: Int? = 200, container: AudioContainer = AudioContainer.FLAC, sound: SoundFacts = SoundFacts("flac", 44_100, 16), limit: String? = null, size: Long = 1,
    ) = TrackFile(
        Path.of("C:/m").resolve(path), size, 1, container,
        listOf(TagField.TITLE to title, TagField.ARTIST to artist, TagField.ALBUM to album, TagField.ALBUM_ARTIST to albumArtist, TagField.TRACK to track, TagField.DISC to disc).mapNotNull { (field, value) -> value?.let { field to it } }.toMap(),
        fine.takeIf { cover }, seconds, if (cover) emptySet() else setOf(Issue.NO_ARTWORK), limit, sound,
    )

    private fun kinds(vararg files: TrackFile) = LibraryHealth.of(files.toList()).found.map { it.kind }

    @Test
    fun `a single without number, date or genre is in perfect health`() {
        val health = LibraryHealth.of(listOf(file("a.flac", album = "One", albumArtist = "A"), file("b/b.flac", album = "Two")))
        assertEquals(100, health.score)
        assertEquals(emptyList(), health.found)
    }

    @Test
    fun `the score is a hundred less what it says it took off`() {
        val files = listOf(file("a.flac", cover = false), file("b.flac", album = "X", title = null), file("c.xyz", container = AudioContainer.UNKNOWN), file("d.flac", album = "Y"))
        val health = LibraryHealth.of(files)
        assertTrue(abs(100 - health.lost.values.sum() - health.score) <= 0.5)
        assertEquals(setOf(Finding.UNREADABLE, Finding.NO_TITLE, Finding.NO_ARTWORK, Finding.NO_ALBUM), health.lost.keys)
        assertEquals(0, LibraryHealth.of(listOf(files[2])).score)
        // One song in a thousand is still not nothing.
        assertEquals(99, LibraryHealth.of(List(999) { file("f$it.flac", album = "S$it") } + files[0]).score)
    }

    @Test
    fun `albums are looked at as albums`() {
        assertEquals(listOf(Finding.SPLIT_ALBUM), kinds(file("x/1.flac", artist = "A", album = "Hits", track = "1"), file("x/2.flac", artist = "B", album = "Hits", track = "2")))
        assertEquals(emptyList(), kinds(file("x/1.flac", artist = "A", album = "Hits", albumArtist = "Various", track = "1"), file("x/2.flac", artist = "B", album = "Hits", albumArtist = "Various", track = "2")))
        assertEquals(listOf(Finding.NO_NUMBER), kinds(file("x/1.flac", album = "Hits", track = "1"), file("x/2.flac", album = "Hits")))
        assertEquals(listOf(Finding.SAME_NUMBER), kinds(file("x/CD1/1.flac", album = "Hits", track = "1"), file("x/CD2/1.flac", album = "Hits", track = "1")))
        assertEquals(emptyList(), kinds(file("x/CD1/1.flac", album = "Hits", track = "1", disc = "1"), file("x/CD2/1.flac", album = "Hits", track = "1", disc = "2")))
        // Two bands' records of one name, each in its own folder, are two albums.
        assertEquals(emptyList(), kinds(file("a/1.flac", artist = "A", album = "Greatest Hits", track = "1"), file("b/1.flac", artist = "B", album = "Greatest Hits", track = "1")))
    }

    @Test
    fun `one name in two spellings is told, and only the odd one needs a change`() {
        val files = listOf(file("1/a.flac", artist = "Beyoncé", album = "P"), file("2/b.flac", artist = "Beyoncé", album = "Q"), file("3/c.flac", artist = "BEYONCE", album = "R"))
        val found = LibraryHealth.of(files).found.single()
        assertEquals(Finding.ARTIST_SPELLING to listOf(files[2]), found.kind to found.files)
        assertEquals(emptyList(), kinds(file("1/a.flac", artist = "日本", album = "P"), file("2/b.flac", artist = "中国", album = "Q")))
        assertEquals(plain("Simon & Garfunkel"), plain("simon and garfunkel"))
    }

    @Test
    fun `formats are only said to be hard to play, never counted against the library`() {
        val health = LibraryHealth.of(listOf(file("a.flac", album = "P", sound = SoundFacts("flac", 96_000, 24)), file("b.opus", album = "Q", container = AudioContainer.OGG), file("c.mp3", album = "R", container = AudioContainer.MP3, sound = SoundFacts("mp3", 44_100, 0))))
        assertEquals(100, health.score)
        assertEquals(listOf("96 kHz", "Ogg"), health.found.single { it.kind == Finding.HARD_TO_PLAY }.groups.map { it.first })
    }

    @Test
    fun `copies, retagged copies and likely the same song are told apart`() {
        fun made(name: String, codec: String, title: String, seconds: Int = 2): Path = TestAudio.write(folder.resolve(name), name.substringAfterLast('.'), codec, seconds = seconds).also {
            SafeTagWriter().write(it, TagChange(mapOf(TagField.TITLE to title, TagField.ARTIST to "Band")))
        }
        val one = made("one.flac", "flac", "Song")
        val copy = Files.copy(one, folder.resolve("copy.flac"))
        val retagged = Files.copy(one, folder.resolve("retagged.flac")).also { SafeTagWriter().write(it, TagChange(mapOf(TagField.TITLE to "Other name"))) }
        val lossy = made("lossy.mp3", "libmp3lame", "Song (Official Audio)")
        val live = made("live.flac", "flac", "Song (Live)", seconds = 3)
        val before = listOf(one, copy, retagged, lossy, live).associateWith(Files::readAllBytes)
        val found = Duplicates.find(before.keys.map(TrackFile::read), { false }) { done, total -> assertTrue(done < total) }
        fun names(sameness: Sameness) = found.filter { it.sameness == sameness }.map { group -> group.files.map { it.name }.toSet() }
        assertEquals(listOf(setOf("one.flac", "copy.flac")), names(Sameness.FILE))
        assertEquals(1, names(Sameness.SOUND).size)
        assertTrue("retagged.flac" in names(Sameness.SOUND).single() && "live.flac" !in names(Sameness.SOUND).single())
        assertEquals(listOf(setOf("one.flac", "copy.flac", "lossy.mp3")), names(Sameness.SONG))
        before.forEach { (file, bytes) -> assertTrue(bytes.contentEquals(Files.readAllBytes(file)), "looking changes nothing") }
        assertFailsWith<java.util.concurrent.CancellationException> { Duplicates.find(before.keys.map(TrackFile::read), { true }) { _, _ -> } }
    }

    @Test
    fun `songs in other alphabets are not all one song`() {
        assertEquals(0, Duplicates.songs(listOf(file("a.flac", title = "日本"), file("b.flac", title = "中国"))).size)
        assertEquals(1, Duplicates.songs(listOf(file("a.flac", title = "日本"), file("b.flac", title = "日本", seconds = 202))).size)
        assertEquals(0, Duplicates.songs(listOf(file("a.flac", title = "X"), file("b.flac", title = "X", seconds = 260))).size)
        assertEquals(0, Duplicates.songs(listOf(file("a.flac", title = "X"), file("b.flac", title = "X (Acoustic)"))).size)
    }

    @Test
    fun `plays and listening time follow a file that moved`() {
        val old = folder.resolve("a.flac")
        val new = folder.resolve("b.flac")
        val now = Relocation(mapOf(old to new))
        val history = DesktopPlayHistory(folder.resolve("plays.tsv"))
        history.add(DesktopPlay(Song("local:$old", "T", "A", null, localPath = old.toString()), 5))
        history.add(DesktopPlay(Song("abc", "U", "A", null), 6))
        history.rewrite(now::song)
        assertEquals(listOf("abc", "local:$new"), history.load().map { it.song.videoId })
        fun entry(id: String, ms: Long) = DesktopReplayEntry(Song(id, "T", "A", null), ms, 1)
        val bucket = DesktopListeningStats.Bucket("2026-12", linkedMapOf("local:$old" to entry("local:$old", 10), "local:$new" to entry("local:$new", 5)))
        val moved = DesktopListeningStats.renamed(bucket, now::id).tracks
        assertEquals(mapOf("local:$new" to 15L), moved.mapValues { it.value.listenedMs })
        assertEquals("local:$new#cue=0-5".substringBefore('#'), now.id("local:$old"))
    }

    @Test
    fun `a cover of your own size is no larger than you said, and never made larger`() {
        val px = ArtworkProfile.customPx to ArtworkProfile.customKb
        try {
            ArtworkProfile.customPx = 500; ArtworkProfile.customKb = 100
            val made = CoverInfo.of(ArtworkProfile.CUSTOM.prepare(testPicture(1400))!!)
            assertEquals(500 to 500, made.width to made.height)
            assertTrue(ArtworkProfile.CUSTOM.prepare(testPicture(1400))!!.size <= 100 * 1024)
            assertEquals(300, CoverInfo.of(ArtworkProfile.CUSTOM.prepare(testPicture(300))!!).width)
        } finally { ArtworkProfile.customPx = px.first; ArtworkProfile.customKb = px.second }
    }
}
