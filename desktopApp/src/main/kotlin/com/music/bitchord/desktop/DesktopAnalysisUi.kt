package com.music.bitchord.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.components.brioVerticalScroll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.ImageInfo
import java.nio.file.Path as FilePath
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

/** What the sound going out looks like at one moment. */
private class LiveView(val bars: FloatArray, val left: Float, val right: Float, val lufs: Double?, val overs: Long)

/**
 * Pictures and figures of the real sound: live, from the samples on their way to the device, and of
 * the whole song, for music files on this PC. Looking changes nothing about the sound.
 */
@Composable
internal fun DesktopAnalysisPage(
    song: Song?,
    file: () -> Pair<FilePath, DesktopCueSheet.Segment?>?,
    positionMs: () -> Long,
    durationMs: () -> Long,
    onSeek: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    DesktopDialogPanel(onDismiss = onDismiss, maxWidth = 640) {
        Column(
            desktopPanelBody(cardMax = 720.dp).brioVerticalScroll().padding(horizontal = panelInset(22.dp), vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Audio analysis", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                song?.let { "${it.title} · ${it.artist}" } ?: "Nothing is playing",
                color = DesktopSecondary, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            LiveSound()
            WholeSong(song, file, positionMs, durationMs, onSeek)
        }
    }
}

@Composable
private fun LiveSound() {
    var view by remember { mutableStateOf<LiveView?>(null) }
    DisposableEffect(Unit) {
        DesktopSoundMonitor.active = true
        onDispose { DesktopSoundMonitor.close() }
    }
    LaunchedEffect(Unit) {
        val analyser = LiveAnalyser()
        while (true) {
            // Nobody sees it behind another window or in the tray, so it rests there.
            if (DesktopWindowVisibility.visible.value) view = withContext(Dispatchers.Default) { analyser.next(DesktopSoundMonitor.read()) }
            delay(33)
        }
    }
    InfoCard("Live", "The sound on its way to the device, after every effect and before Brio's volume.") {
        val ink = PanelInk
        val soft = DesktopSecondary
        val measurer = rememberTextMeasurer()
        Canvas(Modifier.fillMaxWidth().height(170.dp).padding(horizontal = 14.dp, vertical = 8.dp).semantics { contentDescription = "Spectrum" }) {
            val style = TextStyle(color = soft, fontSize = 9.sp)
            val foot = 14.dp.toPx()
            val high = size.height - foot
            for (db in listOf(-20, -40, -60, -80)) {
                val y = high * db / LIVE_FLOOR
                drawLine(ink.copy(alpha = 0.07f), Offset(0f, y), Offset(size.width, y))
                drawText(measurer.measure("$db", style), topLeft = Offset(0f, y + 1))
            }
            for (hz in listOf(50, 100, 200, 500, 1_000, 2_000, 5_000, 10_000)) {
                val x = (ln(hz / 20.0) / ln(1_000.0)).toFloat() * size.width
                drawText(measurer.measure(if (hz >= 1_000) "${hz / 1_000}k" else "$hz", style), topLeft = Offset(x, high + 2))
            }
            val bars = view?.bars ?: return@Canvas
            val path = Path().apply { moveTo(0f, high) }
            bars.forEachIndexed { i, db -> path.lineTo(i * size.width / (bars.size - 1), high * (db / LIVE_FLOOR).coerceIn(0f, 1f)) }
            path.lineTo(size.width, high)
            path.close()
            drawPath(path, ink.copy(alpha = 0.5f))
        }
        PeakMeter("L", view?.left)
        PeakMeter("R", view?.right)
        InfoRow("Loudness now", view?.lufs?.let { "%.1f LUFS".format(it) } ?: "Silent")
        InfoRow("Samples over full scale", (view?.overs ?: 0L).toString())
    }
}

@Composable
private fun PeakMeter(side: String, db: Float?) {
    val ink = PanelInk
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), Arrangement.spacedBy(10.dp), androidx.compose.ui.Alignment.CenterVertically) {
        Text(side, Modifier.width(12.dp), DesktopSecondary, style = MaterialTheme.typography.labelMedium)
        Canvas(Modifier.weight(1f).height(8.dp)) {
            val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
            drawRoundRect(ink.copy(alpha = 0.1f), cornerRadius = r)
            val part = db?.let { 1 + it / 60f }?.coerceIn(0f, 1f) ?: 0f
            if (part > 0f) drawRoundRect(if ((db ?: -60f) > -1f) Color(0xFFF59E0B) else ink, size = Size(size.width * part, size.height), cornerRadius = r)
        }
        Text(db?.takeIf { it > -90 }?.let { "%.1f dB".format(it) } ?: "–", Modifier.width(58.dp), PanelInk, style = MaterialTheme.typography.labelMedium)
    }
}

/** Turns the raw samples into bars and lets them, and the peaks, fall at an even speed. */
private class LiveAnalyser {
    private val size = DesktopSoundMonitor.SIZE
    private val fft = DesktopFft(size)
    private val window = FloatArray(size) { (0.5 - 0.5 * cos(2 * PI * it / size)).toFloat() }
    private val im = FloatArray(size)
    private val bars = FloatArray(BARS) { LIVE_FLOOR }
    private var left = -120f
    private var right = -120f

    fun next(reading: DesktopSoundMonitor.Reading?): LiveView? {
        for (i in bars.indices) bars[i] = max(LIVE_FLOOR, bars[i] - 1.6f)
        left -= 1f
        right -= 1f
        if (reading == null) return if (bars.all { it <= LIVE_FLOOR }) null else LiveView(bars.copyOf(), left, right, null, 0)
        left = max(left, db(reading.left))
        right = max(right, db(reading.right))
        val re = reading.samples
        for (i in re.indices) re[i] *= window[i]
        im.fill(0f)
        fft.transform(re, im)
        val perBin = reading.sampleRate.toDouble() / size
        for (i in bars.indices) {
            val from = (20.0 * 1_000.0.pow((i - 0.5) / (BARS - 1)) / perBin)
            val to = (20.0 * 1_000.0.pow((i + 0.5) / (BARS - 1)) / perBin)
            if (from >= size / 2) continue
            var most = 0f
            for (b in from.toInt().coerceAtLeast(1)..max(from.toInt().coerceAtLeast(1), to.toInt()).coerceAtMost(size / 2 - 1)) most = max(most, re[b] * re[b] + im[b] * im[b])
            bars[i] = max(bars[i], (10 * log10(most / (size / 4.0 * size / 4.0) + 1e-14)).toFloat())
        }
        return LiveView(bars.copyOf(), left, right, reading.lufs, reading.overs)
    }

    private fun db(level: Float) = if (level <= 0f) -120f else 20 * log10(level)
}

private const val BARS = 160
private const val LIVE_FLOOR = -90f

@Composable
private fun WholeSong(
    song: Song?,
    file: () -> Pair<FilePath, DesktopCueSheet.Segment?>?,
    positionMs: () -> Long,
    durationMs: () -> Long,
    onSeek: (Long) -> Unit,
) {
    val revision by DesktopSoundReport.revision.collectAsState()
    var onDisk by remember(song?.videoId) { mutableStateOf<Boolean?>(null) }
    var picture by remember(song?.videoId) { mutableStateOf<SoundPicture?>(null) }
    var spectrogram by remember(song?.videoId) { mutableStateOf<ImageBitmap?>(null) }
    var loudness by remember(song?.videoId) { mutableStateOf<Loudness?>(null) }
    LaunchedEffect(song?.videoId, revision) {
        if (song == null) return@LaunchedEffect
        // A song just chosen takes a moment to open.
        var found = file()
        repeat(20) { if (found == null) { delay(250); found = file() } }
        val (path, segment) = found ?: run { onDisk = false; return@LaunchedEffect }
        onDisk = true
        withContext(Dispatchers.IO) {
            DesktopSoundReport.request(path, segment, withPicture = true)
            loudness = DesktopSoundReport.loudness(path, segment)
            if (picture == null) DesktopSoundReport.picture(path, segment)?.let { found ->
                spectrogram = paint(found)
                picture = found
            }
        }
    }
    InfoCard("This song", "Measured from every sample of the file. Click the waveform to go there.") {
        when {
            song == null -> InfoRow("State", "Nothing is playing")
            onDisk == false -> InfoRow("State", "Only for music files and downloads on this PC, not for streams")
            picture == null && loudness == null -> InfoRow("State", "Measuring…")
        }
        picture?.let { sound ->
            Waveform(sound, positionMs, durationMs, onSeek)
            spectrogram?.let { image ->
                Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp).height(150.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black)) {
                    Image(image, "Spectrogram", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                    Text(DesktopStreamFormat.rateText(sound.sampleRate / 2), Modifier.padding(5.dp), Color.White.copy(alpha = 0.8f), fontSize = 9.sp)
                }
                Text(
                    "Time runs left to right, low sounds at the bottom, brighter is louder. A sharp ceiling can come from lossy coding, but also from " +
                        "the recording itself, so this cannot prove where a file came from.",
                    Modifier.padding(horizontal = 14.dp, vertical = 2.dp), DesktopSecondary, style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        loudness?.let {
            InfoRow("Loudness", it.lufs?.let { v -> "%.1f LUFS".format(v) } ?: "Silent")
            InfoRow("Loudness range", it.rangeLu?.let { v -> "%.1f LU".format(v) })
            InfoRow("Peak to loudness", it.peakToLoudness?.let { v -> "%.1f dB".format(v) })
            InfoRow("Highest sample", "%.2f dBFS".format(Loudness.db(it.samplePeak)))
            InfoRow("True peak", "%.2f dBTP".format(Loudness.db(it.truePeak)))
        }
    }
    if (loudness != null) Text(
        "Loudness is the whole song's average as broadcasters measure it (EBU R 128). The range is how far quiet and loud parts lie apart. " +
            "A small peak to loudness figure means strongly compressed music. True peak estimates what the DAC reaches between samples.",
        color = DesktopSecondary, style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun Waveform(sound: SoundPicture, positionMs: () -> Long, durationMs: () -> Long, onSeek: (Long) -> Unit) {
    val ink = PanelInk
    val seek by rememberUpdatedState(onSeek)
    val length by rememberUpdatedState(durationMs)
    Canvas(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp).height(72.dp)
            .semantics { contentDescription = "Waveform" }
            .pointerInput(Unit) { detectTapGestures { at -> length().takeIf { it > 0 }?.let { seek((it * (at.x / size.width).coerceIn(0f, 1f)).toLong()) } } },
    ) {
        val total = durationMs()
        val played = if (total > 0) size.width * positionMs() / total else 0f
        val step = 3.dp.toPx()
        var x = 0f
        while (x < size.width) {
            val from = (x / size.width * sound.peaks.size).toInt()
            val to = ((x + step) / size.width * sound.peaks.size).toInt().coerceIn(from + 1, sound.peaks.size)
            var most = 0
            for (i in from.coerceAtMost(sound.peaks.lastIndex) until to) most = max(most, sound.peaks[i].toInt() and 0xFF)
            val h = max(1.5f, size.height * most / 255f)
            drawRoundRect(
                ink.copy(alpha = if (x <= played) 0.95f else 0.3f), Offset(x, (size.height - h) / 2), Size(step * 0.62f, h),
                androidx.compose.ui.geometry.CornerRadius(step * 0.3f),
            )
            x += step
        }
    }
}

/** The levels as a picture: black, through blue and violet and orange, to near white. */
private fun paint(sound: SoundPicture): ImageBitmap {
    val rows = SoundPicture.ROWS
    val bytes = ByteArray(sound.columns * rows * 4)
    for (c in 0 until sound.columns) for (r in 0 until rows) {
        // The bottom fifth of the scale is below what any recording holds.
        val level = (((sound.levels[c * rows + r].toInt() and 0xFF) / 255f - 0.15f) / 0.85f).coerceIn(0f, 1f) * (HEAT.size - 1)
        val step = level.toInt().coerceAtMost(HEAT.size - 2)
        val part = level - step
        val at = ((rows - 1 - r) * sound.columns + c) * 4
        for (k in 0..2) bytes[at + k] = (HEAT[step][k] + (HEAT[step + 1][k] - HEAT[step][k]) * part).toInt().toByte()
        bytes[at + 3] = -1
    }
    val info = ImageInfo(sound.columns, rows, ColorType.RGBA_8888, ColorAlphaType.OPAQUE)
    return SkiaImage.makeRaster(info, bytes, sound.columns * 4).toComposeImageBitmap()
}

private val HEAT = arrayOf(
    intArrayOf(0, 0, 0), intArrayOf(18, 16, 70), intArrayOf(92, 24, 130), intArrayOf(190, 50, 100),
    intArrayOf(245, 130, 40), intArrayOf(252, 215, 110), intArrayOf(255, 252, 235),
)
