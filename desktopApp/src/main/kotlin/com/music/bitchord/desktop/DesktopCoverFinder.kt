package com.music.bitchord.desktop

import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Covers for local files that have none, saved in Brio's own cache. The music files are only read. */
internal object DesktopCoverFinder {

    /** Saves the covers already on record for [songs] (downloads made before files carried one). */
    suspend fun keepKnown(songs: List<Song>) = withContext(Dispatchers.IO) {
        songs.filter { it.thumbnailUrl?.startsWith("http") == true }.forEach { song ->
            ensureActive()
            fetch(song.thumbnailUrl)?.let { DesktopLocalArtwork.keep(Path.of(song.localPath!!), it) }
        }
    }

    /**
     * Looks online for the covers [songs] are missing; only when the listener asks. A result counts
     * only as the same recording: title, artist and length together, never a title by itself.
     */
    suspend fun findMissing(songs: List<Song>, progress: (done: Int, total: Int) -> Unit): Int = withContext(Dispatchers.IO) {
        val wanted = songs.filter { it.thumbnailUrl == null && it.localPath != null && canMatch(it) }
        var found = 0
        wanted.forEachIndexed { index, song ->
            ensureActive()
            progress(index, wanted.size)
            val query = DesktopTrackMatcher.queries(song).firstOrNull() ?: return@forEachIndexed
            val answers = DesktopSearchClient.search(query).getOrNull().orEmpty().mapNotNull {
                when (it) {
                    is SearchResult.Track -> it.song
                    is SearchResult.TopTrack -> it.song
                    else -> null
                }
            }
            val match = pick(answers, song) ?: return@forEachIndexed
            if (fetch(match.thumbnailUrl)?.let { DesktopLocalArtwork.keep(Path.of(song.localPath!!), it) } == true) found++
        }
        found
    }

    /** Untagged files have no artist to compare, so nothing found for one could be trusted. */
    internal fun canMatch(song: Song) = song.artist.isNotBlank() && song.artist != UNKNOWN_ARTIST

    internal fun pick(answers: List<Song>, song: Song): Song? = DesktopTrackMatcher.ranked(answers, song)
        .firstOrNull { it.artist.isNotBlank() && it.thumbnailUrl != null && DesktopTrackMatcher.withinSeconds(it, song, 4) }

    private fun fetch(url: String?): ByteArray? = runCatching {
        DesktopDownloadHttp.client.newCall(DesktopDownloadHttp.request(url.artworkAt(800)!!, "Mozilla/5.0", emptyMap())).execute().use {
            if (it.isSuccessful) it.body.bytes() else null
        }
    }.getOrNull()

    private const val UNKNOWN_ARTIST = "On This Computer"
}
