package com.music.bitchord.desktop.refined

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.ArtistPage
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.SubscriptionState
import com.music.bitchord.data.model.UiState
import com.music.bitchord.desktop.DesktopCollection
import com.music.bitchord.desktop.DesktopLibrarySort
import com.music.bitchord.desktop.DesktopPlayerHost
import com.music.bitchord.desktop.DesktopQueue
import com.music.bitchord.desktop.plusPage
import com.music.bitchord.ui.player.PlayerPlatform
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RefinedCollectionTest {
    @BeforeTest
    fun host() = PlayerPlatform.install(DesktopPlayerHost)

    private val names = listOf("Rises", "Alaala", "Tahanan", "Sa Dulo ng Mundo na may napakahabang pamagat", "Lunar", "Paraluman", "Buwan", "Ulap")

    private fun song(i: Int, entry: String? = "set$i", quality: String? = null, track: Int? = null) = Song(
        "id$i", names[i % names.size], "Artist ${i % 4}", null, durationText = "3:%02d".format(i % 60),
        albumName = "Album ${i % 5}", setVideoId = entry, sourceQuality = quality, trackNumber = track,
    )

    private fun list(songs: List<Song>, type: BrowseType = BrowseType.PLAYLIST, more: String? = null, stats: String = "", subtitle: String = "Playlist • Sarah • 2026", title: String = "Sunday Radio") =
        DesktopCollection("VLx", title, subtitle, null, type, songs, more, stats = stats)

    private fun args(collection: DesktopCollection, owned: Boolean = false, view: CollectionView = CollectionView(), error: String? = null) = RefinedCollectionArgs(
        collection, view, 0.dp, error, {}, false, {}, {}, TrackActions({}, {}, setOf("id2"), {}, setOf("id3"), setOf("id4"), {}),
        { it.videoId == "id1" }, { _, _ -> }, {}, {}, {}, false, {},
        ({}).takeIf { owned }, ({}).takeIf { owned }, ({}).takeIf { owned }, if (owned) ({ _, _ -> }) else null,
    )

    @Composable
    private fun Page(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize().background(BrioTokens().ground)) { content() }

    @Test
    fun `a song twice on a playlist stays twice, and a page read twice does not`() {
        val first = listOf(song(1, "a"), song(2, "b"))
        val next = listOf(song(1, "c"), song(3, "d"))
        assertEquals(listOf("a", "b", "c", "d"), first.plusPage(next).map { it.setVideoId })
        assertEquals(4, first.plusPage(next).plusPage(next).size)
        assertEquals(1, listOf(song(1, null)).plusPage(listOf(song(1, null))).size)
    }

    @Test
    fun `the header never passes a loaded page off as the whole list`() {
        val hundred = List(100) { song(it) }
        assertEquals("2026 · 1,247 songs", collectionFacts(list(hundred, more = "t", stats = "1,247 songs • 80+ hours")).line)
        assertEquals("2026 · 100+ songs", collectionFacts(list(hundred, more = "t")).line)
        assertEquals("2026 · 2 songs · 6 min", collectionFacts(list(listOf(song(1), song(2)), stats = "3 songs")).line)
        assertEquals("Sarah", collectionFacts(list(hundred)).credit)
    }

    @Test
    fun `quality and length are only claimed for all of it`() {
        fun line(vararg songs: Song) = collectionFacts(list(songs.toList(), subtitle = "")).line
        assertEquals("2 songs · 6 min · Lossless", line(song(1, quality = "LOSSLESS"), song(2, quality = "LOSSLESS")))
        assertEquals("2 songs · 6 min", line(song(1, quality = "LOSSLESS"), song(2)))
        assertEquals("2 songs", line(song(1), song(2).copy(durationText = null)))
    }

    @Test
    fun `sorting keeps every row and its own place`() {
        val songs = listOf(song(2, "a"), song(1, "b"), song(1, "b"), song(4, "c"))
        val rows = shownRows(songs, "", DesktopLibrarySort.TITLE_ASC)
        assertEquals(listOf(1, 2, 3, 0), rows.map { it.index })
        assertEquals(listOf(0), shownRows(songs, "tahan", null).map { it.index })
        val big = List(5_000) { song(it) }
        val started = System.nanoTime()
        assertEquals(5_000, shownRows(big, "", DesktopLibrarySort.ARTIST_ASC).size)
        assertTrue(System.nanoTime() - started < 2_000_000_000L)
    }

    @Test
    fun `the rest of a list joins the queue behind it and ahead of AutoPlay`() {
        fun one(id: String, tier: QueueTier) = Song(id, id, "x", null, queueTier = tier)
        val queue = DesktopQueue(listOf(one("a", QueueTier.CONTEXT), one("u", QueueTier.USER_QUEUE), one("b", QueueTier.CONTEXT), one("z", QueueTier.AUTOPLAY)), 0)
        assertEquals(listOf("a", "u", "b", "c", "d", "z"), queue.appendContext(listOf(song(0).copy(videoId = "c"), song(0).copy(videoId = "d"))).songs.map { it.videoId })
        assertEquals("a", queue.appendContext(listOf(song(1))).current?.videoId)
    }

    @Test
    fun `only an owner is offered edits`() {
        assertEquals(1, collectionMenu(args(list(listOf(song(1))))).size)
        assertEquals(5, collectionMenu(args(list(listOf(song(1))), owned = true)).size)
    }

    @Test
    fun `collection pages`() {
        val album = list(List(12) { song(it, quality = "LOSSLESS") }, BrowseType.ALBUM, subtitle = "IV OF SPADES • Album • 2018", title = "ClapClapClap!")
        val discs = list(List(12) { song(it, track = (if (it < 5) 1000 else 2000) + (if (it < 5) it else it - 5) + 1) }, BrowseType.ALBUM, subtitle = "Band • Album • 2018", title = "Two discs")
        val playlist = list(List(40) { song(it) }, more = "t", stats = "1,247 songs • 80+ hours")
        refinedPicture("album-1280", 1280, 860) { Page { RefinedCollection(args(album)) } }
        refinedPicture("album-discs", 1000, 860) { Page { RefinedCollection(args(discs)) } }
        refinedPicture("playlist-1280", 1280, 860) { Page { RefinedCollection(args(playlist, owned = true)) } }
        refinedPicture("playlist-700", 700, 700) { Page { RefinedCollection(args(playlist, owned = true, view = CollectionView().apply { searching = true })) } }
        refinedPicture("playlist-loading", 1000, 700) { Page { RefinedCollection(args(DesktopCollection("VLx", "", "", null, BrowseType.PLAYLIST, emptyList(), loading = true))) } }
        refinedPicture("playlist-stalled", 1000, 620) { Page { RefinedCollection(args(list(List(2) { song(it) }, more = "t").copy(stalled = true))) } }
    }

    @Test
    fun `every window size and display scale`() {
        val playlist = list(List(40) { song(it) })
        for ((name, size) in mapOf("900x600" to (900 to 600), "1366x768" to (1366 to 768), "2560x1440" to (2560 to 1440))) {
            refinedPicture("size-$name", size.first, size.second) { Page { RefinedCollection(args(playlist, owned = true)) } }
        }
        refinedPicture("scale-125", 1093, 614, 1.25f) { Page { RefinedCollection(args(playlist, owned = true)) } }
        refinedPicture("scale-150", 1280, 720, 1.5f) { Page { RefinedCollection(args(playlist, owned = true)) } }
    }

    @Test
    fun `a long playlist scrolls without drawing all of it`() {
        fun times(n: Int) = refinedScroll(1920, 1080) { Page { RefinedCollection(args(list(List(n) { song(it) }))) } }
        val short = times(2_000)
        val long = times(10_000)
        println("frame ms, 2,000 songs: median ${short[120]} p95 ${short[228]}; 10,000 songs: median ${long[120]} p95 ${long[228]}")
        assertTrue(long[120] < short[120] * 3 + 5, "median ${long[120]} ms against ${short[120]} ms")
    }

    @Test
    fun `artist pages`() {
        fun shelf(title: String, n: Int) = HomeShelf(title, List(n) { ShelfItem(names[it % names.size], "Album • ${2010 + it}", null, null, "MPRE$title$it") })
        val page = ArtistPage(
            List(40) { song(it) }, "VLmore", listOf(shelf("Albums", 9), shelf("Singles & EPs", 14), shelf("Featured on", 3)), "file:///none", "IV OF SPADES",
            "A band from Manila. ".repeat(40), "1.2M subscribers", "3.4M monthly listeners", SubscriptionState("UC1", false),
        )
        assertEquals("Artist · 3.4M monthly listeners · 1.2M subscribers", artistLine(page))
        assertEquals("Artist", artistLine(page.copy(monthlyListenerCount = null, subscriberCountText = null)))
        fun args(view: ArtistView = ArtistView(), state: UiState<ArtistPage> = UiState.Success(page)) = RefinedArtistArgs(
            state, "x", view, 0.dp, TrackActions({}, {}, setOf("id2"), {}), { it.videoId == "id1" }, {}, { _, _ -> }, {}, { _, _ -> }, {}, {}, {}, {},
        )
        refinedPicture("artist-1280", 1280, 1100) { Page { RefinedArtist(args()) } }
        refinedPicture("artist-800", 800, 900) { Page { RefinedArtist(args()) } }
        refinedPicture("artist-all", 1280, 1300) { Page { RefinedArtist(args(ArtistView().apply { opened += "Albums" })) } }
        refinedPicture("artist-loading", 1000, 700) { Page { RefinedArtist(args(state = UiState.Loading)) } }
    }
}
