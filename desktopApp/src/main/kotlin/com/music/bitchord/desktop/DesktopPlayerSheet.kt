package com.music.bitchord.desktop

import com.music.bitchord.desktop.refined.PlayerDress
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.collectAsState
import dev.chrisbanes.haze.hazeSource
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.player.LocalPlayerDock
import kotlinx.coroutines.launch

/**
 * The phone's player sheet, for a window: the shared player rises over the page
 * the way Android's full-screen bottom sheet brings it up, and goes back down
 * the same ways — a downward drag anywhere the player does not claim for
 * itself, a click on the handle it draws at the top, or Escape (which the
 * window routes through [com.music.bitchord.ui.player.PlayerBack] first, so the
 * lyrics or the queue close before the sheet does).
 *
 * Drawn inside the window rather than as Material's modal sheet: that one is a
 * focusable popup on the desktop, and would take the media keys and the
 * window's shortcuts away for as long as the player was up.
 */
@Composable
internal fun DesktopPlayerSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    content: @Composable BoxScope.(windowWidth: Dp, windowHeight: Dp) -> Unit,
) {
    // Mounted while it animates out, so the slide down is seen.
    var mounted by remember { mutableStateOf(visible) }
    if (visible) mounted = true
    if (!mounted) return

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val windowWidth = maxWidth
        val windowHeight = maxHeight
        val heightPx = with(LocalDensity.current) { maxHeight.toPx() }
        val offset = remember { Animatable(heightPx) }
        // A spring started at speed can overshoot by a little; the sheet never leaves the window.
        SideEffect { offset.updateBounds(0f, heightPx) }
        val scope = rememberCoroutineScope()
        val reduceMotion = LocalReduceMotion.current
        val look by DesktopAppearanceSettings.look.collectAsState()
        val refined = look.refined
        // Speed of the drag that dismissed the sheet, carried into the close so a flick keeps going.
        var releaseVelocity by remember { mutableStateOf(0f) }
        // The two ends of the phone's movement: how open the sheet is, and over what distance.
        desktopPlayerDock.sheetTravel = heightPx
        DisposableEffect(Unit) {
            desktopPlayerDock.sheetOffset = { offset.value }
            onDispose { desktopPlayerDock.sheetOffset = null }
        }

        LaunchedEffect(visible) {
            val target = if (visible) 0f else heightPx
            when {
                reduceMotion -> offset.snapTo(target)
                !visible && releaseVelocity > 0f ->
                    offset.animateTo(target, sheetSpring, initialVelocity = releaseVelocity)
                else -> offset.animateTo(
                    target,
                    tween(if (visible) (if (refined) REFINED_OPEN_MS else SHEET_OPEN_MS) else SHEET_CLOSE_MS, easing = DesktopEaseDrawer),
                )
            }
            releaseVelocity = 0f
            if (!visible) mounted = false
        }

        val dragState = rememberDraggableState { delta ->
            scope.launch { offset.snapTo((offset.value + delta).coerceIn(0f, heightPx)) }
        }
        // The page sinks into the dark as the player comes up over it.
        if (refined) Box(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black.copy(alpha = 0.55f * (1f - offset.value / heightPx).coerceIn(0f, 1f))) })
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = offset.value
                    // Rounded while it travels, square once it fills the window.
                    if (refined && offset.value > 0f) {
                        shape = RoundedCornerShape((22f * (offset.value / heightPx * 5f).coerceAtMost(1f)).dp)
                        clip = true
                    }
                }
                .draggable(
                    state = dragState,
                    orientation = Orientation.Vertical,
                    onDragStopped = { velocity ->
                        if (offset.value > heightPx * DISMISS_FRACTION || velocity > DISMISS_VELOCITY) {
                            releaseVelocity = velocity.coerceAtLeast(0f)
                            onDismiss()
                        } else {
                            // Springs carry the release speed, so a flick back up keeps its momentum.
                            offset.animateTo(0f, sheetSpring, initialVelocity = velocity)
                        }
                    },
                ),
        ) {
            // The player is a blur source layered over the page, so glass raised over it (the ⋯
            // menu) frosts the player rather than the library hidden behind it.
            val haze = LocalDesktopHaze.current
            Box(if (haze != null) Modifier.fillMaxSize().hazeSource(haze, zIndex = 1f) else Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalPlayerDock provides desktopPlayerDock) {
                    PlayerDress { content(windowWidth, windowHeight) }
                }
            }
            // The handle the landscape player draws at its top edge, made to do
            // on a click what it promises for a drag.
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(HANDLE_HIT_WIDTH_FRACTION)
                    .height(HANDLE_HIT_HEIGHT)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
        }
    }
}

private const val SHEET_OPEN_MS = 360
private const val REFINED_OPEN_MS = 420
private const val SHEET_CLOSE_MS = 280
/** Critically damped: follows the hand's speed without overshooting the window edge. */
private val sheetSpring = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
private const val DISMISS_FRACTION = 0.25f
private const val DISMISS_VELOCITY = 1_600f
private const val HANDLE_HIT_WIDTH_FRACTION = 0.2f
private val HANDLE_HIT_HEIGHT = 24.dp
