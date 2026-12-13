package com.music.bitchord.desktop

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class DesktopFileDropTest {
    @Test
    fun droppedFilesAndFoldersBecomeAQueue() {
        val root = Files.createTempDirectory("rechord-drop")
        val folder = Files.createDirectories(root.resolve("Album"))
        Files.writeString(folder.resolve("02 - Second.mp3"), "x")
        Files.writeString(folder.resolve("01 - First.flac"), "x")
        Files.writeString(folder.resolve("cover.jpg"), "x")
        val single = Files.writeString(root.resolve("Artist - Single.m4a"), "x")
        val notes = Files.writeString(root.resolve("notes.txt"), "x")

        val songs = DesktopLocalMusic.songsFrom(listOf(single, folder, notes))

        assertEquals(listOf("Single", "First", "Second"), songs.map { it.title })
        assertEquals("Artist", songs.first().artist)
    }
}
