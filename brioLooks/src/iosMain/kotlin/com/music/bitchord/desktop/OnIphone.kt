@file:OptIn(ExperimentalForeignApi::class)

package com.music.bitchord.desktop

import androidx.compose.foundation.Image as Picture
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.locked
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.allocArrayOf
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.jetbrains.skia.Image
import org.jetbrains.skia.impl.Managed
import platform.AVFAudio.AVAudioPlayer
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.NSUserDefaults
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.posix.memcpy

// What the shared looks in brioLooks/common ask of the platform they stand on, answered for the iPhone and iPad.

/** The app's own settings, under names that start with brio_ as on Android. */
internal class DesktopPersistence {
    private val saved = NSUserDefaults.standardUserDefaults
    fun saved(key: String): String? = saved.stringForKey("brio_$key")
    fun string(key: String, default: String = ""): String = saved(key) ?: default
    fun saveString(key: String, value: String) = saved.setObject(value, "brio_$key")
}

/** Nothing measures the spectrum here yet, so what would show it stays still. Never made up. */
internal object DesktopSpectrum { @Suppress("UNUSED_PARAMETER") fun read(out: FloatArray): Boolean = false }

/** The knob turns Brio's own level: iOS lets no app set the phone's, that stays with its buttons. */
internal object DesktopPlayerHost { val volume = OwnVolume }
internal object OwnVolume {
    val level = MutableStateFlow(1f)
    var changed: (Float) -> Unit = {}
    fun set(to: Float) { level.value = to.coerceIn(0f, 1f); changed(level.value) }
}

internal object DesktopPlayerSettings { val perSongLyricsOffsets: StateFlow<Map<String, Int>> = MutableStateFlow(emptyMap()) }

/** Simpler drawing: on while the phone saves its battery. */
internal object DesktopAppearanceSettings {
    val saving = MutableStateFlow(false)
    val performanceMode: StateFlow<Boolean> = saving
}

internal suspend fun signatureCover(artwork: Any?, size: Int): Image? = cover(artwork, size)?.let(Image::makeFromBitmap)
internal suspend fun smallCover(url: String?, px: Int): ImageBitmap? = cover(url, px)?.asComposeImageBitmap()

private suspend fun cover(artwork: Any?, size: Int) = artwork?.let {
    val context = PlatformContext.INSTANCE
    val request = ((it as? ImageRequest)?.newBuilder() ?: ImageRequest.Builder(context).data(it)).size(size).build()
    (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
}

/** True while the machine's own panel stands open. */
internal var panelOpen by mutableStateOf(false)
    private set

/** There is no Back here; the panel has its own cross. */
@Suppress("UNUSED_PARAMETER")
@Composable
internal fun PanelCloses(open: Boolean, close: () -> Unit) = DisposableEffect(open) { panelOpen = open; onDispose { panelOpen = false } }

@Suppress("UNUSED_PARAMETER")
internal fun reelPointer(held: Boolean) = PointerIcon.Hand

/** A finger has nothing to rest on a key; what it says is read out by VoiceOver from the key itself. */
@Suppress("UNUSED_PARAMETER")
@Composable
internal fun KeyTip(text: String, shown: Boolean, modifier: Modifier, content: @Composable () -> Unit) = Box(modifier) { content() }

/** What is playing, for a machine's display; blank until the player knows. */
internal val formatOnDisplay = MutableStateFlow("")
@Composable
internal fun playingFormat(): String { val format by formatOnDisplay.collectAsState(); return format }

@Composable
internal fun PlayerByline(song: Song, style: TextStyle, color: Color, modifier: Modifier = Modifier) =
    Text(listOfNotNull(song.artist, song.albumName?.trim()?.ifEmpty { null }).filter { it.isNotEmpty() }.joinToString(" · "), modifier, color, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
internal fun WithPlayerLinks(content: @Composable () -> Unit) = content()

@Composable
internal fun DesktopArtwork(url: String?, modifier: Modifier = Modifier, px: Int = 800) =
    AsyncImage(url.artworkAt(px), null, modifier.background(Color(0xFF1B1A1D)), contentScale = ContentScale.Crop)

/** The cover at sixteen points a side, drawn as large as the room: soft by itself, with no blur to work out for each frame. */
@Composable
internal fun MachineRoom(cover: String?, modifier: Modifier) = Box(modifier.background(Color(0xFF17130F))) {
    val light by produceState<ImageBitmap?>(null, cover) { value = smallCover(cover, 16) }
    light?.let { Picture(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High) }
    Box(Modifier.fillMaxSize().background(Color(0x8C0C0A08)))
}

/** The format itself stands above the clocks; only the wait is left to say. */
@Suppress("UNUSED_PARAMETER")
@Composable
internal fun QualityLabel(song: Song, loading: Boolean) { if (loading) Text("Loading", color = LocalContentColor.current, fontSize = 12.sp) }

/** A picture that ships with the app, by its path; null when it is not there. */
internal fun signatureFile(path: String): ByteArray? = NSBundle.mainBundle.resourcePath?.let { NSData.dataWithContentsOfFile("$it/$path") }?.run {
    ByteArray(length.toInt()).also { out -> if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), bytes, length) } }
}

/** The machine's own noises, beside the music and never in it; off unless asked for. */
internal object DesktopHardwareSounds {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val clips = HashMap<HardwareSound, AVAudioPlayer>()
    private var clipLevel = -1

    fun play(sound: HardwareSound, machine: MachineSettings) {
        if (!machine.sounds) return
        scope.launch {
            locked(clips) {
                if (machine.soundLevel != clipLevel) { clips.clear(); clipLevel = machine.soundLevel }
                (clips[sound] ?: open(sound, clipLevel / 100f)?.also { clips[sound] = it })?.run { currentTime = 0.0; play() }
            }
        }
    }

    fun release() = locked(clips) { clips.clear() }

    @OptIn(BetaInteropApi::class)
    private fun open(sound: HardwareSound, level: Float): AVAudioPlayer? {
        val wav = wav(HardwareNoises.synthesize(sound, level), HardwareNoises.RATE.toInt())
        val data = memScoped { NSData.create(bytes = allocArrayOf(wav), length = wav.size.toULong()) }
        return AVAudioPlayer(data = data, error = null)
    }

    /** Mono 16-bit samples as a sound file. */
    private fun wav(samples: ShortArray, rate: Int): ByteArray {
        val out = ArrayList<Byte>(44 + samples.size * 2)
        fun put(text: String) { text.forEach { out += it.code.toByte() } }
        fun put(value: Int, bytes: Int) = repeat(bytes) { out += (value shr (8 * it)).toByte() }
        put("RIFF"); put(36 + samples.size * 2, 4); put("WAVEfmt "); put(16, 4); put(1, 2); put(1, 2)
        put(rate, 4); put(rate * 2, 4); put(2, 2); put(16, 2); put("data"); put(samples.size * 2, 4)
        samples.forEach { put(it.toInt(), 2) }
        return out.toByteArray()
    }
}

/** Skia's own things are closed by hand here too, but Apple's build of it does not call them AutoCloseable. */
internal inline fun <T : Managed, R> T.use(block: (T) -> R): R = try { block(this) } finally { close() }
