package com.music.bitchord.desktop

import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext

/** Covers for local files that have none, saved in Brio's own cache. The music files are only read. */
internal object DesktopCoverFinder {

    private val keeping = AtomicReference<Job?>()

    /**
     * Saves the covers already on record for [songs] (downloads made before files carried one). Every
     * scan starts this, so a new pass ends the one before it, and no cover is fetched twice.
     */
    suspend fun keepKnown(songs: List<Song>, fetch: (String?) -> ByteArray? = ::fetch) = withContext(Dispatchers.IO) {
        keeping.getAndSet(coroutineContext.job)?.cancelAndJoin()
        songs.filter { it.thumbnailUrl?.startsWith("http") == true }.forEach { song ->
            ensureActive()
            val file = Path.of(song.localPath!!)
            if (DesktopLocalArtwork.saved(file) == null) fetch(song.thumbnailUrl)?.let { DesktopLocalArtwork.keep(file, it) }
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
