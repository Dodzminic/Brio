package com.music.bitchord.desktop.atmosphere

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.CassetteSkin
import com.music.bitchord.desktop.DesktopAnalogSkins
import com.music.bitchord.desktop.DesktopArtwork
import com.music.bitchord.desktop.DesktopCassetteArtwork
import com.music.bitchord.desktop.DesktopHardwareMode
import com.music.bitchord.desktop.DesktopHardwarePlayer
import com.music.bitchord.desktop.HardwareDevice
import com.music.bitchord.desktop.HardwareLook
import com.music.bitchord.desktop.HardwarePlayerArgs
import com.music.bitchord.desktop.LocalHardwareLook
import com.music.bitchord.desktop.MachineLook
import com.music.bitchord.desktop.PlayerByline
import com.music.bitchord.desktop.WithPlayerLinks
import androidx.compose.material3.LocalTextStyle
import com.music.bitchord.ui.player.PlayerArtworkFrame
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay
import org.jetbrains.skia.FilterBlurMode
import org.jetbrains.skia.MaskFilter
import org.jetbrains.skia.Paint
import org.jetbrains.skia.RRect

/** What stands in the middle, on [pose], the camera's own layer. Brio's own cover and machines; nothing here is a second copy. */
@Composable
internal fun AtmosphereCenter(center: Centerpiece, args: HardwarePlayerArgs?, scene: AtmosphereScene, still: Boolean, pose: Modifier, tilt: () -> Offset, modifier: Modifier, named: Boolean = true) {
    Crossfade(center, modifier, tween(if (still) 0 else 420), label = "center") { shown ->
        Box(Modifier.fillMaxSize(), Alignment.Center) {
            when (shown) {
                Centerpiece.NONE, Centerpiece.LYRICS -> Unit
                Centerpiece.CLOCK -> Box(pose) { Clock() }
                Centerpiece.ARTWORK -> Cover(args?.song, scene, still, pose, tilt, named)
                Centerpiece.CASSETTE -> if (args != null) Cassette(args, scene, still, pose)
                else -> if (args != null) Machine(args, shown.device!!, pose)
            }
        }
    }
}

@Composable
private fun Cover(song: Song?, scene: AtmosphereScene, still: Boolean, pose: Modifier, tilt: () -> Offset, named: Boolean) = BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
    val side = minOf(maxWidth, maxHeight) * (0.42f + 0.34f * scene.camera.size)
    val corner = side * 0.022f
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(side * 0.075f)) {
        Box(pose.size(side)) {
            SoftShadow(scene.camera.shadow, corner, tilt)
            Crossfade(song?.thumbnailUrl, Modifier.fillMaxSize(), tween(if (still) 0 else 700), label = "cover") { url ->
                DesktopArtwork(url, Modifier.fillMaxSize().clip(RoundedCornerShape(corner)), px = 1_200)
            }
            // Lit from above: a hairline on the edge and a breath of light that slides as it turns.
            Canvas(Modifier.fillMaxSize().clip(RoundedCornerShape(corner)).border(1.dp, Brush.verticalGradient(listOf(Color(0x47FFFFFF), Color(0x0AFFFFFF), Color(0x1F000000))), RoundedCornerShape(corner))) {
                val at = tilt()
                val x = size.width * (0.28f + at.x * 1.6f)
                drawRect(Brush.linearGradient(0f to Color.Transparent, 0.5f to Color.White.copy(alpha = 0.075f * (0.4f + scene.camera.depth)), 1f to Color.Transparent, start = Offset(x - size.width * 0.42f, 0f), end = Offset(x + size.width * 0.42f, size.height * 0.62f)))
            }
        }
        if (song != null && named) Column(Modifier.widthIn(max = side * 1.3f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(song.title, color = Color(0xFFF3EFE9), fontSize = (side.value * 0.056f).coerceIn(16f, 34f).sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            WithPlayerLinks { PlayerByline(song, LocalTextStyle.current.copy(fontSize = (side.value * 0.036f).coerceIn(12f, 21f).sp), Color(0xB3F3EFE9), Modifier.padding(top = 5.dp)) }
        }
    }
}

/** Falls away from where the object leans, on the wall behind it. */
@Composable
private fun SoftShadow(strength: Float, corner: Dp, tilt: () -> Offset) {
    val paint = remember { Paint().apply { color = org.jetbrains.skia.Color.BLACK } }
    val blur = remember { mutableStateOf<Pair<Float, MaskFilter>?>(null) }
    Canvas(Modifier.fillMaxSize()) {
        if (strength <= 0f) return@Canvas
        val sigma = size.width * 0.055f
        if (blur.value?.first != sigma) blur.value = sigma to MaskFilter.makeBlur(FilterBlurMode.NORMAL, sigma)
        paint.maskFilter = blur.value!!.second
        paint.alpha = (strength * 165).toInt()
        val lean = tilt()
        val dx = -lean.x * size.width * 0.22f
        val dy = size.height * (0.055f + lean.y * 0.12f)
        drawIntoCanvas { it.nativeCanvas.drawRRect(RRect.makeXYWH(dx + size.width * 0.02f, dy, size.width * 0.96f, size.height, corner.toPx()), paint) }
    }
}

@Composable
private fun Cassette(args: HardwarePlayerArgs, scene: AtmosphereScene, still: Boolean, pose: Modifier) = BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
    val width = minOf(maxWidth * 0.94f, maxHeight * 1.5f) * (0.52f + 0.4f * scene.camera.size)
    Box(pose.size(width, width * 0.66f), Alignment.Center) { DesktopCassetteArtwork(rememberFrame(args, still), Modifier.fillMaxSize(), args.position, CassetteSkin.SIGNATURE) }
}

/** The Signature machine, whatever look the ordinary player has chosen; its finish and speed stay the listener's. */
@Composable
private fun Machine(args: HardwarePlayerArgs, device: HardwareDevice, pose: Modifier) {
    val machines by DesktopHardwareMode.machines.collectAsState()
    val reel by DesktopAnalogSkins.reel.collectAsState()
    val record by DesktopAnalogSkins.record.collectAsState()
    val look = remember(machines, reel, record, device) { HardwareLook(CassetteSkin.SIGNATURE, reel, record, machines.getValue(device).copy(look = MachineLook.SIGNATURE)) }
    CompositionLocalProvider(LocalHardwareLook provides look) { WithPlayerLinks { DesktopHardwarePlayer(args, device, room = false, pose = pose) } }
}

/** The song as Brio's artwork drawings take it. */
@Composable
internal fun rememberFrame(args: HardwarePlayerArgs, still: Boolean): PlayerArtworkFrame {
    fun Song.key() = queueEntryId ?: videoId
    val key = args.song.key()
    var scrub by remember(key) { mutableStateOf<Float?>(null) }
    val duration = args.durationMs
    return PlayerArtworkFrame(
        trackKey = key, previousKey = args.queue.getOrNull(args.queueIndex - 1)?.key(), nextKey = args.queue.getOrNull(args.queueIndex + 1)?.key(),
        title = args.song.title, artist = args.song.artist, artwork = args.song.thumbnailUrl, accent = Color(0xFFE7E1D8),
        playing = args.isPlaying && !args.isLoading, durationMs = duration,
        shown = { scrub ?: if (duration > 0) (args.position.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f },
        onScrub = { scrub = it },
        onFinish = { scrub?.let { if (duration > 0) args.onSeek((it * duration).toLong()) }; scrub = null },
        onCancel = { scrub = null }, reducedMotion = still, preview = false,
    )
}

@Composable
private fun Clock() {
    // Woken on the minute, not every second.
    val now by produceState(LocalTime.now()) { while (true) { delay(60_050L - System.currentTimeMillis() % 60_000L); value = LocalTime.now() } }
    val twelve = remember { runCatching { (java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT) as java.text.SimpleDateFormat).toPattern().contains('a') }.getOrDefault(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(now.format(DateTimeFormatter.ofPattern(if (twelve) "h:mm" else "HH:mm")), color = Color(0xFFF3EFE9), fontSize = 148.sp, fontWeight = FontWeight.Medium, letterSpacing = (-6).sp, lineHeight = 156.sp, style = MaterialTheme.typography.displayMedium)
        Text(java.time.LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault())), color = Color(0xB3F3EFE9), fontSize = 20.sp)
    }
}
