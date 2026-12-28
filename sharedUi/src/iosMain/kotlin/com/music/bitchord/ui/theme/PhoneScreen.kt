package com.music.bitchord.ui.theme

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember

/** What the pages ask of the screen around them. Swift hands in [changed] and [turn], and reads the rest. */
object PhoneScreen {
    /** How the screen shall lie: "sideways", "upright", or "free" as it is held. */
    var turn: (String) -> Unit = {}
    var changed: () -> Unit = {}
    var darkIcons = false
        internal set
    val barsHidden get() = hiding.isNotEmpty()
    internal val hiding = HashSet<Any>()
}

@Composable
actual fun rememberScreenOrientation(): ScreenOrientation {
    val screen = remember { object : ScreenOrientation {
        override fun landscape() = PhoneScreen.turn("sideways")
        override fun portrait() = PhoneScreen.turn("upright")
    } }
    DisposableEffect(Unit) { onDispose { PhoneScreen.turn("free") } }
    return screen
}

@Composable
actual fun StatusBarIcons(dark: Boolean) = SideEffect { if (PhoneScreen.darkIcons != dark) { PhoneScreen.darkIcons = dark; PhoneScreen.changed() } }

@Composable
actual fun HideStatusBar(hidden: Boolean) {
    val who = remember { Any() }
    DisposableEffect(hidden) {
        if (hidden && PhoneScreen.hiding.add(who)) PhoneScreen.changed()
        onDispose { if (PhoneScreen.hiding.remove(who)) PhoneScreen.changed() }
    }
}

@Composable
actual fun HideSystemBars(hidden: Boolean) = HideStatusBar(hidden)

@Composable
actual fun stableStatusBarInsets(): WindowInsets = WindowInsets.statusBars
