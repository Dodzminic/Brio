package com.music.bitchord.ui.player

import com.music.bitchord.ui.components.pacedFrame
import com.music.bitchord.ui.components.LocalMotionPace
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * The desktop Hardware Mode turntable: the shared record and tonearm on a machined platter, with a
 * record change the deck drives through [exchange] (0 → 1 over the change, 1 when idle).
 *
 * The change follows the master prompt: the arm lifts and returns to its rest as soon as it starts;
 * the platter coasts down (to 10 %), the old record lifts (25–35 %) and slides out (35–55 %), the new
 * one slides in (50–72 %) and settles on the spindle (72–80 %), then the platter spins up and the arm
 * glides back to the groove and lowers (from 80 %). [forward] is false for Previous, which runs the
 * slide the other way. Only the picture moves: playback is never held or changed by any of it.
 */
@Composable
fun HardwareTurntable(
    artwork: Any?,
    trackKey: String,
    isPlaying: Boolean,
    durationMs: Long,
    shown: () -> Float,
    onScrub: ((Float) -> Unit)?,
    onFinish: () -> Unit,
    onCancel: () -> Unit,
    exchange: () -> Float,
    forward: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    art: TurntableArt? = null,
) {
    val style by PlayerSettings.vinylAppearance.collectAsStateWithLifecycle()
    val reduced by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val blurReduced by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    var seeking by remember { mutableStateOf(false) }
    val records = remember { RecordHistory(trackKey, artwork) }
    val outgoing = remember(trackKey) { records.change(trackKey, artwork) }
    SideEffect { records.refresh(trackKey, artwork) }
    // Read through derivedStateOf so a change recomposes only when these flip, not on every frame.
    val landed by remember { derivedStateOf { exchange() >= SETTLED } }
    val swapping by remember { derivedStateOf { exchange() < 1f } }
    val oldGone by remember { derivedStateOf { exchange() >= OUT_END } }
    val away = if (forward) -1f else 1f

    Box(modifier) {
        if (art?.geometry == null) Canvas(Modifier.fillMaxSize()) {
            val g = RecordGeometry(size, wholeDisc = true)
            drawPlatter(g)
            drawArmBase(g)
        }
        PlatterRim(isPlaying && landed && !reduced, art)
        if (swapping && outgoing != null && !oldGone) {
            key("outgoing", outgoing.key) {
                VinylDisc(
                    outgoing.artwork, outgoing.key, style, accent, false, { 1f }, { false },
                    Modifier.fillMaxSize().graphicsLayer {
                        val t = exchange()
                        val slide = ease(t, LIFT_END, OUT_END)
                        translationY = away * slide * size.height * 0.95f
                        alpha = 1f - ease(t, OUT_END - 0.10f, OUT_END)
                    },
                    coastOnPause = true,
                    dropElevation = { ease(exchange(), LIFT_START, LIFT_END) },
                    wholeDisc = true, art = art, speed = PLATTER_SPEED,
                )
            }
        }
        key(trackKey) {
            VinylDisc(
                artwork, trackKey, style, accent, isPlaying && landed && !reduced, shown, { seeking },
                Modifier.fillMaxSize().graphicsLayer {
                    val t = exchange()
                    if (t < 1f && outgoing != null) {
                        val slide = ease(t, IN_START, IN_END)
                        translationY = -away * (1f - slide) * size.height * 0.95f
                        alpha = ease(t, IN_START, IN_START + 0.08f)
                    }
                },
                coastOnPause = true,
                dropElevation = {
                    val t = exchange()
                    if (t >= 1f || outgoing == null) 0f else 1f - ease(t, IN_END, SETTLED)
                },
                wholeDisc = true, art = art, speed = PLATTER_SPEED,
            )
        }
        VinylTonearm(
            shown, onScrub, onFinish, onCancel, { seeking = it }, reduced, blurReduced, { 0f },
            Modifier.fillMaxSize(),
            durationMs = durationMs,
            trackKey = trackKey,
            isPlaying = isPlaying,
            recordLanded = landed || reduced,
            wholeDisc = true, art = art,
        )
    }
}

/** Degrees a second: brisk enough to be seen from across the room, and slow enough to read the label. */
private const val PLATTER_SPEED = 50f

/** The dots on the platter's rim, running up and down with the record that lies on it. */
@Composable
private fun PlatterRim(spin: Boolean, art: TurntableArt?) {
    var turned by remember { mutableFloatStateOf(0f) }
    val rate = remember { Animatable(if (spin) PLATTER_SPEED else 0f) }
    val foreground = com.music.bitchord.ui.rememberIsForeground()
    val pace = LocalMotionPace.current.machineNanos
    val heavy = if (art != null) 4 else 1
    LaunchedEffect(spin, foreground) {
        if (spin) rate.animateTo(PLATTER_SPEED, tween(260 * heavy, easing = FastOutSlowInEasing)) else rate.animateTo(0f, tween(230 * heavy))
    }
    LaunchedEffect(spin, foreground, pace) {
        if (!foreground) return@LaunchedEffect
        var last = 0L
        do pacedFrame(pace) { now ->
            if (last != 0L) turned = (turned + rate.value * ((now - last) / 1e9f).coerceIn(0f, 0.1f)) % 360f
            last = now
        } while (spin || rate.value > 0f)
    }
    // A layer of its own, or the still machine is drawn again with every frame.
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        val own = art?.geometry?.invoke(size)
        if (own != null) strobeDots(own.center, own.radius * 1.0195f, own.radius * 0.0145f, turned)
        else RecordGeometry(size, wholeDisc = true).let { strobeDots(it.center, it.radius * 1.0385f, it.radius * 0.021f, turned) }
    }
}

private const val LIFT_START = 0.25f
private const val LIFT_END = 0.35f
private const val OUT_END = 0.55f
private const val IN_START = 0.50f
private const val IN_END = 0.72f
private const val SETTLED = 0.80f

private fun ease(t: Float, from: Float, to: Float) =
    FastOutSlowInEasing.transform(((t - from) / (to - from)).coerceIn(0f, 1f))

private class PressedRecord(val key: String, val artwork: Any?)

/** The record on the platter, and the one a change is taking off it. */
private class RecordHistory(key: String, artwork: Any?) {
    private var current = PressedRecord(key, artwork)

    fun change(key: String, artwork: Any?): PressedRecord? {
        if (current.key == key) return null
        val old = current
        current = PressedRecord(key, artwork)
        return old
    }

    fun refresh(key: String, artwork: Any?) {
        if (current.key == key) current = PressedRecord(key, artwork)
    }
}

/** A machined aluminium platter with a ribbed mat and the spindle, seen when the record is lifted off. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPlatter(g: RecordGeometry) {
    if (g.radius <= 0f) return
    val c = g.center
    val rim = g.radius * 1.07f
    drawCircle(Color.Black.copy(alpha = 0.55f), rim * 1.03f, c + Offset(0f, g.radius * 0.03f))
    drawCircle(
        Brush.sweepGradient(
            listOf(Color(0xFFE6E4E0), Color(0xFF6E6C71), Color(0xFFD5D3CF), Color(0xFF5E5C61), Color(0xFFE6E4E0)), c,
        ),
        rim, c,
    )
    drawCircle(Color.White.copy(alpha = 0.35f), rim, c, style = Stroke(g.radius * 0.006f))
    drawCircle(Color(0xFF141416), g.radius * 1.005f, c)
    var r = g.radius * 0.36f
    while (r < g.radius) {
        drawCircle(Color.White.copy(alpha = 0.035f), r, c, style = Stroke(g.radius * 0.012f))
        r += g.radius * 0.07f
    }
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFF0EEEA), Color(0xFF77757A)), c - Offset(g.radius * 0.01f, g.radius * 0.01f), g.radius * 0.03f),
        g.radius * 0.028f, c,
    )
}

/** The tonearm's round bearing plinth and the post the arm rests on, beneath the shared arm drawing. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawArmBase(g: RecordGeometry) {
    if (g.radius <= 0f) return
    val p = g.pivot
    val base = g.radius * 0.2f
    drawCircle(Color.Black.copy(alpha = 0.5f), base * 1.06f, p + Offset(base * 0.06f, base * 0.1f))
    drawCircle(Brush.radialGradient(listOf(Color(0xFF3A393E), Color(0xFF17161A)), p, base), base, p)
    drawCircle(
        Brush.sweepGradient(listOf(Color(0xFFD9D7D3), Color(0xFF5C5A60), Color(0xFFCFCDC9), Color(0xFF55535A), Color(0xFFD9D7D3)), p),
        base, p, style = Stroke(base * 0.12f),
    )
    for (i in 0 until 4) {
        val a = Math.toRadians(45.0 + i * 90.0)
        val at = p + Offset((kotlin.math.cos(a) * base * 0.78f).toFloat(), (kotlin.math.sin(a) * base * 0.78f).toFloat())
        drawCircle(Color(0xFF8E8C91), base * 0.06f, at)
    }
    // The rest post sits under the arm's resting line, just outside the record.
    val rest = p + (g.tip(-0.08f) - p) * 0.55f
    drawCircle(Color.Black.copy(alpha = 0.5f), g.radius * 0.03f, rest + Offset(g.radius * 0.006f, g.radius * 0.01f))
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFEDEBE7), Color(0xFF66646A)), rest - Offset(g.radius * 0.008f, g.radius * 0.008f), g.radius * 0.03f),
        g.radius * 0.026f, rest,
    )
}
