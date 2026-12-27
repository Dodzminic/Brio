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

internal enum class WordStyle(val label: String, val about: String) {
    PUNCH("Punch", "Words land large and settle"),
    GROOVE("Groove", "A loose, springy bounce"),
    DRIFT("Drift", "Words float in from far away"),
    IMPACT("Impact", "Sharp and dramatic"),
    BALLAD("Ballad", "Slow, with weight on held words"),
    RHYTHM("Rhythm", "Each word arrives as it is sung"),
    EXPRESSION("Expression", "Quiet, with small symbols"),
    CINEMATIC("Cinematic", "Changing scale, like film titles"),
    ADAPTIVE("Adaptive", "Follows the timing and the energy"),
}

/** Said again under each line, in small letters. */
internal enum class WordsUnder(val label: String) { NONE("Nothing"), TRANSLATION("Translation"), ROMANIZED("Romanized") }

internal enum class WordsAlign(val label: String) { LEFT("Left"), CENTER("Center"), RIGHT("Right") }

/** Every share here is 0..1 unless its line says otherwise. */
@Serializable
internal data class WordsLook(
    val style: WordStyle = WordStyle.ADAPTIVE,
    val motion: Float = 0.6f,
    val size: Float = 0.45f,
    val weight: Float = 0.6f,
    val spacing: Float = 0.4f,
    val align: WordsAlign = WordsAlign.CENTER,
    val bounce: Float = 0.5f,
    val rotation: Float = 0.4f,
    val blur: Float = 0.4f,
    val depth: Float = 0.4f,
    /** ARGB; 0 takes the scene's own color. */
    val highlight: Int = 0,
    val before: Float = 0.28f,
    val after: Float = 0.42f,
    val symbols: Boolean = false,
    val calm: Boolean = false,
) {
    fun sound() = copy(
        motion = motion.share(), size = size.share(), weight = weight.share(), spacing = spacing.share(), bounce = bounce.share(), rotation = rotation.share(),
        blur = blur.share(), depth = depth.share(), before = before.share(), after = after.share(),
    )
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
