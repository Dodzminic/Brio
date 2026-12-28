package com.music.bitchord.ui.player


// The few of the player's settings that the drawn machines read, on every system.

internal val drawnVinyl get() = PlayerSettings.vinylAppearance
internal val drawnStill get() = PlayerSettings.reduceAnimation
internal val drawnWithoutBlur get() = PlayerSettings.reduceDynamicBlur
internal val drawnTotalTime get() = PlayerSettings.showTotalDuration
