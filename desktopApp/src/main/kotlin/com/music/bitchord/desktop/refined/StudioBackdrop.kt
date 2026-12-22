package com.music.bitchord.desktop.refined

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.music.bitchord.desktop.DesktopAppearanceSettings
import com.music.bitchord.desktop.DesktopGrain
import com.music.bitchord.desktop.DesktopLook
import com.music.bitchord.desktop.DesktopMiniPlayer
import com.music.bitchord.ui.components.LocalReduceMotion
import java.nio.file.Files
import java.nio.file.Path as FilePath
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The covers a background may follow, each null when there is none. */
internal data class StudioArt(val hovered: String? = null, val playing: String? = null, val page: String? = null) {
    fun chosen(follow: StudioFollow): String? = when (follow) {
        StudioFollow.HYBRID -> hovered ?: page ?: playing
        StudioFollow.HOVERED -> hovered
        StudioFollow.PLAYING -> playing
        StudioFollow.PAGE -> page
        StudioFollow.FIXED -> null
    }
}

/** What [look] is to stand on right now. [wallpaper] is what Windows answered, if it was asked. */
internal fun studioInput(look: DesktopLook, style: StudioStyle, art: StudioArt, wallpaper: StudioInput?): StudioInput {
    fun cover(follow: StudioFollow) = art.chosen(follow)?.let { StudioInput.Cover(it) } ?: StudioInput.BuiltIn
    return when (style.source) {
        StudioSource.SOLID -> StudioInput.Solid(style.solid)
        StudioSource.WALLPAPER -> wallpaper ?: StudioInput.BuiltIn
        StudioSource.IMAGE -> style.image.takeIf { it.isNotBlank() }?.let { StudioInput.File(it, 0L) } ?: StudioInput.BuiltIn
        StudioSource.ARTWORK -> if (style.follow == StudioFollow.FIXED) StudioInput.Palette(style.palette) else cover(style.follow)
        // Porcelain takes a breath of the cover even as it comes; the rest have a ground of their own.
        StudioSource.DEFAULT -> if (look == DesktopLook.PORCELAIN) cover(StudioFollow.PLAYING) else StudioInput.BuiltIn
    }
}

/** The pictures the window stands on: one at rest, a few for as long as they melt into each other. */
@Stable
internal class StudioStage {
    internal class Layer(val picture: StudioPicture) { val alpha = Animatable(0f) }

    internal val layers = mutableStateListOf<Layer>()
    internal var host: LayoutCoordinates? by mutableStateOf(null)

    /** Puts [picture] over what is there. A newer one may arrive on the way; it simply goes on top. */
    fun show(picture: StudioPicture, scope: CoroutineScope, ms: Int, still: Boolean) {
        if (layers.lastOrNull()?.picture === picture) return
        val layer = Layer(picture)
        val first = layers.isEmpty()
        layers += layer
        scope.launch {
            if (first || still || ms == 0) layer.alpha.snapTo(1f) else layer.alpha.animateTo(1f, BrioMotion.spec(ms, false, arriving = false))
            // Whatever it now covers is let go.
            val at = layers.indexOf(layer)
            if (at > 0) layers.removeRange(0, at)
        }
    }
}

internal val LocalStudioStage = staticCompositionLocalOf<StudioStage?> { null }

private fun DrawScope.fill(image: ImageBitmap, area: Size, alpha: Float) {
    if (alpha <= 0f || area.width < 1f || area.height < 1f) return
    val scale = max(area.width / image.width, area.height / image.height)
    val width = (area.width / scale).roundToInt().coerceIn(1, image.width)
    val height = (area.height / scale).roundToInt().coerceIn(1, image.height)
    drawImage(
        image, IntOffset((image.width - width) / 2, (image.height - height) / 2), IntSize(width, height),
        dstSize = IntSize(kotlin.math.ceil(area.width).toInt(), kotlin.math.ceil(area.height).toInt()), alpha = alpha, filterQuality = FilterQuality.Low,
    )
}

/** Asks Windows for the wallpaper while a look wants it, and again every few seconds while it follows. */
@Composable
internal fun rememberWallpaper(style: StudioStyle): StudioInput? {
    val wanted = style.source == StudioSource.WALLPAPER
    val away by DesktopMiniPlayer.mainIconified.collectAsState()
    val found by produceState<StudioInput?>(null, wanted, style.followWallpaper, style.kept, away) {
        if (!wanted || away) return@produceState
        while (true) {
            value = withContext(Dispatchers.IO) { if (style.followWallpaper) StudioWallpaper.current() else StudioWallpaper.kept(style.kept) }
            if (!style.followWallpaper) break
            // shortcut: asked again rather than told, as Windows' message goes to the native window; one small call.
            delay(WALLPAPER_CHECK_MS)
        }
    }
    return found
}

/** Keeps [stage] on the picture [look] asks for. */
@Composable
internal fun StudioDirector(stage: StudioStage, look: DesktopLook, style: StudioStyle, art: StudioArt, ambientMs: Int = BrioMotion.AMBIENT) {
    val wallpaper = rememberWallpaper(style)
    val simple by DesktopAppearanceSettings.performanceMode.collectAsState()
    val still = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    val input = studioInput(look, style, art, wallpaper)
    val waiting = style.source == StudioSource.WALLPAPER && wallpaper == null
    var before by remember { mutableStateOf<StudioInput?>(null) }
    LaunchedEffect(look, style, input, waiting) {
        // Gives Windows a moment to answer before the built-in ground is shown instead.
        if (waiting) delay(400)
        val real = if (input is StudioInput.File && input.stamp == 0L) {
            withContext(Dispatchers.IO) { runCatching { FilePath.of(input.path).takeIf(Files::isRegularFile) }.getOrNull()?.let { input.copy(stamp = StudioWallpaper.stamp(it)) } } ?: StudioInput.BuiltIn
        } else input
        // A cover only passed over never starts a change; a slider only pauses for its next step.
        if (before != null) delay(if (before != input) BrioMotion.AMBIENT_DWELL else SLIDER_PAUSE_MS)
        val picture = StudioImages.of(look, style, real)
            ?: (if (style.source == StudioSource.WALLPAPER) withContext(Dispatchers.IO) { StudioWallpaper.plainCopy() }?.let { StudioImages.of(look, style, it) } else null)
            ?: StudioImages.of(look, style, StudioInput.BuiltIn) ?: return@LaunchedEffect
        val ms = if (before != null && before == input) SLIDER_MS else ambientMs
        before = input
        stage.show(picture, scope, ms, still || simple)
    }
}

/** The window's background: finished pictures only, so at rest it is one image and a little grain. */
@Composable
internal fun StudioScene(stage: StudioStage, style: StudioStyle, modifier: Modifier = Modifier) {
    val tokens = LocalBrioTokens.current
    val simple by DesktopAppearanceSettings.performanceMode.collectAsState()
    Box(modifier.fillMaxSize().background(tokens.ground).onGloballyPositioned { stage.host = it }) {
        Canvas(Modifier.fillMaxSize()) { stage.layers.forEach { fill(it.picture.image, size, it.alpha.value) } }
        if (style.grain > 0.01f && !simple) Box(Modifier.fillMaxSize().graphicsLayer { alpha = style.grain }) { DesktopGrain() }
    }
}

/** Follows the album's colour for a look that wants it; stays on the look's own until one is known. */
@Composable
internal fun rememberStudioAccent(look: DesktopLook, style: StudioStyle, playing: String?): StudioAccent {
    val light = look == DesktopLook.PORCELAIN
    val own = remember(look) { studioTokens(look, StudioStyle.of(look).copy(accent = StudioAccentFrom.LOOK)).ownAccent }
    val wanted = style.accent == StudioAccentFrom.ALBUM
    val accent = remember(look) {
        val first = (if (wanted && playing != null) StudioImages.accentNow(playing)?.let { accentFor(it, light) } else null) ?: own
        StudioAccent(first, inkOn(first))
    }
    val still = LocalReduceMotion.current
    LaunchedEffect(playing, wanted, look) {
        val to = (if (wanted && playing != null) StudioImages.accent(playing)?.let { accentFor(it, light) } else null) ?: own
        val from = accent.color
        if (from == to) return@LaunchedEffect
        accent.on = inkOn(to)
        if (still) accent.color = to
        else Animatable(0f).animateTo(1f, BrioMotion.spec(BrioMotion.PAGE, false, arriving = false)) { accent.color = lerp(from, to, value) }
    }
    return accent
}

/**
 * A pane standing on the background: the sidebar, a drawer. It shows the softened copy of exactly
 * what lies behind it, already made, so frosted glass costs one more picture and no blurring.
 */
internal fun Modifier.studioPane(shape: Shape): Modifier = composed {
    val tokens = LocalBrioTokens.current
    val stage = LocalStudioStage.current
    val material = tokens.material ?: return@composed background(tokens.panel, shape)
    var place by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var at by remember { mutableStateOf(Offset.Zero) }
    val path = remember { Path() }
    this
        .onPlaced { place = it; at = it.positionInRoot() }
        .drawWithContent {
            path.rewind()
            path.addOutline(shape.createOutline(size, layoutDirection, this))
            clipPath(path) {
                val host = stage?.host?.takeIf { it.isAttached }
                // Asked for here, as the host may only have been placed after this was; [at] redraws it when it moves.
                val from = at.let { place?.takeIf { it.isAttached }?.let { pane -> host?.localPositionOf(pane, Offset.Zero) } }
                if (material.pane < 1f && host != null && from != null) {
                    val area = Size(host.size.width.toFloat(), host.size.height.toFloat())
                    translate(-from.x, -from.y) { stage.layers.forEach { fill(it.picture.frosted, area, it.alpha.value) } }
                }
                drawRect(tokens.panel.copy(alpha = material.pane))
            }
            drawContent()
        }
        .studioRim(shape, material)
}

private const val WALLPAPER_CHECK_MS = 4_000L
private const val SLIDER_PAUSE_MS = 40L
private const val SLIDER_MS = 160
