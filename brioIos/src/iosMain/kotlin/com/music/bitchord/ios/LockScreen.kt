@file:OptIn(ExperimentalForeignApi::class)

package com.music.bitchord.ios

import kotlinx.cinterop.ExperimentalForeignApi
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
internal class LockScreen(play: () -> Unit, pause: () -> Unit, toggle: () -> Unit, next: () -> Unit, previous: () -> Unit, seek: (Long) -> Unit) {
    private var cover: Pair<String, MPMediaItemArtwork>? = null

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

    fun show(playing: LocalSong?, positionMs: Long, moving: Boolean) {
        val song = playing?.song ?: run { MPNowPlayingInfoCenter.defaultCenter().nowPlayingInfo = null; return }
        val path = song.thumbnailUrl?.removePrefix("file://")
        if (cover?.first != path) cover = path?.let(UIImage::imageWithContentsOfFile)?.let { image -> path to MPMediaItemArtwork(boundsSize = image.size) { image } }
        MPNowPlayingInfoCenter.defaultCenter().nowPlayingInfo = buildMap<Any?, Any?> {
            put(MPMediaItemPropertyTitle, song.title)
            put(MPMediaItemPropertyArtist, song.artist)
            song.albumName?.let { put(MPMediaItemPropertyAlbumTitle, it) }
            put(MPMediaItemPropertyPlaybackDuration, playing.durationMs / 1000.0)
            put(MPNowPlayingInfoPropertyElapsedPlaybackTime, positionMs / 1000.0)
            put(MPNowPlayingInfoPropertyPlaybackRate, if (moving) 1.0 else 0.0)
            cover?.second?.let { put(MPMediaItemPropertyArtwork, it) }
        }
    }
}
