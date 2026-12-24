package com.music.bitchord.desktop.resolve

import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopModuleSource
import com.music.bitchord.desktop.DesktopSourceDescriptor
import com.music.bitchord.desktop.DesktopSourceKind
import com.music.bitchord.desktop.DesktopSourceRegistry.SourceAnswer
import com.music.bitchord.desktop.DesktopStreamFormat
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class ResolveTest {
    private val scope = CoroutineScope(Dispatchers.Default.limitedParallelism(1))
    private val folder = Files.createTempDirectory("brio-resolve")

    @AfterTest
    fun clean() { scope.cancel(); folder.toFile().deleteRecursively() }

    private fun until(what: () -> Boolean) = runBlocking { withTimeout(20_000) { while (!what()) delay(10) } }

    @Test
    fun `links to one song are understood, and the rest are refused with a reason`() {
        val video = MusicLink.YouTube("dQw4w9WgXcQ")
        for (link in listOf(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PL1", "https://music.youtube.com/watch?list=x&v=dQw4w9WgXcQ", " https://youtu.be/dQw4w9WgXcQ?si=abc ",
            "youtu.be/dQw4w9WgXcQ", "https://m.youtube.com/watch?v=dQw4w9WgXcQ", "https://youtube.com/shorts/dQw4w9WgXcQ",
        )) assertEquals(video, MusicLink.of(link), link)
        val spotify = MusicLink.Spotify("4cOdK2wGLETKBW3PvgPWqT")
        assertEquals(spotify, MusicLink.of("https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT?si=1"))
        assertEquals(spotify, MusicLink.of("https://open.spotify.com/intl-de/track/4cOdK2wGLETKBW3PvgPWqT"))
        assertEquals(spotify, MusicLink.of("spotify:track:4cOdK2wGLETKBW3PvgPWqT"))
        assertEquals(MusicLink.Apple("1559523359", "ph"), MusicLink.of("https://music.apple.com/ph/album/some-song/1559523357?i=1559523359"))
        assertEquals(MusicLink.Apple("1559523359", "us"), MusicLink.of("https://music.apple.com/us/song/some-song/1559523359"))
        assertEquals(MusicLink.Deezer("3135556"), MusicLink.of("https://www.deezer.com/en/track/3135556"))
        assertEquals(MusicLink.Isrc("GBDUW0000059"), MusicLink.of("GB-DUW-00-00059"))
        assertEquals(MusicLink.Words("Multo Cup of Joe"), MusicLink.of("Multo Cup of Joe"))
        assertNull(MusicLink.of("   "))
        for (link in listOf(
            "https://open.spotify.com/playlist/4cOdK2wGLETKBW3PvgPWqT", "https://music.apple.com/us/album/x/1559523357", "https://music.youtube.com/playlist?list=x",
            "https://spotify.link/abc", "https://example.com/watch?v=dQw4w9WgXcQ", "https://youtube.com.evil.test/watch?v=dQw4w9WgXcQ", "https://youtu.be/short", "ftp://youtu.be/dQw4w9WgXcQ",
            "https://open.spotify.com/track/../../x", "https://[bad",
        )) assertIs<MusicLink.Refused>(MusicLink.of(link), link)
    }

    @Test
    fun `each service's own words become one recording`() {
        val spotify = LinkReader.spotify(
            """<html><script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"state":{"data":{"entity":{"name":"Multo","artists":[{"name":"Cup of Joe"},{"name":"Guest"}],"duration":237600,"isMusicVideo":false,"releaseDate":{"isoString":"2024-09-14T00:00:00Z"},"visualIdentity":{"image":[{"url":"small","maxWidth":64},{"url":"big","maxWidth":640}]}}}}}}}</script></html>""",
        )
        assertEquals(Recording("Multo", "Cup of Joe, Guest", seconds = 238, cover = "big", date = "2024-09-14", from = "Spotify"), spotify)
        val apple = LinkReader.apple("""{"resultCount":1,"results":[{"wrapperType":"track","kind":"song","trackId":7,"trackName":"Multo","artistName":"Cup of Joe","collectionName":"Multo - Single","trackTimeMillis":237600,"artworkUrl100":"https://a/100x100bb.jpg","releaseDate":"2024-09-14T07:00:00Z"}]}""", "7")
        assertEquals(listOf("Multo", "Cup of Joe", "Multo", 238, "https://a/600x600bb.jpg"), listOf(apple.title, apple.artist, apple.album, apple.seconds, apple.cover))
        val deezer = LinkReader.deezer("""{"id":1,"title":"Multo","isrc":"PHS112400001","duration":237,"release_date":"2024-09-14","artist":{"name":"Cup of Joe"},"album":{"title":"Multo","cover_xl":"xl"}}""")
        assertEquals(listOf("PHS112400001", 237, "xl", "Cup of Joe"), listOf(deezer.isrc, deezer.seconds, deezer.cover, deezer.artist))
        assertFailsWith<LinkTrouble> { LinkReader.deezer("""{"error":{"type":"DataException","message":"no data","code":800}}""") }
        assertFailsWith<LinkTrouble> { LinkReader.apple("""{"resultCount":0,"results":[]}""", "7") }
        assertFailsWith<LinkTrouble> { LinkReader.spotify("<html></html>") }
    }

    private val wanted = Recording("Multo", "Cup of Joe", "Silakbo", 238)
    private fun copy(title: String = "Multo", artist: String = "Cup of Joe", length: String? = "3:58", album: String? = null, id: String = "x", video: Boolean = false) =
        Song(id, title, artist, null, durationText = length, albumName = album, isVideo = video)

    @Test
    fun `only a copy that agrees in everything is called the same`() {
        assertEquals(Fit.SAME, judge(wanted, copy()).fit)
        assertEquals(Fit.SAME, judge(wanted, copy(length = "4:00", album = "Another release")).fit)
        for (other in listOf("Multo (Live at the Arena)", "Multo (Acoustic)", "Multo (Instrumental)", "Multo (Sped Up)", "Multo (Karaoke Version)", "Multo (Remix)", "Estranghero"))
            assertEquals(Fit.OTHER, judge(wanted, copy(other)).fit, other)
        assertEquals(Fit.OTHER, judge(wanted, copy(artist = "Somebody Else")).fit)
        assertEquals(Fit.OTHER, judge(wanted, copy(length = "2:10")).fit)
        assertEquals("Live", judge(wanted, copy("Multo (Live)")).version)
    }

    @Test
    fun `what cannot be told is left to the listener`() {
        assertEquals(Fit.CHECK, judge(wanted, copy(length = null)).fit)
        assertEquals(Fit.CHECK, judge(wanted, copy(length = "4:12")).fit)
        assertEquals(Fit.CHECK, judge(wanted, copy("Multo (2024 Remaster)")).fit)
        assertEquals(Fit.CHECK, judge(wanted, copy(video = true)).fit)
        assertEquals(Fit.CHECK, judge(wanted.copy(seconds = null), copy()).fit)
        assertEquals(Fit.CHECK, judge(wanted, copy(artist = "")).fit)
    }

    @Test
    fun `asking for a live recording finds the live one and not the studio one`() {
        val live = wanted.copy(title = "Multo (Live)")
        assertEquals(Fit.SAME, judge(live, copy("Multo (Live)")).fit)
        assertEquals(Fit.OTHER, judge(live, copy()).fit)
        assertEquals(Fit.SAME, judge(wanted.copy(title = "Multo - 2011 Remaster"), copy("Multo (2011 Remaster)")).fit)
        // The link's own upload is itself, but a video still says that it is one.
        assertEquals(Fit.SAME, judge(wanted.copy(videoId = "abc"), copy(id = "abc")).fit)
        assertEquals(Fit.CHECK, judge(wanted.copy(videoId = "abc", video = true), copy(id = "abc", video = true)).fit)
    }

    private fun source(id: String, says: Boolean, vararg songs: Song) =
        SourceAnswer(DesktopSourceDescriptor(id, id.uppercase(), "", DesktopSourceKind.ADDON, true, true, true), songs.toList(), says)

    private fun desk(answers: List<SourceAnswer>, wait: CompletableDeferred<Unit>? = null) = ResolveDesk(
        scope, LinkReader({ error("offline") }, { Result.failure(Exception()) }), { Result.success(listOf(copy())) },
        { _, heard -> wait?.await(); answers.forEach(heard) }, { song, _ -> if (song.videoId == "best") DesktopStreamFormat("flac", bitDepth = 16, sampleRateHz = 44_100) else null },
        ResolveHistory(folder.resolve("history.jsonl")),
    )

    @Test
    fun `copies are put in order, checked on request, and remembered`() {
        val best = copy(id = "best").copy(sourceQuality = DesktopModuleSource.LOSSLESS)
        val desk = desk(listOf(source("a", false, copy("Multo (Live)", id = "live"), copy(id = "plain")), source("b", true, best)))
        desk.again(wanted.copy(cover = "cover"))
        until { !desk.asking && desk.copies.size == 3 }
        assertEquals(listOf("best", "plain", "live"), desk.copies.map { it.song.videoId })
        assertTrue(desk.checks.isEmpty(), "no source is asked for a stream unasked")
        desk.check(desk.copies[0]); desk.check(desk.copies[1])
        until { desk.checks.values.none { it == QualityCheck.Asking } }
        assertTrue(assertIs<QualityCheck.Offers>(desk.checks[desk.copies[0].key]).format.isLossless)
        assertEquals(QualityCheck.Nothing, desk.checks[desk.copies[1].key])
        // The right copy takes the recording's name and artwork; another version is never passed off as it.
        assertEquals("Silakbo" to "cover", desk.song(desk.copies[0]).let { it.albumName to it.thumbnailUrl })
        assertEquals("Multo (Live)" to null, desk.song(desk.copies[2]).let { it.title to it.thumbnailUrl })
        desk.played(desk.copies[0])
        val diary = ResolveHistory(folder.resolve("history.jsonl"))
        until { diary.read().singleOrNull()?.did == "played" }
        assertEquals(listOf(2, 3, "B"), diary.read().single().let { listOf(it.same, it.copies, it.source) })
        diary.forget(diary.read().single())
        assertTrue(diary.read().isEmpty())
    }

    @Test
    fun `a newer search leaves nothing of the one before`() {
        val wait = CompletableDeferred<Unit>()
        val desk = desk(listOf(source("a", false, copy())), wait)
        desk.again(wanted.copy(title = "First"))
        until { desk.asking }
        desk.input = "https://open.spotify.com/album/x"
        desk.look()
        until { !desk.asking }
        assertTrue(desk.trouble != null && desk.wanted == null)
        wait.complete(Unit)
        desk.again(wanted)
        until { !desk.asking && desk.copies.size == 1 }
        assertEquals(wanted, desk.wanted)
        assertNull(desk.trouble)
        desk.input = "multo cup of joe"
        desk.look()
        until { !desk.reading && desk.meanings.isNotEmpty() }
        assertNull(desk.wanted, "words are the listener's to choose from")
    }
}
