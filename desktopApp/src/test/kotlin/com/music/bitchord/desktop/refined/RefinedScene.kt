package com.music.bitchord.desktop.refined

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
