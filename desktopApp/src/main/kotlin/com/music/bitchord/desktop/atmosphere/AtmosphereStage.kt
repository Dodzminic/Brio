package com.music.bitchord.desktop.atmosphere

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.DesktopAppearanceSettings
import com.music.bitchord.desktop.DesktopFolderPicker
import com.music.bitchord.desktop.DesktopLook
import com.music.bitchord.desktop.DesktopPlayerHost
import com.music.bitchord.desktop.DesktopThinSlider
import com.music.bitchord.desktop.DesktopTrackLog
import com.music.bitchord.desktop.HardwarePlayerArgs
import com.music.bitchord.desktop.refined.BrioDress
import com.music.bitchord.desktop.refined.BrioIconButton
import com.music.bitchord.desktop.refined.StudioStyle
import com.music.bitchord.ui.components.LocalMotionPace
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.rememberIsForeground
import java.nio.file.Files
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/** Touched by keys as well as the pointer, so both bring the controls back. */
internal val atmosphereTouched = kotlinx.coroutines.flow.MutableStateFlow(0)

/** The whole scene: light, centerpiece, words and the few controls. The same one over Brio's window, in its own, and full screen. */
@Composable
internal fun AtmosphereStage(modifier: Modifier = Modifier) {
    val scene by Atmosphere.scene.collectAsState()
    val place by Atmosphere.place.collectAsState()
    val customizing by Atmosphere.customizing.collectAsState()
    // Read here, so this follows the player's own state wherever the scene is.
    val args = Atmosphere.feed?.invoke()
    val plain by DesktopAppearanceSettings.performanceMode.collectAsState()
    val still = LocalReduceMotion.current
    val foreground = rememberIsForeground()
    val pace = LocalMotionPace.current
    val scope = rememberCoroutineScope()
    val engine = remember { AtmosphereEngine() }
    DisposableEffect(engine) { onDispose(engine::close) }
    val playing = args != null && args.isPlaying && !args.isLoading
    val listening = playing && foreground && !still
    if (listening) DisposableEffect(Unit) {
        DesktopPlayerHost.setVisualizerActive(true)
        onDispose { DesktopPlayerHost.setVisualizerActive(false) }
    }
    val drawn = remember(scene, plain) { scene.held(plain) }
    val current by rememberUpdatedState(drawn)
    val period = drawn.period(pace.machineNanos, words = false)
    if (foreground && !still) LaunchedEffect(playing, period) { engine.run(period, playing, { current }) { true } }
    val cover by produceState<List<Int>?>(null, args?.song?.thumbnailUrl) { value = AtmosphereColors.of(args?.song?.thumbnailUrl) }
    val colors = AtmosphereColors.chosen(scene, cover)
    LaunchedEffect(colors) { engine.paint(colors, if (still || !scene.chroma) 0 else 1_800, max(pace.machineNanos, 16_666_667L)) }

    // ── Who is looking: the pointer leans the picture a little, and an idle one lets the controls go.
    var pointer by remember { mutableStateOf(Offset.Zero) }
    val leaning = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    if (!still) LaunchedEffect(Unit) { snapshotFlow { pointer }.collectLatest { leaning.animateTo(it, spring(1f, Spring.StiffnessVeryLow)) } }
    val touched by atmosphereTouched.collectAsState()
    var awake by remember { mutableStateOf(true) }
    LaunchedEffect(touched, customizing, scene.hideControls) { awake = true; if (scene.hideControls && !customizing) { delay(2_600); awake = false } }

    val pose = rememberPose(drawn, still, wide = drawn.center.device != null) { leaning.value to engine.tick }
    var capturing by remember { mutableStateOf(false) }
    val capture = rememberGraphicsLayer()

    AtmosphereDress {
        BoxWithConstraints(
            modifier.fillMaxSize().background(Color(0xFF0B0A0A))
                .pointerInput(Unit) {
                    var last = 0L
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val at = event.changes.firstOrNull()?.position ?: continue
                            pointer = if (event.type == PointerEventType.Exit) Offset.Zero else Offset((at.x / size.width * 2 - 1).coerceIn(-1f, 1f), (at.y / size.height * 2 - 1).coerceIn(-1f, 1f))
                            val now = System.nanoTime()
                            if (now - last > 200_000_000L || event.type == PointerEventType.Press) { last = now; atmosphereTouched.value++ }
                        }
                    }
                }
                .then(if (awake) Modifier else Modifier.pointerHoverIcon(NO_POINTER, overrideDescendants = true)),
        ) {
            val across = maxWidth
            val panel = if (customizing && across >= 860.dp) PANEL else 0.dp
            val beside = drawn.words == WordsPlace.BESIDE && drawn.center != Centerpiece.LYRICS && drawn.center != Centerpiece.NONE
            val room by animateFloatAsState(1f - panel / across, move(still), label = "room")
            val shift by animateFloatAsState(if (beside) 0.29f else 0.5f, move(still), label = "shift")
            val wide = drawn.center.device != null
            val span = when (drawn.center) { Centerpiece.NONE, Centerpiece.LYRICS -> 0.42f; Centerpiece.CLOCK -> 0.22f; else -> 0.18f + 0.15f * drawn.camera.size }
            Box(
                Modifier.fillMaxSize().drawWithContent {
                    if (!capturing) { drawContent(); return@drawWithContent }
                    val times = CAPTURE_TIMES
                    capture.record(size = IntSize((size.width * times).toInt(), (size.height * times).toInt())) { scale(times, Offset.Zero) { this@drawWithContent.drawContent() } }
                    drawContent()
                },
            ) {
                Spacer(Modifier.fillMaxSize().drawBehind { with(engine) { draw(drawn, shift * room, if (wide) 0.5f else 0.46f, span, plain, over = place == AtmospherePlace.HERE) } })
                AtmosphereCenter(
                    drawn.center, args, drawn, still, pose.layer, pose.tilt,
                    Modifier.align(Alignment.TopStart).fillMaxHeight()
                        .width(across * room * (if (beside) 0.56f else 1f)).padding(horizontal = 26.dp, vertical = if (wide) 40.dp else 26.dp),
                )
            }
            AnimatedVisibility(awake, Modifier.align(Alignment.BottomStart).width(across - panel), enter = fadeIn(tween(if (still) 0 else 220)), exit = fadeOut(tween(if (still) 0 else 700))) {
                Controls(args, place, customizing, capture = {
                    scope.launch {
                        capturing = true
                        delay(120)
                        val picture = runCatching { capture.toImageBitmap() }.onFailure { DesktopTrackLog.log("atmosphere: no picture was taken (${it.message})") }.getOrNull()
                        capturing = false
                        if (picture != null) save(picture.asSkiaBitmap(), args?.song?.title)
                    }
                })
            }
            AnimatedVisibility(
                customizing, Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(minOf(PANEL, across)),
                enter = if (still) fadeIn(tween(0)) else slideInHorizontally(tween(320, easing = FastOutSlowInEasing)) { it }, exit = if (still) fadeOut(tween(0)) else slideOutHorizontally(tween(240)) { it },
            ) { AtmospherePanel(scene, colors) }
        }
    }
}

private val PANEL = 392.dp
private const val CAPTURE_TIMES = 2f
private val NO_POINTER = PointerIcon(java.awt.Toolkit.getDefaultToolkit().createCustomCursor(java.awt.image.BufferedImage(16, 16, java.awt.image.BufferedImage.TYPE_INT_ARGB), java.awt.Point(0, 0), "none"))
private fun <T> move(still: Boolean) = tween<T>(if (still) 0 else 620, easing = FastOutSlowInEasing)

/** Always dark, whatever look the rest of Brio wears: the scene is. */
@Composable
private fun AtmosphereDress(content: @Composable () -> Unit) = BrioDress(DesktopLook.GRAPHITE, remember { StudioStyle.of(DesktopLook.GRAPHITE) }, solid = true, accent = null, content = content)

private class Pose(val layer: Modifier, val tilt: () -> Offset)

/** The camera: every angle glides to where it is set, and only a layer turns, so nothing under it is laid out or drawn again. */
@Composable
private fun rememberPose(scene: AtmosphereScene, still: Boolean, wide: Boolean, live: () -> Pair<Offset, Long>): Pose {
    val camera = scene.camera
    val fixed = still || camera.still
    val glide = if (still) tween<Float>(0) else spring(1f, Spring.StiffnessLow)
    val low by animateFloatAsState(camera.low, glide, label = "low")
    val turn by animateFloatAsState(camera.turn, glide, label = "turn")
    val lean by animateFloatAsState(camera.lean, glide, label = "lean")
    val depth by animateFloatAsState(camera.depth, glide, label = "depth")
    val sway by animateFloatAsState(if (fixed) 0f else camera.sway * (if (scene.calm) 0.4f else 1f), glide, label = "sway")
    val follow by animateFloatAsState(if (fixed) 0f else camera.parallax * (if (scene.calm) 0.4f else 1f), glide, label = "follow")
    val start = remember { System.nanoTime() }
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
        val near = (size.width / 2 * (if (wide) 1f else 0.5f) * sin(Math.toRadians(26.0 * abs(turn))).toFloat() + size.height / 4 * sin(Math.toRadians(13.0 * low)).toFloat()) / (cameraDistance * 72f)
        scaleX = 1f / (1f + near); scaleY = scaleX
    }
    return Pose(layer) { val at = angles(); Offset(at.y / 90f, at.x / 90f) }
}

@Composable
private fun Controls(args: HardwarePlayerArgs?, place: AtmospherePlace, customizing: Boolean, capture: () -> Unit) {
    val here = place == AtmospherePlace.HERE
    val full = place == AtmospherePlace.FULL
    Column(
        Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99080707)))).padding(start = 34.dp, end = 26.dp, top = 40.dp, bottom = 20.dp),
    ) {
        if (args != null && args.durationMs > 0) Seek(args)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (args != null) {
                BrioIconButton(Icons.Rounded.SkipPrevious, "Previous", args.onPrevious, size = 42.dp, iconSize = 24.dp)
                BrioIconButton(if (args.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (args.isPlaying) "Pause" else "Play", args.onPlayPause, active = true, size = 48.dp, iconSize = 32.dp)
                BrioIconButton(Icons.Rounded.SkipNext, "Next", args.onNext, enabled = args.hasNext, size = 42.dp, iconSize = 24.dp)
                Text("${args.song.title}  ·  ${args.song.artist}", Modifier.weight(1f).padding(horizontal = 16.dp), color = Color(0xB3F3EFE9), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            } else Text("Nothing is playing", Modifier.weight(1f), color = Color(0xB3F3EFE9), style = MaterialTheme.typography.bodyMedium)
            BrioIconButton(Icons.Rounded.PhotoCamera, "Save a picture of the scene", capture)
            BrioIconButton(Icons.Rounded.Tune, "Customize", { Atmosphere.customizing.value = !customizing }, active = customizing)
            if (here) BrioIconButton(Icons.Rounded.OpenInNew, "Open in its own window", { Atmosphere.place.value = AtmospherePlace.WINDOW })
            BrioIconButton(if (full) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, if (full) "Leave full screen" else "Full screen", { Atmosphere.place.value = if (full) AtmospherePlace.WINDOW else AtmospherePlace.FULL })
            BrioIconButton(Icons.Rounded.Close, "Close Atmosphere", { Atmosphere.place.value = AtmospherePlace.OFF })
        }
    }
}

@Composable
private fun Seek(args: HardwarePlayerArgs) {
    var scrub by remember(args.song.videoId) { mutableStateOf<Float?>(null) }
    val duration = args.durationMs
    val at = scrub ?: (args.position.positionMs.toFloat() / duration).coerceIn(0f, 1f)
    fun time(ms: Long) = "${ms / 60_000}:${"%02d".format(ms / 1000 % 60)}"
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Text(time((at * duration).toLong()), color = Color(0x99F3EFE9), style = MaterialTheme.typography.labelMedium)
        DesktopThinSlider(at, { scrub = it }, Modifier.weight(1f), { scrub?.let { args.onSeek((it * duration).toLong()) }; scrub = null }, idleHeight = 3.dp, activeHeight = 6.dp)
        Text(time(duration), color = Color(0x99F3EFE9), style = MaterialTheme.typography.labelMedium)
    }
}

private suspend fun save(picture: org.jetbrains.skia.Bitmap, title: String?) {
    val name = "Brio Atmosphere" + title?.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "")?.trim()?.take(60)?.let { " - $it" }.orEmpty()
    val to = DesktopFolderPicker.save("Save the picture", "$name.png") ?: return
    withContext(Dispatchers.IO) {
        runCatching {
            val bytes = Image.makeFromBitmap(picture).use { it.encodeToData(EncodedImageFormat.PNG)!!.bytes }
            Files.write(if (to.fileName.toString().endsWith(".png", ignoreCase = true)) to else to.resolveSibling("${to.fileName}.png"), bytes)
        }.onFailure { DesktopTrackLog.log("atmosphere: the picture could not be saved (${it.message})") }
    }
}
