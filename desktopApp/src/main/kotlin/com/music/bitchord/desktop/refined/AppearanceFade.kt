package com.music.bitchord.desktop.refined

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.music.bitchord.desktop.DesktopAppearanceSettings
import com.music.bitchord.desktop.DesktopLook
import com.music.bitchord.desktop.DesktopTrackLog
import com.music.bitchord.ui.components.LocalReduceMotion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Melts one look into the next. The window is drawn once into a picture, the look changes underneath
 * in a single step, and the picture fades away: no half-changed colours, and nothing in the window
 * is rebuilt or loses its place.
 */
@Stable
internal class AppearanceFade(private val scope: CoroutineScope, private val layer: GraphicsLayer) {
    internal var still = false
    private var recording by mutableStateOf(false)
    private var ghost by mutableStateOf<ImageBitmap?>(null)
    private val alpha = Animatable(0f)
    private var running: Job? = null

    /** The look on its way in, from the moment it is chosen until it is there. */
    var pending: DesktopLook? = null
        private set

    /**
     * Changes to [look], [save] first keeping whatever goes with it. A quick second choice wins over
     * the first, whose [save] still counts.
     */
    fun change(look: DesktopLook, save: () -> Unit = {}) {
        val before = running
        pending = look
        var saved = false
        val apply = {
            saved = true
            save()
            DesktopAppearanceSettings.setLook(look)
            pending = null
        }
        running = scope.launch {
            try {
                run(before, apply)
            } finally {
                if (!saved) save()
            }
        }
    }

    private suspend fun run(before: Job?, apply: () -> Unit) {
        before?.cancel()
        before?.join()
        if (still || !StudioAppearance.transitions.value || DesktopAppearanceSettings.performanceMode.value) {
            ghost = null
            apply()
            return
        }
        try {
            val started = System.nanoTime()
            recording = true
            // One frame to record in, and the next to know that it has been.
            withFrameNanos {}
            withFrameNanos {}
            recording = false
            val picture = layer.toImageBitmap()
            // Its recording holds on to the old window and every cover in it.
            layer.record(Density(1f), LayoutDirection.Ltr, IntSize(1, 1)) {}
            alpha.snapTo(1f)
            ghost = picture
            DesktopTrackLog.log("studio: look change drawn in ${(System.nanoTime() - started) / 1_000_000} ms")
        } catch (gone: CancellationException) {
            recording = false
            throw gone
        } catch (failure: Throwable) {
            recording = false
            ghost = null
            DesktopTrackLog.log("studio: look change without a fade: ${failure.javaClass.simpleName}")
        }
        apply()
        // The new look is laid out behind the picture before the picture starts to go.
        withFrameNanos {}
        withFrameNanos {}
        alpha.animateTo(0f, BrioMotion.spec(LOOK_MS, false, arriving = false))
        ghost = null
    }

    internal val modifier: Modifier = Modifier.drawWithContent {
        val draw: androidx.compose.ui.graphics.drawscope.ContentDrawScope.() -> Unit = {
            drawContent()
            ghost?.let { drawImage(it, alpha = alpha.value) }
        }
        if (recording) {
            layer.record { this@drawWithContent.draw() }
            drawLayer(layer)
        } else draw()
    }

    private companion object {
        const val LOOK_MS = 520
    }
}

internal val LocalAppearanceFade = staticCompositionLocalOf<AppearanceFade?> { null }

/** Changes to [look], through the fade where the window has one. */
internal fun AppearanceFade?.choose(look: DesktopLook) {
    if (look == (this?.pending ?: DesktopAppearanceSettings.look.value)) return
    if (this == null) DesktopAppearanceSettings.setLook(look) else change(look)
}

@Composable
internal fun AppearanceFadeHost(content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    val fade = remember { AppearanceFade(scope, layer) }
    fade.still = LocalReduceMotion.current
    CompositionLocalProvider(LocalAppearanceFade provides fade) { Box(Modifier.fillMaxSize().then(fade.modifier)) { content() } }
}
