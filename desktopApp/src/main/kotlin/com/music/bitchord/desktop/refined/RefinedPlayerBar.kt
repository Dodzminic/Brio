package com.music.bitchord.desktop.refined

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopRepeatMode
import com.music.bitchord.desktop.DesktopSidePanel
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.PlayerByline
import com.music.bitchord.desktop.DesktopThinSlider
import com.music.bitchord.desktop.playerBarTime
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.player.PlaybackQualityLabel

internal class RefinedPlayerBarArgs(
    val song: Song,
    /** The full player is over the bar. */
    val covered: Boolean,
    val isPlaying: Boolean,
    val isLoading: Boolean,
    val liked: Boolean,
    val previousEnabled: Boolean,
    /** Asked only by the seek row, so the time passing draws nothing else again. */
    val positionMs: () -> Long,
    val durationMs: Long,
    val volume: Float,
    val shuffle: Boolean,
    val repeatMode: DesktopRepeatMode,
    val sidePanel: DesktopSidePanel?,
    val onPlayPause: () -> Unit,
    val onPrevious: () -> Unit,
    val onNext: () -> Unit,
    val onSeek: (Long) -> Unit,
    val onShuffleChange: (Boolean) -> Unit,
    val onRepeatModeChange: (DesktopRepeatMode) -> Unit,
    val onToggleLike: () -> Unit,
    val onOpenNowPlaying: () -> Unit,
    val onVolumeChange: (Float) -> Unit,
    val onOpenAudioOutput: () -> Unit,
    val onOpenLyrics: () -> Unit,
    val onOpenQueue: () -> Unit,
)

/**
 * What stands on the player bar. The sides take equal room, so the transport is in the middle of the
 * window whatever the title or the quality has to say.
 */
@Composable
internal fun RefinedPlayerBar(args: RefinedPlayerBarArgs) = CompositionLocalProvider(LocalBrioCovered provides args.covered) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        // The quality has a place of its own where there is width for one, and sits under the artist elsewhere.
        val roomy = maxWidth >= 1380.dp
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Playing(args, !roomy, Modifier.weight(0.31f))
            Box(Modifier.weight(0.38f), contentAlignment = Alignment.Center) { Transport(args, Modifier.widthIn(max = 700.dp)) }
            Extras(args, roomy, Modifier.weight(0.31f))
        }
    }
}

@Composable
private fun Playing(args: RefinedPlayerBarArgs, quality: Boolean, modifier: Modifier) {
    val tokens = LocalBrioTokens.current
    val still = LocalReduceMotion.current
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        BrioTooltip(DesktopStrings["d_open_player", "Open the full player"]) {
            Box(Modifier.size(56.dp).hoverable(source).brioClick(tokens.shape, onClick = args.onOpenNowPlaying)) {
                val scale = hoverScale(source)
                BrioCover(args.song.thumbnailUrl, Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale }, px = 168)
                val veil by animateFloatAsState(if (hovered) 1f else 0f, brioSpec(BrioMotion.HOVER), label = "expand")
                if (veil > 0f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = veil }.background(tokens.ground.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.OpenInFull, null, tint = tokens.text, modifier = Modifier.size(18.dp))
                }
            }
        }
        // The words of the next song come up as the last ones go, and the row keeps its height.
        AnimatedContent(
            args.song,
            Modifier.weight(1f, fill = false).padding(start = 14.dp, end = 6.dp),
            transitionSpec = {
                (fadeIn(BrioMotion.spec(BrioMotion.ART, still)) + slideInVertically(BrioMotion.spec(BrioMotion.ART, still)) { it / 5 }) togetherWith fadeOut(BrioMotion.spec(BrioMotion.MENU_OUT, still))
            },
            contentKey = { it.videoId },
            label = "playing",
        ) { song ->
            Column {
                Text(song.title, color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                PlayerByline(song, MaterialTheme.typography.bodySmall, tokens.textDim)
                if (quality) Box(Modifier.height(19.dp).padding(top = 2.dp), contentAlignment = Alignment.CenterStart) {
                    PlaybackQualityLabel(song, args.isLoading, compact = true, onScreen = !args.covered)
                }
            }
        }
        BrioIconButton(
            if (args.liked) BitChordIcons.HeartFilled else BitChordIcons.Heart,
            if (args.liked) DesktopStrings["d_unlike", "Remove from Liked Music"] else DesktopStrings["d_like", "Add to Liked Music"],
            args.onToggleLike, active = args.liked, size = 34.dp, iconSize = 18.dp,
        )
    }
}

@Composable
private fun Transport(args: RefinedPlayerBarArgs, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Toggle(BitChordIcons.Shuffle, DesktopStrings["shuffle", "Shuffle"], args.shuffle) { args.onShuffleChange(!args.shuffle) }
            BrioIconButton(Icons.Rounded.SkipPrevious, DesktopStrings["widget_previous", "Previous"], args.onPrevious, enabled = args.previousEnabled, active = true, size = 34.dp, iconSize = 24.dp)
            PlayButton(args.isPlaying, args.isLoading, args.onPlayPause)
            BrioIconButton(Icons.Rounded.SkipNext, DesktopStrings["widget_next", "Next"], args.onNext, active = true, size = 34.dp, iconSize = 24.dp)
            Toggle(
                if (args.repeatMode == DesktopRepeatMode.ONE) Icons.Rounded.RepeatOne else BitChordIcons.Repeat,
                when (args.repeatMode) {
                    DesktopRepeatMode.OFF -> DesktopStrings["d_repeat_off", "Repeat: off"]
                    DesktopRepeatMode.ONE -> DesktopStrings["d_repeat_one", "Repeat: this song"]
                    else -> DesktopStrings["d_repeat_all", "Repeat: all"]
                },
                args.repeatMode != DesktopRepeatMode.OFF,
            ) { args.onRepeatModeChange(args.repeatMode.next()) }
        }
        SeekRow(args.positionMs, args.durationMs, args.onSeek)
    }
}

/** On is told by a dot as well as by brightness, since platinum and grey are near neighbours. */
@Composable
private fun Toggle(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    val tokens = LocalBrioTokens.current
    val lit by animateFloatAsState(if (on) 1f else 0f, brioSpec(BrioMotion.HOVER), label = "toggle")
    BrioIconButton(
        icon, label, onClick,
        Modifier.drawBehind { if (lit > 0f) drawCircle(tokens.accent.copy(alpha = lit), 1.8.dp.toPx(), Offset(size.width / 2, size.height - 3.dp.toPx())) },
        active = on, size = 34.dp, iconSize = 18.dp,
    )
}

@Composable
private fun PlayButton(playing: Boolean, loading: Boolean, onClick: () -> Unit) {
    val tokens = LocalBrioTokens.current
    val still = LocalReduceMotion.current
    val source = remember { MutableInteractionSource() }
    val scale = hoverScale(source, 1.06f)
    val face = if (loading) 0 else if (playing) 1 else 2
    Box(
        Modifier.size(40.dp).graphicsLayer { scaleX = scale; scaleY = scale }.hoverable(source).brioClick(CircleShape, pressScale = 0.92f, onClick = onClick).background(tokens.accent),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            face,
            transitionSpec = {
                (fadeIn(BrioMotion.spec(BrioMotion.HOVER, still)) + scaleIn(BrioMotion.spec(BrioMotion.HOVER, still), 0.7f)) togetherWith
                    (fadeOut(BrioMotion.spec(BrioMotion.PRESS, still)) + scaleOut(BrioMotion.spec(BrioMotion.PRESS, still), 0.7f))
            },
            contentAlignment = Alignment.Center,
            label = "playPause",
        ) { shown ->
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                when (shown) {
                    0 -> CircularProgressIndicator(Modifier.size(18.dp), color = tokens.onAccent, strokeWidth = 2.dp)
                    1 -> Icon(Icons.Rounded.Pause, DesktopStrings["pause", "Pause"], tint = tokens.onAccent)
                    else -> Icon(Icons.Rounded.PlayArrow, DesktopStrings["play", "Play"], tint = tokens.onAccent)
                }
            }
        }
    }
}

/** Times either side of the bar; dragging previews the time and seeks once, on release. */
@Composable
private fun SeekRow(positionMs: () -> Long, durationMs: Long, onSeek: (Long) -> Unit) {
    val tokens = LocalBrioTokens.current
    var dragging by remember { mutableStateOf(false) }
    var at by remember { mutableFloatStateOf(0f) }
    val length by rememberUpdatedState(durationMs)
    val live = if (durationMs > 0L) (positionMs().toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val shown = if (dragging) at else live
    val digits = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
    val ink by animateColorAsState(if (dragging) tokens.text else tokens.textDim, brioSpec(BrioMotion.HOVER), label = "time")
    Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(playerBarTime((shown * durationMs).toLong()), Modifier.width(50.dp), color = ink, style = digits, textAlign = TextAlign.End, maxLines = 1)
        DesktopThinSlider(
            shown,
            { dragging = true; at = it },
            Modifier.weight(1f).padding(horizontal = 10.dp),
            onValueChangeFinished = {
                if (length > 0L) onSeek((at * length).toLong())
                dragging = false
            },
            idleHeight = 4.dp, activeHeight = 6.dp,
            activeColor = tokens.accent, inactiveColor = tokens.text.copy(alpha = 0.18f), thumb = true,
        )
        Text(if (durationMs > 0L) playerBarTime(durationMs) else "–:––", Modifier.width(50.dp), color = tokens.textDim, style = digits, maxLines = 1)
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Extras(args: RefinedPlayerBarArgs, quality: Boolean, modifier: Modifier) {
    val tokens = LocalBrioTokens.current
    // The level to come back to when the speaker is clicked again.
    var before by remember { mutableFloatStateOf(0.7f) }
    val volume by rememberUpdatedState(args.volume)
    val change by rememberUpdatedState(args.onVolumeChange)
    Row(modifier, Arrangement.spacedBy(2.dp, Alignment.End), Alignment.CenterVertically) {
        if (quality) {
            // One width for every name it can show, so nothing beside it moves when the name changes.
            Box(Modifier.width(136.dp), contentAlignment = Alignment.CenterEnd) { PlaybackQualityLabel(args.song, args.isLoading, compact = true, onScreen = !args.covered) }
            Spacer(Modifier.width(8.dp))
        }
        BrioIconButton(BitChordIcons.LyricsQuote, DesktopStrings["lyrics", "Lyrics"], args.onOpenLyrics, Modifier.panelMark(args.sidePanel == DesktopSidePanel.LYRICS), active = args.sidePanel == DesktopSidePanel.LYRICS, size = 34.dp, iconSize = 18.dp)
        BrioIconButton(BitChordIcons.Queue, DesktopStrings["queue", "Queue"], args.onOpenQueue, Modifier.panelMark(args.sidePanel == DesktopSidePanel.QUEUE), active = args.sidePanel == DesktopSidePanel.QUEUE, size = 34.dp, iconSize = 18.dp)
        BrioIconButton(Icons.Rounded.Headphones, DesktopStrings["audio_output", "Audio output"], args.onOpenAudioOutput, size = 34.dp, iconSize = 18.dp)
        // Takes what the buttons leave, so the last of them is never pushed out of a narrow bar.
        BoxWithConstraints(Modifier.weight(1f, fill = false)) { val slider = (maxWidth - 34.dp).coerceAtMost(92.dp); Row(
            Modifier.onPointerEvent(PointerEventType.Scroll) { event ->
                val by = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                if (by != 0f) change((volume - by * VOLUME_STEP).coerceIn(0f, 1f))
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BrioIconButton(
                when {
                    args.volume <= 0f -> Icons.AutoMirrored.Rounded.VolumeOff
                    args.volume < 0.5f -> Icons.AutoMirrored.Rounded.VolumeDown
                    else -> Icons.AutoMirrored.Rounded.VolumeUp
                },
                if (args.volume > 0f) DesktopStrings["d_mute", "Mute"] else DesktopStrings["d_unmute", "Unmute"],
                {
                    if (args.volume > 0f) {
                        before = args.volume
                        args.onVolumeChange(0f)
                    } else args.onVolumeChange(before.takeIf { it > 0f } ?: 0.7f)
                },
                size = 34.dp, iconSize = 18.dp,
            )
            if (slider >= 40.dp) DesktopThinSlider(args.volume, args.onVolumeChange, Modifier.width(slider), idleHeight = 4.dp, activeHeight = 6.dp, activeColor = tokens.accent, inactiveColor = tokens.text.copy(alpha = 0.18f), thumb = true)
        } }
        Spacer(Modifier.width(4.dp))
        BrioIconButton(Icons.Rounded.OpenInFull, DesktopStrings["d_open_player", "Open the full player"], args.onOpenNowPlaying, size = 34.dp, iconSize = 16.dp)
    }
}

/** The button of the drawer that is open rests on a tile. */
@Composable
private fun Modifier.panelMark(on: Boolean): Modifier {
    val tokens = LocalBrioTokens.current
    val fill by animateColorAsState(if (on) tokens.selected else tokens.selected.copy(alpha = 0f), brioSpec(BrioMotion.HOVER), label = "panel")
    return clip(CircleShape).background(fill)
}

private const val VOLUME_STEP = 0.04f
