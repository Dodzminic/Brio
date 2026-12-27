package com.music.bitchord.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.session.MediaController
import com.music.bitchord.R
import com.music.bitchord.data.NerdStats
import com.music.bitchord.data.listentogether.ListenTogether
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.NowPlayingLayout
import com.music.bitchord.looks.BrioLooks
import com.music.bitchord.looks.BrioLooksPage
import com.music.bitchord.looks.BrioPlayback
import com.music.bitchord.looks.BrioPlayer
import com.music.bitchord.looks.brioPlayerChosen
import com.music.bitchord.playback.PlayerReads
import com.music.bitchord.playback.replayFromHistory
import com.music.bitchord.playback.toggleShuffle
import com.music.bitchord.ui.components.PillSegmentedControl
import com.music.bitchord.ui.screens.EqualizerPresetPage
import com.music.bitchord.ui.screens.EqualizerScreen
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
        content,
    )
}

/** What a hold on the player opens: the app's own layouts, and beside them Brio's. */
@Composable
fun PlayerLooksPicker(selected: NowPlayingLayout, artwork: Any?, availableHeight: Dp, onDone: () -> Unit) {
    val brio = brioPlayerChosen()
    var page by remember { mutableIntStateOf(if (brio) 1 else 0) }
    Column {
        PillSegmentedControl(
            listOf(
                stringResource(R.string.now_playing_layout), stringResource(com.music.bitchord.looks.R.string.brio_looks),
                stringResource(com.music.bitchord.looks.R.string.brio_sound),
            ),
            page, { page = it }, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp),
        )
        if (page == 0) {
            NowPlayingLayoutPicker(
                selected = selected,
                onApply = { BrioLooks.standard(); AppSettings.setNowPlayingLayout(it); onDone() },
                onDismiss = onDone,
                artwork = artwork,
                availableHeight = availableHeight - 64.dp,
            )
        } else if (page == 1) {
            BrioLooksPage(Modifier.verticalScroll(rememberScrollState()), onOpen = onDone)
        } else {
            // The settings page itself, so there is one equalizer however it is reached.
            var presets by remember { mutableStateOf(false) }
            BackHandler(presets) { presets = false }
            if (presets) EqualizerPresetPage({ presets = false }, PaddingValues(vertical = 12.dp))
            else EqualizerScreen(PaddingValues(vertical = 12.dp)) { presets = true }
        }
    }
}
