package com.music.bitchord.desktop

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.refined.LocalBrioTokens
import com.music.bitchord.desktop.refined.NameAsked
import com.music.bitchord.desktop.refined.StudioChoices
import com.music.bitchord.desktop.refined.StudioNote
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.ui.player.ArtworkMeshBackdrop
import com.music.bitchord.ui.player.PlaybackQualityLabel
import com.music.bitchord.ui.player.LocalPlayerLinks
import com.music.bitchord.ui.player.PlayerLinks
import com.music.bitchord.ui.player.PlayerPlatform
import com.music.bitchord.ui.player.SongByline
import com.music.bitchord.ui.player.SystemVolume
import com.music.bitchord.ui.player.rememberArtworkMesh
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.jetbrains.skia.Image

// What the shared looks in brioLooks/common ask of the platform they stand on, answered for Android. The PC's answers
// are in the desktop module, under the same names.

/** Set once, before anything of Brio's own is shown. */
internal object Android {
    lateinit var app: Context
    lateinit var saved: SharedPreferences
    val ready get() = ::saved.isInitialized
    /** True while a USB output plays the music untouched: it belongs to the music alone. */
    @Volatile var outputTaken: () -> Boolean = { false }
}

/** The app's own settings file, so a backup carries Brio's looks too. Their names start with brio_, to meet none of the app's. */
internal class DesktopPersistence {
    fun saved(key: String): String? = runCatching { Android.saved.getString("brio_$key", null) }.getOrNull()
    fun string(key: String, default: String = ""): String = saved(key) ?: default
    fun saveString(key: String, value: String) = Android.saved.edit().putString("brio_$key", value).apply()
    fun boolean(key: String, default: Boolean): Boolean = saved(key)?.toBooleanStrictOrNull() ?: default
    fun saveBoolean(key: String, value: Boolean) = saveString(key, value.toString())
}

/** What is measured of the music that is playing. Silent, never made up, while nothing can be read. */
internal object DesktopSpectrum { fun read(out: FloatArray): Boolean = PlayerPlatform.host.readVisualizerSpectrum(out) }

internal object DesktopPlayerHost { val volume: SystemVolume get() = PlayerPlatform.host.volume }
internal object DesktopPlayerSettings { val perSongLyricsOffsets get() = PlayerPlatform.host.settings.perSongLyricsOffsets }

/** Simpler drawing: on while Android saves the battery. */
internal object DesktopAppearanceSettings {
    val saving = MutableStateFlow(false)
    val performanceMode: StateFlow<Boolean> = saving
    const val KEY_LOOK = "app_look"
    private val chosen by lazy { MutableStateFlow(DesktopLook.saved(DesktopPersistence())) }
    val look: StateFlow<DesktopLook> get() = chosen
    fun setLook(value: DesktopLook) { DesktopPersistence().saveString(KEY_LOOK, value.name); chosen.value = value }
    fun reload() { chosen.value = DesktopLook.saved(DesktopPersistence()) }
}

internal suspend fun signatureCover(artwork: Any?, size: Int): Image? = cover(artwork, size)?.let(Image::makeFromBitmap)
internal suspend fun smallCover(url: String?, px: Int): ImageBitmap? = cover(url, px)?.asImageBitmap()

private suspend fun cover(artwork: Any?, size: Int) =
    ((artwork as? ImageRequest)?.newBuilder(Android.app) ?: artwork?.let { ImageRequest.Builder(Android.app).data(it) })?.let { request ->
        (SingletonImageLoader.get(Android.app).execute(request.size(size).allowHardware(false).build()) as? SuccessResult)?.image?.toBitmap()
    }

/** True while the machine's own panel stands open. */
internal var panelOpen by mutableStateOf(false)
    private set

/** Back puts the panel away first, and only then the machine. */
@Composable
internal fun PanelCloses(open: Boolean, close: () -> Unit) {
    BackHandler(open, close)
    DisposableEffect(open) { panelOpen = open; onDispose { panelOpen = false } }
}

@Suppress("UNUSED_PARAMETER")
internal fun reelPointer(held: Boolean) = PointerIcon.Hand

/** A finger has nothing to rest on a key; what it says is read out by TalkBack from the key itself. */
@Suppress("UNUSED_PARAMETER")
@Composable
internal fun KeyTip(text: String, shown: Boolean, modifier: Modifier, content: @Composable () -> Unit) = Box(modifier) { content() }

/** What is playing, for a machine's display; blank until the player knows. */
internal val formatOnDisplay = MutableStateFlow("")
@Composable
internal fun playingFormat(): String { val format by formatOnDisplay.collectAsState(); return format }

@Composable
internal fun PlayerByline(song: Song, style: TextStyle, color: Color, modifier: Modifier = Modifier) =
    SongByline(song, style, color, { _, _ -> }, modifier, enabled = false)

/** Where the names on a machine and in a scene lead; given by the player that is open, and nothing in a preview. */
internal val playerLinks = MutableStateFlow<PlayerLinks?>(null)
@Composable
internal fun WithPlayerLinks(content: @Composable () -> Unit) = CompositionLocalProvider(LocalPlayerLinks provides playerLinks.collectAsState().value, content = content)

@Composable
internal fun DesktopArtwork(url: String?, modifier: Modifier = Modifier, px: Int = 800) =
    AsyncImage(url.artworkAt(px), null, modifier.background(Color(0xFF1B1A1D)), contentScale = ContentScale.Crop)

/** The machine's own noises, beside the music and never in it: a sound of the system's own kind, off unless asked for. */
internal object DesktopHardwareSounds {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val clips = ConcurrentHashMap<HardwareSound, AudioTrack>()
    private var clipLevel = -1

    fun play(sound: HardwareSound, machine: MachineSettings) {
        if (!machine.sounds || Android.outputTaken()) return
        scope.launch {
            synchronized(clips) {
                runCatching {
                    if (machine.soundLevel != clipLevel) { release(); clipLevel = machine.soundLevel }
                    val clip = clips.getOrPut(sound) { open(sound, clipLevel / 100f) }
                    if (clip.playState != AudioTrack.PLAYSTATE_STOPPED) clip.stop()
                    clip.reloadStaticData()
                    clip.play()
                }.onFailure { clips.remove(sound)?.release() }
            }
        }
    }

    fun release() = synchronized(clips) { clips.values.forEach { runCatching { it.release() } }; clips.clear() }

    private fun open(sound: HardwareSound, level: Float): AudioTrack {
        val samples = HardwareNoises.synthesize(sound, level)
        return AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(HardwareNoises.RATE.toInt()).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(samples.size * 2).build().apply { write(samples, 0, samples.size) }
    }
}

/** A picture that ships with the app, by its path; null when it is not there. */
internal fun signatureFile(path: String): ByteArray? = SignatureGeometry.javaClass.getResourceAsStream("/$path")?.use { it.readBytes() }

/** The room behind a machine, in the cover's own colors. */
@Composable
internal fun MachineRoom(cover: String?, modifier: Modifier) = ArtworkMeshBackdrop(rememberArtworkMesh(cover), modifier)

/** The player's own quality badge, on a machine's display. */
@Composable
internal fun QualityLabel(song: Song, loading: Boolean) = PlaybackQualityLabel(song, loading)

internal object DesktopTrackLog { fun log(line: String) { android.util.Log.i("Brio", line) } }

@Composable
internal fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) = NameAsked(title, initial, onDismiss, onSave)

internal val DesktopSecondary: Color @Composable get() = LocalBrioTokens.current.textDim
internal val PanelInk: Color @Composable get() = LocalBrioTokens.current.text

/** A name above its control, so the choices have the whole width. */
@Composable
internal fun SettingRow(label: String, blurb: String? = null, control: @Composable () -> Unit) = Column(Modifier.padding(vertical = 6.dp)) {
    Text(label, color = LocalBrioTokens.current.text, style = MaterialTheme.typography.bodyMedium)
    control()
    if (blurb != null) StudioNote(blurb)
}

@Suppress("UNUSED_PARAMETER")
@Composable
internal fun <T> Choice(options: List<T>, chosen: T, label: (T) -> String, fitted: Boolean = false, onChoose: (T) -> Unit) = StudioChoices(options, chosen, label, onChoose)

/** What is written on something bright, as a stage's icon is. */
internal val PanelPaper: Color @Composable get() = LocalBrioTokens.current.ground

/** Android draws these panels dark, where a meaning's own color is bright enough. */
internal fun Color.onPanel(): Color = this
