package com.music.bitchord

import com.music.bitchord.data.LocalTagWriter
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** New tags are written into a copy, which then takes the song's place. No way of failing at that may cost the song. */
class SafeSongReplaceTest {
    @get:Rule val folder = TemporaryFolder()

    /** A storage that refuses some renames, as Android's shared storage may. */
    private class Refusing(path: File, val allows: (File) -> Boolean) : File(path.path) {
        override fun renameTo(dest: File) = allows(dest) && super.renameTo(dest)
    }

    private fun file(name: String, text: String) = File(folder.root, name).apply { writeText(text) }
    private fun names() = folder.root.list()!!.sorted()

    @Test
    fun theOriginalStepsAsideWhenAFileCannotBeReplaced() {
        val song = file("a.flac", "old")
        var asked = 0
        val made = Refusing(file(".a.flac.rechord.tmp", "new")) { asked++ > 0 }
        assertTrue(LocalTagWriter.replaceAtomically(made, song))
        assertEquals("new", song.readText())
        assertEquals(listOf("a.flac"), names())
    }

    @Test
    fun itIsWrittenOverWhenNothingCanBeRenamed() {
        val song = Refusing(file("a.flac", "old")) { false }
        assertTrue(LocalTagWriter.replaceAtomically(Refusing(file(".a.flac.rechord.tmp", "new")) { false }, song))
        assertEquals("new", song.readText())
        assertEquals(listOf("a.flac"), names())
    }

    @Test
    fun aCompleteCopyStaysWhenThatFailsToo() {
        // A folder in the song's place cannot be written to.
        val song = Refusing(File(folder.root, "a.flac").apply { mkdir(); File(this, "x").writeText("") }) { false }
        val made = Refusing(file(".a.flac.rechord.tmp", "new")) { it.name.contains("recovered") }
        assertFalse(LocalTagWriter.replaceAtomically(made, song))
        assertEquals("new", File(folder.root, "a (recovered).flac").readText())
    }
}
