package com.music.bitchord.desktop.metadata

import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.TestAudio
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
    private val scope = CoroutineScope(Dispatchers.Default.limitedParallelism(1))
    private val told = java.util.concurrent.CopyOnWriteArrayList<RepairResult>()
    private var records = listOf<Song>()
    private val studio = MetadataStudio(scope, { records }, { emptyList() }, { emptyList() }, { done, edited -> told += done; records = recordsAfter(records, done, edited) }, { MusicCatalogue(it, Fetch { _ -> error("online") }, null, 0) }, diary = RepairHistory(null))

    @AfterTest
    fun clean() { scope.cancel(); folder.toFile().deleteRecursively() }

    private fun until(what: () -> Boolean) = runBlocking { withTimeout(20_000) { while (!what()) delay(20) } }
    private fun song(name: String, vararg tags: Pair<TagField, String>): Path =
        TestAudio.write(folder.resolve(name), "flac", "flac").also { if (tags.isNotEmpty()) SafeTagWriter().write(it, TagChange(mapOf(*tags))) }
    private fun open(count: Int) { studio.showFolders(listOf(folder)); until { studio.scanning == null && studio.files.size == count } }
    private fun fields(file: Path) = TrackFile.read(file).fields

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
    fun `a whole drive is known for one, a folder is not`() {
        assertNotNull(StudioSource("", listOf(folder.root)).wholeDrive)
        assertNull(StudioSource("", listOf(folder)).wholeDrive)
    }
}
