package com.music.bitchord.desktop.refined

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopLibrarySort
import com.music.bitchord.desktop.DesktopLocalMusic
import com.music.bitchord.desktop.DesktopPersistence
import com.music.bitchord.desktop.TestAudio
import com.music.bitchord.desktop.metadata.SafeTagWriter
import com.music.bitchord.desktop.metadata.TagChange
import com.music.bitchord.desktop.metadata.TagField
import java.nio.file.Files
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LibraryTableTest {
    private val node = Preferences.userRoot().node("brio-table-test-${System.nanoTime()}")
    private val store = DesktopPersistence(node)

    @AfterTest
    fun clean() = node.removeNode()

    private fun song(i: Int, size: Long? = 1_000_000L * i, rate: Int? = 44_100, track: Int? = null, length: String? = "3:%02d".format(i % 60)) = Song(
        "id$i", "Song $i", if (i % 7 == 0) "On This Computer" else "Artist ${i % 40}", null, durationText = length, albumName = "Album ${i % 300}".takeIf { i % 11 != 0 },
        localPath = "D:\\Music\\Album ${i % 300}\\Song $i.flac", localFormat = if (i % 3 == 0) "FLAC" else "MP3",
        localSampleRateHz = rate, localBitsPerSample = 24.takeIf { i % 3 == 0 }, localFileSizeBytes = size, trackNumber = track, localDateAddedSeconds = 1_700_000_000L + i * 86_400L,
    )

    private fun List<Song>.by(column: LibraryColumn, down: Boolean = false) = TableOrder(column, down).of(this).map { it.videoId.removePrefix("id").toInt() }

    @Test
    fun `figures are ordered as figures, and what is not stated comes last both ways`() {
        val sizes = listOf(song(1, 900), song(2, 10_000), song(3, null), song(4, 2_000))
        assertEquals(listOf(1, 4, 2, 3), sizes.by(LibraryColumn.SIZE))
        assertEquals(listOf(2, 4, 1, 3), sizes.by(LibraryColumn.SIZE, down = true))
        val lengths = listOf(song(1, length = "10:00"), song(2, length = "9:59"), song(3, length = "1:00:00"), song(4, length = null))
        assertEquals(listOf(2, 1, 3, 4), lengths.by(LibraryColumn.DURATION))
        // Disc 1 track 10, disc 2 track 2, and one with no disc: the folded number is taken apart again.
        val tracks = listOf(song(1, track = 1010), song(2, track = 2002), song(3, track = 3))
        assertEquals(listOf(2, 3, 1), tracks.by(LibraryColumn.TRACK))
        assertEquals(listOf(1, 2, 3), tracks.by(LibraryColumn.DISC))
    }

    @Test
    fun `a detail the file does not state is never made up`() {
        val bare = Song("x", "Track", "On This Computer", null, localPath = "D:\\nowhere\\x.mp3")
        val empty = LibraryColumn.entries.filter { it.text(bare).isNullOrBlank() }.toSet()
        assertEquals(LibraryColumn.entries.toSet() - LibraryColumn.TITLE - LibraryColumn.PATH, empty)
    }

    @Test
    fun `columns are kept as they were left, and can go back`() {
        val table = LibraryTable("t", store)
        table.move(LibraryColumn.ALBUM, -1); table.save()
        table.resize(LibraryColumn.ALBUM, 333); table.save()
        table.show(LibraryColumn.PATH, true)
        table.show(LibraryColumn.GENRE, false)
        table.show(LibraryColumn.TITLE, false)
        table.sort(LibraryColumn.BITRATE)
        table.sort(LibraryColumn.BITRATE)
        val again = LibraryTable("t", store)
        assertEquals(table.columns, again.columns)
        assertEquals(listOf(LibraryColumn.ARTWORK, LibraryColumn.TITLE, LibraryColumn.ALBUM, LibraryColumn.ARTIST), again.shown.take(4).map { it.column })
        assertEquals(333, again.columns.first { it.column == LibraryColumn.ALBUM }.width)
        assertTrue(LibraryColumn.PATH in again.shown.map { it.column } && LibraryColumn.GENRE !in again.shown.map { it.column })
        assertEquals(TableOrder(LibraryColumn.BITRATE, true), again.order)
        again.reset()
        assertEquals(LibraryTable.usual, LibraryTable("t", store).columns)
    }

    @Test
    fun `a saved layout from another version is mended, not lost`() {
        val read = LibraryTable.read("ALBUM:200:1,MOOD:90:1,TITLE:99999:0,ALBUM:10:0,YEAR:x:1,broken")
        assertEquals(LibraryColumn.entries.size, read.size)
        assertEquals(listOf(ColumnPlace(LibraryColumn.ALBUM, 200, true), ColumnPlace(LibraryColumn.TITLE, LibraryTable.WIDEST, true), ColumnPlace(LibraryColumn.YEAR, 72, true)), read.take(3))
        assertNull(LibraryTable.readOrder("MOOD:UP"))
    }

    private val list = List(10) { "$it" }
    private fun LibrarySelection.at(i: Int, ctrl: Boolean = false, shift: Boolean = false, shown: List<String> = list) = click("$i", ctrl, shift) { shown }

    @Test
    fun `ctrl picks one, shift a stretch, and a plain click still plays`() {
        val picked = LibrarySelection()
        assertFalse(picked.at(3))
        assertTrue(picked.at(3, ctrl = true))
        picked.at(6, shift = true)
        assertEquals(setOf("3", "4", "5", "6"), picked.ids)
        // Shift again counts from the same place, so the stretch shrinks.
        picked.at(4, shift = true)
        assertEquals(setOf("3", "4"), picked.ids)
        picked.at(9, ctrl = true)
        picked.at(8, shift = true)
        assertEquals(setOf("3", "4", "8", "9"), picked.ids)
        // While picking, a plain click ticks; with nothing left, clicks play again.
        listOf(3, 4, 8, 9).forEach { assertTrue(picked.at(it)) }
        assertFalse(picked.on)
        assertFalse(picked.at(1))
    }

    @Test
    fun `picked songs stay picked through another order, a search and a scan`() {
        val picked = LibrarySelection()
        picked.at(2, ctrl = true)
        picked.at(5, ctrl = true)
        // Turned round, a stretch runs over what lies between on screen.
        picked.at(7, shift = true, shown = list.reversed())
        assertEquals(setOf("2", "5", "6", "7"), picked.ids)
        // Where the last pick is not in the shown list, only the song clicked is meant.
        picked.at(1, shift = true, shown = listOf("0", "1"))
        assertTrue("0" !in picked.ids && "1" in picked.ids)
        picked.keep(setOf("2", "5", "1"))
        assertEquals(setOf("2", "5", "1"), picked.ids)
        picked.keep(emptySet())
        assertFalse(picked.on)
        // The button's own mode waits for the first tick.
        picked.open()
        picked.keep(emptySet())
        assertTrue(picked.on)
        picked.all(list)
        assertEquals(10, picked.ids.size)
        picked.close()
        assertTrue(picked.ids.isEmpty() && !picked.on)
    }

    @Test
    fun `the line over a picked lot says only what is known`() {
        assertEquals("2 selected · 6:03 · 2.9 MB", selectionLine(listOf(song(1), song(2)), 0))
        assertEquals("2 selected · at least 3:01 · at least 976 KB · 4 more not shown here", selectionLine(listOf(song(1), song(2, size = null, length = null)), 4))
        assertEquals("0 selected", selectionLine(emptyList(), 0))
    }

    @Test
    fun `genre, year, bitrate and channels come out of real files`() {
        val folder = Files.createTempDirectory("brio-more")
        try {
            val flac = TestAudio.write(folder.resolve("a.flac"), "flac", "flac")
            SafeTagWriter().write(flac, TagChange(mapOf(TagField.GENRE to "OPM", TagField.DATE to "2008-05-19", TagField.ARTIST to "El Manu")))
            val mp3 = TestAudio.write(folder.resolve("b.mp3"), "mp3", "libmp3lame")
            val songs = DesktopLocalMusic.songsFrom(listOf(flac, mp3)).associateBy { it.localFormat }
            val told = LibraryColumn.entries.associateWith { it.text(songs.getValue("FLAC")) }
            assertEquals(listOf("OPM", "2008", "El Manu"), listOf(told[LibraryColumn.GENRE], told[LibraryColumn.YEAR], told[LibraryColumn.ARTIST]))
            val channels = LibraryColumn.CHANNELS.text(songs.getValue("FLAC"))
            assertTrue(channels == "Stereo" || channels == "Mono", "$channels")
            // A FLAC states no bitrate: its sound over its length has to come to the same.
            val rate = DesktopLocalMusic.more(songs.getValue("FLAC"))!!.bitRate!!
            assertTrue(rate in 1_000 until Files.size(flac) * 8 / 2 + 1, "$rate")
            assertEquals("128 kbps", LibraryColumn.BITRATE.text(songs.getValue("MP3")))
            assertNull(LibraryColumn.YEAR.text(songs.getValue("MP3")))
            assertNull(LibraryColumn.BIT_DEPTH.text(songs.getValue("MP3")))
        } finally {
            folder.toFile().deleteRecursively()
        }
    }

    @Composable
    private fun Page(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize().background(BrioTokens().ground)) { content() }

    private fun local(songs: List<Song>, view: FilesView) = RefinedLocalArgs(
        songs, emptyList(), emptyList(), null, null, emptyList(), view, 0.dp, { it.videoId == "id4" }, { _, _ -> }, {}, setOf("id2"), {}, {}, {}, {}, {}, {}, BatchActions(onSend = {}),
    )

    @Test
    fun `table pictures`() {
        val songs = List(60) { song(it, track = 1000 + it % 14, rate = if (it % 3 == 0) 96_000 else 44_100) }
        for ((w, h) in listOf(1366 to 820, 860 to 700)) refinedPicture("table-$w", w, h) {
            Page { RefinedLocalMusic(local(songs, FilesView("p$w", store).apply { show(FilesLayout.TABLE); openDrop(false); table.sort(LibraryColumn.SIZE, true); listOf("id59", "id57").forEach { selection.click(it, true, false) { emptyList() } } })) }
        }
    }

    @Test
    fun `fifty thousand songs are ordered quickly and scroll smoothly`() {
        val songs = List(50_000) { song(it, track = it % 20) }
        TableOrder(LibraryColumn.ALBUM, false).of(songs)
        val started = System.nanoTime()
        for (column in listOf(LibraryColumn.ALBUM, LibraryColumn.DURATION, LibraryColumn.PATH)) TableOrder(column, true).of(songs)
        val sorting = (System.nanoTime() - started) / 3_000_000
        val index = filesIndex(songs, "", DesktopLibrarySort.TITLE_ASC, TableOrder(LibraryColumn.SIZE, true))
        assertEquals("id49999", index.songs.first().videoId)
        val view = FilesView("big", store).apply { show(FilesLayout.TABLE); openDrop(false); lastIndex = index }
        val frames = refinedScroll(1600, 900) { Page { RefinedLocalMusic(local(songs, view)) } }
        println("table: 50,000 songs sorted in $sorting ms; frame median ${frames[frames.size / 2]} ms, 95th ${frames[frames.size * 95 / 100]} ms")
        assertTrue(sorting < 1_500, "sorting took $sorting ms")
        assertTrue(frames[frames.size / 2] < 16.7, "half the frames took over ${frames[frames.size / 2]} ms")
    }
}
