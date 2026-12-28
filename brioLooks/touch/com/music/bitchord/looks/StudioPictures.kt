package com.music.bitchord.looks

import com.music.bitchord.nanoTime
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.Song
import androidx.compose.ui.unit.Density
import com.music.bitchord.desktop.CassetteSkin
import com.music.bitchord.desktop.DesktopArtwork
import com.music.bitchord.desktop.DesktopHardwarePlayer
import com.music.bitchord.desktop.DesktopPlayerStyle
import com.music.bitchord.desktop.DesktopRepeatMode
import com.music.bitchord.desktop.HardwareDevice
import com.music.bitchord.desktop.HardwareLook
import com.music.bitchord.desktop.HardwarePlayerArgs
import com.music.bitchord.desktop.LocalHardwareLook
import com.music.bitchord.desktop.LocalSignatureFinish
import com.music.bitchord.desktop.MachineFinish
import com.music.bitchord.desktop.MachineSettings
import com.music.bitchord.desktop.RecordSkin
import com.music.bitchord.desktop.ReelSkin
import com.music.bitchord.desktop.SignatureFinish
import com.music.bitchord.desktop.atmosphere.AtmosphereColors
import com.music.bitchord.desktop.atmosphere.AtmosphereEngine
import com.music.bitchord.desktop.atmosphere.AtmosphereScene
import com.music.bitchord.desktop.atmosphere.Centerpiece
import com.music.bitchord.desktop.atmosphere.SAMPLE
import com.music.bitchord.desktop.refined.LocalBrioTokens
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.ui.player.PlayerArtworkFrame
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// The pictures Brio Studio shows instead of names. A picture on a card is drawn once and stands still; only the large one moves.

private val turns = Mutex()

/** A picture over its name. The one that is chosen has a ring. */
@Composable
internal fun PictureCard(name: String, on: Boolean, onChoose: () -> Unit, width: Dp = 116.dp, shape: Float = 4f / 3f, picture: @Composable BoxScope.() -> Unit) {
    val tokens = LocalBrioTokens.current
    Column(Modifier.width(width).selectable(on, role = Role.RadioButton, onClick = onChoose), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(shape).clip(tokens.shapeLarge).background(Color(0xFF14110E)).border(if (on) 2.dp else 1.dp, if (on) tokens.accent else tokens.edge, tokens.shapeLarge).clearAndSetSemantics {},
            Alignment.Center,
        ) {
            // Kept as one finished image: without it every layer of every card is painted again whenever anything on the screen moves.
            // One card after another: a machine is many shapes the graphics chip meets for the first time, and all of them in one frame hold the app up for seconds.
            val turn by produceState(false) { turns.withLock { withFrameNanos { value = true }; withFrameNanos { } } }
            if (turn) Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }, Alignment.Center, content = picture)
        }
        Text(name, Modifier.padding(top = 7.dp, bottom = 5.dp), color = if (on) tokens.text else tokens.textSoft, style = MaterialTheme.typography.labelLarge, fontWeight = if (on) FontWeight.SemiBold else null, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Cards side by side, sliding under the finger; the one that is chosen, [at], is in sight from the start. */
@Composable
internal fun CardRow(at: Int = 0, width: Dp = 116.dp, content: @Composable () -> Unit) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState(with(LocalDensity.current) { ((width + 12.dp) * at - 44.dp).coerceAtLeast(0.dp).roundToPx() })).padding(vertical = 6.dp), Arrangement.spacedBy(12.dp)) { content() }

private fun still(cover: String?) = PlayerArtworkFrame(
    "studio", null, null, "Brio", "", cover, Color(0xFFD9CBB3), playing = false, durationMs = 225_000L, shown = { 0.38f },
    onScrub = null, onFinish = {}, onCancel = {}, reducedMotion = true, preview = true,
)

/** What a player looks like, in miniature: the machines as they are drawn, the others by how the cover stands in them. */
@Composable
internal fun BoxScope.StylePicture(style: DesktopPlayerStyle, cover: String?, finish: SignatureFinish? = null) {
    val art = remember(style) { style.lookFor(null).artworkContent }
    if (art != null) return CompositionLocalProvider(LocalSignatureFinish provides finish) { art(still(cover), Modifier.fillMaxSize().padding(8.dp)) }
    when (style) {
        DesktopPlayerStyle.MODERN -> {
            DesktopArtwork(cover, Modifier.fillMaxSize(), px = 240)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.25f to Color.Transparent, 0.85f to Color(0xF014110E))))
            Lines(Modifier.align(Alignment.BottomStart).padding(12.dp).width(58.dp))
        }
        DesktopPlayerStyle.POSTER -> {
            Box(Modifier.fillMaxSize().background(Color(0xFFD9CBB3)))
            DesktopArtwork(cover, Modifier.align(Alignment.TopCenter).padding(9.dp).fillMaxWidth().height(50.dp), px = 240)
            Lines(Modifier.align(Alignment.BottomStart).padding(10.dp).width(54.dp), Color(0xFF26211A))
        }
        DesktopPlayerStyle.VINYL -> Disc(cover, 0.42f)
        else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            DesktopArtwork(cover, Modifier.size(46.dp).clip(RoundedCornerShape(5.dp)), px = 240)
            Lines(Modifier.padding(top = 8.dp).width(46.dp))
        }
    }
}

@Composable
private fun Lines(modifier: Modifier, ink: Color = Color(0xFFF1E9DC)) = Column(modifier, Arrangement.spacedBy(4.dp)) {
    Box(Modifier.fillMaxWidth().height(3.dp).background(ink.copy(alpha = 0.9f), CircleShape))
    Box(Modifier.fillMaxWidth(0.6f).height(3.dp).background(ink.copy(alpha = 0.45f), CircleShape))
}

/** A record with the cover on its [label], as a part of its width. */
@Composable
private fun Disc(cover: String?, label: Float) = Box(Modifier.size(74.dp).background(Color(0xFF070707), CircleShape), Alignment.Center) {
    Canvas(Modifier.fillMaxSize()) { for (i in 0..6) drawCircle(Color(0x1FFFFFFF), size.minDimension / 2 * (1f - i * 0.075f), style = Stroke(0.6.dp.toPx())) }
    DesktopArtwork(cover, Modifier.size(74.dp * label).clip(CircleShape), px = 240)
    Box(Modifier.size(5.dp).background(Color(0xFF0C0A08), CircleShape))
}

/** Two songs that are not there, so a machine can be tried without touching what plays. */
@Composable
internal fun pretend(cover: String?, track: Int, playing: Boolean, words: Boolean = false): HardwarePlayerArgs {
    val songs = remember(cover) { listOf(Song("brio-preview-a", "Follow the rhythm", "Brio", cover), Song("brio-preview-b", "Side B", "Brio", cover)) }
    val position = remember { PlaybackPosition() }
    // The sample's words come round and round; read from here, never from the player.
    if (words && playing) LaunchedEffect(Unit) {
        val began = nanoTime()
        while (true) { val now = nanoTime(); position.report((now - began) / 1_000_000L % 7_600L, sampledAtNanos = now); kotlinx.coroutines.delay(250) }
    }
    val at = track % songs.size
    return HardwarePlayerArgs(
        song = songs[at], queue = songs, queueIndex = at, isPlaying = playing, isLoading = false, position = position, durationMs = 139_000, liked = false, shuffle = false, repeat = DesktopRepeatMode.OFF,
        hasPrevious = at > 0, hasNext = at < songs.lastIndex, onPlayPause = {}, onPrevious = {}, onNext = {}, onSeek = {}, onToggleLike = {}, onToggleShuffle = {}, onSetRepeat = {}, onOpenOutput = {}, onOpenMenu = {},
        lyrics = if (words) SAMPLE else null, lyricsUnavailable = !words, sidePanel = { _, _ -> }, preview = true, onStandard = {},
    )
}

/** The whole machine, laid out as on a screen but in smaller units, so its lettering keeps its proportions and its pictures are loaded no larger than they are shown. */
@Composable
internal fun MachinePicture(cover: String?, device: HardwareDevice, track: Int, playing: Boolean, dressed: MachineSettings? = null) = BoxWithConstraints(Modifier.fillMaxSize().clip(RoundedCornerShape(0.dp)), Alignment.Center) {
    val stage = 1_100.dp
    val shape = maxHeight / maxWidth
    val small = Density(LocalDensity.current.density * (maxWidth / stage), 1f)
    // [dressed]: how it would look with a setting that is not chosen yet.
    val look = dressed?.let { HardwareLook(CassetteSkin.SIGNATURE, ReelSkin.SIGNATURE, RecordSkin.SIGNATURE, it) }
    CompositionLocalProvider(LocalHardwareLook provides look, LocalDensity provides small) {
        // The room for a camera hole is the screen's, not a picture's.
        Box(Modifier.requiredSize(stage, stage * shape).consumeWindowInsets(WindowInsets.displayCutout)) { DesktopHardwarePlayer(pretend(cover, track, playing), device) }
    }
}

/** A scene's own light, painted once. */
@Composable
internal fun BoxScope.ScenePicture(scene: AtmosphereScene, cover: String?) {
    val engine = remember { AtmosphereEngine() }
    DisposableEffect(engine) { onDispose(engine::close) }
    val found by produceState<List<Int>?>(null, cover) { value = AtmosphereColors.of(cover) }
    val colors = AtmosphereColors.chosen(scene, found)
    LaunchedEffect(colors) { engine.paint(colors, 0, 0L) }
    Spacer(Modifier.fillMaxSize().drawBehind { with(engine) { draw(scene, 0.5f, 0.46f, 0.36f, plain = true) } })
    when (scene.center) {
        Centerpiece.LYRICS -> Text("Aa", color = lerp(colors.firstOrNull()?.let(::Color) ?: Color.White, Color.White, 0.7f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Centerpiece.NONE, Centerpiece.CLOCK -> Unit
        else -> DesktopArtwork(cover, Modifier.size(34.dp).clip(RoundedCornerShape(3.dp)), px = 160)
    }
}

/** A drop of a machine's metal: light from above, the metal itself, and its shade. */
@Composable
internal fun Metal(name: String, light: Color, shade: Color, on: Boolean, onChoose: () -> Unit) {
    val tokens = LocalBrioTokens.current
    Column(Modifier.width(76.dp).selectable(on, role = Role.RadioButton, onClick = onChoose).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(46.dp)) {
            val edge = 3.dp.toPx()
            drawCircle(if (on) tokens.accent else tokens.edge, style = Stroke(if (on) 2.dp.toPx() else 1.dp.toPx()), radius = size.minDimension / 2 - 1.dp.toPx())
            drawCircle(Brush.linearGradient(0f to light, 0.45f to lerp(light, shade, 0.55f), 0.55f to lerp(light, shade, 0.35f), 1f to shade, start = Offset.Zero, end = Offset(size.width, size.height)), size.minDimension / 2 - edge * 1.8f)
        }
        Text(name, Modifier.padding(top = 5.dp), color = if (on) tokens.text else tokens.textSoft, style = MaterialTheme.typography.labelMedium, maxLines = 2, textAlign = TextAlign.Center)
    }
}

internal val MachineFinish.metal: Pair<Color, Color> get() = when (this) {
    MachineFinish.GRAPHITE -> Color(0xFF83888F) to Color(0xFF26282C)
    MachineFinish.PLATINUM -> Color(0xFFFBFCFD) to Color(0xFF9A9FA6)
    MachineFinish.CHAMPAGNE -> Color(0xFFF6E6C4) to Color(0xFFA28455)
    MachineFinish.BLACK -> Color(0xFF55565A) to Color(0xFF08080A)
}
