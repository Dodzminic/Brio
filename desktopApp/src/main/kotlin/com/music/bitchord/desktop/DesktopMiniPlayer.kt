package com.music.bitchord.desktop

import com.music.bitchord.ui.player.TurningMarks
import androidx.compose.foundation.Canvas
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.foundation.window.WindowDraggableArea
import bitchord.desktopapp.generated.resources.Res
import bitchord.desktopapp.generated.resources.logo
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import com.music.bitchord.ui.components.LocalMotionPace
import com.music.bitchord.ui.components.pacedRun
import org.jetbrains.compose.resources.painterResource

/**
 * A small always-on-top player that takes over when the main window is closed or minimized, in
 * one of three looks. Fed by the main window through [publish]; it owns no playback of its own.
 */
internal object DesktopMiniPlayer {
    enum class Style(val label: String, val size: DpSize) {
        GLASS("Glass", DpSize(420.dp, 128.dp)),
        CARD("Card", DpSize(300.dp, 456.dp)),
        VINYL("Vinyl", DpSize(400.dp, 156.dp)),
    }

    class Controls(
        val playPause: () -> Unit,
        val next: () -> Unit,
        val previous: () -> Unit,
        val seek: (Long) -> Unit,
    )

    /** What the engine is doing, read straight off it: the main window stops recomposing while hidden. */
    class Link(val playback: StateFlow<DesktopPlaybackState>, val controls: Controls)

    class NowPlaying(
        val song: Song,
        val isPlaying: Boolean,
        val durationMs: Long,
        /** Read only where the time is drawn. */
        val playback: StateFlow<DesktopPlaybackState>,
        val controls: Controls,
    )

    private val persistence by lazy { DesktopPersistence() }

    val enabled = MutableStateFlow(persistence.boolean("mini_player_enabled", true))
    val style = MutableStateFlow(
        Style.entries.firstOrNull { it.name == persistence.string("mini_player_style", Style.GLASS.name) } ?: Style.GLASS,
    )
    val link = MutableStateFlow<Link?>(null)

    /** The main window is minimized to the taskbar. */
    val mainIconified = MutableStateFlow(false)

    /** Closed by its own button; comes back the next time the main window is put away. */
    val dismissed = MutableStateFlow(false)

    fun setEnabled(on: Boolean) {
        persistence.saveBoolean("mini_player_enabled", on)
        enabled.value = on
    }

    fun setStyle(value: Style) {
        persistence.saveString("mini_player_style", value.name)
        style.value = value
    }

    fun nextStyle() = setStyle(Style.entries[(style.value.ordinal + 1) % Style.entries.size])

    /** Where the window's bottom-right corner was left, so it reopens where it was dragged. */
    fun rememberCorner(at: java.awt.Point, size: java.awt.Dimension) {
        persistence.saveString(CORNER_KEY, "${at.x + size.width},${at.y + size.height}")
    }

    /** Top-left for a window of [size]: its remembered corner, if still on a screen, else the screen's. */
    fun startingCorner(size: java.awt.Dimension): java.awt.Point {
        val work = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
        val saved = persistence.string(CORNER_KEY, "").split(',').mapNotNull { it.toIntOrNull() }
        val onScreen = saved.size == 2 && java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices
            .any { it.defaultConfiguration.bounds.contains(saved[0] - 1, saved[1] - 1) }
        val (right, bottom) = if (onScreen) saved[0] to saved[1] else (work.x + work.width) to (work.y + work.height)
        return java.awt.Point(right - size.width, bottom - size.height)
    }

    private const val CORNER_KEY = "mini_player_corner"

    fun connect(value: Link) {
        if (link.value == null) link.value = value
    }

    /** Whether closing the main window should leave this behind rather than quit. */
    fun takesOverOnClose(): Boolean = enabled.value && link.value?.playback?.value?.song != null

    /** The main window has just been put away: show this again even if it was dismissed before. */
    fun mainPutAway() {
        dismissed.value = false
    }
}

/** The mini player's window, shown while the main one is closed or minimized. */
@Composable
internal fun DesktopMiniPlayerWindow(mainVisible: Boolean) {
    val enabled by DesktopMiniPlayer.enabled.collectAsState()
    val link by DesktopMiniPlayer.link.collectAsState()
    val iconified by DesktopMiniPlayer.mainIconified.collectAsState()
    val dismissed by DesktopMiniPlayer.dismissed.collectAsState()
    val style by DesktopMiniPlayer.style.collectAsState()
    val connected = link ?: return
    val shown = enabled && !dismissed && (!mainVisible || iconified)
    // Once opened the window is kept and only hidden. Windows and the graphics driver never give back all
    // that a window held, about 2 MB each time, and this one comes and goes with every minimize.
    var opened by remember { mutableStateOf(false) }
    if (shown && !opened) opened = true
    if (!enabled || !opened) return
    // Hidden, it follows nothing; shown again, it starts from what is playing then.
    val playback = key(connected, shown) {
        val now = connected.playback.value.withoutPlayhead()
        remember { if (shown) connected.playback.map { it.withoutPlayhead() }.distinctUntilChanged() else emptyFlow() }
            .collectAsState(now).value
    }
    val playing = DesktopMiniPlayer.NowPlaying(
        song = playback.song ?: return,
        isPlaying = playback.isPlaying,
        durationMs = playback.durationMs,
        playback = connected.playback,
        controls = connected.controls,
    )

    val restore = {
        DesktopWindowVisibility.show()
    }
    val close = {
        DesktopMiniPlayer.dismissed.value = true
        // Nothing left on screen and no tray to come back from: the listener meant to quit.
        if (!mainVisible) {
            if (DesktopWindowVisibility.keepRunningWhenClosed) DesktopTrayNotice.stillPlaying()
            else DesktopWindowVisibility.quit()
        }
    }
    val pixels = style.size + DpSize(SHADOW * 2, SHADOW * 2)
    // The low-level window, for what the ordinary one only sets after it is on screen: a tool
    // window has no taskbar button of its own, which is what a second "ReChord" there would be.
    Window(
        visible = shown,
        create = {
            ComposeWindow().apply {
                type = java.awt.Window.Type.UTILITY
                isUndecorated = true
                isTransparent = true
                isResizable = false
                isAlwaysOnTop = true
                title = "Brio"
                setSize(pixels.width.value.toInt(), pixels.height.value.toInt())
                location = DesktopMiniPlayer.startingCorner(size)
                addComponentListener(object : java.awt.event.ComponentAdapter() {
                    override fun componentMoved(e: java.awt.event.ComponentEvent) {
                        if (isShowing) DesktopMiniPlayer.rememberCorner(location, size)
                    }
                })
                addWindowListener(object : java.awt.event.WindowAdapter() {
                    override fun windowClosing(e: java.awt.event.WindowEvent) = close()
                })
            }
        },
        dispose = { it.dispose() },
        update = { window ->
            val width = pixels.width.value.toInt()
            val height = pixels.height.value.toInt()
            if (window.width != width || window.height != height) {
                // Grows and shrinks about its bottom-right corner, the one pinned to the screen's.
                window.setBounds(window.x + window.width - width, window.y + window.height - height, width, height)
            }
            // The screen it was left on may be gone by the time it is shown again.
            if (!window.isVisible) window.location = DesktopMiniPlayer.startingCorner(window.size)
        },
    ) {
        LaunchedEffect(window) { DesktopGpuCache.keepLimited(window) }
        if (shown) CompositionLocalProvider(LocalMotionPace provides rememberMotionPace(window)) {
            MaterialTheme(colorScheme = desktopColorScheme(), typography = desktopTypography()) {
                WindowDraggableArea(Modifier.fillMaxSize().padding(SHADOW)) {
                    MiniPlayerSurface(playing, style, onRestore = restore, onClose = close)
                }
            }
        }
    }
}

private val SHADOW = 14.dp

@Composable
private fun MiniPlayerSurface(
    now: DesktopMiniPlayer.NowPlaying,
    style: DesktopMiniPlayer.Style,
    onRestore: () -> Unit,
    onClose: () -> Unit,
) {
    val palette = rememberDesktopArtworkPalette(now.song.thumbnailUrl)
    // The artwork's own colour, lifted so it reads on the dark glass — the phone's tinted controls.
    // A grey cover gives a grey tint, which reads as disabled; plain white reads better there.
    val accent = if (palette.primary.chroma() < 0.12f) Color.White.copy(alpha = 0.94f) else lerp(palette.primary, Color.White, 0.42f)
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val shape = RoundedCornerShape(if (style == DesktopMiniPlayer.Style.CARD) 26.dp else 22.dp)
    Box(
        Modifier
            .fillMaxSize()
            .shadow(18.dp, shape)
            .clip(shape)
            .background(Color(0xFF141416))
            .border(1.dp, Color.White.copy(alpha = 0.09f), shape)
            .hoverable(hover),
    ) {
        // The cover, blurred out to the edges, under a scrim tinted with its own colours.
        DesktopArtwork(now.song.thumbnailUrl, Modifier.fillMaxSize().blur(36.dp), px = 160)
        Box(
            Modifier.fillMaxSize().background(
                Brush.linearGradient(
                    listOf(
                        lerp(palette.primary, Color.Black, 0.45f).copy(alpha = 0.55f),
                        lerp(palette.secondary, Color.Black, 0.70f).copy(alpha = 0.80f),
                    ),
                ),
            ),
        )
        when (style) {
            DesktopMiniPlayer.Style.GLASS -> GlassLayout(now, accent, onRestore)
            DesktopMiniPlayer.Style.CARD -> CardLayout(now, accent, onRestore)
            DesktopMiniPlayer.Style.VINYL -> VinylLayout(now, accent, onRestore)
        }
        AnimatedVisibility(
            visible = hovered,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CornerButton(Icons.Rounded.Palette, "Change look") { DesktopMiniPlayer.nextStyle() }
                CornerButton(Icons.Rounded.OpenInFull, "Open Brio", onRestore)
                CornerButton(Icons.Rounded.Close, "Close mini player", onClose)
                CornerButton(Icons.Rounded.PowerSettingsNew, "Quit Brio") { DesktopWindowVisibility.quit() }
            }
        }
    }
}

/** A long bar: cover, title, controls. */
@Composable
private fun BoxScope.GlassLayout(now: DesktopMiniPlayer.NowPlaying, accent: Color, onRestore: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(14.dp)) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            DesktopArtwork(
                now.song.thumbnailUrl,
                Modifier.fillMaxHeight().aspectRatio(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = onRestore),
                px = 200,
            )
            Spacer(Modifier.width(14.dp))
            Titles(now.song, accent, Modifier.weight(1f), large = false)
            Spacer(Modifier.width(10.dp))
            Transport(now, accent, size = 38)
        }
        Spacer(Modifier.height(10.dp))
        Progress(now, accent)
    }
}

/** A widget-sized card: big cover first. */
@Composable
private fun BoxScope.CardLayout(now: DesktopMiniPlayer.NowPlaying, accent: Color, onRestore: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        DesktopArtwork(
            now.song.thumbnailUrl,
            Modifier.fillMaxWidth().aspectRatio(1f).shadow(16.dp, RoundedCornerShape(16.dp))
                .clip(RoundedCornerShape(16.dp)).clickable(onClick = onRestore),
            px = 600,
        )
        Spacer(Modifier.height(14.dp))
        Titles(now.song, accent, Modifier.fillMaxWidth(), large = true)
        Spacer(Modifier.height(10.dp))
        Progress(now, accent, showTimes = true)
        Spacer(Modifier.weight(1f))
        Transport(now, accent, size = 46)
    }
}

/** A record that spins while the music plays. */
@Composable
private fun BoxScope.VinylLayout(now: DesktopMiniPlayer.NowPlaying, accent: Color, onRestore: () -> Unit) {
    val angle = remember { mutableFloatStateOf(0f) }
    val pace = LocalMotionPace.current.machineNanos
    LaunchedEffect(now.isPlaying, pace) {
        while (now.isPlaying) {
            val from = angle.floatValue
            pacedRun(RECORD_TURN_MS, pace) { angle.floatValue = (from + 360f * it) % 360f }
        }
    }
    Row(Modifier.fillMaxSize().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.fillMaxHeight().aspectRatio(1f).shadow(10.dp, CircleShape).clip(CircleShape)
                .background(Brush.radialGradient(listOf(Color(0xFF2A2A2E), Color(0xFF0B0B0C))))
                .clickable(onClick = onRestore)
                .graphicsLayer { rotationZ = angle.floatValue },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                with(TurningMarks.vinyl) { draw(center, size.minDimension * 0.2f, size.minDimension * 0.49f, 0f) }
            }
            // Grooves.
            listOf(0.92f, 0.80f, 0.68f).forEach { f ->
                Box(Modifier.fillMaxSize(f).border(1.dp, Color.White.copy(alpha = 0.06f), CircleShape))
            }
            DesktopArtwork(now.song.thumbnailUrl, Modifier.fillMaxSize(0.52f).clip(CircleShape), px = 200)
            Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFF141416)))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Titles(now.song, accent, Modifier.fillMaxWidth(), large = false)
            Spacer(Modifier.height(10.dp))
            Progress(now, accent)
            Spacer(Modifier.height(8.dp))
            Transport(now, accent, size = 36)
        }
    }
}

@Composable
private fun Titles(song: Song, accent: Color, modifier: Modifier, large: Boolean) {
    Column(modifier) {
        Text(
            song.title,
            color = accent,
            fontWeight = FontWeight.W700,
            fontSize = if (large) 19.sp else 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                song.artist,
                color = Color.White.copy(alpha = 0.62f),
                fontSize = if (large) 14.sp else 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            com.music.bitchord.ui.player.PlaybackQualityLabel(
                song, isLoading = false, Modifier.padding(start = 8.dp), compact = true, showText = false,
            )
        }
    }
}

@Composable
private fun Transport(now: DesktopMiniPlayer.NowPlaying, accent: Color, size: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        TransportButton(Icons.Rounded.FastRewind, "Previous", accent, size, now.controls.previous)
        TransportButton(
            if (now.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            if (now.isPlaying) "Pause" else "Play",
            accent,
            size + 6,
            now.controls.playPause,
        )
        TransportButton(Icons.Rounded.FastForward, "Next", accent, size, now.controls.next)
    }
}

/** The phone's rounded, translucent control tiles. */
@Composable
private fun TransportButton(icon: ImageVector, label: String, tint: Color, size: Int, onClick: () -> Unit) {
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape(32))
            .background(Color.White.copy(alpha = 0.11f))
            .desktopHoverFill()
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = tint, modifier = Modifier.size((size * 0.56f).dp))
    }
}

@Composable
private fun CornerButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(24.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun Progress(now: DesktopMiniPlayer.NowPlaying, accent: Color, showTimes: Boolean = false) {
    val duration = now.durationMs.coerceAtLeast(1L)
    val positionMs by remember(now.playback) { now.playback.map { it.positionMs }.distinctUntilChanged() }
        .collectAsState(now.playback.value.positionMs)
    val fraction = (positionMs.toFloat() / duration).coerceIn(0f, 1f)
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier.fillMaxWidth().height(12.dp).pointerInput(duration) {
                detectTapGestures { tap -> now.controls.seek((tap.x / size.width * duration).toLong()) }
            },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f))) {
                Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(CircleShape).background(accent))
            }
        }
        if (showTimes) {
            Row(Modifier.fillMaxWidth()) {
                Text(clock(positionMs), color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp)
                Spacer(Modifier.weight(1f))
                Text("-" + clock(now.durationMs - positionMs), color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp)
            }
        }
    }
}

private fun clock(ms: Long): String {
    val s = (ms.coerceAtLeast(0) / 1000).toInt()
    return "%d:%02d".format(s / 60, s % 60)
}

private const val RECORD_TURN_MS = 6_000

/** How far from grey a colour is, 0..1. */
private fun Color.chroma(): Float = maxOf(red, green, blue) - minOf(red, green, blue)
