package com.music.bitchord.ui.player

import com.music.bitchord.data.settings.VinylAppearance
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What the iPhone's own accessibility settings say; the app writes it. */
val deviceReducesMotion = MutableStateFlow(false)
private val off = MutableStateFlow(false)
private val vinyl = MutableStateFlow(VinylAppearance())

internal actual val drawnVinyl: StateFlow<VinylAppearance> get() = vinyl
internal actual val drawnStill: StateFlow<Boolean> get() = deviceReducesMotion
internal actual val drawnWithoutBlur: StateFlow<Boolean> get() = off
internal actual val drawnTotalTime: StateFlow<Boolean> get() = off
