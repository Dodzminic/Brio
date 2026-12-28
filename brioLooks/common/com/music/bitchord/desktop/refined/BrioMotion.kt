package com.music.bitchord.desktop.refined

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import com.music.bitchord.ui.components.LocalReduceMotion

/** The Refined look's durations, in milliseconds, and the two curves they run on. */
internal object BrioMotion {
    const val HOVER = 140
    const val PRESS = 100
    const val SELECTION = 220
    const val CARD = 200
    const val AMBIENT = 750
    const val AMBIENT_DWELL = 210L
    const val PAGE = 260
    const val TAB = 210
    const val MENU_IN = 180
    const val MENU_OUT = 130
    const val DIALOG = 250
    const val DRAWER = 320
    const val NOTICE = 300
    const val ART = 200
    const val WORDMARK = 200
    const val WORKSPACE = 230
    const val SWITCHER_OUT = 180
    const val SWITCHER_ROWS = 290

    /** Answers at once and settles softly: arrivals. */
    val Out = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    /** Starts and ends gently: something already on screen moving elsewhere. */
    val Move = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

    /** Comes to rest in about a quarter of a second with next to no overshoot: the workspace switcher. */
    fun <T> settle(still: Boolean): FiniteAnimationSpec<T> = if (still) snap() else spring(dampingRatio = 0.86f, stiffness = 560f)

    /** [ms] on a curve, or an instant change when [still]: reduced motion and Performance mode. */
    fun <T> spec(ms: Int, still: Boolean, arriving: Boolean = true): FiniteAnimationSpec<T> =
        if (still) snap() else tween(ms, easing = if (arriving) Out else Move)
}

@Composable
internal fun <T> brioSpec(ms: Int, arriving: Boolean = true): FiniteAnimationSpec<T> =
    BrioMotion.spec(ms, LocalReduceMotion.current, arriving)
