package com.music.bitchord.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Told the cover of a card the mouse is over, so a desktop page can tint itself to match it, as
 * Spotify's Home does. Null on the phone, where nothing hovers.
 */
val LocalCardHoverArt = staticCompositionLocalOf<((url: String, hovered: Boolean) -> Unit)?> { null }

/** Off, buttons keep still under the mouse (a desktop setting); the press-in stays. */
val LocalPointerHover = staticCompositionLocalOf { true }

/**
 * A mouse pointer's acknowledgement for a player button: a slight grow while pointed at, a slight
 * press-in while held. Shares [interaction] with the button's own clickable, so the press is the
 * real one. A touch screen never hovers, so on the phone this is the press alone; with reduced
 * motion it does nothing.
 */
@Composable
fun Modifier.pointerPop(
    interaction: MutableInteractionSource,
    hoverScale: Float = 1.08f,
    pressScale: Float = 0.92f,
): Modifier {
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val still = LocalReduceMotion.current
    val hoverOn = LocalPointerHover.current
    val scale by animateFloatAsState(
        targetValue = when {
            still -> 1f
            pressed -> pressScale
            hovered && hoverOn -> hoverScale
            else -> 1f
        },
        animationSpec = tween(if (pressed) 90 else 160),
        label = "pointerPop",
    )
    return hoverable(interaction).graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** 0 at rest, 1 while pointed at, eased: for a row that brightens its background under the mouse. */
@Composable
fun rememberHoverLevel(interaction: MutableInteractionSource): State<Float> {
    val hovered by interaction.collectIsHoveredAsState()
    return animateFloatAsState(if (hovered) 1f else 0f, tween(140), label = "hoverLevel")
}
