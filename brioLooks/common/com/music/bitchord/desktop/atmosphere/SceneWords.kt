package com.music.bitchord.desktop.atmosphere

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.desktop.HardwarePlayerArgs
import com.music.bitchord.ui.player.rememberLyricsPosition

/** The song's words for the scene. [lines] is null while they are looked for, and empty when there are none with times. */
internal class SongWords(val lines: List<LyricLine>?, val under: List<LyricLine>?)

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
