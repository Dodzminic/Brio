package com.music.bitchord.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.LocalReduceMotion

/**
 * Offers Opus when a lossless stream had to stop and refill mid-song, which only happens when the
 * connection cannot keep up. Shown once per song; Keep Lossless and the close button both put it
 * away for that song. Floats at the top so it covers neither the bar nor the full player's controls.
 */
@Composable
internal fun DesktopSlowStreamCard(
    playback: DesktopPlaybackState,
    losslessChosen: Boolean,
    onSwitchToOpus: () -> Unit,
) {
    var dismissedFor by remember { mutableStateOf<String?>(null) }
    val songId = playback.song?.videoId
    val visible = losslessChosen && playback.streamStruggling && songId != null && songId != dismissedFor
    val still = LocalReduceMotion.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(
            visible = visible,
            enter = if (still) fadeIn(snap()) else fadeIn(tween(220)) +
                slideInVertically(tween(280, easing = DesktopEaseOut)) { -it / 2 },
            exit = if (still) fadeOut(snap()) else fadeOut(tween(180)) +
                slideOutVertically(tween(200)) { -it / 3 },
        ) {
            val colors = MaterialTheme.colorScheme
            Column(
                Modifier
                    .padding(top = 56.dp, start = 16.dp, end = 16.dp)
                    .widthIn(max = 420.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.surfaceVariant)
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.NetworkCheck, null, tint = colors.onSurface, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        DesktopStrings["slow_connection_title", "Slow internet connection"],
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { dismissedFor = songId }) {
                        Icon(Icons.Rounded.Close, DesktopStrings["dismiss", "Dismiss"], tint = colors.onSurfaceVariant)
                    }
                }
                Text(
                    DesktopStrings[
                        "slow_connection_body",
                        "Your connection is struggling to stream lossless audio. " +
                            "Switch to Opus for smoother playback?",
                    ],
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(end = 8.dp),
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { dismissedFor = songId }) {
                        Text(DesktopStrings["keep_lossless", "Keep Lossless"], color = colors.onSurface, maxLines = 1, softWrap = false)
                    }
                    Spacer(Modifier.width(4.dp))
                    Button(
                        onClick = {
                            dismissedFor = songId
                            onSwitchToOpus()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.onSurface, contentColor = colors.surface),
                    ) {
                        Text(DesktopStrings["switch_to_opus", "Switch to Opus"], maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}
