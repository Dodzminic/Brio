package com.music.bitchord.desktop.atmosphere

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.LocalFlorist
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.VectorPainter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.lyrics.LyricAlignment
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.nanoTime
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ClipMode
import org.jetbrains.skia.Font
import org.jetbrains.skia.Matrix44
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.PaintStrokeJoin
import org.jetbrains.skia.Rect

/** Everything about the lyrics that can change without setting a single letter again. */
private class Wearing(val look: WordsLook, val highlight: Int, val second: Int, val calm: Boolean, val playing: Boolean, val energy: () -> Float, val beat: () -> Float, val symbols: Map<LyricSymbol, VectorPainter>, val place: Float)

/**
 * Lyrics that move with the song. It needs only the lines, what to show under them and a clock, so any page can hold
 * one. [clock] is read while drawing and nowhere else: a frame lays out nothing and composes nothing.
 */
@Composable
internal fun LyricStage(
    lines: List<LyricLine>,
    under: List<LyricLine>?,
    clock: LongState,
    playing: Boolean,
    look: WordsLook,
    highlight: Color,
    calm: Boolean,
    modifier: Modifier = Modifier,
    /** Letters this high, as a share of the height there is. */
    letters: Float = 0.092f,
    /** The line being sung and no other. */
    alone: Boolean = false,
    energy: () -> Float = { 0.5f },
    /** The color of an outline around the letters. */
    second: Color = Color(0xFF7D776F),
    /** 0..1, how hard the last beat still rings. */
    beat: () -> Float = { 0f },
    /** Where the words stand: -1 at the top, 1 at the bottom. */
    place: Float = 0f,
    /** Letters of one size whatever the height, or unspecified. */
    fixed: Dp = Dp.Unspecified,
    /** A long line is set smaller until all of it shows. */
    fits: Boolean = false,
) {
    val measurer = rememberTextMeasurer(0)
    val base = MaterialTheme.typography.displaySmall
    val painters = if (look.symbols) symbolPainters() else emptyMap()
    val page = remember(lines, under, LyricPage.setting(look), base, letters, alone, fixed, fits) { LyricPage(lines, under, look, base, measurer, letters, alone, fixed, fits) }
    val still = calm || look.calm
    val live = rememberUpdatedState(Wearing(look, highlight.toArgb(), second.toArgb(), still, playing, energy, beat, painters, place))
    // Another song or another way of setting it takes over from the page before; a slider only changes the page.
    val last = remember { arrayOfNulls<LyricPage>(1) }
    val turn = remember(page) { PageTurn(last[0]?.takeIf { !still && !it.sameStory(page) }).also { last[0] = page } }
    LaunchedEffect(turn) { if (turn.before != null) { turn.part.animateTo(1f, tween(420)); turn.before?.cool(); turn.before = null } }
    Spacer(
        modifier.fillMaxSize().semantics { contentDescription = "Lyrics" }.drawBehind {
            val part = turn.part.value
            val now = clock.longValue
            if (part < 1f) turn.before?.let { with(it) { draw(it.lastNow, live.value, 1 - part) } }
            with(page) { draw(now, live.value, part) }
        },
    )
}

private class PageTurn(var before: LyricPage?) { val part = Animatable(if (before == null) 1f else 0f) }

@Composable
private fun symbolPainters(): Map<LyricSymbol, VectorPainter> = LyricSymbol.entries.associateWith {
    rememberVectorPainter(
        when (it) {
            LyricSymbol.HEART -> Icons.Rounded.Favorite
            LyricSymbol.STAR -> Icons.Rounded.Star
            LyricSymbol.MOON -> Icons.Rounded.NightsStay
            LyricSymbol.SUN -> Icons.Rounded.WbSunny
            LyricSymbol.FIRE -> Icons.Rounded.LocalFireDepartment
            LyricSymbol.RAIN -> Icons.Rounded.WaterDrop
            LyricSymbol.SNOW -> Icons.Rounded.AcUnit
            LyricSymbol.WAVES -> Icons.Rounded.Waves
            LyricSymbol.FLOWER -> Icons.Rounded.LocalFlorist
            LyricSymbol.NOTE -> Icons.Rounded.MusicNote
            LyricSymbol.HOME -> Icons.Rounded.Home
            LyricSymbol.CLOUD -> Icons.Rounded.Cloud
        },
    )
}

/** One piece in its place: its left end and baseline, from the top left of its block. [tilt] leans it for good, in degrees before Rotation has its say; [stood] turns it whatever is chosen. */
private class Piece(val unit: LyricUnit, val ink: WordInk, val x: Float, val base: Float, val symbol: LyricSymbol?, val tilt: Float = 0f, val stood: Float = 0f)

private class Block(val pieces: List<Piece>, val height: Float) : AutoCloseable {
    fun cool() = pieces.forEach { it.ink.cool() }
    override fun close() = pieces.forEach { it.ink.close() }
}

private class LaidLine(val main: Block, val back: Block?, val note: TextLayoutResult?, val align: WordsAlign, val rtl: Boolean, val fromMs: Long, val untilMs: Long, val gap: Float) {
    val height = main.height + (back?.let { it.height + gap * 0.4f } ?: 0f) + (note?.let { it.size.height + gap * 0.3f } ?: 0f)
    /** Settled when its turn comes, so it never changes its mind halfway. */
    var mix: WordMix? = null
    fun cool() { main.cool(); back?.cool() }
    fun close() { main.close(); back?.close() }
}

/** The song's lines as they are laid for one size of page, and where the page stands. Only the few that show are ever laid. */
internal class LyricPage(
    private val lines: List<LyricLine>, private val under: List<LyricLine>?, private val set: WordsLook,
    private val base: TextStyle, private val measurer: TextMeasurer, private val letters: Float, private val strip: Boolean,
    private val fixed: Dp, private val fits: Boolean,
) {
    private val mode = set.mode
    private val cardly = mode == WordsMode.WORD || mode == WordsMode.KINETIC
    /** One line in one place, not a page that scrolls. */
    private val solo = mode == WordsMode.CINEMATIC || mode == WordsMode.GOTHIC || mode == WordsMode.MINIMAL
    private val alone = strip || solo
    private val varied = mode == WordsMode.CINEMATIC || set.act == WordMotion.CINEMATIC && mode != WordsMode.KARAOKE
    private val face = set.face.ifEmpty { if (mode == WordsMode.GOTHIC) LyricFaces.GOTHIC else LyricFaces.SANS }
    private val weight = (300 + 500 * set.weight).roundToInt()
    private val tracking = (set.tracking - WordsLook.TRACKING) * 0.42f
    private val gap = 0.10f + 0.50f * set.gaps

    private fun <V> kept(most: Int, close: (V) -> Unit) = object : LinkedHashMap<Int, V>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, V>) = (size > most).also { if (it) close(eldest.value) }
    }
    private val laid = kept<LaidLine>(20) { it.close() }
    private val decks = kept<Block>(8) { it.close() }
    private val notes = kept<TextLayoutResult>(4) {}
    private val pose = WordPose()
    private val fill = Paint().apply { isAntiAlias = true }
    private val stroke = Paint().apply { isAntiAlias = true; mode = PaintMode.STROKE; strokeJoin = PaintStrokeJoin.ROUND }
    private var size = Size.Zero
    private var em = 0f
    private var density = 1f
    private var fontScale = 1f
    private var focus = Int.MIN_VALUE
    /** How far the page still is from where the line being sung belongs. */
    private var slide = 0f
    private var lastFrame = 0L
    private var leapt = false
    /** The moment last drawn; a page that is leaving stays there. */
    var lastNow = 0L; private set
    private val duet = lines.any { it.alignment == LyricAlignment.End }
    private val units = HashMap<Int, List<LyricUnit>>()
    private fun unitsAt(i: Int) = units.getOrPut(i) { unitsOf(lines[i], endOf(lines, i)) }
    private var cards = emptyList<LyricCard>()
    private var cardsFor = -1f to -1

    fun sameStory(other: LyricPage) = lines === other.lines && mode == other.mode && face == other.face && set.case == other.set.case
    fun cool() { laid.values.forEach { it.cool() }; decks.values.forEach { it.cool() } }

    private lateinit var on: Wearing
    private var veil = 1f

    fun DrawScope.draw(now: Long, wearing: Any, veil: Float) {
        on = wearing as Wearing
        this@LyricPage.veil = veil
        if (size.width < 40f || size.height < 40f || lines.isEmpty() || veil <= 0f) return
        if (this@LyricPage.size != size || this@LyricPage.density != density || this@LyricPage.fontScale != fontScale) {
            this@LyricPage.size = size; this@LyricPage.density = density; this@LyricPage.fontScale = fontScale
            // In a player's low window a share of the height would leave the words too small to read.
            em = max(15f * density, min((if (fixed.isSpecified) fixed.toPx() else if (fits) max(size.height * letters, min(size.height * 0.2f, 30f * density)) else size.height * letters) * (0.62f + 0.95f * set.size), size.width * 0.13f) * if (strip) min(1.5f, SIZES[mode.ordinal]) else SIZES[mode.ordinal])
            laid.values.forEach { it.close() }; decks.values.forEach { it.close() }
            laid.clear(); decks.clear(); notes.clear(); focus = Int.MIN_VALUE
        }
        // Frames may be late, but a song only ever leaps when somebody seeks.
        if (now < lastNow - 150 || now > lastNow + 900) leapt = true
        lastNow = now
        if (cardly) cards(now) else page(now)
    }

    // ── Whole lines ─────────────────────────────────────────────────────────

    private fun DrawScope.page(now: Long) {
        val look = on.look
        val spacing = em * (0.35f + 1.15f * look.spacing)
        val at = max(0, lineAt(lines, now + LEAD_MS))
        val nanos = nanoTime()
        val dt = if (lastFrame == 0L) 0f else ((nanos - lastFrame) / 1e9f).coerceIn(0f, 0.1f)
        lastFrame = nanos
        if (at != focus) {
            // The next line or two is glided to; after a seek the page is simply there.
            slide = if (solo || leapt || focus == Int.MIN_VALUE || abs(at - focus) > 3 || on.calm || !on.playing) 0f else slide + apart(focus, at, spacing) + middleOf(line(focus)) - middleOf(line(at))
            focus = at
            // Pictures of words that have been sung are given back; the letters stay.
            laid.forEach { (i, one) -> if (abs(i - at) > 2) one.cool() }
        }
        slide = if (!on.playing || on.calm || leapt) 0f else slide * exp(-dt * 4.2f / (mixOf(line(at), at, now).glide * (0.5f + look.length)))
        if (abs(slide) < 0.3f) slide = 0f
        leapt = false

        if (solo) {
            val full = veil
            for (i in max(0, at - 1)..at) {
                val one = line(i)
                val pushed = if (i == at) 0f else pushedOut(now, lines[at].timeMs, mixOf(one, i, now))
                veil = full * (1 - pushed)
                paint(one, i, middleOf(one) - one.height / 2 - if (on.calm) 0f else pushed * em * 1.5f, now)
            }
            veil = full
            frame(line(at), now, spacing)
        } else {
            val middle = middleOf(line(at)) + slide
            var y = middle - line(at).height / 2
            for (i in at..min(lines.lastIndex, at + if (strip || mode == WordsMode.KARAOKE) 1 else 6)) {
                val one = line(i)
                if (y > size.height * 1.05f) break
                paint(one, i, y, now)
                y += one.height + if (one.height > 0) spacing else 0f
            }
            y = middle - line(at).height / 2
            for (i in at - 1 downTo max(0, at - if (strip || mode == WordsMode.KARAOKE) 1 else 6)) {
                val one = line(i)
                y -= one.height + if (one.height > 0) spacing else 0f
                if (y + one.height < -size.height * 0.05f) break
                paint(one, i, y, now)
            }
            if (mode == WordsMode.KARAOKE) countIn(at, now, middle)
        }
        // The next line is set, and its pictures made, one a frame and before it is wanted.
        if (at < lines.lastIndex) { if (at + 1 !in laid) line(at + 1) else warm(line(at).main, mixOf(line(at), at, now)) || warm(line(at + 1).main, mixOf(line(at + 1), at + 1, now)) }
    }

    /** Where the middle of [one] stands. Moved from the middle of the page, it still never leaves it. */
    private fun middleOf(one: LaidLine): Float {
        val own = size.height * if (mode == WordsMode.KARAOKE && !strip) 0.44f else 0.5f
        return if (on.place == 0f) own else held(own + size.height * 0.5f * on.place, one.height, size.height)
    }
    private fun held(middle: Float, height: Float, floor: Float) = if (height >= floor) floor / 2 else middle.coerceIn(height / 2, floor - height / 2)

    /** How far what follows at [nextMs] has pushed the old words out of the place both want. */
    private fun pushedOut(now: Long, nextMs: Long, mix: WordMix) = smooth(((now - nextMs + 170) / (if (mix.leave in SLOW_TO_GO) 380f else 230f)).coerceIn(0f, 1f))

    /** From the middle of line [a] to the middle of line [b], down the page. */
    private fun apart(a: Int, b: Int, spacing: Float): Float {
        val from = min(a, b); val to = max(a, b)
        var sum = -(line(from).height + line(to).height) / 2
        for (i in from..to) { val h = line(i).height; sum += h; if (h > 0 && i < to) sum += spacing }
        return if (b > a) sum else -sum
    }

    private fun mixOf(one: LaidLine, index: Int, now: Long): WordMix {
        val look = on.look
        if (look.mode != WordsMode.ADAPTIVE) return chosen(look)
        return one.mix ?: adaptedMix(one.main.pieces.map { it.unit }, on.energy()).also { if (now >= one.fromMs - LEAD_MS) one.mix = it }
    }
    private var mixFor: WordsLook? = null
    private var mix = WordMix(WordMotion.NONE, WordMotion.NONE, WordMotion.NONE)
    private fun chosen(look: WordsLook): WordMix { if (mixFor !== look) { mix = WordMix(look.enter, look.act, look.leave); mixFor = look }; return mix }

    /** Makes one picture that [block] will want, if one is missing. */
    private fun warm(block: Block, mix: WordMix): Boolean {
        val look = on.look
        if (on.calm) return false
        val soft = look.shadow > 0f || mix.enter in BLURRED || mix.leave in BLURRED
        val torn = mix.enter == WordMotion.SHATTER || mix.leave == WordMotion.SHATTER || mix.enter == WordMotion.SMOKE || mix.leave == WordMotion.SMOKE
        val misty = mix.enter == WordMotion.SMOKE || mix.leave == WordMotion.SMOKE
        return block.pieces.any { (look.glow > 0f || soft) && it.ink.warm(WordInk.HALO) || soft && it.ink.warm(WordInk.HAZE) || torn && it.ink.warm(WordInk.SHEET) || misty && it.ink.warm(WordInk.MIST) }
    }

    private fun DrawScope.paint(one: LaidLine, index: Int, top: Float, now: Long) {
        if (one.main.pieces.isEmpty()) return
        val look = on.look
        val mix = mixOf(one, index, now)
        // From just before its time until it is over and the next has begun, the line has the stage.
        val next = lines.getOrNull(index + 1)
        val last = one.main.pieces.last().unit
        val over = when {
            alone -> leavesAt(last.startMs, one.untilMs, next?.takeIf { !it.isGap }?.timeMs, leaveSeconds(mix.leave, look))
            next == null || next.isGap -> one.untilMs
            else -> max(one.untilMs, min(next.timeMs, one.untilMs + 6_000))
        }
        val here = smooth(((now - one.fromMs + LEAD_MS) / 240f).coerceIn(0f, 1f))
        val away = abs(index - focus)
        val fall = 0.62f.pow(max(0, away - 1))
        val rest = if (alone || mode == WordsMode.KARAOKE) 0f else look.before * fall
        val ahead = if (alone || look.hidden && !on.calm && mode != WordsMode.ADAPTIVE) 0f else look.after * fall
        val calmer = if (on.calm) 1f else if (mix.act == WordMotion.DRIFT) 0.6f else if (mix.act == WordMotion.CINEMATIC) 0.5f else 1f
        // Adaptive shows the whole line whatever it settles on: words that were there must not go again.
        val ready = if (look.hidden && !on.calm && mode != WordsMode.ADAPTIVE) 0f else (0.30f + 0.30f * look.after) * calmer
        val wait = ahead + (ready - ahead) * here
        if (now < one.fromMs - 1_300 && wait <= 0.006f || now > over + 2_500 && rest <= 0.006f) return
        val leaving = smooth(((now - over) / 420f).coerceIn(0f, 1f))
        val held = here * (1 - leaving)
        val back = if (mode == WordsMode.KARAOKE && !strip) 0.78f + 0.22f * here else 1f - 0.22f * look.depth * (1 - held) * min(2, max(1, away)) * 0.7f
        val pivotX = when (one.align) { WordsAlign.LEFT -> 0f; WordsAlign.CENTER -> size.width / 2; WordsAlign.RIGHT -> size.width }
        val pivotY = top + one.main.height / 2
        // A single line is slowly pushed towards the eye while it stands.
        val push = if (mode == WordsMode.CINEMATIC && !on.calm) 1f + 0.075f * look.depth * ((now - one.fromMs).toFloat() / max(1L, over - one.fromMs)).coerceIn(0f, 1.3f) else 1f
        drawIntoCanvas { compose ->
            val canvas = compose.nativeCanvas
            canvas.save()
            canvas.translate(pivotX, pivotY); canvas.scale(back * push, back * push); canvas.translate(-pivotX, -pivotY)
            words(canvas, one.main, one.rtl, 0f, top, now, mix, over, wait, rest, 1f, index * 31, index)
            var y = top + one.main.height
            one.back?.let { y += one.gap * 0.4f; words(canvas, it, one.rtl, 0f, y, now, mix, max(over, it.pieces.last().unit.endMs + 200), wait * 0.8f, rest * 0.8f, 0.8f, index * 31 + 7, -1); y += it.height }
            one.note?.let { note -> val a = ((rest + (0.78f - rest) * held) * veil * edge(y, note.size.height.toFloat())).coerceIn(0f, 1f); if (a > 0.006f) drawText(note, INK, Offset(0f, y + one.gap * 0.3f), alpha = a) }
            canvas.restore()
        }
    }

    /** Gone before the edges of the page, where the controls and the spectrum stand. */
    private fun edge(y: Float, h: Float) = if (alone) 1f else smooth((min(y + h * 0.7f, size.height * 0.90f - y - h * 0.5f) / (size.height * 0.17f)).coerceIn(0f, 1f))

    private fun DrawScope.words(canvas: Canvas, block: Block, rtl: Boolean, left: Float, top: Float, now: Long, mix: WordMix, over: Long, wait: Float, rest: Float, dim: Float, seed: Int, line: Int) {
        val whole = block.pieces.first().unit.word < 0
        block.pieces.forEachIndexed { i, piece ->
            // They go one after another, close together; a line without word times goes as one.
            val leave = over + if (whole || on.calm) 0 else i * 24L
            val seen = if (cardly) 1f else edge(top + piece.base - piece.ink.ascent, piece.ink.ascent + piece.ink.descent)
            if (seen > 0f) word(canvas, piece, rtl, left, top, now, mix, leave, wait, rest, dim * seen * veil, if (whole) seed else seed + i, whole, line)
        }
    }

    // ── One word ────────────────────────────────────────────────────────────

    private fun argb(rgb: Int, alpha: Float) = ((alpha.coerceIn(0f, 1f) * 255).roundToInt() shl 24) or (rgb and 0xFFFFFF)

    /** [wait] is how much of it shows before it is sung, [rest] once it has gone, both 0..1; [shown] is laid over everything. */
    private fun DrawScope.word(canvas: Canvas, piece: Piece, rtl: Boolean, left: Float, top: Float, now: Long, mix: WordMix, leaveMs: Long, wait: Float, rest: Float, shown: Float, seed: Int, whole: Boolean, line: Int) {
        val unit = piece.unit; val ink = piece.ink
        val blob = ink.blob ?: return
        val look = on.look
        val p = poseOf(mix, look, unit, now, leaveMs, seed, on.calm, pose)
        val x = left + piece.x; val y = top + piece.base
        val midX = ink.width / 2; val midY = -0.35f * ink.em
        val lean = piece.stood + piece.tilt * look.rotation * 2
        val sweeps = !on.calm && (mix.sweeps || mode == WordsMode.KARAOKE)
        // The same word at rest, faint: what it comes out of and goes back into.
        val faded = mix.enter == WordMotion.NONE || on.calm; val fading = mix.leave == WordMotion.NONE || on.calm
        // They change places rather than show at once, or every word would be seen double on its way.
        val ghost = (if (faded) 0f else wait * smooth((p.come - 0.4f) / 0.6f)) + (if (fading) 0f else rest * smooth((p.gone - 0.4f) / 0.6f))
        val own = p.alpha * (if (faded || wait < 0.01f) 1f else smooth((0.8f - p.come) / 0.5f)) * (if (fading || rest < 0.01f) 1f else smooth((0.8f - p.gone) / 0.5f)) + (if (faded) wait * p.come * (1 - p.gone) else 0f) + (if (fading) rest * p.gone else 0f)
        if ((ghost + own) * shown <= 0.006f) return
        canvas.save()
        canvas.translate(x + midX, y + midY)
        if (lean != 0f) canvas.rotate(lean)
        if (ghost * shown > 0.006f) { canvas.save(); canvas.translate(-midX, -midY); plain(canvas, ink, argb(INK_RGB, ghost * shown), mix.act == WordMotion.OUTLINE && now < unit.startMs); canvas.restore() }
        val alpha = own * shown
        if (alpha > 0.006f && !(p.come >= 1f && !faded) && !(p.gone >= 1f && !fading)) {
            val singing = now >= unit.startMs && now < unit.endMs + 150
            val beat = if (singing && !on.calm && look.beat > 0f) on.beat() * look.beat else 0f
            // A long word grows less, so it never runs into the next one, unless it is still on its way.
            val free = if ((cardly || look.hidden) && mix.act != WordMotion.STRETCH) 0.4f else 0.18f
            // Never wider than the page, either.
            val most = min(1 + free * ink.em / max(1f, ink.width) + 1.2f * max(p.come, p.gone), max(1f, size.width / max(1f, ink.width)))
            val pulse = 1 + beat * if (whole) 0.03f else 0.08f
            canvas.translate(p.x * ink.em, p.y * ink.em)
            if (p.turn != 0f) canvas.rotate(p.turn)
            canvas.scale(min(p.sx * pulse, most), min(p.sy * pulse, most))
            canvas.translate(-midX, -midY)
            val lit = mixed(INK_RGB, on.highlight, p.lit * (1 - p.gone))
            // The soft pictures are of the whole word, so they wait until most of it is there.
            val spelled = p.letters * p.letters * p.letters
            val shine = p.lit * (1 - p.gone) * spelled * (1 - p.shatter) * (1 - p.smoke)
            if (look.shadow > 0f) { fill.color = argb(0, alpha * look.shadow * 0.9f * spelled * (1 - p.shatter) * (1 - p.smoke)); ink.soft(canvas, WordInk.HAZE, fill, ink.em * 0.035f, ink.em * 0.06f) }
            if (look.glow > 0f && shine > 0.01f && !on.calm) { fill.color = argb(on.highlight, alpha * shine * look.glow * (0.55f + 0.4f * beat)); ink.soft(canvas, WordInk.HALO, fill) }
            if (p.echo > 0.01f) for (k in 4 downTo 1) {
                val s = 1 + 0.10f * k * (0.4f + p.echo)
                canvas.save(); canvas.translate(midX, midY - 0.10f * k * p.echo * ink.em); canvas.scale(s, s); canvas.translate(-midX, -midY)
                plain(canvas, ink, argb(lit, alpha * 0.34f * p.echo / k), hollow = k > 2); canvas.restore()
            }
            if (abs(p.trailX) + abs(p.trailY) > 0.004f) for (k in 1..4) { fill.color = argb(lit, alpha * 0.20f / k); canvas.drawTextBlob(blob, p.trailX * ink.em * k * 0.34f, p.trailY * ink.em * k * 0.34f, fill) }
            if (look.outline > 0f && p.shatter == 0f && p.smoke == 0f && p.letters >= 1f) { stroke.strokeWidth = ink.em * (0.02f + 0.07f * look.outline); stroke.color = argb(on.second, alpha * (1 - p.soft)); canvas.drawTextBlob(blob, 0f, 0f, stroke) }
            val much = 0.45f + 0.9f * look.motion
            when {
                p.shatter > 0f -> ink.shatter(canvas, p.shatter, much, lit, alpha, fill)
                p.smoke > 0f -> ink.smoke(canvas, p.smoke, much, lit, alpha, fill)
                p.letters < 1f -> letters(canvas, ink, p.letters, p.typed, lit, alpha)
                p.soft > 0.02f -> {
                    val s = p.soft
                    if (s < 0.66f) plain(canvas, ink, argb(lit, alpha * (1 - s * 1.5f)))
                    fill.color = argb(lit, alpha * min(1f, s * 2.2f) * (1 - 0.6f * s)); ink.soft(canvas, WordInk.HAZE, fill)
                    if (s > 0.4f) { fill.color = argb(lit, alpha * (s - 0.4f) * 1.3f); ink.soft(canvas, WordInk.HALO, fill) }
                }
                sweeps && unit.word >= 0 && line >= 0 && now < unit.endMs -> sweep(canvas, ink, lit, alpha, if (now < unit.startMs) 0f else sung(line, unit, now), rtl, mix.act == WordMotion.OUTLINE, wait)
                p.hollow > 0.01f -> { outline(canvas, ink, argb(lit, alpha)); if (p.hollow < 1f) plain(canvas, ink, argb(lit, alpha * (1 - p.hollow))) }
                p.chroma > 0.004f -> {
                    val d = p.chroma * ink.em
                    fill.blendMode = BlendMode.SCREEN
                    fill.color = argb(0xE8434A, alpha * 0.8f); canvas.drawTextBlob(blob, -d, 0f, fill)
                    fill.color = argb(0x3E8FE0, alpha * 0.8f); canvas.drawTextBlob(blob, d, 0f, fill)
                    fill.blendMode = BlendMode.SRC_OVER
                    plain(canvas, ink, argb(lit, alpha * (1 - min(0.5f, p.chroma * 3f))))
                }
                else -> plain(canvas, ink, argb(lit, alpha))
            }
        }
        canvas.restore()
        val painter = piece.symbol?.let(on.symbols::get)
        if (painter != null && now >= unit.startMs) {
            val t = (now - unit.startMs) / 1000f
            val show = smooth((t / 0.22f).coerceIn(0f, 1f)) * (1 - smooth(((t - 1.5f) / 0.7f).coerceIn(0f, 1f))) * shown * (1 - p.gone)
            if (show > 0.01f) {
                val side = min(ink.em, em * 1.2f) * 0.36f * (0.7f + 0.3f * show)
                translate(x + ink.width - side * 0.15f, y - ink.ascent * 0.92f - side * (0.28f + 0.35f * smooth((t / 2.2f).coerceIn(0f, 1f)))) { with(painter) { draw(Size(side, side), alpha = 0.85f * show, colorFilter = ColorFilter.tint(Color(on.highlight))) } }
            }
        }
    }

    private fun mixed(a: Int, b: Int, t: Float): Int {
        fun part(shift: Int) = (((a shr shift and 0xFF) + ((b shr shift and 0xFF) - (a shr shift and 0xFF)) * t).roundToInt() and 0xFF) shl shift
        return part(16) or part(8) or part(0)
    }

    private fun plain(canvas: Canvas, ink: WordInk, color: Int, hollow: Boolean = false) {
        if (hollow) return outline(canvas, ink, color)
        fill.color = color
        ink.blob?.let { canvas.drawTextBlob(it, 0f, 0f, fill) }
    }
    private fun outline(canvas: Canvas, ink: WordInk, color: Int) { stroke.strokeWidth = max(1f, ink.em * 0.022f); stroke.color = color; ink.blob?.let { canvas.drawTextBlob(it, 0f, 0f, stroke) } }

    private fun letters(canvas: Canvas, ink: WordInk, part: Float, typed: Boolean, rgb: Int, alpha: Float) {
        val all = ink.letters; val n = all.size
        if (n == 0) return
        if (typed) {
            val there = (part * n + 0.001f).toInt().coerceIn(0, n)
            for (i in 0 until there) slice(canvas, all[i]) { plain(canvas, ink, argb(rgb, alpha)) }
            if (part > 0f) { val at = all[min(there, n - 1)]; val x = if (there == n) at.right - ink.em * 0.4f else max(0f, at.left); fill.color = argb(rgb, alpha * 0.85f); canvas.drawRect(Rect(x, -ink.ascent * 0.78f, x + ink.em * 0.045f, ink.descent * 0.3f), fill) }
            return
        }
        for (i in 0 until n) {
            val p = smooth(((part * (n + 2.4f) - i) / 2.4f).coerceIn(0f, 1f))
            if (p <= 0.01f) continue
            canvas.save(); canvas.translate(0f, ink.em * 0.34f * (1 - p))
            slice(canvas, all[i]) { plain(canvas, ink, argb(rgb, alpha * p)) }
            canvas.restore()
        }
    }

    private inline fun slice(canvas: Canvas, to: Rect, draw: () -> Unit) { canvas.save(); canvas.clipRect(to, ClipMode.INTERSECT, false); draw(); canvas.restore() }

    /** How much of [unit] has been sung, as its own letters tell it. */
    private fun sung(line: Int, unit: LyricUnit, now: Long): Float {
        val timed = lines[line].words.getOrNull(unit.word) ?: return 1f
        val part = (timed.charsSungAt(now) / max(1, timed.text.length)).coerceIn(0f, 1f)
        return ((part * unit.of - unit.from) / max(1, unit.text.length)).coerceIn(0f, 1f)
    }

    /** Lit as far as [part], with a soft edge: the word in slices that touch and never overlap. */
    private fun sweep(canvas: Canvas, ink: WordInk, rgb: Int, alpha: Float, part: Float, rtl: Boolean, hollow: Boolean, wait: Float) {
        val over = ink.em * 0.5f
        val soft = min(ink.em * 0.34f, ink.width * 0.5f)
        val edge = -soft / 2 + part * (ink.width + soft)
        val dull = max(0.40f, wait)
        val high = -ink.ascent - over; val low = ink.descent + over
        fun part(from: Float, to: Float, lit: Float) {
            if (to <= from) return
            slice(canvas, if (rtl) Rect(ink.width - to, high, ink.width - from, low) else Rect(from, high, to, low)) {
                if (hollow && lit < 0.5f) outline(canvas, ink, argb(INK_RGB, alpha * 0.75f)) else plain(canvas, ink, argb(mixed(INK_RGB, rgb, lit), alpha * (dull + (1 - dull) * lit)))
            }
        }
        part(-over, edge - soft / 2, 1f)
        for (k in 0 until EDGE) part(edge - soft / 2 + soft * k / EDGE, edge - soft / 2 + soft * (k + 1) / EDGE, 1 - (k + 0.5f) / EDGE)
        part(edge + soft / 2, ink.width + over, 0f)
    }

    // ── Around a single line ────────────────────────────────────────────────

    /** The quiet frame of Cinematic, and the rule with its lozenge of Gothic. */
    private fun DrawScope.frame(one: LaidLine, now: Long, spacing: Float) {
        if (one.main.pieces.isEmpty() || strip || mode == WordsMode.MINIMAL) return
        val here = smooth(((now - one.fromMs + LEAD_MS) / 700f).coerceIn(0f, 1f)) * (1 - smooth(((now - one.untilMs - 900) / 500f).coerceIn(0f, 1f))) * veil
        if (here <= 0.01f) return
        val gothic = mode == WordsMode.GOTHIC
        val color = Color(on.highlight).copy(alpha = (if (gothic) 0.55f else 0.30f) * here)
        val half = min(size.width * 0.40f, em * (if (gothic) 2.6f else 4.2f)) * (if (on.calm) 1f else 0.45f + 0.55f * here)
        val off = one.height / 2 + spacing * 0.55f + em * 0.12f
        // A tall line has no room for it: it would stand on the controls.
        if (off > size.height * 0.40f) return
        val middle = middleOf(one)
        if (middle - off < 0f || middle + off > size.height) return
        for (side in intArrayOf(-1, 1)) {
            val y = middle + side * off
            val gap = if (gothic) em * 0.20f else 0f
            drawLine(color, Offset(size.width / 2 - half, y), Offset(size.width / 2 - gap, y), max(1f, em * 0.014f))
            drawLine(color, Offset(size.width / 2 + gap, y), Offset(size.width / 2 + half, y), max(1f, em * 0.014f))
            if (gothic) {
                val r = em * 0.075f
                val lozenge = androidx.compose.ui.graphics.Path().apply { moveTo(size.width / 2, y - r * 1.5f); lineTo(size.width / 2 + r, y); lineTo(size.width / 2, y + r * 1.5f); lineTo(size.width / 2 - r, y); close() }
                drawPath(lozenge, color)
            }
        }
    }

    /** Three dots that go out one by one before the singing comes back: only over a real gap, and only as long as it is. */
    private fun DrawScope.countIn(at: Int, now: Long, middle: Float) {
        val next = (at..min(lines.lastIndex, at + 2)).firstOrNull { !lines[it].isGap && lines[it].timeMs > now } ?: return
        val before = (next - 1 downTo 0).firstOrNull { !lines[it].isGap }?.let { endOf(lines, it) } ?: 0L
        val left = lines[next].timeMs - now
        if (lines[next].timeMs - before < 4_000 || left > 3_000) return
        for (k in 0..2) {
            val a = ((left - k * 1_000L) / 300f).coerceIn(0f, 1f) * veil
            drawCircle(Color(on.highlight).copy(alpha = 0.85f * a), em * 0.085f, Offset(size.width / 2 + (k - 1) * em * 0.42f, middle - em * 1.25f))
        }
    }

    // ── Words in cards ──────────────────────────────────────────────────────

    private fun DrawScope.cards(now: Long) {
        val look = on.look
        val mix = chosen(look)
        val leaving = leaveSeconds(if (on.calm) WordMotion.NONE else mix.leave, look)
        val most = if (mode == WordsMode.KINETIC) KINETIC_WORDS else look.together
        if (cardsFor.first != leaving || cardsFor.second != most) {
            if (cardsFor.second != most) { decks.values.forEach { it.close() }; decks.clear() }
            cards = cardsOf(lines, ::unitsAt, most, leaving); cardsFor = leaving to most
        }
        if (cards.isEmpty()) return
        var low = 0; var high = cards.size - 1; var at = 0
        while (low <= high) { val mid = (low + high) ushr 1; if (cards[mid].startMs <= now) { at = mid; low = mid + 1 } else high = mid - 1 }
        if (at != focus) { focus = at; decks.forEach { (i, deck) -> if (abs(i - at) > 2) deck.cool() } }
        val line = cards[at].line
        val said = note(line)
        val veil = veil
        val more = said != null || lines[line].background != null
        val own = size.height * if (more) 0.43f else 0.5f
        drawIntoCanvas { compose ->
            val canvas = compose.nativeCanvas
            for (i in max(0, at - 1)..min(cards.lastIndex, at + 1)) {
                val card = cards[i]
                if (now < card.startMs - 1_300 || now > card.leaveMs + (leaving * 1000).toLong() + 400) continue
                val deck = deck(i)
                val middle = if (on.place == 0f) own else held(own + size.height * 0.5f * on.place, deck.height, size.height * if (more) 0.74f else 1f)
                val top = middle - deck.height / 2
                // The next few push these up and out, so two cards never fight for one place.
                val next = cards.getOrNull(i + 1)?.takeIf { it.startMs - card.leaveMs < 1_200 }
                val pushed = if (next == null) 0f else pushedOut(now, next.startMs, mix)
                if (pushed >= 1f) continue
                this@LyricPage.veil = veil * (1 - pushed)
                canvas.save()
                if (!on.calm) canvas.translate(0f, -pushed * em * 1.5f)
                if (mode == WordsMode.KINETIC && !on.calm) camera(canvas, deck, card, i, now, top, middle)
                words(canvas, deck, false, 0f, top, now, mix, card.leaveMs, 0f, 0f, 1f, i * 31, card.line)
                canvas.restore()
            }
            this@LyricPage.veil = veil
            // Second voices and what stands under a line have places of their own, so nothing jumps with the cards.
            for (i in max(0, line - 1)..line) lines[i].background?.let { back ->
                val one = line(i).back ?: return@let
                val until = one.pieces.last().unit.endMs + 500
                if (now > back.timeMs - 1_300 && now < until + 1_500) words(canvas, one, false, 0f, size.height * 0.80f - one.height / 2, now, mix, until, 0f, 0f, 0.8f, i * 31 + 7, -1)
            }
        }
        if (said != null) {
            val from = lines[line].timeMs
            val a = smooth(((now - from + 100) / 300f).coerceIn(0f, 1f)) * (1 - smooth(((now - max(endOf(lines, line), cards[at].leaveMs) - 300) / 500f).coerceIn(0f, 1f))) * 0.78f * veil
            if (a > 0.006f) drawText(said, INK, Offset(0f, size.height * 0.89f - said.size.height / 2f), alpha = a)
        }
        if (at < cards.lastIndex) { if (at + 1 !in decks) deck(at + 1) else warm(deck(at), mix) || warm(deck(at + 1), mix) }
    }

    /** The card leans in space, follows the word being sung a little, and comes slowly nearer. */
    private fun camera(canvas: Canvas, deck: Block, card: LyricCard, index: Int, now: Long, top: Float, middle: Float) {
        val look = on.look
        var fx = size.width / 2; var fy = deck.height / 2
        for (piece in deck.pieces) {
            val k = smooth((now - piece.unit.startMs + 120) / 480f)
            if (k <= 0f) break
            fx += (piece.x + piece.ink.width / 2 - fx) * k; fy += (piece.base - piece.ink.em * 0.35f - fy) * k
        }
        val much = 0.16f + 0.42f * look.motion
        val near = 1 + 0.09f * look.depth * ((now - card.startMs).toFloat() / max(1L, card.leaveMs - card.startMs)).coerceIn(-0.2f, 1.6f)
        val side = if (index % 2 == 0) 1f else -1f
        val turn = side * (12f * look.depth) * (PI / 180).toFloat() * (1 - 0.35f * smooth((now - card.startMs) / 2_600f))
        val cx = size.width / 2
        canvas.translate(cx + (cx - fx) * much, middle + (top + deck.height / 2 - top - fy) * much)
        if (turn != 0f) {
            val c = cos(turn); val s = sin(turn)
            // Turned about its upright middle and seen from three pages away.
            canvas.concat(Matrix44(c, 0f, s, 0f, 0f, 1f, 0f, 0f, -s, 0f, c, 0f, s / (3f * size.width), 0f, 0f, 1f))
        }
        canvas.scale(near, near)
        canvas.translate(-cx, -middle)
    }

    private fun deck(i: Int): Block = decks.getOrPut(i) {
        val card = cards[i]
        voice = voiceOf(unitsAt(card.line))
        val some = unitsAt(card.line).subList(card.from, card.to)
        if (mode == WordsMode.KINETIC) stacked(some, i) else {
            var px = em
            // As large as it can be and still stand whole.
            repeat(2) { val (w, h) = room(some, px); px *= min(1f, min(size.width * 0.94f / max(1f, w), size.height * 0.62f / max(1f, h))) }
            lay(some, px, set.align, rightToLeft(some), false)
        }
    }

    /** How wide the widest word and how high the whole of [units] is in letters of [px], near enough to choose a size. */
    private fun room(units: List<LyricUnit>, px: Float): Pair<Float, Float> {
        var row = 0f; var rows = 1; var widest = 0f
        for (unit in units) { val w = wide(unit.text, px); widest = max(widest, w); if (row > 0 && row + w > size.width) { rows++; row = 0f }; row += w + px * gap }
        return widest to rows * px * 1.2f
    }
    private fun wide(text: String, px: Float): Float { val shown = cased(text); return Font(LyricFaces.forWord(voice, weight, shown), 100f).use { it.measureTextWidth(shown) } * px / 100f + tracking * px * shown.length }

    /** How far the letters of [text] reach over their line, in letters. */
    private fun tall(text: String): Float { val shown = cased(text); return Font(LyricFaces.forWord(voice, weight, shown), 100f).use { -it.measureText(shown).top / 100f } }

    /** A few words as a poster: the one that is held longest leads, the others stand over, under or beside it. */
    private fun stacked(units: List<LyricUnit>, seed: Int): Block {
        val ends = units.indices.filter { endsWord(units, it) }
        val all = ends.mapIndexed { i, end -> (if (i == 0) 0 else ends[i - 1] + 1)..end }
        fun text(word: IntRange) = word.joinToString("") { units[it].text }
        val timed = units.first().word >= 0
        val lead = all.indices.maxBy { i -> (if (timed) (units[all[i].last].endMs - units[all[i].first].startMs) / 1000f else 0f) + 0.13f * text(all[i]).count(Char::isLetterOrDigit).coerceAtMost(9) }
        fun rowsOf(words: List<IntRange>) = if (words.isEmpty()) emptyList() else words.chunked(max(1, (words.size + (words.size + 2) / 3 - 1) / ((words.size + 2) / 3)))
        val before = all.subList(0, lead); val after = all.subList(lead + 1, all.size)
        val beside = seed % 3 == 2 && before.size in 1..2 && before.sumOf { text(it).length } <= 11 && !rightToLeft(units)
        val rows = (if (beside) emptyList() else rowsOf(before)) + listOf(listOf(all[lead])) + rowsOf(after)
        val leadRow = if (beside) 0 else rowsOf(before).size
        val broad = min(size.width * 0.88f, em * 8.2f)
        val space = gap * 0.8667f
        fun span(row: List<IntRange>, px: Float) = row.sumOf { wide(text(it), px).toDouble() }.toFloat() + px * space * (row.size - 1)
        // Every row as wide as the block, within reason: that is what makes some words loud and some quiet.
        val sizes = rows.mapIndexed { r, row -> val fit = em * broad / max(1f, span(row, em)); if (r == leadRow) fit.coerceIn(em * 1.1f, em * 2.8f) else (if (seed % 3 == 1) em * 0.85f else fit.coerceIn(em * 0.55f, em * 1.6f)) }.toFloatArray()
        // A capital with an accent wants more room than one without, or it stands in the row above.
        val extra = FloatArray(rows.size) { r -> if (r == 0) 0f else max(0f, rows[r].maxOf { tall(text(it)) } - 0.78f) }
        fun high() = sizes.indices.sumOf { (sizes[it] * (1 + extra[it])).toDouble() }.toFloat()
        val shrink = min(1f, min(size.height * 0.74f / high(), rows.indices.minOf { size.width * 0.92f / max(1f, span(rows[it], sizes[it])) }))
        for (i in sizes.indices) sizes[i] *= shrink
        val out = ArrayList<Piece>()
        val spans = rows.indices.map { span(rows[it], sizes[it]) }
        val block = spans.max()
        val chance = java.util.Random(seed * 7919L + 17)
        var y = 0f
        rows.forEachIndexed { r, row ->
            val px = sizes[r]
            // Shorter rows stand left, right or in the middle, never the same way twice running.
            val slack = block - spans[r]
            var x = (size.width - block) / 2 + when ((r + seed) % 3) { 0 -> 0f; 1 -> slack; else -> slack / 2 }
            if (seed % 3 == 1 && r != leadRow) x += (if (r % 2 == 0) -1 else 1) * em * 0.35f
            y += px * extra[r]
            val base = y + px * 0.86f
            val tilt = (chance.nextFloat() - 0.5f) * (if (r == leadRow) 3.2f else 6f)
            for (word in row) for (i in word) { val ink = WordInk(cased(units[i].text), voice, weight, px, tracking); out += Piece(units[i], ink, x, base, symbol(units[i]), tilt); x += ink.width + if (i == word.last) px * space else 0f }
            y += px
        }
        if (beside) {
            // Up the left side of the leading word, read from below.
            val px = min(em * 0.8f, y * 0.9f / max(1f, span(before, 1f)))
            val length = span(before, px)
            val cx = (size.width - block) / 2 - px * 0.72f
            var along = y / 2 + length / 2
            for (word in before) for (i in word) {
                val ink = WordInk(cased(units[i].text), voice, weight, px, tracking)
                out += Piece(units[i], ink, cx - ink.width / 2, along - ink.width / 2 + 0.35f * px, null, stood = -90f)
                along -= ink.width + if (i == word.last) px * space else 0f
            }
        }
        return Block(out.sortedBy { it.unit.startMs }, y)
    }

    // ── Setting lines ───────────────────────────────────────────────────────

    /** The font of the line being set. */
    private var voice = face
    private fun voiceOf(units: List<LyricUnit>) = LyricFaces.forLine(face, weight, cased(units.joinToString("") { it.text }))

    private fun cased(text: String) = when (set.case) { WordsCase.WRITTEN -> text; WordsCase.UPPER -> text.uppercase(Locale.ROOT); WordsCase.LOWER -> text.lowercase(Locale.ROOT) }
    private fun symbol(unit: LyricUnit) = if (set.symbols) symbolOf(unit.text) else null
    private fun rightToLeft(units: List<LyricUnit>) = units.firstNotNullOfOrNull { unit -> unit.text.firstOrNull { it.isLetter() } }?.let { Character.getDirectionality(it) == Character.DIRECTIONALITY_RIGHT_TO_LEFT || Character.getDirectionality(it) == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC } == true

    private fun note(index: Int): TextLayoutResult? = notes[index] ?: under?.getOrNull(index)?.text?.trim()?.takeIf { it.isNotEmpty() && it != lines[index].text.trim() }?.let {
        // Always in Brio's plain letters: it is there to be understood.
        val align = when (alignOf(index)) { WordsAlign.LEFT -> TextAlign.Left; WordsAlign.CENTER -> TextAlign.Center; WordsAlign.RIGHT -> TextAlign.Right }
        val px = min(em * 0.44f, size.height * if (strip) 0.13f else 0.042f)
        val sp = px / (density * fontScale)
        measurer.measure(
            it, base.copy(fontSize = sp.sp, lineHeight = (sp * 1.18f).sp, letterSpacing = 0.sp, fontWeight = FontWeight.W400, textAlign = align),
            constraints = Constraints.fixedWidth(size.width.toInt()), density = androidx.compose.ui.unit.Density(density, fontScale),
        )
    }?.also { notes[index] = it }

    private fun alignOf(index: Int) = if (duet && set.align != WordsAlign.CENTER) (if (lines[index].alignment == LyricAlignment.End) WordsAlign.RIGHT else WordsAlign.LEFT) else set.align

    private fun line(index: Int): LaidLine = laid.getOrPut(index) {
        val line = lines[index]
        val align = alignOf(index)
        val all = unitsAt(index)
        val rtl = rightToLeft(all)
        voice = voiceOf(all)
        val room = if (alone && !strip) size.height * 0.66f else if (fits) size.height * (if (strip) 0.96f else 0.72f) else Float.MAX_VALUE
        var px = em
        var main = lay(if (mode == WordsMode.GOTHIC) tallFirst(all) else all, px, align, rtl, varied)
        // One line that has the page to itself must fit it.
        if (main.height > room) { px *= max(0.4f, room / main.height).pow(0.6f); main.close(); main = lay(if (mode == WordsMode.GOTHIC) tallFirst(all) else all, px, align, rtl, varied) }
        if (fits) repeat(4) { if (main.height > room && px > 9f * density) { px *= max(0.6f, room / main.height).pow(0.6f); main.close(); main = lay(if (mode == WordsMode.GOTHIC) tallFirst(all) else all, px, align, rtl, varied) } }
        val back = line.background?.let { val second = unitsOf(it, it.endMs); voice = voiceOf(second); lay(second, min(em * 0.62f, size.height * 0.09f), align, rtl, false) }?.takeIf { it.pieces.isNotEmpty() }
        LaidLine(main, back, if (cardly) null else note(index), align, rtl, line.timeMs, endOf(lines, index), px)
    }

    /** The first letter on its own, so it can stand taller than the rest. */
    private fun tallFirst(units: List<LyricUnit>): List<LyricUnit> {
        val first = units.firstOrNull() ?: return units
        if (first.text.length < 2 || !first.text[0].isLetter() || Character.UnicodeScript.of(first.text[0].code).let { it != Character.UnicodeScript.LATIN && it != Character.UnicodeScript.CYRILLIC && it != Character.UnicodeScript.GREEK } || !first.text[1].isLetter()) return units
        val n = first.text.length
        return listOf(LyricUnit(first.text.take(1), false, first.startMs, first.endMs, first.word, 0, n), LyricUnit(first.text.drop(1), first.spaced, first.startMs, first.endMs, first.word, 1, n)) + units.drop(1)
    }

    /** Pieces set in rows that come out about equally long, on a shared baseline. */
    private fun lay(units: List<LyricUnit>, px: Float, align: WordsAlign, rtl: Boolean, varied: Boolean): Block {
        if (units.isEmpty()) return Block(emptyList(), 0f)
        val room = size.width
        val sizes = if (varied) variedSizes(units) else null
        val inks = units.mapIndexed { i, unit ->
            val own = px * (sizes?.get(i) ?: 1f) * if (mode == WordsMode.GOTHIC && i == 0 && unit.of > unit.text.length) 1.6f else 1f
            val text = cased(unit.text)
            val ink = WordInk(text, voice, weight, own, tracking)
            if (ink.width <= room) ink else { ink.close(); WordInk(text, voice, weight, own * room / ink.width * 0.98f, tracking) }
        }
        val space = px * gap
        fun after(i: Int) = if (units[i].spaced) space else 0f
        // Where a row may end: at a space, or between characters of a script that has none.
        fun breaks(i: Int) = i > 0 && (units[i - 1].spaced || units[i].text.firstOrNull()?.let(::unspacedScript) == true)
        fun rows(limit: Float): List<IntRange> {
            val out = ArrayList<IntRange>(); var start = 0; var last = 0; var width = 0f; var sinceLast = 0f
            for (i in units.indices) {
                if (breaks(i)) { last = i; sinceLast = 0f }
                val w = inks[i].width
                if (width + w > limit && last > start) { out += start until last; start = last; width = sinceLast }
                width += w + after(i); sinceLast += w + after(i)
            }
            out += start until units.size
            return out
        }
        var limit = room
        val fewest = rows(room).size
        if (fewest > 1) { var low = room / fewest * 0.6f; var high = room; repeat(7) { val mid = (low + high) / 2; if (rows(mid).size <= fewest) high = mid else low = mid }; limit = high }
        val out = ArrayList<Piece>(units.size)
        var y = 0f
        for (row in rows(limit)) {
            val width = row.sumOf { (inks[it].width + if (it < row.last) after(it) else 0f).toDouble() }.toFloat()
            // Rows stand as far apart as their letters are large, whatever room a font claims for itself.
            val rise = row.maxOf { inks[it].em } * 0.95f; val fall = row.maxOf { inks[it].em } * 0.27f
            var x = when (align) { WordsAlign.LEFT -> 0f; WordsAlign.CENTER -> (room - width) / 2; WordsAlign.RIGHT -> room - width }
            if (rtl) x += width
            for (i in row) {
                val w = inks[i].width
                if (rtl) x -= w
                out += Piece(units[i], inks[i], x, y + rise, symbol(units[i]))
                x += if (rtl) -after(i) else w + after(i)
            }
            y += rise + fall
        }
        return Block(out, y)
    }

    companion object {
        /** The page starts for the next line this much before its first word. */
        private const val LEAD_MS = 220L
        private const val EDGE = 6
        private const val KINETIC_WORDS = 7
        private const val INK_RGB = 0xEDE8E1
        private val INK = Color(0xFFEDE8E1)
        private val SLOW_TO_GO = setOf(WordMotion.SMOKE, WordMotion.SHATTER, WordMotion.ECHO, WordMotion.DRIFT)
        private val BLURRED = setOf(WordMotion.DRIFT, WordMotion.CINEMATIC, WordMotion.FOCUS)
        /** How large each presentation sets its letters, in the order of [WordsMode]. */
        private val SIZES = floatArrayOf(2.1f, 1.45f, 1.22f, 1f, 1.38f, 1.55f, 0.66f, 1f)

        /** What of a look decides where the letters stand; everything else can change under a page that is laid. */
        fun setting(look: WordsLook): Any = listOf(look.mode, look.face, look.size, look.weight, look.tracking, look.spacing, look.gaps, look.align, look.case, look.symbols, look.act == WordMotion.CINEMATIC)
    }
}
