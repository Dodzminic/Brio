package com.music.bitchord.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.PlatformTextStyle
import com.music.bitchord.nanoTime
import com.music.bitchord.systemLanguageTag
import kotlin.math.floor
import kotlin.math.round
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Matrix33
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import platform.UIKit.UIApplication

internal actual fun uptimeMillis(): Long = nanoTime() / 1_000_000L
internal actual val renderEffectBlurSupported: Boolean = true
// On the thread that draws: Compose's text style cache for Apple devices (WeakKeysCache, 1.10.3) goes through its map at every
// measurement and has no lock, so measuring beside a page that is laid out can throw and end the app.
internal actual val posterMeasuring: kotlin.coroutines.CoroutineContext = kotlin.coroutines.EmptyCoroutineContext

internal actual fun posterPlatformTextStyle(): PlatformTextStyle? = null

private var awake = 0

@Composable
internal actual fun KeepScreenOn(enabled: Boolean) = DisposableEffect(enabled) {
    if (enabled) UIApplication.sharedApplication.idleTimerDisabled = ++awake > 0
    onDispose { if (enabled) UIApplication.sharedApplication.idleTimerDisabled = --awake > 0 }
}

@Composable
internal actual fun appLanguageTag(): String = remember { systemLanguageTag() }

@Composable
actual fun PlayerBackHandler(enabled: Boolean, onBack: () -> Unit) {
    val current = rememberUpdatedState(onBack)
    val entry = remember { PlayerBack.Entry { current.value() } }
    DisposableEffect(enabled) {
        if (enabled) PlayerBack.push(entry)
        onDispose { PlayerBack.remove(entry) }
    }
}

internal actual val drawerFollowsListScroll: Boolean get() = true

private val betweenPixels = FilterMipmap(FilterMode.LINEAR, MipmapMode.NONE)

/** As on Windows, whose Skia also puts letters on whole pixels: the part of a pixel left over goes through a layer. */
internal actual fun DrawScope.clipShiftedDown(left: Float, top: Float, right: Float, bottom: Float, dy: Float, block: DrawScope.() -> Unit) {
    val whole = floor(dy)
    val fraction = dy - whole
    if (fraction < 0.02f || fraction > 0.98f) {
        clipRect(left, top, right, bottom) { translate(top = round(dy)) { block() } }
        return
    }
    val canvas = drawContext.canvas.nativeCanvas
    val paint = Paint().apply { imageFilter = ImageFilter.makeMatrixTransform(Matrix33.makeTranslate(0f, fraction), betweenPixels, null) }
    canvas.saveLayer(Rect.makeLTRB(left, top - 1f, right, bottom + 1f), paint)
    clipRect(left, top - fraction, right, bottom - fraction) { translate(top = whole) { block() } }
    canvas.restore()
    paint.close()
}
