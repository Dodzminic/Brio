package com.music.bitchord.desktop.refined

import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.music.bitchord.desktop.DesktopLook
import com.music.bitchord.desktop.desktopColorScheme
import com.music.bitchord.desktop.desktopTypography
import java.io.File
import org.jetbrains.skia.EncodedImageFormat

/** Draws [content] in the Refined theme without a window, and leaves it in `build/refined/[name].png` to look at. */
internal fun refinedPicture(name: String, width: Int, height: Int, scale: Float = 1f, content: @Composable () -> Unit): ByteArray {
    val scene = ImageComposeScene((width * scale).toInt(), (height * scale).toInt(), Density(scale)) {
        MaterialTheme(desktopColorScheme(DesktopLook.REFINED), typography = desktopTypography()) {
            CompositionLocalProvider(LocalContentColor provides BrioTokens().text) { content() }
        }
    }
    try {
        // Pictures and fonts load on other threads; give them real time as well as frames.
        repeat(25) { scene.render(it * 50_000_000L); Thread.sleep(20) }
        val png = scene.render(2_000_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
        File("build/refined").mkdirs()
        File("build/refined/$name.png").writeBytes(png)
        return png
    } finally {
        scene.close()
    }
}

/** Turns the wheel over [content] for [frames] frames and gives back how long each took to draw, in milliseconds, sorted. */
@OptIn(ExperimentalComposeUiApi::class)
internal fun refinedScroll(width: Int, height: Int, frames: Int = 240, content: @Composable () -> Unit): List<Double> {
    val scene = ImageComposeScene(width, height, Density(1f)) {
        MaterialTheme(desktopColorScheme(DesktopLook.REFINED), typography = desktopTypography()) {
            CompositionLocalProvider(LocalContentColor provides BrioTokens().text) { content() }
        }
    }
    try {
        val at = Offset(width / 2f, height * 0.7f)
        fun frame(index: Int): Double {
            val started = System.nanoTime()
            scene.sendPointerEvent(PointerEventType.Scroll, at, Offset(0f, 3f))
            scene.render(index * 16_666_667L)
            return (System.nanoTime() - started) / 1e6
        }
        // The first stretch only warms the compiler up, as the first seconds of use do.
        repeat(frames / 2) { frame(it) }
        return List(frames) { frame(frames / 2 + it) }.sorted()
    } finally {
        scene.close()
    }
}
