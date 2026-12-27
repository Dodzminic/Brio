package com.music.bitchord.desktop.atmosphere

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.lerp
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.desktop.DesktopLyricsClient
import com.music.bitchord.desktop.DesktopLyricsMemory
import com.music.bitchord.desktop.DesktopPlayerHost
import com.music.bitchord.desktop.DesktopTranslationSetting
import com.music.bitchord.desktop.HardwarePlayerArgs
import com.music.bitchord.ui.player.LyricsRomanizationResult
import com.music.bitchord.ui.player.LyricsTranslationResult
import com.music.bitchord.ui.player.rememberLyricsPosition
import kotlinx.coroutines.delay

/** The song's words for the scene. [lines] is null while they are looked for, and empty when there are none with times. */
internal class SongWords(val lines: List<LyricLine>?, val under: List<LyricLine>?)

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

/** The words on the scene's own clock. */
@Composable
internal fun SceneWords(args: HardwarePlayerArgs, words: SongWords, look: WordsLook, colors: List<Int>, calm: Boolean, modifier: Modifier, letters: Float, alone: Boolean, melt: Boolean, energy: () -> Float, beat: () -> Float) {
    val lines = words.lines
    val playing = args.isPlaying && !args.isLoading
    val clock = rememberLyricsPosition(args.song.videoId, args.position, playing, active = !lines.isNullOrEmpty())
    // From one song's color to the next as slowly as the light behind them.
    val spec = tween<Color>(if (melt && !calm) 1_800 else 0)
    val highlight by animateColorAsState(wordsColor(look, colors), spec, label = "highlight")
    val second by animateColorAsState(secondColor(colors), spec, label = "second")
    if (!lines.isNullOrEmpty()) LyricStage(lines, words.under, clock, playing, look, highlight, calm, modifier, letters, alone, energy, second, beat)
}

/** Said only where the words are all there is to see. */
@Composable
internal fun NoWords(looking: Boolean, modifier: Modifier) = Box(modifier.fillMaxSize(), Alignment.Center) {
    Text(if (looking) "Looking for lyrics…" else "No synced lyrics for this song", color = Color(0x99EDE8E1), style = MaterialTheme.typography.titleLarge)
}

/** The chosen color, or a light touch of the scene's own: words are read first and looked at second. */
internal fun wordsColor(look: WordsLook, colors: List<Int>): Color =
    if (look.highlight != 0) Color(look.highlight) else {
        val lead = Color(colors.firstOrNull() ?: 0xFFEDE8E1.toInt())
        val top = maxOf(lead.red, lead.green, lead.blue, 0.05f)
        lerp(Color(0xFFFFFBF5), Color(lead.red / top, lead.green / top, lead.blue / top), 0.34f)
    }

/** The scene's second color, strong enough for a thin line. */
internal fun secondColor(colors: List<Int>): Color = Color(colors.getOrNull(1) ?: 0xFF7D776F.toInt()).let { val top = maxOf(it.red, it.green, it.blue, 0.05f); if (top >= 0.55f) it else Color(it.red / top * 0.55f, it.green / top * 0.55f, it.blue / top * 0.55f) }

/** Whether somebody is singing at [now], as far as the lyrics know. */
internal fun singingAt(lines: List<LyricLine>?, now: Long): Boolean {
    if (lines.isNullOrEmpty()) return true
    val at = lineAt(lines, now + 500)
    return at >= 0 && !lines[at].isGap && now < endOf(lines, at) + 2_500
}
