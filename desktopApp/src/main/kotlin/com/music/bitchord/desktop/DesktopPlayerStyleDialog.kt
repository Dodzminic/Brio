package com.music.bitchord.desktop

import com.music.bitchord.desktop.refined.BrioTabs
import com.music.bitchord.desktop.refined.DialogAction
import com.music.bitchord.desktop.refined.DesktopAlert
import com.music.bitchord.desktop.refined.PlayerDress
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Adjust
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.ViewSidebar
import androidx.compose.material.icons.rounded.Voicemail
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.ui.components.brioVerticalScroll
import com.music.bitchord.ui.player.NowPlayingStylePreview
import com.music.bitchord.ui.theme.rememberArtworkPalette
import kotlin.math.roundToInt

/** Every choice the dialog holds before Apply; Cancel throws it away. */
private data class StyleDraft(
    val style: DesktopPlayerStyle = DesktopPlayerStyle.CLASSIC,
    val lyrics: LyricsLooks = LyricsLooks(),
    val edge: PosterEdge = PosterEdge(),
    val cassetteSkin: CassetteSkin = CassetteSkin.TRANSPARENT,
    val finish: SignatureFinish = SignatureFinish.PLATINUM,
    val reelSkin: ReelSkin = ReelSkin.CLEAR,
    val record: RecordSkin = RecordSkin.ORIGINAL,
    val boombox: Boolean = false,
    val modes: Map<DesktopPlayerStyle, DisplayMode> = emptyMap(),
    val machines: Map<HardwareDevice, MachineSettings> = HardwareDevice.entries.associateWith { MachineSettings() },
) {
    /** The machine this style has, whether or not it is showing it. */
    val device get() = DesktopHardwareMode.machineFor(style, boombox)
    val mode get() = modes[style] ?: DisplayMode.STANDARD
    val hardware get() = device?.takeIf { mode == DisplayMode.HARDWARE }

    /** Saves what differs from [was], what is saved now: a slider moved live must not write every other setting along. */
    fun apply(was: StyleDraft = saved()) {
        if (record != was.record) DesktopAnalogSkins.setRecord(record)
        if (style != was.style || edge != was.edge || record != was.record) DesktopNowPlayingStyle.set(style, edge)
        DesktopLyricsLooks.set(lyrics)
        if (cassetteSkin != was.cassetteSkin) DesktopAnalogSkins.setCassette(cassetteSkin)
        if (finish != was.finish) DesktopAnalogSkins.setFinish(finish)
        if (reelSkin != was.reelSkin) DesktopAnalogSkins.setReel(reelSkin)
        if (boombox != was.boombox) DesktopHardwareMode.setBoombox(boombox)
        DesktopPlayerStyle.entries.forEach { if (modes[it] != was.modes[it]) DesktopHardwareMode.setMode(it, modes[it] ?: DisplayMode.STANDARD) }
        machines.forEach { (device, settings) -> if (settings != was.machines[device]) DesktopHardwareMode.setMachine(device, settings) }
    }

    companion object {
        fun saved() = StyleDraft(
            style = DesktopNowPlayingStyle.style.value,
            lyrics = DesktopLyricsLooks.looks.value,
            edge = DesktopNowPlayingStyle.posterEdge.value,
            cassetteSkin = DesktopAnalogSkins.cassette.value,
            finish = DesktopAnalogSkins.finish.value,
            reelSkin = DesktopAnalogSkins.reel.value,
            record = DesktopAnalogSkins.record.value,
            boombox = DesktopHardwareMode.boombox.value,
            modes = DesktopHardwareMode.modes.value,
            machines = DesktopHardwareMode.machines.value,
        )
    }
}

private val DesktopPlayerStyle.icon: ImageVector
    get() = when (this) {
        DesktopPlayerStyle.CLASSIC -> Icons.Rounded.ViewSidebar
        DesktopPlayerStyle.VINYL -> Icons.Rounded.Album
        DesktopPlayerStyle.POSTER -> Icons.Rounded.Image
        DesktopPlayerStyle.MODERN -> Icons.Rounded.Gradient
        DesktopPlayerStyle.TURNTABLE -> Icons.Rounded.Adjust
        DesktopPlayerStyle.CASSETTE -> Icons.Rounded.Voicemail
        DesktopPlayerStyle.REEL_TO_REEL -> Icons.Rounded.DonutLarge
    }

private val Surface = Color(0xFF1B1B1E)
private val Raised = Color.White.copy(alpha = 0.05f)
private val Hairline = Color.White.copy(alpha = 0.09f)

/**
 * The Player style dialog: the live preview and the styles on the left, everything that
 * shapes the chosen style on the right, and Cancel / Apply in a footer that never scrolls away.
 * Only the selected preview is drawn, and it goes when the dialog closes.
 */
@Composable
internal fun DesktopNowPlayingStylePicker(artwork: String?) {
    val open by DesktopNowPlayingStyle.pickerOpen.collectAsState()
    if (open) PlayerDress { StylePicker(artwork) }
}

@Composable
private fun StylePicker(artwork: String?) {
    var draft by remember { mutableStateOf(StyleDraft.saved()) }
    var confirmReset by remember { mutableStateOf(false) }
    // Null on the Player tab; on Lyrics, whose lyrics are being set and shown.
    var lyrics by remember { mutableStateOf<LyricsScope?>(null) }
    val accent = rememberArtworkPalette(artwork).accent
    val dismiss = { DesktopNowPlayingStyle.pickerOpen.value = false }
    DesktopDialogPanel(onDismiss = dismiss, maxWidth = 1_240, showClose = true) {
        // A margin above and below on short laptop screens, so the panel never touches the window edge.
        BoxWithConstraints {
        Column(Modifier.heightIn(max = (maxHeight - 48.dp).coerceIn(320.dp, 880.dp)).background(Surface)) {
            Text(
                DesktopStrings["d_player_style", "Player style"],
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 28.dp, top = 22.dp, bottom = 14.dp),
            )
            HorizontalDivider(color = Hairline, modifier = Modifier.padding(horizontal = 28.dp))
            BoxWithConstraints(Modifier.weight(1f, fill = false)) {
                if (maxWidth >= 1_100.dp) {
                    Row(Modifier.padding(horizontal = 28.dp, vertical = 18.dp)) {
                        Column(Modifier.weight(1.08f).brioVerticalScroll().padding(end = 24.dp)) {
                            PreviewAndStyles(draft, artwork, accent, lyrics) { draft = it }
                        }
                        // The divider is drawn on the column, so the row is only as tall as its content.
                        LabelledColumn(
                            Modifier.weight(1f).drawBehind { drawLine(Hairline, Offset.Zero, Offset(0f, size.height), 1f) },
                            startPadding = 24.dp,
                        ) { SettingsColumn(draft, accent, lyrics, { lyrics = it }) { draft = it } }
                    }
                } else {
                    // A narrow window: one column, the same order.
                    Column(Modifier.brioVerticalScroll().padding(horizontal = 24.dp, vertical = 18.dp)) {
                        PreviewAndStyles(draft, artwork, accent, lyrics) { draft = it }
                        Spacer(Modifier.height(20.dp))
                        LabelledColumn(Modifier, scrolls = false) { SettingsColumn(draft, accent, lyrics, { lyrics = it }) { draft = it } }
                    }
                }
            }
            HorizontalDivider(color = Hairline, modifier = Modifier.padding(horizontal = 28.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextButton(onClick = { confirmReset = true }) {
                    Text(DesktopStrings["d_reset_to_defaults", "Reset to defaults"], color = Color.White.copy(alpha = 0.8f))
                }
                Spacer(Modifier.weight(1f))
                OutlinedButton(
                    onClick = dismiss,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                ) { Text(DesktopStrings["cancel", "Cancel"], color = Color.White) }
                Button(
                    onClick = {
                        draft.apply()
                        dismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
                ) { Text(DesktopStrings["apply", "Apply"], fontWeight = FontWeight.SemiBold) }
            }
        }
        }
    }
    if (confirmReset) {
        DesktopAlert(
            onDismissRequest = { confirmReset = false },
            containerColor = Surface,
            title = { Text("Reset player style?") },
            text = { Text("Every choice here goes back to how Brio first starts. Nothing changes until you press Apply.") },
            confirmButton = {
                DialogAction("Reset", {
                    draft = StyleDraft()
                    confirmReset = false
                }, primary = true)
            },
            dismissButton = {
                DialogAction(DesktopStrings["cancel", "Cancel"], { confirmReset = false })
            },
        )
    }
}

@Composable
private fun ColumnScope.PreviewAndStyles(draft: StyleDraft, artwork: String?, accent: Color, lyrics: LyricsScope?, onChange: (StyleDraft) -> Unit) {
    SectionTitle("Live preview")
    // Bumped by Preview track change: the preview's own pretend queue moves on, the real one never does.
    var previewTrack by remember { mutableIntStateOf(0) }
    val machine = draft.hardware
    val reduced = com.music.bitchord.ui.components.LocalReduceMotion.current
    if (lyrics != null) LyricsPreview(draft.lyrics.of(lyrics.spot(draft.style)), artwork, accent)
    else Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black)
            .border(BorderStroke(1.dp, Hairline), RoundedCornerShape(14.dp)),
    ) {
        // One preview at a time, cross-faded when the style, machine or mode changes.
        CompositionLocalProvider(LocalSignatureFinish provides draft.finish) {
            Crossfade(machine to draft.style, animationSpec = tween(280), label = "stylePreview") { (shownMachine, shownStyle) ->
                if (shownMachine != null) {
                    // Laid out at a window's size and scaled down whole, so its labels and display
                    // keep their real proportions instead of being squeezed into the preview.
                    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        val stageWidth = 1_440.dp
                        val scale = maxWidth / stageWidth
                        Box(
                            Modifier
                                .requiredSize(stageWidth, stageWidth * 9f / 16f)
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                },
                        ) {
                            CompositionLocalProvider(
                                LocalHardwareLook provides HardwareLook(draft.cassetteSkin, draft.reelSkin, draft.record, draft.machines.getValue(shownMachine)),
                            ) {
                                DesktopHardwarePlayer(previewArgs(artwork, previewTrack), shownMachine)
                            }
                        }
                    }
                } else {
                    val look = shownStyle.hardwareDevice?.let { HardwareLook(draft.cassetteSkin, draft.reelSkin, draft.record, draft.machines.getValue(it)) }
                    CompositionLocalProvider(LocalHardwareLook provides look) { NowPlayingStylePreview(
                        layout = shownStyle.layoutWith(draft.record),
                        artwork = artwork,
                        look = shownStyle.lookFor(null, draft.cassetteSkin, draft.reelSkin, draft.record, draft.edge, preview = !reduced),
                        title = shownStyle.label,
                        highlighted = true,
                        stageWidth = 1_280.dp,
                        stageHeight = 720.dp,
                        modifier = Modifier.fillMaxSize(),
                    ) }
                }
            }
        }
    }
    if (machine != null && lyrics == null) {
        Row(
            Modifier
                .padding(top = 10.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable { previewTrack++ }
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.PlayCircleOutline, contentDescription = null, tint = Color.White.copy(alpha = 0.85f))
            Spacer(Modifier.width(8.dp))
            Text("Preview track change", style = MaterialTheme.typography.bodyMedium)
        }
    }
    Spacer(Modifier.height(18.dp))
    SectionTitle("Player style")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DesktopPlayerStyle.entries.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { option ->
                    StyleTile(option, option == draft.style, accent, Modifier.weight(1f)) {
                        onChange(draft.copy(style = option))
                    }
                }
            }
        }
    }
    Text(draft.style.blurb, style = MaterialTheme.typography.bodySmall, color = DesktopSecondary, modifier = Modifier.padding(top = 10.dp))
}

/** Two pretend songs of the current cover, so a track change can be shown without touching playback. */
@Composable
private fun previewArgs(artwork: String?, track: Int): HardwarePlayerArgs {
    val songs = remember(artwork) {
        listOf(
            Song("brio-preview-a", "Follow the rhythm", "Brio", artwork),
            Song("brio-preview-b", "Side B", "Brio", artwork),
        )
    }
    val position = remember { PlaybackPosition() }
    val index = track % songs.size
    return HardwarePlayerArgs(
        song = songs[index],
        queue = songs,
        queueIndex = index,
        isPlaying = true,
        isLoading = false,
        position = position,
        durationMs = 139_000,
        liked = false,
        shuffle = false,
        repeat = DesktopRepeatMode.OFF,
        hasPrevious = index > 0,
        hasNext = index < songs.lastIndex,
        onPlayPause = {},
        onPrevious = {},
        onNext = {},
        onSeek = {},
        onToggleLike = {},
        onToggleShuffle = {},
        onSetRepeat = {},
        onOpenOutput = {},
        onOpenMenu = {},
        lyrics = null,
        lyricsUnavailable = true,
        sidePanel = { _, _ -> },
        preview = true,
    )
}

private val TABS = listOf("Player", "Lyrics")

/** The same order for every player: how it is shown, its machine and how the machine moves. Its lyrics have a tab of their own. */
@Composable
private fun ColumnScope.SettingsColumn(draft: StyleDraft, accent: Color, lyrics: LyricsScope?, onLyrics: (LyricsScope?) -> Unit, onChange: (StyleDraft) -> Unit) {
    BrioTabs(TABS, if (lyrics == null) 0 else 1, { onLyrics(if (it == 0) null else lyrics ?: LyricsScope.ALL) }, Modifier.padding(bottom = 14.dp))
    if (lyrics != null) {
        LyricsSettings(draft.lyrics, lyrics, draft.style, draft.hardware != null, onLyrics) { onChange(draft.copy(lyrics = it)) }
    } else PlayerSettings(draft, accent, onChange)
}

/** The saved choices, followed: what the player shows now. */
@Composable
private fun savedDraft(): StyleDraft {
    val state = listOf(
        DesktopNowPlayingStyle.style.collectAsState().value, DesktopLyricsLooks.looks.collectAsState().value, DesktopNowPlayingStyle.posterEdge.collectAsState().value,
        DesktopAnalogSkins.cassette.collectAsState().value, DesktopAnalogSkins.finish.collectAsState().value, DesktopAnalogSkins.reel.collectAsState().value, DesktopAnalogSkins.record.collectAsState().value,
        DesktopHardwareMode.boombox.collectAsState().value, DesktopHardwareMode.modes.collectAsState().value, DesktopHardwareMode.machines.collectAsState().value,
    )
    return remember(state) { StyleDraft.saved() }
}

/** The dialog's own player settings without its Apply: each change is on the player behind them at once. */
@Composable
internal fun LivePlayerSettings(artwork: String?) {
    val draft = savedDraft()
    val accent = rememberArtworkPalette(artwork).accent
    LabelledColumn(Modifier, scrolls = false) {
        Column(Modifier.padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
            DesktopPlayerStyle.entries.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { option -> StyleTile(option, option == draft.style, accent, Modifier.weight(1f)) { draft.copy(style = option).apply() } }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        PlayerSettings(draft, accent) { it.apply() }
    }
}

/** The same for the lyrics. */
@Composable
internal fun LiveLyricsSettings(scope: LyricsScope, onScope: (LyricsScope) -> Unit) {
    val draft = savedDraft()
    LabelledColumn(Modifier, scrolls = false) { LyricsSettings(draft.lyrics, scope, draft.style, draft.hardware != null, onScope, DesktopLyricsLooks::set) }
}

@Composable
private fun ColumnScope.PlayerSettings(draft: StyleDraft, accent: Color, onChange: (StyleDraft) -> Unit) {
    val hardware = draft.hardware
    if (draft.device != null) {
        SettingRow("Display mode") {
            Choice(DisplayMode.entries, draft.mode, { it.label }) { onChange(draft.copy(modes = draft.modes + (draft.style to it))) }
        }
    }
    when (draft.style) {
        DesktopPlayerStyle.CASSETTE -> {
            val shown = if (hardware != null) draft.cassetteSkin.inMachine else draft.cassetteSkin
            SettingRow("Cassette", blurb = shown.blurb) {
                Choice(if (hardware != null) hardwareCassettes else CassetteSkin.entries, shown, { it.label }, fitted = true) { onChange(draft.copy(cassetteSkin = it)) }
            }
            if (shown == CassetteSkin.SIGNATURE) SettingRow("Cassette finish") {
                Choice(SignatureFinish.entries, draft.finish, { it.label }, fitted = true) { onChange(draft.copy(finish = it)) }
            }
        }
        DesktopPlayerStyle.REEL_TO_REEL -> {
            val shown = if (hardware != null) draft.reelSkin.inMachine else draft.reelSkin
            SettingRow("Reels", blurb = shown.blurb) {
                Choice(if (hardware != null) hardwareReels else ReelSkin.entries, shown, { it.label }, fitted = true) { onChange(draft.copy(reelSkin = it)) }
            }
            // The standard player shows the Signature reels on their own transport, in the machine's metal.
            if (hardware == null && shown == ReelSkin.SIGNATURE) StandardFinish(draft, HardwareDevice.REEL_TO_REEL, onChange)
        }
        DesktopPlayerStyle.TURNTABLE, DesktopPlayerStyle.VINYL -> if (hardware != null || draft.style == DesktopPlayerStyle.TURNTABLE) {
            SettingRow("Record", blurb = draft.record.blurb) {
                Choice(RecordSkin.entries, draft.record, { it.label }) { onChange(draft.copy(record = it)) }
            }
            if (hardware == null && draft.record == RecordSkin.SIGNATURE) StandardFinish(draft, HardwareDevice.TURNTABLE, onChange)
        }
        DesktopPlayerStyle.POSTER -> {
            SettingRow("Edge animation", blurb = if (draft.edge.pulse) "The poster's edge moves to the music that is playing" else "The poster's edge stays still") {
                Segmented(listOf("Static", "Pulse"), if (draft.edge.pulse) 1 else 0) { onChange(draft.copy(edge = draft.edge.copy(pulse = it == 1))) }
            }
            if (draft.edge.pulse) {
                PercentRow("Pulse intensity", draft.edge.intensity, accent) { onChange(draft.copy(edge = draft.edge.copy(intensity = it))) }
                PercentRow("Smoothing", draft.edge.smoothing, accent) { onChange(draft.copy(edge = draft.edge.copy(smoothing = it))) }
            }
        }
        else -> {}
    }
    if (draft.device == null) {
        Text(
            "This style has no hardware machine. Vinyl, Turntable, Cassette and Reel-to-Reel do.",
            style = MaterialTheme.typography.bodySmall,
            color = DesktopSecondary,
            modifier = Modifier.padding(vertical = 6.dp),
        )
    }
    if (hardware != null) {
        val machine = draft.machines.getValue(hardware)
        fun change(to: MachineSettings) = onChange(draft.copy(machines = draft.machines + (hardware to to)))
        Divider()
        SectionTitle("Machine")
        if (hardware.playsCassette) {
            SettingRow("Machine type") {
                Segmented(listOf("Deck", "Boombox"), if (draft.boombox) 1 else 0) { onChange(draft.copy(boombox = it == 1)) }
            }
        }
        SettingRow("Design", blurb = machine.look.blurb) {
            Choice(MachineLook.entries, machine.look, { it.label }) { change(machine.copy(look = it)) }
        }
        if (machine.look == MachineLook.SIGNATURE) SettingRow("Finish") {
            Choice(MachineFinish.entries, machine.finish, { it.label }, fitted = true) { change(machine.copy(finish = it)) }
        }
        if (hardware == HardwareDevice.BOOMBOX && machine.look == MachineLook.SIGNATURE) {
            SettingRow("Speakers") {
                Choice(SpeakerGrille.entries, machine.grille, { it.label }) { change(machine.copy(grille = it)) }
            }
            SwitchRow("Moving cones", machine.cones, accent, blurb = "The bass that is playing moves them; the sound stays the same") { change(machine.copy(cones = it)) }
            PercentRow("Cone movement", machine.excursion, accent, enabled = machine.cones) { change(machine.copy(excursion = it)) }
        }
        if (hardware != HardwareDevice.REEL_TO_REEL) {
            SettingRow("Cover glass") {
                Choice(CoverGlass.entries, machine.glass, { it.label }) { change(machine.copy(glass = it)) }
            }
        }
        Divider()
        SectionTitle("Mechanism")
        SettingRow("Track change", blurb = machine.speed.blurb) {
            Choice(HardwareSpeed.entries, machine.speed, { it.label }) { change(machine.copy(speed = it)) }
        }
        SwitchRow("Mechanical sounds", machine.sounds, accent) { change(machine.copy(sounds = it)) }
        PercentRow("Sound level", machine.soundLevel, accent, enabled = machine.sounds, blurb = "Silent in WASAPI Exclusive") { change(machine.copy(soundLevel = it)) }
    }
}

/** One of [options], by name. */
@Composable
internal fun <T> Choice(options: List<T>, chosen: T, label: (T) -> String, fitted: Boolean = false, onChoose: (T) -> Unit) =
    Segmented(options.map(label), options.indexOf(chosen).coerceAtLeast(0), fitted) { onChoose(options[it]) }

@Composable
private fun SwitchRow(label: String, on: Boolean, accent: Color, blurb: String? = null, onChange: (Boolean) -> Unit) = SettingRow(label, blurb) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Switch(
            checked = on,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = accent,
                uncheckedThumbColor = Color.White.copy(alpha = 0.7f),
                uncheckedTrackColor = Raised,
                uncheckedBorderColor = Hairline,
            ),
        )
    }
}

@Composable
private fun PercentRow(label: String, percent: Int, accent: Color, enabled: Boolean = true, blurb: String? = null, onChange: (Int) -> Unit) = SettingRow(label, blurb) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        LevelSlider(percent / 100f, enabled, accent, { onChange((it * 100).roundToInt()) }, Modifier.weight(1f).padding(end = 12.dp))
        Text("$percent%", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End, modifier = Modifier.width(40.dp))
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(bottom = 12.dp),
    )
}

@Composable
private fun Divider() {
    HorizontalDivider(color = Hairline, modifier = Modifier.padding(vertical = 16.dp))
}

/** A label on the left and its control filling the rest, the same width for every row. */
@Composable
internal fun SettingRow(label: String, blurb: String? = null, control: @Composable () -> Unit) {
    Column(Modifier.padding(vertical = 6.dp)) {
        val labelWidth = LocalLabelWidth.current
        if (labelWidth == 0.dp) {
            // A narrow column: the label above, so the choices keep the full width.
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 6.dp))
            control()
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(labelWidth))
                Box(Modifier.weight(1f)) { control() }
            }
        }
        blurb?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = DesktopSecondary, modifier = Modifier.padding(start = LocalLabelWidth.current, top = 6.dp))
        }
    }
}

/** One pill split into options; a lifted highlight slides to the chosen one. */
@Composable
internal fun Segmented(options: List<String>, selected: Int, fitted: Boolean = false, onSelect: (Int) -> Unit) {
    // Fitted, a longer word gets a wider segment and two words stand on two lines, so five choices fit in the row whole.
    val shares = options.map { if (fitted) it.split(' ').maxOf(String::length) + 5f else 1f }
    val shape = RoundedCornerShape(10.dp)
    val reduced = com.music.bitchord.ui.components.LocalReduceMotion.current
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(shape)
            .background(Raised)
            .border(BorderStroke(1.dp, Hairline), shape)
            .padding(3.dp),
    ) {
        val unit = maxWidth / shares.sum()
        val segment by animateDpAsState(unit * shares[selected], if (reduced) snap() else tween(240, easing = FastOutSlowInEasing), label = "segmentWidth")
        val offset by animateDpAsState(unit * shares.take(selected).sum(), if (reduced) snap() else tween(240, easing = FastOutSlowInEasing), label = "segment")
        Box(
            Modifier
                .offset(x = offset)
                .width(segment)
                .fillMaxHeight()
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.14f))
                .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)), RoundedCornerShape(8.dp)),
        )
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { index, label ->
                val chosen = index == selected
                val interaction = remember { MutableInteractionSource() }
                val hovered by interaction.collectIsHoveredAsState()
                val color by animateColorAsState(
                    when {
                        chosen -> Color.White
                        hovered -> Color.White.copy(alpha = 0.9f)
                        else -> Color.White.copy(alpha = 0.66f)
                    },
                    tween(200),
                    label = "segmentText",
                )
                Box(
                    Modifier
                        .weight(shares[index])
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(interactionSource = interaction, indication = null) { onSelect(index) }
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val stacked = fitted && options.any { ' ' in it }
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge.let { if (stacked) it.copy(fontSize = 12.sp, lineHeight = 14.sp) else it },
                        textAlign = TextAlign.Center,
                        fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal,
                        color = color,
                        maxLines = if (stacked) 2 else 1,
                        softWrap = stacked,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** A thin track with a round thumb: drag or click anywhere on it. */
@Composable
private fun LevelSlider(value: Float, enabled: Boolean, accent: Color, onChange: (Float) -> Unit, modifier: Modifier) {
    val alpha = if (enabled) 1f else 0.35f
    val current by androidx.compose.runtime.rememberUpdatedState(onChange)
    BoxWithConstraints(
        modifier
            .height(28.dp)
            .then(
                if (enabled) {
                    Modifier
                        .pointerInput(Unit) {
                            detectTapGestures { current((it.x / size.width).coerceIn(0f, 1f)) }
                        }
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures { change, _ ->
                                current((change.position.x / size.width).coerceIn(0f, 1f))
                            }
                        }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        val thumb = 16.dp
        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.12f)))
        Box(
            Modifier
                .fillMaxWidth(value.coerceIn(0f, 1f))
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accent.copy(alpha = alpha)),
        )
        Box(
            Modifier
                .offset(x = (maxWidth - thumb) * value.coerceIn(0f, 1f))
                .size(thumb)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(accent.copy(alpha = alpha))
                .border(BorderStroke(2.dp, Color.Black.copy(alpha = 0.35f)), androidx.compose.foundation.shape.CircleShape),
        )
    }
}

/** One of the styles: its icon over its name. */
@Composable
private fun StyleTile(style: DesktopPlayerStyle, selected: Boolean, accent: Color, modifier: Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val shape = RoundedCornerShape(12.dp)
    val fill by animateColorAsState(
        when {
            selected -> accent.copy(alpha = 0.16f)
            hovered -> Color.White.copy(alpha = 0.07f)
            else -> Raised
        },
        tween(220),
        label = "tileFill",
    )
    val edge by animateColorAsState(if (selected) accent.copy(alpha = 0.85f) else Hairline, tween(220), label = "tileEdge")
    Column(
        modifier
            .clip(shape)
            .background(fill)
            .border(BorderStroke(1.dp, edge), shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(style.icon, contentDescription = null, tint = if (selected) Color.White else Color.White.copy(alpha = 0.8f))
        Spacer(Modifier.height(8.dp))
        Text(
            style.label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Width of the settings' label column; zero puts each label above its choices. */
private val LocalLabelWidth = androidx.compose.runtime.staticCompositionLocalOf { 140.dp }

/** The settings column, with labels beside the choices where it is wide enough, above them where not. */
@Composable
private fun LabelledColumn(modifier: Modifier, startPadding: androidx.compose.ui.unit.Dp = 0.dp, scrolls: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(modifier) {
        val labelWidth = if (maxWidth < 480.dp) 0.dp else 140.dp
        CompositionLocalProvider(LocalLabelWidth provides labelWidth) {
            Column((if (scrolls) Modifier.brioVerticalScroll() else Modifier).padding(start = startPadding, end = if (scrolls) 16.dp else 0.dp)) { content() }
        }
    }
}

/** The metal of a rendered machine that the standard player shows without its controls. */
@Composable
private fun StandardFinish(draft: StyleDraft, device: HardwareDevice, onChange: (StyleDraft) -> Unit) {
    val machine = draft.machines.getValue(device)
    SettingRow("Finish") {
        Choice(MachineFinish.entries, machine.finish, { it.label }, fitted = true) { onChange(draft.copy(machines = draft.machines + (device to machine.copy(finish = it)))) }
    }
}
