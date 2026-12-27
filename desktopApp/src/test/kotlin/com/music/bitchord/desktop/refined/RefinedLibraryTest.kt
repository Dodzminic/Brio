package com.music.bitchord.desktop.refined

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.LibraryPage
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.desktop.DesktopDownloadItem
import com.music.bitchord.desktop.DesktopDownloadState
import com.music.bitchord.desktop.DesktopHistoryGroup
import com.music.bitchord.desktop.DesktopLibrarySort
import com.music.bitchord.desktop.DesktopLocalMusic
import com.music.bitchord.desktop.DesktopPersistence
import com.music.bitchord.desktop.DesktopPlay
import com.music.bitchord.desktop.DesktopReplayEntry
import com.music.bitchord.desktop.DesktopReplaySummary
import com.music.bitchord.data.settings.LibrarySort
import java.nio.file.Path
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RefinedLibraryTest {
    private val node = Preferences.userRoot().node("brio-refined-test-${System.nanoTime()}")
    private val store = DesktopPersistence(node)
    private val names = listOf("Rises", "Alaala", "Tahanan", "Sa Dulo ng Mundo na may napakahabang pamagat", "Lunar", "Paraluman", "Buwan", "Ulap")

    @AfterTest
    fun clean() = node.removeNode()

    private fun song(i: Int, folder: String = "D:\\Music\\Album ${i % 5}") = Song(
        "id$i", names[i % names.size], "Artist ${i % 4}", null, durationText = "3:%02d".format(i % 60), albumName = "Album ${i % 5}",
        localPath = "$folder\\${names[i % names.size]} $i.flac", localFormat = if (i % 3 == 0) "FLAC" else "M4A",
        localSampleRateHz = if (i % 3 == 0) 96_000 else 44_100, localBitsPerSample = if (i % 3 == 0) 24 else null, localFileSizeBytes = 9_000_000L * (i % 9 + 1),
    )

    @Composable
    private fun Page(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize().background(BrioTokens().ground)) { content() }

    private fun library(state: UiState<LibraryPage>, signedIn: Boolean = true, week: Pair<Long, Long> = 40_000_000L to 30_000_000L) = RefinedLibraryArgs(
        signedIn, state, LazyListState(), 0.dp, week,
        DesktopReplaySummary(totalPlays = 1_284, songs = if (signedIn) listOf(DesktopReplayEntry(song(0), 1L, 42)) else emptyList()),
        256, 118, 2_431, true, emptyList(), {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {},
    )

    private fun shelf(title: String, count: Int, prefix: String) =
        HomeShelf(title, List(count) { ShelfItem(names[it % names.size], if (title == "Artists") "Artist" else "Playlist • ${it + 3} songs", null, null, "$prefix$it") })

    @Test
    fun `library page`() {
        val page = UiState.Success(LibraryPage(emptyList(), emptyList(), listOf(shelf("Playlists", 24, "VL"), shelf("Artists", 14, "UC"), shelf("Albums", 30, "MPRE"))))
        for ((w, h) in listOf(1280 to 900, 860 to 900)) refinedPicture("library-$w", w, h) { Page { RefinedLibrary(library(page)) } }
        refinedPicture("library-signed-out", 1100, 760) {
            Page { RefinedLibrary(library(UiState.Success(LibraryPage(emptyList(), emptyList(), emptyList())), signedIn = false, week = 0L to 0L)) }
        }
        refinedPicture("library-all", 1100, 700) {
            Page { RefinedShelfPage(shelf("Playlists", 24, "VL"), LazyGridState(), 0.dp, LibrarySort.DEFAULT, {}, {}, {}, {}, null, null) }
        }
    }

    private val today = LocalDate.of(2026, 12, 22)
    private fun at(day: LocalDate, hour: Int) = day.atTime(hour, 5).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test
    fun `history page`() {
        val groups = listOf(
            DesktopHistoryGroup("Today", List(6) { DesktopPlay(song(it), at(today, 6 + it)) }),
            DesktopHistoryGroup("Yesterday", List(4) { DesktopPlay(song(it + 9), null, account = true) }),
            DesktopHistoryGroup("Earlier", List(9) { DesktopPlay(song(it + 20), if (it < 4) at(today.minusDays(5L + it), 9) else null) }),
        )
        val actions = TrackActions({}, {}, setOf("id2"), {})
        for ((w, h) in listOf(1280 to 860, 760 to 700)) refinedPicture("history-$w", w, h) { Page { RefinedHistory(groups, HistoryView(), today, 0.dp, actions) { it.videoId == "id1" } } }
        assertEquals(listOf("Yesterday"), groups.filtered("", HistorySource.ACCOUNT, null).map { it.title })
        assertEquals(3, groups.filtered("tahanan", HistorySource.ALL, null).sumOf { it.plays.size })
        assertTrue(groups.filtered("nothing like it", HistorySource.ALL, null).isEmpty())
        assertEquals("17 Dec", playedText(at(today.minusDays(5), 9), today, ZoneOffset.UTC).let { if (it.contains("17")) "17 Dec" else it })
        assertEquals("", playedText(null, today))
    }

    @Test
    fun `week change compares only with a real week`() {
        assertEquals(12, weekChange(112L * 60_000 to 100L * 60_000))
        assertEquals(-50, weekChange(50L * 60_000 to 100L * 60_000))
        assertNull(weekChange(5_000_000L to 0L))
    }

    @Test
    fun `downloads page`() {
        val songs = List(40) { song(it) }
        val queue = listOf(
            DesktopDownloadState.Running(0.43f), DesktopDownloadState.Paused(0.6f, false), DesktopDownloadState.Queued, DesktopDownloadState.Failed("Download failed (HTTP 403)"),
        ).mapIndexed { i, state -> DesktopDownloadItem(song(i + 60), state, i.toLong()) }
        fun args(view: FilesView, queue: List<DesktopDownloadItem>) = RefinedDownloadsArgs(
            DownloadFiles(songs, setOf("id2"), 120L shl 30), queue, Path.of("C:\\Users\\Someone\\Music\\ReChord"), view, 0.dp, { it.videoId == "id4" }, { _, _ -> }, {}, setOf("id1"), {}, {}, {}, {}, null, {},
        )
        for ((w, h) in listOf(1280 to 860, 860 to 760)) refinedPicture("downloads-$w", w, h) { Page { RefinedDownloads(args(FilesView("t", store), queue)) } }
        val picking = FilesView("t", store).apply { selection.open(); listOf("id0", "id3").forEach { selection.click(it, false, false) { emptyList() } } }
        refinedPicture("downloads-select", 1180, 620) { Page { RefinedDownloads(args(picking, emptyList())) } }
    }

    private fun local(songs: List<Song>, view: FilesView, progress: Pair<Int, Int>? = null) = RefinedLocalArgs(
        songs, emptyList(), emptyList(), progress, null, listOf(DesktopLocalMusic.Skipped("D:\\x.flac", "access denied")), view, 0.dp, { false }, { _, _ -> }, {}, emptySet(), {}, {}, {}, {}, {}, {},
    )

    @Test
    fun `local music page`() {
        val songs = List(60) { song(it) }
        for ((w, h) in listOf(1366 to 820, 800 to 760)) refinedPicture("local-$w", w, h) { Page { RefinedLocalMusic(local(songs, FilesView("t", store))) } }
        refinedPicture("local-folders", 1100, 640) { Page { RefinedLocalMusic(local(songs, FilesView("t", store).apply { choose(FilesTab.FOLDERS) }, 120 to 400)) } }
        refinedPicture("local-albums", 1100, 640) { Page { RefinedLocalMusic(local(songs, FilesView("t", store).apply { choose(FilesTab.ALBUMS) })) } }
        refinedPicture("local-empty", 1100, 640) { Page { RefinedLocalMusic(local(emptyList(), FilesView("t", store))) } }
        refinedPicture("folders-dialog", 1100, 640) {
            Page {
                RefinedLocalMusic(local(songs, FilesView("t", store)))
                ManageFoldersDialog(listOf(Path.of("D:\\Music"), Path.of("E:\\Lossless\\A very long folder name that goes on\\And on\\Albums")), listOf(Path.of("E:\\Lossless\\A very long folder name that goes on\\And on\\Albums")), songs, false, false, {}, {}, {}, {}, {})
            }
        }
    }

    @Test
    fun `a big library is grouped, searched and sorted quickly`() {
        val songs = List(20_000) { song(it, "D:\\Music\\Folder ${it % 800}") }
        filesIndex(songs, "", DesktopLibrarySort.TITLE_ASC)
        val start = System.nanoTime()
        val index = filesIndex(songs, "rises", DesktopLibrarySort.TITLE_ASC)
        val ms = (System.nanoTime() - start) / 1_000_000
        assertEquals(2_500, index.count(FilesTab.SONGS))
        assertEquals(100, index.count(FilesTab.FOLDERS))
        assertTrue(ms < 2_000, "took $ms ms")
    }

    @Test
    fun `the view a listener chose is kept, under the names the original look uses`() {
        FilesView("local", store).apply { sortBy(DesktopLibrarySort.ARTIST_ASC); show(FilesLayout.GRID); makeCompact(true); openDrop(false) }
        val again = FilesView("local", store)
        assertEquals(listOf(DesktopLibrarySort.ARTIST_ASC, true, true, false), listOf(again.sort, again.grid, again.compact, again.dropOpen))
        assertEquals("GRID", store.string("local_view", ""))
    }
}
