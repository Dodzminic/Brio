package com.music.bitchord.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.music.bitchord.ui.player.PlayerArtworkFrame
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// What the borrowed desktop files ask for and the trial does not need. Nothing here draws, saves or measures anything.

internal enum class HardwareDevice { CASSETTE, REEL_TO_REEL, TURNTABLE, BOOMBOX }
internal class HardwareLook(val cassette: CassetteSkin)
internal val LocalHardwareLook = compositionLocalOf<HardwareLook?> { null }

internal class DesktopPersistence {
    fun string(key: String, default: String = ""): String = default
    fun saveString(key: String, value: String) = Unit
}

internal object DesktopAppearanceSettings { val performanceMode: StateFlow<Boolean> = MutableStateFlow(false) }

/** The rendered cassette waits for smaller pictures; saying they failed gives the drawn one. */
internal object SignatureAssets { val failed: StateFlow<Boolean> = MutableStateFlow(true) }
internal const val SIGNATURE_ASPECT = 1.5f
@Composable
internal fun SignatureCassette(frame: PlayerArtworkFrame, plain: Boolean, rotation: () -> TapeRotation, tape: () -> Float, width: Dp) = Unit

/** Needles need the real level of real sound. There is none here, so there are no meters either. */
internal class VuNeedles { val left = Unit; val right = Unit }
@Composable
internal fun rememberVuNeedles(playing: Boolean) = VuNeedles()
@Composable
internal fun VuMeterDial(needle: Unit, plain: Boolean, modifier: Modifier) = Unit

// Two lines of arithmetic from DesktopClearReelMaterials.kt, whose reels are not part of the trial.
internal fun softSteps(most: Float) = List(4) { most * it / 3 }
internal fun shorter(pattern: FloatArray, inset: Float) = FloatArray(pattern.size) { i ->
    if (i % 2 == 0) (pattern[i] - 2 * inset).coerceAtLeast(0f) else pattern[i] + pattern[i - 1] - (pattern[i - 1] - 2 * inset).coerceAtLeast(0f)
}
