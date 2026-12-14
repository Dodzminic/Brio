package com.music.bitchord.desktop

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.LocalReduceMotion

/**
 * How a panel, menu or prompt arrives: fading in while growing from just under full size, so it
 * reads as coming up out of the window rather than appearing from nowhere. Never from zero scale.
 * With Windows' animations off it only fades.
 *
 * [origin] is where it grows from: the centre for a dialog, the corner by the button for a menu.
 */
internal fun Modifier.desktopPopIn(
    origin: () -> TransformOrigin = { TransformOrigin.Center },
    durationMs: Int = POP_IN_MS,
    fromScale: Float = 0.96f,
    rise: Boolean = true,
): Modifier = composed {
    val still = LocalReduceMotion.current
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(if (still) 120 else durationMs, easing = PopInEasing)) }
    graphicsLayer {
        val p = progress.value
        alpha = p
        if (!still) {
            val scale = fromScale + (1f - fromScale) * p
            scaleX = scale
            scaleY = scale
            transformOrigin = origin()
            if (rise) translationY = (1f - p) * 8.dp.toPx()
        }
    }
}

/** A scrim's fade, matched to the panel it sits under. */
internal fun Modifier.desktopFadeIn(durationMs: Int = 180): Modifier = composed {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(durationMs)) }
    graphicsLayer { alpha = progress.value }
}

internal const val POP_IN_MS = 220

/** Strong ease-out: answers at once, settles softly. */
internal val PopInEasing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
