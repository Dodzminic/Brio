package com.music.bitchord.desktop.refined

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.BrowseItem
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.KeyedMix
import com.music.bitchord.data.model.MoodGenre
import com.music.bitchord.data.model.MoodGenreSection
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.ShelfLayout
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.desktop.LocalNowPlaying
import java.awt.Color
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RefinedBrowseTest {

    @Test
    fun `a narrow list gives up its least needed columns first`() {
        val all = TrackColumn.entries.toSet()
        assertEquals(listOf(TrackColumn.DURATION), trackColumns(400.dp, all))
        assertEquals(listOf(TrackColumn.ARTIST, TrackColumn.PLAYED, TrackColumn.DURATION), trackColumns(700.dp, all))
        assertEquals(TrackColumn.entries, trackColumns(1200.dp, all))
        assertEquals(emptyList(), trackColumns(1200.dp, emptySet()))
    }

    @Test
    fun `quality is what is known and blank otherwise`() {
        val song = Song("a", "T", "A", null)
        assertEquals("", song.qualityText())
        assertEquals("FLAC · 24-bit · 96 kHz", song.copy(localFormat = "flac", localBitsPerSample = 24, localSampleRateHz = 96_000).qualityText())
        assertEquals("44.1 kHz", song.copy(localSampleRateHz = 44_100).qualityText())
        assertEquals("", sizeText(null))
        assertEquals("1.5 MB", sizeText(1_572_864))
    }

    @Test
    fun `found things land in one group each`() {
        val song = Song("a", "T", "A", null)
        fun page(id: String, type: BrowseType) = SearchResult.Browse(BrowseItem(id, id, "", null, type))
        val groups = SearchGroups(
            listOf(SearchResult.TopTrack(song), SearchResult.Track(song.copy(videoId = "b")), page("x", BrowseType.ARTIST), page("y", BrowseType.OTHER)),
        )
        assertEquals("a", groups.top?.videoId)
        assertEquals(listOf("b"), groups.songs.map { it.videoId })
        assertEquals(listOf("x"), groups.artists.map { it.browseId })
        assertEquals(listOf("y"), groups.more.map { it.browseId })
        assertFalse(groups.isEmpty)
        assertTrue(SearchGroups(emptyList()).isEmpty)
    }

    @Test
    fun `columns fit the width they are given`() {
        assertEquals(1, columnsFor(100.dp, 262.dp, 12.dp))
        assertEquals(3, columnsFor(822.dp, 262.dp, 12.dp))
        assertEquals(2, columnsFor(100.dp, 200.dp, 14.dp, 2..7))
    }

    @Test
    fun `home draws`() {
        fun item(n: Int, song: Boolean = true) = ShelfItem(NAMES[n % NAMES.size], if (song) "Artist $n • 3:${10 + n}" else "Album • Artist $n", cover(n), if (song) "v$n" else null, if (song) null else "b$n")
        val feed = listOf(
            HomeShelf("Recents", List(14) { item(it) }, layout = ShelfLayout.LIST),
            HomeShelf("New albums & singles", List(9) { item(it + 3, song = false) }),
            HomeShelf("Quick picks", List(12) { item(it + 5) }, layout = ShelfLayout.LIST),
        )
        draw("home") {
            CompositionLocalProvider(LocalNowPlaying provides Song("v1", "", "", null), LocalPlaying provides true) {
                RefinedHome(RefinedHomeArgs(UiState.Success(feed), LazyListState(), 0.dp, true, false, false, { _, _ -> }, {}, {}, {}, {}, {}))
            }
        }
    }

    @Test
    fun `explore and radio draw`() {
        val moods = List(9) { MoodGenre(NAMES[it % NAMES.size], "m$it", null, cover(it).takeIf { _ -> it % 3 != 0 }, 0xFFCC6A55) }
        draw("explore") { RefinedExplore(UiState.Success(listOf(MoodGenreSection("Moods & moments", moods.take(5)), MoodGenreSection("Genres", moods))), LazyListState(), 0.dp, {}, {}) }
        val mixes = listOf("My Supermix", "Discover Mix", "New Release Mix", "Replay Mix", "Archive Mix", "Modern Beats", "Chill Mix 1", "Chill Mix 2")
        draw("radio") {
            RefinedRadio(UiState.Success(mixes.mapIndexed { n, it -> KeyedMix(ShelfItem(it, "Playlist • YouTube Music", cover(n), null, "r$n"), it) }), true, LazyListState(), 0.dp, {}, {}, {})
        }
    }

    @Test
    fun `search draws its results and its empty page`() {
        val songs = List(9) { Song("s$it", NAMES[it % NAMES.size], "Artist $it", cover(it), durationText = "3:1$it", albumName = "Album $it") }
        val rows = listOf(SearchResult.TopTrack(songs[0])) + songs.drop(1).map { SearchResult.Track(it) } +
            List(7) { SearchResult.Browse(BrowseItem("a$it", "Artist $it", "Artist", cover(it), BrowseType.ARTIST)) }
        draw("search") { RefinedSearch(search(UiState.Success(rows))) }
        draw("search-none") { RefinedSearch(search(UiState.Success(emptyList()))) }
    }

    private fun search(results: UiState<List<SearchResult>>?) = RefinedSearchArgs(
        "night", SearchFilter.ALL, {}, results, LazyListState(), 0, 0.dp, emptyList(), emptyList(), emptyList(), null, emptyList(),
        TrackActions({}, {}, setOf("s2"), {}), {}, {}, {}, {}, {}, {}, {}, {},
    )

    private fun draw(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        val png = refinedPicture(name, 1040, 720) {
            Box {
                RefinedAtmosphere(null, transparentBase = false)
                content()
            }
        }
        assertTrue(png.size > 10_000)
    }

    private companion object {
        val NAMES = listOf("Night drive", "Somewhere quiet", "A rather long title that has to be cut off", "Paper boats", "Low tide", "Glass")

        /** A plain two-colour picture, so the pages are looked at with covers in them. */
        fun cover(n: Int): String {
            val file = File("build/refined/covers/$n.png")
            if (!file.exists()) {
                file.parentFile.mkdirs()
                val image = BufferedImage(200, 200, BufferedImage.TYPE_INT_RGB)
                image.createGraphics().apply {
                    paint = GradientPaint(0f, 0f, Color.getHSBColor(n * 0.13f, 0.5f, 0.75f), 200f, 200f, Color.getHSBColor(n * 0.13f + 0.12f, 0.6f, 0.25f))
                    fillRect(0, 0, 200, 200)
                }
                ImageIO.write(image, "png", file)
            }
            return file.toURI().toString()
        }
    }
}
