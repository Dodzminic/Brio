package com.music.bitchord.desktop

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** What the window wears. All run on the same playback, library and account. */
internal enum class DesktopLook(val label: String, val about: String) {
    REFINED("Refined", "Clean, dark and quiet. Brio's standard look"),
    ORIGINAL("Original", "The layout Brio had before"),
    LIQUID_GLASS("Liquid Glass", "Clear panels with lit edges over the album's colors"),
    WALLPAPER("Frosted Wallpaper", "Your Windows wallpaper behind frosted panels"),
    // Named for what it does since Brio Studio has an Atmosphere of its own; what is saved keeps the old name.
    ATMOSPHERE("Cover Color", "Deep, sandy color from the music around you"),
    GRAPHITE("Graphite", "Matte charcoal and satin silver, like fine audio gear"),
    PORCELAIN("Porcelain", "Warm ivory with dark lettering"),
    ;

    /** Refined's layout, which every look but Original stands on. */
    val refined: Boolean get() = this != ORIGINAL

    /** One of the BRIO Studio collection. */
    val studio: Boolean get() = refined && this != REFINED

    companion object {
        /** Refined unless Original was chosen; a value from another version falls back to Refined. */
        fun saved(store: DesktopPersistence): DesktopLook =
            entries.firstOrNull { it.name == store.string(DesktopAppearanceSettings.KEY_LOOK, REFINED.name) } ?: REFINED
    }
}

/**
 * The toggles read far from the Settings sheet that sets them.
 *
 * Mirrors Android's `AppSettings` for these few: a composable deep in the player or the lyrics
 * pane can collect one without it being threaded down through every caller.
 */
internal object DesktopAppearanceSettings {

    private fun flag(key: String, default: Boolean) =
        MutableStateFlow(DesktopPersistence().boolean(key, default))

    private val _look = MutableStateFlow(DesktopLook.saved(DesktopPersistence()))

    /** The look chosen; switched live. */
    val look: StateFlow<DesktopLook> = _look

    fun setLook(value: DesktopLook) {
        DesktopPersistence().saveString(KEY_LOOK, value.name)
        _look.value = value
    }

    private val _reduceAnimation = flag(KEY_REDUCE_ANIMATION, false)
    private val _reduceDynamicBlur = flag(KEY_REDUCE_DYNAMIC_BLUR, false)
    private val _hideVolumeBar = flag(KEY_HIDE_VOLUME_BAR, false)
    private val _ambientBackdrop = flag(KEY_AMBIENT_BACKDROP, false)
    private val _liquidGlass = flag(KEY_LIQUID_GLASS, true)
    private val _panels = flag(KEY_PANELS, true)
    private val _grain = flag(KEY_GRAIN, true)
    private val _hoverEffects = flag(KEY_HOVER_EFFECTS, true)
    private val _animations = flag(KEY_ANIMATIONS, true)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    /**
     * The Efficiency profile: glass, blur, grain, the cover glow, hover growth and animation all read as
     * off while it is chosen. The owner's own choices stay saved and come back with another profile.
     */
    val performanceMode: StateFlow<Boolean> = DesktopPerformance.profile.map { it == DesktopPerformanceProfile.EFFICIENCY }
        .stateIn(scope, SharingStarted.Eagerly, DesktopPerformance.profile.value == DesktopPerformanceProfile.EFFICIENCY)

    /** [saved], or [light] under the Efficiency profile. */
    private fun eased(saved: StateFlow<Boolean>, light: Boolean): StateFlow<Boolean> =
        combine(saved, performanceMode) { value, performance -> if (performance) light else value }
            .stateIn(scope, SharingStarted.Eagerly, if (performanceMode.value) light else saved.value)

    /** A fine grain drawn over the page background. */
    val grain: StateFlow<Boolean> = eased(_grain, light = false)

    fun setGrain(value: Boolean) = write(KEY_GRAIN, value, _grain)

    /** Sidebar and page as separate rounded panels on a darker ground, Spotify's way. */
    val panels: StateFlow<Boolean> = _panels

    fun setPanels(value: Boolean) = write(KEY_PANELS, value, _panels)

    /** The player bar floats over the page as frosted glass tinted by the cover, and dialogs are frosted. */
    val liquidGlass: StateFlow<Boolean> = eased(_liquidGlass, light = false)

    /** Buttons grow a little under the mouse. */
    val hoverEffects: StateFlow<Boolean> = eased(_hoverEffects, light = false)

    /** Popups, pages and buttons animate. Off acts as Windows' own "Animation effects" off. */
    val animations: StateFlow<Boolean> = eased(_animations, light = false)

    fun setLiquidGlass(value: Boolean) = write(KEY_LIQUID_GLASS, value, _liquidGlass)

    // The liquid glass's own dials, each 0..1 (corners in dp), saved when a slider is let go.
    private fun level(key: String, default: Float) = MutableStateFlow(DesktopPersistence().float(key, default))
    private val _glassBlur = level(KEY_GLASS_BLUR, 0.5f)
    private val _glassTint = level(KEY_GLASS_TINT, 0.45f)
    private val _glassShine = level(KEY_GLASS_SHINE, 0.5f)
    private val _glassCorners = level(KEY_GLASS_CORNERS, 22f)

    /** How strongly the page behind is blurred. */
    val glassBlur: StateFlow<Float> = _glassBlur

    /** How much of the cover's colour the glass takes. */
    val glassTint: StateFlow<Float> = _glassTint

    /** How bright the rim and the shine across the top are. */
    val glassShine: StateFlow<Float> = _glassShine

    /** The floating bar's corner radius, in dp. */
    val glassCorners: StateFlow<Float> = _glassCorners

    fun previewGlass(blur: Float? = null, tint: Float? = null, shine: Float? = null, corners: Float? = null) {
        blur?.let { _glassBlur.value = it }
        tint?.let { _glassTint.value = it }
        shine?.let { _glassShine.value = it }
        corners?.let { _glassCorners.value = it }
    }

    fun saveGlass() {
        val store = DesktopPersistence()
        store.saveFloat(KEY_GLASS_BLUR, _glassBlur.value)
        store.saveFloat(KEY_GLASS_TINT, _glassTint.value)
        store.saveFloat(KEY_GLASS_SHINE, _glassShine.value)
        store.saveFloat(KEY_GLASS_CORNERS, _glassCorners.value)
    }

    fun resetGlass() {
        previewGlass(0.5f, 0.45f, 0.5f, 22f)
        val store = DesktopPersistence()
        listOf(KEY_GLASS_BLUR, KEY_GLASS_TINT, KEY_GLASS_SHINE, KEY_GLASS_CORNERS).forEach(store::remove)
    }
    fun setHoverEffects(value: Boolean) = write(KEY_HOVER_EFFECTS, value, _hoverEffects)
    fun setAnimations(value: Boolean) = write(KEY_ANIMATIONS, value, _animations)

    /** Freezes the main player's gradient instead of drifting. */
    val reduceAnimation: StateFlow<Boolean> = eased(_reduceAnimation, light = true)

    /** Swaps frosted glass for solid fills across the app. */
    val reduceDynamicBlur: StateFlow<Boolean> = eased(_reduceDynamicBlur, light = true)

    /** Removes the volume slider from the main player. */
    val hideVolumeBar: StateFlow<Boolean> = _hideVolumeBar

    /** Diffuses current artwork colors under the window glass chrome like Apple Music. */
    val ambientBackdrop: StateFlow<Boolean> = eased(_ambientBackdrop, light = false)

    fun setReduceAnimation(value: Boolean) = write(KEY_REDUCE_ANIMATION, value, _reduceAnimation)

    fun setReduceDynamicBlur(value: Boolean) = write(KEY_REDUCE_DYNAMIC_BLUR, value, _reduceDynamicBlur)

    fun setHideVolumeBar(value: Boolean) = write(KEY_HIDE_VOLUME_BAR, value, _hideVolumeBar)

    fun setAmbientBackdrop(value: Boolean) = write(KEY_AMBIENT_BACKDROP, value, _ambientBackdrop)

    private fun write(key: String, value: Boolean, into: MutableStateFlow<Boolean>) {
        DesktopPersistence().saveBoolean(key, value)
        into.value = value
    }

    internal const val KEY_LOOK = "app_look"
    internal const val KEY_REDUCE_ANIMATION = "reduce_animation"
    internal const val KEY_REDUCE_DYNAMIC_BLUR = "reduce_dynamic_blur"
    internal const val KEY_HIDE_VOLUME_BAR = "hide_volume_bar"
    internal const val KEY_AMBIENT_BACKDROP = "ambient_backdrop"
    internal const val KEY_LIQUID_GLASS = "liquid_glass"
    internal const val KEY_PANELS = "panel_layout"
    internal const val KEY_GRAIN = "grain_texture"
    internal const val KEY_GLASS_BLUR = "glass_blur"
    internal const val KEY_GLASS_TINT = "glass_tint"
    internal const val KEY_GLASS_SHINE = "glass_shine"
    internal const val KEY_GLASS_CORNERS = "glass_corners"
    internal const val KEY_HOVER_EFFECTS = "hover_effects"
    internal const val KEY_ANIMATIONS = "ui_animations"
}
