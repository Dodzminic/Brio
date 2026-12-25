package com.music.bitchord.desktop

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
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.ViewSidebar
import androidx.compose.material.icons.rounded.Voicemail
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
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
import com.music.bitchord.data.settings.LyricsStyle
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.ui.components.brioVerticalScroll
import com.music.bitchord.ui.player.NowPlayingStylePreview
import com.music.bitchord.ui.theme.rememberArtworkPalette

/** Every choice the dialog holds before Apply; Cancel throws it away. */
private data class StyleDraft(
    val style: DesktopPlayerStyle,
    val effect: LyricsStyle,
    val cassetteSkin: CassetteSkin,
    val reelSkin: ReelSkin,
    val displayMode: DisplayMode,
    val speed: HardwareSpeed,
    val glass: CoverGlass,
    val sounds: Boolean,
    val soundLevel: Int,
    val boombox: Boolean,
    val finish: SignatureFinish,
) {
    fun apply() {
        DesktopNowPlayingStyle.set(style)
        DesktopNowPlayingStyle.setLyricsEffect(effect)
        DesktopAnalogSkins.setCassette(cassetteSkin)
        DesktopAnalogSkins.setFinish(finish)
        DesktopAnalogSkins.setReel(reelSkin)
        DesktopHardwareMode.set(displayMode)
        DesktopHardwareMode.setSpeed(speed)
        DesktopHardwareMode.setGlass(glass)
        DesktopHardwareMode.setSoundEffects(sounds)
        DesktopHardwareMode.setSoundLevel(soundLevel)
        DesktopHardwareMode.setBoombox(boombox)
    }

    companion object {
        fun saved() = StyleDraft(
            style = DesktopNowPlayingStyle.style.value,
            effect = DesktopNowPlayingStyle.lyricsEffect.value,
            cassetteSkin = DesktopAnalogSkins.cassette.value,
            reelSkin = DesktopAnalogSkins.reel.value,
            displayMode = DesktopHardwareMode.mode.value,
            speed = DesktopHardwareMode.speed.value,
            glass = DesktopHardwareMode.glass.value,
            sounds = DesktopHardwareMode.soundEffects.value,
            soundLevel = DesktopHardwareMode.soundLevel.value,
            boombox = DesktopHardwareMode.boombox.value,
            finish = DesktopAnalogSkins.finish.value,
        )

        /** What a first start has. */
        val DEFAULTS = StyleDraft(
            DesktopPlayerStyle.CLASSIC, LyricsStyle.DEFAULT, CassetteSkin.TRANSPARENT, ReelSkin.CLEAR,
            DisplayMode.STANDARD, HardwareSpeed.AUTHENTIC, CoverGlass.SMOKED, sounds = false, soundLevel = 25, boombox = false,
            finish = SignatureFinish.PLATINUM,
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
        DesktopPlayerStyle.PULSE -> Icons.Rounded.GraphicEq
        DesktopPlayerStyle.CASSETTE -> Icons.Rounded.Voicemail
        DesktopPlayerStyle.REEL_TO_REEL -> Icons.Rounded.DonutLarge
    }

private val Surface = Color(0xFF1B1B1E)
private val Raised = Color.White.copy(alpha = 0.05f)
private val Hairline = Color.White.copy(alpha = 0.09f)

/**
 * The Player style dialog: the live preview and the eight styles on the left, everything that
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
                            PreviewAndStyles(draft, artwork, accent) { draft = it }
                        }
                        // The divider is drawn on the column, so the row is only as tall as its content.
                        LabelledColumn(
                            Modifier.weight(1f).drawBehind { drawLine(Hairline, Offset.Zero, Offset(0f, size.height), 1f) },
                            startPadding = 24.dp,
                        ) { SettingsColumn(draft, accent) { draft = it } }
                    }
                } else {
                    // A narrow window: one column, the same order.
                    Column(Modifier.brioVerticalScroll().padding(horizontal = 24.dp, vertical = 18.dp)) {
                        PreviewAndStyles(draft, artwork, accent) { draft = it }
                        Spacer(Modifier.height(20.dp))
                        LabelledColumn(Modifier, scrolls = false) { SettingsColumn(draft, accent) { draft = it } }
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
                    draft = StyleDraft.DEFAULTS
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
private fun ColumnScope.PreviewAndStyles(draft: StyleDraft, artwork: String?, accent: Color, onChange: (StyleDraft) -> Unit) {
    SectionTitle("Live preview")
    // Bumped by Preview track change: the preview's own pretend queue moves on, the real one never does.
    var previewTrack by remember { mutableIntStateOf(0) }
    val machine = DesktopHardwareMode.machineFor(draft.style, draft.boombox)
        ?.takeIf { draft.displayMode == DisplayMode.HARDWARE }
    Box(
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
                                LocalHardwareLook provides HardwareLook(draft.cassetteSkin, draft.reelSkin, draft.glass, draft.speed),
                            ) {
                                DesktopHardwarePlayer(previewArgs(artwork, previewTrack), shownMachine)
                            }
                        }
                    }
                } else {
                    NowPlayingStylePreview(
                        layout = shownStyle.layout,
                        artwork = artwork,
                        look = shownStyle.lookFor(null, draft.cassetteSkin, draft.reelSkin),
                        title = shownStyle.label,
                        highlighted = true,
                        stageWidth = 1_280.dp,
                        stageHeight = 720.dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
    if (machine != null) {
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

@Composable
private fun ColumnScope.SettingsColumn(draft: StyleDraft, accent: Color, onChange: (StyleDraft) -> Unit) {
    SectionTitle("Appearance")
    val device = draft.style.hardwareDevice
    if (device != null) {
        SettingRow("Display mode") {
            Segmented(DisplayMode.entries.map { it.label }, draft.displayMode.ordinal) {
                onChange(draft.copy(displayMode = DisplayMode.entries[it]))
            }
        }
    }
    when (draft.style) {
        DesktopPlayerStyle.CASSETTE -> SettingRow("Skin") {
            Segmented(CassetteSkin.entries.map { it.label }, draft.cassetteSkin.ordinal, fitted = true) {
                onChange(draft.copy(cassetteSkin = CassetteSkin.entries[it]))
            }
        }
        DesktopPlayerStyle.REEL_TO_REEL -> SettingRow("Skin") {
            Segmented(ReelSkin.entries.map { it.label }, draft.reelSkin.ordinal) {
                onChange(draft.copy(reelSkin = ReelSkin.entries[it]))
            }
        }
        else -> {}
    }
    if (draft.style == DesktopPlayerStyle.CASSETTE && draft.cassetteSkin == CassetteSkin.SIGNATURE) {
        SettingRow("Finish") {
            Segmented(SignatureFinish.entries.map { it.label }, draft.finish.ordinal, fitted = true) {
                onChange(draft.copy(finish = SignatureFinish.entries[it]))
            }
        }
    }
    val hardware = device != null && draft.displayMode == DisplayMode.HARDWARE
    if (hardware && device == HardwareDevice.CASSETTE) {
        SettingRow("Cassette machine") {
            Segmented(listOf("Deck", "Boombox"), if (draft.boombox) 1 else 0) { onChange(draft.copy(boombox = it == 1)) }
        }
    }
    if (device == null) {
        Text(
            "This style has no hardware machine. Cassette, Reel-to-Reel and Turntable do.",
            style = MaterialTheme.typography.bodySmall,
            color = DesktopSecondary,
            modifier = Modifier.padding(vertical = 6.dp),
        )
    }
    if (hardware) {
        Divider()
        SectionTitle("Hardware settings")
        SettingRow("Track change", blurb = draft.speed.blurb) {
            Segmented(HardwareSpeed.entries.map { it.label }, draft.speed.ordinal) {
                onChange(draft.copy(speed = HardwareSpeed.entries[it]))
            }
        }
        if (device != HardwareDevice.REEL_TO_REEL) {
            SettingRow("Cover glass") {
                Segmented(CoverGlass.entries.map { it.label }, draft.glass.ordinal) {
                    onChange(draft.copy(glass = CoverGlass.entries[it]))
                }
            }
        }
        SettingRow("Mechanical sounds") {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                Switch(
                    checked = draft.sounds,
                    onCheckedChange = { onChange(draft.copy(sounds = it)) },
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
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = LocalLabelWidth.current)) {
            Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
            LevelSlider(
                value = draft.soundLevel / 100f,
                enabled = draft.sounds,
                accent = accent,
                onChange = { onChange(draft.copy(soundLevel = (it * 100).toInt())) },
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            )
            Text("${draft.soundLevel}%", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(40.dp))
        }
        Text(
            "Silent in WASAPI Exclusive",
            style = MaterialTheme.typography.bodySmall,
            color = DesktopSecondary,
            modifier = Modifier.padding(start = LocalLabelWidth.current),
        )
    }
    Divider()
    SectionTitle("Lyrics effect")
    Segmented(LyricsStyle.entries.map { it.effectLabel() }, draft.effect.ordinal) {
        onChange(draft.copy(effect = LyricsStyle.entries[it]))
    }
    Text(draft.effect.effectBlurb(), style = MaterialTheme.typography.bodySmall, color = DesktopSecondary, modifier = Modifier.padding(top = 8.dp))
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
private fun SettingRow(label: String, blurb: String? = null, control: @Composable () -> Unit) {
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
private fun Segmented(options: List<String>, selected: Int, fitted: Boolean = false, onSelect: (Int) -> Unit) {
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

/** One of the eight styles: its icon over its name. */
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
