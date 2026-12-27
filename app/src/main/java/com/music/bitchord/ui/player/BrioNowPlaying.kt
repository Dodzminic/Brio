package com.music.bitchord.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.media3.session.MediaController
import com.music.bitchord.data.NerdStats
import com.music.bitchord.data.listentogether.ListenTogether
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.looks.BrioLooks
import com.music.bitchord.looks.BrioPlayback
import com.music.bitchord.looks.BrioPlayer
import com.music.bitchord.playback.PlayerReads
import com.music.bitchord.playback.replayFromHistory
import com.music.bitchord.playback.toggleShuffle
import kotlinx.coroutines.launch

/** The player in Brio's looks. Everything a machine or Atmosphere does goes through the same controller, and a party's host-only rule holds there too. */
@Composable
fun BrioNowPlaying(
    song: Song,
    player: PlayerReads,
    controller: MediaController?,
    isLoading: Boolean,
    shuffle: Boolean,
    liked: Boolean,
    lyrics: List<LyricLine>?,
    lyricsUnavailable: Boolean,
    onPlayPause: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenMenu: () -> Unit,
    onHostOnly: () -> Unit,
    links: PlayerLinks,
    onStudio: () -> Unit,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    // Measured by the decoder, and blank until it has: a machine's display says nothing it does not know.
    LaunchedEffect(Unit) {
        NerdStats.current.collect { now -> BrioLooks.display(now?.run { container ?: mimeType?.replace("audio/raw", "pcm_") }, now?.sampleRateHz, now?.channels) }
    }
    fun drive(act: MediaController.() -> Unit) {
        if (ListenTogether.state.value.controlsLocked) onHostOnly() else controller?.act()
    }
    BrioPlayer(
        BrioPlayback(
            song = song, queue = player.queue, queueIndex = player.queueIndex, isPlaying = player.isPlaying, isLoading = isLoading,
            position = player.position, durationMs = player.durationMs, liked = liked, shuffle = shuffle, repeatMode = player.repeatMode,
            hasPrevious = player.hasPrevious, hasNext = player.hasNext, lyrics = lyrics, lyricsUnavailable = lyricsUnavailable,
            onPlayPause = onPlayPause,
            onPrevious = { drive { seekToPrevious() } },
            onNext = { drive { seekToNextMediaItem() } },
            onSeek = { to -> drive { seekTo(if (duration > 0) to.coerceIn(0L, (duration - 1_000L).coerceAtLeast(0L)) else to.coerceAtLeast(0L)) } },
            onToggleLike = onToggleLike,
            onToggleShuffle = { drive { toggleShuffle() } },
            onSetRepeat = { mode -> drive { AppSettings.setRepeatMode(mode); repeatMode = mode } },
            onJumpTo = { index ->
                drive {
                    val before = player.queue.getOrNull(index)?.takeIf { index < currentMediaItemIndex }
                    if (before == null) { seekTo(index, 0L); play() } else scope.launch { if (!replayFromHistory(index, before)) seekTo(index, 0L) }
                }
            },
            onOpenMenu = onOpenMenu,
        ),
        links,
        onStudio,
        content,
    )
}
