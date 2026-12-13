package com.music.bitchord.ui.components

import androidx.compose.runtime.staticCompositionLocalOf

/** True when the listener's system asks for less motion; hover and page motion then stay still. */
val LocalReduceMotion = staticCompositionLocalOf { false }
