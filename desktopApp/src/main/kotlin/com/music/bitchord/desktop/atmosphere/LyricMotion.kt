package com.music.bitchord.desktop.atmosphere

import com.music.bitchord.data.lyrics.LyricLine
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** A piece of a line that moves on its own: a word where its time is known, or the whole line where only the line's is. */
internal class LyricUnit(val text: String, val spaced: Boolean, val startMs: Long, val endMs: Long, /** Index into the line's own words, -1 without word times. */ val word: Int) {
    /** 0..1, how much longer than spoken this is held. */
    val held: Float = if (word < 0) 0f else (((endMs - startMs) / 1000f - 0.38f) / 1.1f).coerceIn(0f, 1f)
}

/**
 * [line] cut at its own word times and nowhere else. Every character of the text is in exactly one piece, whatever
 * the provider left out of its words. A line without word times keeps one time for all of it: none is made up.
 */
internal fun unitsOf(line: LyricLine, untilMs: Long): List<LyricUnit> {
    if (line.text.isBlank()) return emptyList()
    val spans = line.wordSpans
    val usable = line.words.isNotEmpty() && spans.zipWithNext().all { (a, b) -> a.first < b.first } && spans.last().first < line.text.length
    if (!usable) return line.text.trim().split(Regex("\\s+")).map { LyricUnit(it, true, line.timeMs, max(untilMs, line.timeMs + 1), -1) }
    return line.words.mapIndexed { index, word ->
        val from = if (index == 0) 0 else spans[index].first
        val to = spans.getOrNull(index + 1)?.first ?: line.text.length
        val piece = line.text.substring(from, to)
        LyricUnit(piece.trim(), piece.lastOrNull()?.isWhitespace() == true, word.startMs, max(word.endMs, word.startMs + 1), index)
    }
}

/** How one piece stands at one moment. Written over for each, so a frame makes no garbage. Lengths are in shares of the letter height. */
internal class WordPose {
    var scale = 1f
    var x = 0f
    var y = 0f
    var turn = 0f
    /** How much of it shows, and how far it is lit: 0 in the color of what is still to come, 1 in the highlight. */
    var alpha = 1f
    /** How much of it shows while it still waits. */
    var waiting = 1f
    var lit = 0f
    /** Soft edges, and the length of the trail behind a quick move. */
    var soft = 0f
    var trail = 0f
}

/** What a style does to the page as a whole, apart from its words. */
internal class StyleTraits(
    /** Added to the chosen weight. */
    val weight: Int = 0,
    val scale: Float = 1f,
    /** Seconds the page takes to come to the next line. */
    val glide: Float = 0.5f,
    /** The light crosses a word with the singing, not all at once. */
    val sweeps: Boolean = false,
    /** Words that are still to come stay unseen until they are sung. */
    val hides: Boolean = false,
    /** Words of different sizes in one line. */
    val varied: Boolean = false,
    /** Room between words, in shares of the letter height: more where they grow. */
    val space: Float = 0.27f,
)

internal fun traitsOf(style: WordStyle): StyleTraits = when (style) {
    WordStyle.PUNCH -> StyleTraits(weight = 200, glide = 0.26f, space = 0.33f)
    WordStyle.GROOVE -> StyleTraits(weight = 120, glide = 0.40f, space = 0.31f)
    WordStyle.DRIFT -> StyleTraits(weight = -170, glide = 1.00f)
    WordStyle.IMPACT -> StyleTraits(weight = 330, scale = 1.14f, glide = 0.14f, hides = true)
    WordStyle.BALLAD -> StyleTraits(weight = -120, glide = 0.85f, sweeps = true)
    WordStyle.RHYTHM -> StyleTraits(weight = 60, glide = 0.32f, hides = true)
    WordStyle.EXPRESSION -> StyleTraits(glide = 0.60f, sweeps = true)
    WordStyle.CINEMATIC -> StyleTraits(weight = 40, scale = 1.10f, glide = 0.75f, sweeps = true, varied = true)
    WordStyle.ADAPTIVE -> StyleTraits()
}

private fun rise(from: Float, to: Float, x: Float) = smooth(((x - from) / (to - from)).coerceIn(0f, 1f))

/**
 * One piece at [now], in milliseconds of the song: a pure answer, so a seek, a pause or a dropped frame can never leave
 * it somewhere it should not be. [seed] gives neighbours a different hand; it never changes for one word.
 */
internal fun poseOf(style: WordStyle, look: WordsLook, unit: LyricUnit, now: Long, seed: Int, calm: Boolean, into: WordPose): WordPose = into.apply {
    val t = (now - unit.startMs) / 1000f
    val long = (unit.endMs - unit.startMs) / 1000f
    val since = t - long
    scale = 1f; x = 0f; y = 0f; turn = 0f; soft = 0f; trail = 0f
    lit = if (t >= 0) 1f else 0f
    // Adaptive shows the whole line whatever it settles on: words that were there must not go again.
    waiting = if (traitsOf(look.style).hides && !calm) 0f else (0.30f + 0.30f * look.after) * (if (calm) 1f else if (style == WordStyle.DRIFT) 0.6f else if (style == WordStyle.CINEMATIC) 0.5f else 1f)
    alpha = if (t >= 0) 1f else waiting
    if (calm) { val on = rise(-0.06f, 0.16f, t); lit = on; alpha = waiting + (1 - waiting) * on; return@apply }
    // A whole line carries far more ink than a word, so it moves far less.
    val amp = (0.25f + 1.5f * look.motion) * if (unit.word < 0) 0.34f else 1f
    val side = if (seed % 2 == 0) 1f else -1f
    val spring = 0.3f + 1.4f * look.bounce
    val twist = look.rotation * 2f
    when (style) {
        WordStyle.PUNCH -> {
            val hit = if (t < 0) 0f else min(t / 0.055f, 1f) * exp(-max(0f, t - 0.055f) * 7.5f)
            val hold = unit.held * rise(0.05f, 0.4f, t) * (1 - rise(0f, 0.35f, since))
            scale = 1f + amp * (0.19f * hit * spring + 0.07f * hold)
            y = -0.07f * amp * hit * spring
            trail = if (t in 0f..0.09f) look.blur * 0.10f * amp * (1 - t / 0.09f) else 0f
            alpha = max(alpha, waiting + (1 - waiting) * rise(-0.03f, 0.03f, t))
        }
        WordStyle.GROOVE -> if (t > -0.05f) {
            val at = max(0f, t)
            val swing = exp(-4.6f * at)
            y = -0.24f * amp * spring * swing * sin(2 * PI.toFloat() * 2.3f * at)
            turn = side * 3.4f * amp * twist * swing * sin(2 * PI.toFloat() * 1.7f * at + 0.5f) * rise(0f, 0.06f, at)
            scale = 1f + 0.10f * amp * swing * cos(2 * PI.toFloat() * 2.3f * at) * rise(0f, 0.05f, at)
        }
        WordStyle.DRIFT -> {
            val near = rise(-0.85f, 0.30f, t)
            val gone = rise(0.2f, 3.2f, since)
            alpha = waiting + (1 - waiting) * near - 0.22f * gone
            lit = rise(-0.25f, 0.45f, t)
            scale = 1f - 0.12f * amp * (1 - near) * (0.5f + look.depth)
            y = 0.30f * amp * (1 - near) - 0.10f * amp * gone
            x = side * 0.10f * amp * (1 - near)
            soft = look.blur * (1 - near) * 0.09f
        }
        WordStyle.IMPACT -> {
            val hit = if (t < 0) 0f else exp(-t * 17f)
            alpha = if (t < 0) waiting else 1f
            scale = 1f + 0.44f * amp * hit
            trail = look.blur * 0.16f * amp * hit
        }
        WordStyle.BALLAD -> {
            val near = rise(-0.20f, max(0.42f, long * 0.7f), t)
            val swell = if (t <= 0) 0f else sin(PI.toFloat() * (t / (long + 0.9f)).coerceIn(0f, 1f))
            alpha = waiting + (1 - waiting) * near
            scale = 1f + amp * swell * (0.020f + 0.075f * unit.held)
            y = -0.045f * amp * swell * (0.5f + unit.held)
        }
        WordStyle.RHYTHM -> {
            val near = 1 - (1 - (t / 0.17f).coerceIn(0f, 1f)).let { it * it * it }
            alpha = waiting + (1 - waiting) * near
            y = (if (waiting > 0f) 0.10f else 0.42f) * amp * (1 - near)
            scale = 1f - 0.10f * amp * (1 - near)
            trail = look.blur * 0.10f * (1 - near)
        }
        WordStyle.EXPRESSION -> {
            val near = rise(-0.12f, 0.26f, t)
            val swell = if (t <= 0) 0f else exp(-2.6f * t) * rise(0f, 0.12f, t)
            alpha = waiting + (1 - waiting) * near
            scale = 1f + 0.085f * amp * swell * spring
            turn = side * 1.5f * amp * twist * swell
        }
        WordStyle.CINEMATIC -> {
            val near = rise(-0.30f, 0.40f, t)
            alpha = waiting + (1 - waiting) * near
            scale = 0.965f + 0.035f * near + 0.03f * amp * unit.held * rise(0f, long + 0.2f, t)
            soft = look.blur * (1 - near) * 0.05f
        }
        WordStyle.ADAPTIVE -> Unit
    }
    alpha = alpha.coerceIn(0f, 1f)
}

/**
 * The style that suits one line: how fast it is sung, how long its words are held, and how lively the music measures.
 * It never looks at what the words mean, and says nothing about verses or choruses.
 */
internal fun adaptedStyle(units: List<LyricUnit>, energy: Float): WordStyle {
    if (units.isEmpty()) return WordStyle.BALLAD
    if (units.first().word < 0) return if (energy > 0.55f) WordStyle.PUNCH else if (energy > 0.3f) WordStyle.CINEMATIC else WordStyle.DRIFT
    val long = max(0.3f, (units.last().endMs - units.first().startMs) / 1000f)
    val pace = units.size / long
    val held = units.count { it.held > 0.45f } / units.size.toFloat()
    return when {
        pace > 4.2f -> if (energy > 0.55f) WordStyle.PUNCH else WordStyle.RHYTHM
        energy > 0.72f && units.size <= 4 -> WordStyle.IMPACT
        energy > 0.55f -> if (held > 0.3f) WordStyle.PUNCH else WordStyle.GROOVE
        held > 0.28f || pace < 1.5f -> if (energy < 0.28f) WordStyle.DRIFT else WordStyle.BALLAD
        else -> WordStyle.CINEMATIC
    }
}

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
internal fun symbolOf(word: String): LyricSymbol? = SYMBOLS[word.lowercase(Locale.ROOT).trim { !it.isLetter() }]
