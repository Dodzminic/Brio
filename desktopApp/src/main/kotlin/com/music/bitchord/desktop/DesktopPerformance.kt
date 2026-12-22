package com.music.bitchord.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import com.music.bitchord.ui.components.MotionPace
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.awt.Window

/**
 * How much Brio spends on how it looks. Nothing here touches the sound, and nothing here is a fix:
 * sized covers, shared pictures and resting animations are the same in all three.
 */
internal enum class DesktopPerformanceProfile(
    /** What reels, records and needles aim for. The screen's own rate when it is higher than any screen's. */
    private val machineFps: Int,
    /** A backdrop that only decorates comes to rest after this long; 0 never. */
    private val decorRestMs: Long,
    /** Covers are decoded this much larger than their place asks for. */
    val coverScale: Float,
    /** Decoded covers kept in memory: Brio's own, and the ones the full player loads through Coil. */
    val coverCacheMb: Int,
    val playerCacheMb: Int,
    /** Pictures kept uploaded for the graphics card. */
    val gpuCacheMb: Int,
) {
    /** For older laptops: decoration off, small caches, calmer machines. */
    EFFICIENCY(machineFps = 30, decorRestMs = 8_000, coverScale = 1f, coverCacheMb = 24, playerCacheMb = 24, gpuCacheMb = 48),

    /** Everything Refined looks like, drawn no more often than the eye needs. */
    BALANCED(machineFps = 60, decorRestMs = 8_000, coverScale = 1f, coverCacheMb = 48, playerCacheMb = 40, gpuCacheMb = 64),

    /** Finer covers and the screen's full rate. */
    MAXIMUM(machineFps = 1_000, decorRestMs = 0, coverScale = 1.5f, coverCacheMb = 96, playerCacheMb = 72, gpuCacheMb = 128),
    ;

    fun pace(refreshHz: Int): MotionPace = MotionPace.of(refreshHz, machineFps, decorRestMs)
}

/** The chosen profile. Performance mode, the switch it replaces, carries over: on was Efficiency, off Balanced. */
internal object DesktopPerformance {

    private val _profile = MutableStateFlow(saved(DesktopPersistence()))
    val profile: StateFlow<DesktopPerformanceProfile> = _profile

    fun set(value: DesktopPerformanceProfile, store: DesktopPersistence = DesktopPersistence()) {
        save(value, store)
        _profile.value = value
        DesktopArtworkCache.fit(value)
    }

    internal fun saved(store: DesktopPersistence): DesktopPerformanceProfile =
        DesktopPerformanceProfile.entries.firstOrNull { it.name == store.string(KEY_PROFILE, "") }
            ?: if (store.boolean(KEY_OLD_SWITCH, false)) DesktopPerformanceProfile.EFFICIENCY else DesktopPerformanceProfile.BALANCED

    internal fun save(value: DesktopPerformanceProfile, store: DesktopPersistence) {
        store.saveString(KEY_PROFILE, value.name)
        // An older Brio on the same settings reads only this one.
        store.saveBoolean(KEY_OLD_SWITCH, value == DesktopPerformanceProfile.EFFICIENCY)
    }

    internal const val KEY_PROFILE = "performance_profile"
    internal const val KEY_OLD_SWITCH = "performance_mode"
}

/** The profile's pace on the screen [window] is on. */
@Composable
internal fun rememberMotionPace(window: Window): MotionPace {
    val profile by DesktopPerformance.profile.collectAsState()
    // shortcut: asked every few seconds, as nothing tells when the rate or the screen changes.
    val refreshHz by produceState(0, window) {
        while (true) {
            value = window.graphicsConfiguration?.device?.displayMode?.refreshRate ?: 0
            delay(5_000)
        }
    }
    return remember(profile, refreshHz) { profile.pace(refreshHz) }
}
