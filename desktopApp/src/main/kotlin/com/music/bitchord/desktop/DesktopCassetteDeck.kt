package com.music.bitchord.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp

private const val DECK_WIDTH = 860f
private const val DECK_HEIGHT = 500f

/** The cassette well, in deck units. The exchange is clipped to it; the deck never moves. */
private const val WELL_X = 34f
private const val WELL_Y = 58f
private const val WELL_W = 586f
private const val WELL_H = 392f

/**
 * The Deck skin: a fixed graphite cassette deck with a recessed well and stereo VU meters. Every
 * other skin passes [content] straight through with the caller's modifier.
 */
@Composable
internal fun CassetteDeckFrame(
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
        val width = minOf(maxWidth * 0.98f, maxHeight * 0.94f * (DECK_WIDTH / DECK_HEIGHT))
        val height = width * (DECK_HEIGHT / DECK_WIDTH)
        fun x(units: Float): Dp = width * (units / DECK_WIDTH)
        Box(Modifier.size(width, height)) {
            Canvas(Modifier.fillMaxSize()) {
                scale(size.width / DECK_WIDTH, size.height / DECK_HEIGHT, Offset.Zero) { deckHousing(plain) }
            }
            content(
                Modifier.offset(x(WELL_X), x(WELL_Y)).size(x(WELL_W), x(WELL_H))
                    .clip(RoundedCornerShape(x(10f))),
            )
            Canvas(Modifier.fillMaxSize()) {
                scale(size.width / DECK_WIDTH, size.height / DECK_HEIGHT, Offset.Zero) { deckWellGlass(plain) }
            }
            Text(
                "BRIO", color = Color(0xFFCFCDC8), fontWeight = FontWeight.Bold,
                letterSpacing = (width.value * 0.004f).sp, fontSize = (width.value * 0.024f).sp,
                modifier = Modifier.offset(x(40f), x(17f)),
            )
            VuMeterDial(needles.left, plain, Modifier.offset(x(648f), x(93f)).size(x(180f), x(132f)))
            VuMeterDial(needles.right, plain, Modifier.offset(x(648f), x(279f)).size(x(180f), x(132f)))
            Text(
                "L", color = Color(0xFF9C9A95), fontSize = (width.value * 0.016f).sp,
                modifier = Modifier.offset(x(733f), x(226f)),
            )
            Text(
                "R", color = Color(0xFF9C9A95), fontSize = (width.value * 0.016f).sp,
                modifier = Modifier.offset(x(733f), x(411f)),
            )
        }
    }
}

private fun DrawScope.deckHousing(plain: Boolean) {
    for (i in 0..5) {
        drawRoundRect(Color.Black.copy(alpha = 0.06f), Offset(4f + i, 12f + i), Size(852f - i * 2, 486f - i), CornerRadius(24f - i))
    }
    val body = Path().apply { addRoundRect(RoundRect(4f, 4f, 856f, 494f, CornerRadius(22f))) }
    drawPath(body, Brush.verticalGradient(listOf(Color(0xFF3B3B3F), Color(0xFF2A2A2D), Color(0xFF1B1B1E)), 4f, 494f))
    if (!plain) clipPath(body) {
        brushing(Color.Black, DECK_WIDTH, DECK_HEIGHT, 0.05f, 17)
        drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.07f), Color.Transparent), Offset.Zero, Offset(300f, 380f)))
    }
    drawRoundRect(Color(0xFF8E8D92).copy(alpha = 0.55f), Offset(5f, 5f), Size(850f, 488f), CornerRadius(21f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.4f))
    drawRoundRect(Color.Black.copy(alpha = 0.55f), Offset(12f, 12f), Size(836f, 474f), CornerRadius(17f), style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
    // The recessed well: a dark bevel stepping down into the compartment.
    drawRoundRect(Color(0xFF0C0C0E), Offset(WELL_X - 10f, WELL_Y - 10f), Size(WELL_W + 20f, WELL_H + 20f), CornerRadius(16f))
    drawRoundRect(
        Brush.verticalGradient(listOf(Color.Black, Color(0xFF3A3A3F)), WELL_Y - 10f, WELL_Y + WELL_H + 10f),
        Offset(WELL_X - 10f, WELL_Y - 10f), Size(WELL_W + 20f, WELL_H + 20f), CornerRadius(16f),
        style = androidx.compose.ui.graphics.drawscope.Stroke(3f),
    )
    drawRoundRect(Color(0xFF141416), Offset(WELL_X, WELL_Y), Size(WELL_W, WELL_H), CornerRadius(10f))
    // Recessed meter bays.
    for (y in listOf(76f, 262f)) {
        drawRoundRect(Color(0xFF0D0D0F), Offset(642f, y), Size(192f, 166f), CornerRadius(10f))
        drawRoundRect(Color(0xFF55545A).copy(alpha = 0.6f), Offset(642f, y + 165f), Size(192f, 1.2f), CornerRadius(1f))
    }
    // Transport keys under the well.
    for ((index, x) in listOf(230f, 330f, 430f).withIndex()) {
        drawRoundRect(Color(0xFF0E0E10), Offset(x - 2f, 468f), Size(84f, 22f), CornerRadius(4f))
        drawRoundRect(
            Brush.verticalGradient(listOf(Color(0xFF4A4A4F), Color(0xFF26262A)), 469f, 488f),
            Offset(x, 469f), Size(80f, 18f), CornerRadius(3f),
        )
        if (index == 1) drawRoundRect(Color(0xFFE09A3A).copy(alpha = 0.75f), Offset(x + 34f, 476f), Size(12f, 4f), CornerRadius(2f))
    }
    for (x in listOf(22f, 838f)) for (y in listOf(22f, 476f)) screw(Offset(x, y), 7f, Color(0xFF8D8B90))
}

/** A faint smoked-glass door over the well, drawn above the moving cassette. */
private fun DrawScope.deckWellGlass(plain: Boolean) {
    if (!plain) drawRoundRect(
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.08f), Color.Transparent, Color.White.copy(alpha = 0.03f)),
            Offset(WELL_X, WELL_Y), Offset(WELL_X + WELL_W, WELL_Y + WELL_H)),
        Offset(WELL_X, WELL_Y), Size(WELL_W, WELL_H), CornerRadius(10f),
    )
    drawRoundRect(Color.White.copy(alpha = 0.10f), Offset(WELL_X, WELL_Y), Size(WELL_W, WELL_H), CornerRadius(10f),
        style = androidx.compose.ui.graphics.drawscope.Stroke(1f))
}
