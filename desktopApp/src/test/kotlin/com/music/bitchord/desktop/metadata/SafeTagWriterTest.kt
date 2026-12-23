package com.music.bitchord.desktop.metadata

import com.music.bitchord.desktop.TestAudio
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import java.util.concurrent.CancellationException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Whatever happens in the middle of a write, the song that was there is still there. */
class SafeTagWriterTest {
    private val folder = Files.createTempDirectory("brio-safe")
    private val file = TestAudio.write(folder.resolve("a.flac"), "flac", "flac")
    private val original = Files.readAllBytes(file)
    private val change = TagChange(mapOf(TagField.TITLE to "New"), CoverChange.Put(testPicture(300)))

    @AfterTest
    fun clean() { file.toFile().setWritable(true); folder.toFile().deleteRecursively() }

    private fun names(): List<String> = Files.list(folder).use { all -> all.map { it.fileName.toString() }.sorted().toList() }

    @Test
    fun `a drive that goes away at any moment before the swap leaves the original as it was`() {
        for (moment in listOf(SafeTagWriter.Step.WRITING, SafeTagWriter.Step.WRITTEN, SafeTagWriter.Step.CHECKED)) {
            val result = SafeTagWriter { step, _ -> if (step == moment) throw java.io.IOException("The device is not ready") }.write(file, change)
            assertIs<WriteResult.Failed>(result)
            assertContentEquals(original, Files.readAllBytes(file), "$moment")
            assertEquals(listOf("a.flac"), names())
        }
    }

    @Test
    fun `a copy damaged on its way to the drive is never used`() {
        val result = SafeTagWriter { step, part ->
            if (step == SafeTagWriter.Step.WRITTEN) Files.write(part, Files.readAllBytes(part).also { it[it.size - 200] = (it[it.size - 200] + 1).toByte() })
        }.write(file, change)
        assertTrue("sound" in assertIs<WriteResult.Failed>(result).reason)
        assertContentEquals(original, Files.readAllBytes(file))
        assertEquals(listOf("a.flac"), names())
    }

    @Test
    fun `cancelling leaves the original`() {
        var asked = 0
        assertFailsWith<CancellationException> { SafeTagWriter().write(file, change) { asked++ > 3 } }
        assertContentEquals(original, Files.readAllBytes(file))
        assertEquals(listOf("a.flac"), names())
    }

    @Test
    fun `a read-only file, a missing one and one in use are said to be so`() {
        file.toFile().setWritable(false)
        assertTrue("read-only" in assertIs<WriteResult.Failed>(SafeTagWriter().write(file, change)).reason)
        file.toFile().setWritable(true)
        assertTrue("no longer" in assertIs<WriteResult.Failed>(SafeTagWriter().write(folder.resolve("gone.flac"), change)).reason)
        // As a player that does not share the file for replacing holds it.
        java.io.RandomAccessFile(file.toFile(), "rw").use {
            assertTrue("in use" in assertIs<WriteResult.Failed>(SafeTagWriter().write(file, change)).reason)
        }
        assertContentEquals(original, Files.readAllBytes(file))
        assertEquals(listOf("a.flac"), names())
        assertIs<WriteResult.Done>(SafeTagWriter().write(file, change))
    }

    @Test
    fun `another program's change is not written over`() {
        val result = SafeTagWriter { step, _ -> if (step == SafeTagWriter.Step.CHECKED) Files.write(file, original + 0) }.write(file, change)
        assertTrue("Another program" in assertIs<WriteResult.Failed>(result).reason)
        assertEquals(original.size + 1L, Files.size(file))
    }

    @Test
    fun `the day it was added is kept`() {
        val day = FileTime.fromMillis(1_500_000_000_000)
        Files.setAttribute(file, "creationTime", day)
        assertIs<WriteResult.Done>(SafeTagWriter().write(file, change))
        assertEquals(day, Files.getAttribute(file, "creationTime"))
    }

    @Test
    fun `an original set aside when the drive went is put back`() {
        val aside: Path = folder.resolve(".a.flac${SafeTagWriter.ASIDE}")
        Files.move(file, aside)
        assertEquals(1, SafeTagWriter.recover(folder))
        assertContentEquals(original, Files.readAllBytes(file))

        // Half a new file in its place: the original still wins.
        Files.move(file, aside)
        Files.write(file, original.copyOf(original.size / 3))
        assertEquals(1, SafeTagWriter.recover(folder))
        assertContentEquals(original, Files.readAllBytes(file))

        // The new file is whole: the old one has done its work.
        Files.write(aside, original)
        assertIs<WriteResult.Done>(SafeTagWriter().write(file, change))
        val made = Files.readAllBytes(file)
        assertEquals(0, SafeTagWriter.recover(folder))
        assertContentEquals(made, Files.readAllBytes(file))
        assertEquals(listOf("a.flac"), names())
    }
}
