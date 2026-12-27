package com.music.bitchord.looks

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.Window
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.draw.clipToBounds
import com.music.bitchord.desktop.atmosphere.AtmospherePanel
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopAppearanceSettings
import com.music.bitchord.desktop.DesktopArtwork
import com.music.bitchord.desktop.DesktopHardwarePlayer
import com.music.bitchord.desktop.DesktopRepeatMode
import com.music.bitchord.desktop.DesktopSidePanel
import com.music.bitchord.desktop.HardwarePlayerArgs
import com.music.bitchord.desktop.PlayerByline
import com.music.bitchord.desktop.panelOpen
import com.music.bitchord.desktop.atmosphere.Atmosphere
import com.music.bitchord.desktop.atmosphere.AtmosphereCenter
import com.music.bitchord.desktop.atmosphere.AtmosphereColors
import com.music.bitchord.desktop.atmosphere.AtmosphereEngine
import com.music.bitchord.desktop.atmosphere.AtmosphereScene
import com.music.bitchord.desktop.atmosphere.Centerpiece
import com.music.bitchord.desktop.atmosphere.SceneWords
import com.music.bitchord.desktop.atmosphere.SongWords
import com.music.bitchord.desktop.atmosphere.WordsPlace
import com.music.bitchord.desktop.atmosphere.held
import com.music.bitchord.desktop.atmosphere.period
import com.music.bitchord.desktop.atmosphere.rememberPose
import com.music.bitchord.desktop.atmosphere.singingAt
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.pause
import com.music.bitchord.sharedui.resources.play
import com.music.bitchord.ui.components.LocalMotionPace
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.player.PlayerPlatform
import com.music.bitchord.ui.rememberIsForeground
import dev.chrisbanes.haze.HazeState
import kotlin.math.max
import kotlinx.coroutines.delay


@Composable
internal fun BrioStage(playback: BrioPlayback, stage: Stage, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    WholeScreen()
    var output by remember { mutableStateOf(false) }
    val args = playback.args(onClose) { output = true }
    Box(Modifier.fillMaxSize().background(Color(0xFF0B0A0A))) {
        if (stage == Stage.MACHINE) MachineStage(args, onClose) else AtmosphereStage(args, onClose)
        // The app's own, honest report of the way the sound takes.
        if (output) PlayerPlatform.host.AudioPipelineDialog(remember { HazeState() }, playback.isPlaying) { output = false }
    }
}

private fun BrioPlayback.args(onStandard: () -> Unit, onOutput: () -> Unit) = HardwarePlayerArgs(
    song, queue, queueIndex, isPlaying, isLoading, position, durationMs, liked, shuffle,
    when (repeatMode) { 1 -> DesktopRepeatMode.ONE; 2 -> DesktopRepeatMode.ALL; else -> DesktopRepeatMode.OFF },
    hasPrevious, hasNext, onPlayPause, onPrevious, onNext, onSeek, onToggleLike, onToggleShuffle,
    onSetRepeat = { onSetRepeat(when (it) { DesktopRepeatMode.ONE -> 1; DesktopRepeatMode.ALL -> 2; DesktopRepeatMode.OFF -> 0 }) },
    onOpenOutput = onOutput, onOpenMenu = { onOpenMenu() }, lyrics = lyrics, lyricsUnavailable = lyricsUnavailable,
    sidePanel = { panel, song -> if (panel == DesktopSidePanel.QUEUE) QueueList(queue, queueIndex, onJumpTo) else WordsList(lyrics, lyricsUnavailable, position::positionMs, onSeek, song) },
    onStandard = onStandard,
)

// ── The machine

@Composable
private fun MachineStage(args: HardwarePlayerArgs, onClose: () -> Unit) {
    val narrow = LocalContext.current.resources.configuration.smallestScreenWidthDp < 600
    // A machine is two and a half times as wide as it is tall: on a phone it lies down.
    if (narrow) Lying()
    Box(Modifier.fillMaxSize()) {
        DesktopHardwarePlayer(args, machineOnStage())
        // An open panel stands in this corner, with a cross of its own.
        if (!panelOpen) Row(Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.displayCutout).padding(4.dp)) {
            QuickMark()
            Glyph(Icons.Rounded.Close, stringResource(R.string.brio_close), onClick = onClose)
        }
    }
}

@Composable
private fun WordsList(lines: List<LyricLine>?, none: Boolean, now: () -> Long, onSeek: (Long) -> Unit, song: Song) {
    if (lines.isNullOrEmpty()) return Nothing(looking = !none)
    val timed = lines.any { it.timeMs > 0 }
    val sung by produceState(0, lines) { while (timed) { value = lines.indexOfLast { it.timeMs <= now() }.coerceAtLeast(0); delay(200) } }
    val list = rememberLazyListState()
    LaunchedEffect(sung, song.videoId) { list.animateScrollToItem(max(0, sung - 2)) }
    LazyColumn(Modifier.fillMaxSize(), list) {
        itemsIndexed(lines) { i, line ->
            Text(
                line.text, Modifier.fillMaxWidth().clickable(enabled = timed) { onSeek(line.timeMs) }.padding(horizontal = 18.dp, vertical = 8.dp),
                color = if (!timed || i == sung) INK else INK_DIM, style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
private fun Nothing(looking: Boolean) = Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) {
    Text(stringResource(if (looking) R.string.brio_words_looking else R.string.brio_words_none), color = INK_DIM, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
}

// ── Atmosphere

/** The scene, and what a tap brings over it. The settings stand under it on an upright screen and beside it on a wide one, so it is always in sight. */
@Composable
private fun AtmosphereStage(args: HardwarePlayerArgs, onClose: () -> Unit) {
    val scene by Atmosphere.scene.collectAsState()
    val still = LocalReduceMotion.current
    var touched by remember { mutableStateOf(0) }
    var awake by remember { mutableStateOf(true) }
    val choosing by Atmosphere.customizing.collectAsState()
    DisposableEffect(Unit) { onDispose { Atmosphere.customizing.value = false } }
    BackHandler(choosing) { Atmosphere.customizing.value = false }
    LaunchedEffect(touched, choosing) { if (awake && !choosing) { delay(4_000); awake = false } }
    val cover by produceState<List<Int>?>(null, args.song.thumbnailUrl) { value = AtmosphereColors.of(args.song.thumbnailUrl) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val upright = maxHeight > maxWidth
        val panel = if (upright) maxHeight * 0.56f else minOf(420.dp, maxWidth * 0.48f)
        val open by animateDpAsState(if (choosing) panel else 0.dp, tween(if (still) 0 else 320, easing = FastOutSlowInEasing), label = "settings")
        Box(Modifier.fillMaxSize().padding(end = if (upright) 0.dp else open, bottom = if (upright) open else 0.dp).pointerInput(Unit) { detectTapGestures { awake = !awake; touched++ } }) {
            AtmosphereView(args, scene, Modifier.fillMaxSize())
            AnimatedVisibility(awake && !choosing, Modifier.align(Alignment.BottomCenter), enter = fadeIn(tween(if (still) 0 else 220)), exit = fadeOut(tween(if (still) 0 else 700))) {
                Controls(args, titled = scene.words == WordsPlace.LINE || scene.center == Centerpiece.LYRICS || scene.center == Centerpiece.NONE, { Atmosphere.customizing.value = true }, { touched++ }, onClose)
            }
        }
        if (open > 0.dp) Box(Modifier.align(Alignment.BottomEnd).then(if (upright) Modifier.fillMaxWidth().height(open) else Modifier.fillMaxHeight().width(open)).clipToBounds()) {
            Box(Modifier.align(Alignment.TopStart).then(if (upright) Modifier.fillMaxWidth().requiredHeight(panel) else Modifier.fillMaxHeight().requiredWidth(panel)).windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))) {
                BrioDress(light = false) { AtmospherePanel(scene, AtmosphereColors.chosen(scene, cover)) }
            }
        }
    }
}

/** The same light, centerpieces and words as on the PC. What differs is the room: words stand under the picture on an upright screen. */
@Composable
internal fun AtmosphereView(args: HardwarePlayerArgs, scene: AtmosphereScene, modifier: Modifier) {
    val plain by DesktopAppearanceSettings.performanceMode.collectAsState()
    val still = LocalReduceMotion.current
    val foreground = rememberIsForeground()
    val pace = LocalMotionPace.current
    val engine = remember { AtmosphereEngine() }
    DisposableEffect(engine) { onDispose(engine::close) }
    val playing = args.isPlaying && !args.isLoading
    if (playing && foreground && !still) DisposableEffect(Unit) {
        PlayerPlatform.host.setVisualizerActive(true)
        onDispose { PlayerPlatform.host.setVisualizerActive(false) }
    }
    val drawn = remember(scene, plain) { scene.held(plain) }
    val current by rememberUpdatedState(drawn)
    val immersed = drawn.center == Centerpiece.LYRICS
    val words = remember(args.lyrics, args.lyricsUnavailable) {
        SongWords(args.lyrics?.let { all -> if (all.any { it.timeMs > 0 }) all.sortedBy { it.timeMs } else emptyList() } ?: if (args.lyricsUnavailable) emptyList() else null, null)
    }
    val sung by rememberUpdatedState(words.lines)
    val heard by rememberUpdatedState(args)
    val period = drawn.period(pace.machineNanos, words = !words.lines.isNullOrEmpty())
    if (foreground && !still) LaunchedEffect(playing, period) { engine.run(period, playing, { current }) { singingAt(sung, heard.position.positionMs) } }
    val cover by produceState<List<Int>?>(null, args.song.thumbnailUrl) { value = AtmosphereColors.of(args.song.thumbnailUrl) }
    val colors = AtmosphereColors.chosen(scene, cover)
    LaunchedEffect(colors) { engine.paint(colors, if (still || !scene.chroma) 0 else 1_800, max(pace.machineNanos, 16_666_667L)) }

    val pose = rememberPose(drawn, still, wide = drawn.center.device != null) { Offset.Zero to engine.tick }

    BoxWithConstraints(modifier) {
        val across = maxWidth; val tall = maxHeight
        val upright = tall > across
        val worded = !words.lines.isNullOrEmpty() && !immersed
        val beside = worded && drawn.words == WordsPlace.BESIDE && drawn.center != Centerpiece.NONE
        val line = worded && drawn.words == WordsPlace.LINE
        val move = tween<Float>(if (still) 0 else 620, easing = FastOutSlowInEasing)
        val lift by animateFloatAsState(if (line) 0.16f else if (beside && upright) 0.44f else 0f, move, label = "lift")
        val share by animateFloatAsState(if (beside && !upright) 0.54f else 1f, move, label = "share")
        val wide = drawn.center.device != null
        val span = when (drawn.center) { Centerpiece.NONE, Centerpiece.LYRICS -> 0.42f; Centerpiece.CLOCK -> 0.22f; else -> (0.18f + 0.15f * drawn.camera.size) * (if (upright) across / tall else 1f) }
        Spacer(Modifier.fillMaxSize().drawBehind { with(engine) { draw(drawn, share / 2, (if (wide) 0.5f else 0.46f) * (1 - lift), span, plain) } })
        AtmosphereCenter(
            drawn.center, args, drawn, still, pose.layer, pose.tilt,
            Modifier.align(Alignment.TopStart).windowInsetsPadding(WindowInsets.displayCutout).fillMaxHeight(1f - lift).width(across * share).padding(horizontal = 14.dp, vertical = if (upright) 14.dp else 10.dp),
            named = !line,
        )
        val calm = still || drawn.calm
        val mood = remember { { engine.sound.mood } }
        val ring = remember { { engine.sound.ring } }
        val seen = if (drawn.wordsLook.camera && !still) pose.layer else Modifier
        // An upright screen is narrow: the same share of its height would be letters too wide for it.
        val fit = if (upright) (across / tall).coerceAtLeast(0.45f) else 1f
        when {
            immersed -> if (words.lines.isNullOrEmpty()) Nothing(looking = words.lines == null) else
                SceneWords(args, words, drawn.wordsLook, colors, calm, Modifier.width(across).then(seen).padding(horizontal = across * 0.07f), 0.092f * fit, alone = false, scene.chroma, mood, ring)
            line -> SceneWords(
                args, words, drawn.wordsLook, colors, calm,
                Modifier.align(Alignment.BottomStart).width(across).fillMaxHeight(0.24f).padding(horizontal = across * 0.07f).padding(bottom = tall * 0.08f), 0.28f * fit, alone = true, scene.chroma, mood, ring,
            )
            beside && upright -> SceneWords(args, words, drawn.wordsLook, colors, calm, Modifier.align(Alignment.BottomStart).width(across).fillMaxHeight(0.5f).then(seen).padding(horizontal = across * 0.07f).padding(bottom = 64.dp), 0.105f, alone = false, scene.chroma, mood, ring)
            worded && drawn.words != WordsPlace.OFF || worded && drawn.center == Centerpiece.NONE -> SceneWords(
                args, words, drawn.wordsLook, colors, calm,
                Modifier.width(across).then(seen).padding(start = if (beside) across * 0.55f else across * 0.09f, end = across * (if (beside) 0.05f else 0.09f)), 0.08f * fit, alone = false, scene.chroma, mood, ring,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Controls(args: HardwarePlayerArgs, titled: Boolean, onChoose: () -> Unit, onTouched: () -> Unit, onClose: () -> Unit) = Box(
    Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC080707)))).windowInsetsPadding(WindowInsets.displayCutout).padding(start = 14.dp, end = 14.dp, top = 36.dp, bottom = 14.dp),
    Alignment.Center,
) {
    Column(Modifier.widthIn(max = 840.dp)) {
        // Most centerpieces say it themselves.
        if (titled) {
            Text(args.song.title, color = INK, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            PlayerByline(args.song, MaterialTheme.typography.bodySmall, INK_DIM)
        }
        if (args.durationMs > 0) {
            var scrub by remember(args.song.videoId) { mutableStateOf<Float?>(null) }
            Slider(
                scrub ?: (args.position.positionMs.toFloat() / args.durationMs).coerceIn(0f, 1f), { scrub = it; onTouched() },
                onValueChangeFinished = { scrub?.let { args.onSeek((it * args.durationMs).toLong()) }; scrub = null },
                thumb = { Box(Modifier.size(16.dp).background(INK, CircleShape)) },
                track = { SliderDefaults.Track(it, Modifier.height(4.dp), colors = SliderDefaults.colors(activeTrackColor = INK, inactiveTrackColor = Color(0x40F3EFE9)), drawStopIndicator = null, thumbTrackGapSize = 0.dp) },
            )
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Glyph(Icons.Rounded.Tune, stringResource(R.string.brio_scene), onClick = onChoose)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Glyph(Icons.Rounded.SkipPrevious, stringResource(R.string.brio_previous)) { args.onPrevious(); onTouched() }
                Glyph(if (args.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, org.jetbrains.compose.resources.stringResource(if (args.isPlaying) Res.string.pause else Res.string.play), big = true) { args.onPlayPause(); onTouched() }
                Glyph(Icons.Rounded.SkipNext, stringResource(R.string.brio_next), enabled = args.hasNext) { args.onNext(); onTouched() }
            }
            Glyph(Icons.Rounded.Close, stringResource(R.string.brio_close), onClick = onClose)
        }
    }
}

@Composable
private fun Glyph(icon: ImageVector, says: String, modifier: Modifier = Modifier, enabled: Boolean = true, big: Boolean = false, onClick: () -> Unit) =
    IconButton(onClick, modifier.size(if (big) 64.dp else 48.dp), enabled) { Icon(icon, says, Modifier.size(if (big) 42.dp else 26.dp), tint = if (enabled) INK else Color(0x59F3EFE9)) }

// ── The screen itself

private tailrec fun Context.activity(): Activity? = when (this) { is Activity -> this; is ContextWrapper -> baseContext.activity(); else -> null }

/** The system's bars step aside and the screen stays on, for as long as this is shown. */
@Composable
private fun WholeScreen() {
    val view = LocalView.current
    val window: Window? = (view.parent as? DialogWindowProvider)?.window ?: view.context.activity()?.window
    DisposableEffect(window) {
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            bars?.show(WindowInsetsCompat.Type.systemBars())
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}

@Composable
private fun Lying() {
    val activity = LocalContext.current.activity() ?: return
    DisposableEffect(activity) {
        val before = activity.requestedOrientation
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose { activity.requestedOrientation = before }
    }
}
