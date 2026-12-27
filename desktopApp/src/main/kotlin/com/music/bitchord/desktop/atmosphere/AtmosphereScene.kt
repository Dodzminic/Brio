package com.music.bitchord.desktop.atmosphere

import com.music.bitchord.desktop.HardwareDevice
import kotlinx.serialization.Serializable

/** The eight lights. Each is drawn its own way; see [AtmosphereLight]. */
internal enum class Light(val label: String, val about: String) {
    PRISM("Prism", "Light flowing around the edge of the screen"),
    AURA("Aura", "A soft glow behind the artwork"),
    STARDUST("Stardust", "Fine dust drifting in the light"),
    REFRACTION("Refraction", "Light bent through clear glass"),
    FREQUENCY("Frequency", "The music's own spectrum, as it plays"),
    SOLSTICE("Solstice", "A low, warm sun that moves slowly"),
    AURORA("Aurora", "Ribbons of colored light"),
    PULSE("Pulse", "Waves that open on the beat"),
}

internal enum class Centerpiece(val label: String, val device: HardwareDevice? = null) {
    ARTWORK("Album artwork"),
    LYRICS("Lyrics"),
    CASSETTE("Cassette"),
    DECK("Cassette Deck", HardwareDevice.CASSETTE),
    TURNTABLE("Turntable", HardwareDevice.TURNTABLE),
    REEL("Reel-to-Reel", HardwareDevice.REEL_TO_REEL),
    BOOMBOX("Boombox", HardwareDevice.BOOMBOX),
    CLOCK("Clock"),
    NONE("Ambient only"),
}

/** Where the words stand while something else is in the middle. */
internal enum class WordsPlace(val label: String) { OFF("Off"), BESIDE("Beside it"), LINE("One line below") }

internal enum class Coloring(val label: String) { ALBUM("From the cover"), CUSTOM("My colors"), MONO("Monochrome") }

/** How the words are set out in time and space. How they move is chosen apart from it. */
internal enum class WordsMode(val label: String, val about: String) {
    WORD("Word by Word", "Each word arrives when it is sung, stays, and leaves with its few"),
    KINETIC("Kinetic", "Words in many sizes, stacked, stepped and turned"),
    KARAOKE("Karaoke", "The line fills as it is sung, the next one waits below"),
    FLOW("Flow", "The page scrolls gently from line to line"),
    CINEMATIC("Cinematic", "One line at a time, framed like a film title"),
    GOTHIC("Gothic", "One line in blackletter, with a tall first letter"),
    MINIMAL("Minimal", "One small line and hardly any movement"),
    ADAPTIVE("Adaptive", "Follows the timing and the energy"),
}

/** One way to move. The three marks say where it can be used: arriving, being sung, leaving. */
internal enum class WordMotion(val label: String, val about: String, val enters: Boolean = true, val acts: Boolean = true, val leaves: Boolean = true) {
    NONE("Fade", "Nothing but light"),
    PUNCH("Punch", "Lands large and settles"),
    GROOVE("Groove", "A loose, springy bounce"),
    DRIFT("Drift", "Floats in from far away"),
    IMPACT("Impact", "Sharp, straight at you"),
    BALLAD("Ballad", "Slow, with weight on held words"),
    RHYTHM("Rhythm", "Step by step with the singing", leaves = false),
    EXPRESSION("Expression", "A quiet swell with small symbols", enters = false, leaves = false),
    CINEMATIC("Cinematic", "A slow push, like a film title"),
    ELASTIC("Elastic", "Springs like rubber"),
    SLAM("Slam", "Falls, lands and gives a little"),
    REVEAL("Reveal", "Letter after letter rises into light", acts = false),
    SHATTER("Shatter", "Made of splinters", acts = false),
    SMOKE("Smoke", "Made of drifting smoke", acts = false),
    ECHO("Echo", "Fading copies behind it"),
    OUTLINE("Outline", "From an outline to full letters"),
    FLY("Fly In", "Glides in from the side", acts = false),
    CHROMATIC("Chromatic", "Red and blue part and meet again"),
    FOCUS("Focus", "From blurred to sharp", acts = false),
    STRETCH("Stretch", "Pulled wide, then let go"),
    FLOAT("Float", "Slow and weightless"),
    TYPEWRITER("Typewriter", "Typed one letter at a time", acts = false),
}

/** Said again under each line, in small letters. */
internal enum class WordsUnder(val label: String) { NONE("Nothing"), TRANSLATION("Translation"), ROMANIZED("Romanized") }

internal enum class WordsAlign(val label: String) { LEFT("Left"), CENTER("Center"), RIGHT("Right") }

/** Only how it looks: the lyrics themselves stay as they are written. */
internal enum class WordsCase(val label: String) { WRITTEN("As written"), UPPER("CAPITALS"), LOWER("lowercase") }

/** Every share here is 0..1 unless its line says otherwise. */
@Serializable
internal data class WordsLook(
    /** The first builds of 1.23.0 had one style for everything. It is read, turned into the settings below, and not written again. */
    val style: String = "",
    val mode: WordsMode = WordsMode.ADAPTIVE,

    // Typography. A blank face is the presentation's own.
    val face: String = "",
    val size: Float = 0.45f,
    val weight: Float = 0.6f,
    val tracking: Float = TRACKING,
    val spacing: Float = 0.4f,
    /** Between two words. */
    val gaps: Float = GAPS,
    val align: WordsAlign = WordsAlign.CENTER,
    val outline: Float = 0f,
    val shadow: Float = 0f,
    val case: WordsCase = WordsCase.WRITTEN,

    // Motion
    val enter: WordMotion = WordMotion.NONE,
    val act: WordMotion = WordMotion.NONE,
    val leave: WordMotion = WordMotion.NONE,
    /** Words that are still to come stay unseen until they are sung. */
    val hidden: Boolean = false,
    /** At most this many words stand together in Word by Word. */
    val together: Int = 3,
    val motion: Float = 0.6f,
    val length: Float = 0.5f,
    val speed: Float = 0.5f,
    val bounce: Float = 0.5f,
    val rotation: Float = 0.4f,
    val depth: Float = 0.4f,
    val blur: Float = 0.4f,
    val beat: Float = 0f,
    /** Seen by the same camera as the centerpiece. */
    val camera: Boolean = false,
    val calm: Boolean = false,

    // Appearance
    /** ARGB; 0 takes the scene's own color. */
    val highlight: Int = 0,
    val before: Float = 0.28f,
    val after: Float = 0.42f,
    val glow: Float = 0f,
    val symbols: Boolean = false,
) {
    fun sound(): WordsLook = modern().run {
        copy(
            size = size.share(), weight = weight.share(), tracking = tracking.share(), spacing = spacing.share(), gaps = gaps.share(), outline = outline.share(), shadow = shadow.share(),
            enter = enter.takeIf { it.enters } ?: WordMotion.NONE, act = act.takeIf { it.acts } ?: WordMotion.NONE, leave = leave.takeIf { it.leaves } ?: WordMotion.NONE,
            together = together.coerceIn(1, 6), motion = motion.share(), length = length.share(), speed = speed.share(), bounce = bounce.share(), rotation = rotation.share(),
            depth = depth.share(), blur = blur.share(), beat = beat.share(), before = before.share(), after = after.share(), glow = glow.share(),
        )
    }

    private fun modern(): WordsLook {
        if (style.isEmpty()) return this
        val now = copy(style = "", mode = WordsMode.FLOW)
        fun larger(times: Float) = (times * (0.62f + 0.95f * size) - 0.62f) / 0.95f
        return when (style) {
            "PUNCH" -> now.copy(act = WordMotion.PUNCH, weight = weight + 0.4f)
            "GROOVE" -> now.copy(act = WordMotion.GROOVE, weight = weight + 0.24f)
            "DRIFT" -> now.copy(enter = WordMotion.DRIFT, act = WordMotion.DRIFT, weight = weight - 0.34f)
            "IMPACT" -> now.copy(enter = WordMotion.IMPACT, hidden = true, weight = weight + 0.66f, size = larger(1.14f))
            "BALLAD" -> now.copy(enter = WordMotion.BALLAD, act = WordMotion.BALLAD, weight = weight - 0.24f)
            "RHYTHM" -> now.copy(enter = WordMotion.RHYTHM, hidden = true, weight = weight + 0.12f)
            "EXPRESSION" -> now.copy(act = WordMotion.EXPRESSION)
            "CINEMATIC" -> now.copy(enter = WordMotion.CINEMATIC, act = WordMotion.CINEMATIC, weight = weight + 0.08f, size = larger(1.10f))
            else -> copy(style = "")
        }
    }

    /** One group of settings as [from] has them, the rest left alone. */
    fun typeOf(from: WordsLook) = copy(face = from.face, size = from.size, weight = from.weight, tracking = from.tracking, spacing = from.spacing, gaps = from.gaps, align = from.align, outline = from.outline, shadow = from.shadow, case = from.case)
    fun motionOf(from: WordsLook) = copy(
        mode = from.mode, enter = from.enter, act = from.act, leave = from.leave, hidden = from.hidden, together = from.together, motion = from.motion, length = from.length, speed = from.speed,
        bounce = from.bounce, rotation = from.rotation, depth = from.depth, blur = from.blur, beat = from.beat, camera = from.camera, calm = from.calm,
    )
    fun shineOf(from: WordsLook) = copy(highlight = from.highlight, before = from.before, after = from.after, glow = from.glow, symbols = from.symbols)

    companion object {
        /** Where the letters stand as their font has them. */
        const val TRACKING = 0.15f
        const val GAPS = 0.4f
    }
}

/** How the centerpiece is looked at. */
@Serializable
internal data class CameraLook(
    /** Looked at from below: the top leans away. */
    val low: Float = 0.25f,
    /** -1..1, the left or right side nearer. */
    val turn: Float = 0f,
    /** -1..1, leaning like a picture on a wall. */
    val lean: Float = 0f,
    val depth: Float = 0.5f,
    val shadow: Float = 0.6f,
    /** Sways on its own, a degree or two. */
    val sway: Float = 0.3f,
    val parallax: Float = 0.4f,
    /** Nothing moves the camera but these sliders. */
    val still: Boolean = false,
    val size: Float = 0.5f,
) {
    fun sound() = copy(
        low = low.share(), turn = turn.either(), lean = lean.either(), depth = depth.share(), shadow = shadow.share(), sway = sway.share(),
        parallax = parallax.share(), size = size.share(),
    )
}

/** One whole atmosphere: its lights, colors, movement, centerpiece and words. What a preset holds. */
@Serializable
internal data class AtmosphereScene(
    /** The lights that are on, each with its own strength. */
    val lights: Map<Light, Float> = mapOf(Light.AURA to 0.7f, Light.PRISM to 0.55f),
    val intensity: Float = 0.6f,
    val brightness: Float = 0.5f,
    val speed: Float = 0.4f,
    val smoothness: Float = 0.6f,
    val glow: Float = 0.55f,
    val edge: Float = 0.35f,
    val bass: Float = 0.55f,
    val beat: Float = 0.5f,
    /** 0 listens to the lows, 1 to the highs. */
    val response: Float = 0.5f,
    val coloring: Coloring = Coloring.ALBUM,
    val palette: List<Int> = DEFAULT_PALETTE,
    val grain: Float = 0.35f,
    val darkness: Float = 0.7f,
    val reversed: Boolean = false,
    val calm: Boolean = false,
    val director: Boolean = true,
    val chroma: Boolean = true,
    val midnight: Boolean = false,
    /** 30, 60, or 0 for as many as the performance profile gives. */
    val frames: Int = 0,
    val center: Centerpiece = Centerpiece.ARTWORK,
    val words: WordsPlace = WordsPlace.OFF,
    val under: WordsUnder = WordsUnder.NONE,
    val wordsLook: WordsLook = WordsLook(),
    val camera: CameraLook = CameraLook(),
    val hideControls: Boolean = true,
) {
    /** Whatever was saved, or came from a newer Brio, brought back inside what can be drawn. */
    fun sound(): AtmosphereScene = copy(
        lights = lights.mapValues { it.value.share() }.entries.take(MAX_LIGHTS).associate { it.key to it.value },
        intensity = intensity.share(), brightness = brightness.share(), speed = speed.share(), smoothness = smoothness.share(), glow = glow.share(), edge = edge.share(),
        bass = bass.share(), beat = beat.share(), response = response.share(), grain = grain.share(), darkness = darkness.share(),
        palette = (palette + DEFAULT_PALETTE.drop(palette.size)).take(PALETTE),
        frames = frames.takeIf { it == 30 || it == 60 } ?: 0,
        wordsLook = wordsLook.sound(), camera = camera.sound(),
    )

    /** [light] on or off. The oldest one makes room when there are [MAX_LIGHTS] already. */
    fun toggled(light: Light): AtmosphereScene = if (light in lights) copy(lights = lights - light)
        else copy(lights = (lights.entries.toList().takeLast(MAX_LIGHTS - 1).associate { it.key to it.value }) + (light to 0.6f))

    companion object {
        /** More than this is clutter, and each one is a full screen drawn again. */
        const val MAX_LIGHTS = 3
        const val PALETTE = 3
        val DEFAULT_PALETTE = listOf(0xFFD9A066.toInt(), 0xFF7A8FB8.toInt(), 0xFFB8697A.toInt())
    }
}

private fun Float.share() = if (isNaN()) 0.5f else coerceIn(0f, 1f)
private fun Float.either() = if (isNaN()) 0f else coerceIn(-1f, 1f)
