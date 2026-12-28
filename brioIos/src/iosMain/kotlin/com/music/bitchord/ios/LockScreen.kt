@file:OptIn(ExperimentalForeignApi::class)

package com.music.bitchord.ios

import com.music.bitchord.data.model.Song
import com.music.bitchord.looks.PhoneFiles
import com.music.bitchord.slowWork
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.MediaPlayer.MPChangePlaybackPositionCommandEvent
import platform.MediaPlayer.MPMediaItemArtwork
import platform.MediaPlayer.MPMediaItemPropertyAlbumTitle
import platform.MediaPlayer.MPMediaItemPropertyArtist
import platform.MediaPlayer.MPMediaItemPropertyArtwork
import platform.MediaPlayer.MPMediaItemPropertyPlaybackDuration
import platform.MediaPlayer.MPMediaItemPropertyTitle
import platform.MediaPlayer.MPNowPlayingInfoCenter
import platform.MediaPlayer.MPNowPlayingInfoPropertyElapsedPlaybackTime
import platform.MediaPlayer.MPNowPlayingInfoPropertyPlaybackRate
import platform.MediaPlayer.MPRemoteCommand
import platform.MediaPlayer.MPRemoteCommandCenter
import platform.MediaPlayer.MPRemoteCommandHandlerStatusSuccess
import platform.UIKit.UIImage

/** What the lock screen, Control Center and headphones show and ask. */
internal class LockScreen(private val main: CoroutineScope, play: () -> Unit, pause: () -> Unit, toggle: () -> Unit, next: () -> Unit, previous: () -> Unit, seek: (Long) -> Unit) {
    private var cover: Pair<String?, MPMediaItemArtwork?> = null to null
    private var last: () -> Unit = {}

    init {
        val keys = MPRemoteCommandCenter.sharedCommandCenter()
        fun MPRemoteCommand.does(act: () -> Unit) { addTargetWithHandler { act(); MPRemoteCommandHandlerStatusSuccess } }
        keys.playCommand.does(play)
        keys.pauseCommand.does(pause)
        keys.togglePlayPauseCommand.does(toggle)
        keys.nextTrackCommand.does(next)
        keys.previousTrackCommand.does(previous)
        keys.changePlaybackPositionCommand.addTargetWithHandler {
            (it as? MPChangePlaybackPositionCommandEvent)?.let { to -> seek((to.positionTime * 1000).toLong()) }
            MPRemoteCommandHandlerStatusSuccess
        }
    }

    fun show(song: Song?, durationMs: Long, positionMs: Long, moving: Boolean) {
        if (song == null) { MPNowPlayingInfoCenter.defaultCenter().nowPlayingInfo = null; return }
        val name = song.thumbnailUrl
        last = { show(song, durationMs, positionMs, moving) }
        if (cover.first != name) {
            cover = name to null
            if (name != null) main.launch {
                val image = withContext(slowWork) { Covers.bytes(name)?.let { UIImage.imageWithData(PhoneFiles.data(it)) } } ?: return@launch
                if (cover.first == name) { cover = name to MPMediaItemArtwork(boundsSize = image.size) { image }; last() }
            }
        }
        MPNowPlayingInfoCenter.defaultCenter().nowPlayingInfo = buildMap<Any?, Any?> {
            put(MPMediaItemPropertyTitle, song.title)
            put(MPMediaItemPropertyArtist, song.artist)
            song.albumName?.let { put(MPMediaItemPropertyAlbumTitle, it) }
            put(MPMediaItemPropertyPlaybackDuration, durationMs / 1000.0)
            put(MPNowPlayingInfoPropertyElapsedPlaybackTime, positionMs / 1000.0)
            put(MPNowPlayingInfoPropertyPlaybackRate, if (moving) 1.0 else 0.0)
            cover.second?.let { put(MPMediaItemPropertyArtwork, it) }
        }
    }
}
