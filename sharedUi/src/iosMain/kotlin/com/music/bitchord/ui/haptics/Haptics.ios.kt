package com.music.bitchord.ui.haptics

import androidx.compose.runtime.Composable
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import platform.UIKit.UISelectionFeedbackGenerator

/** The iPhone's own taps; an iPad has no motor and stays still by itself. */
actual class Haptics {
    private val light = UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleLight)
    private val firm = UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleMedium)
    private val heavy = UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleHeavy)
    private val choice = UISelectionFeedbackGenerator()

    actual fun play(haptic: Haptic) = when (haptic) {
        Haptic.Tick, Haptic.Select -> choice.selectionChanged()
        Haptic.Tap, Haptic.ToggleOff, Haptic.Pause, Haptic.Expand -> light.impactOccurred()
        Haptic.ToggleOn, Haptic.SkipNext, Haptic.SkipPrevious, Haptic.Resume -> firm.impactOccurred()
        Haptic.Slam -> heavy.impactOccurred()
    }
}

private val one by lazy { Haptics() }

@Composable
actual fun rememberHaptics(): Haptics = one
