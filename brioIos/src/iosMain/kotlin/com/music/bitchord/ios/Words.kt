package com.music.bitchord.ios

import com.music.bitchord.data.lyrics.LrcLib
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.lyrics.parseTimedLyrics
import com.music.bitchord.data.lyrics.plainLyricLines
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.slowWork
import com.music.bitchord.ui.LyricsProviderState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A song's words: the listener's own first, then LRCLIB's where that is allowed. Their times are used as they come. */
internal object Words {
    /** [lines] null and not [over]: still looked for. */
    class View(val song: String? = null, val lines: List<LyricLine>? = null, val source: LyricsSource? = null, val over: Boolean = false, val online: LyricsProviderState = LyricsProviderState.NOT_FETCHED)

    val view = MutableStateFlow(View())
    private var job: Job? = null

    fun start() {
        Player.main.launch {
            combine(Player.now.map { it.song }.distinctUntilChanged { a, b -> a?.videoId == b?.videoId }, Settings.online.flow) { song, online -> song to online }.collect { (song, online) -> look(song, online) }
        }
    }
    fun again() = look(Player.now.value.song, true)

    private fun look(song: Song?, online: Boolean) {
        job?.cancel()
        view.value = View(song?.videoId)
        if (song == null) return
        job = Player.main.launch {
            val own = withContext(slowWork) { if (song.videoId.startsWith(LocalFiles.OWN)) runCatching { LocalFiles.words(song.videoId.removePrefix(LocalFiles.OWN)) }.getOrNull() else null }
                ?.let { parseTimedLyrics(it) ?: plainLyricLines(it) }
            if (!own.isNullOrEmpty()) { view.value = View(song.videoId, own, over = true); return@launch }
            if (!online || song.title.isBlank() || song.artist.isBlank()) { view.value = View(song.videoId, over = true, online = LyricsProviderState.UNAVAILABLE); return@launch }
            view.value = View(song.videoId, online = LyricsProviderState.FETCHING)
            val found = LrcLib.lyrics(song.title, song.artist, song.durationMillis(), song.albumName)?.takeIf { it.isNotEmpty() }
            view.value = View(song.videoId, found, LyricsSource.LRCLIB.takeIf { found != null }, true, if (found != null) LyricsProviderState.FOUND else LyricsProviderState.NOT_FOUND)
        }
    }
}
