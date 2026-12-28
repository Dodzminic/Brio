package com.music.bitchord.ui.player

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.NerdStats
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin

/** The shape a stream's quality is drawn as. [LOSSY] is one wave; its words name the codec. */
enum class QualityForm { LOSSY, LOSSLESS, HI_RES, ATMOS }

/** Decided on the measured stream alone, never on what was asked for; null until there is one. */
fun NerdStats.Snapshot.qualityForm(): QualityForm? = when {
    isHiRes -> QualityForm.HI_RES
    isLossless -> QualityForm.LOSSLESS
    isDolbyAtmos -> QualityForm.ATMOS
    mimeType != null -> QualityForm.LOSSY
    else -> null
}

/** Brushed Platinum: the one place the quality icons' metals are named. */
internal object Platinum {
    val SatinSilver = Color(0xFFB8BDC5)
    val Polished = Color(0xFFE8ECF1)
    val PearlWhite = Color(0xFFF8FAFC)
    val CoolSteel = Color(0xFF98A6B8)
    val Titanium = Color(0xFFA6AFBC)
    val Graphite = Color(0xFF454B54)
}

enum class QualityFinish { PLATINUM, ALBUM, MONOCHROME }

/** An icon's colours: at rest, and the light that crosses it ([edge] either side of [core]). */
@Immutable
internal data class QualityInk(val rest: Color, val edge: Color, val core: Color)

internal fun qualityInk(
    finish: QualityFinish,
    accent: Color = Color.White,
    onLight: Boolean = false,
    foreground: Color = if (onLight) Color.Black else Color.White,
): QualityInk {
    val rest = if (onLight) Platinum.Graphite else Platinum.SatinSilver
    return when (finish) {
        QualityFinish.PLATINUM -> if (onLight) {
            // Light passing over dark metal: it lifts the graphite but never fades into the page.
            QualityInk(rest, lerp(rest, Platinum.CoolSteel, 0.3f), lerp(rest, Platinum.CoolSteel, 0.75f))
        } else {
            QualityInk(rest, Platinum.CoolSteel, Platinum.PearlWhite)
        }
        QualityFinish.ALBUM -> {
            // A dark or muddy cover is lifted (or, on a light page, lowered) until its light reads.
            val light = accent.luminance()
            val core = if (onLight) {
                lerp(accent, Color.Black, ((light - 0.25f) / light.coerceAtLeast(0.01f)).coerceIn(0f, 1f))
            } else {
                lerp(accent, Color.White, ((0.6f - light) / (1f - light).coerceAtLeast(0.01f)).coerceIn(0.1f, 0.85f))
            }
            QualityInk(rest, lerp(rest, core, 0.5f), core)
        }
        QualityFinish.MONOCHROME ->
            QualityInk(foreground.copy(alpha = 0.68f), foreground.copy(alpha = 0.5f), foreground)
    }
}

/** Every number a frame of the icon depends on. The defaults are the resting icon. */
internal class QualityPose(
    /** 0 is one wave, 1 is three. */
    var waves: Float = 0f,
    /** How far HI and RES have come in. */
    var letters: Float = 0f,
    var reveal: Float = 1f,
    /** How far the light has crossed, 0..1; at rest at either end. */
    var pass: Float = 0f,
    var passForm: QualityForm = QualityForm.LOSSY,
    var glow: Float = 1f,
    /** How much taller a wave rides under the light, as a share of its height. */
    var lift: Float = 0f,
    /** Whether the icon dims and the light draws it afresh as it crosses, rather than only passing over. */
    var redraws: Boolean = false,
) {
    fun restAs(form: QualityForm) = apply {
        waves = if (form == QualityForm.LOSSY) 0f else 1f
        letters = if (form == QualityForm.HI_RES) 1f else 0f
        reveal = 1f
        pass = 0f
    }
}

/** The quality icon at rest, for lists and read-outs: [height] tall and twice as wide in every form. */
@Composable
fun AudioQualityIcon(
    form: QualityForm,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 14.dp,
) {
    val drawing = remember { QualityDrawing() }
    val pose = remember(form) { QualityPose().restAs(form) }
    val ink = remember(color) { QualityInk(color, color, color) }
    Spacer(modifier.requiredSize(height * 2, height).drawBehind { drawing.draw(this, pose, ink) })
}

/**
 * Draws the three icons from one set of curves, in a box of [BOX_W] x [BOX_H] units, so any of them
 * can turn into any other. Keeps its paths and brushes: a frame rewinds them and allocates nothing.
 */
internal class QualityDrawing {
    private val wave = Path()
    private val hi = Path()
    private val res = Path()
    private var stroke = Stroke()
    private var letterStroke = Stroke()
    private var lettersFor = Triple(0f, 0f, 0f)
    private var light: Brush? = null
    private var lightInk: QualityInk? = null
    private var lightWidth = 0f

    fun draw(scope: DrawScope, pose: QualityPose, ink: QualityInk) = with(scope) {
        if (pose.reveal <= 0f) return@with
        val unit = min(size.width / BOX_W, size.height / BOX_H)
        if (unit <= 0f) return@with
        // Lines and letters are drawn a little heavier when tiny and finer when large.
        val tiny = ((30f - size.height) / 14f).coerceIn(0f, 1f)
        val large = ((size.height - 30f) / 60f).coerceIn(0f, 1f)
        // Small, the Hi-Res waves give way to letters big enough to read; large, they fill the box.
        val roomy = ((size.height - 30f) / 40f).coerceIn(0f, 1f)

        val w = pose.waves
        val l = pose.letters
        val squeeze = l * (1f - roomy)
        val half = mix(mix(31.3f, 27.6f, squeeze), 43.7f, 1f - w)
        val rise = mix(mix(18.2f, 14.8f, squeeze), 17f, 1f - w) * mix(0.35f, 1f, pose.reveal)
        val spread = mix(14.9f, 13.1f, squeeze) * w
        val centre = mix(50f, 45.2f, squeeze * w)
        val middle = mix(25f, 26.4f, squeeze * w)
        val overshoot = mix(0.25f, 0.1f, w)
        val thick = mix(mix(4.2f, 3.9f, l), 4.6f, 1f - w) + tiny * 0.8f - large * 0.7f
        if (stroke.width != thick * unit) {
            // Miter, not Round: Compose takes Round for a paint's default and leaves Skia on Miter
            // until some other join is drawn, which changed the edges between one frame and the next.
            stroke = Stroke(thick * unit, cap = StrokeCap.Round, join = StrokeJoin.Miter)
        }

        val moving = pose.pass > 0f && pose.pass < 1f
        val count = if (w > 0.001f) 3 else 1

        // The dimmed icon the light draws over; back to full by the end of the pass, so it ends at rest.
        val redrawing = moving && pose.redraws
        val dimmed = if (redrawing) DIM * pose.glow * ramp(pose.pass, 0f, 0.12f) else 0f

        /** Adds wave [index] to the path, only as far as [until] across the box. */
        fun trace(index: Int, shiftX: Float, head: Float, lift: Float, until: Float = Float.MAX_VALUE) {
            val at = if (count == 1) centre else centre + (index - 1) * spread
            // The first two waves end where they cross the next one and the third starts where it
            // crosses the second, however far apart they are, so no loose end shows on the way.
            val apart = spread / half * HALF_TURN
            val from = if (index == 2) (HALF_TURN - apart) / 2f else -overshoot
            val end = if (index < 2 && count == 3) (3f * HALF_TURN + apart) / 2f else TURN + overshoot
            val to = min(end, HALF_TURN + (until - at) / half * HALF_TURN)
            if (to <= from) return
            for (i in 0..STEPS) {
                val angle = from + (to - from) * i / STEPS
                val x = at + (angle - HALF_TURN) / HALF_TURN * half
                val near = if (lift > 0f) lift * exp(-((x - head) / 22f).let { it * it }) else 0f
                val y = middle - rise * (1f + near) * sin(angle)
                if (i == 0) wave.moveTo((x - shiftX) * unit, y * unit) else wave.lineTo((x - shiftX) * unit, y * unit)
            }
        }

        // One path for all the waves, so a translucent ink does not double up where they cross.
        wave.rewind()
        for (index in 0 until count) {
            val q = if (moving) pose.crossing(index) else 0f
            trace(index, 0f, headAt(q), pose.lift * pose.glow * bell(q))
        }
        drawPath(wave, ink.rest, alpha = pose.reveal * (1f - dimmed * (1f - ramp(pose.pass, 0.85f, 1f))), style = stroke)
        if (redrawing) {
            wave.rewind()
            for (index in 0 until count) {
                val q = pose.crossing(index)
                val head = headAt(q)
                trace(index, 0f, head, pose.lift * pose.glow * bell(q), until = head)
            }
            drawPath(wave, ink.rest, alpha = pose.reveal, style = stroke)
        }

        if (moving) {
            val brush = lightFor(ink, unit)
            for (index in 0 until count) {
                val q = pose.crossing(index)
                if (q <= 0f || q >= 1f) continue
                val head = headAt(q)
                wave.rewind()
                trace(index, head, head, pose.lift * pose.glow * bell(q), if (redrawing) head else Float.MAX_VALUE)
                // The brush stays put around zero and the canvas carries it along the wave.
                translate(left = head * unit) {
                    drawPath(wave, brush, alpha = pose.glow * pose.reveal * edgeFade(q), style = stroke)
                }
            }
        }

        if (l > 0f) {
            layLetters(size.width, size.height, unit, roomy)
            val hiLight = if (moving) pose.glow * bell(pose.pass / 0.4f) else 0f
            val resLight = if (moving) pose.glow * bell((pose.pass - 0.66f) / 0.34f) else 0f
            val lit = pose.passForm == QualityForm.HI_RES
            val hiAlpha = l * pose.reveal * (1f - dimmed * (1f - ramp(pose.pass, 0.1f, 0.2f)))
            val resAlpha = l * pose.reveal * (1f - dimmed * (1f - ramp(pose.pass, 0.66f, 0.8f)))
            drawPath(hi, if (lit) lerp(ink.rest, ink.core, hiLight) else ink.rest, alpha = hiAlpha, style = letterStroke)
            drawPath(res, if (lit) lerp(ink.rest, ink.core, resLight) else ink.rest, alpha = resAlpha, style = letterStroke)
        }
    }

    private fun lightFor(ink: QualityInk, unit: Float): Brush {
        val width = LIGHT_HALF * unit
        light?.let { if (lightInk == ink && lightWidth == width) return it }
        lightInk = ink
        lightWidth = width
        return Brush.linearGradient(
            0f to ink.edge.copy(alpha = 0f),
            0.24f to ink.edge,
            0.5f to ink.core,
            0.76f to ink.edge,
            1f to ink.edge.copy(alpha = 0f),
            start = Offset(-width, 0f),
            end = Offset(width, 0f),
        ).also { light = it }
    }

    /** HI in the lower left and RES in the upper right, as strokes set on whole pixels to stay crisp. */
    private fun layLetters(width: Float, height: Float, unit: Float, roomy: Float) {
        val key = Triple(width, height, unit)
        if (lettersFor == key) return
        lettersFor = key
        val cap = max(6f, round((16.5f - 6.3f * roomy) * unit))
        val line = max(1.1f, cap * 0.18f)
        letterStroke = Stroke(line, cap = StrokeCap.Butt, join = StrokeJoin.Miter)
        val o = line / 2f
        val gap = max(line, floor(cap * 0.24f))
        val h = round(cap * 0.80f)
        val wide = round(cap * 0.72f)
        val narrow = round(cap * 0.60f)

        val bottom = floor((height + (BOX_H - 2f * roomy) * unit) / 2f)
        val left = floor((width - BOX_W * unit) / 2f + 6.8f * roomy * unit)
        hi.rewind()
        val top = bottom - cap
        val bar = top + floor((cap - line) / 2f) + o
        hi.moveTo(left + o, top); hi.lineTo(left + o, bottom)
        hi.moveTo(left + h - o, top); hi.lineTo(left + h - o, bottom)
        hi.moveTo(left + line, bar); hi.lineTo(left + h - line, bar)
        hi.moveTo(left + h + gap + o, top); hi.lineTo(left + h + gap + o, bottom)

        res.rewind()
        val y = floor((height - (BOX_H - 7f * roomy) * unit) / 2f)
        val base = y + cap
        val mid = y + floor((cap - line) / 2f) + o
        var x = floor((width + BOX_W * unit) / 2f) - (wide + gap + narrow + gap + wide)
        // R
        val bowl = (mid - y - o) / 2f
        res.moveTo(x + o, base); res.lineTo(x + o, y + o); res.lineTo(x + wide - o - bowl, y + o)
        res.cubicTo(x + wide - o + bowl * 0.33f, y + o, x + wide - o + bowl * 0.33f, mid, x + wide - o - bowl, mid)
        res.lineTo(x + line, mid)
        res.moveTo(x + wide * 0.52f, mid); res.lineTo(x + wide - o, base)
        // E
        x += wide + gap
        res.moveTo(x + narrow, y + o); res.lineTo(x + o, y + o); res.lineTo(x + o, base - o); res.lineTo(x + narrow, base - o)
        res.moveTo(x + line, mid); res.lineTo(x + narrow - (if (cap > 9f) o else 0f), mid)
        // S
        x += narrow + gap
        val r = x + wide - o
        val s = x + o
        val t = y + o
        val b = base - o
        val c = (r + s) / 2f
        val third = (mid - t) / 2f
        res.moveTo(r, t + third * 0.9f)
        res.cubicTo(r - line * 0.2f, t + third * 0.2f, c + (r - c) * 0.5f, t, c, t)
        res.cubicTo(s + (c - s) * 0.35f, t, s, t + third * 0.35f, s, t + third)
        res.cubicTo(s, mid - third * 0.25f, s + (c - s) * 0.5f, mid - third * 0.1f, c, mid)
        res.cubicTo(r - (r - c) * 0.5f, mid + third * 0.1f, r, mid + third * 0.25f, r, b - third)
        res.cubicTo(r, b - third * 0.35f, r - (r - c) * 0.35f, b, c, b)
        res.cubicTo(s + (c - s) * 0.5f, b, s + line * 0.2f, b - third * 0.2f, s, b - third * 0.9f)
    }
}

/** How far the light has got along wave [index]: the lossless waves follow each other. */
internal fun QualityPose.crossing(index: Int): Float = when (passForm) {
    QualityForm.LOSSLESS -> (pass - 0.11f * index) / 0.78f
    // HI lights first, then the waves, then RES.
    QualityForm.HI_RES -> (pass - 0.18f - 0.05f * index) / 0.56f
    else -> pass
}.coerceIn(0f, 1f)

private fun headAt(q: Float): Float = mix(-LIGHT_HALF, BOX_W + LIGHT_HALF, eased(q))

/** 0 to 1, slow at both ends. */
private fun eased(q: Float): Float = (1f - cos(HALF_TURN * q)) / 2f

/** 0 at both ends and 1 half-way, so whatever it drives starts and ends at rest. */
internal fun bell(q: Float): Float = if (q <= 0f || q >= 1f) 0f else sin(PI.toFloat() * q).let { it * it }

/** 0 before [from], 1 after [to], and smooth between them. */
private fun ramp(at: Float, from: Float, to: Float): Float = eased(((at - from) / (to - from)).coerceIn(0f, 1f))

private fun edgeFade(q: Float): Float = min(1f, min(q, 1f - q) * 6f)

private fun mix(from: Float, to: Float, at: Float): Float = from + (to - from) * at

private const val BOX_W = 100f
private const val BOX_H = 50f
private const val LIGHT_HALF = 30f
private const val STEPS = 40

/** How much of the icon's strength is given up before the light draws it again. */
private const val DIM = 0.7f
private const val HALF_TURN = PI.toFloat()
private const val TURN = 2f * HALF_TURN
