package com.music.bitchord.data

import android.util.Log
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.io.File

/**
 * What was played on this device, newest first, for the History page without an account.
 * One line is added for each play, as on the PC.
 */
object PlayedHere {
    private const val KEEP = 500
    private val json = Json { ignoreUnknownKeys = true }
    // One at a time, so that a play and a clearing keep their order.
    private val scope = CoroutineScope(Dispatchers.IO.limitedParallelism(1))

    @Volatile private var file: File? = null

    fun init(dir: File) { file = File(dir, "played-here.jsonl") }

    fun add(song: Song) { scope.launch { write(song) } }

    @Synchronized
    internal fun write(song: Song) {
        val target = file ?: return
        runCatching {
            target.appendText(json.encodeToString(Song.serializer(), song) + "\n")
            val all = target.readLines()
            if (all.size > KEEP * 2) {
                val part = File(target.path + ".part")
                part.writeText(all.takeLast(KEEP).joinToString("\n", postfix = "\n"))
                check(part.renameTo(target)) { "could not shorten" }
            }
        }.onFailure { Log.w("PlayedHere", "a play was not noted: ${it.javaClass.simpleName}") }
    }

    /** Each song once, at its latest play. Call off the UI thread. */
    @Synchronized
    fun load(): List<Song> = file?.takeIf(File::isFile)?.let { runCatching { it.readLines() }.getOrNull() }.orEmpty()
        .asReversed().take(KEEP)
        .mapNotNull { runCatching { json.decodeFromString(Song.serializer(), it) }.getOrNull() }
        .distinctBy(Song::videoId)

    fun clear() { scope.launch { erase() } }

    @Synchronized
    internal fun erase() { file?.delete() }
}
