package com.music.bitchord.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.Dp
import com.music.bitchord.ui.player.PlayerDock

/**
 * The phone's open/close movement: the player's artwork flies between the top bar's cover and its
 * place in the player while the rest fades — see [PlayerDock]. One window, one player, so one dock.
 */
internal val desktopPlayerDock = PlayerDock()

/** The top bar's cover, reported to the dock and hidden while the player's artwork stands in for it. */
@Composable
internal fun Modifier.desktopDockArt(corner: Dp): Modifier {
    val placed = remember { arrayOfNulls<LayoutCoordinates>(1) }
    DisposableEffect(Unit) {
        onDispose { placed[0]?.let(desktopPlayerDock::releaseMiniArt) }
    }
    return this
        .onPlaced { coordinates ->
            placed[0] = coordinates
            desktopPlayerDock.reportMiniArt(coordinates, corner)
        }
        .graphicsLayer { alpha = if (desktopPlayerDock.coversMiniArt) 0f else 1f }
}
