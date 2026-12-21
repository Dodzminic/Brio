package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
import kotlinx.coroutines.CancellationException
import java.util.concurrent.ConcurrentHashMap

/**
 * Better copies found before their song is played, so it starts on one instead of changing to it.
 *
 * Android's lossless look-ahead: it runs whatever the crossfade setting, and it is the only way a
 * listener on WASAPI Exclusive, where a playing song never changes copy, hears the better one.
 */
internal object DesktopUpgradeAhead {
    /** How many songs ahead are looked up; Android's number. */
    const val SONGS = 3

    /** Left to the song that has just started, which needs the connection more. */
    const val START_DELAY_MS = 8_000L

    /** Looked up again when older than this, so the address is still good when the song comes up. */
    private const val REFRESH_MS = 10 * 60_000L

    // shortcut: an address found more than this long ago is dropped, so the song after an hour-long
    // mix starts the ordinary way; refresh on a timer if anyone notices.
    private const val KEEP_MS = 25 * 60_000L

    private class Found(val stream: DesktopStream, val quality: String?, val at: Long)

    private val found = ConcurrentHashMap<String, Found>()

    private fun now() = System.nanoTime() / 1_000_000

    fun remember(song: Song, stream: DesktopStream, quality: String?) {
        found.values.removeIf { now() - it.at > KEEP_MS }
        found[song.videoId] = Found(stream, quality, now())
    }

    /** For a copy that would not open, or turned out to be another recording. */
    fun forget(song: Song) {
        found.remove(song.videoId)
    }

    /** The copy found for [song], while its source is still switched on and it is recent enough. */
    fun find(
        song: Song,
        quality: String?,
        usable: (Song, DesktopStream, String?) -> Boolean = DesktopSourceRegistry::usable,
    ): DesktopStream? = found[song.videoId]
        ?.takeIf { it.quality == quality && now() - it.at <= KEEP_MS && usable(song, it.stream, quality) }
        ?.stream

    /** Looks [songs] up in turn, nearest first. */
    suspend fun prepare(
        songs: List<Song>,
        quality: String?,
        lookup: suspend (Song, String?) -> DesktopStream? = DesktopSourceRegistry::lookAhead,
    ) {
        for (song in songs) {
            if (song.videoId.startsWith("local:") || DesktopDownloadManager.isSaved(song)) continue
            if (found[song.videoId]?.let { it.quality == quality && now() - it.at < REFRESH_MS } == true) continue
            val stream = try {
                lookup(song, quality)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                DesktopTrackLog.log("look-ahead for '${song.title}' failed: ${failure.message}")
                null
            } ?: continue
            DesktopTrackLog.log(
                "found ${stream.format.summary.ifBlank { "a better copy" }} of '${song.title}' ahead, " +
                    "from ${DesktopMusicSources.sourceNameFor(stream)}",
            )
            remember(song, stream, quality)
        }
    }
}
