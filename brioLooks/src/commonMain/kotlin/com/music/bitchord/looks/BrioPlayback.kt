package com.music.bitchord.looks

import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.PlaybackPosition

/** What plays and what drives it, as the app's player has it. The repeat modes are Media3's: 0 off, 1 one, 2 all. */
class BrioPlayback(
    val song: Song,
    val queue: List<Song>,
    val queueIndex: Int,
    val isPlaying: Boolean,
    val isLoading: Boolean,
    val position: PlaybackPosition,
    val durationMs: Long,
    val liked: Boolean,
    val shuffle: Boolean,
    val repeatMode: Int,
    val hasPrevious: Boolean,
    val hasNext: Boolean,
    val lyrics: List<LyricLine>?,
    val lyricsUnavailable: Boolean,
    val onPlayPause: () -> Unit,
    val onPrevious: () -> Unit,
    val onNext: () -> Unit,
    val onSeek: (Long) -> Unit,
    val onToggleLike: () -> Unit,
    val onToggleShuffle: () -> Unit,
    val onSetRepeat: (Int) -> Unit,
    val onJumpTo: (Int) -> Unit,
    val onOpenMenu: () -> Unit,
)
