package com.music.bitchord.desktop

import kotlin.math.PI
import com.music.bitchord.radians
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.components.rememberPacedLoop
import com.music.bitchord.ui.player.AudioQualityIcon
import com.music.bitchord.ui.player.QualityForm
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import androidx.compose.ui.unit.Dp

// How the way of the sound is drawn: the score, the stages and the one lit line through them. What they say is each
// system's own, read from its own engine.

/** Green at the top, then lime, amber and red as the score falls; grey with nothing playing. */
internal fun scoreColor(score: Int?): Color = when {
    score == null -> Color(0xFFB8BEC8)
    score >= 95 -> GOOD_GREEN
    score >= 80 -> Color(0xFFA3E635)
    score >= 60 -> Color(0xFFFBBF24)
    else -> Color(0xFFF87171)
}

internal val GOOD_GREEN = Color(0xFF4ADE80)

/** Strong ease-out: quick to answer, soft to land. */
private val EaseOutStrong = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

private fun mutableFloatOf(value: Float): State<Float> = androidx.compose.runtime.mutableFloatStateOf(value)

/** One measurement. Nothing the engine cannot answer is listed at all, rather than shown as "—". */
@Composable
internal fun PipelineReading(label: String, value: String?, off: Boolean = false, good: Boolean = value == "Unchanged" || value == "Bypassed", /** On a phone nothing is cut short. */ whole: Boolean = false) {
    if (value.isNullOrBlank()) return
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The label keeps its room: a long value used to squeeze it to one character per line.
        Text(
            label,
            color = DesktopSecondary,
            style = MaterialTheme.typography.bodySmall,
            maxLines = if (whole) Int.MAX_VALUE else 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(0.9f),
        )
        Spacer(Modifier.width(12.dp))
        Row(Modifier.weight(1.1f), Arrangement.End, Alignment.CenterVertically) {

        if (good) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(GOOD_GREEN))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            value,
            color = when {
                off -> PanelInk.copy(alpha = 0.42f)
                good -> GOOD_GREEN.onPanel()
                else -> PanelInk
            },
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (off) FontWeight.Normal else FontWeight.Medium,
            textAlign = TextAlign.End,
            maxLines = if (whole) Int.MAX_VALUE else 2,
            overflow = TextOverflow.Ellipsis,
        )
        }
    }
}

/**
 * The way the sound takes: where each stage's card sits, the one unbroken line through all their
 * icons, and the clock the light on it runs on. Side by side it goes from icon to icon, turns down
 * inside the last card of a row, sweeps back under it and drops into the first icon of the next; in
 * one column it goes straight down.
 */
private class SignalRoute(val flow: State<Float>, private val icon: Float, private val edge: Float, private val corner: Float) {
    var root: LayoutCoordinates? = null
    val cards = mutableStateMapOf<Int, Rect>()

    class Way(val measure: PathMeasure, val length: Float, /** Each icon's middle, and how far along the line it is. */ val icons: List<Pair<Offset, Float>>, val holes: Path)

    val way: Way? by derivedStateOf {
        val at = cards.entries.sortedBy { it.key }.map { it.value }
        if (at.size < 2) return@derivedStateOf null
        val middles = at.map { Offset(it.left + icon, it.top + icon) }
        val path = Path().apply { moveTo(middles.first().x, middles.first().y) }
        fun soFar() = PathMeasure().apply { setPath(path, false) }.length
        val along = mutableListOf(0f)
        for (n in 1 until at.size) {
            val from = middles[n - 1]
            val to = middles[n]
            val card = at[n - 1]
            if (to.y > from.y && to.x < from.x) {
                val side = card.right - edge
                val gutter = (card.bottom + at[n].top) / 2f
                val turn = minOf(corner, at[n].top - card.bottom)
                path.lineTo(side - corner, from.y)
                path.cubicTo(side - corner * 0.45f, from.y, side, from.y + corner * 0.45f, side, from.y + corner)
                path.lineTo(side, gutter - turn)
                path.cubicTo(side, gutter - turn * 0.45f, side - turn * 0.45f, gutter, side - turn, gutter)
                path.lineTo(to.x + turn, gutter)
                path.cubicTo(to.x + turn * 0.45f, gutter, to.x, gutter + turn * 0.45f, to.x, gutter + turn)
            }
            path.lineTo(to.x, to.y)
            along += soFar()
        }
        val holes = Path().apply { middles.forEach { addOval(Rect(it, icon - edge * 0.35f)) } }
        Way(PathMeasure().apply { setPath(path, false) }, along.last(), middles.zip(along), holes)
    }

    /** The lights on the line by how far along it they are, a third of a lap apart; none when still. */
    fun heads(way: Way): List<Float> {
        val phase = flow.value
        return if (phase < 0f) emptyList() else List(LIGHTS) { (phase + it / LIGHTS.toFloat()) % 1f * way.length }
    }

    /** How lit stage [index] is, 0 to 1: quick to light as the sound arrives, slow to let go. */
    fun glow(index: Int): Float {
        val way = way ?: return 0f
        val here = way.icons.getOrNull(index)?.second ?: return 0f
        val near = corner * 2.2f
        val after = corner * 9f
        return heads(way).maxOfOrNull { head ->
            // The light that went past the end is still fading on the last stage as the next lap begins.
            val passed = head - here
            val late = passed + way.length
            fun lit(d: Float) = if (d < 0f) 1f + d / near else 1f - d / after
            maxOf(lit(passed), if (late < after) lit(late) else 0f)
        }?.coerceIn(0f, 1f)?.let(FastOutSlowInEasing::transform) ?: 0f
    }
}

private const val LIGHTS = 3

/** Draws [route]'s line over the cards and under their icons, growing with [reveal], with the light running along it. */
private fun Modifier.signalRoute(route: SignalRoute, color: Color, ink: Color, reveal: () -> Float): Modifier {
    val piece = Path()
    return onPlaced { route.root = it }.drawWithContent {
        drawContent()
        val way = route.way ?: return@drawWithContent
        fun stretch(from: Float, to: Float, tint: Color, width: Float, cap: StrokeCap = StrokeCap.Butt) {
            if (to <= 0f || from >= way.length || to <= from) return
            piece.reset()
            way.measure.getSegment(from.coerceAtLeast(0f), to.coerceAtMost(way.length), piece, true)
            drawPath(piece, tint, style = Stroke(width, cap = cap, join = StrokeJoin.Round))
        }
        clipPath(way.holes, ClipOp.Difference) {
            val shown = way.length * reveal()
            // A glass channel, and the quiet light always in it.
            stretch(0f, shown, ink.copy(alpha = 0.07f), 8.dp.toPx(), StrokeCap.Round)
            stretch(0f, shown, color.copy(alpha = 0.30f), 2.dp.toPx(), StrokeCap.Round)
            val tail = TAIL.toPx()
            val step = tail / TAIL_STEPS
            route.heads(way).forEach { at ->
                if (at > shown) return@forEach
                // Comes up out of the first stage and sinks into the last, so a lap never jumps.
                val seen = minOf(1f, at / tail * 2f, (way.length - at) / tail * 2f).coerceAtLeast(0f)
                for (n in 0 until TAIL_STEPS) {
                    val fade = 1f - n / TAIL_STEPS.toFloat()
                    val from = at - (n + 1) * step
                    val to = at - n * step
                    stretch(from, to, color.copy(alpha = 0.16f * fade * fade * seen), 8.dp.toPx())
                    stretch(from, to, color.copy(alpha = 0.95f * fade * seen), (1.2f + 1.8f * fade).dp.toPx())
                }
                val point = way.measure.getPosition(at)
                drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.55f * seen), color.copy(alpha = 0f)), point, 15.dp.toPx()), 15.dp.toPx(), point)
                drawCircle(lerp(color, Color.White, 0.7f).copy(alpha = seen), 2.4.dp.toPx(), point)
            }
        }
    }
}

private const val TAIL_STEPS = 12
private val TAIL = 130.dp

/** One stage of the way: what it does, its answer in one line, and the readings behind that. */
@Composable
private fun PipelineStage(stage: Stage, index: Int, route: SignalRoute, tone: Color, reveal: () -> Float, across: Boolean, turning: Boolean, modifier: Modifier) {
    val still = LocalReduceMotion.current
    val shown = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!still) {
            kotlinx.coroutines.delay(50L + index * 60L)
            shown.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 260f))
        }
    }
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val near by animateFloatAsState(if (hovered) 1f else 0f, tween(220, easing = EaseOutStrong), label = "stageHover")
    val ink = PanelInk
    val icon = @Composable {
        Box(
            Modifier.size(STAGE_ICON).graphicsLayer {
                // Each icon wakes as the line first reaches it, then swells a little with every light.
                val here = route.way?.let { way -> way.icons.getOrNull(index)?.let { it.second / way.length } } ?: 0f
                val awake = if (still) 1f else ((reveal() * 1.08f - here) * 13f).coerceIn(0f, 1f)
                val size = 0.72f + 0.28f * EaseOutStrong.transform(awake) + 0.07f * route.glow(index)
                scaleX = size
                scaleY = size
                alpha = 0.35f + 0.65f * awake
            }.clip(CircleShape).background(Brush.verticalGradient(listOf(lerp(tone, Color.White, 0.22f), tone))),
            contentAlignment = Alignment.Center,
        ) { Icon(stage.icon, null, tint = PanelPaper.copy(alpha = 0.88f), modifier = Modifier.size(19.dp)) }
    }
    val words = @Composable {
        Text(stage.title, color = DesktopSecondary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium, maxLines = 1)
        // A new answer rises into the old one's place.
        AnimatedContent(
            stage.answer ?: "–",
            transitionSpec = {
                if (still) fadeIn(tween(90)) togetherWith fadeOut(tween(90))
                else (fadeIn(tween(280)) + slideInVertically(tween(320, easing = EaseOutStrong)) { it / 2 }) togetherWith (fadeOut(tween(140)) + slideOutVertically(tween(200)) { -it / 3 })
            },
            label = "answer",
        ) { answer ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    answer,
                    Modifier.weight(1f, fill = false),
                    color = PanelInk,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, lineHeight = 23.sp, letterSpacing = (-0.2).sp),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = if (stage.whole) 3 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (stage.quality != null && stage.quality != QualityForm.ATMOS) {
                    Spacer(Modifier.width(9.dp))
                    AudioQualityIcon(stage.quality, DesktopSecondary, height = 16.dp)
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        stage.rows()
    }
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier
            // Outside the arrival's own movement, so the line knows where the card will stand.
            .onGloballyPositioned { card -> route.root?.takeIf { it.isAttached }?.let { route.cards[index] = Rect(it.localPositionOf(card, Offset.Zero), card.size.toSize()) } }
            .graphicsLayer {
                val size = 0.965f + 0.035f * shown.value
                alpha = shown.value.coerceIn(0f, 1f)
                scaleX = size
                scaleY = size
                translationY = (1f - shown.value) * 14.dp.toPx()
            }
            .clip(shape)
            .drawBehind {
                val lit = route.glow(index)
                val round = CornerRadius(20.dp.toPx())
                drawRect(ink.copy(alpha = 0.045f + 0.03f * near))
                // The light spills from the icon over the card and fades with it.
                if (lit > 0f) {
                    val middle = Offset(STAGE_MIDDLE.toPx(), STAGE_MIDDLE.toPx())
                    val halo = STAGE_ICON.toPx() * 1.05f
                    drawRect(Brush.radialGradient(listOf(tone.copy(alpha = 0.17f * lit), tone.copy(alpha = 0f)), middle, size.width * 0.85f))
                    drawCircle(Brush.radialGradient(listOf(tone.copy(alpha = 0.55f * lit), tone.copy(alpha = 0f)), middle, halo), halo, middle)
                }
                // Lit from above, as glass is.
                drawRoundRect(
                    Brush.verticalGradient(listOf(ink.copy(alpha = 0.17f + 0.10f * near), ink.copy(alpha = 0.05f + 0.05f * near))),
                    cornerRadius = round, style = Stroke(1.dp.toPx()),
                )
            }
            .hoverable(hover)
            .padding(STAGE_PAD),
    ) {
        if (across) {
            // The line runs down the right of a turning card, so its words keep clear of it.
            Column(Modifier.fillMaxWidth().padding(end = if (turning) STAGE_EDGE else 0.dp)) {
                icon()
                Spacer(Modifier.height(9.dp))
                words()
            }
        } else {
            Row(Modifier.fillMaxWidth()) {
                icon()
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) { words() }
            }
        }
    }
}

private val STAGE_ICON = 36.dp
private val STAGE_PAD = 14.dp
/** From a card's corner to the middle of its icon, both ways. */
private val STAGE_MIDDLE = STAGE_PAD + STAGE_ICON / 2
/** How far inside its card the line turns down. */
private val STAGE_EDGE = 18.dp

internal class Stage(val title: String, val icon: ImageVector, val answer: String?, val quality: QualityForm? = null, val whole: Boolean = false, val rows: @Composable () -> Unit)

/** The stages side by side where there is width for it, one under another where there is not; the lights rest while nothing [moves]. */
@Composable
internal fun PipelineFlow(stages: List<Stage>, tone: Color, moves: Boolean, columns: (Dp) -> Int = { if (it >= 720.dp) 3 else 1 }) {
    val still = LocalReduceMotion.current
    val flow = if (still) remember { mutableFloatOf(-1f) } else rememberPacedLoop(9000, moves)
    val reveal = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { if (!still) reveal.animateTo(1f, tween(1500, delayMillis = 180, easing = CubicBezierEasing(0.45f, 0f, 0.15f, 1f))) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val across = columns(maxWidth)
        val density = LocalDensity.current
        val route = remember(flow, across, density) { with(density) { SignalRoute(flow, STAGE_MIDDLE.toPx(), STAGE_EDGE.toPx(), 22.dp.toPx()) } }
        Column(Modifier.fillMaxWidth().signalRoute(route, tone, PanelInk) { reveal.value }) {
            stages.chunked(across).forEachIndexed { line, row ->
                if (line > 0) Spacer(Modifier.height(if (across > 1) 34.dp else 12.dp))
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(16.dp)) {
                    row.forEachIndexed { at, stage ->
                        val turning = across > 1 && at == across - 1 && line * across + at < stages.lastIndex
                        PipelineStage(stage, line * across + at, route, tone, { reveal.value }, across > 1, turning, Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
        }
    }
}

/** The score, the one sentence about the whole path, and every fact behind both. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PathSummary(score: Int?, tone: Color, state: String, detail: String, /** Each with the points it costs. */ reasons: List<Pair<String, Int>>, note: String, moves: Boolean, /** The words under the ring, where they would have no room beside it. */ stacked: Boolean = false) {
    val ink = PanelInk
    // Two soft lights drift behind the words, one lap in eighteen seconds.
    val drift = if (LocalReduceMotion.current) remember { mutableFloatOf(0.1f) } else rememberPacedLoop(18_000, moves)
    val frame = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(24.dp))
        .drawBehind {
            val turn = drift.value * 2f * PI.toFloat()
            fun light(x: Float, y: Float, reach: Float, strength: Float) {
                val at = Offset(size.width * x, size.height * y)
                drawRect(Brush.radialGradient(listOf(tone.copy(alpha = strength), tone.copy(alpha = 0f)), at, size.width * reach))
            }
            drawRect(ink.copy(alpha = 0.035f))
            light(0.10f + 0.05f * cos(turn), 0.45f + 0.35f * sin(turn), 0.42f, 0.24f)
            light(0.74f + 0.16f * sin(turn), 0.30f + 0.50f * cos(turn), 0.38f, 0.13f)
            drawRoundRect(
                Brush.verticalGradient(listOf(ink.copy(alpha = 0.19f), ink.copy(alpha = 0.06f))),
                cornerRadius = CornerRadius(24.dp.toPx()), style = Stroke(1.dp.toPx()),
            )
        }
        .padding(horizontal = 18.dp, vertical = 12.dp)
    val heading = @Composable {
        Text("Fidelity", color = DesktopSecondary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                state,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp, lineHeight = 27.sp, letterSpacing = (-0.3).sp, fontWeight = FontWeight.SemiBold),
                color = PanelInk,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (score == 100) Icon(Icons.Rounded.CheckCircle, null, tint = tone, modifier = Modifier.padding(start = 8.dp).size(18.dp))
        }
    }
    val rest = @Composable {
        Text(
            detail,
            Modifier.padding(top = 2.dp), PanelInk.copy(alpha = 0.74f), style = MaterialTheme.typography.bodySmall,
        )
        if (reasons.isNotEmpty()) FlowRow(Modifier.padding(top = 7.dp), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) {
            reasons.forEach { (reason, points) ->
                Row(
                    Modifier.clip(CircleShape).background(PanelInk.copy(alpha = 0.075f)).padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(reason, style = MaterialTheme.typography.labelMedium, color = PanelInk.copy(alpha = 0.86f))
                    if (points > 0) Text("−$points", Modifier.padding(start = 7.dp), tone, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
        Text(
            note,
            Modifier.padding(top = 7.dp), PanelInk.copy(alpha = 0.58f), style = MaterialTheme.typography.labelSmall,
        )
    }
    if (stacked) Column(frame) {
        Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            FidelityRing(score, tone, moves)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) { heading() }
        }
        rest()
    } else Row(frame, verticalAlignment = Alignment.CenterVertically) {
        FidelityRing(score, tone, moves)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) { heading(); rest() }
    }
}

/** The score on a ring: it counts up when the panel opens and then follows. */
@Composable
private fun FidelityRing(score: Int?, accent: Color, moves: Boolean) {
    val still = LocalReduceMotion.current
    val ink = PanelInk
    val target = (score ?: 0).toFloat()
    val animated = remember { Animatable(if (still) target else 0f) }
    LaunchedEffect(target) {
        if (still) animated.snapTo(target) else animated.animateTo(target, tween(900, easing = EaseOutStrong))
    }
    // A slow breath of light behind a proven 100; nothing for anything less.
    val glow = if (score == 100 && !still) {
        val breath = rememberPacedLoop(3600, moves)
        remember(breath) { derivedStateOf { 0.55f + 0.45f * FastOutSlowInEasing.transform(1f - abs(1f - 2f * breath.value)) } }
    } else {
        remember { mutableFloatOf(0.75f) }
    }
    Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = 7.dp.toPx()
            val inset = stroke / 2f + 3.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)
            val radius = arcSize.width / 2f
            val centre = Offset(size.width / 2f, size.height / 2f)
            // Ticks every tenth of the way, lit up to the score.
            for (i in 0..10) {
                val angle = radians(135.0 + 27.0 * i)
                val lit = i * 10 <= animated.value
                val outer = radius + stroke / 2f + 2.5.dp.toPx()
                val inner = outer - 2.5.dp.toPx()
                drawLine(
                    if (lit) accent.copy(alpha = 0.8f) else ink.copy(alpha = 0.16f),
                    Offset(centre.x + inner * cos(angle).toFloat(), centre.y + inner * sin(angle).toFloat()),
                    Offset(centre.x + outer * cos(angle).toFloat(), centre.y + outer * sin(angle).toFloat()),
                    strokeWidth = 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            drawArc(
                color = ink.copy(alpha = 0.10f), startAngle = 135f, sweepAngle = 270f,
                useCenter = false, topLeft = topLeft, size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            val sweep = 270f * (animated.value / 100f).coerceIn(0f, 1f)
            if (sweep > 0f) {
                drawArc(
                    color = accent.copy(alpha = 0.16f * glow.value), startAngle = 135f, sweepAngle = sweep,
                    useCenter = false, topLeft = topLeft, size = arcSize,
                    style = Stroke(width = stroke * 2.6f, cap = StrokeCap.Round),
                )
                // Brighter toward the end of the arc, so it reads as filling up.
                rotate(135f) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            0f to accent.copy(alpha = 0.45f),
                            (sweep / 360f).coerceAtLeast(0.01f) to accent,
                            1f to accent,
                            center = centre,
                        ),
                        startAngle = 0f, sweepAngle = sweep,
                        useCenter = false, topLeft = topLeft, size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                }
                val end = radians(135.0 + sweep)
                val tip = Offset(centre.x + radius * cos(end).toFloat(), centre.y + radius * sin(end).toFloat())
                drawCircle(accent.copy(alpha = 0.35f * glow.value), radius = stroke * 1.1f, center = tip)
                drawCircle(Color.White, radius = stroke * 0.32f, center = tip)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (score == null) "–" else animated.value.roundToInt().toString(),
                style = MaterialTheme.typography.headlineMedium.copy(fontSize = 30.sp, fontWeight = FontWeight.W800),
                color = accent,
            )
            Text("/ 100", Modifier.offset(y = (-3).dp), ink.copy(alpha = 0.5f), style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp))
        }
    }
}
