package com.music.bitchord.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.optimizedHazeEffect
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint

/**
 * Apple's liquid glass, as far as a desktop window can take it: the page behind blurred live, a
 * [tint] laid over it, a light rim brighter along the top where light would catch it, and a soft
 * shine across the upper part. With "Reduce dynamic blur" on, or nothing to blur, it is [tint]
 * made solid.
 */
@Composable
internal fun Modifier.desktopLiquidGlass(shape: Shape, tint: Color): Modifier {
    val haze = LocalDesktopHaze.current
    val reduceBlur by DesktopAppearanceSettings.reduceDynamicBlur.collectAsState()
    val blur by DesktopAppearanceSettings.glassBlur.collectAsState()
    val shine by DesktopAppearanceSettings.glassShine.collectAsState()
    val solid = tint.copy(alpha = 0.97f)
    val surface = if (haze != null && !reduceBlur) {
        Modifier.clip(shape).optimizedHazeEffect(
            haze,
            HazeStyle(
                backgroundColor = Color(0xFF101010),
                tints = listOf(HazeTint(tint)),
                blurRadius = (8f + 44f * blur).dp,
                noiseFactor = 0.03f,
                fallbackTint = HazeTint(solid),
            ),
        )
    } else {
        Modifier.clip(shape).background(solid)
    }
    return this
        .shadow(18.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
        .then(surface)
        .drawWithContent {
            drawContent()
            drawRect(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.14f * shine),
                    0.45f to Color.Transparent,
                ),
            )
        }
        .border(
            1.dp,
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.04f + 0.4f * shine), Color.White.copy(alpha = 0.02f + 0.06f * shine)),
            ),
            shape,
        )
}
