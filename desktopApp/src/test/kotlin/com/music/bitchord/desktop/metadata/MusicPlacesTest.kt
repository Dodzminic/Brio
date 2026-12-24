package com.music.bitchord.desktop.metadata

import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MusicPlacesTest {
    private fun file(path: String, vararg fields: Pair<TagField, String>, issues: Set<Issue> = emptySet()) =
        TrackFile(Path.of(path), 1, 1, AudioContainer.entries.first(), mapOf(*fields), null, 200, issues, null)

    @Test
    fun `songs of one album come together whoever guests on them`() {
        val albums = albumsOf(
            listOf(
                file("a/1.flac", TagField.ALBUM to "Silakbo", TagField.ARTIST to "Cup of Joe"),
                file("a/2.flac", TagField.ALBUM to "silakbo", TagField.ARTIST to "Cup of Joe feat. Janine", issues = setOf(Issue.NO_ARTWORK)),
                file("b/3.flac", TagField.ALBUM to "Silakbo", TagField.ARTIST to "Someone Else"),
                file("b/4.flac", TagField.ARTIST to "Cup of Joe"),
            ),
        )
        assertEquals(listOf(1, 2, 1), albums.map { it.files.size })
        assertTrue(albums.first().unnamed)
        val mine = albums.single { it.files.size == 2 }
        assertEquals(1, mine.noArtwork)
        assertEquals("a/1.flac".replace('/', java.io.File.separatorChar), mine.face.path.toString())
    }

    @Test
    fun `a folder is listed for the files in it and not those below`() {
        val folders = foldersOf(listOf(file("m/1.flac"), file("m/x/2.flac"), file("m/x/3.flac")))
        assertEquals(listOf(1, 2), folders.map { it.files.size })
    }

    @Test
    fun `a run is written down with what failed first, and read again`() {
        val folder = Files.createTempDirectory("brio-runs")
        try {
            val results = List(500) { RepairResult(Path.of("$it.flac"), if (it == 499) Outcome.FAILED else if (it % 2 == 0) Outcome.REPAIRED else Outcome.SKIPPED, "note") }
            RepairHistory(folder.resolve("h.jsonl")).add(RepairRun.of(5, false, "Downloads", results))
            val run = RepairHistory(folder.resolve("h.jsonl")).read().single()
            assertEquals(listOf(250, 249, 1, RepairRun.MOST_FILES), listOf(run.repaired, run.skipped, run.failed, run.files.size))
            assertEquals("499.flac" to Outcome.FAILED, run.files.first().let { it.name to it.result })
        } finally {
            folder.toFile().deleteRecursively()
        }
    }
}
