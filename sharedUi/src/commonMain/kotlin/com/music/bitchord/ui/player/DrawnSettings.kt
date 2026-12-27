package com.music.bitchord.ui.player

import com.music.bitchord.data.settings.VinylAppearance
import kotlinx.coroutines.flow.StateFlow

// The few of the player's settings that the drawn machines read, on every system.

internal expect val drawnVinyl: StateFlow<VinylAppearance>
internal expect val drawnStill: StateFlow<Boolean>
internal expect val drawnWithoutBlur: StateFlow<Boolean>
internal expect val drawnTotalTime: StateFlow<Boolean>
