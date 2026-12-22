package com.music.bitchord.desktop

import com.music.bitchord.ui.components.LocalPointerHover
import com.music.bitchord.ui.player.rememberArtworkColors
import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.collectAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.Song
import androidx.compose.ui.graphics.RectangleShape
import com.music.bitchord.desktop.refined.LocalBrioTokens
import com.music.bitchord.desktop.refined.RefinedPlayerBar
import com.music.bitchord.desktop.refined.brioSurface
import com.music.bitchord.desktop.refined.studioPane
import com.music.bitchord.desktop.refined.RefinedPlayerBarArgs
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.player.PlaybackQualityLabel

/**
 * The player along the foot of the window, as Spotify and most desktop players have it: what is
 * playing on the left, the transport and the seek bar in the middle, the extras on the right.
 * Only drawn in a wide window; a compact one keeps its floating bar.
 */
@Composable
internal fun DesktopPlayerBar(
    song: Song,
    /** The full player is over the bar. */
    covered: Boolean,
    isPlaying: Boolean,
    isLoading: Boolean,
    liked: Boolean,
    previousEnabled: Boolean,
    positionMs: () -> Long,
    durationMs: Long,
    volume: Float,
    shuffle: Boolean,
    repeatMode: DesktopRepeatMode,
    sidePanel: DesktopSidePanel?,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onShuffleChange: (Boolean) -> Unit,
    onRepeatModeChange: (DesktopRepeatMode) -> Unit,
    onToggleLike: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onOpenAudioOutput: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
) {
    val liquidGlass by DesktopAppearanceSettings.liquidGlass.collectAsState()
    // The glass takes a little of the cover's colour, changing gently with the song.
    val cover = rememberArtworkColors(song.thumbnailUrl).colors.firstOrNull() ?: Color(0xFF1A1A1A)
    val tintAmount by DesktopAppearanceSettings.glassTint.collectAsState()
    val corners by DesktopAppearanceSettings.glassCorners.collectAsState()
    val glassTint by animateColorAsState(
        lerp(Color(0xFF151515), cover, 0.62f * tintAmount).copy(alpha = 0.64f),
        tween(600),
        label = "barGlassTint",
    )
    val glassShape = RoundedCornerShape(corners.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .then(if (liquidGlass) Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp) else Modifier)
            .height(PLAYER_BAR_HEIGHT)
            // Slides up into place when the first song starts.
            .desktopPopIn(fromScale = 1f)
            .then(
                when {
                    LocalBrioTokens.current.material != null -> if (liquidGlass) Modifier.brioSurface(glassShape, 18.dp) else Modifier.studioPane(RectangleShape)
                    liquidGlass -> Modifier.desktopLiquidGlass(glassShape, glassTint)
                    else -> Modifier.desktopWindowGlass()
                },
            ),
    ) {
        if (!liquidGlass) {
            HorizontalDivider(Modifier.align(Alignment.TopCenter), thickness = 1.dp, color = desktopChromeDivider())
        }
        val look by DesktopAppearanceSettings.look.collectAsState()
        if (look.refined) {
            RefinedPlayerBar(
                RefinedPlayerBarArgs(
                    song, covered, isPlaying, isLoading, liked, previousEnabled, positionMs, durationMs, volume, shuffle, repeatMode, sidePanel,
                    onPlayPause, onPrevious, onNext, onSeek, onShuffleChange, onRepeatModeChange, onToggleLike, onOpenNowPlaying,
                    onVolumeChange, onOpenAudioOutput, onOpenLyrics, onOpenQueue,
                ),
            )
            return@Box
        }
        Row(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NowPlayingInfo(song, covered, isLoading, liked, onToggleLike, onOpenNowPlaying, Modifier.weight(0.3f))
            Transport(
                isPlaying, isLoading, previousEnabled, positionMs, durationMs, shuffle, repeatMode,
                onPlayPause, onPrevious, onNext, onSeek, onShuffleChange, onRepeatModeChange,
                Modifier.weight(0.4f).widthIn(max = 720.dp),
            )
            Extras(
                volume, sidePanel, onVolumeChange, onOpenAudioOutput, onOpenLyrics, onOpenQueue, onOpenNowPlaying,
                Modifier.weight(0.3f),
            )
        }
    }
}

internal val PLAYER_BAR_HEIGHT = 84.dp

@Composable
private fun NowPlayingInfo(
    song: Song,
    covered: Boolean,
    isLoading: Boolean,
    liked: Boolean,
    onToggleLike: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        DesktopArtwork(
            song.thumbnailUrl,
            Modifier
                .size(56.dp)
                .desktopHoverLift(RoundedCornerShape(6.dp), scale = 1.04f, elevation = 10.dp)
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onOpen),
            px = ROW_ART_PX,
        )
        Column(Modifier.weight(1f, fill = false).padding(start = 14.dp, end = 8.dp)) {
            Text(
                song.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable(onClick = onOpen),
            )
            Text(
                song.artist,
                color = DesktopSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelMedium,
            )
            PlaybackQualityLabel(song, isLoading, Modifier.padding(top = 3.dp), compact = true, onScreen = !covered)
        }
        DesktopToolbarButton(onClick = onToggleLike, size = 32.dp) {
            Icon(
                if (liked) BitChordIcons.HeartFilled else BitChordIcons.Heart,
                if (liked) "Remove from Liked Music" else "Add to Liked Music",
                tint = if (liked) DesktopAccent else DesktopSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun Transport(
    isPlaying: Boolean,
    isLoading: Boolean,
    previousEnabled: Boolean,
    positionMs: () -> Long,
    durationMs: Long,
    shuffle: Boolean,
    repeatMode: DesktopRepeatMode,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onShuffleChange: (Boolean) -> Unit,
    onRepeatModeChange: (DesktopRepeatMode) -> Unit,
    modifier: Modifier,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DesktopToolbarButton(onClick = { onShuffleChange(!shuffle) }, size = 32.dp) {
                Icon(
                    BitChordIcons.Shuffle,
                    DesktopStrings["shuffle", "Shuffle"],
                    tint = if (shuffle) DesktopAccent else DesktopSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
            DesktopToolbarButton(onClick = onPrevious, enabled = previousEnabled, size = 32.dp) {
                Icon(
                    Icons.Rounded.SkipPrevious,
                    DesktopStrings["widget_previous", "Previous"],
                    tint = if (previousEnabled) PanelInk else DesktopSecondary.copy(alpha = 0.40f),
                    modifier = Modifier.size(24.dp),
                )
            }
            PlayButton(isPlaying, isLoading, onPlayPause)
            DesktopToolbarButton(onClick = onNext, size = 32.dp) {
                Icon(
                    Icons.Rounded.SkipNext,
                    DesktopStrings["widget_next", "Next"],
                    tint = PanelInk,
                    modifier = Modifier.size(24.dp),
                )
            }
            DesktopToolbarButton(onClick = { onRepeatModeChange(repeatMode.next()) }, size = 32.dp) {
                val tint = if (repeatMode != DesktopRepeatMode.OFF) DesktopAccent else DesktopSecondary
                if (repeatMode == DesktopRepeatMode.ONE) {
                    Text(
                        "1",
                        color = tint,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.semantics { contentDescription = "Repeat one" },
                    )
                } else {
                    Icon(BitChordIcons.Repeat, "Repeat ${repeatMode.label()}", tint = tint, modifier = Modifier.size(18.dp))
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        SeekRow(positionMs, durationMs, onSeek)
    }
}

/** The one filled button on the bar: white, round, and pressed in a little when clicked. */
@Composable
private fun PlayButton(isPlaying: Boolean, isLoading: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val still = LocalReduceMotion.current
    val scale by animateFloatAsState(
        targetValue = when {
            still -> 1f
            pressed -> 0.94f
            hovered && LocalPointerHover.current -> 1.06f
            else -> 1f
        },
        animationSpec = tween(140),
        label = "playButton",
    )
    Box(
        Modifier
            .size(38.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(PanelInk)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (isLoading) {
            CircularProgressIndicator(Modifier.size(18.dp), color = PanelPaper, strokeWidth = 2.dp)
        } else {
            Icon(
                if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                if (isPlaying) "Pause" else "Play",
                tint = PanelPaper,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/** Times either side of the bar; dragging previews the time and seeks once, on release. */
@Composable
private fun SeekRow(positionMs: () -> Long, durationMs: Long, onSeek: (Long) -> Unit) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val live = if (durationMs > 0L) (positionMs().toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val shown = if (dragging) dragFraction else live
    val digits = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            playerBarTime((shown * durationMs).toLong()),
            style = digits,
            color = DesktopSecondary,
            textAlign = TextAlign.End,
            modifier = Modifier.width(44.dp),
        )
        DesktopThinSlider(
            value = shown,
            onValueChange = {
                dragging = true
                dragFraction = it
            },
            onValueChangeFinished = {
                if (durationMs > 0L) onSeek((dragFraction * durationMs).toLong())
                dragging = false
            },
            idleHeight = 4.dp,
            activeHeight = 6.dp,
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
        )
        Text(
            if (durationMs > 0L) playerBarTime(durationMs) else "–:––",
            style = digits,
            color = DesktopSecondary,
            modifier = Modifier.width(44.dp),
        )
    }
}

@Composable
private fun Extras(
    volume: Float,
    sidePanel: DesktopSidePanel?,
    onVolumeChange: (Float) -> Unit,
    onOpenAudioOutput: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier,
) {
    // The level to come back to when the speaker is clicked again.
    var beforeMute by remember { mutableFloatStateOf(0.7f) }
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DesktopToolbarButton(onClick = onOpenLyrics, size = 32.dp) {
            Icon(
                BitChordIcons.LyricsQuote,
                DesktopStrings["lyrics", "Lyrics"],
                tint = if (sidePanel == DesktopSidePanel.LYRICS) DesktopAccent else DesktopSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
        DesktopToolbarButton(onClick = onOpenQueue, size = 32.dp) {
            Icon(
                BitChordIcons.Queue,
                DesktopStrings["queue", "Queue"],
                tint = if (sidePanel == DesktopSidePanel.QUEUE) DesktopAccent else DesktopSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
        DesktopToolbarButton(onClick = onOpenAudioOutput, size = 32.dp) {
            Icon(
                Icons.Rounded.Headphones,
                DesktopStrings["audio_output", "Audio output"],
                tint = DesktopSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
        DesktopToolbarButton(
            onClick = {
                if (volume > 0f) {
                    beforeMute = volume
                    onVolumeChange(0f)
                } else {
                    onVolumeChange(beforeMute.takeIf { it > 0f } ?: 0.7f)
                }
            },
            size = 32.dp,
        ) {
            Icon(
                if (volume > 0f) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                DesktopStrings["d_volume", "Volume"],
                tint = DesktopSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
        DesktopThinSlider(
            value = volume,
            onValueChange = onVolumeChange,
            idleHeight = 4.dp,
            activeHeight = 6.dp,
            modifier = Modifier.width(96.dp),
        )
        Spacer(Modifier.width(6.dp))
        DesktopToolbarButton(onClick = onOpenNowPlaying, size = 32.dp) {
            Icon(
                Icons.Rounded.OpenInFull,
                DesktopStrings["playback_channel_name", "Now playing"],
                tint = DesktopSecondary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

internal fun playerBarTime(ms: Long): String {
    val seconds = (ms / 1_000L).coerceAtLeast(0L)
    val hours = seconds / 3600
    return if (hours > 0) "%d:%02d:%02d".format(hours, seconds % 3600 / 60, seconds % 60)
    else "%d:%02d".format(seconds / 60, seconds % 60)
}
