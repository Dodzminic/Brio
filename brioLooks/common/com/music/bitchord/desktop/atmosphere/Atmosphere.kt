package com.music.bitchord.desktop.atmosphere

import com.music.bitchord.desktop.DesktopPersistence
import com.music.bitchord.desktop.HardwarePlayerArgs
import kotlin.concurrent.Volatile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/** Where Atmosphere shows: over Brio's own window, in a window of its own, or filling a screen. */
internal enum class AtmospherePlace { OFF, HERE, WINDOW, FULL }

/** Brio Studio > Atmosphere: which scene is on and where. It draws; the engine that plays never hears of it. */
internal object Atmosphere {
    private const val KEY = "atmosphere_scene"
    private const val KEY_SCREEN = "atmosphere_screen"
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val persistence by lazy { DesktopPersistence() }

    val place = MutableStateFlow(AtmospherePlace.OFF)
    /** The settings panel beside the scene. */
    val customizing = MutableStateFlow(false)
    /** The screen that was picked for a full one; blank is the one it was asked for on. */
    val screen by lazy { MutableStateFlow(persistence.string(KEY_SCREEN)) }
    fun pickScreen(id: String) { screen.value = id; persistence.saveString(KEY_SCREEN, id) }

    private val current by lazy {
        MutableStateFlow(read(persistence.string(KEY)) ?: AtmosphereScene()).also { flow ->
            // A slider moves many times a second; the registry hears of where it came to rest.
            @OptIn(FlowPreview::class)
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { flow.drop(1).debounce(400).collect { persistence.saveString(KEY, write(it)) } }
        }
    }
    val scene: StateFlow<AtmosphereScene> get() = current

    fun change(change: (AtmosphereScene) -> AtmosphereScene) { current.value = change(current.value).sound() }

    /** What plays and what drives it, read from Brio's one player. Set by the main window; null while nothing is chosen. */
    @Volatile var feed: (() -> HardwarePlayerArgs?)? = null

    /** Brio's own window is not needed for it. */
    val apart: Boolean get() = place.value == AtmospherePlace.WINDOW || place.value == AtmospherePlace.FULL

    internal fun write(scene: AtmosphereScene): String = json.encodeToString(AtmosphereScene.serializer(), scene)
    /** Null when it cannot be read, so whatever was there gives way to the first scene and nothing breaks. */
    internal fun read(text: String): AtmosphereScene? = if (text.isBlank()) null else runCatching { json.decodeFromString(AtmosphereScene.serializer(), text).sound() }.getOrNull()
}
