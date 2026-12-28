package com.music.bitchord.looks

import com.music.bitchord.ui.player.PlayerLinks
import com.music.bitchord.data.settings.LastPlayerScreen
import com.music.bitchord.desktop.MachineLook
import com.music.bitchord.desktop.playerLinks
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Box
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.PowerManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.music.bitchord.desktop.DisplayMode
import com.music.bitchord.desktop.HardwareDevice
import com.music.bitchord.desktop.playsCassette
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
import com.music.bitchord.ui.components.LocalMotionPace
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.components.MotionPace
import com.music.bitchord.ui.components.countScreenFrames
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
    fun start(context: Context, saved: SharedPreferences, host: BrioHost, outputTaken: () -> Boolean) {
        val app = context.applicationContext
        Android.app = app
        Android.saved = saved
        signatureOnly(DesktopPersistence()::saved, DesktopPersistence()::saveString)
        Android.outputTaken = outputTaken
        brioHost = host
        LyricFaces.assets = app.assets
        countScreenFrames = true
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
        signatureOnly(read, DesktopPersistence()::saveString)
        DesktopAppearanceSettings.reload(); com.music.bitchord.desktop.refined.StudioAppearance.reload()
        DesktopAnalogSkins.run {
            setCassette(parse(read("cassette_skin"), CassetteSkin.SIGNATURE)); setReel(parse(read("reel_skin"), ReelSkin.SIGNATURE))
            setFinish(parse(read("signature_finish"), SignatureFinish.PLATINUM)); setRecord(parse(read("record_skin"), RecordSkin.SIGNATURE))
        }
        HardwareDevice.entries.forEach { DesktopHardwareMode.setMachine(it, MachineSettings.load(it, read)) }
        DesktopHardwareMode.setBoombox(read("hardware_boombox") == "on")
        DesktopLyricsLooks.set(LyricsLooks.load(read))
        DesktopNowPlayingStyle.set(savedPlayerStyle(read), PosterEdge.load(read))
        pickedMachine.value = HardwareDevice.entries.firstOrNull { it.name == read(KEY_MACHINE) }
        val scene = Atmosphere.read(read("atmosphere_scene").orEmpty()) ?: AtmosphereScene()
        AtmospherePresets.choose(read("atmosphere_preset").orEmpty())
        Atmosphere.change { scene }
    }

    fun trim() = DesktopHardwareSounds.release()
}

/** The look as the PC has it, and for Modern what it is on a screen that is held upright too. */
internal fun DesktopPlayerStyle.lookOnScreen() = lookFor(null).let { it.copy(uprightHeroArt = it.landscapeHeroArt == true) }

/**
 * Android has the Signature machines alone; the drawn ones are the PC's. Whatever was chosen before, or comes out of a
 * backup, becomes the Signature of the same machine, before anything reads it. Finishes, glass, speed and sounds stay.
 */
internal fun signatureOnly(read: (String) -> String?, write: (String, String) -> Unit) {
    val machines = HardwareDevice.entries.map { "machine_${it.name}_look" to MachineLook.SIGNATURE.name }
    val skins = listOf("cassette_skin" to CassetteSkin.SIGNATURE.name, "reel_skin" to ReelSkin.SIGNATURE.name, "record_skin" to RecordSkin.SIGNATURE.name)
    (machines + skins).forEach { (key, signature) -> if (read(key) != signature) write(key, signature) }
}

@Composable
fun brioPlayerChosen(): Boolean = DesktopNowPlayingStyle.style.collectAsState().value != DesktopPlayerStyle.CLASSIC

/** The layout the player takes for Brio's own player, or [own] while the app's layouts are used. */
@Composable
fun brioLayout(own: NowPlayingLayout): NowPlayingLayout {
    val style by DesktopNowPlayingStyle.style.collectAsState()
    val record by DesktopAnalogSkins.record.collectAsState()
    return if (style == DesktopPlayerStyle.CLASSIC) own else style.layoutWith(record)
}

/**
 * The app's player in Brio's looks, or what fills the screen in its stead; over either, the quick controls. [links] are where
 * the names on a machine lead, and [onStudio] opens all of Brio Studio.
 */
@Composable
fun BrioPlayer(playback: BrioPlayback, links: PlayerLinks, onStudio: () -> Unit, player: @Composable () -> Unit) {
    val shown by stage.collectAsState()
    DisposableEffect(links) { playerLinks.value = links; onDispose { playerLinks.value = null } }
    DisposableEffect(Unit) { onDispose { stage.value = Stage.OFF; quick.value = false } }
    val own = chosenPlayer()
    LaunchedEffect(Unit) {
        // Only as the player opens: the cross on a machine still leads to the player itself.
        val device = DesktopHardwareMode.machineFor(own, DesktopHardwareMode.boombox.value) ?: return@LaunchedEffect
        if (stage.value == Stage.OFF && DesktopHardwareMode.modes.value[own] == DisplayMode.HARDWARE) { chooseMachine(device); stage.value = Stage.MACHINE }
    }
    BrioDressed {
        Box(Modifier.fillMaxSize()) {
            if (shown == Stage.OFF) {
                player()
                // Beside the grip at the top, where no player has anything of its own; the lyrics page has the small cover there, so on it the other corner.
                val page by PlayerPlatform.host.settings.lastPlayerScreen.collectAsState()
                QuickMark(Modifier.align(if (page == LastPlayerScreen.LYRICS) Alignment.TopEnd else Alignment.TopStart).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(horizontal = 8.dp))
            } else BrioStage(playback, shown) { stage.value = Stage.OFF }
            QuickControls(playback, onStudio)
        }
    }
}

/**
 * How often moving things are drawn: about sixty times a second whatever the screen could do, thirty while the battery is
 * saved, a drifting backdrop half as often. The card on Home that would drift for ever comes to rest after a while.
 */
@Composable
fun brioPace(): MotionPace {
    val saving by DesktopAppearanceSettings.saving.collectAsState()
    return if (saving) SLOW else FULL
}

private val FULL = MotionPace.of(60, 60, decorRestMs = 8_000).copy(machineNanos = 16_666_666L)
private val SLOW = MotionPace.of(60, 30, decorRestMs = 8_000)

@Composable
internal fun BrioDressed(content: @Composable () -> Unit) {
    val still by PlayerPlatform.host.settings.reduceAnimation.collectAsState()
    val style by DesktopNowPlayingStyle.style.collectAsState()
    val record by DesktopAnalogSkins.record.collectAsState()
    val spot = chosenPlayer().name
    val words = DesktopLyricsLooks.looks.collectAsState().value.withAppEffect().of(spot)
    CompositionLocalProvider(
        LocalMotionPace provides brioPace(),
        LocalReduceMotion provides still,
        LocalLyricPresentation provides remember(words) { words.presentation() },
        LocalPlayerLookOverride provides remember(style, record) { if (style == DesktopPlayerStyle.CLASSIC) null else style.lookOnScreen() },
        content = content,
    )
}

private const val KEY_MACHINE = "machine_on_stage"
private val pickedMachine by lazy { MutableStateFlow(HardwareDevice.entries.firstOrNull { it.name == DesktopPersistence().saved(KEY_MACHINE) }) }

/** The machine that was picked, or else the one of the chosen player; the turntable where it has none. */
@Composable
internal fun machineOnStage(): HardwareDevice {
    val picked by pickedMachine.collectAsState()
    val boombox by DesktopHardwareMode.boombox.collectAsState()
    return picked ?: DesktopHardwareMode.machineFor(chosenPlayer(), boombox) ?: HardwareDevice.TURNTABLE
}

internal fun chooseMachine(device: HardwareDevice) {
    DesktopPersistence().saveString(KEY_MACHINE, device.name)
    // Deck or boombox is the cassette player's own choice, as on the PC: it opens as the one picked last.
    if (device.playsCassette) DesktopHardwareMode.setBoombox(device == HardwareDevice.BOOMBOX)
    pickedMachine.value = device
}
