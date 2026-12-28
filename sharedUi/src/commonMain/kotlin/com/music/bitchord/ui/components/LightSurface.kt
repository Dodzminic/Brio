package com.music.bitchord.ui.components

import androidx.compose.runtime.staticCompositionLocalOf

/** Whether what is drawn here stands on a light surface; a desktop look may ask for one, phones never do. */
val LocalLightSurface = staticCompositionLocalOf { false }
