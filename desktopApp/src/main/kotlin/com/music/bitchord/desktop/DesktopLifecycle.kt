package com.music.bitchord.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry

/**
 * The window's lifecycle as the shared UI means it: on screen or not.
 *
 * Compose's own desktop lifecycle drops out of RESUMED whenever another window takes focus, and
 * the player reads that as "off screen" (see `rememberIsForeground`): the vinyl stopped and the
 * lyrics slowed whenever the listener clicked into another app, ReChord in full view beside it or
 * on a second monitor. Here only being minimized or hidden takes it off screen.
 */
@Composable
internal fun rememberDesktopLifecycle(onScreen: Boolean): LifecycleOwner {
    val owner = remember {
        object : LifecycleOwner {
            // Unsafe: Compose desktop's UI thread is not the "main thread" the checked registry insists on.
            val registry = LifecycleRegistry.createUnsafe(this)
            override val lifecycle: Lifecycle get() = registry
        }
    }
    SideEffect {
        owner.registry.currentState = if (onScreen) Lifecycle.State.RESUMED else Lifecycle.State.CREATED
    }
    return owner
}
