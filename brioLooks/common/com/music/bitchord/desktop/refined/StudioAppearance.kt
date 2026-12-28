package com.music.bitchord.desktop.refined

import com.music.bitchord.desktop.DesktopLook
import com.music.bitchord.desktop.DesktopPersistence
import com.music.bitchord.desktop.DesktopTrackLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What a Studio look stands on. */
internal enum class StudioSource(val label: String) {
    DEFAULT("Built in"),
    ARTWORK("Album artwork"),
    WALLPAPER("Windows wallpaper"),
    IMAGE("Your picture"),
    SOLID("Solid color"),
}

/** Whose cover colours an artwork background. */
internal enum class StudioFollow(val label: String) {
    HYBRID("Hybrid"),
    HOVERED("Under the mouse"),
    PLAYING("Now playing"),
    PAGE("Open album or playlist"),
    FIXED("My own colors"),
}

/** Where the accent comes from. */
internal enum class StudioAccentFrom(val label: String, val color: Int? = null) {
    LOOK("This look's own"),
    ALBUM("Match album art"),
    SILVER("Silver", 0xFFD5DAE1.toInt()),
    SKY("Sky", 0xFF8FC2F0.toInt()),
    TEAL("Teal", 0xFF7FD0C4.toInt()),
    AMBER("Amber", 0xFFE8BE7C.toInt()),
    CORAL("Coral", 0xFFF0A08C.toInt()),
}

/** One look's own settings. Everything from 0 to 1; brightness and saturation are untouched at a half. */
@Serializable
internal data class StudioStyle(
    val source: StudioSource = StudioSource.DEFAULT,
    val solid: Int = 0xFF15181E.toInt(),
    /** The picture chosen for [StudioSource.IMAGE], as a path. */
    val image: String = "",
    /** Changes along with the Windows wallpaper; off keeps the one there was. */
    val followWallpaper: Boolean = true,
    /** The wallpaper kept when following was turned off: a copy of it as a path, or its plain colour as #AARRGGBB. */
    val kept: String = "",
    val transparency: Float = 0.5f,
    val frost: Float = 0.6f,
    val tint: Float = 0.4f,
    val highlight: Float = 0.5f,
    val grain: Float = 0f,
    val brightness: Float = 0.5f,
    val saturation: Float = 0.5f,
    /** How much of the picture shows over the look's own ground. */
    val presence: Float = 0.8f,
    val follow: StudioFollow = StudioFollow.HYBRID,
    /** The three colours of [StudioFollow.FIXED]. */
    val palette: List<Int> = DEFAULT_PALETTE,
    val accent: StudioAccentFrom = StudioAccentFrom.LOOK,
) {
    /** Within range whatever a hand-edited or newer save held. */
    fun sound(): StudioStyle {
        fun Float.unit() = if (isNaN()) 0.5f else coerceIn(0f, 1f)
        return copy(
            transparency = transparency.unit(), frost = frost.unit(), tint = tint.unit(), highlight = highlight.unit(), grain = grain.unit(),
            brightness = brightness.unit(), saturation = saturation.unit(), presence = presence.unit(),
            solid = solid or OPAQUE, palette = palette.take(3).map { it or OPAQUE }.takeIf { it.size == 3 } ?: DEFAULT_PALETTE,
        )
    }

    companion object {
        private const val OPAQUE = 0xFF shl 24
        val DEFAULT_PALETTE = listOf(0xFF8C5A3C.toInt(), 0xFF3F5D73.toInt(), 0xFF5B3A4E.toInt())

        /** How [look] comes out of the box. */
        fun of(look: DesktopLook): StudioStyle = when (look) {
            DesktopLook.LIQUID_GLASS -> StudioStyle(StudioSource.ARTWORK, transparency = 0.6f, frost = 0.7f, tint = 0.35f, highlight = 0.6f, saturation = 0.46f, presence = 0.8f, follow = StudioFollow.PLAYING, accent = StudioAccentFrom.ALBUM)
            DesktopLook.WALLPAPER -> StudioStyle(StudioSource.WALLPAPER, transparency = 0.5f, frost = 0.35f, tint = 0.4f, highlight = 0.35f, presence = 0.85f, follow = StudioFollow.PLAYING)
            DesktopLook.ATMOSPHERE -> StudioStyle(StudioSource.ARTWORK, transparency = 0.6f, frost = 0.8f, tint = 0.3f, highlight = 0.2f, grain = 0.6f, saturation = 0.46f, presence = 0.82f)
            DesktopLook.GRAPHITE -> StudioStyle(StudioSource.DEFAULT, solid = 0xFF111214.toInt(), transparency = 0f, tint = 0.5f, highlight = 0.4f, follow = StudioFollow.PLAYING)
            DesktopLook.PORCELAIN -> StudioStyle(StudioSource.DEFAULT, solid = 0xFFF5F3EF.toInt(), transparency = 0.25f, frost = 0.9f, tint = 0.5f, highlight = 0.5f, saturation = 0.42f, presence = 0.28f, follow = StudioFollow.PLAYING)
            // Refined has no background of its own to set on Windows; on a phone the album lights it from above.
            DesktopLook.REFINED -> StudioStyle(StudioSource.ARTWORK, presence = 0.5f, follow = StudioFollow.PLAYING)
            else -> StudioStyle()
        }
    }
}

/** Each Studio look's settings, kept apart, and the switch between two looks. */
internal object StudioAppearance {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }

    private val styles: Map<DesktopLook, MutableStateFlow<StudioStyle>> =
        DesktopLook.entries.associateWith { MutableStateFlow(saved(it, DesktopPersistence())) }

    fun style(look: DesktopLook): StateFlow<StudioStyle> = styles.getValue(look)

    private val _transitions = MutableStateFlow(DesktopPersistence().boolean(KEY_TRANSITIONS, true))

    /** One look melts into the next. */
    val transitions: StateFlow<Boolean> = _transitions

    fun setTransitions(value: Boolean) {
        DesktopPersistence().saveBoolean(KEY_TRANSITIONS, value)
        _transitions.value = value
    }

    fun set(look: DesktopLook, value: StudioStyle) {
        save(look, value, DesktopPersistence())
        styles.getValue(look).value = value.sound()
    }

    /** A backup was put back: what it holds is shown at once. */
    fun reload() = DesktopLook.entries.forEach { styles.getValue(it).value = saved(it, DesktopPersistence()) }

    /** The wallpaper copies the saved looks stand on. */
    fun keptWallpapers(): Set<String> = styles.values.map { it.value.kept }.filter(String::isNotBlank).toSet()

    internal fun save(look: DesktopLook, value: StudioStyle, store: DesktopPersistence) =
        store.saveString(key(look), json.encodeToString(StudioStyle.serializer(), value.sound()))

    /** What was saved for [look]; its defaults when nothing was, or when it cannot be read. */
    internal fun saved(look: DesktopLook, store: DesktopPersistence): StudioStyle {
        val text = store.string(key(look), "")
        if (text.isBlank()) return StudioStyle.of(look)
        return runCatching { json.decodeFromString(StudioStyle.serializer(), text).sound() }
            .onFailure { DesktopTrackLog.log("studio: ${look.name} settings unreadable, using the defaults") }
            .getOrDefault(StudioStyle.of(look))
    }

    internal fun key(look: DesktopLook) = "studio_style_${look.name}"
    internal const val KEY_TRANSITIONS = "studio_transitions"
}
