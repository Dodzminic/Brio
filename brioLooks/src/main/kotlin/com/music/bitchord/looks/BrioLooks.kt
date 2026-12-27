package com.music.bitchord.looks

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.PowerManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.NowPlayingLayout
import com.music.bitchord.desktop.Android
import com.music.bitchord.desktop.CassetteSkin
import com.music.bitchord.desktop.DesktopAnalogSkins
import com.music.bitchord.desktop.DesktopAppearanceSettings
import com.music.bitchord.desktop.DesktopBassMeter
import com.music.bitchord.desktop.DesktopHardwareMode
import com.music.bitchord.desktop.DesktopHardwareSounds
import com.music.bitchord.desktop.DesktopLyricsLooks
import com.music.bitchord.desktop.DesktopNowPlayingStyle
import com.music.bitchord.desktop.DesktopPersistence
import com.music.bitchord.desktop.DesktopPlayerStyle
import com.music.bitchord.desktop.DesktopVuMeter
import com.music.bitchord.desktop.HardwareDevice
import com.music.bitchord.desktop.LyricsLooks
import com.music.bitchord.desktop.MachineSettings
import com.music.bitchord.desktop.PosterEdge
import com.music.bitchord.desktop.RecordSkin
import com.music.bitchord.desktop.ReelSkin
import com.music.bitchord.desktop.SignatureFinish
import com.music.bitchord.desktop.atmosphere.Atmosphere
import com.music.bitchord.desktop.atmosphere.AtmospherePresets
import com.music.bitchord.desktop.atmosphere.AtmosphereScene
import com.music.bitchord.desktop.atmosphere.LyricFaces
import com.music.bitchord.desktop.formatLine
import com.music.bitchord.desktop.formatOnDisplay
import com.music.bitchord.desktop.presentation
import com.music.bitchord.desktop.savedPlayerStyle
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.ui.components.LocalMotionPace
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.components.MotionPace
import com.music.bitchord.ui.player.LocalLyricPresentation
import com.music.bitchord.ui.player.LocalPlayerLookOverride
import com.music.bitchord.ui.player.PlayerPlatform
import kotlinx.coroutines.flow.MutableStateFlow

/** What fills the player instead of the player: one of the machines, or Atmosphere. */
internal enum class Stage { OFF, MACHINE, ATMOSPHERE }
internal val stage = MutableStateFlow(Stage.OFF)

/** Everything the app needs to know of Brio's own looks. They only draw: nothing here touches what is heard. */
object BrioLooks {
    /**
     * Once, before the first screen. [saved] is the app's own settings file, so a backup carries the looks along;
     * [outputTaken] says when the output belongs to the music alone, and a machine's noises stay silent.
     */
    fun start(context: Context, saved: SharedPreferences, outputTaken: () -> Boolean) {
        val app = context.applicationContext
        Android.app = app
        Android.saved = saved
        Android.outputTaken = outputTaken
        LyricFaces.assets = app.assets
        val power = app.getSystemService(PowerManager::class.java)
        fun look() { DesktopAppearanceSettings.saving.value = power?.isPowerSaveMode == true }
        look()
        // Sent by the system alone.
        app.registerReceiver(object : BroadcastReceiver() { override fun onReceive(context: Context, intent: Intent) = look() }, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
    }

    /** Each block on its way to the speakers, on the thread that plays it. Read only, and left at once while no needle or cone is shown. */
    fun hear(samples: FloatArray, count: Int, channels: Int, sampleRate: Int) {
        DesktopVuMeter.feed(samples, count, channels)
        DesktopBassMeter.feed(samples, count, channels, sampleRate)
    }

    /** What the decoder says is playing, for a machine's display. */
    fun display(codec: String?, sampleRateHz: Int?, channels: Int?) { formatOnDisplay.value = formatLine(codec, sampleRateHz, channels) }

    /** One of the app's own layouts was chosen: Brio's player makes room. */
    fun standard() = DesktopNowPlayingStyle.set(DesktopPlayerStyle.CLASSIC, DesktopNowPlayingStyle.posterEdge.value)

    /** A backup was put back: what it holds is shown at once. */
    fun reload() {
        if (!Android.ready) return
        val read = DesktopPersistence()::saved
        DesktopAnalogSkins.run {
            setCassette(parse(read("cassette_skin"), CassetteSkin.TRANSPARENT)); setReel(parse(read("reel_skin"), ReelSkin.CLEAR))
            setFinish(parse(read("signature_finish"), SignatureFinish.PLATINUM)); setRecord(parse(read("record_skin"), RecordSkin.ORIGINAL))
        }
        HardwareDevice.entries.forEach { DesktopHardwareMode.setMachine(it, MachineSettings.load(it, read)) }
        DesktopHardwareMode.setBoombox(read("hardware_boombox") == "on")
        DesktopLyricsLooks.set(LyricsLooks.load(read))
        DesktopNowPlayingStyle.set(savedPlayerStyle(read), PosterEdge.load(read))
        val scene = Atmosphere.read(read("atmosphere_scene").orEmpty()) ?: AtmosphereScene()
        AtmospherePresets.choose(read("atmosphere_preset").orEmpty())
        Atmosphere.change { scene }
    }

    fun trim() = DesktopHardwareSounds.release()
}

/** What plays and what drives it, as the app's player has it. The repeat modes are Media3's: 0 off, 1 one, 2 all. */
class BrioPlayback(
    val song: Song,
    val queue: List<Song>,
    val queueIndex: Int,
    val isPlaying: Boolean,
    val isLoading: Boolean,
    val position: PlaybackPosition,
    val durationMs: Long,
    val liked: Boolean,
    val shuffle: Boolean,
    val repeatMode: Int,
    val hasPrevious: Boolean,
    val hasNext: Boolean,
    val lyrics: List<LyricLine>?,
    val lyricsUnavailable: Boolean,
    val onPlayPause: () -> Unit,
    val onPrevious: () -> Unit,
    val onNext: () -> Unit,
    val onSeek: (Long) -> Unit,
    val onToggleLike: () -> Unit,
    val onToggleShuffle: () -> Unit,
    val onSetRepeat: (Int) -> Unit,
    val onJumpTo: (Int) -> Unit,
    val onOpenMenu: () -> Unit,
)

@Composable
fun brioPlayerChosen(): Boolean = DesktopNowPlayingStyle.style.collectAsState().value != DesktopPlayerStyle.CLASSIC

/** The layout the player takes for Brio's own player, or [own] while the app's layouts are used. */
@Composable
fun brioLayout(own: NowPlayingLayout): NowPlayingLayout {
    val style by DesktopNowPlayingStyle.style.collectAsState()
    val record by DesktopAnalogSkins.record.collectAsState()
    return if (style == DesktopPlayerStyle.CLASSIC) own else style.layoutWith(record)
}

/** The app's player in Brio's looks, or what fills the screen in its stead. */
@Composable
fun BrioPlayer(playback: BrioPlayback, player: @Composable () -> Unit) {
    val shown by stage.collectAsState()
    DisposableEffect(Unit) { onDispose { stage.value = Stage.OFF } }
    BrioDressed { if (shown == Stage.OFF) player() else BrioStage(playback, shown) { stage.value = Stage.OFF } }
}

/**
 * How often moving things are drawn: sixty times a second whatever the screen could do, thirty while the battery is
 * saved, a drifting backdrop half as often. The card on Home that would drift for ever comes to rest after a while.
 */
@Composable
fun brioPace(): MotionPace {
    val saving by DesktopAppearanceSettings.saving.collectAsState()
    val view = LocalView.current
    return remember(saving, view) { MotionPace.of(view.display?.refreshRate?.toInt() ?: 60, if (saving) 30 else 60, decorRestMs = 8_000) }
}

@Composable
internal fun BrioDressed(content: @Composable () -> Unit) {
    val still by PlayerPlatform.host.settings.reduceAnimation.collectAsState()
    val style by DesktopNowPlayingStyle.style.collectAsState()
    val record by DesktopAnalogSkins.record.collectAsState()
    val words = DesktopLyricsLooks.looks.collectAsState().value.everywhere
    CompositionLocalProvider(
        LocalMotionPace provides brioPace(),
        LocalReduceMotion provides still,
        // Not asked for, the app shows its lyrics as it always has.
        LocalLyricPresentation provides remember(words) { if (words.lyrical) words.presentation() else null },
        LocalPlayerLookOverride provides remember(style, record) { if (style == DesktopPlayerStyle.CLASSIC) null else style.lookFor(null, record = record) },
        content = content,
    )
}

/** The machine of the chosen player; the turntable where none is chosen. */
internal fun machineOnStage() = DesktopHardwareMode.machineFor(DesktopNowPlayingStyle.style.value, DesktopHardwareMode.boombox.value) ?: HardwareDevice.TURNTABLE
