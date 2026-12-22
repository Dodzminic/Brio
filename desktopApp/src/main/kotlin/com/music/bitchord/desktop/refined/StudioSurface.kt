package com.music.bitchord.desktop.refined

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.DesktopAppearanceSettings
import com.music.bitchord.desktop.LocalDesktopHaze
import com.music.bitchord.ui.components.optimizedHazeEffect
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint

/**
 * What a menu, a dialog, a notice or the player bar is made of. Refined's plain panel; in Studio the
 * look's own material, blurring what moves behind it only where the look shows it and blur is on.
 */
internal fun Modifier.brioSurface(shape: Shape, elevation: Dp, fill: Color? = null): Modifier = composed {
    val tokens = LocalBrioTokens.current
    val color = fill ?: tokens.panel
    val material = tokens.material
        ?: return@composed shadow(elevation, shape).clip(shape).background(color).border(1.dp, tokens.edge, shape)
    val reduce by DesktopAppearanceSettings.reduceDynamicBlur.collectAsState()
    val haze = LocalDesktopHaze.current
    val base = shadow(elevation, shape, ambientColor = material.shadow, spotColor = material.shadow).clip(shape)
    val body = if (material.live && !reduce && haze != null && material.sheet < 1f) {
        base.optimizedHazeEffect(
            haze,
            HazeStyle(
                backgroundColor = tokens.ground,
                tints = listOf(HazeTint(color.copy(alpha = material.sheet))),
                blurRadius = material.blurDp.dp,
                noiseFactor = 0f,
                fallbackTint = HazeTint(color),
            ),
        )
    } else base.background(color)
    body.studioSheen(material).studioRim(shape, material)
}

private fun Modifier.studioSheen(material: StudioMaterial) =
    drawBehind { drawRect(Brush.verticalGradient(0f to material.sheen, 0.5f to Color.Transparent)) }

/** The lit edge: brighter along the top, where light would catch it. */
internal fun Modifier.studioRim(shape: Shape, material: StudioMaterial) =
    border(1.dp, Brush.verticalGradient(listOf(material.rimTop, material.rimBottom)), shape)

/** A card lying on the page: rows of settings, a gallery tile. Never blurred, however many there are. */
@Composable
internal fun Modifier.brioCard(shape: Shape): Modifier {
    val tokens = LocalBrioTokens.current
    val material = tokens.material ?: return clip(shape).background(tokens.panel.copy(alpha = 0.72f)).border(1.dp, tokens.edge, shape)
    val fill = tokens.panel.copy(alpha = (material.pane * 0.9f + 0.1f).coerceIn(0.45f, 1f))
    return (if (tokens.light) shadow(3.dp, shape, ambientColor = material.shadow, spotColor = material.shadow) else this)
        .clip(shape).background(fill).border(1.dp, if (tokens.light) SolidColor(tokens.edge) else Brush.verticalGradient(listOf(material.rimTop, material.rimBottom)), shape)
}

/**
 * Turns white-on-dark into the look's own dark-on-light, keeping how strong each stroke is. For the
 * shared lyrics, which are written in white wherever they stand; nothing at all on a dark look.
 */
@Composable
internal fun Modifier.inkForLight(): Modifier {
    val tokens = LocalBrioTokens.current
    if (!tokens.light) return this
    val paint = remember(tokens.text) {
        val ink = tokens.text
        // White becomes the ink, black becomes white paper, and grey what lies between.
        fun row(to: Float) = floatArrayOf(0.2126f, 0.7152f, 0.0722f).map { it * (to - 1f) } + listOf(0f, 255f)
        Paint().apply { colorFilter = ColorFilter.colorMatrix(ColorMatrix((row(ink.red) + row(ink.green) + row(ink.blue) + listOf(0f, 0f, 0f, 1f, 0f)).toFloatArray())) }
    }
    return drawWithContent {
        drawContext.canvas.saveLayer(Rect(Offset.Zero, size), paint)
        drawContent()
        drawContext.canvas.restore()
    }
}
