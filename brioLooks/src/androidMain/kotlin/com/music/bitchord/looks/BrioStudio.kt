package com.music.bitchord.looks

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.CassetteSkin
import com.music.bitchord.desktop.CoverGlass
import com.music.bitchord.desktop.DesktopAnalogSkins
import com.music.bitchord.desktop.DesktopAppearanceSettings
import com.music.bitchord.desktop.DesktopHardwareMode
import com.music.bitchord.desktop.DesktopLyricsLooks
import com.music.bitchord.desktop.DesktopPlayerStyle
import com.music.bitchord.desktop.DisplayMode
import com.music.bitchord.desktop.HardwareDevice
import com.music.bitchord.desktop.HardwareSpeed
import com.music.bitchord.desktop.LyricsPreview
import com.music.bitchord.desktop.LyricsScope
import com.music.bitchord.desktop.LyricsSettings
import com.music.bitchord.desktop.MachineFinish
import com.music.bitchord.desktop.MachineLook
import com.music.bitchord.desktop.MachineSettings
import com.music.bitchord.desktop.RecordSkin
import com.music.bitchord.desktop.ReelSkin
import com.music.bitchord.desktop.SignatureFinish
import com.music.bitchord.desktop.SpeakerGrille
import com.music.bitchord.desktop.atmosphere.Atmosphere
import com.music.bitchord.desktop.atmosphere.AtmosphereColors
import com.music.bitchord.desktop.atmosphere.AtmospherePresets
import com.music.bitchord.desktop.atmosphere.AtmosphereSettings
import com.music.bitchord.desktop.atmosphere.FactoryScene
import com.music.bitchord.desktop.playsCassette
import com.music.bitchord.desktop.refined.BrioButton
import com.music.bitchord.desktop.refined.BrioIconButton
import com.music.bitchord.desktop.refined.BrioTabs
import com.music.bitchord.desktop.refined.LocalBrioTokens
import com.music.bitchord.desktop.refined.StudioAppearance
import com.music.bitchord.desktop.refined.StudioChoices
import com.music.bitchord.desktop.refined.StudioGroup
import com.music.bitchord.desktop.refined.StudioLevel
import com.music.bitchord.desktop.refined.StudioNote
import com.music.bitchord.desktop.refined.StudioSwitch
import com.music.bitchord.ui.player.NowPlayingStylePreview
import com.music.bitchord.ui.rememberIsForeground
import kotlin.math.roundToInt

/** The rooms of Brio Studio. */
enum class StudioRoom(internal val title: Int?) {
    PLAYERS(R.string.brio_players), MACHINES(R.string.brio_machines), ATMOSPHERE(null), LYRICS(R.string.brio_lyrics), SOUND(R.string.brio_sound), APPEARANCE(R.string.brio_appearance)
}

/**
 * Everything that can be set about how Brio looks while it plays, with a picture of it beside the settings. What is moved
 * here holds at once, in the same settings the players read. [onOpen] is given where there is a player to fill, and is
 * called once something fills it.
 */
@Composable
fun BrioStudio(cover: String?, onClose: () -> Unit, onOpen: (() -> Unit)? = null, first: StudioRoom = StudioRoom.PLAYERS, light: Boolean = MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
    var room by rememberSaveable { mutableStateOf(first) }
    BackHandler(onBack = onClose)
    BrioDress(light) {
        BrioDressed {
            BoxWithConstraints(Modifier.fillMaxSize().background(LocalBrioTokens.current.ground).ownLight().windowInsetsPadding(WindowInsets.safeDrawing)) {
                // Beside each other where there is width for both; a phone on its side counts, for want of height.
                val beside = maxWidth >= 840.dp || maxWidth > maxHeight && maxWidth >= 560.dp
                val low = maxHeight < 480.dp
                val desk = Desk(beside, maxWidth, maxHeight)
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 16.dp, top = if (low) 0.dp else 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        BrioIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.brio_close), onClose)
                        Text("Brio Studio", Modifier.padding(start = 4.dp, end = 20.dp).semantics { heading() }, style = if (low) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        if (beside) Rooms(room, Modifier.weight(1f)) { room = it }
                    }
                    if (!beside) Rooms(room, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { room = it }
                    Room(desk, room, cover, onOpen) { room = it }
                }
            }
        }
    }
}

/** Brio Studio stands in the same light as the pages, so what is set of it shows all around. */
@Composable
private fun Modifier.ownLight(): Modifier {
    val look by DesktopAppearanceSettings.look.collectAsState()
    val style by StudioAppearance.style(look).collectAsState()
    return pageLight(look, style, LocalBrioTokens.current)
}

@Composable
internal fun Room(desk: Desk, room: StudioRoom, cover: String?, onOpen: (() -> Unit)?, onRoom: (StudioRoom) -> Unit) = androidx.compose.runtime.key(room) {
    when (room) {
        StudioRoom.PLAYERS -> Players(desk, cover) { onRoom(StudioRoom.MACHINES) }
        StudioRoom.MACHINES -> Machines(desk, cover, onOpen)
        StudioRoom.ATMOSPHERE -> Scenes(desk, cover, onOpen)
        StudioRoom.LYRICS -> Words(desk, cover)
        StudioRoom.SOUND -> Box(Modifier.fillMaxSize(), Alignment.TopCenter) { Box(Modifier.widthIn(max = 760.dp)) { brioHost?.Sound() } }
        StudioRoom.APPEARANCE -> Appearance(desk, cover)
    }
}

@Composable
internal fun Rooms(room: StudioRoom, modifier: Modifier, onRoom: (StudioRoom) -> Unit) = BrioTabs(StudioRoom.entries.map { room -> room.title?.let { stringResource(it) } ?: "Atmosphere" }, room.ordinal, { onRoom(StudioRoom.entries[it]) }, modifier)

/** The room there is, and whether what is set needs a picture of itself; over an open player it does not. */
internal class Desk(val beside: Boolean, val width: Dp, val height: Dp, val pictured: Boolean = true)

/** The picture and what it is set by: beside each other, or the picture above and always in sight. */
@Composable
internal fun Desk.Lay(picture: @Composable BoxScope.() -> Unit, scrolls: Boolean = true, share: Float = 0.38f, body: @Composable ColumnScope.() -> Unit) {
    val scroll = if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier
    if (beside) Row(Modifier.fillMaxSize().padding(start = 20.dp, end = 12.dp, top = 6.dp), Arrangement.spacedBy(20.dp)) {
        Box(Modifier.weight(1.15f).fillMaxHeight().padding(bottom = 16.dp), Alignment.Center, content = picture)
        Column(Modifier.weight(1f).widthIn(max = 560.dp).fillMaxHeight().then(scroll).padding(end = 8.dp, bottom = 20.dp), content = body)
    } else Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        if (pictured) Box(Modifier.fillMaxWidth().heightIn(max = height * share).padding(top = 6.dp, bottom = 12.dp), Alignment.Center, content = picture)
        Column(Modifier.fillMaxWidth().weight(1f).then(scroll).padding(bottom = 20.dp), content = body)
    }
}

/** Pictures to choose from: one row under the finger on a phone, all at once where there is room. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Desk.Gallery(at: Int, width: Dp = 116.dp, content: @Composable () -> Unit) =
    if (beside) FlowRow(Modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Arrangement.spacedBy(8.dp)) { content() } else CardRow(at, width, content)

// ── Players

@Composable
private fun Players(desk: Desk, cover: String?, onMachines: () -> Unit) {
    val chosen = chosenPlayer()
    val cassette by DesktopAnalogSkins.cassette.collectAsState()
    val finish by DesktopAnalogSkins.finish.collectAsState()
    val reel by DesktopAnalogSkins.reel.collectAsState()
    val record by DesktopAnalogSkins.record.collectAsState()
    desk.Lay({
        // Drawn at the size of the screen it will fill, and brought down whole.
        val upright = desk.height > desk.width
        val shape = desk.width / desk.height
        NowPlayingStylePreview(
            chosen.layoutWith(record), cover, Modifier.then(if (desk.beside && shape > 1f) Modifier.fillMaxWidth() else Modifier.fillMaxHeight()).aspectRatio(shape), title = chosen.label,
            look = remember(chosen, record) { if (chosen.own != null) null else chosen.lookFor(null, record = record) },
            stageWidth = desk.width, stageHeight = desk.height, landscape = !upright,
        )
    }) {
        desk.Gallery(chosen.ordinal) { DesktopPlayerStyle.entries.forEach { style -> PictureCard(style.label, style == chosen, { choosePlayer(style) }) { StylePicture(style, cover, record = record) } } }
        StudioNote(chosen.blurb)
        Spacer(Modifier.height(10.dp))
        when (chosen) {
            DesktopPlayerStyle.CASSETTE -> {
                StudioGroup("Cassette") {
                    CardRow(cassette.ordinal) { CassetteSkin.entries.forEach { skin -> PictureCard(skin.label, skin == cassette, { DesktopAnalogSkins.setCassette(skin) }) { StylePicture(chosen, cover, cassette = skin) } } }
                    StudioNote(cassette.blurb)
                }
                if (cassette == CassetteSkin.SIGNATURE) StudioGroup("Cassette finish") {
                    CardRow(finish.ordinal) { SignatureFinish.entries.forEach { one -> PictureCard(one.label, one == finish, { DesktopAnalogSkins.setFinish(one) }) { StylePicture(chosen, cover, cassette = CassetteSkin.SIGNATURE, finish = one) } } }
                }
            }
            DesktopPlayerStyle.REEL_TO_REEL -> StudioGroup("Reels") {
                CardRow(reel.ordinal) { ReelSkin.entries.forEach { skin -> PictureCard(skin.label, skin == reel, { DesktopAnalogSkins.setReel(skin) }) { StylePicture(chosen, cover, reel = skin) } } }
                StudioNote(reel.blurb)
            }
            DesktopPlayerStyle.TURNTABLE -> StudioGroup("Record") {
                CardRow { RecordSkin.entries.forEach { skin -> PictureCard(skin.label, skin == record, { DesktopAnalogSkins.setRecord(skin) }) { StylePicture(chosen, cover, record = skin) } } }
                StudioNote(record.blurb)
            }
            else -> chosen.own?.let { brioHost?.LayoutSettings(it, cover) }
        }
        DesktopHardwareMode.machineFor(chosen, DesktopHardwareMode.boombox.collectAsState().value)?.let { device ->
            val modes by DesktopHardwareMode.modes.collectAsState()
            StudioGroup("Whole machine") {
                StudioSwitch("Open as the whole machine", "This player fills the screen as a ${device.title.lowercase()} each time it is opened", modes[chosen] == DisplayMode.HARDWARE) { DesktopHardwareMode.setMode(chosen, if (it) DisplayMode.HARDWARE else DisplayMode.STANDARD) }
                BrioButton("Its design and mechanism", onMachines)
            }
        }
    }
}

// ── Machines

private val HardwareDevice.title get() = when (this) {
    HardwareDevice.CASSETTE -> "Cassette Deck"
    HardwareDevice.REEL_TO_REEL -> "Reel-to-Reel"
    HardwareDevice.TURNTABLE -> "Turntable"
    HardwareDevice.BOOMBOX -> "Boombox"
}

@Composable
private fun Machines(desk: Desk, cover: String?, onOpen: (() -> Unit)?) {
    val device = machineOnStage()
    val machine = DesktopHardwareMode.machines.collectAsState().value.getValue(device)
    val cassette by DesktopAnalogSkins.cassette.collectAsState()
    val reel by DesktopAnalogSkins.reel.collectAsState()
    var going by rememberSaveable { mutableStateOf(true) }
    var track by rememberSaveable { mutableStateOf(0) }
    val seen = rememberIsForeground()
    fun set(to: MachineSettings) = DesktopHardwareMode.setMachine(device, to)
    desk.Lay({
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f, fill = false).aspectRatio(1_600f / 760f).clip(LocalBrioTokens.current.shapeLarge)) { MachinePicture(cover, device, track, going && seen) }
            Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
                BrioButton(if (going) "Stop" else "Play", { going = !going })
                BrioButton("Change the song", { track++ })
            }
        }
    }) {
        if (onOpen != null) BrioButton(stringResource(R.string.brio_machine_open), { stage.value = Stage.MACHINE; onOpen() }, Modifier.fillMaxWidth().padding(bottom = 10.dp), Icons.Rounded.Fullscreen, primary = true)
        desk.Gallery(device.ordinal, 148.dp) { HardwareDevice.entries.forEach { one -> PictureCard(one.title, one == device, { chooseMachine(one) }, width = 148.dp, shape = 2f) { MachinePicture(cover, one, 0, false) } } }
        Spacer(Modifier.height(10.dp))
        StudioGroup("Design") {
            CardRow { MachineLook.entries.forEach { one -> PictureCard(one.label, one == machine.look, { set(machine.copy(look = one)) }, width = 148.dp, shape = 2f) { MachinePicture(cover, device, 0, false, machine.copy(look = one)) } } }
            StudioNote(machine.look.blurb)
        }
        if (machine.look == MachineLook.SIGNATURE) StudioGroup("Finish") {
            CardRow { MachineFinish.entries.forEach { one -> Metal(one.label, one.metal.first, one.metal.second, one == machine.finish) { set(machine.copy(finish = one)) } } }
        }
        if (device.playsCassette) StudioGroup("Cassette") {
            CardRow { com.music.bitchord.desktop.hardwareCassettes.forEach { skin -> PictureCard(skin.label, skin == cassette, { DesktopAnalogSkins.setCassette(skin) }) { StylePicture(DesktopPlayerStyle.CASSETTE, cover, cassette = skin) } } }
        }
        if (device == HardwareDevice.REEL_TO_REEL) StudioGroup("Reels") {
            CardRow { com.music.bitchord.desktop.hardwareReels.forEach { skin -> PictureCard(skin.label, skin == reel, { DesktopAnalogSkins.setReel(skin) }) { StylePicture(DesktopPlayerStyle.REEL_TO_REEL, cover, reel = skin) } } }
        }
        if (device == HardwareDevice.BOOMBOX && machine.look == MachineLook.SIGNATURE) StudioGroup("Speakers") {
            CardRow { SpeakerGrille.entries.forEach { one -> PictureCard(one.label, one == machine.grille, { set(machine.copy(grille = one)) }, width = 148.dp, shape = 2f) { MachinePicture(cover, device, 0, false, machine.copy(grille = one)) } } }
            StudioSwitch("Moving cones", "The bass that is playing moves them; the sound stays the same", machine.cones) { set(machine.copy(cones = it)) }
            if (machine.cones) StudioLevel("Cone movement", machine.excursion / 100f) { set(machine.copy(excursion = (it * 100).roundToInt())) }
        }
        if (device != HardwareDevice.REEL_TO_REEL) StudioGroup("Cover glass") {
            StudioChoices(CoverGlass.entries, machine.glass, { it.label }) { set(machine.copy(glass = it)) }
            StudioNote(machine.glass.blurb)
        }
        StudioGroup("Mechanism") {
            StudioChoices(HardwareSpeed.entries, machine.speed, { it.label }) { set(machine.copy(speed = it)) }
            StudioNote(machine.speed.blurb)
            StudioSwitch(stringResource(R.string.brio_machine_sounds), "Keys, doors and motors, beside the music and never in it", machine.sounds) { set(machine.copy(sounds = it)) }
            if (machine.sounds) StudioLevel("Sound level", machine.soundLevel / 100f) { set(machine.copy(soundLevel = (it * 100).roundToInt())) }
        }
        BrioButton("Reset this machine", { set(MachineSettings()) }, icon = Icons.Rounded.Refresh, enabled = machine != MachineSettings())
    }
}

// ── Atmosphere

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Scenes(desk: Desk, cover: String?, onOpen: (() -> Unit)?) {
    val scene by Atmosphere.scene.collectAsState()
    val chosen by AtmospherePresets.chosen.collectAsState()
    val found by produceState<List<Int>?>(null, cover) { value = AtmosphereColors.of(cover) }
    desk.Lay({
        // As the screen is, so a scene is composed here as it will be there; low on a phone, which needs the room for the settings.
        Box(Modifier.then(if (desk.beside) Modifier.fillMaxWidth() else Modifier.fillMaxHeight()).aspectRatio(16f / 10f).clip(LocalBrioTokens.current.shapeLarge)) {
            AtmosphereView(pretend(cover, 0, rememberIsForeground(), words = true), scene, Modifier.fillMaxSize())
            if (onOpen != null) BrioDress(light = false) { BrioIconButton(Icons.Rounded.Fullscreen, stringResource(R.string.brio_atmosphere_open), { stage.value = Stage.ATMOSPHERE; onOpen() }, Modifier.align(Alignment.BottomEnd).padding(4.dp)) }
        }
    }, scrolls = false, share = 0.30f) {
        if (!desk.pictured && onOpen != null) BrioButton(stringResource(R.string.brio_atmosphere_open), { stage.value = Stage.ATMOSPHERE; onOpen() }, Modifier.fillMaxWidth().padding(bottom = 8.dp), Icons.Rounded.Fullscreen, primary = true)
        AtmosphereSettings(scene, AtmosphereColors.chosen(scene, found)) {
            FlowRow(Modifier.fillMaxWidth().padding(bottom = 14.dp), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(6.dp)) {
                FactoryScene.entries.forEach { one -> PictureCard(one.label, one.label == chosen, { AtmospherePresets.choose(one.label) }, width = 104.dp) { ScenePicture(one.scene, cover) } }
            }
        }
    }
}

// ── Lyrics

@Composable
private fun Words(desk: Desk, cover: String?) {
    val looks = DesktopLyricsLooks.looks.collectAsState().value.withAppEffect()
    val player = chosenPlayer()
    var scope by rememberSaveable { mutableStateOf(LyricsScope.ALL) }
    val now = looks.of(scope.spot(player))
    desk.Lay({ Box(Modifier.then(if (desk.beside) Modifier.fillMaxWidth() else Modifier.fillMaxHeight()).aspectRatio(16f / 9f)) { LyricsPreview(now, cover, LocalBrioTokens.current.textSoft) } }) {
        LyricsSettings(looks, scope, player, machine = false, { scope = it }) { to -> to.everywhere.tellApp(looks.everywhere); DesktopLyricsLooks.set(to) }
        StudioGroup("Where the words come from") { brioHost?.Lyrics() }
    }
}
