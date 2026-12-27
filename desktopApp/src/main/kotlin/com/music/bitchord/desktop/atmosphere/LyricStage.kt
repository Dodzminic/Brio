package com.music.bitchord.desktop.atmosphere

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
import androidx.compose.runtime.LongState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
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
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.lyrics.LyricAlignment
import com.music.bitchord.data.lyrics.LyricLine
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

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
) {
    val measurer = rememberTextMeasurer(0)
    val base = MaterialTheme.typography.displaySmall
    val painters = if (look.symbols) symbolPainters() else emptyMap()
    val page = remember(lines, under, look.style, look.size, look.weight, look.spacing, look.align, look.symbols, base, letters) { LyricPage(lines, under, look, base, measurer, letters) }
    val live by rememberUpdatedState(look)
    val mood by rememberUpdatedState(energy)
    val going by rememberUpdatedState(playing)
    Spacer(
        modifier.fillMaxSize().semantics { contentDescription = "Lyrics" }.drawBehind {
            with(page) { draw(clock.longValue, live, highlight, calm || live.calm, going, alone, mood, painters) }
        },
    )
}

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

private class LaidUnit(val unit: LyricUnit, val text: TextLayoutResult, val x: Float, val y: Float, val symbol: LyricSymbol?)

private class LaidBlock(val units: List<LaidUnit>, val height: Float)

private class LaidLine(val main: LaidBlock, val back: LaidBlock?, val note: TextLayoutResult?, val align: WordsAlign, val rtl: Boolean, val index: Int, val fromMs: Long, val untilMs: Long, val gap: Float) {
    val height = main.height + (back?.let { it.height + gap * 0.4f } ?: 0f) + (note?.let { it.size.height + gap * 0.3f } ?: 0f)
    /** Settled when its turn comes, so it never changes its mind halfway. */
    var style: WordStyle? = null
}

/** The song's lines as they are laid for one size of page, and where the page stands. Only the few that show are ever laid. */
internal class LyricPage(
    private val lines: List<LyricLine>, private val under: List<LyricLine>?, private val look: WordsLook,
    private val base: TextStyle, private val measurer: TextMeasurer, private val letters: Float,
) {
    private val traits = traitsOf(look.style)
    private val laid = object : LinkedHashMap<Int, LaidLine>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, LaidLine>) = size > 20
    }
    private val pose = WordPose()
    private var size = Size.Zero
    private var em = 0f
    private var density = 1f
    private var fontScale = 1f
    private var focus = Int.MIN_VALUE
    /** How far the page still is from where the line being sung belongs. */
    private var slide = 0f
    private var lastFrame = 0L
    private val duet = lines.any { it.alignment == LyricAlignment.End }

    fun DrawScope.draw(now: Long, look: WordsLook, highlight: Color, calm: Boolean, playing: Boolean, alone: Boolean, energy: () -> Float, symbols: Map<LyricSymbol, VectorPainter>) {
        if (size.width < 40f || size.height < 40f || lines.isEmpty()) return
        if (this@LyricPage.size != size || this@LyricPage.density != density || this@LyricPage.fontScale != fontScale) {
            this@LyricPage.size = size; this@LyricPage.density = density; this@LyricPage.fontScale = fontScale
            em = max(15f * density, min(size.height * letters * (0.62f + 0.95f * look.size) * traits.scale, size.width * 0.13f))
            laid.clear(); focus = Int.MIN_VALUE
        }
        val spacing = em * (0.35f + 1.15f * look.spacing)
        val at = max(0, lineAt(lines, now + LEAD_MS))
        val nanos = System.nanoTime()
        val dt = if (lastFrame == 0L) 0f else ((nanos - lastFrame) / 1e9f).coerceIn(0f, 0.1f)
        lastFrame = nanos
        if (at != focus) {
            // The next line or two is glided to; a jump further away is simply there.
            slide = if (focus == Int.MIN_VALUE || abs(at - focus) > 3 || calm || !playing) 0f else slide + apart(focus, at, spacing)
            focus = at
        }
        slide = if (!playing || calm) 0f else slide * exp(-dt * 4.2f / traits.glide)
        if (abs(slide) < 0.3f) slide = 0f

        val middle = size.height / 2 + slide
        var y = middle - line(at).height / 2
        for (i in at..min(lines.lastIndex, at + if (alone) 1 else 6)) {
            val one = line(i)
            if (y > size.height * 1.05f) break
            paint(one, i, y, now, look, highlight, calm, alone, energy, symbols)
            y += one.height + if (one.height > 0) spacing else 0f
        }
        y = middle - line(at).height / 2
        for (i in at - 1 downTo max(0, at - if (alone) 1 else 6)) {
            val one = line(i)
            y -= one.height + if (one.height > 0) spacing else 0f
            if (y + one.height < -size.height * 0.05f) break
            paint(one, i, y, now, look, highlight, calm, alone, energy, symbols)
        }
    }

    /** From the middle of line [a] to the middle of line [b], down the page. */
    private fun apart(a: Int, b: Int, spacing: Float): Float {
        val from = min(a, b); val to = max(a, b)
        var sum = -(line(from).height + line(to).height) / 2
        for (i in from..to) { val h = line(i).height; sum += h; if (h > 0 && i < to) sum += spacing }
        return if (b > a) sum else -sum
    }

    private fun DrawScope.paint(one: LaidLine, index: Int, top: Float, now: Long, look: WordsLook, highlight: Color, calm: Boolean, alone: Boolean, energy: () -> Float, symbols: Map<LyricSymbol, VectorPainter>) {
        if (one.main.units.isEmpty()) return
        // How much this line has the stage: from just before its time until it is over and the next has begun.
        val next = lines.getOrNull(index + 1)
        val over = max(one.untilMs, if (next == null || next.isGap) one.untilMs else min(next.timeMs, one.untilMs + 6_000))
        val on = smooth(((now - one.fromMs + LEAD_MS) / 240f).coerceIn(0f, 1f)) * (1 - smooth(((now - over + if (alone) LEAD_MS else 0) / (if (alone) 150f else 420f)).coerceIn(0f, 1f)))
        val away = abs(index - focus)
        val rest = if (alone) 0f else (if (index < focus || now > over) look.before else if (traits.hides && !calm) 0f else look.after) * 0.62f.pow(max(0, away - 1))
        if (on <= 0f && rest <= 0.01f) return
        val style = if (look.style != WordStyle.ADAPTIVE) look.style else one.style ?: adaptedStyle(one.main.units.map { it.unit }, energy()).also { if (now >= one.fromMs - LEAD_MS) one.style = it }
        val back = 1f - 0.22f * look.depth * (1 - on) * min(2, max(1, away)) * 0.7f
        val pivot = Offset(when (one.align) { WordsAlign.LEFT -> 0f; WordsAlign.CENTER -> size.width / 2; WordsAlign.RIGHT -> size.width }, top + one.main.height / 2)
        withTransform({ scale(back, back, pivot) }) {
            block(one.main, one, top, now, style, look, highlight, calm, on, rest, 1f, alone, index * 31, symbols)
            var y = top + one.main.height
            one.back?.let { y += one.gap * 0.4f; block(it, one, y, now, style, look, highlight, calm, on, rest * 0.8f, 0.8f, alone, index * 31 + 7, emptyMap()); y += it.height }
            one.note?.let { drawText(it, INK, Offset(0f, y + one.gap * 0.3f), alpha = (rest + (0.74f - rest) * on).coerceIn(0f, 1f)) }
        }
    }

    private fun DrawScope.block(block: LaidBlock, one: LaidLine, top: Float, now: Long, style: WordStyle, look: WordsLook, highlight: Color, calm: Boolean, on: Float, rest: Float, dim: Float, alone: Boolean, seed: Int, symbols: Map<LyricSymbol, VectorPainter>) {
        val sweeps = traitsOf(style).sweeps
        val whole = block.units.first().unit.word < 0
        // A line without word times moves as one: everything turns about its middle.
        val center = Offset(size.width / 2, top + block.height / 2)
        block.units.forEachIndexed { i, piece ->
            poseOf(style, look, piece.unit, now, if (whole) seed else seed + i, calm, pose)
            val w = piece.text.size.width; val h = piece.text.size.height
            val spot = Offset(piece.x, top + piece.y)
            // Gone before the edges of the page, where the controls and the spectrum stand.
            val seen = if (alone) 1f else smooth((min(spot.y + h * 0.7f, size.height * 0.90f - spot.y - h * 0.5f) / (size.height * 0.17f)).coerceIn(0f, 1f))
            val alpha = ((rest + (pose.alpha * dim - rest) * on) * seen).coerceIn(0f, 1f)
            if (alpha <= 0.006f) return@forEachIndexed
            val pivot = if (whole) center else Offset(spot.x + w / 2f, spot.y + h / 2f)
            val lit = lerp(INK, highlight, pose.lit * on)
            // A long word grows less, so it never runs into the next one.
            val grow = 1 + (if (whole) pose.scale - 1 else min(pose.scale - 1, em * (if (traits.hides) 0.62f else 0.34f) / max(1, w))) * on
            withTransform({
                translate(pose.x * em * on, pose.y * em * on)
                if (pose.turn != 0f) rotate(pose.turn * on, pivot)
                scale(grow, grow, pivot)
            }) {
                val word = piece.unit.word
                if (sweeps && !calm && word >= 0 && now in piece.unit.startMs until piece.unit.endMs) {
                    val timed = wordOf(one, block, word)
                    val part = if (timed == null) 1f else (timed.charsSungAt(now) / max(1, timed.text.length)).coerceIn(0f, 1f)
                    val edge = (em * 0.30f / max(1, w)).coerceAtMost(0.5f)
                    val a = part * (1 + 2 * edge) - edge
                    val ahead = INK.copy(alpha = ((rest + (pose.waiting * dim - rest) * on) * seen).coerceIn(0f, 1f)); val done = lit.copy(alpha = ((rest + (dim - rest) * on) * seen).coerceIn(0f, 1f))
                    val from = (a - edge).coerceIn(0f, 0.999f); val to = (a + edge).coerceIn(from + 0.001f, 1f)
                    val brush = if (one.rtl) Brush.horizontalGradient(0f to ahead, 1 - to to ahead, 1 - from to done, 1f to done) else Brush.horizontalGradient(0f to done, from to done, to to ahead, 1f to ahead)
                    drawText(piece.text, brush, spot)
                } else if (pose.soft * on > 0.004f) {
                    // Out of focus: a few faint copies a little apart, which a real blur of moving text would cost far more than.
                    val r = pose.soft * em * on
                    for (k in SOFT) drawText(piece.text, lit, spot + Offset(k.x * r, k.y * r), alpha = alpha * 0.26f)
                } else {
                    if (pose.trail * on > 0.004f) for (k in 1..3) drawText(piece.text, lit, spot + Offset(0f, k * pose.trail * em * on * 0.5f), alpha = alpha * 0.16f / k)
                    drawText(piece.text, if (sweeps && word >= 0 && now < piece.unit.startMs) INK else lit, spot, alpha = alpha)
                }
                val painter = piece.symbol?.let(symbols::get)
                if (painter != null && now >= piece.unit.startMs) {
                    val t = (now - piece.unit.startMs) / 1000f
                    val show = smooth((t / 0.22f).coerceIn(0f, 1f)) * (1 - smooth(((t - 1.5f) / 0.7f).coerceIn(0f, 1f))) * on
                    if (show > 0.01f) {
                        val side = em * 0.36f * (0.7f + 0.3f * show)
                        translate(spot.x + w - side * 0.15f, spot.y - side * (0.28f + 0.35f * smooth((t / 2.2f).coerceIn(0f, 1f)))) { with(painter) { draw(Size(side, side), alpha = 0.85f * show, colorFilter = ColorFilter.tint(highlight)) } }
                    }
                }
            }
        }
    }

    private fun wordOf(one: LaidLine, block: LaidBlock, word: Int) = (if (block === one.main) lines[one.index] else lines[one.index].background)?.words?.getOrNull(word)

    private fun line(index: Int): LaidLine = laid.getOrPut(index) {
        val line = lines[index]
        val align = if (duet && look.align != WordsAlign.CENTER) (if (line.alignment == LyricAlignment.End) WordsAlign.RIGHT else WordsAlign.LEFT) else look.align
        val until = endOf(lines, index)
        val rtl = line.text.firstOrNull { it.isLetter() }?.let { Character.getDirectionality(it) == Character.DIRECTIONALITY_RIGHT_TO_LEFT || Character.getDirectionality(it) == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC } == true
        val main = lay(unitsOf(line, until), em, align, rtl, traits.varied)
        val back = line.background?.let { lay(unitsOf(it, it.endMs), em * 0.62f, align, rtl, false) }?.takeIf { it.units.isNotEmpty() }
        val note = under?.getOrNull(index)?.text?.trim()?.takeIf { it.isNotEmpty() && it != line.text.trim() }?.let {
            measurer.measure(
                it, style(em * 0.44f, -160).copy(textAlign = when (align) { WordsAlign.LEFT -> TextAlign.Left; WordsAlign.CENTER -> TextAlign.Center; WordsAlign.RIGHT -> TextAlign.Right }),
                constraints = Constraints.fixedWidth(size.width.toInt()), density = androidx.compose.ui.unit.Density(density, fontScale),
            )
        }
        LaidLine(main, back, note, align, rtl, index, line.timeMs, until, em)
    }

    private fun style(px: Float, more: Int): TextStyle {
        val weight = (300 + 500 * look.weight + traits.weight + more).roundToInt().coerceIn(200, 900)
        val sp = px / (density * fontScale)
        return base.copy(fontSize = sp.sp, lineHeight = (sp * 1.18f).sp, letterSpacing = (-0.012f * sp).sp, fontWeight = FontWeight(weight))
    }

    /** Pieces set in rows that come out about equally long, on a shared baseline. */
    private fun lay(units: List<LyricUnit>, px: Float, align: WordsAlign, rtl: Boolean, varied: Boolean): LaidBlock {
        if (units.isEmpty()) return LaidBlock(emptyList(), 0f)
        val room = size.width
        val sizes = if (varied) variedSizes(units) else null
        val measured = units.mapIndexed { i, unit -> measurer.measure(unit.text, style(px * (sizes?.get(i) ?: 1f), 0), constraints = Constraints(maxWidth = room.toInt()), density = androidx.compose.ui.unit.Density(density, fontScale)) }
        val space = px * traits.space
        fun after(i: Int) = if (units[i].spaced) space else 0f
        // Where a row may end: at a space, or between characters of a script that has none.
        fun breaks(i: Int) = i > 0 && (units[i - 1].spaced || units[i].text.firstOrNull()?.let { Character.isIdeographic(it.code) || it in '\u3040'..'\u30ff' } == true)
        fun rows(limit: Float): List<IntRange> {
            val out = ArrayList<IntRange>(); var start = 0; var last = 0; var width = 0f; var sinceLast = 0f
            for (i in units.indices) {
                if (breaks(i)) { last = i; sinceLast = 0f }
                val w = measured[i].size.width
                if (width + w > limit && last > start) { out += start until last; start = last; width = sinceLast }
                width += w + after(i); sinceLast += w + after(i)
            }
            out += start until units.size
            return out
        }
        var limit = room
        val fewest = rows(room).size
        if (fewest > 1) { var low = room / fewest * 0.6f; var high = room; repeat(7) { val mid = (low + high) / 2; if (rows(mid).size <= fewest) high = mid else low = mid }; limit = high }
        val out = ArrayList<LaidUnit>(units.size)
        var y = 0f
        for (row in rows(limit)) {
            val width = row.sumOf { (measured[it].size.width + if (it < row.last) after(it) else 0f).toDouble() }.toFloat()
            val rise = row.maxOf { measured[it].firstBaseline }
            val fall = row.maxOf { measured[it].size.height - measured[it].firstBaseline }
            var x = when (align) { WordsAlign.LEFT -> 0f; WordsAlign.CENTER -> (room - width) / 2; WordsAlign.RIGHT -> room - width }
            if (rtl) x += width
            for (i in row) {
                val w = measured[i].size.width
                if (rtl) x -= w
                out += LaidUnit(units[i], measured[i], x, y + rise - measured[i].firstBaseline, if (look.symbols) symbolOf(units[i].text) else null)
                x += if (rtl) -after(i) else w + after(i)
            }
            y += rise + fall
        }
        return LaidBlock(out, y)
    }

    private companion object {
        /** The page starts for the next line this much before its first word. */
        const val LEAD_MS = 220L
        val INK = Color(0xFFEDE8E1)
        val SOFT = listOf(Offset(-0.8f, -0.5f), Offset(0.8f, 0.5f), Offset(0.5f, -0.8f), Offset(-0.5f, 0.8f), Offset.Zero)
    }
}
