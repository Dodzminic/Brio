package com.music.bitchord.desktop

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * The PC's click feedback in place of Material's: a rounded highlight drawn behind the content that
 * fades in under the mouse and deepens on press, instead of a square overlay that snaps on.
 * Something clipped to a shape (a round button) keeps that shape, since the highlight is clipped
 * with it.
 */
internal enum class DesktopIndication(private val ink: Color) : IndicationNodeFactory {
    OnDark(Color.White),
    OnLight(Color.Black),
    ;

    override fun create(interactionSource: InteractionSource): DelegatableNode = Node(interactionSource, ink)

    private class Node(private val source: InteractionSource, private val ink: Color) : Modifier.Node(), DrawModifierNode {
        private val hover = Animatable(0f)
        private val press = Animatable(0f)

        override fun onAttach() {
            coroutineScope.launch {
                var hovers = 0
                var presses = 0
                source.interactions.collect { interaction ->
                    when (interaction) {
                        is HoverInteraction.Enter -> hovers++
                        is HoverInteraction.Exit -> hovers = (hovers - 1).coerceAtLeast(0)
                        is PressInteraction.Press -> presses++
                        is PressInteraction.Release, is PressInteraction.Cancel -> presses = (presses - 1).coerceAtLeast(0)
                        else -> return@collect
                    }
                    // Quick in, slower out: the pointer is answered at once and the trail it leaves is soft.
                    launch { hover.animateTo(if (hovers > 0) 1f else 0f, tween(if (hovers > 0) 120 else 240)) }
                    launch { press.animateTo(if (presses > 0) 1f else 0f, tween(if (presses > 0) 70 else 280)) }
                }
            }
        }

        override fun ContentDrawScope.draw() {
            val alpha = HOVER_ALPHA * hover.value + PRESS_ALPHA * press.value
            if (alpha > 0f) {
                drawRoundRect(ink.copy(alpha = alpha), cornerRadius = CornerRadius(8.dp.toPx()))
            }
            drawContent()
        }
    }

    private companion object {
        const val HOVER_ALPHA = 0.07f
        const val PRESS_ALPHA = 0.07f
    }
}
