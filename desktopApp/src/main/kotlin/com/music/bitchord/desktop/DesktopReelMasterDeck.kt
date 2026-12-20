package com.music.bitchord.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp

private const val MASTER_WIDTH = 800f
private const val MASTER_HEIGHT = 640f

/** The transport bay, in machine units; it keeps the open transport's 720×440 proportions. */
private const val BAY_X = 40f
private const val BAY_Y = 28f
private const val BAY_W = 720f
private const val BAY_H = 440f

/**
 * The Master Deck skin: a fixed graphite machine around the transport with stereo VU meters below.
 * Every other skin passes [content] straight through with the caller's modifier.
 */
@Composable
internal fun ReelMasterDeckFrame(
    enabled: Boolean,
    plain: Boolean,
    playing: Boolean,
    modifier: Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    if (!enabled) {
        content(modifier)
        return
    }
    val needles = rememberVuNeedles(playing, plain)
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val width = minOf(maxWidth * 0.98f, maxHeight * 0.96f * (MASTER_WIDTH / MASTER_HEIGHT))
        val height = width * (MASTER_HEIGHT / MASTER_WIDTH)
        fun x(units: Float): Dp = width * (units / MASTER_WIDTH)
        Box(Modifier.size(width, height)) {
            Canvas(Modifier.fillMaxSize()) {
                scale(size.width / MASTER_WIDTH, size.height / MASTER_HEIGHT, Offset.Zero) { masterHousing(plain) }
            }
            content(Modifier.offset(x(BAY_X), x(BAY_Y)).size(x(BAY_W), x(BAY_H)))
            VuMeterDial(needles.left, plain, Modifier.offset(x(228f), x(494f)).size(x(160f), x(116f)))
            VuMeterDial(needles.right, plain, Modifier.offset(x(412f), x(494f)).size(x(160f), x(116f)))
        }
    }
}

private fun DrawScope.masterHousing(plain: Boolean) {
    for (i in 0..5) {
        drawRoundRect(Color.Black.copy(alpha = 0.06f), Offset(4f + i, 12f + i), Size(792f - i * 2, 626f - i), CornerRadius(24f - i))
    }
    val body = Path().apply { addRoundRect(RoundRect(4f, 4f, 796f, 634f, CornerRadius(22f))) }
    drawPath(body, Brush.verticalGradient(listOf(Color(0xFF38383C), Color(0xFF29292C), Color(0xFF1A1A1D)), 4f, 634f))
    if (!plain) clipPath(body) {
        brushing(Color.Black, MASTER_WIDTH, MASTER_HEIGHT, 0.05f, 29)
        drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.07f), Color.Transparent), Offset.Zero, Offset(320f, 420f)))
    }
    drawRoundRect(Color(0xFF8E8D92).copy(alpha = 0.5f), Offset(5f, 5f), Size(790f, 628f), CornerRadius(21f), style = Stroke(1.4f))
    drawRoundRect(Color.Black.copy(alpha = 0.55f), Offset(12f, 12f), Size(776f, 614f), CornerRadius(17f), style = Stroke(2f))
    // The recessed transport bay the reels mount in.
    drawRoundRect(Color(0xFF111113), Offset(BAY_X - 6f, BAY_Y - 6f), Size(BAY_W + 12f, BAY_H + 12f), CornerRadius(16f))
    drawRoundRect(
        Brush.verticalGradient(listOf(Color.Black, Color(0xFF45454A)), BAY_Y - 6f, BAY_Y + BAY_H + 6f),
        Offset(BAY_X - 6f, BAY_Y - 6f), Size(BAY_W + 12f, BAY_H + 12f), CornerRadius(16f), style = Stroke(2.5f),
    )
    // The meter panel: two bays and a speaker grille either side.
    drawRoundRect(Color(0xFF151517), Offset(40f, 482f), Size(720f, 140f), CornerRadius(12f))
    drawRoundRect(Color.White.copy(alpha = 0.08f), Offset(40f, 482f), Size(720f, 140f), CornerRadius(12f), style = Stroke(1f))
    for (x in listOf(220f, 404f)) drawRoundRect(Color(0xFF0A0A0B), Offset(x, 488f), Size(176f, 128f), CornerRadius(8f))
    for (left in listOf(66f, 608f)) {
        for (row in 0 until 9) {
            val y = 510f + row * 10f
            drawRoundRect(Color.Black, Offset(left, y), Size(126f, 4f), CornerRadius(2f))
            drawRoundRect(Color.White.copy(alpha = 0.06f), Offset(left, y + 4f), Size(126f, 1f))
        }
    }
    for (x in listOf(22f, 778f)) for (y in listOf(22f, 616f)) screw(Offset(x, y), 7f, Color(0xFF8D8B90))
}
