package com.music.bitchord.desktop.workspace

import com.music.bitchord.desktop.DesktopDataHome
import com.music.bitchord.desktop.DesktopTrackLog
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/**
 * A short diary on this computer, a line of JSON for each entry, newest last. A line that cannot be
 * read, cut off by a power failure or written by a later Brio, is passed over and the rest stand.
 */
internal class JsonLines<T>(private val file: Path?, private val form: KSerializer<T>, private val most: Int) {
    private val json = Json { ignoreUnknownKeys = true }

    /** Newest first. */
    @Synchronized
    fun read(): List<T> = lines().mapNotNull { runCatching { json.decodeFromString(form, it) }.getOrNull() }.asReversed()

    @Synchronized
    fun add(entry: T) {
        val target = file ?: return
        runCatching {
            Files.createDirectories(target.parent)
            val before = lines()
            // Trimmed a good many at a time, so that most entries are one short write.
            if (before.size >= most + most / 2) write(before.takeLast(most - 1))
            Files.writeString(target, json.encodeToString(form, entry) + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND)
        }.onFailure { DesktopTrackLog.log("diary: ${target.fileName} was not written: ${it.javaClass.simpleName}") }
    }

    @Synchronized
    fun keep(wanted: (T) -> Boolean) {
        runCatching { write(lines().filter { line -> runCatching { wanted(json.decodeFromString(form, line)) }.getOrDefault(true) }) }
    }

    @Synchronized
    fun clear() { runCatching { file?.let(Files::deleteIfExists) } }

    private fun lines(): List<String> = runCatching { file?.takeIf(Files::exists)?.let(Files::readAllLines) }.getOrNull().orEmpty().filter(String::isNotBlank)

    private fun write(lines: List<String>) {
        val target = file ?: return
        val part = target.resolveSibling("${target.fileName}.part")
        Files.write(part, lines)
        Files.move(part, target, StandardCopyOption.REPLACE_EXISTING)
    }

    companion object {
        /** Where Brio keeps what it remembers of itself, beside its log. */
        fun place(name: String): Path? = runCatching {
            val state = System.getenv("XDG_STATE_HOME")?.takeIf(String::isNotBlank) ?: "${System.getProperty("user.home")}/.local/state"
            Path.of(state, DesktopDataHome.FOLDER, name)
        }.getOrNull()
    }
}
