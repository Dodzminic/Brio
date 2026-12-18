package com.music.bitchord.desktop

import androidx.compose.animation.core.FastOutSlowInEasing

/** All travel is relative to the cassette's fixed seated bounds. */
internal data class CassettePose(
    val x: Float = 0f,
    val y: Float = 0f,
    val tilt: Float = 0f,
    val lean: Float = 0f,
    val scale: Float = 1f,
    val opacity: Float = 1f,
) {
    fun toward(other: CassettePose, fraction: Float): CassettePose {
        fun blend(a: Float, b: Float) = a + (b - a) * fraction
        return CassettePose(
            blend(x, other.x), blend(y, other.y), blend(tilt, other.tilt),
            blend(lean, other.lean), blend(scale, other.scale), blend(opacity, other.opacity),
        )
    }
}

/** The empty receiver has its own uninterrupted interval in every full exchange. */
internal object DesktopCassetteExchange {
    const val DURATION_MS = 1500
    const val TRANSFER_END = 350f / DURATION_MS
    const val RELEASE_END = 500f / DURATION_MS
    const val EMPTY_START = 800f / DURATION_MS
    const val INSERT_START = 950f / DURATION_MS
    const val ENGAGE_START = 1250f / DURATION_MS
    const val SEATED_AT = 1f

    private val seated = CassettePose()

    fun outgoing(progress: Float, direction: Int, interrupted: CassettePose? = null): CassettePose {
        val reverse = direction < 0
        val released = CassettePose(y = if (reverse) 0.035f else -0.035f, tilt = -4f, scale = 1.015f)
        if (progress < RELEASE_END) return seated.toward(released, ease(progress, TRANSFER_END, RELEASE_END))
        val lifted = interrupted ?: released
        val removed = CassettePose(x = -direction * 0.035f, y = if (reverse) 1.7f else -1.7f, tilt = -19f,
            lean = -direction * 2f, scale = 1.025f, opacity = 0f)
        val lift = ease(progress, RELEASE_END, EMPTY_START)
        val pose = lifted.toward(removed, lift)
        // A physical object stays opaque until it is nearly out of the pocket.
        return pose.copy(opacity = lifted.opacity * (1f - ease(progress, 0.48f, EMPTY_START)))
    }

    fun incoming(progress: Float, direction: Int): CassettePose {
        if (progress < INSERT_START) return seated.copy(opacity = 0f)
        val held = CassettePose(x = direction * 0.035f, y = if (direction < 0) -1.7f else 1.7f, tilt = -19f,
            lean = direction * 2f, scale = 1.025f, opacity = 0f)
        val engaged = CassettePose(y = -0.025f, tilt = -3f, scale = 1.01f)
        if (progress < ENGAGE_START) {
            val pose = held.toward(engaged, ease(progress, INSERT_START, ENGAGE_START))
            return pose.copy(opacity = ease(progress, INSERT_START, INSERT_START + 0.07f))
        }
        return engaged.toward(seated, ease(progress, ENGAGE_START, SEATED_AT))
    }

    fun canSeek(progress: Float, reducedMotion: Boolean): Boolean =
        progress >= if (reducedMotion) 1f else SEATED_AT

    private fun reelTime(progress: Float): Float {
        if (progress <= TRANSFER_END) return progress / TRANSFER_END * DesktopReelExchange.TRANSFER_END
        val coast = ((progress - TRANSFER_END) / (RELEASE_END - TRANSFER_END)).coerceIn(0f, 1f)
        return DesktopReelExchange.TRANSFER_END + coast * (DesktopReelExchange.EMPTY_START - DesktopReelExchange.TRANSFER_END)
    }

    fun transfer(progress: Float, start: Float, direction: Int): Float =
        DesktopReelExchange.transfer(reelTime(progress), start, direction < 0)

    fun winding(progress: Float, start: Float, direction: Int, duration: Long, tape: DesktopTapeSimulation): TapeRotation =
        DesktopReelExchange.winding(reelTime(progress), start, direction < 0, duration, tape, coastDistance = 900.0)

    private fun ease(progress: Float, start: Float, end: Float): Float =
        FastOutSlowInEasing.transform(((progress - start) / (end - start)).coerceIn(0f, 1f))
}
