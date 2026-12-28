package com.music.bitchord.ios

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.LyricsProviderState
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.looks.BrioPlayback
import com.music.bitchord.looks.BrioPlayer
import com.music.bitchord.ui.player.PlayerLinks
import com.music.bitchord.looks.StudioRoom
import com.music.bitchord.looks.brioLayout
import com.music.bitchord.ui.player.NowPlayingScreen
import com.music.bitchord.ui.player.PlayerBackHandler
import com.music.bitchord.ui.player.QueueBulkAction
import com.music.bitchord.ui.player.RepeatModes
import com.music.bitchord.ui.theme.StatusBarIcons

/** The shared player, with everything it needs to know and what each key does here. */
@Composable
internal fun PlayerPage(now: Now, width: Dp, height: Dp) {
    val song = now.song ?: return
    val words by Words.view.collectAsState()
    val liked by Shelf.favorites.collectAsState()
    val own by Settings.layout.flow.collectAsState()
    val likes = liked.any { it.videoId == song.videoId }
    val lines = words.lines.takeIf { words.song == song.videoId }
    val nowhere = words.song == song.videoId && words.over && lines.isNullOrEmpty()
    val close = { Go.player = false }
    PlayerBackHandler(true, close)
    StatusBarIcons(dark = false)
    DisposableEffect(Unit) { Player.watched(true); onDispose { Player.watched(false) } }
    val links = remember { PlayerLinks({ Go.album(it) }, { it, _ -> Go.artist(it) }, quality = { Go.pipeline = true }, output = Outputs::choose) }
    val menu = { Go.menu = About(listOf(song), playing = true) }
    val studio = { Go.studio = StudioRoom.PLAYERS }
    val repeat = { Player.setRepeat(when (now.repeat) { RepeatModes.OFF -> RepeatModes.ALL; RepeatModes.ALL -> RepeatModes.ONE; else -> RepeatModes.OFF }) }

    BrioPlayer(
        BrioPlayback(
            song = song, queue = now.queue, queueIndex = now.index, isPlaying = now.playing, isLoading = now.loading, position = Player.position, durationMs = now.durationMs, liked = likes, shuffle = now.shuffle,
            repeatMode = now.repeat, hasPrevious = now.hasPrevious, hasNext = now.hasNext, lyrics = lines, lyricsUnavailable = nowhere, onPlayPause = Player::toggle, onPrevious = Player::previous, onNext = Player::next,
            onSeek = Player::seek, onToggleLike = { Shelf.like(song) }, onToggleShuffle = { Player.setShuffle(!now.shuffle) }, onSetRepeat = Player::setRepeat, onJumpTo = Player::jump, onOpenMenu = menu,
        ),
        links, studio,
    ) {
        // Pulled down it goes away; whatever scrolls or slides inside takes its own touches first.
        var pulled by remember { mutableFloatStateOf(0f) }
        Box(Modifier.fillMaxSize().graphicsLayer { translationY = pulled }.pointerInput(Unit) {
            detectVerticalDragGestures(onDragEnd = { if (pulled > 110.dp.toPx()) close(); pulled = 0f }, onDragCancel = { pulled = 0f }) { change, by -> pulled = (pulled + by).coerceAtLeast(0f); if (pulled > 0f) change.consume() }
        }) {
            NowPlayingScreen(
                song = song, isPlaying = now.playing, isLoading = now.loading, position = Player.position, durationMs = now.durationMs, audioVersionSwitching = false, qualityUpgraded = false, queue = now.queue, queueIndex = now.index,
                hasPrevious = now.hasPrevious, hasNext = now.hasNext, repeatMode = now.repeat, shuffleEnabled = now.shuffle, autoplayEnabled = false,
                // Favorites are kept on the device and need no account, so the heart is always there.
                signedIn = true, accountName = null, likeStatus = if (likes) LikeStatus.LIKE else LikeStatus.INDIFFERENT, onToggleLike = { Shelf.like(song) },
                onPlayPause = Player::toggle, onNext = Player::next, onPrevious = Player::previous, previousRestarts = { Player.at > 3_000 }, currentPlaybackSong = { Player.now.value.song },
                onBlockedControl = { Player.message.value = "Only the host can control this party." }, onSeek = Player::seek, onSeekFraction = { Player.seek((Player.now.value.durationMs * it).toLong()) },
                onToggleShuffle = { Player.setShuffle(!now.shuffle) }, onCycleRepeat = repeat, onToggleAutoplay = {}, onJumpTo = Player::jump, onRemoveFromQueue = Player::remove, onMoveInQueue = Player::move, onClearQueue = Player::clear,
                onQueueSongMenu = { _, one -> Go.menu = About(listOf(one)) },
                onQueueBulkAction = { all, what -> (what == QueueBulkAction.PLAYLIST).also { if (it) Go.adding = all } },
                onQueueRemoveEntries = { all -> Player.remove(all.mapNotNull { it.queueEntryId }.toSet()) }, onQueueAddAllToPlaylist = { Go.adding = it },
                onOpenMenu = menu, onOpenAlbum = { Go.album(song)?.invoke() }, onOpenArtist = { _, _ -> Go.artist(song)?.invoke() }, onOpenPlaybackSource = close, onListenTogether = { Go.open(Page.Party) },
                lyrics = lines, lyricsSource = words.source, lyricsProviderStates = mapOf(LyricsSource.LRCLIB to if (words.song == song.videoId) words.online else LyricsProviderState.NOT_FETCHED),
                onSelectLyricsProvider = { Words.again() }, lyricsUnavailable = nowhere, lyricsOffsetOpen = Go.offset, onDismissLyricsOffset = { Go.offset = false },
                windowWidth = width, windowHeight = height, menuOpen = { Go.menu != null }, layout = brioLayout(own), wantsPlayback = Player.isPlaying,
            )
            Box(Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)).size(72.dp, 28.dp).clip(CircleShape).clickable(onClickLabel = "Close the player", onClick = close).testTag("close-player"), Alignment.Center) {
                Box(Modifier.size(36.dp, 5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.45f)))
            }
        }
    }
}
