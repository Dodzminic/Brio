package com.music.bitchord.desktop.atmosphere

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.desktop.DesktopLyricsClient
import com.music.bitchord.desktop.DesktopLyricsMemory
import com.music.bitchord.desktop.DesktopPlayerHost
import com.music.bitchord.desktop.DesktopTranslationSetting
import com.music.bitchord.desktop.HardwarePlayerArgs
import com.music.bitchord.ui.player.LyricsRomanizationResult
import com.music.bitchord.ui.player.LyricsTranslationResult
import kotlinx.coroutines.delay

private val NO_WORDS = SongWords(emptyList(), null)

/** The lyrics Brio already found for this song, with their translation when one is wanted. */
@Composable
internal fun rememberSongWords(args: HardwarePlayerArgs?, wanted: Boolean, beneath: WordsUnder): SongWords {
    val id = args?.song?.videoId
    val given = args?.lyrics
    // Brio's own window looks them up, but it sleeps while it is minimized: then the scene asks the same providers itself.
    var asked by remember(id) { mutableStateOf<List<LyricLine>?>(null) }
    val missing = wanted && args != null && given == null && !args.lyricsUnavailable
    if (missing) LaunchedEffect(id, args!!.durationMs > 0) {
        if (args.durationMs <= 0) return@LaunchedEffect
        delay(4_000)
        asked = DesktopLyricsClient.lookup(args.song, args.durationMs, only = DesktopLyricsMemory.chosen(args.song.videoId)).getOrNull()?.lines.orEmpty()
    }
    val lines = if (!wanted || args == null) null else (given ?: asked ?: emptyList<LyricLine>().takeIf { args.lyricsUnavailable })
    val timed = remember(lines) { lines?.let { all -> if (all.any { it.timeMs > 0 }) all.sortedBy { it.timeMs } else emptyList() } }
    val language by DesktopTranslationSetting.language.collectAsState()
    val under by produceState<List<LyricLine>?>(null, id, timed, beneath, language) {
        value = null
        if (id == null || timed.isNullOrEmpty() || beneath == WordsUnder.NONE) return@produceState
        val into = DesktopTranslationSetting.resolved().ifBlank { "en" }
        value = when (beneath) {
            WordsUnder.TRANSLATION -> (DesktopPlayerHost.translateLyrics(id, timed, into) as? LyricsTranslationResult.Translated)?.lines
            else -> (DesktopPlayerHost.romanizeLyrics(id, timed, into) as? LyricsRomanizationResult.Romanized)?.lines
        }
    }
    if (!wanted || args == null) return NO_WORDS
    return remember(timed, under) { SongWords(timed, under) }
}

/** Said only where the words are all there is to see. */
@Composable
internal fun NoWords(looking: Boolean, modifier: Modifier) = Box(modifier.fillMaxSize(), Alignment.Center) {
    Text(if (looking) "Looking for lyrics…" else "No synced lyrics for this song", color = Color(0x99EDE8E1), style = MaterialTheme.typography.titleLarge)
}
