package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.metadata.AudioContainer
import com.music.bitchord.desktop.metadata.KnownSongs
import com.music.bitchord.desktop.metadata.MetadataSettings
import com.music.bitchord.desktop.metadata.MusicCatalogue
import com.music.bitchord.desktop.metadata.Outcome
import com.music.bitchord.desktop.metadata.RepairOptions
import com.music.bitchord.desktop.metadata.RepairPlanner
import com.music.bitchord.desktop.metadata.RepairRunner
import com.music.bitchord.desktop.metadata.SafeTagWriter
import com.music.bitchord.desktop.metadata.TrackFile
import com.music.bitchord.desktop.metadata.opusToOgg
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

/**
 * Makes a finished download complete in itself: its name, album, cover and the rest go inside the
 * file, so it is the same song on a USB stick in a car as it is in Brio. The sound is not touched,
 * and a song whose tags could not be written is still a song: it is kept, and tried again later.
 */
internal object DesktopDownloadTags {
    private const val KEY_AGAIN = "metadata_try_again"
    private const val MOST_AGAIN = 200
    private val again = Mutex()

    /** Finishes [file], still under its temporary name, and gives back the ending it should have. */
    suspend fun finish(file: Path, extension: String, song: Song, settings: MetadataSettings = MetadataSettings(), catalogue: MusicCatalogue = MusicCatalogue(settings.network)): Finished =
        withContext(Dispatchers.IO) {
            var container = runCatching { AudioContainer.of(file) }.getOrDefault(AudioContainer.UNKNOWN)
            val wanted = settings.embedTags || settings.embedCover
            if (container == AudioContainer.WEBM && wanted) {
                // A WebM cannot hold a cover. The same Opus sound, packet for packet, can sit in an Ogg file, which can.
                val ogg = file.resolveSibling("${file.fileName}${SafeTagWriter.PART}")
                try {
                    if (opusToOgg(file, ogg)) {
                        Files.move(ogg, file, StandardCopyOption.REPLACE_EXISTING)
                        container = AudioContainer.OGG
                    }
                } catch (failure: Exception) {
                    DesktopTrackLog.log("download: '${song.title}' stays a WebM: ${failure.message}")
                } finally {
                    Files.deleteIfExists(ogg)
                }
            }
            // The source's word for what it sent is not always what came.
            val ending = when (container) {
                AudioContainer.FLAC -> "flac"
                AudioContainer.MP3 -> "mp3"
                AudioContainer.MP4 -> "m4a"
                AudioContainer.OGG -> extension.takeIf { it == "opus" } ?: "ogg"
                AudioContainer.WAV -> "wav"
                AudioContainer.WEBM -> "webm"
                else -> extension
            }
            val whole = !wanted || try {
                tag(file, song, settings, catalogue)
            } catch (stop: CancellationException) {
                throw stop
            } catch (failure: Exception) {
                DesktopTrackLog.log("download: no tags for '${song.title}': ${failure.message}")
                false
            }
            Finished(ending, whole)
        }

    class Finished(val extension: String, /** Everything that could be asked for went in. */ val whole: Boolean)

    private suspend fun tag(file: Path, song: Song, settings: MetadataSettings, catalogue: MusicCatalogue): Boolean {
        val options = RepairOptions(settings.profile, settings.network, settings.preserve, embedTags = settings.embedTags, embedCover = settings.embedCover)
        val about = TrackFile.read(file)
        if (about.limit != null) {
            DesktopTrackLog.log("download: '${song.title}' has no room for tags: ${about.limit}")
            return true
        }
        val plan = RepairPlanner(KnownSongs(listOf(song.copy(localPath = file.toString()))), catalogue, options).plan(listOf(about)).single()
        if (!plan.hasWork) return !(settings.embedCover && about.wantsArtwork && !song.thumbnailUrl.isNullOrBlank())
        val result = RepairRunner(options, catalogue).run(listOf(plan)).single()
        DesktopTrackLog.log("download: '${song.title}': ${result.note}")
        return result.outcome != Outcome.FAILED && (result.coverChanged || !settings.embedCover || !about.wantsArtwork || song.thumbnailUrl.isNullOrBlank())
    }

    /** Remembers [file] as one to complete another time. */
    fun later(file: Path) = remember { listOf(file.toString()) + it }

    @Synchronized
    private fun remember(change: (List<String>) -> List<String>) {
        val store = DesktopPersistence()
        store.saveString(KEY_AGAIN, change(store.string(KEY_AGAIN).lines().filter(String::isNotBlank)).distinct().take(MOST_AGAIN).joinToString("\n"))
    }

    /** Completes what an earlier download had to leave out. Returns the files that changed. */
    suspend fun tryAgain(records: List<Song>): List<Path> = withContext(Dispatchers.IO) {
        if (!again.tryLock()) return@withContext emptyList()
        try {
            val settings = MetadataSettings()
            val waiting = DesktopPersistence().string(KEY_AGAIN).lines().filter(String::isNotBlank)
            if (waiting.isEmpty()) return@withContext emptyList()
            val by = records.filter { it.localPath != null }.associateBy { it.localPath!!.lowercase() }
            val catalogue = MusicCatalogue(settings.network)
            waiting.mapNotNull { name ->
                val file = Path.of(name)
                val song = by[name.lowercase()]
                if (song == null) { remember { it - name }; return@mapNotNull null }
                if (!Files.isRegularFile(file)) return@mapNotNull null
                val before = Files.getLastModifiedTime(file)
                val done = runCatching { tag(file, song, settings, catalogue) }.onFailure { if (it is CancellationException) throw it }.getOrDefault(false)
                if (done) remember { it - name }
                file.takeIf { Files.getLastModifiedTime(it) != before }
            }
        } finally {
            again.unlock()
        }
    }
}
