package com.music.bitchord.ui.player

import com.music.bitchord.nanoTime
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.music.bitchord.data.NerdStats
import com.music.bitchord.ui.components.LocalLightSurface
import com.music.bitchord.ui.components.LocalMotionPace
import com.music.bitchord.ui.components.pacedRun
import com.music.bitchord.sharedui.resources.*
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

enum class QualityMotionStyle { OFF, SUBTLE, EXPRESSIVE }

/** How the playing quality's icon moves and shines. */
@Immutable
data class QualityMotionPrefs(
    val style: QualityMotionStyle = QualityMotionStyle.EXPRESSIVE,
    val intervalMs: Long = 3_000L,
    val finish: QualityFinish = QualityFinish.PLATINUM,
    /** Reduce animation, Performance mode or Windows' own setting: nothing decorative moves. */
    val still: Boolean = false,
    /** The cover's colour, for [QualityFinish.ALBUM]. */
    val accent: Color = Color.White,
) {
    val moves: Boolean get() = !still && style != QualityMotionStyle.OFF
}

/** What playback is doing, as far as the quality indicator cares. */
enum class PlaybackPhase { PLAYING, PAUSED, LOADING, BUFFERING, ERROR }

/** What the spinner is for. */
enum class QualityWait { LOADING, BUFFERING, PREPARING }

/** What to show: a confirmed quality, or none yet, and what is being waited for beside it. */
data class QualityReading(val form: QualityForm?, val wait: QualityWait?)

/**
 * The one decision behind every indicator. [measured] is the stream being decoded, so a better copy
 * that is only being looked for can add a spinner but can never change the quality named.
 */
fun qualityReading(measured: NerdStats.Snapshot?, phase: PlaybackPhase, preparing: Boolean): QualityReading {
    val form = measured?.qualityForm()
    val wait = when (phase) {
        PlaybackPhase.ERROR -> null
        PlaybackPhase.LOADING -> when {
            form != null -> QualityWait.BUFFERING
            // Before the first sound: the best copy is being chosen, and no quality is named yet.
            preparing -> QualityWait.PREPARING
            else -> QualityWait.LOADING
        }
        PlaybackPhase.BUFFERING -> QualityWait.BUFFERING
        else -> QualityWait.PREPARING.takeIf { preparing && form != null && form != QualityForm.HI_RES }
    }
    return QualityReading(form, wait)
}

/** Length of one decorative pass: Gentle, Harmonic and Precision Flow. One that redraws takes longer. */
internal fun flowMillis(form: QualityForm, style: QualityMotionStyle): Int = when (form) {
    QualityForm.LOSSLESS -> 1_000
    QualityForm.HI_RES -> 1_200
    else -> 800
} + if (style == QualityMotionStyle.EXPRESSIVE) 300 else 0

/** The moving parts of one indicator. Only [draw]'s own node reads them, so a frame is one redraw. */
@Stable
internal class QualityMotion(form: QualityForm?, song: String) {
    private val resting = QualityPose().restAs(form ?: QualityForm.LOSSY)
    private val waves = Animatable(resting.waves)
    private val letters = Animatable(resting.letters)
    private val reveal = Animatable(if (form.drawn) 1f else 0f)
    private var pass by mutableFloatStateOf(0f)
    private var glow by mutableFloatStateOf(1f)
    private var lift by mutableFloatStateOf(0f)
    private var passForm = QualityForm.LOSSY
    private var redraws by mutableStateOf(false)
    private var shownForm = form
    private var shownSong = song

    /** This frame's pose, written over the one object. */
    fun pose(): QualityPose = resting.also {
        it.waves = waves.value
        it.letters = letters.value
        it.reveal = reveal.value
        it.pass = pass
        it.passForm = passForm
        it.glow = glow
        it.lift = lift
        it.redraws = redraws
    }

    /** How far the light has crossed the words, which it reaches as it leaves the icon; 0 at rest. */
    val overWords: Float get() = if (redraws) ((pass - 0.4f) / 0.6f).coerceIn(0f, 1f) % 1f else 0f
    val wordsGlow: Float get() = glow

    /** Dims a pass that was cut short, so the next thing starts from the resting icon. */
    suspend fun settle() {
        if (pass > 0f) animate(glow, 0f, animationSpec = tween(120)) { value, _ -> glow = value }
        pass = 0f
        glow = 1f
    }

    /** [confirming] is the short pass that ends an upgrade: the light alone, over waves still settling. */
    suspend fun flow(form: QualityForm, style: QualityMotionStyle, periodNanos: Long, confirming: Boolean = false) {
        val expressive = style == QualityMotionStyle.EXPRESSIVE
        val millis = if (confirming) 460 else flowMillis(form, style)
        passForm = form
        redraws = expressive && !confirming
        lift = if (expressive) 0.2f else 0.09f
        glow = if (expressive) 1f else 0.86f
        pacedRun(millis, periodNanos) { pass = it }
        pass = 0f
        glow = 1f
    }

    /**
     * Brings the icon to [form]. A change within [song] is a stream that was really swapped, so one
     * icon turns into the other; anything else is a new song, and its icon simply appears. Safe to
     * call again half-way: it carries on from what is on screen. True after a step up, which has
     * already had its light.
     */
    suspend fun show(song: String, form: QualityForm?, prefs: QualityMotionPrefs, periodNanos: Long = 0L): Boolean {
        val before = shownForm
        val sameSong = song == shownSong
        shownForm = form
        shownSong = song
        settle()
        if (!form.drawn) {
            reveal.snapTo(0f)
            return false
        }
        val toWaves = if (form == QualityForm.LOSSY) 0f else 1f
        val toLetters = if (form == QualityForm.HI_RES) 1f else 0f
        if (!prefs.moves) {
            waves.snapTo(toWaves)
            letters.snapTo(toLetters)
            reveal.snapTo(1f)
            return false
        }
        if (!before.drawn || (!sameSong && before != form)) {
            waves.snapTo(toWaves)
            letters.snapTo(toLetters)
            reveal.snapTo(0f)
        }
        val up = sameSong && before.drawn && form!!.ordinal > before!!.ordinal
        val threeWaves = waves.value > 0.99f
        coroutineScope {
            launch { reveal.glideTo(1f, tween(420, easing = FastOutSlowInEasing)) }
            launch { waves.glideTo(toWaves, tween(if (up) 480 else 650, easing = FastOutSlowInEasing)) }
            launch {
                letters.glideTo(toLetters, tween(if (up) 340 else 280, delayMillis = if (up && !threeWaves) 300 else 60))
            }
            // The light is for a step up only: falling back is not something to celebrate.
            if (up) {
                delay(330)
                flow(form!!, prefs.style, periodNanos, confirming = true)
            }
        }
        return up
    }
}

/**
 * Carries the icon's light on across the words. They are translucent, so the light is a second copy
 * of them laid over the first, seen only where it is passing.
 */
private fun Modifier.litBy(motion: QualityMotion): Modifier = drawWithCache {
    val half = 34.dp.toPx()
    val light = Brush.linearGradient(
        0f to Color.Transparent, 0.5f to Color.White, 1f to Color.Transparent,
        start = Offset(-half, 0f), end = Offset(half, 0f),
    )
    val layer = Paint()
    onDrawWithContent {
        drawContent()
        val at = motion.overWords
        if (at > 0f) {
            layer.alpha = motion.wordsGlow
            val canvas = drawContext.canvas
            canvas.saveLayer(Rect(Offset.Zero, size), layer)
            repeat(2) { drawContent() }
            val x = -half + (size.width + 2 * half) * at
            translate(left = x) { drawRect(light, Offset(-x, 0f), size, blendMode = BlendMode.DstIn) }
            canvas.restore()
        }
    }
}

/** Runs only when there is somewhere to go: [Animatable] would draw every frame of standing still. */
private suspend fun Animatable<Float, AnimationVector1D>.glideTo(target: Float, spec: AnimationSpec<Float>) {
    if (value != target) animateTo(target, spec)
}

private val QualityForm?.drawn: Boolean get() = this != null && this != QualityForm.ATMOS

/**
 * The quality now playing: icon, words, and a small spinner while something is on its way. The icon
 * box never changes size, so nothing beside it moves while it animates.
 */
@Composable
internal fun AudioQualityIndicator(
    song: String,
    reading: QualityReading,
    text: String,
    playing: Boolean,
    prefs: QualityMotionPrefs,
    style: TextStyle,
    modifier: Modifier = Modifier,
    iconHeight: Dp = 18.dp,
    /** Off, the icon stands alone and [text] is only spoken. */
    showText: Boolean = true,
    /** Off while something covers it: the spinner waits too. */
    onScreen: Boolean = true,
) {
    val form = reading.form
    val motion = remember { QualityMotion(form, song) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val decorates = playing && prefs.moves && form.drawn
    val pace = LocalMotionPace.current.decorNanos
    LaunchedEffect(song, form, decorates, prefs.moves, prefs.style, prefs.intervalMs, pace) {
        val justLit = motion.show(song, form, prefs, pace)
        if (!decorates || form == null) return@LaunchedEffect
        val rest = prefs.intervalMs - flowMillis(form, prefs.style)
        // Stops with the window: minimised or in the tray, nothing is left running.
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            motion.settle()
            // The first pass comes as soon as there is something to see.
            delay(if (justLit) rest else 350L)
            while (true) {
                motion.flow(form, prefs.style, pace)
                delay(rest)
            }
        }
    }
    val chrome = LocalPlayerChrome.current
    val onLight = LocalLightSurface.current
    val ink = remember(prefs.finish, prefs.accent, onLight) { qualityInk(prefs.finish, prefs.accent, onLight) }
    val waiting = when (reading.wait) {
        QualityWait.LOADING -> stringResource(Res.string.loading)
        QualityWait.BUFFERING -> stringResource(Res.string.buffering)
        QualityWait.PREPARING -> stringResource(Res.string.upgrading_quality)
        null -> ""
    }
    val label = when {
        form != null -> text
        reading.wait == QualityWait.PREPARING -> "$waiting…"
        else -> waiting
    }
    Row(
        // Its own height even in a shorter slot: the blend's layer cuts off whatever hangs outside it.
        modifier.wrapContentHeight(unbounded = true).additiveChrome(chrome).semantics(mergeDescendants = true) {
            if (!showText) contentDescription = label
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val waitsBeside = form != null && reading.wait != null
        Box(Modifier.requiredSize(iconHeight * 2, iconHeight), contentAlignment = Alignment.Center) {
            if (form == QualityForm.ATMOS) {
                Icon(painterResource(Res.drawable.ic_dolby_atmos), null, tint = ink.rest)
            }
            val drawing = remember { QualityDrawing() }
            Spacer(Modifier.requiredSize(iconHeight * 2, iconHeight).drawBehind { drawing.draw(this, motion.pose(), ink) })
            androidx.compose.animation.AnimatedVisibility(
                visible = form == null && reading.wait != null,
                enter = fadeIn(tween(160)),
                exit = fadeOut(tween(220)),
            ) {
                // Held through the exit, as below.
                val rising = remember { booleanArrayOf(false) }
                if (form == null && reading.wait != null) rising[0] = reading.wait == QualityWait.PREPARING
                QualitySpinner(iconHeight * 0.86f, prefs.still, onScreen, rising = rising[0])
            }
        }
        if (showText) {
            Spacer(Modifier.width(6.dp))
            AnimatedContent(
                targetState = label,
                modifier = Modifier.weight(1f, fill = false),
                transitionSpec = {
                    if (prefs.moves) {
                        fadeIn(tween(300, delayMillis = 140)) togetherWith fadeOut(tween(160)) using
                            SizeTransform(clip = false) { _, _ -> tween(420, easing = FastOutSlowInEasing) }
                    } else {
                        fadeIn(snap()) togetherWith fadeOut(snap()) using null
                    }
                },
                contentAlignment = Alignment.CenterStart,
                label = "qualityWords",
            ) { words ->
                Text(
                    words, style = style, color = labelInk(0.66f), maxLines = 1, softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.wholeOrNothing(waitsBeside && reading.wait == QualityWait.PREPARING).litBy(motion),
                )
            }
        }
        AnimatedVisibility(
            waitsBeside,
            enter = fadeIn(tween(240, delayMillis = 60)) + expandHorizontally(tween(320, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(160)) + shrinkHorizontally(tween(300, easing = FastOutSlowInEasing)),
        ) {
            // Held through the exit, when there is no longer anything to wait for.
            val held = remember { arrayOf("", "") }
            if (waitsBeside) {
                held[0] = waiting
                held[1] = if (reading.wait == QualityWait.PREPARING) "up" else ""
            }
            val upgrading = held[1].isNotEmpty()
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (upgrading && showText) {
                    Spacer(
                        Modifier.padding(start = 8.dp, end = 2.dp).size(1.dp, iconHeight * 0.7f)
                            .background(labelInk(0.28f)),
                    )
                }
                val ring = Modifier.padding(start = 6.dp)
                if (upgrading && showText) {
                    QualitySpinner(iconHeight * 0.86f, prefs.still, onScreen, ring, rising = true)
                    Text(
                        "${held[0]}…", style = style, color = labelInk(0.66f), maxLines = 1, softWrap = false,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp),
                    )
                } else {
                    QualityNote(held[0]) {
                        QualitySpinner(iconHeight * 0.8f, prefs.still, onScreen, ring, held[0], rising = upgrading)
                    }
                }
            }
        }
    }
}

/**
 * With [on], leaves the words out rather than cutting them short where there is no room for them: the
 * icon beside them says the same.
 */
private fun Modifier.wholeOrNothing(on: Boolean): Modifier = if (!on) this else layout { measurable, constraints ->
    val whole = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
    if (whole.width > constraints.maxWidth) layout(constraints.minWidth, whole.height) {}
    else layout(whole.width.coerceAtLeast(constraints.minWidth), whole.height) { whole.place(0, 0) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QualityNote(reason: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    // TooltipBox keeps its modifier for a box inside its own, where a place such as "centred" is lost.
    Box(modifier) { TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        // Not PlainTooltip, for the reason QueueAddAllButton gives.
        tooltip = {
            Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFF282828)) {
                Text(
                    reason,
                    color = Color.White,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        },
        state = rememberTooltipState(),
        focusable = false,
        content = content,
    ) }
}

/**
 * A thin titanium ring, open in two places, with a platinum light going round it once every
 * [SPIN_MS]. [rising] puts the upward arrow of an upgrade inside it.
 */
@Composable
private fun QualitySpinner(
    size: Dp,
    still: Boolean,
    turning: Boolean,
    modifier: Modifier = Modifier,
    description: String? = null,
    rising: Boolean = false,
) {
    var angle by remember { mutableFloatStateOf(-90f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(still, turning, lifecycle) {
        if (!turning) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // Thirty steps a second rather than every frame: a search can outlast the verse, and each
            // step redraws the window. With motion reduced it ticks round in eighths instead.
            while (true) {
                val turn = (nanoTime() / 1_000_000L % SPIN_MS) * 360f / SPIN_MS
                angle = if (still) (turn / 45f).toInt() * 45f else turn
                delay(if (still) SPIN_MS / 8 else 33L)
            }
        }
    }
    Spacer(
        modifier.then(if (description == null) Modifier else Modifier.semantics { contentDescription = description })
            .size(size)
            .drawWithCache {
                val line = Stroke((this.size.minDimension * 0.085f).coerceAtLeast(1.1f * density), cap = StrokeCap.Round)
                val corner = Offset(line.width / 2f, line.width / 2f)
                val ring = Size(this.size.width - line.width, this.size.height - line.width)
                val wide = this.size.width
                val arrow = Path().apply {
                    moveTo(wide * 0.345f, wide * 0.565f)
                    lineTo(wide * 0.5f, wide * 0.41f)
                    lineTo(wide * 0.655f, wide * 0.565f)
                }
                onDrawBehind {
                    val dim = Platinum.Titanium.copy(alpha = 0.42f)
                    drawArc(dim, 12f, 128f, false, corner, ring, style = line)
                    drawArc(dim, 172f, 176f, false, corner, ring, style = line)
                    drawArc(Platinum.Titanium, angle, 80f, false, corner, ring, style = line)
                    drawArc(Platinum.Polished, angle + 34f, 46f, false, corner, ring, style = line)
                    if (rising) drawPath(arrow, Platinum.Polished, style = line)
                }
            },
    )
}

/** What the player reads of the owner's choices; a host that has none gets the defaults. */
@Composable
internal fun qualityMotionPrefs(): QualityMotionPrefs {
    val prefs by PlayerSettings.qualityMotion.collectAsStateWithLifecycle()
    val reduced by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    return if (reduced && !prefs.still) prefs.copy(still = true) else prefs
}

private const val SPIN_MS = 900L

/** The label's white, or black where it stands on a light surface. */
@Composable
private fun labelInk(alpha: Float): Color = if (LocalLightSurface.current) Color.Black.copy(alpha = alpha) else chromeWhite(alpha)
