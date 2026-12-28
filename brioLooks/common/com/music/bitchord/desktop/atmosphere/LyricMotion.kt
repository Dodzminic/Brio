package com.music.bitchord.desktop.atmosphere

import com.music.bitchord.ui.player.isIdeograph
import com.music.bitchord.data.lyrics.LyricLine
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** A piece of a line that moves on its own: a word where its time is known, or the whole line where only the line's is. */
internal class LyricUnit(
    val text: String, val spaced: Boolean, val startMs: Long, val endMs: Long,
    /** Index into the line's own words, -1 without word times. */
    val word: Int,
    /** Where this piece begins in its word, and how many letters that word has: only a word that is set in two pieces needs it. */
    val from: Int = 0, val of: Int = text.length,
) {
    /** 0..1, how much longer than spoken this is held. */
    val held: Float = if (word < 0) 0f else (((endMs - startMs) / 1000f - 0.38f) / 1.1f).coerceIn(0f, 1f)
}

/** Written without spaces, so a row may end between any two of its letters. */
internal fun unspacedScript(c: Char) = isIdeograph(c.code) || c in '\u3040'..'\u30ff'

/**
 * [line] cut at its own word times and nowhere else. Every character of the text is in exactly one piece, whatever
 * the provider left out of its words. A line without word times keeps one time for all of it: none is made up.
 */
internal fun unitsOf(line: LyricLine, untilMs: Long): List<LyricUnit> {
    if (line.text.isBlank()) return emptyList()
    val spans = line.wordSpans
    val usable = line.words.isNotEmpty() && spans.zipWithNext().all { (a, b) -> a.first < b.first } && spans.last().first < line.text.length
    if (!usable) {
        val until = max(untilMs, line.timeMs + 1)
        return line.text.trim().split(Regex("\\s+")).flatMap { word ->
            // Cut only where such a script lets a row end; the time stays the line's.
            val ends = (1 until word.length).filter { unspacedScript(word[it - 1]) && unspacedScript(word[it]) } + word.length
            var from = 0
            ends.map { to -> LyricUnit(word.substring(from, to), to == word.length, line.timeMs, until, -1).also { from = to } }
        }
    }
    return line.words.mapIndexed { index, word ->
        val from = if (index == 0) 0 else spans[index].first
        val to = spans.getOrNull(index + 1)?.first ?: line.text.length
        val piece = line.text.substring(from, to)
        LyricUnit(piece.trim(), piece.lastOrNull()?.isWhitespace() == true, word.startMs, max(word.endMs, word.startMs + 1), index)
    }
}

/** How one piece stands at one moment. Written over for each, so a frame makes no garbage. Lengths are in shares of the letter height. */
internal class WordPose {
    var sx = 1f; var sy = 1f
    var x = 0f; var y = 0f
    var turn = 0f
    var alpha = 1f
    /** 0 in the color of what is still to come, 1 in the highlight. */
    var lit = 0f
    /** 0 sharp, 1 wholly out of focus. */
    var soft = 0f
    /** The way it came, for the blur behind a quick move. */
    var trailX = 0f; var trailY = 0f
    /** How many of its letters show, 0..1, and whether they are typed or rise. */
    var letters = 1f; var typed = false
    /** 1 is an outline and nothing in it. */
    var hollow = 0f
    var shatter = 0f; var smoke = 0f; var echo = 0f
    /** How far red and blue stand apart. */
    var chroma = 0f
    /** How far it still has to come, and how far it has gone, 0..1. */
    var come = 0f; var gone = 0f

    fun rest(): WordPose = apply {
        sx = 1f; sy = 1f; x = 0f; y = 0f; turn = 0f; alpha = 1f; lit = 0f; soft = 0f; trailX = 0f; trailY = 0f
        letters = 1f; typed = false; hollow = 0f; shatter = 0f; smoke = 0f; echo = 0f; chroma = 0f; come = 0f; gone = 0f
    }
}

/** The three moves of a word, whoever chose them. */
internal data class WordMix(val enter: WordMotion, val act: WordMotion, val leave: WordMotion) {
    /** The light crosses a word with the singing, not all at once. */
    val sweeps: Boolean get() = act == WordMotion.RHYTHM || act == WordMotion.BALLAD || act == WordMotion.EXPRESSION || act == WordMotion.CINEMATIC || act == WordMotion.OUTLINE
    /** Seconds a scrolling page takes to come to the next line. */
    val glide: Float get() = when (if (act != WordMotion.NONE) act else enter) {
        WordMotion.IMPACT -> 0.14f; WordMotion.SLAM -> 0.20f; WordMotion.PUNCH -> 0.26f; WordMotion.RHYTHM -> 0.32f; WordMotion.GROOVE -> 0.40f; WordMotion.EXPRESSION -> 0.60f
        WordMotion.CINEMATIC -> 0.75f; WordMotion.BALLAD -> 0.85f; WordMotion.DRIFT, WordMotion.FLOAT -> 1.00f; else -> 0.50f
    }
}

private enum class Curve { SPRING, OUT, SMOOTH, EVEN, FALL }

/** Seconds a word takes to arrive, how much of that lies before it is sung, and the seconds it takes to go. */
private class Tempo(val enter: Float, val lead: Float, val curve: Curve, val leave: Float)

private fun tempoOf(motion: WordMotion): Tempo = TEMPOS[motion.ordinal]
private val TEMPOS = WordMotion.entries.map {
    when (it) {
        WordMotion.NONE, WordMotion.EXPRESSION -> Tempo(0.18f, 0.06f, Curve.SMOOTH, 0.42f)
        WordMotion.PUNCH -> Tempo(0.34f, 0.03f, Curve.SPRING, 0.20f)
        WordMotion.GROOVE -> Tempo(0.62f, 0.03f, Curve.SPRING, 0.40f)
        WordMotion.DRIFT -> Tempo(0.95f, 0.40f, Curve.SMOOTH, 0.90f)
        WordMotion.IMPACT -> Tempo(0.22f, 0.04f, Curve.OUT, 0.22f)
        WordMotion.BALLAD -> Tempo(0.70f, 0.20f, Curve.SMOOTH, 0.70f)
        WordMotion.RHYTHM -> Tempo(0.20f, 0.03f, Curve.OUT, 0.42f)
        WordMotion.CINEMATIC -> Tempo(0.80f, 0.18f, Curve.OUT, 0.55f)
        WordMotion.ELASTIC -> Tempo(0.60f, 0.03f, Curve.SPRING, 0.34f)
        WordMotion.SLAM -> Tempo(0.34f, 0.10f, Curve.FALL, 0.28f)
        WordMotion.REVEAL -> Tempo(0.50f, 0.06f, Curve.EVEN, 0.30f)
        WordMotion.SHATTER -> Tempo(0.50f, 0.14f, Curve.OUT, 0.60f)
        WordMotion.SMOKE -> Tempo(0.80f, 0.24f, Curve.SMOOTH, 0.85f)
        WordMotion.ECHO -> Tempo(0.55f, 0.08f, Curve.OUT, 0.50f)
        WordMotion.OUTLINE -> Tempo(0.55f, 0.16f, Curve.EVEN, 0.45f)
        WordMotion.FLY -> Tempo(0.45f, 0.10f, Curve.OUT, 0.32f)
        WordMotion.CHROMATIC -> Tempo(0.45f, 0.06f, Curve.OUT, 0.35f)
        WordMotion.FOCUS -> Tempo(0.55f, 0.16f, Curve.SMOOTH, 0.45f)
        WordMotion.STRETCH -> Tempo(0.42f, 0.05f, Curve.OUT, 0.30f)
        WordMotion.FLOAT -> Tempo(1.20f, 0.40f, Curve.SMOOTH, 0.90f)
        WordMotion.TYPEWRITER -> Tempo(0.34f, 0.03f, Curve.EVEN, 0.26f)
    }
}

/** What Duration does to a move: half of it to twice. */
private fun WordsLook.long() = 0.5f * 4f.pow(length)
/** What Speed does to a word while it is sung: slower or quicker, 1 in the middle. */
private fun WordsLook.quick() = 0.6f * 2.78f.pow(speed)
/** A whole line carries far more ink than a word, so it moves far less. */
private fun WordsLook.amp(unit: LyricUnit) = (0.25f + 1.5f * motion) * (if (unit.word < 0) 0.34f else 1f) * (if (mode == WordsMode.MINIMAL) 0.22f else 1f)

internal fun leaveSeconds(motion: WordMotion, look: WordsLook): Float = tempoOf(motion).leave * look.long()

/** How far a word still is from its place at [t] seconds after it is sung: 1 not here yet, 0 at home, below 0 where a spring runs past it. */
internal fun toCome(motion: WordMotion, look: WordsLook, t: Float, sung: Float): Float {
    val tempo = tempoOf(motion)
    // Letters come with the voice where its length is known.
    val length = if ((motion == WordMotion.TYPEWRITER || motion == WordMotion.REVEAL) && sung > 0f) (sung * 0.7f).coerceIn(0.12f, 0.7f) else tempo.enter
    val x = (t + tempo.lead) / (length * look.long())
    if (x <= 0f) return 1f
    if (tempo.curve == Curve.SPRING) return if (x > 3f) 0f else exp(-(7.5f - 4.2f * look.bounce) * x) * cos((3.5f + 8.5f * look.bounce) * x)
    if (x >= 1f) return 0f
    return when (tempo.curve) {
        Curve.OUT -> (1 - x) * (1 - x) * (1 - x)
        Curve.SMOOTH -> 1 - smooth(x)
        // Falling takes the first part of it, giving way the rest.
        Curve.FALL -> if (x < 0.42f) 1 - (x / 0.42f) * (x / 0.42f) else 0f
        else -> 1 - x
    }
}

/** How far a word has gone at [t] seconds after it began to leave: 0 at home, 1 gone. */
internal fun goneBy(motion: WordMotion, look: WordsLook, t: Float): Float {
    if (t <= 0f) return 0f
    val x = t / leaveSeconds(motion, look)
    if (x >= 1f) return 1f
    return when (tempoOf(motion).curve) { Curve.SMOOTH -> smooth(x); Curve.EVEN -> x; else -> x * x }
}

private fun rise(from: Float, to: Float, x: Float) = smooth(((x - from) / (to - from)).coerceIn(0f, 1f))

/** [motion] with the word [a] of the way out, [dir] 1 on its way in and -1 on its way out. It adds to what the pose already holds. */
private fun WordPose.away(motion: WordMotion, look: WordsLook, a: Float, dir: Float, amp: Float, side: Float, seed: Int) {
    val far = a.coerceIn(0f, 1f)
    val near = 1 - far
    val much = min(amp, 1.75f)
    val twist = look.rotation * 2f
    fun grow(x: Float, y: Float = x) { sx *= max(0.05f, x); sy *= max(0.05f, y) }
    when (motion) {
        WordMotion.NONE, WordMotion.EXPRESSION -> alpha *= near
        WordMotion.PUNCH -> { grow(1 - 0.42f * a * much); alpha *= min(1f, near * 2.4f) }
        WordMotion.GROOVE -> { y -= 0.52f * a * much * dir; turn += side * 6f * a * much * twist; alpha *= min(1f, near * 2f) }
        WordMotion.DRIFT -> { y += 0.42f * far * much * dir; x += side * 0.22f * far * much; grow(1 - 0.12f * far * much * (0.5f + look.depth)); soft = max(soft, far * (0.35f + 0.65f * look.blur)); alpha *= near }
        WordMotion.IMPACT -> { grow(1 + (if (dir > 0) 0.62f else 0.9f) * far * much); trailY += 0.24f * look.blur * far * much; alpha *= if (dir > 0) min(1f, near * 3f) else near * near }
        WordMotion.BALLAD -> { y += 0.10f * far * much * dir; alpha *= near }
        WordMotion.RHYTHM -> { y += 0.42f * far * much; grow(1 - 0.10f * far * much); trailY += 0.14f * look.blur * far; alpha *= near }
        WordMotion.CINEMATIC -> { grow(1 + 0.13f * far * much * dir, 1 + 0.13f * far * much * dir); x += side * 0.05f * far; soft = max(soft, far * (0.25f + 0.6f * look.blur)); alpha *= near }
        WordMotion.ELASTIC -> { grow(1 - 0.55f * a * min(much, 1.4f), 1 + 0.45f * a * min(much, 1.4f)); alpha *= min(1f, near * 2.4f) }
        WordMotion.SLAM -> { y -= 1.25f * far * min(much, 1.5f) * dir; trailY -= 0.42f * look.blur * far * dir; turn += side * 2.2f * far * twist; alpha *= min(1f, near * 2.2f) }
        WordMotion.REVEAL -> letters = min(letters, near)
        WordMotion.SHATTER -> { shatter = max(shatter, far); alpha *= min(1f, near * 2.6f) }
        WordMotion.SMOKE -> { smoke = max(smoke, far); alpha *= min(1f, near * 3f) }
        WordMotion.ECHO -> { echo = max(echo, if (dir > 0) far * min(1f, near * 4f) else min(1f, far * 3f) * near); grow(1 + 0.05f * far * much); alpha *= if (dir > 0) min(1f, near * 1.6f) else near * near }
        WordMotion.OUTLINE -> { hollow = max(hollow, min(1f, far * 1.8f)); alpha *= min(1f, near * 2.2f) }
        WordMotion.FLY -> {
            // From one side, the other or below; on its way out it keeps going.
            val way = seed.mod(3); val run = 2.6f * far * much
            if (way == 2) { y += run * 0.62f * dir; trailY += 0.55f * look.blur * far * dir } else { val to = if (way == 0) -1f else 1f; x += to * run * dir; trailX += to * 0.8f * look.blur * far * dir; turn += to * 3f * far * twist }
            alpha *= min(1f, near * 1.5f)
        }
        WordMotion.CHROMATIC -> { chroma += 0.24f * far * much; alpha *= min(1f, near * 1.8f) }
        WordMotion.FOCUS -> { soft = max(soft, far); grow(1 + 0.07f * far * much * dir); alpha *= min(1f, near * 1.35f) }
        WordMotion.STRETCH -> { grow(1 + 1.1f * far * min(much, 1.5f), 1 - 0.45f * far * min(much, 1.5f)); alpha *= min(1f, near * 1.7f) }
        WordMotion.FLOAT -> { y += 0.62f * far * much * dir; turn += side * 3.5f * far * twist; alpha *= near }
        WordMotion.TYPEWRITER -> { letters = min(letters, near); typed = true }
    }
}

/** What a word does while it is sung, and just after. [t] seconds since it began, [long] how long it lasts. */
private fun WordPose.sung(motion: WordMotion, look: WordsLook, unit: LyricUnit, t: Float, long: Float, now: Long, amp: Float, side: Float, seed: Int) {
    val spring = 0.3f + 1.4f * look.bounce
    val twist = look.rotation * 2f
    val quick = look.quick()
    val since = t - long
    val q = t * quick
    fun grow(x: Float, y: Float = x) { sx *= x; sy *= y }
    when (motion) {
        WordMotion.PUNCH -> {
            val hit = if (t < 0) 0f else min(t / 0.055f, 1f) * exp(-max(0f, q - 0.055f) * 7.5f)
            grow(1f + amp * (0.19f * hit * spring + 0.07f * unit.held * rise(0.05f, 0.4f, t) * (1 - rise(0f, 0.35f, since))))
            y -= 0.07f * amp * hit * spring
            if (t in 0f..0.09f) trailY += look.blur * 0.10f * amp * (1 - t / 0.09f)
        }
        WordMotion.GROOVE -> if (t > -0.05f) {
            val at = max(0f, q); val swing = exp(-4.6f * at)
            y -= 0.24f * amp * spring * swing * sin(TURN * 2.3f * at)
            turn += side * 3.4f * amp * twist * swing * sin(TURN * 1.7f * at + 0.5f) * rise(0f, 0.06f, at)
            grow(1f + 0.10f * amp * swing * cos(TURN * 2.3f * at) * rise(0f, 0.05f, at))
        }
        WordMotion.DRIFT -> { val go = rise(0f, 3.4f / quick, t); y -= 0.12f * amp * go; x += side * 0.05f * amp * go }
        WordMotion.IMPACT -> if (t >= 0) { val hit = exp(-q * 15f); grow(1f + 0.30f * amp * hit); x += 0.035f * amp * sin(q * 95f) * exp(-q * 11f) }
        WordMotion.BALLAD -> { val swell = if (t <= 0) 0f else sin(PI.toFloat() * (q / (long + 0.9f)).coerceIn(0f, 1f)); grow(1f + amp * swell * (0.020f + 0.075f * unit.held)); y -= 0.045f * amp * swell * (0.5f + unit.held) }
        WordMotion.RHYTHM -> y -= 0.075f * amp * rise(0f, 0.09f, t) * (1 - rise(0f, 0.22f, since))
        WordMotion.EXPRESSION -> { val swell = if (t <= 0) 0f else exp(-2.6f * q) * rise(0f, 0.12f, t); grow(1f + 0.085f * amp * swell * spring); turn += side * 1.5f * amp * twist * swell }
        WordMotion.CINEMATIC -> grow(1f + 0.03f * amp * (0.35f + unit.held) * rise(0f, long + 0.2f, t))
        WordMotion.ELASTIC -> if (t > 0) { val jelly = exp(-4.4f * q) * sin(TURN * 2.7f * q) * spring; grow(1f + 0.20f * amp * jelly, 1f - 0.20f * amp * jelly) }
        WordMotion.SLAM -> if (t > 0) { val give = min(t / 0.03f, 1f) * exp(-8.5f * q); grow(1f + 0.13f * amp * give, 1f - 0.18f * amp * give); y += 0.09f * amp * give }
        WordMotion.ECHO -> echo = max(echo, rise(0f, 0.08f, t) * exp(-(2.6f - 1.6f * unit.held) * max(0f, q)) * min(1f, amp))
        WordMotion.OUTLINE -> hollow = max(hollow, 1 - rise(0f, 0.12f, t))
        WordMotion.CHROMATIC -> if (t > 0) chroma += amp * (0.085f * exp(-6f * q) + 0.012f * (1 - rise(0f, 0.3f, since)))
        WordMotion.STRETCH -> { val pull = rise(0f, max(0.18f, long * 0.8f), t) * (1 - rise(0f, 0.28f, since)); grow(1f + 0.24f * amp * pull * (0.3f + unit.held), 1f - 0.05f * amp * pull) }
        WordMotion.FLOAT -> { val s = now / 1000f * quick + seed * 1.7f; y += 0.055f * amp * sin(s * 1.1f); x += 0.03f * amp * sin(s * 0.7f + 1f); turn += 0.9f * amp * twist * sin(s * 0.8f + 2f) }
        else -> Unit
    }
}

/**
 * One piece at [now], in milliseconds of the song: a pure answer, so a seek, a pause or a dropped frame can never leave
 * it somewhere it should not be. It begins to leave at [leaveMs]. [seed] gives neighbours a different hand; it never
 * changes for one word.
 */
internal fun poseOf(mix: WordMix, look: WordsLook, unit: LyricUnit, now: Long, leaveMs: Long, seed: Int, calm: Boolean, into: WordPose): WordPose = into.rest().apply {
    val t = (now - unit.startMs) / 1000f
    val long = (unit.endMs - unit.startMs) / 1000f
    lit = rise(-0.06f, 0.12f, t)
    if (calm) {
        come = toCome(WordMotion.NONE, look, t, 0f); gone = goneBy(WordMotion.NONE, look, (now - leaveMs) / 1000f)
        alpha = (1 - come) * (1 - gone)
        return@apply
    }
    val amp = look.amp(unit)
    val side = if (seed.mod(2) == 0) 1f else -1f
    sung(mix.act, look, unit, t, long, now, amp, side, seed)
    val out = toCome(mix.enter, look, t, if (unit.word < 0) 0f else long)
    come = out.coerceIn(0f, 1f)
    if (out != 0f) away(mix.enter, look, out, 1f, amp, side, seed)
    else if (mix.enter == WordMotion.SLAM) {
        // It has landed: the letters give a little and come back.
        val x = t + 0.10f - 0.42f * 0.34f * look.long()
        val give = exp(-9f * max(0f, x)) * min(amp, 1.4f) * cos(13f * look.bounce * max(0f, x))
        sx *= 1 + 0.12f * give; sy *= 1 - 0.17f * give; y += 0.08f * give
    }
    gone = goneBy(mix.leave, look, (now - leaveMs) / 1000f)
    if (gone > 0f) away(mix.leave, look, gone, -1f, amp, side, seed + 1)
    alpha = alpha.coerceIn(0f, 1f)
}

private const val TURN = 2 * PI.toFloat()

/**
 * The moves that suit one line: how fast it is sung, how long its words are held, and how lively the music measures.
 * It never looks at what the words mean, and says nothing about verses or choruses.
 */
internal fun adaptedMix(units: List<LyricUnit>, energy: Float): WordMix {
    fun of(enter: WordMotion, act: WordMotion) = WordMix(enter, act, if (energy < 0.3f) WordMotion.DRIFT else WordMotion.NONE)
    val drift = of(WordMotion.DRIFT, WordMotion.DRIFT); val ballad = of(WordMotion.BALLAD, WordMotion.BALLAD); val cinematic = of(WordMotion.CINEMATIC, WordMotion.CINEMATIC)
    val punch = of(WordMotion.NONE, WordMotion.PUNCH)
    if (units.isEmpty()) return ballad
    if (units.first().word < 0) return if (energy > 0.55f) punch else if (energy > 0.3f) cinematic else drift
    val long = max(0.3f, (units.last().endMs - units.first().startMs) / 1000f)
    val pace = units.size / long
    val held = units.count { it.held > 0.45f } / units.size.toFloat()
    return when {
        pace > 4.2f -> if (energy > 0.55f) punch else of(WordMotion.RHYTHM, WordMotion.NONE)
        energy > 0.72f && units.size <= 4 -> of(WordMotion.IMPACT, WordMotion.NONE)
        energy > 0.55f -> if (held > 0.3f) punch else of(WordMotion.NONE, WordMotion.GROOVE)
        held > 0.28f || pace < 1.5f -> if (energy < 0.28f) drift else ballad
        else -> cinematic
    }
}

/** A few words that stand together: [from] until [to] of line [line]'s pieces. They leave from [leaveMs] on. */
internal class LyricCard(val line: Int, val from: Int, val to: Int, val startMs: Long, val leaveMs: Long)

/** Where a word ends, for a script with spaces or without: two pieces of one word are never parted. */
internal fun endsWord(units: List<LyricUnit>, i: Int): Boolean = i == units.lastIndex || units[i].spaced || (units[i].text.lastOrNull()?.let(::unspacedScript) == true && units[i + 1].text.firstOrNull()?.let(::unspacedScript) == true)

/** [units] parted into groups of at most [most] words, about equally long, and always at a breath. A line without word times stays whole. */
internal fun groupsOf(units: List<LyricUnit>, most: Int): List<IntRange> {
    if (units.isEmpty()) return emptyList()
    if (units.first().word < 0) return listOf(units.indices)
    val out = ArrayList<IntRange>()
    var from = 0
    for (i in units.indices) {
        val breath = i == units.lastIndex || (units[i + 1].startMs - units[i].endMs > BREATH_MS && endsWord(units, i))
        if (!breath) continue
        val ends = (from..i).filter { it == i || endsWord(units, it) }
        val parts = (ends.size + most - 1) / most
        var start = from
        for (part in 1..parts) { val end = ends[(ends.size * part + parts - 1) / parts - 1]; if (end >= start) { out += start..end; start = end + 1 } }
        from = i + 1
    }
    return out
}

/** The whole song in cards of at most [most] words, each gone in time for the next. */
internal fun cardsOf(lines: List<LyricLine>, units: (Int) -> List<LyricUnit>, most: Int, leaving: Float): List<LyricCard> {
    class Raw(val line: Int, val range: IntRange, val start: Long, val lastStart: Long, val end: Long)
    val raw = lines.indices.flatMap { i -> val all = units(i); groupsOf(all, most).map { Raw(i, it, all[it.first].startMs, all[it.last].startMs, all[it.last].endMs) } }
    return raw.mapIndexed { i, one -> LyricCard(one.line, one.range.first, one.range.last + 1, one.start, leavesAt(one.lastStart, one.end, raw.getOrNull(i + 1)?.start, leaving)) }
}

/** When words that end at [end] make room: for the next ones where they follow soon, after a moment where they do not. */
internal fun leavesAt(lastStart: Long, end: Long, next: Long?, leaving: Float): Long {
    val until = if (next != null && next - end < 2_200) next - (leaving * 350).toLong() else end + 1_300
    return max(until, lastStart + min(260L, max(80L, (end - lastStart) * 6 / 10)))
}

private const val BREATH_MS = 650L

/** How large each piece of a Cinematic line stands: what is held longest leads, small joining words step back. */
internal fun variedSizes(units: List<LyricUnit>): FloatArray {
    val sizes = FloatArray(units.size) { 1f }
    if (units.size < 3 || units.first().word < 0) return sizes
    val lead = units.indices.maxBy { units[it].endMs - units[it].startMs }
    for (i in units.indices) sizes[i] = when {
        i == lead && units[i].held > 0.1f -> 1.42f
        units[i].text.count { it.isLetterOrDigit() } <= 3 -> 0.74f
        else -> 1f
    }
    return sizes
}

/** The line being sung at [now]: the last one begun, -1 before the first. */
internal fun lineAt(lines: List<LyricLine>, now: Long): Int {
    var low = 0; var high = lines.size - 1; var at = -1
    while (low <= high) { val mid = (low + high) ushr 1; if (lines[mid].timeMs <= now) { at = mid; low = mid + 1 } else high = mid - 1 }
    return at
}

/** When line [index] is over: its own end where that is known, else where the next begins. */
internal fun endOf(lines: List<LyricLine>, index: Int): Long {
    val line = lines[index]
    val next = lines.getOrNull(index + 1)?.timeMs
    return if (line.words.isNotEmpty() || line.sungUntilMs != null) max(line.endMs, line.timeMs + 1) else next ?: (line.timeMs + 5_000)
}

internal enum class LyricSymbol { HEART, STAR, MOON, SUN, FIRE, RAIN, SNOW, WAVES, FLOWER, NOTE, HOME, CLOUD }

private val SYMBOLS: Map<String, LyricSymbol> = buildMap {
    fun put(symbol: LyricSymbol, vararg words: String) = words.forEach { put(it, symbol) }
    put(LyricSymbol.HEART, "love", "loved", "lover", "heart", "hearts", "amor", "mahal", "puso", "corazón")
    put(LyricSymbol.STAR, "star", "stars", "starlight", "shine", "bituin")
    put(LyricSymbol.MOON, "moon", "moonlight", "night", "nights", "midnight", "tonight", "buwan", "gabi", "luna", "noche")
    put(LyricSymbol.SUN, "sun", "sunlight", "sunshine", "sunrise", "morning", "araw", "sol")
    put(LyricSymbol.FIRE, "fire", "burn", "burning", "flame", "flames", "apoy", "fuego")
    put(LyricSymbol.RAIN, "rain", "raining", "tears", "ulan", "lluvia")
    put(LyricSymbol.SNOW, "snow", "winter", "frozen", "ice")
    put(LyricSymbol.WAVES, "ocean", "sea", "waves", "river", "dagat", "mar")
    put(LyricSymbol.FLOWER, "flower", "flowers", "rose", "roses", "bulaklak")
    put(LyricSymbol.NOTE, "music", "song", "songs", "sing", "singing", "dance", "dancing", "melody")
    put(LyricSymbol.HOME, "home", "tahanan")
    put(LyricSymbol.CLOUD, "cloud", "clouds", "sky", "langit", "heaven")
}

/** The small symbol a word brings, if any: the word exactly, never a guess at what the line means. */
internal fun symbolOf(word: String): LyricSymbol? = SYMBOLS[word.lowercase().trim { !it.isLetter() }]
