package com.music.bitchord.desktop.atmosphere

import com.music.bitchord.desktop.DesktopPersistence
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private fun palette(a: Long, b: Long, c: Long) = listOf(a.toInt(), b.toInt(), c.toInt())

/** Whole scenes that come with Brio. They live in the code, so nothing can change or delete them. */
internal enum class FactoryScene(val label: String, val about: String, val scene: AtmosphereScene) {
    MIDNIGHT_SESSIONS(
        "Midnight Sessions", "A turntable in a dark room, dust in the light",
        AtmosphereScene(
            lights = mapOf(Light.AURA to 0.65f, Light.STARDUST to 0.45f), midnight = true, darkness = 0.88f, speed = 0.28f, grain = 0.4f,
            center = Centerpiece.TURNTABLE, camera = CameraLook(low = 0.5f, turn = 0.36f, sway = 0.35f), wordsLook = WordsLook(style = "DRIFT").sound(),
        ),
    ),
    VINTAGE_HIFI(
        "Vintage Hi-Fi", "Warm lamplight on a reel-to-reel",
        AtmosphereScene(
            lights = mapOf(Light.SOLSTICE to 0.55f), coloring = Coloring.CUSTOM, palette = palette(0xFFE0A35C, 0xFFB5653A, 0xFF8C7B4F), speed = 0.22f, grain = 0.6f, darkness = 0.72f,
            center = Centerpiece.REEL, camera = CameraLook(low = 0.35f, turn = -0.30f, sway = 0.2f), wordsLook = WordsLook(style = "BALLAD").sound(),
        ),
    ),
    JAZZ_LOUNGE(
        "Jazz Lounge", "Brass and burgundy, words that take their time",
        AtmosphereScene(
            lights = mapOf(Light.SOLSTICE to 0.4f, Light.AURA to 0.6f), coloring = Coloring.CUSTOM, palette = palette(0xFFD79B4E, 0xFF8E3B46, 0xFF4F6B5A), speed = 0.3f, grain = 0.5f, darkness = 0.78f,
            center = Centerpiece.ARTWORK, words = WordsPlace.BESIDE, camera = CameraLook(low = 0.3f, turn = 0.42f, sway = 0.35f),
            wordsLook = WordsLook(style = "BALLAD", align = WordsAlign.LEFT, weight = 0.5f).sound(),
        ),
    ),
    OCEAN_DRIVE(
        "Ocean Drive", "Ribbons of teal and coral over a boombox",
        AtmosphereScene(
            lights = mapOf(Light.AURORA to 0.6f, Light.PRISM to 0.45f), coloring = Coloring.CUSTOM, palette = palette(0xFF3FB6B2, 0xFFF08A72, 0xFF7C6BD6), speed = 0.5f, darkness = 0.7f,
            center = Centerpiece.BOOMBOX, camera = CameraLook(low = 0.4f, turn = -0.22f, sway = 0.4f), wordsLook = WordsLook(style = "GROOVE").sound(),
        ),
    ),
    AFTER_HOURS(
        "After Hours", "Light through glass, and only the words",
        AtmosphereScene(
            lights = mapOf(Light.AURA to 0.45f, Light.REFRACTION to 0.45f), darkness = 0.85f, speed = 0.3f,
            center = Centerpiece.LYRICS, wordsLook = WordsLook(size = 0.5f),
        ),
    ),
    STUDIO_REFERENCE(
        "Studio Reference", "The real spectrum and the deck, in grey, standing still",
        AtmosphereScene(
            lights = mapOf(Light.FREQUENCY to 0.75f), coloring = Coloring.MONO, director = false, grain = 0.2f, darkness = 0.75f, smoothness = 0.4f,
            center = Centerpiece.DECK, camera = CameraLook(low = 0f, still = true, sway = 0f, parallax = 0f), wordsLook = WordsLook(style = "RHYTHM").sound(),
        ),
    ),
    GOLDEN_HOUR(
        "Golden Hour", "A low sun, the cover and its words",
        AtmosphereScene(
            lights = mapOf(Light.SOLSTICE to 0.8f, Light.STARDUST to 0.35f), coloring = Coloring.CUSTOM, palette = palette(0xFFF2B45E, 0xFFE07A5F, 0xFFC9A27E), speed = 0.3f, grain = 0.45f, darkness = 0.55f, brightness = 0.58f,
            center = Centerpiece.ARTWORK, words = WordsPlace.LINE, camera = CameraLook(low = 0.4f, turn = -0.3f), wordsLook = WordsLook(style = "EXPRESSION").sound(),
        ),
    ),
    PURE_BLACK(
        "Pure Black", "No light at all but the cover and the words",
        AtmosphereScene(
            lights = emptyMap(), darkness = 1f, grain = 0f, center = Centerpiece.ARTWORK, words = WordsPlace.BESIDE,
            camera = CameraLook(low = 0.2f, turn = 0.25f, sway = 0.2f), wordsLook = WordsLook(style = "CINEMATIC", align = WordsAlign.LEFT).sound(),
        ),
    ),
    GOTHIC_CATHEDRAL(
        "Gothic Cathedral", "Blackletter in deep crimson, shadows and slow entrances",
        AtmosphereScene(
            lights = mapOf(Light.AURA to 0.5f, Light.STARDUST to 0.35f), coloring = Coloring.CUSTOM, palette = palette(0xFFA3202F, 0xFF5E1420, 0xFFB9744A), speed = 0.2f, grain = 0.5f, darkness = 0.92f, brightness = 0.42f,
            center = Centerpiece.LYRICS, camera = CameraLook(low = 0.45f, sway = 0.25f, parallax = 0.3f),
            wordsLook = WordsLook(
                mode = WordsMode.GOTHIC, face = LyricFaces.GOTHIC, size = 0.52f, weight = 0.4f, shadow = 0.5f, enter = WordMotion.CINEMATIC, act = WordMotion.BALLAD, leave = WordMotion.SMOKE,
                hidden = true, length = 0.62f, camera = true, highlight = 0xFFF0C7A8.toInt(), glow = 0.45f, beat = 0.15f,
            ),
        ),
    ),
    BLACKENED_STEEL(
        "Blackened Steel", "Heavy cut letters that strike and splinter, in graphite",
        AtmosphereScene(
            lights = mapOf(Light.REFRACTION to 0.45f, Light.FREQUENCY to 0.35f), coloring = Coloring.CUSTOM, palette = palette(0xFF8E9AA6, 0xFF5A6672, 0xFF3E464E), speed = 0.35f, grain = 0.55f, darkness = 0.85f, bass = 0.7f, beat = 0.65f,
            center = Centerpiece.LYRICS, camera = CameraLook(low = 0.35f, turn = 0.12f, sway = 0.2f),
            wordsLook = WordsLook(
                mode = WordsMode.KINETIC, face = "grenze-gotisch", size = 0.55f, weight = 1f, outline = 0.35f, shadow = 0.6f, enter = WordMotion.IMPACT, act = WordMotion.SLAM, leave = WordMotion.SHATTER,
                motion = 0.75f, length = 0.45f, bounce = 0.35f, rotation = 0.35f, depth = 0.6f, blur = 0.6f, beat = 0.6f, highlight = 0xFFE4EAF0.toInt(), glow = 0.12f,
            ),
        ),
    ),
    INFERNO(
        "Inferno", "Embers and crimson, each word thrown down and gone in smoke",
        AtmosphereScene(
            lights = mapOf(Light.SOLSTICE to 0.55f, Light.STARDUST to 0.6f), coloring = Coloring.CUSTOM, palette = palette(0xFFE8622A, 0xFFA81E22, 0xFFF0A040), speed = 0.55f, grain = 0.45f, darkness = 0.82f, bass = 0.75f, beat = 0.6f,
            center = Centerpiece.LYRICS, camera = CameraLook(low = 0.5f, sway = 0.3f),
            wordsLook = WordsLook(
                mode = WordsMode.WORD, together = 2, face = "metal-mania", size = 0.6f, shadow = 0.5f, enter = WordMotion.SLAM, act = WordMotion.PUNCH, leave = WordMotion.SMOKE,
                motion = 0.8f, bounce = 0.45f, rotation = 0.5f, blur = 0.7f, beat = 0.7f, highlight = 0xFFFFC078.toInt(), glow = 0.6f,
            ),
        ),
    ),
    EMO_NIGHTS(
        "Emo Nights", "Midnight blue and violet, handwritten words beside the cover",
        AtmosphereScene(
            lights = mapOf(Light.AURORA to 0.5f, Light.STARDUST to 0.4f), coloring = Coloring.CUSTOM, palette = palette(0xFF5B6BD8, 0xFF8A4FC0, 0xFF2F3F86), speed = 0.28f, grain = 0.4f, darkness = 0.84f, midnight = true,
            center = Centerpiece.ARTWORK, words = WordsPlace.BESIDE, camera = CameraLook(low = 0.3f, turn = 0.4f, sway = 0.4f),
            wordsLook = WordsLook(
                mode = WordsMode.FLOW, face = "caveat", size = 0.85f, weight = 0.8f, align = WordsAlign.LEFT, enter = WordMotion.DRIFT, act = WordMotion.BALLAD, leave = WordMotion.DRIFT,
                motion = 0.6f, length = 0.6f, depth = 0.5f, highlight = 0xFFD9CCFF.toInt(), glow = 0.4f, before = 0.2f, after = 0.36f,
            ),
        ),
    ),
    ANARCHY(
        "Anarchy", "Marker pen, black and white, nothing stands straight",
        AtmosphereScene(
            lights = mapOf(Light.PULSE to 0.45f), coloring = Coloring.MONO, speed = 0.6f, grain = 1f, darkness = 0.72f, bass = 0.7f, beat = 0.7f,
            center = Centerpiece.LYRICS, camera = CameraLook(low = 0.1f, lean = 0.2f, sway = 0.2f),
            wordsLook = WordsLook(
                mode = WordsMode.KINETIC, face = "permanent-marker", size = 0.55f, case = WordsCase.UPPER, enter = WordMotion.GROOVE, act = WordMotion.IMPACT, leave = WordMotion.FLY,
                motion = 0.7f, length = 0.4f, speed = 0.65f, bounce = 0.75f, rotation = 1f, depth = 0.25f, blur = 0.5f, beat = 0.5f, highlight = 0xFFFFFFFF.toInt(),
            ),
        ),
    ),
    SYMPHONY(
        "Symphony", "Champagne light and a fine serif, like the opening titles",
        AtmosphereScene(
            lights = mapOf(Light.SOLSTICE to 0.45f, Light.AURA to 0.4f), coloring = Coloring.CUSTOM, palette = palette(0xFFE6CFA0, 0xFFB8976A, 0xFF8C7A66), speed = 0.2f, grain = 0.3f, darkness = 0.78f,
            center = Centerpiece.LYRICS, camera = CameraLook(low = 0.2f, sway = 0.2f),
            wordsLook = WordsLook(
                mode = WordsMode.CINEMATIC, face = "playfair-display", size = 0.5f, weight = 0.35f, tracking = 0.2f, enter = WordMotion.CINEMATIC, act = WordMotion.CINEMATIC, leave = WordMotion.FOCUS,
                hidden = true, motion = 0.5f, length = 0.7f, depth = 0.6f, blur = 0.6f, camera = true, highlight = 0xFFF8E6C2.toInt(), glow = 0.28f,
            ),
        ),
    ),
    NEON_GROOVE(
        "Neon Groove", "A boombox, colored tubes of light and words made of rubber",
        AtmosphereScene(
            lights = mapOf(Light.PRISM to 0.6f, Light.PULSE to 0.4f), coloring = Coloring.CUSTOM, palette = palette(0xFFE85DA8, 0xFF38BDB4, 0xFFF0B24A), speed = 0.55f, grain = 0.25f, darkness = 0.76f, beat = 0.6f,
            center = Centerpiece.BOOMBOX, words = WordsPlace.LINE, camera = CameraLook(low = 0.35f, turn = -0.18f, sway = 0.35f),
            wordsLook = WordsLook(
                mode = WordsMode.WORD, together = 3, face = "righteous", size = 0.5f, outline = 0.22f, enter = WordMotion.ELASTIC, act = WordMotion.GROOVE, leave = WordMotion.ECHO,
                motion = 0.65f, bounce = 0.7f, rotation = 0.45f, beat = 0.6f, highlight = 0xFFFFD9EC.toInt(), glow = 0.55f,
            ),
        ),
    ),
    AFTERGLOW(
        "Afterglow", "Wide, light letters that come out of the haze",
        AtmosphereScene(
            lights = mapOf(Light.AURA to 0.6f, Light.AURORA to 0.35f), speed = 0.22f, grain = 0.25f, darkness = 0.68f, smoothness = 0.85f,
            center = Centerpiece.LYRICS, camera = CameraLook(low = 0.15f, sway = 0.3f),
            wordsLook = WordsLook(
                mode = WordsMode.FLOW, face = LyricFaces.SANS, size = 0.42f, weight = 0.1f, tracking = 0.34f, spacing = 0.6f, enter = WordMotion.FOCUS, act = WordMotion.FLOAT, leave = WordMotion.DRIFT,
                motion = 0.45f, length = 0.8f, speed = 0.35f, depth = 0.5f, blur = 0.7f, glow = 0.5f, before = 0.16f, after = 0.24f,
            ),
        ),
    ),
}

@Serializable
internal data class OwnScene(val name: String, val scene: AtmosphereScene)

/** The listener's own scenes beside the ones that come with Brio. Every change is saved at once. */
internal object AtmospherePresets {
    private const val KEY = "atmosphere_presets"
    private const val KEY_CHOSEN = "atmosphere_preset"
    const val NAME_LENGTH = 40
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val persistence by lazy { DesktopPersistence() }
    private val all by lazy { MutableStateFlow(read(persistence.string(KEY))) }
    val own: StateFlow<List<OwnScene>> get() = all
    private val picked by lazy { MutableStateFlow(persistence.string(KEY_CHOSEN)) }
    /** The name of the scene last chosen, blank for none. What was changed since is not part of it. */
    val chosen: StateFlow<String> get() = picked
    /** What was on before the last choice, so a look at another costs nothing. */
    val before = MutableStateFlow<Pair<String, AtmosphereScene>?>(null)

    fun factory(name: String) = FactoryScene.entries.firstOrNull { it.label.equals(name, ignoreCase = true) }
    fun sceneOf(name: String): AtmosphereScene? = factory(name)?.scene ?: own.value.firstOrNull { it.name == name }?.scene

    fun choose(name: String) {
        val scene = sceneOf(name) ?: return
        before.value = picked.value to Atmosphere.scene.value
        Atmosphere.change { scene }
        pick(name)
    }
    fun undo() { before.value?.let { (name, scene) -> Atmosphere.change { scene }; pick(name) }; before.value = null }

    /** Keeps [scene] under [name], or under the next free one like it: a name that is taken never costs what it held. */
    fun save(name: String, scene: AtmosphereScene): String = free(name, own.value).also { new -> write(own.value + OwnScene(new, scene)); pick(new) }
    fun update(name: String, scene: AtmosphereScene) = write(own.value.map { if (it.name == name) it.copy(scene = scene) else it })
    fun duplicate(name: String): String? = sceneOf(name)?.let { scene -> free("$name copy", own.value).also { write(own.value + OwnScene(it, scene)) } }
    fun rename(from: String, to: String) {
        val kept = own.value.filter { it.name != from }
        if (kept.size == own.value.size || to.isBlank()) return
        val new = free(to, kept)
        write(own.value.map { if (it.name == from) it.copy(name = new) else it })
        if (picked.value == from) pick(new)
    }
    fun delete(name: String) { write(own.value.filter { it.name != name }); if (picked.value == name) pick("") }

    private fun pick(name: String) { picked.value = name; persistence.saveString(KEY_CHOSEN, name) }
    private fun write(list: List<OwnScene>) { all.value = list; persistence.saveString(KEY, text(list)) }

    internal fun free(wanted: String, taken: List<OwnScene>): String {
        val base = wanted.trim().take(NAME_LENGTH).ifBlank { "My scene" }
        fun used(name: String) = factory(name) != null || taken.any { it.name.equals(name, ignoreCase = true) }
        return if (!used(base)) base else generateSequence(2) { it + 1 }.map { "$base $it" }.first { !used(it) }
    }
    internal fun text(list: List<OwnScene>): String = json.encodeToString(ListSerializer(OwnScene.serializer()), list)
    /** One that cannot be read is left out, and never takes the others with it. */
    internal fun read(text: String): List<OwnScene> = if (text.isBlank()) emptyList() else runCatching {
        (json.parseToJsonElement(text) as kotlinx.serialization.json.JsonArray).mapNotNull { one -> runCatching { json.decodeFromJsonElement(OwnScene.serializer(), one).let { it.copy(scene = it.scene.sound()) } }.getOrNull() }
    }.getOrDefault(emptyList())
}
