package com.music.bitchord.desktop.atmosphere

import com.music.bitchord.radians
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import com.music.bitchord.nanoTime
import kotlin.math.abs
import kotlin.math.sin

internal class Pose(val layer: Modifier, val tilt: () -> Offset)

/** The camera: every angle glides to where it is set, and only a layer turns, so nothing under it is laid out or drawn again. */
@Composable
internal fun rememberPose(scene: AtmosphereScene, still: Boolean, wide: Boolean, live: () -> Pair<Offset, Long>): Pose {
    val camera = scene.camera
    val fixed = still || camera.still
    val glide = if (still) tween<Float>(0) else spring(1f, Spring.StiffnessLow)
    val low by animateFloatAsState(camera.low, glide, label = "low")
    val turn by animateFloatAsState(camera.turn, glide, label = "turn")
    val lean by animateFloatAsState(camera.lean, glide, label = "lean")
    val depth by animateFloatAsState(camera.depth, glide, label = "depth")
    val sway by animateFloatAsState(if (fixed) 0f else camera.sway * (if (scene.calm) 0.4f else 1f), glide, label = "sway")
    val follow by animateFloatAsState(if (fixed) 0f else camera.parallax * (if (scene.calm) 0.4f else 1f), glide, label = "follow")
    val start = remember { nanoTime() }
    fun angles(): Offset {
        val (pointer, tick) = live()
        val t = if (tick == 0L) 0f else ((tick - start) / 1e9f)
        val x = 13f * low + sway * 1.6f * sin(t * 0.31f) - pointer.y * follow * 4.5f
        val y = 26f * turn + sway * 3.2f * sin(t * 0.23f + 1f) + pointer.x * follow * 6.5f
        return Offset(x, y)
    }
    val layer = Modifier.graphicsLayer {
        val at = angles()
        rotationX = at.x
        rotationY = at.y
        rotationZ = -7f * lean
        cameraDistance = (15f - 9.5f * depth)
        // The near side grows as it turns; the whole steps back so it stays in the picture. From the sliders alone, or it would breathe with every sway.
        val near = (size.width / 2 * (if (wide) 1f else 0.5f) * sin(radians(26.0 * abs(turn))).toFloat() + size.height / 4 * sin(radians(13.0 * low)).toFloat()) / (cameraDistance * 72f)
        scaleX = 1f / (1f + near); scaleY = scaleX
    }
    return Pose(layer) { val at = angles(); Offset(at.y / 90f, at.x / 90f) }
}
