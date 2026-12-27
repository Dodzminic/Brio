package com.music.bitchord.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.bitchord.ui.player.PlayerArtworkFrame
import com.music.bitchord.ui.player.PlayerArtworkSeekTrack
import kotlin.random.Random

/** The moulding of an opaque cassette: everything that differs between Studio and Classic. */
private class CassetteMaterial(
    val shell: List<Color>,
    val rim: Color,
    val bevelShadow: Color,
    val screw: Color,
    val lower: List<Color>,
    val holes: Color,
    val hub: Color,
    /** Fine horizontal brushing for metal, or a speckled grain for moulded plastic. */
    val brushed: Boolean,
    val texture: Color,
    val windowSurround: Color?,
)

private val studio = CassetteMaterial(
    shell = listOf(Color(0xFF45464B), Color(0xFF2C2D31), Color(0xFF1D1E21)),
    rim = Color(0xFF9A9CA3),
    bevelShadow = Color.Black,
    screw = Color(0xFF9EA0A6),
    lower = listOf(Color(0xFF2E2F33), Color(0xFF17171A)),
    holes = Color(0xFF0B0B0D),
    hub = Color(0xFFC9C9CE),
    brushed = true,
    texture = Color.White,
    windowSurround = Color(0xFF1B1B1E),
)

private val classic = CassetteMaterial(
    shell = listOf(Color(0xFFF3EBD7), Color(0xFFE7DCC2), Color(0xFFD3C5A6)),
    rim = Color(0xFFFFFAEC),
    bevelShadow = Color(0xFF6E6148),
    screw = Color(0xFFB9B3A6),
    lower = listOf(Color(0xFFE9DEC4), Color(0xFFCDBF9F)),
    holes = Color(0xFF231E1A),
    hub = Color(0xFFE6DCC6),
    brushed = false,
    texture = Color(0xFF6B5B3E),
    windowSurround = null,
)

private val classicBurgundy = Color(0xFF6E1F2D)

/** Studio and Classic: the same layers as the clear cassette, in an opaque shell. */
@Composable
internal fun OpaqueCassette(
    skin: CassetteSkin,
    plain: Boolean,
    frame: PlayerArtworkFrame,
    rotation: () -> TapeRotation,
    width: Dp,
    height: Dp,
) {
    val material = if (skin == CassetteSkin.CLASSIC) classic else studio
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            scale(size.width / CASSETTE_WIDTH, size.height / CASSETTE_HEIGHT, Offset.Zero) {
                opaqueHousing(material, plain)
            }
        }
        val labelShape = RoundedCornerShape(width * 0.016f)
        Box(
            Modifier.offset(width * 0.072f, height * 0.088f).size(width * 0.856f, height * 0.604f).clip(labelShape),
        ) {
            if (skin == CassetteSkin.CLASSIC) ClassicLabel(frame, plain, width, height) else StudioLabel(frame, plain, width, height)
        }
        Canvas(Modifier.fillMaxSize()) {
            scale(size.width / CASSETTE_WIDTH, size.height / CASSETTE_HEIGHT, Offset.Zero) {
                opaqueFront(material)
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            val radii = cassetteTape.radii(frame.shown(), frame.durationMs)
            val angles = rotation()
            scale(size.width / CASSETTE_WIDTH, size.height / CASSETTE_HEIGHT, Offset.Zero) {
                cassetteMechanism(
                    cassetteTape.normalizedRadius(radii.supply) * 55f,
                    cassetteTape.normalizedRadius(radii.takeUp) * 55f,
                    angles, material.hub,
                )
            }
        }
        PlayerArtworkSeekTrack(
            frame,
            Modifier.offset(width * 0.205f, height * 0.70f).size(width * 0.59f, height * 0.14f),
            engraved = true,
        )
    }
}

/** A silver label: the wordmark, and the title and artist written on its two lines. */
@Composable
private fun StudioLabel(frame: PlayerArtworkFrame, plain: Boolean, width: Dp, height: Dp) {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFFD9DADD), Color(0xFFEDEEF0), Color(0xFFC3C4C8), Color(0xFFB2B3B8))))
        if (!plain) brushing(Color.Black, size.width, size.height, 0.035f, 11)
        // Two ruled writing lines, engraved: a dark cut with a light lower lip.
        for (y in listOf(0.135f, 0.255f)) {
            val start = Offset(size.width * 0.29f, size.height * y)
            val end = Offset(size.width * 0.95f, size.height * y)
            drawLine(Color(0xFF55565B), start, end, 1.4f)
            drawLine(Color.White.copy(alpha = 0.7f), start + Offset(0f, 1.4f), end + Offset(0f, 1.4f), 1f)
        }
        drawRect(Color.Black.copy(alpha = 0.35f), style = Stroke(2f))
    }
    val ink = Color(0xFF2B2C30)
    Text(
        "BRIO", color = ink, fontWeight = FontWeight.Bold, letterSpacing = (width.value * 0.006f).sp,
        fontSize = (width.value * 0.034f).sp,
        modifier = Modifier.offset(width * 0.04f, height * 0.045f),
    )
    Text(
        frame.title, color = ink, fontWeight = FontWeight.Medium, fontSize = (width.value * 0.024f).sp,
        maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.offset(width * 0.255f, height * 0.035f).size(width * 0.56f, height * 0.05f),
    )
    Text(
        frame.artist, color = ink.copy(alpha = 0.8f), fontSize = (width.value * 0.021f).sp,
        maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.offset(width * 0.255f, height * 0.11f).size(width * 0.56f, height * 0.05f),
    )
}

/** An ivory label printed with the cover, two burgundy stripes through the tape window. */
@Composable
private fun ClassicLabel(frame: PlayerArtworkFrame, plain: Boolean, width: Dp, height: Dp) {
    Box(Modifier.fillMaxSize().background(Color(0xFFEFE4CC))) {
        Text(
            frame.artist, color = classicBurgundy, fontWeight = FontWeight.Medium,
            fontSize = (width.value * 0.027f).sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.TopEnd).offset(-width * 0.03f, height * 0.04f).size(width * 0.3f, height * 0.16f),
        )
        Text(
            frame.title, color = classicBurgundy.copy(alpha = 0.85f),
            fontSize = (width.value * 0.024f).sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomEnd).offset(-width * 0.03f, -height * 0.03f).size(width * 0.3f, height * 0.12f),
        )
        if (frame.artwork != null) {
            AsyncImage(
                frame.artwork, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                alignment = BiasAlignment(0f, -0.65f),
            )
        }
        Canvas(Modifier.fillMaxSize()) {
            // Printed, not glossy: a warm wash over the picture and a cream margin at its foot.
            drawRect(Color(0xFFF3E6C8).copy(alpha = 0.12f))
            drawRect(Brush.verticalGradient(0.72f to Color.Transparent, 1f to Color(0xFFEDE2C8).copy(alpha = 0.9f)))
            val band = size.height * 0.66f
            drawRect(Color(0xFFEFE4CC), Offset(0f, band - size.height * 0.07f), Size(size.width, size.height * 0.15f))
            drawRect(classicBurgundy, Offset(0f, band - size.height * 0.045f), Size(size.width, size.height * 0.05f))
            drawRect(classicBurgundy, Offset(0f, band + size.height * 0.03f), Size(size.width, size.height * 0.018f))
            if (!plain) grain(Color(0xFF6B5B3E), 0.05f, 400, 5, size.width, size.height)
            drawRect(Color(0xFF8C7B58).copy(alpha = 0.5f), style = Stroke(1.5f))
        }
        Text(
            "BRIO", color = classicBurgundy, fontWeight = FontWeight.Bold,
            letterSpacing = (width.value * 0.006f).sp, fontSize = (width.value * 0.034f).sp,
            modifier = Modifier.offset(width * 0.04f, height * 0.045f),
        )
    }
}

private fun DrawScope.opaqueHousing(m: CassetteMaterial, plain: Boolean) {
    for (i in 0..4) {
        roundRect(Color.Black.copy(alpha = 0.05f), 3f + i, 12f + i, 594f - i * 2, 339f - i, 25f - i)
    }
    val body = Path().apply {
        addRoundRect(RoundRect(8f, 7f, 592f, 341f, CornerRadius(22f)))
    }
    drawPath(body, Brush.verticalGradient(m.shell, 7f, 341f))
    if (!plain) clipPath(body) {
        if (m.brushed) brushing(m.texture, CASSETTE_WIDTH, 341f, 0.045f, 3) else grain(m.texture, 0.07f, 900, 7, CASSETTE_WIDTH, CASSETTE_HEIGHT)
        // A broad soft reflection across the upper face.
        drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent),
            Offset(0f, 0f), Offset(220f, 260f)))
    }
    roundRect(m.rim.copy(alpha = 0.55f), 9f, 8f, 582f, 332f, 21f, 1.4f)
    roundRect(m.bevelShadow.copy(alpha = 0.35f), 15f, 14f, 570f, 320f, 17f, 2f)
    roundRect(m.rim.copy(alpha = 0.18f), 19f, 18f, 562f, 312f, 14f, 1.2f)
    drawLine(m.rim.copy(alpha = 0.55f), Offset(28f, 11f), Offset(572f, 11f), 1.4f, StrokeCap.Round)
}

private fun DrawScope.opaqueFront(m: CassetteMaterial) {
    // The label sits in a shallow recess.
    roundRect(m.bevelShadow.copy(alpha = 0.45f), 41f, 29f, 518f, 218f, 11f, 2.2f)
    roundRect(m.rim.copy(alpha = 0.35f), 40f, 32f, 520f, 217f, 11f, 1f)
    m.windowSurround?.let { surround ->
        drawRoundRect(Brush.verticalGradient(listOf(surround, surround.copy(alpha = 0.85f)), 112f, 236f),
            Offset(104f, 104f), Size(392f, 140f), CornerRadius(70f))
        roundRect(Color.White.copy(alpha = 0.10f), 104f, 104f, 392f, 140f, 70f, 1f)
    }
    // The raised lower guard with its capstan holes and locating pins.
    val lower = Path().apply {
        moveTo(140f, 282f); lineTo(460f, 282f); lineTo(488f, 338f)
        lineTo(112f, 338f); close()
    }
    drawPath(lower, Brush.verticalGradient(m.lower, 282f, 338f))
    drawPath(lower, m.rim.copy(alpha = 0.45f), style = Stroke(1.4f))
    drawLine(m.bevelShadow.copy(alpha = 0.5f), Offset(142f, 284f), Offset(458f, 284f), 1.2f)
    for (x in listOf(161f, 439f)) {
        drawCircle(m.rim.copy(alpha = 0.35f), 10.5f, Offset(x, 318f))
        drawCircle(m.holes, 8.5f, Offset(x, 318f))
    }
    for (x in listOf(217f, 383f)) {
        roundRect(m.rim.copy(alpha = 0.30f), x - 10, 307f, 20f, 19f, 4f)
        roundRect(m.holes, x - 8, 309f, 16f, 15f, 3f)
    }
    screw(Offset(300f, 300f), 7f, m.screw)
    for (x in listOf(27f, 573f)) for (y in listOf(26f, 321f)) screw(Offset(x, y), 10f, m.screw)
}

/** Fine horizontal brushing, seeded so it never shimmers between draws. */
internal fun DrawScope.brushing(color: Color, width: Float, height: Float, strength: Float, seed: Int) {
    val random = Random(seed)
    var y = 0f
    while (y < height) {
        val alpha = strength * random.nextFloat()
        val tone = if (random.nextBoolean()) color else Color.White
        drawLine(tone.copy(alpha = alpha), Offset(0f, y), Offset(width, y), 0.8f)
        y += 1.1f + random.nextFloat() * 0.9f
    }
}

/** A sparse speckle for moulded plastic. */
internal fun DrawScope.grain(color: Color, strength: Float, count: Int, seed: Int, w: Float, h: Float) {
    val random = Random(seed)
    repeat(count) {
        drawCircle(color.copy(alpha = strength * random.nextFloat()), 0.6f + random.nextFloat() * 0.6f,
            Offset(random.nextFloat() * w, random.nextFloat() * h))
    }
}
