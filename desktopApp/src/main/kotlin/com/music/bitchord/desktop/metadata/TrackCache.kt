package com.music.bitchord.desktop.metadata

import com.music.bitchord.desktop.DesktopDataHome
import com.music.bitchord.desktop.DesktopTrackLog
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private class SavedTrack(
    val path: String, val size: Long, val modified: Long, val container: String, val fields: Map<TagField, String>, val cover: CoverInfo?,
    val seconds: Int?, val issues: Set<Issue>, val limit: String?, val sound: SoundFacts, val lyrics: LyricsKind,
)

/** What files were found to hold, kept between launches so that only new and changed ones are opened again. */
internal class TrackCache(private val file: Path? = place()) {
    private val json = Json { ignoreUnknownKeys = true }

    fun load(into: ConcurrentHashMap<Path, TrackFile>) {
        runCatching {
            if (file == null || !Files.isRegularFile(file)) return
            Files.newBufferedReader(file).useLines { lines ->
                val all = lines.iterator()
                // Read by other rules, it would say what this Brio no longer means.
                if (!all.hasNext() || all.next() != RULES) return
                all.forEach { line ->
                    runCatching {
                        val it = json.decodeFromString(SavedTrack.serializer(), line)
                        val path = Path.of(it.path)
                        into.putIfAbsent(path, TrackFile(path, it.size, it.modified, AudioContainer.valueOf(it.container), it.fields, it.cover, it.seconds, it.issues, it.limit, it.sound, it.lyrics))
                    }
                }
            }
        }.onFailure { DesktopTrackLog.log("metadata: saved file details were not read: ${it.message}") }
    }

    @Synchronized
    fun save(files: Collection<TrackFile>) {
        val target = file ?: return
        runCatching {
            Files.createDirectories(target.parent)
            val part = target.resolveSibling("${target.fileName}.part")
            Files.newBufferedWriter(part).use { out ->
                out.write(RULES); out.newLine()
                files.asSequence().filterNot { it.unread }.take(MOST).forEach {
                    out.write(json.encodeToString(SavedTrack.serializer(), SavedTrack(it.path.toString(), it.size, it.modified, it.container.name, it.fields, it.cover, it.seconds, it.issues, it.limit, it.sound, it.lyrics)))
                    out.newLine()
                }
            }
            Files.move(part, target, StandardCopyOption.REPLACE_EXISTING)
        }.onFailure { DesktopTrackLog.log("metadata: file details were not saved: ${it.message}") }
    }

    private companion object {
        const val RULES = "brio-files-1"
        const val MOST = 60_000
        fun place(): Path? = runCatching {
            val cache = System.getenv("XDG_CACHE_HOME")?.takeIf(String::isNotBlank) ?: "${System.getProperty("user.home")}/.cache"
            Path.of(cache, DesktopDataHome.FOLDER, "metadata-files.jsonl")
        }.getOrNull()
    }
}
